package com.example.ui.calculators.ir

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DbLoadState
import com.example.data.ir.CalibrationAnchor
import com.example.data.ir.CalibrationPinType
import com.example.data.ir.FtirCompoundDatabase
import com.example.data.ir.FtirCompoundMatcher
import com.example.data.ir.FtirLoadedLibrary
import com.example.data.ir.FtirMatchResult
import com.example.data.ir.FtirMatchSourceMode
import com.example.data.ir.FtirParsedXySpectrum
import com.example.data.ir.FtirReferenceCompound
import com.example.data.ir.FtirRegionMode
import com.example.data.ir.IrCalibration2D
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrCalibrationEngine
import com.example.data.ir.IrControlNode
import com.example.data.ir.IrFunctionalGroup
import com.example.data.ir.IrMarker
import com.example.data.ir.IrPeakLookupRepository
import com.example.data.ir.IrPeakMatch
import com.example.data.ir.IrSampleSpectrumGenerator
import com.example.data.ir.IrSplineEngine
import com.example.data.ir.NormalizedPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

class IrLookupViewModel @JvmOverloads constructor(
    private val repository: IrPeakLookupRepository = IrPeakLookupRepository()
) : ViewModel() {

    // Tab Selection: 0 = Spectrum Digitizer, 1 = Frequency Library, 2 = Compound Match
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    // --- Workspace Persistence State ---
    private var store: IrWorkspaceStore? = null
    private var isInitialized = false
    private var autoSaveJob: Job? = null
    private var activeIsSampleChart = false
    private var activeImageFileName: String? = null

    private val _profiles = MutableStateFlow<List<IrSpectrumProfile>>(emptyList())
    val profiles: StateFlow<List<IrSpectrumProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    val activeProfile: StateFlow<IrSpectrumProfile?> = combine(_profiles, _activeProfileId) { list, id ->
        list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _saveStatus = MutableStateFlow("Saved")
    val saveStatus: StateFlow<String> = _saveStatus.asStateFlow()

    private val _thumbnailCacheVersion = MutableStateFlow(0)
    val thumbnailCacheVersion: StateFlow<Int> = _thumbnailCacheVersion.asStateFlow()

    // Per-marker Y positions and optional assignment notes (kept separate so shared IrMarker stays untouched)
    private val _markerYPositions = MutableStateFlow<Map<String, Float>>(emptyMap())
    val markerYPositions: StateFlow<Map<String, Float>> = _markerYPositions.asStateFlow()
    private val _markerNotes = MutableStateFlow<Map<String, String>>(emptyMap())
    val markerNotes: StateFlow<Map<String, String>> = _markerNotes.asStateFlow()

    // --- Digitizer State ---
    private val _spectrumBitmap = MutableStateFlow<Bitmap?>(null)
    val spectrumBitmap: StateFlow<Bitmap?> = _spectrumBitmap.asStateFlow()

    // Calibration: Default 4000 cm⁻¹ at left (0.08f) and 400 cm⁻¹ at right (0.95f), axis baseline at 0.86f
    private val _calibration = MutableStateFlow(defaultCalibration())
    val calibration: StateFlow<IrCalibrationAxis> = _calibration.asStateFlow()

    // Decoupled Digitizer State with Two-Stage Interaction
    private val _digitizerUiState = MutableStateFlow(IrDigitizerUiState())
    val digitizerUiState: StateFlow<IrDigitizerUiState> = _digitizerUiState.asStateFlow()

    // Backward compatible convenience accessors
    val markers: StateFlow<List<IrMarker>> = combine(_digitizerUiState) { it[0].markers }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val toleranceCm: StateFlow<Float> = combine(_digitizerUiState) { it[0].toleranceCm }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 25f)

    val selectedMarkerId: StateFlow<String?> = combine(_digitizerUiState) { it[0].selectedMarkerId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedPeakId: StateFlow<String?> = combine(_digitizerUiState) { it[0].selectedPeakId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val digitizerMatches: StateFlow<List<IrPeakMatch>> = combine(_digitizerUiState) { it[0].peakMatches }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- Search & Library State ---
    val searchQuery = MutableStateFlow("")
    val selectedCategory = MutableStateFlow("All")

    val categories = listOf(
        "All",
        "Carbonyl C=O",
        "O–H & N–H",
        "C–H",
        "Triple Bonds",
        "Double Bonds",
        "Fingerprint"
    )

    // Legacy uiState flow for backwards compatibility
    val uiState = combine(searchQuery) { args ->
        val query = args[0]
        val results = if (query.isBlank()) {
            irDatabase
        } else {
            val queryInt = query.toIntOrNull()
            if (queryInt != null) {
                irDatabase.filter { queryInt in it.minWavenumber..it.maxWavenumber }
            } else {
                emptyList()
            }
        }
        IrLookupUiState(query = query, results = results)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), IrLookupUiState())

    // Enhanced functional groups library flow
    val libraryGroups: StateFlow<List<IrFunctionalGroup>> = combine(
        searchQuery,
        selectedCategory
    ) { query, category ->
        val baseList = if (query.isBlank()) {
            repository.getAllFunctionalGroups()
        } else {
            val queryWn = query.toFloatOrNull()
            if (queryWn != null) {
                repository.findMatches(queryWn, toleranceCm = 30f)
            } else {
                repository.searchGroups(query)
            }
        }

        if (category == "All") {
            baseList
        } else {
            filterByCategory(baseList, category)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.getAllFunctionalGroups())

    // --- Tab 3: Offline Compound Match State ---
    private val _loadedCompoundLibrary = MutableStateFlow<FtirLoadedLibrary>(FtirCompoundDatabase.starterLibrary())
    val dbLoadState: StateFlow<DbLoadState> = FtirCompoundDatabase.loadState

    private val _compoundDbStatus = MutableStateFlow("Loading offline library...")
    val compoundDbStatus: StateFlow<String> = _compoundDbStatus.asStateFlow()

    private val _isCompoundDbLoading = MutableStateFlow(false)
    val isCompoundDbLoading: StateFlow<Boolean> = _isCompoundDbLoading.asStateFlow()

    private val _compoundRegionMode = MutableStateFlow(FtirRegionMode.FULL_FP_WEIGHTED)
    val compoundRegionMode: StateFlow<FtirRegionMode> = _compoundRegionMode.asStateFlow()

    private val _matchSourceMode = MutableStateFlow(FtirMatchSourceMode.PHOTO_PINS)
    val matchSourceMode: StateFlow<FtirMatchSourceMode> = _matchSourceMode.asStateFlow()

    private val _rawXyInputText = MutableStateFlow("")
    val rawXyInputText: StateFlow<String> = _rawXyInputText.asStateFlow()

    private val _parsedXySpectrum = MutableStateFlow<FtirParsedXySpectrum?>(null)
    val parsedXySpectrum: StateFlow<FtirParsedXySpectrum?> = _parsedXySpectrum.asStateFlow()

    private val _xyParseError = MutableStateFlow<String?>(null)
    val xyParseError: StateFlow<String?> = _xyParseError.asStateFlow()

    private val _compoundSearchQuery = MutableStateFlow("")
    val compoundSearchQuery: StateFlow<String> = _compoundSearchQuery.asStateFlow()

    private val _compoundMatchResults = MutableStateFlow<List<FtirMatchResult>>(emptyList())
    val compoundMatchResults: StateFlow<List<FtirMatchResult>> = _compoundMatchResults.asStateFlow()

    private val _isMatchingCompounds = MutableStateFlow(false)
    val isMatchingCompounds: StateFlow<Boolean> = _isMatchingCompounds.asStateFlow()

    private val _expandedMatchId = MutableStateFlow<String?>(null)
    val expandedMatchId: StateFlow<String?> = _expandedMatchId.asStateFlow()

    // Up to 2 simultaneous live reference stick overlays on Tab 1's Spectrum Digitizer canvas.
    // Color slot 0 = Emerald (#0F766E), slot 1 = Magenta (#C026D3).
    private val _overlayCompounds = MutableStateFlow<List<FtirOverlayEntry>>(emptyList())
    val overlayCompounds: StateFlow<List<FtirOverlayEntry>> = _overlayCompounds.asStateFlow()

    val overlayCompoundIds: StateFlow<Set<String>> = combine(_overlayCompounds) { args ->
        args[0].map { it.compound.id }.toSet()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private data class MatchQueryInput(
        val sourceMode: FtirMatchSourceMode,
        val pinWavenumbers: List<Float>,
        val pinIntensities: List<Float>,
        val controlNodes: List<IrControlNode>,
        val calibration: IrCalibrationAxis,
        val calibration2D: IrCalibration2D,
        val parsedXy: FtirParsedXySpectrum?,
        val toleranceCm: Float,
        val minWn: Float,
        val maxWn: Float,
        val regionMode: FtirRegionMode,
        val library: FtirLoadedLibrary
    )

    init {
        viewModelScope.launch {
            val baseInputs = combine(
                _digitizerUiState,
                _calibration,
                _markerYPositions,
                _compoundRegionMode,
                _loadedCompoundLibrary
            ) { digitizer, cal, yMap, regionMode, lib ->
                val minWn = minOf(cal.startAnchor.wavenumber, cal.endAnchor.wavenumber)
                val maxWn = maxOf(cal.startAnchor.wavenumber, cal.endAnchor.wavenumber)
                val cal2d = digitizer.calibration2D
                val pinWns = digitizer.markers.map { it.wavenumber }
                val pinInts = digitizer.markers.map { marker ->
                    val tipY = yMap[marker.id] ?: cal.baselineYAt(marker.normalizedX)
                    IrSplineEngine.calculateRelativeIntensity(
                        point = NormalizedPoint(marker.normalizedX, tipY),
                        axis = cal,
                        cal2d = cal2d
                    )
                }
                MatchQueryInput(
                    sourceMode = _matchSourceMode.value,
                    pinWavenumbers = pinWns,
                    pinIntensities = pinInts,
                    controlNodes = digitizer.controlNodes,
                    calibration = cal,
                    calibration2D = cal2d,
                    parsedXy = _parsedXySpectrum.value,
                    toleranceCm = digitizer.toleranceCm,
                    minWn = minWn,
                    maxWn = maxWn,
                    regionMode = regionMode,
                    library = lib
                )
            }
            combine(
                baseInputs,
                _matchSourceMode,
                _parsedXySpectrum
            ) { base, sourceMode, parsedXy ->
                base.copy(sourceMode = sourceMode, parsedXy = parsedXy)
            }
                .distinctUntilChanged()
                .collectLatest { input ->
                    when (input.sourceMode) {
                        FtirMatchSourceMode.TRACED_CURVE_HQI -> {
                            if (input.controlNodes.size < 6) {
                                _compoundMatchResults.value = emptyList()
                                _isMatchingCompounds.value = false
                                return@collectLatest
                            }
                            _isMatchingCompounds.value = true
                            delay(COMPOUND_MATCH_DEBOUNCE_MS)
                            val results = withContext(Dispatchers.Default) {
                                val sampled = IrSplineEngine.sampleCalibratedCurve(
                                    nodes = input.controlNodes,
                                    axis = input.calibration,
                                    cal2d = input.calibration2D,
                                    targetPointCount = 220
                                )
                                FtirCompoundMatcher.matchTracedCurve(
                                    tracedPoints = sampled,
                                    isTransmittance = input.calibration2D.isTransmittance,
                                    yMaxVal = input.calibration2D.yMaxVal,
                                    library = input.library.compounds,
                                    regionMode = input.regionMode,
                                    toleranceCm = maxOf(input.toleranceCm, 28f)
                                )
                            }
                            _compoundMatchResults.value = results
                            _isMatchingCompounds.value = false
                        }

                        FtirMatchSourceMode.PHOTO_PINS -> {
                            if (input.pinWavenumbers.size < 2) {
                                _compoundMatchResults.value = emptyList()
                                _isMatchingCompounds.value = false
                                return@collectLatest
                            }
                            _isMatchingCompounds.value = true
                            delay(COMPOUND_MATCH_DEBOUNCE_MS)
                            val results = withContext(Dispatchers.Default) {
                                FtirCompoundMatcher.matchCompounds(
                                    userPinWavenumbers = input.pinWavenumbers,
                                    library = input.library.compounds,
                                    toleranceCm = input.toleranceCm,
                                    minWn = input.minWn,
                                    maxWn = input.maxWn,
                                    regionMode = input.regionMode,
                                    userPinIntensities = input.pinIntensities
                                )
                            }
                            _compoundMatchResults.value = results
                            _isMatchingCompounds.value = false
                        }

                        FtirMatchSourceMode.RAW_XY_HQI -> {
                            val xy = input.parsedXy
                            if (xy == null) {
                                _compoundMatchResults.value = emptyList()
                                _isMatchingCompounds.value = false
                                return@collectLatest
                            }
                            _isMatchingCompounds.value = true
                            delay(COMPOUND_MATCH_DEBOUNCE_MS)
                            val results = withContext(Dispatchers.Default) {
                                FtirCompoundMatcher.matchFullSpectrumHqi(
                                    spectrum = xy,
                                    library = input.library.compounds,
                                    regionMode = input.regionMode,
                                    toleranceCm = input.toleranceCm
                                )
                            }
                            _compoundMatchResults.value = results
                            _isMatchingCompounds.value = false
                        }
                    }
                }
        }
    }

    // --- Initialization & Persistence ---

    fun initializeWorkspace(context: Context) {
        ensureCompoundLibraryLoaded(context.applicationContext)
        if (isInitialized) return
        isInitialized = true
        val wsStore = IrWorkspaceStore.fromContext(context)
        store = wsStore

        viewModelScope.launch {
            val loadedIndex = withContext(Dispatchers.IO) { wsStore.loadIndex() }
            if (loadedIndex.profiles.isEmpty()) {
                val seeded = withContext(Dispatchers.IO) {
                    val sampleBitmap = IrSampleSpectrumGenerator.generateSampleSpectrumBitmap()
                    val profileId = UUID.randomUUID().toString()
                    val cal = defaultCalibration()
                    val p1 = IrCalibrationEngine.createMarker(
                        normalizedX = IrCalibrationEngine.calculateNormalizedX(1685f, cal),
                        calibration = cal,
                        isSelected = true
                    )
                    val p2 = IrCalibrationEngine.createMarker(
                        normalizedX = IrCalibrationEngine.calculateNormalizedX(3060f, cal),
                        calibration = cal
                    )
                    val p3 = IrCalibrationEngine.createMarker(
                        normalizedX = IrCalibrationEngine.calculateNormalizedX(2965f, cal),
                        calibration = cal
                    )
                    val peaks = listOf(
                        p1.toIrRecord(normalizedY = 0.50f),
                        p2.toIrRecord(normalizedY = 0.50f),
                        p3.toIrRecord(normalizedY = 0.50f)
                    )
                    val imageName = wsStore.saveImage(profileId, sampleBitmap)
                    val now = System.currentTimeMillis()
                    val profile = IrSpectrumProfile(
                        id = profileId,
                        title = "Acetophenone Std",
                        samplingMode = "Liquid Film",
                        yAxisMode = "%T",
                        notes = "Built-in FT-IR reference spectrum (4000–400 cm⁻¹).",
                        imageFileName = imageName,
                        isSampleChart = true,
                        calibration = cal.toIrRecord(),
                        peaks = peaks,
                        toleranceCm = 25f,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                    wsStore.saveIndex(
                        IrWorkspaceIndex(
                            activeProfileId = profile.id,
                            profiles = listOf(profile)
                        )
                    )
                    profile to sampleBitmap
                }
                _profiles.value = listOf(seeded.first)
                _activeProfileId.value = seeded.first.id
                applyProfileToUi(seeded.first, seeded.second, autoAnalyze = true)
                _thumbnailCacheVersion.update { it + 1 }
                _saveStatus.value = "Saved"
            } else {
                val targetId = loadedIndex.activeProfileId ?: loadedIndex.profiles.first().id
                val targetProfile = loadedIndex.profiles.firstOrNull { it.id == targetId }
                    ?: loadedIndex.profiles.first()
                val loadedBitmap = withContext(Dispatchers.IO) {
                    wsStore.loadImage(targetProfile.imageFileName)
                }
                _profiles.value = loadedIndex.profiles
                _activeProfileId.value = targetProfile.id
                applyProfileToUi(targetProfile, loadedBitmap, autoAnalyze = true)
                _saveStatus.value = "Saved"
            }
        }
    }

    private fun defaultCalibration(): IrCalibrationAxis = IrCalibrationAxis(
        startAnchor = CalibrationAnchor(normalizedX = 0.08f, wavenumber = 4000f, normalizedY = 0.86f),
        endAnchor = CalibrationAnchor(normalizedX = 0.95f, wavenumber = 400f, normalizedY = 0.86f),
        midAnchor = null,
        axisY = 0.86f
    )

    private fun applyProfileToUi(
        profile: IrSpectrumProfile,
        bitmap: Bitmap?,
        autoAnalyze: Boolean
    ) {
        activeIsSampleChart = profile.isSampleChart
        activeImageFileName = profile.imageFileName
        val cal = profile.calibration.toAxis()
        val cal2d = profile.calibration.toCalibration2D(profile.yAxisMode)
        val markers = profile.peaks.map { it.toMarker() }
        val yMap = profile.peaks.associate { it.id to it.normalizedY }
        val noteMap = profile.peaks.associate { it.id to it.assignmentNote }.filterValues { it.isNotBlank() }
        val nodes = profile.controlNodes.map { it.toControlNode() }

        _spectrumBitmap.value = bitmap
        _calibration.value = cal
        _markerYPositions.value = yMap
        _markerNotes.value = noteMap

        val matches = if (autoAnalyze && markers.isNotEmpty()) {
            repository.matchMarkers(markers, profile.toleranceCm)
                .sortedByDescending { it.marker.wavenumber }
        } else {
            emptyList()
        }

        val firstId = markers.firstOrNull()?.id
        val highlightedMarkers = markers.map { it.copy(isSelected = it.id == firstId) }
        _digitizerUiState.value = IrDigitizerUiState(
            markers = highlightedMarkers,
            peakMatches = matches.map { m ->
                m.copy(marker = m.marker.copy(isSelected = m.marker.id == firstId))
            },
            selectedMarkerId = firstId,
            selectedPeakId = firstId,
            selectedCalibrationPin = null,
            hasUnanalyzedChanges = !autoAnalyze && markers.isNotEmpty(),
            isAnalyzing = false,
            toleranceCm = profile.toleranceCm,
            controlNodes = nodes,
            activeTraceStroke = emptyList(),
            selectedNodeId = null,
            calibration2D = cal2d
        )

        // Auto-select best source mode: Traced Curve when >= 6 nodes exist, otherwise 2D Photo Pins
        if (nodes.size >= 6) {
            _matchSourceMode.value = FtirMatchSourceMode.TRACED_CURVE_HQI
        } else if (_matchSourceMode.value == FtirMatchSourceMode.TRACED_CURVE_HQI) {
            _matchSourceMode.value = FtirMatchSourceMode.PHOTO_PINS
        }
    }

    private fun snapshotActiveProfile(): IrSpectrumProfile? {
        val id = _activeProfileId.value ?: return null
        val existing = _profiles.value.firstOrNull { it.id == id } ?: return null
        val yMap = _markerYPositions.value
        val noteMap = _markerNotes.value
        val cal = _calibration.value
        val state = _digitizerUiState.value
        val cal2d = state.calibration2D
        val peakRecords = state.markers.map { marker ->
            val tipY = yMap[marker.id] ?: 0.5f
            val relInt = IrSplineEngine.calculateRelativeIntensity(
                point = NormalizedPoint(marker.normalizedX, tipY),
                axis = cal,
                cal2d = cal2d
            )
            marker.toIrRecord(
                normalizedY = tipY,
                assignmentNote = noteMap[marker.id] ?: "",
                relativeIntensity = relInt
            )
        }
        return existing.copy(
            yAxisMode = cal2d.yAxisMode,
            imageFileName = activeImageFileName,
            isSampleChart = activeIsSampleChart,
            calibration = cal.toIrRecord(cal2d),
            peaks = peakRecords,
            controlNodes = state.controlNodes.map { it.toIrRecord() },
            toleranceCm = state.toleranceCm,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    private fun scheduleAutoSave() {
        val wsStore = store ?: return
        val snapshot = snapshotActiveProfile() ?: return

        val updatedList = _profiles.value.map { if (it.id == snapshot.id) snapshot else it }
        _profiles.value = updatedList
        _saveStatus.value = "Saving…"

        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DEBOUNCE_MS)
            val indexToSave = IrWorkspaceIndex(
                activeProfileId = _activeProfileId.value,
                profiles = _profiles.value
            )
            withContext(Dispatchers.IO) {
                wsStore.saveIndex(indexToSave)
            }
            _saveStatus.value = "Saved"
        }
    }

    fun flushSaveNow() {
        val wsStore = store ?: return
        val snapshot = snapshotActiveProfile()
        if (snapshot != null) {
            _profiles.value = _profiles.value.map { if (it.id == snapshot.id) snapshot else it }
        }
        autoSaveJob?.cancel()
        val indexToSave = IrWorkspaceIndex(
            activeProfileId = _activeProfileId.value,
            profiles = _profiles.value
        )
        viewModelScope.launch(Dispatchers.IO) {
            wsStore.saveIndex(indexToSave)
        }
        _saveStatus.value = "Saved"
    }

    private fun persistActiveBitmapAsync(bitmap: Bitmap) {
        val wsStore = store ?: return
        val profileId = _activeProfileId.value ?: return
        _saveStatus.value = "Saving…"
        viewModelScope.launch {
            val savedFileName = withContext(Dispatchers.IO) {
                wsStore.saveImage(profileId, bitmap)
            }
            if (savedFileName != null && _activeProfileId.value == profileId) {
                activeImageFileName = savedFileName
                _thumbnailCacheVersion.update { it + 1 }
                scheduleAutoSave()
            } else {
                _saveStatus.value = "Saved"
            }
        }
    }

    suspend fun loadThumbnailForProfile(profile: IrSpectrumProfile): Bitmap? {
        val wsStore = store ?: return null
        return withContext(Dispatchers.IO) {
            wsStore.loadThumbnail(profile.imageFileName, maxDim = 240)
        }
    }

    // --- Multi-Spectrum CRUD ---

    fun switchToSpectrum(profileId: String) {
        if (profileId == _activeProfileId.value) return
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return
        val wsStore = store

        val snapshot = snapshotActiveProfile()
        val updatedList = if (snapshot != null) {
            _profiles.value.map { if (it.id == snapshot.id) snapshot else it }
        } else {
            _profiles.value
        }
        _profiles.value = updatedList
        _activeProfileId.value = target.id

        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                wsStore?.saveIndex(
                    IrWorkspaceIndex(
                        activeProfileId = target.id,
                        profiles = updatedList
                    )
                )
                wsStore?.loadImage(target.imageFileName)
            }
            applyProfileToUi(target, bitmap, autoAnalyze = true)
            _saveStatus.value = "Saved"
        }
    }

    fun createNewSpectrum(
        title: String,
        samplingMode: String,
        yAxisMode: String,
        notes: String
    ) {
        val snapshot = snapshotActiveProfile()
        val baseList = if (snapshot != null) {
            _profiles.value.map { if (it.id == snapshot.id) snapshot else it }
        } else {
            _profiles.value
        }
        val nextNum = baseList.size + 1
        val safeTitle = title.trim().ifBlank { "FT-IR Spectrum #$nextNum" }
        val now = System.currentTimeMillis()
        val newProfile = IrSpectrumProfile(
            id = UUID.randomUUID().toString(),
            title = safeTitle,
            samplingMode = samplingMode.ifBlank { "ATR" },
            yAxisMode = if (yAxisMode == "Abs") "Abs" else "%T",
            notes = notes.trim(),
            imageFileName = null,
            isSampleChart = false,
            calibration = defaultCalibration().toIrRecord(),
            peaks = emptyList(),
            toleranceCm = 25f,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        val newList = listOf(newProfile) + baseList
        _profiles.value = newList
        _activeProfileId.value = newProfile.id
        applyProfileToUi(newProfile, bitmap = null, autoAnalyze = false)
        _selectedTab.value = 0

        val wsStore = store
        if (wsStore != null) {
            _saveStatus.value = "Saving…"
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    wsStore.saveIndex(
                        IrWorkspaceIndex(
                            activeProfileId = newProfile.id,
                            profiles = newList
                        )
                    )
                }
                _saveStatus.value = "Saved"
            }
        }
    }

    fun updateSpectrumMetadata(
        profileId: String,
        title: String,
        samplingMode: String,
        yAxisMode: String,
        notes: String
    ) {
        val safeTitle = title.trim().ifBlank { "Untitled FT-IR Spectrum" }
        val now = System.currentTimeMillis()
        _profiles.value = _profiles.value.map { profile ->
            if (profile.id == profileId) {
                profile.copy(
                    title = safeTitle,
                    samplingMode = samplingMode.ifBlank { "ATR" },
                    yAxisMode = if (yAxisMode == "Abs") "Abs" else "%T",
                    notes = notes.trim(),
                    updatedAtMillis = now
                )
            } else profile
        }
        scheduleAutoSave()
    }

    fun deleteSpectrum(profileId: String) {
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return
        val remaining = _profiles.value.filterNot { it.id == profileId }
        val wsStore = store

        viewModelScope.launch(Dispatchers.IO) {
            wsStore?.deleteImage(target.imageFileName)
        }

        if (remaining.isEmpty()) {
            val now = System.currentTimeMillis()
            val fresh = IrSpectrumProfile(
                id = UUID.randomUUID().toString(),
                title = "FT-IR Spectrum #1",
                samplingMode = "ATR",
                yAxisMode = "%T",
                notes = "",
                imageFileName = null,
                isSampleChart = false,
                calibration = defaultCalibration().toIrRecord(),
                peaks = emptyList(),
                toleranceCm = 25f,
                createdAtMillis = now,
                updatedAtMillis = now
            )
            _profiles.value = listOf(fresh)
            _activeProfileId.value = fresh.id
            applyProfileToUi(fresh, bitmap = null, autoAnalyze = false)
            _thumbnailCacheVersion.update { it + 1 }
            flushSaveNow()
        } else {
            val needSwitch = _activeProfileId.value == profileId
            _profiles.value = remaining
            if (needSwitch) {
                val next = remaining.first()
                _activeProfileId.value = next.id
                viewModelScope.launch {
                    val bmp = withContext(Dispatchers.IO) {
                        wsStore?.saveIndex(
                            IrWorkspaceIndex(
                                activeProfileId = next.id,
                                profiles = remaining
                            )
                        )
                        wsStore?.loadImage(next.imageFileName)
                    }
                    applyProfileToUi(next, bmp, autoAnalyze = true)
                    _thumbnailCacheVersion.update { it + 1 }
                    _saveStatus.value = "Saved"
                }
            } else {
                _thumbnailCacheVersion.update { it + 1 }
                flushSaveNow()
            }
        }
    }

    // --- Digitizer Intent Handlers ---

    fun setTab(tabIndex: Int) {
        _selectedTab.value = tabIndex
    }

    fun loadDatabase(context: Context) {
        ensureCompoundLibraryLoaded(context.applicationContext)
    }

    private fun ensureCompoundLibraryLoaded(appContext: Context) {
        if (_loadedCompoundLibrary.value.isFullAssetLoaded || dbLoadState.value.isLoading) return
        _isCompoundDbLoading.value = true
        viewModelScope.launch {
            val loaded = FtirCompoundDatabase.loadDatabase(appContext)
            _loadedCompoundLibrary.value = loaded
            _compoundDbStatus.value = loaded.statusLabel
            _isCompoundDbLoading.value = false
        }
    }

    fun setCompoundRegionMode(mode: FtirRegionMode) {
        _compoundRegionMode.value = mode
    }

    fun setMatchSourceMode(mode: FtirMatchSourceMode) {
        _matchSourceMode.value = mode
    }

    fun setCompoundSearchQuery(query: String) {
        _compoundSearchQuery.value = query
    }

    fun setExpandedMatchId(compoundId: String?) {
        _expandedMatchId.value = compoundId
    }

    fun importRawXyText(rawText: String, sourceLabel: String = "Pasted XY"): Boolean {
        _rawXyInputText.value = rawText
        val parsed = FtirCompoundMatcher.parseRawXySpectrum(rawText, sourceLabel)
        return if (parsed != null) {
            _parsedXySpectrum.value = parsed
            _xyParseError.value = null
            _matchSourceMode.value = FtirMatchSourceMode.RAW_XY_HQI
            true
        } else {
            _xyParseError.value = "Could not parse spectrum. Paste at least 8 two-column rows (wavenumber, %T or Absorbance) spanning ≥100 cm⁻¹."
            false
        }
    }

    fun loadSampleXySpectrum() {
        val sampleCsv = FtirCompoundMatcher.buildSamplePpXyCsv()
        importRawXyText(sampleCsv, sourceLabel = "Sample PP Film (%T)")
    }

    fun clearRawXySpectrum() {
        _rawXyInputText.value = ""
        _parsedXySpectrum.value = null
        _xyParseError.value = null
    }

    fun toggleOverlayCompound(compoundId: String) {
        val existingList = _overlayCompounds.value
        val existingIdx = existingList.indexOfFirst { it.compound.id == compoundId }
        if (existingIdx >= 0) {
            _overlayCompounds.value = existingList.filterNot { it.compound.id == compoundId }
            return
        }
        val matchHit = _compoundMatchResults.value.firstOrNull { it.compound.id == compoundId }
        val compound = matchHit?.compound
            ?: _loadedCompoundLibrary.value.compounds.firstOrNull { it.id == compoundId }
            ?: return
        val scoreLabel = if (matchHit != null) {
            val hqi = matchHit.hqiPct
            when {
                hqi != null && matchHit.bestLagCm != null ->
                    String.format(Locale.US, "%d%% (HQI %.0f%%)", matchHit.scorePct, hqi)
                hqi != null ->
                    String.format(Locale.US, "HQI %.1f%%", hqi)
                else ->
                    "${matchHit.scorePct}%"
            }
        } else {
            "Ref"
        }

        // Keep at most 2 simultaneous overlays with fixed high-contrast slots (0 = Emerald, 1 = Magenta).
        val trimmed = if (existingList.size >= MAX_ACTIVE_OVERLAYS) {
            existingList.drop(existingList.size - (MAX_ACTIVE_OVERLAYS - 1))
        } else {
            existingList
        }
        val usedSlots = trimmed.map { it.colorSlot }.toSet()
        val freeSlot = if (0 !in usedSlots) 0 else 1

        _overlayCompounds.value = trimmed + FtirOverlayEntry(
            compound = compound,
            scoreLabel = scoreLabel,
            colorSlot = freeSlot,
            isVisible = true
        )
    }

    fun toggleOverlayVisibility(compoundId: String) {
        _overlayCompounds.update { list ->
            list.map { entry ->
                if (entry.compound.id == compoundId) {
                    entry.copy(isVisible = !entry.isVisible)
                } else {
                    entry
                }
            }
        }
    }

    fun removeOverlayCompound(compoundId: String) {
        _overlayCompounds.update { list -> list.filterNot { it.compound.id == compoundId } }
    }

    fun generateCompoundMatchReportText(): String {
        val profile = activeProfile.value
        val sourceMode = _matchSourceMode.value
        val regionMode = _compoundRegionMode.value
        val tol = _digitizerUiState.value.toleranceCm
        val pins = _digitizerUiState.value.markers.map { it.wavenumber.roundToInt() }.sortedDescending()
        val xy = _parsedXySpectrum.value
        val results = _compoundMatchResults.value
        val expandedId = _expandedMatchId.value
        val detailHit = results.firstOrNull { it.compound.id == expandedId } ?: results.firstOrNull()

        return buildString {
            appendLine("=== Labrac FT-IR Identification Report ===")
            if (profile != null) {
                appendLine("Spectrum: ${profile.title}")
            }
            appendLine("Mode: ${sourceMode.label}")
            val regionDesc = if (sourceMode != FtirMatchSourceMode.PHOTO_PINS) {
                when (regionMode) {
                    FtirRegionMode.FULL_FP_WEIGHTED -> "Full (500–3684 cm⁻¹)"
                    FtirRegionMode.FINGERPRINT_ONLY -> "Fingerprint (500–1508 cm⁻¹)"
                    FtirRegionMode.FUNCTIONAL_GROUP_ONLY -> "Functional Group (1508–3684 cm⁻¹)"
                }
            } else {
                regionMode.label
            }
            appendLine("Region: $regionDesc")
            appendLine("Search Window: ±${tol.roundToInt()} cm⁻¹")
            appendLine("Database: ${_compoundDbStatus.value}")

            if (sourceMode == FtirMatchSourceMode.TRACED_CURVE_HQI) {
                val nodes = _digitizerUiState.value.controlNodes.size
                appendLine("Traced Curve Input: $nodes spline nodes (${_digitizerUiState.value.calibration2D.yAxisMode})")
            } else if (sourceMode == FtirMatchSourceMode.RAW_XY_HQI && xy != null) {
                val unitLabel = if (xy.detectedTransmittance) "Transmittance → Absorbance" else "Absorbance"
                appendLine(
                    String.format(
                        Locale.US,
                        "Raw XY Input: %s (%d pts, %.0f–%.0f cm⁻¹, %s)",
                        xy.sourceLabel,
                        xy.points.size,
                        xy.minWn,
                        xy.maxWn,
                        unitLabel
                    )
                )
            } else {
                appendLine(
                    "Pinned Peaks (${pins.size}): " +
                        if (pins.isEmpty()) "None" else pins.joinToString(", ") { "$it cm⁻¹" }
                )
            }

            appendLine()
            if (results.isEmpty()) {
                appendLine("No compound matches available.")
            } else {
                appendLine("Top 5 Matched Compounds:")
                results.take(5).forEachIndexed { idx, hit ->
                    val scoreStr = when {
                        hit.hqiPct != null && hit.bestLagCm != null ->
                            String.format(
                                Locale.US,
                                "%d%% (HQI %.1f%% · lag %+d cm⁻¹)",
                                hit.scorePct,
                                hit.hqiPct,
                                hit.bestLagCm
                            )
                        hit.hqiPct != null ->
                            String.format(Locale.US, "HQI %.1f%% (1st-deriv r)", hit.hqiPct)
                        else ->
                            "${hit.scorePct}% (${hit.matchedUserPeaks}/${hit.totalUserPeaks} 2D pins · ${hit.matchedFingerprintCount} FP)"
                    }
                    appendLine("  #${idx + 1} ${hit.compound.name} — $scoreStr")
                    appendLine("      ${hit.compound.category} · ${hit.compound.source}")
                }

                if (detailHit != null && detailHit.peakMatches.isNotEmpty()) {
                    val rank = results.indexOfFirst { it.compound.id == detailHit.compound.id } + 1
                    appendLine()
                    appendLine("Peak-by-Peak Table — #$rank ${detailHit.compound.name}:")
                    appendLine("  Status | Ref cm⁻¹ | User cm⁻¹ |   Δν   | Reg | Int%")
                    appendLine("  -------+----------+-----------+--------+-----+-----")
                    detailHit.peakMatches.forEach { row ->
                        val status = when {
                            row.isMatched -> "MATCH "
                            row.isMajor -> "MISS* "
                            else -> "  -   "
                        }
                        val userStr = row.userWn?.let { String.format(Locale.US, "%9.0f", it) } ?: "        —"
                        val deltaStr = row.deltaWn?.let {
                            val d = it.roundToInt()
                            String.format(Locale.US, "%+6d", d)
                        } ?: "     —"
                        val reg = if (row.isFingerprint) "FP " else "FG "
                        appendLine(
                            String.format(
                                Locale.US,
                                "  %s | %8.0f | %s | %s | %s | %3.0f%%",
                                status,
                                row.refWn,
                                userStr,
                                deltaStr,
                                reg,
                                row.refIntensity
                            )
                        )
                    }
                }
            }
            appendLine()
            appendLine("Reference FT-IR spectra derived from Open Specy (CC BY 4.0) — Labrac Offline Library.")
        }
    }

    fun setBitmap(bitmap: Bitmap?) {
        _spectrumBitmap.value = bitmap
        if (bitmap != null) {
            activeIsSampleChart = false
            persistActiveBitmapAsync(bitmap)
        } else {
            val oldFile = activeImageFileName
            activeImageFileName = null
            activeIsSampleChart = false
            store?.let { wsStore ->
                viewModelScope.launch(Dispatchers.IO) {
                    wsStore.deleteImage(oldFile)
                }
            }
            _thumbnailCacheVersion.update { it + 1 }
            scheduleAutoSave()
        }
    }

    fun importBitmap(bitmap: Bitmap) {
        setBitmap(bitmap)
    }

    fun loadSampleSpectrum() {
        val sample = IrSampleSpectrumGenerator.generateSampleSpectrumBitmap()
        _spectrumBitmap.value = sample
        activeIsSampleChart = true
        val cal = defaultCalibration()
        _calibration.value = cal

        // Add characteristic peaks of Acetophenone: 1685 cm⁻¹ (C=O), 3060 cm⁻¹ (Ar–H), 2965 cm⁻¹ (CH₃)
        val p1 = IrCalibrationEngine.createMarker(
            normalizedX = IrCalibrationEngine.calculateNormalizedX(1685f, cal),
            calibration = cal,
            isSelected = true
        )
        val p2 = IrCalibrationEngine.createMarker(
            normalizedX = IrCalibrationEngine.calculateNormalizedX(3060f, cal),
            calibration = cal
        )
        val p3 = IrCalibrationEngine.createMarker(
            normalizedX = IrCalibrationEngine.calculateNormalizedX(2965f, cal),
            calibration = cal
        )
        val initialMarkers = listOf(p1, p2, p3)
        // Approximate Acetophenone dip heights on generated chart (y=0.08 top/100%T, y=0.86 bottom/0%T)
        val cal2d = IrCalibration2D.defaultForMode("%T", leftX = 0.08f, topY = 0.08f)
        val yMap = mapOf(
            p1.id to 0.77f, // Strong C=O dip
            p2.id to 0.36f, // Ar-H stretch
            p3.id to 0.33f  // Aliphatic CH3
        )
        val markersWithInt = initialMarkers.map { m ->
            val relInt = IrSplineEngine.calculateRelativeIntensity(
                point = NormalizedPoint(m.normalizedX, yMap[m.id] ?: 0.5f),
                axis = cal,
                cal2d = cal2d
            )
            m.copy(transmission = relInt)
        }
        _markerYPositions.value = yMap
        _markerNotes.value = emptyMap()

        val initialMatches = repository.matchMarkers(markersWithInt, _digitizerUiState.value.toleranceCm)
            .sortedByDescending { it.marker.wavenumber }

        _digitizerUiState.update { current ->
            current.copy(
                markers = markersWithInt,
                peakMatches = initialMatches.map { m ->
                    m.copy(marker = m.marker.copy(isSelected = m.marker.id == p1.id))
                },
                selectedMarkerId = p1.id,
                selectedPeakId = p1.id,
                selectedCalibrationPin = null,
                hasUnanalyzedChanges = false,
                controlNodes = emptyList(),
                activeTraceStroke = emptyList(),
                selectedNodeId = null,
                calibration2D = cal2d
            )
        }
        persistActiveBitmapAsync(sample)
        scheduleAutoSave()
    }

    fun clearImage() {
        val oldFile = activeImageFileName
        activeImageFileName = null
        activeIsSampleChart = false
        _spectrumBitmap.value = null
        _markerYPositions.value = emptyMap()
        _markerNotes.value = emptyMap()
        _digitizerUiState.update { current ->
            current.copy(
                markers = emptyList(),
                peakMatches = emptyList(),
                selectedMarkerId = null,
                selectedPeakId = null,
                hasUnanalyzedChanges = false,
                controlNodes = emptyList(),
                activeTraceStroke = emptyList(),
                selectedNodeId = null
            )
        }
        store?.let { wsStore ->
            viewModelScope.launch(Dispatchers.IO) {
                wsStore.deleteImage(oldFile)
            }
        }
        _thumbnailCacheVersion.update { it + 1 }
        scheduleAutoSave()
    }

    fun updateCalibration(axis: IrCalibrationAxis) {
        val sy = axis.resolvedStartY()
        val ey = axis.resolvedEndY()
        val normalizedAxis = axis.copy(
            startAnchor = axis.startAnchor.copy(normalizedY = sy),
            endAnchor = axis.endAnchor.copy(normalizedY = ey),
            midAnchor = axis.midAnchor?.let { mid ->
                mid.copy(normalizedY = axis.resolvedMidY())
            },
            axisY = ((sy + ey) / 2f).coerceIn(0.03f, 0.97f)
        )
        _calibration.value = normalizedAxis
        _digitizerUiState.update { current ->
            val updatedMarkers = current.markers.map { marker ->
                IrCalibrationEngine.updateMarkerWavenumber(marker, normalizedAxis)
            }
            current.copy(
                markers = updatedMarkers,
                hasUnanalyzedChanges = current.markers.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    /**
     * Touch & Drag Optimization: Updates only the marker coordinates and wavenumber locally.
     * Sets [hasUnanalyzedChanges] = true so the user can trigger analysis at 60/120 FPS
     * without running expensive database filters or causing bottom-sheet recompositions.
     */
    fun onMarkerDrag(markerId: String, newNormalizedX: Float) {
        val cal = _calibration.value
        var markerFound = false
        _digitizerUiState.update { current ->
            val updated = current.markers.map { marker ->
                if (marker.id == markerId) {
                    markerFound = true
                    IrCalibrationEngine.updateMarkerPosition(marker, newNormalizedX, cal)
                } else {
                    marker
                }
            }
            if (markerFound) {
                current.copy(
                    markers = updated,
                    hasUnanalyzedChanges = true
                )
            } else {
                current
            }
        }
        if (markerFound) scheduleAutoSave()
    }

    /**
     * 2D peak pin drag updating BOTH wavenumber (X) and calibrated relative intensity (Y).
     */
    fun onMarkerDrag2D(markerId: String, newNormX: Float, newNormY: Float) {
        val cal = _calibration.value
        val cal2d = _digitizerUiState.value.calibration2D
        val clampedX = newNormX.coerceIn(0f, 1f)
        val clampedY = newNormY.coerceIn(0.02f, 0.97f)
        val relInt = IrSplineEngine.calculateRelativeIntensity(
            point = NormalizedPoint(clampedX, clampedY),
            axis = cal,
            cal2d = cal2d
        )
        _markerYPositions.update { it + (markerId to clampedY) }
        var markerFound = false
        _digitizerUiState.update { current ->
            val updated = current.markers.map { marker ->
                if (marker.id == markerId) {
                    markerFound = true
                    val wn = IrSplineEngine.calculateWavenumber2D(
                        point = NormalizedPoint(clampedX, clampedY),
                        axis = cal,
                        cal2d = cal2d
                    )
                    marker.copy(
                        normalizedX = clampedX,
                        wavenumber = wn,
                        transmission = relInt
                    )
                } else marker
            }
            if (markerFound) {
                current.copy(markers = updated, hasUnanalyzedChanges = true)
            } else current
        }
        if (markerFound) scheduleAutoSave()
    }

    fun moveMarker(markerId: String, newNormalizedX: Float) {
        onMarkerDrag(markerId, newNormalizedX)
    }

    // --- 2D Y-Axis Calibration, Freehand Trace & Spline Node Editing ---

    fun setYAxisMode(mode: String) {
        val normalized = if (mode == "Abs") "Abs" else "%T"
        val cur = _digitizerUiState.value.calibration2D
        if (cur.yAxisMode == normalized) return
        val newCal2d = cur.copy(
            yAxisMode = normalized,
            yMin = 0f,
            yMaxVal = if (normalized == "Abs") 2.0f else 100f
        )
        _digitizerUiState.update { it.copy(calibration2D = newCal2d) }
        _activeProfileId.value?.let { activeId ->
            _profiles.update { list ->
                list.map { if (it.id == activeId) it.copy(yAxisMode = normalized) else it }
            }
        }
        scheduleAutoSave()
    }

    fun updateCalibration2D(cal2d: IrCalibration2D) {
        val safeYMax = if (cal2d.yMaxVal <= cal2d.yMin) cal2d.yMin + (if (cal2d.isTransmittance) 10f else 0.5f) else cal2d.yMaxVal
        val cleaned = cal2d.copy(
            yMaxVal = safeYMax,
            yMaxAnchorX = cal2d.yMaxAnchorX.coerceIn(0.001f, 0.999f),
            yMaxAnchorY = cal2d.yMaxAnchorY.coerceIn(0.01f, 0.95f)
        )
        _digitizerUiState.update { it.copy(calibration2D = cleaned) }
        scheduleAutoSave()
    }

    fun startTraceStroke(point: NormalizedPoint) {
        _digitizerUiState.update {
            it.copy(
                activeTraceStroke = listOf(point),
                selectedNodeId = null
            )
        }
    }

    fun appendTraceStroke(point: NormalizedPoint) {
        _digitizerUiState.update { current ->
            val stroke = current.activeTraceStroke
            if (stroke.isNotEmpty()) {
                val last = stroke.last()
                val dx = point.x - last.x
                val dy = point.y - last.y
                if (dx * dx + dy * dy < 0.000016f) return@update current
            }
            current.copy(activeTraceStroke = stroke + point)
        }
    }

    fun cancelTraceStroke() {
        _digitizerUiState.update { it.copy(activeTraceStroke = emptyList()) }
    }

    fun finishTraceStroke(): Int {
        val current = _digitizerUiState.value
        val stroke = current.activeTraceStroke
        if (stroke.size < 3) {
            _digitizerUiState.update { it.copy(activeTraceStroke = emptyList()) }
            return 0
        }
        val nodes = IrSplineEngine.simplifyAndResampleTrace(
            rawPoints = stroke,
            axis = _calibration.value,
            cal2d = current.calibration2D,
            targetMinNodes = 25,
            targetMaxNodes = 45
        )
        _digitizerUiState.update {
            it.copy(
                controlNodes = if (nodes.size >= 2) nodes else it.controlNodes,
                activeTraceStroke = emptyList(),
                selectedNodeId = null
            )
        }
        if (nodes.size >= 6) {
            _matchSourceMode.value = FtirMatchSourceMode.TRACED_CURVE_HQI
        }
        if (nodes.size >= 2) {
            scheduleAutoSave()
        }
        return nodes.size
    }

    fun selectControlNode(nodeId: String?) {
        _digitizerUiState.update { it.copy(selectedNodeId = nodeId) }
    }

    fun moveControlNode(nodeId: String, point: NormalizedPoint) {
        val clamped = NormalizedPoint(point.x.coerceIn(0.005f, 0.995f), point.y.coerceIn(0.01f, 0.98f))
        _digitizerUiState.update { current ->
            val updated = current.controlNodes.map { node ->
                if (node.id == nodeId) node.copy(x = clamped.x, y = clamped.y) else node
            }.sortedBy { it.x }
            current.copy(controlNodes = updated)
        }
        scheduleAutoSave()
    }

    fun insertNodeOnCurve(point: NormalizedPoint) {
        val newNode = IrControlNode(
            x = point.x.coerceIn(0.005f, 0.995f),
            y = point.y.coerceIn(0.01f, 0.98f)
        )
        _digitizerUiState.update { current ->
            current.copy(
                controlNodes = (current.controlNodes + newNode).sortedBy { it.x },
                selectedNodeId = newNode.id
            )
        }
        scheduleAutoSave()
    }

    fun deleteSelectedNode() {
        val targetId = _digitizerUiState.value.selectedNodeId ?: return
        _digitizerUiState.update { current ->
            if (current.controlNodes.size <= 2) return@update current
            current.copy(
                controlNodes = current.controlNodes.filterNot { it.id == targetId },
                selectedNodeId = null
            )
        }
        scheduleAutoSave()
    }

    fun clearTracedCurve() {
        _digitizerUiState.update {
            it.copy(
                controlNodes = emptyList(),
                activeTraceStroke = emptyList(),
                selectedNodeId = null
            )
        }
        if (_matchSourceMode.value == FtirMatchSourceMode.TRACED_CURVE_HQI) {
            _matchSourceMode.value = FtirMatchSourceMode.PHOTO_PINS
        }
        scheduleAutoSave()
    }

    /**
     * Automatically populates Tab 1's 2D peak pins from the current traced spline curve.
     */
    fun autoExtractPeaksFromTrace(): Int {
        val state = _digitizerUiState.value
        if (state.controlNodes.size < 4) return 0
        val cal = _calibration.value
        val cal2d = state.calibration2D
        val extracted = IrSplineEngine.autoExtractPeaksFromTrace(
            nodes = state.controlNodes,
            axis = cal,
            cal2d = cal2d
        )
        if (extracted.isEmpty()) return 0

        val newMarkers = extracted.mapIndexed { idx, pk ->
            IrMarker(
                normalizedX = pk.normX,
                wavenumber = pk.wavenumber,
                isSelected = idx == 0,
                transmission = pk.relativeIntensity
            )
        }
        val newYMap = newMarkers.zip(extracted).associate { (m, pk) -> m.id to pk.normY }
        _markerYPositions.value = newYMap
        _markerNotes.value = emptyMap()
        val matches = repository.matchMarkers(newMarkers, state.toleranceCm)
            .sortedByDescending { it.marker.wavenumber }
        val firstId = newMarkers.firstOrNull()?.id
        _digitizerUiState.update { current ->
            current.copy(
                markers = newMarkers,
                peakMatches = matches.map { m -> m.copy(marker = m.marker.copy(isSelected = m.marker.id == firstId)) },
                selectedMarkerId = firstId,
                selectedPeakId = firstId,
                selectedCalibrationPin = null,
                hasUnanalyzedChanges = false
            )
        }
        scheduleAutoSave()
        return newMarkers.size
    }

    fun addMarker(point: NormalizedPoint) {
        val cal = _calibration.value
        val cal2d = _digitizerUiState.value.calibration2D
        val clampedY = point.y.coerceIn(0.02f, 0.97f)
        val relInt = IrSplineEngine.calculateRelativeIntensity(
            point = NormalizedPoint(point.x, clampedY),
            axis = cal,
            cal2d = cal2d
        )
        val newMarker = IrCalibrationEngine.createMarker(
            normalizedX = point.x,
            calibration = cal,
            isSelected = true
        ).copy(transmission = relInt)
        _markerYPositions.update { it + (newMarker.id to clampedY) }
        _digitizerUiState.update { current ->
            val updated = current.markers.map { it.copy(isSelected = false) } + newMarker
            current.copy(
                markers = updated,
                selectedMarkerId = newMarker.id,
                selectedPeakId = newMarker.id,
                selectedCalibrationPin = null,
                hasUnanalyzedChanges = true
            )
        }
        scheduleAutoSave()
    }

    fun updateMarkerNote(markerId: String, note: String) {
        val trimmed = note.trim()
        _markerNotes.update { current ->
            if (trimmed.isEmpty()) current - markerId else current + (markerId to trimmed)
        }
        scheduleAutoSave()
    }

    fun addMarkerAtWavenumber(wavenumber: Float) {
        val cal = _calibration.value
        val normX = IrCalibrationEngine.calculateNormalizedX(wavenumber, cal)
        addMarker(NormalizedPoint(normX, cal.baselineYAt(normX)))
        _selectedTab.value = 0 // Switch to digitizer tab
    }

    fun selectMarker(markerId: String?) {
        val cleanId = markerId?.takeIf { it.isNotBlank() }
        _digitizerUiState.update { current ->
            val updated = current.markers.map { marker ->
                marker.copy(isSelected = marker.id == cleanId)
            }
            val updatedMatches = current.peakMatches.map { match ->
                match.copy(marker = match.marker.copy(isSelected = match.marker.id == cleanId))
            }
            current.copy(
                markers = updated,
                peakMatches = updatedMatches,
                selectedMarkerId = cleanId,
                selectedPeakId = cleanId,
                selectedCalibrationPin = if (cleanId != null) null else current.selectedCalibrationPin
            )
        }
    }

    fun selectCalibrationPin(pinType: CalibrationPinType?) {
        _digitizerUiState.update { current ->
            val updatedMarkers = if (pinType != null) {
                current.markers.map { it.copy(isSelected = false) }
            } else {
                current.markers
            }
            current.copy(
                selectedCalibrationPin = pinType,
                selectedMarkerId = if (pinType != null) null else current.selectedMarkerId,
                selectedPeakId = if (pinType != null) null else current.selectedPeakId,
                markers = updatedMarkers
            )
        }
    }

    fun nudgeCalibrationPin(pinType: CalibrationPinType, delta: Int) {
        val currentCal = _calibration.value
        val step = 0.001f * delta
        val newCal = when (pinType) {
            CalibrationPinType.START -> {
                val maxLimit = (currentCal.midAnchor?.normalizedX ?: currentCal.endAnchor.normalizedX) - 0.01f
                val newNormX = (currentCal.startAnchor.normalizedX + step).coerceIn(0.001f, maxLimit)
                currentCal.copy(startAnchor = currentCal.startAnchor.copy(normalizedX = newNormX))
            }
            CalibrationPinType.END -> {
                val minLimit = (currentCal.midAnchor?.normalizedX ?: currentCal.startAnchor.normalizedX) + 0.01f
                val newNormX = (currentCal.endAnchor.normalizedX + step).coerceIn(minLimit, 0.999f)
                currentCal.copy(endAnchor = currentCal.endAnchor.copy(normalizedX = newNormX))
            }
            CalibrationPinType.MID -> {
                val mid = currentCal.midAnchor ?: return
                val minLimit = currentCal.startAnchor.normalizedX + 0.01f
                val maxLimit = currentCal.endAnchor.normalizedX - 0.01f
                val newNormX = (mid.normalizedX + step).coerceIn(minLimit, maxLimit)
                currentCal.copy(midAnchor = mid.copy(normalizedX = newNormX))
            }
        }
        updateCalibration(newCal)
    }

    fun selectPeak(peakId: String?) {
        selectMarker(peakId)
    }

    fun nudgeSelectedPeak(delta: Int) {
        val selectedId = _digitizerUiState.value.selectedPeakId
            ?: _digitizerUiState.value.selectedMarkerId
            ?: return
        nudgeMarkerWavenumber(selectedId, delta.toFloat())
    }

    fun removeSelectedPeak() {
        val selectedId = _digitizerUiState.value.selectedPeakId
            ?: _digitizerUiState.value.selectedMarkerId
            ?: return
        deleteMarker(selectedId)
    }

    fun updatePeakPosition(peakId: String, newWavenumber: Float) {
        val clampedWn = newWavenumber.coerceIn(400f, 4000f)
        val cal = _calibration.value
        val newNormX = IrCalibrationEngine.calculateNormalizedX(clampedWn, cal).coerceIn(0f, 1f)
        var markerFound = false
        _digitizerUiState.update { current ->
            val updated = current.markers.map { marker ->
                if (marker.id == peakId) {
                    markerFound = true
                    marker.copy(
                        normalizedX = newNormX,
                        wavenumber = clampedWn
                    )
                } else {
                    marker
                }
            }
            if (markerFound) {
                current.copy(
                    markers = updated,
                    hasUnanalyzedChanges = true
                )
            } else {
                current
            }
        }
        if (markerFound) scheduleAutoSave()
    }

    fun nudgeMarkerWavenumber(markerId: String, deltaCm: Float) {
        val cal = _calibration.value
        var markerFound = false
        _digitizerUiState.update { current ->
            val updated = current.markers.map { marker ->
                if (marker.id == markerId) {
                    markerFound = true
                    val currentWn = marker.wavenumber
                    val newWn = (currentWn + deltaCm).coerceIn(400f, 4000f)
                    val newNormX = IrCalibrationEngine.calculateNormalizedX(newWn, cal)
                    marker.copy(
                        normalizedX = newNormX.coerceIn(0f, 1f),
                        wavenumber = newWn
                    )
                } else {
                    marker
                }
            }
            if (markerFound) {
                current.copy(
                    markers = updated,
                    hasUnanalyzedChanges = true
                )
            } else {
                current
            }
        }
        if (markerFound) scheduleAutoSave()
    }

    fun deleteMarker(markerId: String) {
        _markerYPositions.update { it - markerId }
        _markerNotes.update { it - markerId }
        _digitizerUiState.update { current ->
            val remaining = current.markers.filterNot { it.id == markerId }
            val isCurrentSelected = (current.selectedMarkerId == markerId || current.selectedPeakId == markerId)
            val newSelectedId = if (isCurrentSelected) null else current.selectedMarkerId
            val filteredMatches = current.peakMatches.filterNot { it.marker.id == markerId }
            current.copy(
                markers = remaining,
                peakMatches = filteredMatches,
                selectedMarkerId = newSelectedId,
                selectedPeakId = newSelectedId,
                hasUnanalyzedChanges = remaining.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    fun clearAllMarkers() {
        _markerYPositions.value = emptyMap()
        _markerNotes.value = emptyMap()
        _digitizerUiState.update { current ->
            current.copy(
                markers = emptyList(),
                peakMatches = emptyList(),
                selectedMarkerId = null,
                selectedPeakId = null,
                hasUnanalyzedChanges = false
            )
        }
        scheduleAutoSave()
    }

    fun setTolerance(tolerance: Float) {
        val clamped = tolerance.coerceIn(5f, 100f)
        _digitizerUiState.update { current ->
            current.copy(
                toleranceCm = clamped,
                hasUnanalyzedChanges = current.markers.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    fun analyzeIdentifiedPeaks() {
        val state = _digitizerUiState.value
        val activeMarkers = state.markers
        val tol = state.toleranceCm

        if (activeMarkers.isEmpty()) {
            _digitizerUiState.update { it.copy(peakMatches = emptyList(), hasUnanalyzedChanges = false) }
            return
        }

        val matches = activeMarkers.map { marker ->
            val matchedGroups = repository.findMatches(marker.wavenumber, tol)
            IrPeakMatch(marker = marker, matchedGroups = matchedGroups)
        }.sortedByDescending { it.marker.wavenumber }

        _digitizerUiState.update { current ->
            current.copy(
                peakMatches = matches,
                hasUnanalyzedChanges = false
            )
        }
    }

    fun generateReportText(): String {
        val matches = _digitizerUiState.value.peakMatches
        val cal = _calibration.value
        val tol = _digitizerUiState.value.toleranceCm
        val profile = activeProfile.value
        val notesMap = _markerNotes.value
        return buildString {
            appendLine("=== FT-IR SPECTRUM DIGITIZER ANALYSIS REPORT ===")
            if (profile != null) {
                appendLine("Spectrum: ${profile.title}")
                appendLine("Conditions: ${profile.samplingMode} • ${profile.yAxisMode}")
                if (profile.notes.isNotBlank()) {
                    appendLine("Notes: ${profile.notes}")
                }
            }
            appendLine("Calibration Baseline: ${cal.startAnchor.wavenumber.roundToInt()} cm⁻¹ → ${cal.endAnchor.wavenumber.roundToInt()} cm⁻¹")
            if (cal.midAnchor != null) {
                appendLine("Piecewise Split Point: ${cal.midAnchor.wavenumber.roundToInt()} cm⁻¹")
            }
            appendLine("Tolerance Window: ±${tol.roundToInt()} cm⁻¹")
            appendLine("Total Pins Detected: ${_digitizerUiState.value.markers.size}")
            appendLine("Analyzed Peaks: ${matches.size}")
            appendLine()
            if (matches.isEmpty()) {
                if (_digitizerUiState.value.markers.isEmpty()) {
                    appendLine("No peak pins placed on the spectrum canvas.")
                } else {
                    appendLine("Peak pins placed (${_digitizerUiState.value.markers.size} pins). Tap 'Analyze Spectrum' to calculate matches.")
                    _digitizerUiState.value.markers.forEachIndexed { i, m ->
                        val note = notesMap[m.id]?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
                        appendLine("Pin #${i + 1}: ${m.wavenumber.roundToInt()} cm⁻¹$note")
                    }
                }
            } else {
                matches.forEachIndexed { index, match ->
                    val note = notesMap[match.marker.id]?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    appendLine(String.format(Locale.US, "Peak #%d: %d cm⁻¹%s", index + 1, match.marker.wavenumber.roundToInt(), note))
                    if (match.matchedGroups.isEmpty()) {
                        appendLine("  • Unassigned / Fingerprint region")
                    } else {
                        match.matchedGroups.forEach { group ->
                            appendLine("  • ${group.name} [${group.minWavenumber.toInt()}–${group.maxWavenumber.toInt()} cm⁻¹] (${group.intensity}): ${group.assignment}")
                        }
                    }
                    appendLine()
                }
            }
        }
    }

    private fun filterByCategory(list: List<IrFunctionalGroup>, category: String): List<IrFunctionalGroup> {
        return when (category) {
            "Carbonyl C=O" -> list.filter { it.name.contains("C=O") || it.assignment.contains("C=O") || it.minWavenumber in 1600f..1850f }
            "O–H & N–H", "O-H & N-H" -> list.filter {
                val normName = IrPeakLookupRepository.normalizeChemicalText(it.name)
                normName.contains("o-h") || normName.contains("n-h") || normName.contains("nh2") ||
                    normName.contains("alcohol") || normName.contains("amine")
            }
            "C–H", "C-H" -> list.filter {
                IrPeakLookupRepository.normalizeChemicalText(it.name).contains("c-h") ||
                    IrPeakLookupRepository.normalizeChemicalText(it.assignment).contains("c-h")
            }
            "Triple Bonds" -> list.filter { it.name.contains("C≡C") || it.name.contains("C≡N") || it.name.contains("Nitrile") || it.name.contains("Alkyne") }
            "Double Bonds" -> list.filter { it.name.contains("C=C") || it.name.contains("Alkene") || it.name.contains("Aromatic") }
            "Fingerprint" -> list.filter { it.maxWavenumber <= 1400f }
            else -> list
        }
    }

    companion object {
        private const val AUTO_SAVE_DEBOUNCE_MS = 300L
        private const val COMPOUND_MATCH_DEBOUNCE_MS = 80L
        const val MAX_ACTIVE_OVERLAYS = 2

        val irDatabase = IrPeakLookupRepository.defaultFunctionalGroups.map {
            IrPeak(
                functionalGroup = it.name,
                minWavenumber = it.minWavenumber.toInt(),
                maxWavenumber = it.maxWavenumber.toInt(),
                intensity = it.intensity,
                assignment = it.assignment
            )
        }
    }
}

/**
 * Active reference stick overlay queued from Tab 3 (`Compound Match`) onto Tab 1's canvas.
 */
data class FtirOverlayEntry(
    val compound: FtirReferenceCompound,
    val scoreLabel: String,
    val colorSlot: Int, // 0 = Emerald (#0F766E), 1 = Magenta (#C026D3)
    val isVisible: Boolean = true
)

typealias IrDigitizerViewModel = IrLookupViewModel

data class IrLookupUiState(
    val query: String = "",
    val results: List<IrPeak> = emptyList()
)

data class IrPeak(
    val functionalGroup: String,
    val minWavenumber: Int,
    val maxWavenumber: Int,
    val intensity: String,
    val assignment: String
)
