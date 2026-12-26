package com.example.ui.calculators.uvvis

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class UvVisBandGapViewModel @JvmOverloads constructor(
    application: Application = Application()
) : AndroidViewModel(application) {

    private val appContext: Context? = runCatching { application.applicationContext }.getOrNull()

    private val projectPrefs: SharedPreferences? = runCatching {
        appContext?.getSharedPreferences(UvVisProjectStorage.PREFS_NAME, Context.MODE_PRIVATE)
    }.getOrNull()

    private val filesDir: File? = runCatching { appContext?.filesDir }.getOrNull()

    /** Serialized IO dispatcher so image saves and deletes never race each other. */
    private val persistenceDispatcher = Dispatchers.IO.limitedParallelism(1)

    /** Independent scope so an in-flight PNG write finishes cleanly even if the user immediately navigates back. */
    private val persistenceScope = CoroutineScope(SupervisorJob() + persistenceDispatcher)

    private val projectGeneration = AtomicInteger(0)
    private var saveJob: Job? = null
    private var hasPendingSave: Boolean = false
    private var persistedImagePath: String? = null
    private var workspaceStore: UvVisWorkspaceStore? = null

    private val _uiState = MutableStateFlow(UvVisUiState())
    val uiState: StateFlow<UvVisUiState> = _uiState.asStateFlow()

    init {
        if (filesDir != null) {
            workspaceStore = UvVisWorkspaceStore(File(filesDir, UvVisWorkspaceStore.DIR_NAME))
            restoreWorkspaceOrLegacy()
        } else {
            restoreProject()
        }
    }

    override fun onCleared() {
        flushPendingSave()
        super.onCleared()
    }

    /** Ensures the multi-spectrum workspace store is initialized from Compose context. */
    fun initializeWorkspace(context: Context) {
        if (_uiState.value.isWorkspaceInitialized && workspaceStore != null) return
        val store = UvVisWorkspaceStore.fromContext(context)
        workspaceStore = store
        viewModelScope.launch {
            val loaded = withContext(persistenceDispatcher) {
                store.migrateFromLegacyIfNeeded(context)
                var index = store.loadIndex()
                if (index.profiles.isEmpty()) {
                    val sampleProfile = createDefaultSampleProfile()
                    index = UvVisWorkspaceIndex(
                        activeProfileId = sampleProfile.id,
                        profiles = listOf(sampleProfile)
                    )
                    store.saveIndex(index)
                }
                index
            }
            val active = loaded.profiles.firstOrNull { it.id == loaded.activeProfileId }
                ?: loaded.profiles.first()
            applyLoadedProfile(active, loaded.profiles)
        }
    }

    private fun restoreWorkspaceOrLegacy() {
        val store = workspaceStore ?: return
        val ctx = appContext
        if (!store.hasIndexFile() && ctx != null) {
            store.migrateFromLegacyIfNeeded(ctx)
        }
        val index = store.loadIndex()
        if (index.profiles.isEmpty()) {
            // Fall back to legacy restore if present (preserves existing behavior)
            restoreProject()
            if (_uiState.value.spectrumBitmap == null && !_uiState.value.isSampleLoaded) {
                val sample = createDefaultSampleProfile()
                val seeded = UvVisWorkspaceIndex(activeProfileId = sample.id, profiles = listOf(sample))
                store.saveIndex(seeded)
                applyLoadedProfile(sample, seeded.profiles)
            }
            return
        }
        val active = index.profiles.firstOrNull { it.id == index.activeProfileId }
            ?: index.profiles.first()
        applyLoadedProfile(active, index.profiles)
    }

    private fun createDefaultSampleProfile(): UvVisSpectrumProfile {
        val now = System.currentTimeMillis()
        return UvVisSpectrumProfile(
            id = UUID.randomUUID().toString(),
            title = "TiO₂ Reference (Sample)",
            yAxisQuantity = YAxisQuantity.ABSORBANCE.name,
            mediumOrSolvent = "Powder / DRS",
            notes = "Built-in synthetic anatase TiO₂ (~3.20 eV)",
            imageFileName = null,
            isSampleChart = true,
            calibration = defaultSampleCalibration(),
            controlNodes = emptyList(),
            peaks = emptyList(),
            peakToleranceNm = 15.0,
            transitionType = TaucTransitionType.DIRECT_ALLOWED.name,
            createdAtMillis = now,
            updatedAtMillis = now
        )
    }

    private fun defaultSampleCalibration(): UvVisCalibration2D = UvVisCalibration2D(
        origin = UvVisNormalizedPoint(
            UvVisSampleSpectrumGenerator.PLOT_LEFT_NORM,
            UvVisSampleSpectrumGenerator.PLOT_BOTTOM_NORM
        ),
        xMax = UvVisNormalizedPoint(
            UvVisSampleSpectrumGenerator.PLOT_RIGHT_NORM,
            UvVisSampleSpectrumGenerator.PLOT_BOTTOM_NORM
        ),
        yMax = UvVisNormalizedPoint(
            UvVisSampleSpectrumGenerator.PLOT_LEFT_NORM,
            UvVisSampleSpectrumGenerator.PLOT_TOP_NORM
        ),
        lambdaMinNm = UvVisSampleSpectrumGenerator.LAMBDA_MIN,
        lambdaMaxNm = UvVisSampleSpectrumGenerator.LAMBDA_MAX,
        yMin = UvVisSampleSpectrumGenerator.Y_MIN,
        yMaxVal = UvVisSampleSpectrumGenerator.Y_MAX
    )

    private fun applyLoadedProfile(
        profile: UvVisSpectrumProfile,
        allProfiles: List<UvVisSpectrumProfile>
    ) {
        val gen = projectGeneration.incrementAndGet()
        val qty = runCatching { YAxisQuantity.valueOf(profile.yAxisQuantity) }
            .getOrDefault(YAxisQuantity.ABSORBANCE)
        val transition = runCatching { TaucTransitionType.valueOf(profile.transitionType) }
            .getOrDefault(TaucTransitionType.DIRECT_ALLOWED)
        val store = workspaceStore
        val resolvedPath = if (!profile.isSampleChart && !profile.imageFileName.isNullOrBlank()) {
            store?.imageFile(profile.imageFileName)?.absolutePath
        } else null
        persistedImagePath = resolvedPath

        val nextNonce = _uiState.value.resetViewportNonce + 1
        _uiState.value = UvVisUiState(
            activeTab = UvVisTab.DIGITIZER,
            activeMode = if (profile.controlNodes.size >= 4) UvVisMode.ADJUST else UvVisMode.CALIBRATE,
            yAxisQuantity = qty,
            spectrumBitmap = null,
            isSampleLoaded = profile.isSampleChart,
            savedImagePath = resolvedPath,
            calibration = profile.calibration,
            controlNodes = profile.controlNodes,
            peaks = profile.peaks,
            peakToleranceNm = profile.peakToleranceNm,
            transitionType = transition,
            fitWindowLowEv = profile.fitWindowLowEv,
            fitWindowHighEv = profile.fitWindowHighEv,
            hasAutoFitRunForCurrentCurve = profile.hasAutoFitRunForCurrentCurve,
            isZoomToEdgeEnabled = profile.isZoomToEdgeEnabled,
            resetViewportNonce = nextNonce,
            activeProfileId = profile.id,
            savedProfiles = allProfiles.sortedByDescending { it.updatedAtMillis },
            saveStatus = "Saved",
            isWorkspaceInitialized = true,
            statusHint = if (profile.controlNodes.isNotEmpty()) {
                "Loaded \"${profile.title}\" (${profile.controlNodes.size} pts, ${profile.peaks.size} peaks)."
            } else {
                "Ready: drag calibration pins or switch to Trace."
            }
        )

        viewModelScope.launch {
            val bitmap = withContext(persistenceDispatcher) {
                if (profile.isSampleChart) {
                    runCatching { UvVisSampleSpectrumGenerator.generateSampleAbsorbanceBitmap() }.getOrNull()
                } else {
                    store?.loadImage(profile.imageFileName)
                }
            }
            if (projectGeneration.get() == gen && bitmap != null) {
                _uiState.update { cur ->
                    if (cur.activeProfileId == profile.id) {
                        cur.copy(spectrumBitmap = bitmap)
                    } else cur
                }
            }
        }
    }

    fun switchToSpectrum(profileId: String) {
        val current = _uiState.value
        if (current.activeProfileId == profileId) return
        flushPendingSave()
        val target = current.savedProfiles.firstOrNull { it.id == profileId } ?: return
        applyLoadedProfile(target, current.savedProfiles)
        val store = workspaceStore
        if (store != null) {
            persistenceScope.launch {
                store.saveIndex(
                    UvVisWorkspaceIndex(
                        activeProfileId = target.id,
                        profiles = _uiState.value.savedProfiles
                    )
                )
            }
        }
    }

    fun createNewSpectrum(
        title: String,
        quantity: YAxisQuantity,
        mediumOrSolvent: String,
        notes: String
    ) {
        flushPendingSave()
        val now = System.currentTimeMillis()
        val newProfile = UvVisSpectrumProfile(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { "Untitled UV-Vis Spectrum" },
            yAxisQuantity = quantity.name,
            mediumOrSolvent = mediumOrSolvent.trim().ifBlank {
                if (quantity == YAxisQuantity.REFLECTANCE) "Powder / DRS" else "Water"
            },
            notes = notes.trim(),
            imageFileName = null,
            isSampleChart = false,
            calibration = UvVisCalibration2D(
                lambdaMinNm = 200.0,
                lambdaMaxNm = 800.0,
                yMin = quantity.defaultMin,
                yMaxVal = quantity.defaultMax
            ),
            controlNodes = emptyList(),
            peaks = emptyList(),
            peakToleranceNm = 15.0,
            transitionType = TaucTransitionType.DIRECT_ALLOWED.name,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        val updatedList = (listOf(newProfile) + _uiState.value.savedProfiles)
            .sortedByDescending { it.updatedAtMillis }
        applyLoadedProfile(newProfile, updatedList)
        _uiState.update { it.copy(statusHint = "Created \"${newProfile.title}\". Tap Import or Sample to begin.") }
        val store = workspaceStore
        if (store != null) {
            persistenceScope.launch {
                store.saveIndex(UvVisWorkspaceIndex(activeProfileId = newProfile.id, profiles = updatedList))
            }
        }
    }

    fun updateSpectrumMetadata(
        profileId: String,
        title: String,
        quantity: YAxisQuantity,
        mediumOrSolvent: String,
        notes: String
    ) {
        val now = System.currentTimeMillis()
        val updatedList = _uiState.value.savedProfiles.map { profile ->
            if (profile.id == profileId) {
                val oldQty = runCatching { YAxisQuantity.valueOf(profile.yAxisQuantity) }
                    .getOrDefault(YAxisQuantity.ABSORBANCE)
                val isDefaultBounds =
                    profile.calibration.yMin == oldQty.defaultMin &&
                        profile.calibration.yMaxVal == oldQty.defaultMax
                val updatedCal = if (isDefaultBounds) {
                    profile.calibration.copy(yMin = quantity.defaultMin, yMaxVal = quantity.defaultMax)
                } else profile.calibration
                profile.copy(
                    title = title.trim().ifBlank { "Untitled UV-Vis Spectrum" },
                    yAxisQuantity = quantity.name,
                    mediumOrSolvent = mediumOrSolvent.trim().ifBlank {
                        if (quantity == YAxisQuantity.REFLECTANCE) "Powder / DRS" else "Water"
                    },
                    notes = notes.trim(),
                    calibration = updatedCal,
                    updatedAtMillis = now
                )
            } else profile
        }.sortedByDescending { it.updatedAtMillis }

        _uiState.update { current ->
            val activeUpdated = updatedList.firstOrNull { it.id == current.activeProfileId }
            if (profileId == current.activeProfileId && activeUpdated != null) {
                current.copy(
                    yAxisQuantity = quantity,
                    calibration = activeUpdated.calibration,
                    savedProfiles = updatedList,
                    hasAutoFitRunForCurrentCurve = if (current.yAxisQuantity != quantity) false else current.hasAutoFitRunForCurrentCurve,
                    saveStatus = "Saved"
                )
            } else {
                current.copy(savedProfiles = updatedList, saveStatus = "Saved")
            }
        }
        val store = workspaceStore
        if (store != null) {
            val activeId = _uiState.value.activeProfileId
            persistenceScope.launch {
                store.saveIndex(UvVisWorkspaceIndex(activeProfileId = activeId, profiles = updatedList))
            }
        }
    }

    fun deleteSpectrum(profileId: String) {
        val current = _uiState.value
        val toDelete = current.savedProfiles.firstOrNull { it.id == profileId } ?: return
        val remaining = current.savedProfiles.filterNot { it.id == profileId }
        val store = workspaceStore

        if (store != null && !toDelete.imageFileName.isNullOrBlank()) {
            persistenceScope.launch {
                store.deleteImage(toDelete.imageFileName)
            }
        }

        if (remaining.isEmpty()) {
            val fresh = createDefaultSampleProfile()
            val freshList = listOf(fresh)
            applyLoadedProfile(fresh, freshList)
            if (store != null) {
                persistenceScope.launch {
                    store.saveIndex(UvVisWorkspaceIndex(activeProfileId = fresh.id, profiles = freshList))
                }
            }
        } else if (current.activeProfileId == profileId) {
            val nextActive = remaining.first()
            applyLoadedProfile(nextActive, remaining)
            if (store != null) {
                persistenceScope.launch {
                    store.saveIndex(UvVisWorkspaceIndex(activeProfileId = nextActive.id, profiles = remaining))
                }
            }
        } else {
            _uiState.update { it.copy(savedProfiles = remaining) }
            if (store != null) {
                persistenceScope.launch {
                    store.saveIndex(
                        UvVisWorkspaceIndex(activeProfileId = current.activeProfileId, profiles = remaining)
                    )
                }
            }
        }
    }

    suspend fun loadThumbnailForProfile(profile: UvVisSpectrumProfile): Bitmap? {
        return withContext(persistenceDispatcher) {
            if (profile.isSampleChart) {
                runCatching { UvVisSampleSpectrumGenerator.generateSampleAbsorbanceBitmap(width = 360, height = 216) }.getOrNull()
            } else {
                workspaceStore?.loadThumbnail(profile.imageFileName, maxDim = 220)
            }
        }
    }

    private fun restoreProject() {
        val snapshot = UvVisProjectStorage.loadSnapshot(projectPrefs) ?: return
        val restoredBase = UvVisProjectStorage.applyToState(
            snapshot = snapshot,
            restoredBitmap = null,
            resolvedImagePath = snapshot.savedImagePath
        )
        persistedImagePath = snapshot.savedImagePath
        _uiState.value = restoredBase

        val gen = projectGeneration.get()
        when {
            snapshot.isSampleLoaded -> {
                viewModelScope.launch {
                    val bitmap = withContext(Dispatchers.Default) {
                        runCatching { UvVisSampleSpectrumGenerator.generateSampleAbsorbanceBitmap() }.getOrNull()
                    }
                    if (bitmap != null && projectGeneration.get() == gen) {
                        _uiState.update { current ->
                            current.copy(
                                spectrumBitmap = bitmap,
                                isSampleLoaded = true,
                                savedImagePath = null
                            )
                        }
                    }
                }
            }
            !snapshot.savedImagePath.isNullOrBlank() -> {
                val targetPath = snapshot.savedImagePath
                viewModelScope.launch {
                    val bitmap = withContext(persistenceDispatcher) {
                        UvVisProjectStorage.loadBitmapFromFile(targetPath)
                    }
                    if (projectGeneration.get() == gen) {
                        if (bitmap != null) {
                            persistedImagePath = targetPath
                            _uiState.update { current ->
                                current.copy(
                                    spectrumBitmap = bitmap,
                                    isSampleLoaded = false,
                                    savedImagePath = targetPath
                                )
                            }
                        } else {
                            persistedImagePath = null
                            _uiState.update { current ->
                                current.copy(
                                    spectrumBitmap = null,
                                    savedImagePath = null
                                )
                            }
                            persistSnapshotNow()
                        }
                    }
                }
            }
        }
    }

    private fun persistSnapshotNow() {
        saveJob?.cancel()
        saveJob = null
        hasPendingSave = false
        val state = _uiState.value

        if (projectPrefs != null) {
            val snapshot = UvVisProjectStorage.snapshotFromState(
                state = state,
                savedImagePath = if (state.isSampleLoaded) null else (state.savedImagePath ?: persistedImagePath)
            )
            UvVisProjectStorage.saveSnapshot(projectPrefs, snapshot)
        }

        val store = workspaceStore
        val activeId = state.activeProfileId
        if (store != null && activeId != null) {
            val now = System.currentTimeMillis()
            val updatedProfiles = state.savedProfiles.map { profile ->
                if (profile.id == activeId) {
                    val imgName = if (state.isSampleLoaded) {
                        null
                    } else {
                        state.savedImagePath?.let { File(it).name } ?: profile.imageFileName
                    }
                    profile.copy(
                        yAxisQuantity = state.yAxisQuantity.name,
                        imageFileName = imgName,
                        isSampleChart = state.isSampleLoaded,
                        calibration = state.calibration,
                        controlNodes = state.controlNodes,
                        peaks = state.peaks,
                        peakToleranceNm = state.peakToleranceNm,
                        transitionType = state.transitionType.name,
                        fitWindowLowEv = state.fitWindowLowEv,
                        fitWindowHighEv = state.fitWindowHighEv,
                        hasAutoFitRunForCurrentCurve = state.hasAutoFitRunForCurrentCurve,
                        isZoomToEdgeEnabled = state.isZoomToEdgeEnabled,
                        updatedAtMillis = now
                    )
                } else profile
            }.sortedByDescending { it.updatedAtMillis }

            _uiState.update { it.copy(savedProfiles = updatedProfiles, saveStatus = "Saved") }
            val indexSnapshot = UvVisWorkspaceIndex(
                activeProfileId = activeId,
                profiles = updatedProfiles
            )
            persistenceScope.launch {
                store.saveIndex(indexSnapshot)
            }
        }
    }

    private fun scheduleDebouncedSave(delayMs: Long = 300L) {
        if (projectPrefs == null && workspaceStore == null) return
        hasPendingSave = true
        _uiState.update { if (it.saveStatus != "Saving…") it.copy(saveStatus = "Saving…") else it }
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(delayMs)
            persistSnapshotNow()
        }
    }

    /** Flushes any debounced save immediately (call on Back, ON_STOP, or teardown). */
    fun flushPendingSave() {
        if (hasPendingSave) {
            persistSnapshotNow()
        }
    }

    fun selectTab(tab: UvVisTab) {
        val enteringTauc = tab == UvVisTab.TAUC_PLOT
        val shouldAutoFit = enteringTauc &&
            _uiState.value.canComputeBandGap &&
            !_uiState.value.hasAutoFitRunForCurrentCurve
        _uiState.update { it.copy(activeTab = tab) }
        if (shouldAutoFit) {
            runAutoFitLinearEdge()
        } else {
            persistSnapshotNow()
        }
    }

    fun selectMode(mode: UvVisMode) {
        val hint = when (mode) {
            UvVisMode.CALIBRATE -> "Drag the 3 orange pins to align Origin, X-Max, and Y-Max."
            UvVisMode.TRACE -> "Drag your finger smoothly along the UV-Vis spectrum curve."
            UvVisMode.ADJUST -> {
                if (_uiState.value.controlNodes.isEmpty()) {
                    "Switch to Trace and draw over the spectrum to generate control nodes."
                } else {
                    "Drag nodes to refine alignment or tap the curve to insert a new node."
                }
            }
            UvVisMode.PEAKS -> {
                if (_uiState.value.peaks.isEmpty()) {
                    "Tap any absorption peak (λmax) on the canvas, or use Find Peaks."
                } else {
                    "Tap to pin another λmax peak, or select a marker below to nudge."
                }
            }
        }
        _uiState.update {
            it.copy(
                activeMode = mode,
                selectedNodeId = if (mode == UvVisMode.ADJUST) it.selectedNodeId else null,
                selectedPeakId = if (mode == UvVisMode.PEAKS) it.selectedPeakId else null,
                statusHint = hint
            )
        }
        persistSnapshotNow()
    }

    fun selectYAxisQuantity(quantity: YAxisQuantity) {
        _uiState.update { current ->
            val oldQty = current.yAxisQuantity
            val isStillDefaultBounds =
                current.calibration.yMin == oldQty.defaultMin &&
                    current.calibration.yMaxVal == oldQty.defaultMax

            val updatedCal = if (isStillDefaultBounds) {
                current.calibration.copy(
                    yMin = quantity.defaultMin,
                    yMaxVal = quantity.defaultMax
                )
            } else {
                current.calibration
            }

            current.copy(
                yAxisQuantity = quantity,
                calibration = updatedCal,
                hasAutoFitRunForCurrentCurve = false,
                fitWindowLowEv = null,
                fitWindowHighEv = null,
                statusHint = "Y-axis set to ${quantity.chipLabel}."
            )
        }
        persistSnapshotNow()
    }

    fun loadSampleSpectrum() {
        val gen = projectGeneration.incrementAndGet()
        persistedImagePath = null
        val bitmap = UvVisSampleSpectrumGenerator.generateSampleAbsorbanceBitmap()
        _uiState.update {
            it.copy(
                spectrumBitmap = bitmap,
                isSampleLoaded = true,
                savedImagePath = null,
                yAxisQuantity = YAxisQuantity.ABSORBANCE,
                activeMode = UvVisMode.CALIBRATE,
                selectedCorner = CalibrationCorner.ORIGIN,
                calibration = UvVisCalibration2D(
                    origin = UvVisNormalizedPoint(
                        UvVisSampleSpectrumGenerator.PLOT_LEFT_NORM,
                        UvVisSampleSpectrumGenerator.PLOT_BOTTOM_NORM
                    ),
                    xMax = UvVisNormalizedPoint(
                        UvVisSampleSpectrumGenerator.PLOT_RIGHT_NORM,
                        UvVisSampleSpectrumGenerator.PLOT_BOTTOM_NORM
                    ),
                    yMax = UvVisNormalizedPoint(
                        UvVisSampleSpectrumGenerator.PLOT_LEFT_NORM,
                        UvVisSampleSpectrumGenerator.PLOT_TOP_NORM
                    ),
                    lambdaMinNm = UvVisSampleSpectrumGenerator.LAMBDA_MIN,
                    lambdaMaxNm = UvVisSampleSpectrumGenerator.LAMBDA_MAX,
                    yMin = UvVisSampleSpectrumGenerator.Y_MIN,
                    yMaxVal = UvVisSampleSpectrumGenerator.Y_MAX
                ),
                statusHint = "Sample TiO₂ UV-Vis spectrum loaded. Pins aligned to axes — tap Trace to draw.",
                controlNodes = emptyList(),
                activeTraceStroke = emptyList(),
                selectedNodeId = null,
                peaks = emptyList(),
                selectedPeakId = null,
                fitWindowLowEv = null,
                fitWindowHighEv = null,
                hasAutoFitRunForCurrentCurve = false,
                isZoomToEdgeEnabled = false
            )
        }
        persistSnapshotNow()
        if (filesDir != null) {
            persistenceScope.launch {
                if (projectGeneration.get() == gen) {
                    UvVisProjectStorage.deleteImageFile(filesDir)
                }
            }
        }
    }

    fun setImportedBitmap(bitmap: Bitmap) {
        val gen = projectGeneration.incrementAndGet()
        val expectedPath = UvVisProjectStorage.getImageFile(filesDir)?.absolutePath
        persistedImagePath = null
        _uiState.update {
            it.copy(
                spectrumBitmap = bitmap,
                isSampleLoaded = false,
                savedImagePath = null,
                activeMode = UvVisMode.CALIBRATE,
                selectedCorner = CalibrationCorner.ORIGIN,
                controlNodes = emptyList(),
                activeTraceStroke = emptyList(),
                selectedNodeId = null,
                peaks = emptyList(),
                selectedPeakId = null,
                fitWindowLowEv = null,
                fitWindowHighEv = null,
                hasAutoFitRunForCurrentCurve = false,
                isZoomToEdgeEnabled = false,
                statusHint = "Image imported. Drag the 3 orange pins onto your spectrum axes."
            )
        }
        persistSnapshotNow()

        val activeProfileId = _uiState.value.activeProfileId
        val store = workspaceStore
        if (store != null && activeProfileId != null) {
            persistenceScope.launch {
                val savedFileName = store.saveImage(activeProfileId, bitmap)
                if (savedFileName != null && projectGeneration.get() == gen) {
                    val savedPath = store.imageFile(savedFileName).absolutePath
                    persistedImagePath = savedPath
                    _uiState.update { current ->
                        if (projectGeneration.get() == gen && !current.isSampleLoaded) {
                            current.copy(savedImagePath = savedPath)
                        } else current
                    }
                    persistSnapshotNow()
                }
            }
        } else if (filesDir != null && expectedPath != null) {
            persistenceScope.launch {
                val savedPath = UvVisProjectStorage.saveBitmapToFile(filesDir, bitmap)
                if (savedPath != null && projectGeneration.get() == gen) {
                    persistedImagePath = savedPath
                    _uiState.update { current ->
                        if (projectGeneration.get() == gen && !current.isSampleLoaded) {
                            current.copy(savedImagePath = savedPath)
                        } else {
                            current
                        }
                    }
                    persistSnapshotNow()
                }
            }
        }
    }

    fun resetImage() {
        val gen = projectGeneration.incrementAndGet()
        persistedImagePath = null
        _uiState.update { current ->
            current.copy(
                spectrumBitmap = null,
                isSampleLoaded = false,
                savedImagePath = null,
                activeMode = UvVisMode.CALIBRATE,
                isZoomPanLocked = false,
                controlNodes = emptyList(),
                activeTraceStroke = emptyList(),
                selectedNodeId = null,
                peaks = emptyList(),
                selectedPeakId = null,
                fitWindowLowEv = null,
                fitWindowHighEv = null,
                hasAutoFitRunForCurrentCurve = false,
                isZoomToEdgeEnabled = false,
                calibration = UvVisCalibration2D(
                    lambdaMinNm = current.calibration.lambdaMinNm,
                    lambdaMaxNm = current.calibration.lambdaMaxNm,
                    yMin = current.yAxisQuantity.defaultMin,
                    yMaxVal = current.yAxisQuantity.defaultMax
                ),
                statusHint = "Image cleared. Tap Sample or Import to begin."
            )
        }
        persistSnapshotNow()
        if (filesDir != null) {
            persistenceScope.launch {
                if (projectGeneration.get() == gen) {
                    UvVisProjectStorage.deleteImageFile(filesDir)
                }
            }
        }
    }

    /** Completely closes the active project, deletes persisted state/image, and returns to Tab 1. */
    fun closeProject() {
        projectGeneration.incrementAndGet()
        saveJob?.cancel()
        saveJob = null
        hasPendingSave = false
        persistedImagePath = null

        val nextNonce = _uiState.value.resetViewportNonce + 1
        _uiState.value = UvVisUiState(resetViewportNonce = nextNonce)

        UvVisProjectStorage.clearSnapshot(projectPrefs)
        if (filesDir != null) {
            persistenceScope.launch {
                UvVisProjectStorage.deleteImageFile(filesDir)
            }
        }
    }

    fun toggleZoomPanLock() {
        _uiState.update {
            val next = !it.isZoomPanLocked
            it.copy(
                isZoomPanLocked = next,
                statusHint = if (next) "Zoom & pan locked." else "Zoom & pan unlocked."
            )
        }
        persistSnapshotNow()
    }

    fun selectCorner(corner: CalibrationCorner?) {
        _uiState.update { it.copy(selectedCorner = corner) }
        persistSnapshotNow()
    }

    fun moveCalibrationPin(corner: CalibrationCorner, targetNorm: UvVisNormalizedPoint) {
        _uiState.update { current ->
            current.copy(
                selectedCorner = corner,
                calibration = current.calibration.withMovedPin(corner, targetNorm),
                hasAutoFitRunForCurrentCurve = false
            )
        }
        scheduleDebouncedSave()
    }

    /** Updates an axis bound with validation; returns an error message or null if accepted. */
    fun updateAxisBound(field: AxisBoundField, rawValue: String): String? {
        val parsed = rawValue.trim().toDoubleOrNull()
        if (parsed == null || !parsed.isFinite()) {
            return "Please enter a valid number."
        }

        val current = _uiState.value.calibration
        val updated = when (field) {
            AxisBoundField.LAMBDA_MIN -> {
                if (parsed <= 0.0) return "Wavelength must be greater than 0 nm."
                if (parsed >= current.lambdaMaxNm) return "λ Min must be less than λ Max."
                current.copy(lambdaMinNm = parsed)
            }
            AxisBoundField.LAMBDA_MAX -> {
                if (parsed <= current.lambdaMinNm) return "λ Max must be greater than λ Min."
                current.copy(lambdaMaxNm = parsed)
            }
            AxisBoundField.Y_MIN -> {
                if (parsed >= current.yMaxVal) return "Y Min must be less than Y Max."
                current.copy(yMin = parsed)
            }
            AxisBoundField.Y_MAX -> {
                if (parsed <= current.yMin) return "Y Max must be greater than Y Min."
                current.copy(yMaxVal = parsed)
            }
        }

        _uiState.update {
            it.copy(
                calibration = updated,
                hasAutoFitRunForCurrentCurve = false,
                fitWindowLowEv = null,
                fitWindowHighEv = null,
                statusHint = null
            )
        }
        persistSnapshotNow()
        return null
    }

    // =========================================================================
    // Step 2: Freehand Tracing & Spline Control Node Adjustment
    // =========================================================================

    fun startFreehandTrace(point: UvVisNormalizedPoint) {
        _uiState.update {
            it.copy(
                activeTraceStroke = listOf(point),
                selectedNodeId = null,
                statusHint = "Tracing curve… lift finger to generate control nodes."
            )
        }
    }

    fun appendFreehandTrace(point: UvVisNormalizedPoint) {
        _uiState.update { current ->
            val last = current.activeTraceStroke.lastOrNull()
            if (last != null) {
                val du = point.u - last.u
                val dv = point.v - last.v
                if (du * du + dv * dv < 0.00001f) return@update current
            }
            current.copy(activeTraceStroke = current.activeTraceStroke + point)
        }
    }

    fun cancelFreehandTrace() {
        _uiState.update { current ->
            if (current.activeTraceStroke.isEmpty()) current
            else current.copy(activeTraceStroke = emptyList())
        }
    }

    fun finishFreehandTrace() {
        val current = _uiState.value
        val stroke = current.activeTraceStroke
        if (stroke.size < 2) {
            _uiState.update { it.copy(activeTraceStroke = emptyList()) }
            return
        }

        val nodes = UvVisSplineEngine.simplifyAndResampleTrace(
            rawPoints = stroke,
            calibration = current.calibration,
            targetMinNodes = 12,
            targetMaxNodes = 18
        )

        if (nodes.size < 2) {
            _uiState.update {
                it.copy(
                    activeTraceStroke = emptyList(),
                    statusHint = "Trace a wider horizontal line across the calibrated spectrum plot."
                )
            }
            return
        }

        // Automatically switch to Adjust mode once converted to draggable control nodes
        _uiState.update {
            it.copy(
                controlNodes = nodes,
                activeTraceStroke = emptyList(),
                selectedNodeId = null,
                activeMode = UvVisMode.ADJUST,
                fitWindowLowEv = null,
                fitWindowHighEv = null,
                hasAutoFitRunForCurrentCurve = false,
                statusHint = "${nodes.size} control nodes generated. Drag any node to align, or tap the curve to add one."
            )
        }
        persistSnapshotNow()
    }

    fun selectNode(nodeId: String?) {
        _uiState.update { it.copy(selectedNodeId = nodeId) }
        persistSnapshotNow()
    }

    fun moveControlNode(nodeId: String, targetNorm: UvVisNormalizedPoint) {
        _uiState.update { current ->
            val list = current.controlNodes
            val idx = list.indexOfFirst { it.id == nodeId }
            if (idx == -1) return@update current

            val minGapU = 0.006f
            val minU = if (idx > 0) (list[idx - 1].point.u + minGapU) else 0f
            val maxU = if (idx < list.lastIndex) (list[idx + 1].point.u - minGapU) else 1f
            val clampedU = targetNorm.u.coerceIn(minU.coerceAtMost(maxU), maxU.coerceAtLeast(minU)).coerceIn(0f, 1f)
            val clampedV = targetNorm.v.coerceIn(0f, 1f)

            val updated = list.toMutableList()
            updated[idx] = updated[idx].copy(point = UvVisNormalizedPoint(clampedU, clampedV))
            current.copy(
                controlNodes = updated,
                selectedNodeId = nodeId,
                hasAutoFitRunForCurrentCurve = false
            )
        }
        scheduleDebouncedSave()
    }

    fun insertNodeOnCurve(tapNorm: UvVisNormalizedPoint): Boolean {
        val current = _uiState.value
        val insertion = UvVisSplineEngine.findCurveInsertionPoint(tapNorm, current.controlNodes) ?: return false

        // Avoid inserting directly on top of an existing node
        val tooClose = current.controlNodes.any { node ->
            val du = node.point.u - insertion.u
            val dv = node.point.v - insertion.v
            du * du + dv * dv < 0.00025f
        }
        if (tooClose) return false

        val newNode = UvVisControlNode(point = insertion)
        val updated = (current.controlNodes + newNode).sortedBy { it.point.u }
        _uiState.update {
            it.copy(
                controlNodes = updated,
                selectedNodeId = newNode.id,
                hasAutoFitRunForCurrentCurve = false,
                statusHint = "Inserted node #${updated.indexOf(newNode) + 1} (${updated.size} total)."
            )
        }
        persistSnapshotNow()
        return true
    }

    /** Tiny directional micro-nudge for precise node alignment. */
    fun nudgeSelectedNode(stepXSign: Int, stepYSign: Int) {
        val current = _uiState.value
        val node = current.selectedNode ?: return
        val cal = current.calibration
        val xSpan = (cal.xMax.u - cal.origin.u).coerceAtLeast(0.1f)
        val ySpan = (cal.origin.v - cal.yMax.v).coerceAtLeast(0.1f)

        val stepU = stepXSign * (xSpan / 240f)
        // Screen/bitmap v grows downward, so "up" (positive Y) subtracts from v
        val stepV = -stepYSign * (ySpan / 200f)

        moveControlNode(
            node.id,
            UvVisNormalizedPoint(node.point.u + stepU, node.point.v + stepV)
        )
    }

    fun deleteSelectedNode(): Boolean {
        val current = _uiState.value
        val targetId = current.selectedNodeId ?: return false
        if (current.controlNodes.size <= 3) {
            _uiState.update { it.copy(statusHint = "At least 3 control nodes are required for a smooth curve.") }
            return false
        }
        val idx = current.controlNodes.indexOfFirst { it.id == targetId }
        if (idx == -1) return false
        val updated = current.controlNodes.filterNot { it.id == targetId }
        val nextSel = updated.getOrNull(idx.coerceAtMost(updated.lastIndex))?.id
        _uiState.update {
            it.copy(
                controlNodes = updated,
                selectedNodeId = nextSel,
                hasAutoFitRunForCurrentCurve = false,
                statusHint = "Deleted node (${updated.size} remaining)."
            )
        }
        persistSnapshotNow()
        return true
    }

    fun clearCurve() {
        _uiState.update { current ->
            current.copy(
                controlNodes = emptyList(),
                activeTraceStroke = emptyList(),
                selectedNodeId = null,
                fitWindowLowEv = null,
                fitWindowHighEv = null,
                hasAutoFitRunForCurrentCurve = false,
                isZoomToEdgeEnabled = false,
                activeMode = if (current.spectrumBitmap != null) UvVisMode.TRACE else current.activeMode,
                statusHint = "Curve cleared. Drag across the spectrum to trace again."
            )
        }
        persistSnapshotNow()
    }

    /** Ready for Step 3: converts any normalized bitmap coordinate into (wavelengthNm, yValue). */
    fun normalizedToData(point: UvVisNormalizedPoint): UvVisDataPoint? {
        return _uiState.value.calibration.normalizedToData(point.u, point.v)
    }

    /** Densely samples ~160–200 calibrated (wavelengthNm, yValue) points along the spline. */
    fun getSampledCalibratedCurve(targetPointCount: Int = 180): List<UvVisDataPoint> {
        val state = _uiState.value
        return UvVisSplineEngine.sampleCalibratedCurve(
            nodes = state.controlNodes,
            calibration = state.calibration,
            targetPointCount = targetPointCount
        )
    }

    // =========================================================================
    // Peaks Mode: Manual Pinning, Auto-Find, Nudge & Delete
    // =========================================================================

    fun addPeakAtNormalized(point: UvVisNormalizedPoint, note: String = ""): UvVisPeak? {
        val data = _uiState.value.calibration.normalizedToData(point.u, point.v) ?: return null
        if (!data.wavelengthNm.isFinite() || data.wavelengthNm <= 0.0 || !data.yValue.isFinite()) return null
        return addPeakAtData(data.wavelengthNm, data.yValue, note)
    }

    fun addPeakAtData(wavelengthNm: Double, yValue: Double, note: String = ""): UvVisPeak {
        val newPeak = UvVisPeak(
            wavelengthNm = wavelengthNm,
            yValue = yValue,
            note = note
        )
        _uiState.update { current ->
            val updated = (current.peaks + newPeak).sortedBy { it.wavelengthNm }
            current.copy(
                peaks = updated,
                selectedPeakId = newPeak.id,
                statusHint = String.format(
                    Locale.US,
                    "Pinned %.1f nm (%.2f eV).",
                    newPeak.wavelengthNm,
                    newPeak.photonEnergyEv
                )
            )
        }
        persistSnapshotNow()
        return newPeak
    }

    /** Pins a reference wavelength from the UV-Vis Library directly onto the Digitizer canvas. */
    fun pinLibraryPeakToCanvas(wavelengthNm: Double, note: String) {
        val current = _uiState.value
        val cal = current.calibration
        // Interpolate Y from traced curve if available; otherwise place near 70% height (or 30% for %T/%R)
        val sampled = if (current.controlNodes.size >= 4) getSampledCalibratedCurve() else emptyList()
        val yValue = if (sampled.isNotEmpty()) {
            sampled.minByOrNull { abs(it.wavelengthNm - wavelengthNm) }?.yValue
                ?: ((cal.yMin + cal.yMaxVal) * 0.65)
        } else {
            val frac = if (current.yAxisQuantity == YAxisQuantity.ABSORBANCE) 0.68 else 0.30
            cal.yMin + frac * (cal.yMaxVal - cal.yMin)
        }
        val clampedLambda = wavelengthNm.coerceAtLeast(1.0)
        val newPeak = UvVisPeak(wavelengthNm = clampedLambda, yValue = yValue, note = note)
        _uiState.update { state ->
            val updated = (state.peaks + newPeak).sortedBy { it.wavelengthNm }
            state.copy(
                activeTab = UvVisTab.DIGITIZER,
                activeMode = UvVisMode.PEAKS,
                peaks = updated,
                selectedPeakId = newPeak.id,
                statusHint = String.format(Locale.US, "Pinned %s (%.0f nm) onto spectrum.", note, clampedLambda)
            )
        }
        persistSnapshotNow()
    }

    fun autoFindPeaks(): Int {
        val current = _uiState.value
        if (current.controlNodes.size < 4) {
            _uiState.update {
                it.copy(statusHint = "Trace the spectrum curve first to auto-detect λmax peaks.")
            }
            return 0
        }
        val sampled = getSampledCalibratedCurve(targetPointCount = 200)
        val detected = detectPeaksFromCurve(sampled, current.yAxisQuantity)
        _uiState.update { state ->
            state.copy(
                activeMode = UvVisMode.PEAKS,
                peaks = detected,
                selectedPeakId = detected.firstOrNull()?.id,
                statusHint = if (detected.isEmpty()) {
                    "No prominent peaks detected along the traced curve."
                } else {
                    "Detected ${detected.size} peak${if (detected.size == 1) "" else "s"} along the curve."
                }
            )
        }
        persistSnapshotNow()
        return detected.size
    }

    fun selectPeak(peakId: String?) {
        _uiState.update { it.copy(selectedPeakId = peakId) }
    }

    fun nudgeSelectedPeak(deltaNm: Double) {
        val current = _uiState.value
        val targetId = current.selectedPeakId ?: return
        val cal = current.calibration
        val sampled = if (current.controlNodes.size >= 4) getSampledCalibratedCurve(200) else emptyList()
        _uiState.update { state ->
            val updated = state.peaks.map { peak ->
                if (peak.id == targetId) {
                    val nextLambda = (peak.wavelengthNm + deltaNm).coerceAtLeast(100.0)
                    val snappedY = if (sampled.isNotEmpty()) {
                        val nearest = sampled.minByOrNull { abs(it.wavelengthNm - nextLambda) }
                        if (nearest != null && abs(nearest.wavelengthNm - nextLambda) <= 25.0) nearest.yValue else peak.yValue
                    } else peak.yValue
                    peak.copy(
                        wavelengthNm = nextLambda.coerceIn(minOf(cal.lambdaMinNm, cal.lambdaMaxNm) - 50.0, maxOf(cal.lambdaMinNm, cal.lambdaMaxNm) + 50.0).coerceAtLeast(100.0),
                        yValue = snappedY
                    )
                } else peak
            }.sortedBy { it.wavelengthNm }
            state.copy(peaks = updated)
        }
        scheduleDebouncedSave()
    }

    fun deletePeak(peakId: String) {
        _uiState.update { current ->
            val updated = current.peaks.filterNot { it.id == peakId }
            current.copy(
                peaks = updated,
                selectedPeakId = if (current.selectedPeakId == peakId) updated.firstOrNull()?.id else current.selectedPeakId,
                statusHint = "Removed peak (${updated.size} remaining)."
            )
        }
        persistSnapshotNow()
    }

    fun deleteSelectedPeak() {
        val targetId = _uiState.value.selectedPeakId ?: return
        deletePeak(targetId)
    }

    fun clearPeaks() {
        _uiState.update {
            it.copy(
                peaks = emptyList(),
                selectedPeakId = null,
                statusHint = "All pinned peaks cleared."
            )
        }
        persistSnapshotNow()
    }

    fun setPeakTolerance(toleranceNm: Double) {
        _uiState.update {
            it.copy(peakToleranceNm = toleranceNm.coerceIn(5.0, 50.0))
        }
        persistSnapshotNow()
    }

    // =========================================================================
    // Step 3: Tauc Plot, Linear Regression & Share Report
    // =========================================================================

    fun selectTransitionType(type: TaucTransitionType) {
        if (_uiState.value.transitionType == type) return
        _uiState.update {
            it.copy(
                transitionType = type,
                hasAutoFitRunForCurrentCurve = false
            )
        }
        if (_uiState.value.canComputeBandGap) {
            runAutoFitLinearEdge()
        } else {
            persistSnapshotNow()
        }
    }

    fun updateFitWindow(eLow: Float, eHigh: Float) {
        val lo = minOf(eLow, eHigh)
        val hi = maxOf(eLow, eHigh)
        _uiState.update {
            it.copy(
                fitWindowLowEv = lo,
                fitWindowHighEv = hi,
                hasAutoFitRunForCurrentCurve = true
            )
        }
        scheduleDebouncedSave()
    }

    fun setZoomToEdgeEnabled(enabled: Boolean) {
        if (_uiState.value.isZoomToEdgeEnabled == enabled) return
        _uiState.update { it.copy(isZoomToEdgeEnabled = enabled) }
        persistSnapshotNow()
    }

    fun runAutoFitLinearEdge() {
        val taucPoints = getTaucCurve()
        if (taucPoints.size < 2) return
        val window = UvVisTaucEngine.autoFitLinearEdge(taucPoints) ?: return
        _uiState.update {
            it.copy(
                fitWindowLowEv = window.first.toFloat(),
                fitWindowHighEv = window.second.toFloat(),
                hasAutoFitRunForCurrentCurve = true
            )
        }
        persistSnapshotNow()
    }

    fun getTaucCurve(targetPointCount: Int = 180): List<TaucPoint> {
        val state = _uiState.value
        if (!state.canComputeBandGap) return emptyList()
        val sampled = getSampledCalibratedCurve(targetPointCount)
        return UvVisTaucEngine.computeTaucCurve(
            sampledPoints = sampled,
            yAxisQuantity = state.yAxisQuantity,
            transitionType = state.transitionType
        )
    }

    fun getCurrentTaucFit(taucPoints: List<TaucPoint> = getTaucCurve()): TaucLinearFit? {
        if (taucPoints.size < 2) return null
        val state = _uiState.value
        val lo = state.fitWindowLowEv?.toDouble() ?: return null
        val hi = state.fitWindowHighEv?.toDouble() ?: return null
        return UvVisTaucEngine.fitLinearRegion(taucPoints, lo, hi)
    }

    fun buildShareReport(includeCsv: Boolean = true): String? {
        val state = _uiState.value
        if (!state.canComputeBandGap && state.peaks.isEmpty()) return null
        val taucPoints = if (state.canComputeBandGap) getTaucCurve() else emptyList()
        val fit = if (taucPoints.isNotEmpty()) getCurrentTaucFit(taucPoints) else null
        val base = UvVisTaucEngine.buildShareReport(
            yAxisQuantity = state.yAxisQuantity,
            transitionType = state.transitionType,
            taucPoints = taucPoints,
            fit = fit,
            includeCsv = includeCsv && taucPoints.isNotEmpty()
        )
        if (state.peaks.isEmpty() && state.activeProfile == null) return base

        val sb = StringBuilder()
        val profile = state.activeProfile
        if (profile != null) {
            sb.appendLine("Sample: ${profile.title} (${profile.mediumOrSolvent})")
            if (profile.notes.isNotBlank()) sb.appendLine("Notes: ${profile.notes}")
            sb.appendLine()
        }
        sb.appendLine(base)
        if (state.peaks.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Pinned UV-Vis Peaks (${state.peaks.size}):")
            for (p in state.peaks) {
                val color = visibleColorPair(p.wavelengthNm)
                val colorText = color?.let { " | Absorbs ${it.absorbedName} (looks ${it.perceivedName})" } ?: ""
                val noteText = if (p.note.isNotBlank()) " — ${p.note}" else ""
                sb.appendLine(
                    String.format(
                        Locale.US,
                        "• %.1f nm  |  %s = %.2f  |  E = %.2f eV%s%s",
                        p.wavelengthNm,
                        state.yAxisQuantity.shortSymbol,
                        p.yValue,
                        p.photonEnergyEv,
                        colorText,
                        noteText
                    )
                )
            }
        }
        return sb.toString().trimEnd()
    }

    companion object {
        fun formatBound(value: Double): String {
            return if (value % 1.0 == 0.0) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
            }
        }

        fun formatYBound(value: Double): String {
            return String.format(Locale.US, "%.2f", value).let { s ->
                if (s.endsWith("00")) s.dropLast(1) else s.trimEnd('0').let { if (it.endsWith('.')) "${it}0" else it }
            }
        }
    }
}
