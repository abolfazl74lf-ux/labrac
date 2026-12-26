package com.example.ui.calculators.nmr

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

class NmrAnalyzerViewModel : ViewModel() {

    companion object {
        // --- Database of ¹H-NMR Reference Shifts (proper Unicode subscripts/superscripts & dashes) ---
        val DEFAULT_NMR_DATABASE: List<NmrReferenceShift> = listOf(
            // Aliphatic (Standard)
            NmrReferenceShift(0.8, 1.2, "–CH₃", "Primary Alkyl", "Typically a triplet if adjacent to CH₂ (J ≈ 7 Hz)"),
            NmrReferenceShift(1.2, 1.5, "–CH₂–", "Secondary Alkyl", "Multiplets common in long chains"),
            NmrReferenceShift(1.5, 1.8, "–CH<", "Tertiary Alkyl", "Complex multiplet, heavily split by adjacent protons"),

            // Allylic, Benzylic, and Alpha-Carbonyl
            NmrReferenceShift(1.6, 2.6, "C=C–CH", "Allylic", "Protons adjacent to double bonds"),
            NmrReferenceShift(2.2, 3.0, "Ar–CH", "Benzylic", "Protons adjacent to aromatic ring, characteristic quartet/multiplet"),
            NmrReferenceShift(2.0, 2.7, "–CO–CH", "Alpha to Carbonyl", "Ketones, esters, aldehydes α-protons. Singlet or multiplet"),

            // Alkynes & Heteroatoms
            NmrReferenceShift(1.7, 3.1, "C≡C–H", "Terminal Alkyne", "Relatively shielded due to diamagnetic anisotropy"),
            NmrReferenceShift(2.5, 4.0, "–CH–X", "Alkyl Halide", "Shift increases with halogen electronegativity (I < Br < Cl < F)"),
            NmrReferenceShift(3.3, 4.5, "–CH–O–", "Ether / Alcohol", "Deshielded by oxygen. Very common in PEGs, carbohydrates"),
            NmrReferenceShift(2.2, 2.9, "–CH–N–", "Amine", "Adjacent to amine nitrogen"),

            // Vinylic and Aromatic
            NmrReferenceShift(4.5, 6.5, "C=C–H", "Vinylic", "Double-bond protons. Coupling constants specify cis (J ≈ 10 Hz) / trans (J ≈ 16 Hz)"),
            NmrReferenceShift(6.5, 8.5, "Ar–H", "Aromatic", "Highly deshielded by aromatic ring current. Multiplet/doublet"),

            // Aldehydes and Acids
            NmrReferenceShift(9.0, 10.0, "R–CHO", "Aldehyde", "Typically a sharp singlet or doublet, highly deshielded (9–10 ppm)"),
            NmrReferenceShift(10.0, 13.0, "R–COOH", "Carboxylic Acid", "Very broad, downfield singlet; exchanges with D₂O"),

            // Exchangeable Protons (O–H, N–H, S–H)
            NmrReferenceShift(0.5, 5.0, "R–OH", "Alcohol", "Broad singlet, position concentration/solvent dependent. D₂O exchangeable"),
            NmrReferenceShift(4.0, 7.0, "Ar–OH", "Phenol", "Broader and further downfield than aliphatic alcohols"),
            NmrReferenceShift(1.0, 5.0, "R–NH₂", "Amine (Primary/Secondary)", "Broad singlet, D₂O exchangeable"),
            NmrReferenceShift(5.0, 9.0, "R–CO–NH", "Amide", "Often broad, downfield from amines (5.5–8.5 ppm)"),
            NmrReferenceShift(1.0, 2.0, "R–SH", "Thiol", "Does not hydrogen bond strongly, relatively narrow shift range"),

            // Polymer & Biopolymer Specifics
            NmrReferenceShift(1.9, 2.2, "N-Ac CH₃", "N-acetyl methyl", "Common in chitosan, hyaluronic acid. Sharp singlet"),
            NmrReferenceShift(3.2, 4.3, "Ring Protons", "Saccharides", "Bulk ring protons in cellulose, alginate, chitosan. Overlapping multiplets"),
            NmrReferenceShift(4.5, 5.5, "H-1 (Anomeric)", "Saccharides / Glycosides", "Anomeric proton. α/β configuration changes coupling (J)"),
            NmrReferenceShift(2.8, 3.2, "H-2 (Amine adj.)", "Chitosan / Glucosamine", "Proton on C₂ adjacent to primary amine in deacetylated units"),
            NmrReferenceShift(3.5, 3.7, "–CH₂–CH₂–O–", "Polyethylene Glycol (PEG)", "Intense, dominant singlet from the repeating backbone"),
            NmrReferenceShift(3.5, 4.5, "Ar–CH₂–Ar", "Phenolic Resins", "Methylene bridge in novolacs/resols"),
            NmrReferenceShift(6.5, 7.5, "Ar–H (Polymer)", "Polystyrene / Lignin", "Broad bands rather than sharp multiplets due to polymeric relaxation"),
            NmrReferenceShift(2.5, 3.5, "Epoxide ring H", "Epoxy Resins", "Characteristic upfield shift due to 3-membered ring strain"),

            // Sensors, Ligands & Specialty
            NmrReferenceShift(10.0, 12.0, "C=N–OH", "Oxime –OH", "Metal chelators (e.g., dimethylglyoxime). Broad, highly deshielded"),
            NmrReferenceShift(7.5, 8.5, "Ar–H", "Pyridine/Bipyridine", "Protons ortho to nitrogen are heavily deshielded"),
            NmrReferenceShift(8.5, 9.5, "Ar–H (Alpha)", "Pyridine/Bipyridine", "Alpha protons on coordinated or free pyridine rings"),
            NmrReferenceShift(1.5, 2.5, "Ac–CH₃", "Acetate/Acetyl", "Methyl group of acetate esters or metal acetates"),
            NmrReferenceShift(3.8, 4.0, "Ar–OCH₃", "Methoxy on Aryl", "Common in lignin models (guaiacyl/syringyl units)"),
            NmrReferenceShift(12.0, 15.0, "Enol –OH", "Hydrogen-bonded Enol", "β-Diketones (e.g., acetylacetone). Extremely deshielded singlet"),
            NmrReferenceShift(4.0, 5.0, "Cp–H", "Cyclopentadienyl", "Metallocenes (e.g., ferrocene). Typically a sharp singlet around 4.15 ppm"),
            NmrReferenceShift(7.5, 8.5, "N–H (Pyrrole)", "Porphyrins / Pyrroles", "Can appear highly shielded (negative ppm) or downfield depending on macrocycle")
        )

        /**
         * Normalizes Unicode subscripts/superscripts and dashes so searching ASCII (e.g., "CH3",
         * "D2O", "Ar-H") and Unicode (e.g., "CH₃", "D₂O", "Ar–H") both match accurately.
         */
        fun normalizeChemicalText(raw: String): String {
            val sb = StringBuilder(raw.length)
            for (ch in raw.lowercase(Locale.US)) {
                val mapped = when (ch) {
                    '₀', '⁰' -> '0'
                    '₁', '¹' -> '1'
                    '₂', '²' -> '2'
                    '₃', '³' -> '3'
                    '₄', '⁴' -> '4'
                    '₅', '⁵' -> '5'
                    '₆', '⁶' -> '6'
                    '₇', '⁷' -> '7'
                    '₈', '⁸' -> '8'
                    '₉', '⁹' -> '9'
                    '–', '—', '−' -> '-'
                    else -> ch
                }
                sb.append(mapped)
            }
            return sb.toString()
        }
    }

    // --- Tab Selection (0: NMR Digitizer, 1: Chemical Shift Library) ---
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    fun setSelectedTab(tabIndex: Int) {
        _selectedTab.value = tabIndex
    }

    // --- Spectrum Image State ---
    private val _spectrumBitmap = MutableStateFlow<Bitmap?>(null)
    val spectrumBitmap: StateFlow<Bitmap?> = _spectrumBitmap.asStateFlow()

    // --- Calibration Axis State (Default: Left 12.0 ppm down to Right 0.0 ppm TMS) ---
    private val _calibration = MutableStateFlow(
        NmrCalibrationAxis(
            startAnchor = NmrCalibrationAnchor(normalizedX = 0.08f, ppm = 12.0),
            endAnchor = NmrCalibrationAnchor(normalizedX = 0.95f, ppm = 0.0),
            midAnchor = null,
            axisY = 0.86f
        )
    )
    val calibration: StateFlow<NmrCalibrationAxis> = _calibration.asStateFlow()

    // --- Digitizer State ---
    private val _digitizerUiState = MutableStateFlow(NmrDigitizerUiState())
    val digitizerUiState: StateFlow<NmrDigitizerUiState> = _digitizerUiState.asStateFlow()

    val nmrDatabase: List<NmrReferenceShift> = DEFAULT_NMR_DATABASE

    // --- Multi-Spectrum Workspace Persistence State ---
    private val _profiles = MutableStateFlow<List<ProtonNmrSpectrumProfile>>(emptyList())
    val profiles: StateFlow<List<ProtonNmrSpectrumProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val _activeProfile = MutableStateFlow<ProtonNmrSpectrumProfile?>(null)
    val activeProfile: StateFlow<ProtonNmrSpectrumProfile?> = _activeProfile.asStateFlow()

    private val _saveStatus = MutableStateFlow("Saved")
    val saveStatus: StateFlow<String> = _saveStatus.asStateFlow()

    private val _isWorkspaceReady = MutableStateFlow(false)
    val isWorkspaceReady: StateFlow<Boolean> = _isWorkspaceReady.asStateFlow()

    private val _thumbnailCacheVersion = MutableStateFlow(0)
    val thumbnailCacheVersion: StateFlow<Int> = _thumbnailCacheVersion.asStateFlow()

    private var workspaceStore: ProtonNmrWorkspaceStore? = null
    private var autoSaveJob: Job? = null
    private var isRestoringState = false
    private var hasInitializedWorkspace = false
    private var activeIsSampleChart = true

    // --- Library Search & Filter State ---
    private val _inputShift = MutableStateFlow("")
    val inputShift: StateFlow<String> = _inputShift.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _searchResults = MutableStateFlow<List<NmrReferenceShift>>(nmrDatabase)
    val searchResults: StateFlow<List<NmrReferenceShift>> = _searchResults.asStateFlow()

    init {
        initSamplePeaksInternal(shouldPersist = false)
        loadSampleSpectrumInternal(shouldPersist = false)
    }

    // --- Workspace Initialization & Persistence ---

    fun initializeWorkspace(context: Context) {
        if (hasInitializedWorkspace) return
        hasInitializedWorkspace = true
        val store = ProtonNmrWorkspaceStore.fromContext(context)
        workspaceStore = store

        viewModelScope.launch {
            val loadedIndex = withContext(Dispatchers.IO) {
                store.loadIndex()
            }

            if (loadedIndex.profiles.isEmpty()) {
                val now = System.currentTimeMillis()
                val sampleId = UUID.randomUUID().toString()
                val defaultCal = NmrCalibrationAxis(
                    startAnchor = NmrCalibrationAnchor(normalizedX = 0.08f, ppm = 12.0),
                    endAnchor = NmrCalibrationAnchor(normalizedX = 0.95f, ppm = 0.0),
                    midAnchor = null,
                    axisY = 0.86f
                )
                val sampleBmp = withContext(Dispatchers.Default) {
                    try {
                        NmrSampleSpectrumGenerator.generateSampleSpectrumBitmap()
                    } catch (_: Throwable) {
                        null
                    }
                }
                val samplePeaks = buildSamplePeaks(defaultCal)
                val savedImageName = if (sampleBmp != null) {
                    withContext(Dispatchers.IO) { store.saveImage(sampleId, sampleBmp) }
                } else null

                val sampleProfile = ProtonNmrSpectrumProfile(
                    id = sampleId,
                    title = "Sample Ethylbenzene",
                    solvent = "CDCl₃",
                    frequencyMHz = 400,
                    notes = "Built-in ethylbenzene reference chart with triplet (δ 1.25 ppm), quartet (δ 2.65 ppm), aromatic multiplet (δ 7.25 ppm), and TMS (0.00 ppm).",
                    imageFileName = savedImageName,
                    isSampleChart = true,
                    calibration = defaultCal.toRecord(),
                    peaks = samplePeaks.map { it.toRecord() },
                    tolerancePpm = 0.20,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )

                val newIndex = ProtonNmrWorkspaceIndex(
                    activeProfileId = sampleProfile.id,
                    profiles = listOf(sampleProfile)
                )
                withContext(Dispatchers.IO) {
                    store.saveIndex(newIndex)
                }

                applyProfileToState(sampleProfile, sampleBmp)
                _profiles.value = listOf(sampleProfile)
                _activeProfileId.value = sampleProfile.id
                _activeProfile.value = sampleProfile
                _thumbnailCacheVersion.update { it + 1 }
            } else {
                val targetId = loadedIndex.activeProfileId ?: loadedIndex.profiles.first().id
                val targetProfile = loadedIndex.profiles.firstOrNull { it.id == targetId }
                    ?: loadedIndex.profiles.first()
                val loadedBitmap = withContext(Dispatchers.IO) {
                    store.loadImage(targetProfile.imageFileName)
                }
                applyProfileToState(targetProfile, loadedBitmap)
                _profiles.value = loadedIndex.profiles.sortedByDescending { it.updatedAtMillis }
                _activeProfileId.value = targetProfile.id
                _activeProfile.value = targetProfile
            }

            _saveStatus.value = "Saved"
            _isWorkspaceReady.value = true
        }
    }

    private fun applyProfileToState(profile: ProtonNmrSpectrumProfile, bitmap: Bitmap?) {
        isRestoringState = true
        try {
            val restoredCal = profile.calibration.toAxis()
            val restoredPeaks = profile.peaks.map { it.toPeak() }
            activeIsSampleChart = profile.isSampleChart
            _calibration.value = restoredCal
            _spectrumBitmap.value = bitmap
            _digitizerUiState.value = NmrDigitizerUiState(
                peaks = restoredPeaks,
                selectedPeakId = null,
                selectedCalibrationPin = null,
                hasUnanalyzedChanges = false,
                tolerancePpm = profile.tolerancePpm
            )
            analyzeSpectrumInternal()
        } finally {
            isRestoringState = false
        }
    }

    private fun scheduleAutoSave() {
        if (isRestoringState || workspaceStore == null || _activeProfileId.value == null) return
        _saveStatus.value = "Saving…"
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(300L)
            persistActiveProfileToDisk()
        }
    }

    fun flushSaveNow() {
        if (isRestoringState || workspaceStore == null || _activeProfileId.value == null) return
        autoSaveJob?.cancel()
        val snapshotIndex = buildUpdatedIndexWithCurrentActive() ?: return
        val store = workspaceStore ?: return
        viewModelScope.launch(Dispatchers.IO) {
            store.saveIndex(snapshotIndex)
            _saveStatus.value = "Saved"
        }
    }

    private suspend fun persistActiveProfileToDisk() {
        val store = workspaceStore ?: return
        val updatedIndex = buildUpdatedIndexWithCurrentActive() ?: return
        withContext(Dispatchers.IO) {
            store.saveIndex(updatedIndex)
        }
        _saveStatus.value = "Saved"
    }

    private fun buildUpdatedIndexWithCurrentActive(): ProtonNmrWorkspaceIndex? {
        val activeId = _activeProfileId.value ?: return null
        val currentList = _profiles.value
        val existing = currentList.firstOrNull { it.id == activeId } ?: return null
        val now = System.currentTimeMillis()
        val updatedProfile = existing.copy(
            isSampleChart = activeIsSampleChart,
            calibration = _calibration.value.toRecord(),
            peaks = _digitizerUiState.value.peaks.map { it.toRecord() },
            tolerancePpm = _digitizerUiState.value.tolerancePpm,
            updatedAtMillis = now
        )
        val newList = currentList.map { if (it.id == activeId) updatedProfile else it }
            .sortedByDescending { it.updatedAtMillis }
        _profiles.value = newList
        _activeProfile.value = updatedProfile
        return ProtonNmrWorkspaceIndex(
            activeProfileId = activeId,
            profiles = newList
        )
    }

    suspend fun loadThumbnailForProfile(profile: ProtonNmrSpectrumProfile): Bitmap? {
        val store = workspaceStore ?: return null
        return withContext(Dispatchers.IO) {
            store.loadThumbnail(profile.imageFileName, maxDim = 240)
        }
    }

    // --- Multi-Spectrum CRUD ---

    fun createNewSpectrum(
        title: String,
        solvent: String,
        frequencyMHz: Int,
        notes: String
    ) {
        val cleanTitle = title.trim().ifBlank { "¹H Spectrum #${_profiles.value.size + 1}" }
        val cleanSolvent = solvent.trim().ifBlank { "CDCl₃" }
        val cleanFreq = if (frequencyMHz > 0) frequencyMHz else 400
        val cleanNotes = notes.trim()
        val now = System.currentTimeMillis()

        val newProfile = ProtonNmrSpectrumProfile(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            solvent = cleanSolvent,
            frequencyMHz = cleanFreq,
            notes = cleanNotes,
            imageFileName = null,
            isSampleChart = false,
            calibration = NmrCalibrationAxis().toRecord(),
            peaks = emptyList(),
            tolerancePpm = 0.20,
            createdAtMillis = now,
            updatedAtMillis = now
        )

        autoSaveJob?.cancel()
        val flushedCurrent = buildUpdatedIndexWithCurrentActive()?.profiles ?: _profiles.value
        val updatedList = (listOf(newProfile) + flushedCurrent.filterNot { it.id == newProfile.id })
            .sortedByDescending { it.updatedAtMillis }

        _profiles.value = updatedList
        _activeProfileId.value = newProfile.id
        _activeProfile.value = newProfile
        applyProfileToState(newProfile, bitmap = null)
        _selectedTab.value = 0

        val store = workspaceStore
        if (store != null) {
            _saveStatus.value = "Saving…"
            viewModelScope.launch(Dispatchers.IO) {
                store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = newProfile.id, profiles = updatedList))
                _saveStatus.value = "Saved"
            }
        }
    }

    fun switchToSpectrum(profileId: String) {
        if (profileId == _activeProfileId.value) return
        val store = workspaceStore ?: return
        autoSaveJob?.cancel()
        val flushedProfiles = buildUpdatedIndexWithCurrentActive()?.profiles ?: _profiles.value
        val target = flushedProfiles.firstOrNull { it.id == profileId } ?: return

        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = target.id, profiles = flushedProfiles))
                store.loadImage(target.imageFileName)
            }
            applyProfileToState(target, bitmap)
            _activeProfileId.value = target.id
            _activeProfile.value = target
            _selectedTab.value = 0
            _saveStatus.value = "Saved"
        }
    }

    fun updateSpectrumMetadata(
        profileId: String,
        title: String,
        solvent: String,
        frequencyMHz: Int,
        notes: String
    ) {
        val cleanTitle = title.trim().ifBlank { "Untitled ¹H Spectrum" }
        val cleanSolvent = solvent.trim().ifBlank { "CDCl₃" }
        val cleanFreq = if (frequencyMHz > 0) frequencyMHz else 400
        val cleanNotes = notes.trim()
        val now = System.currentTimeMillis()

        val updatedList = _profiles.value.map { profile ->
            if (profile.id == profileId) {
                profile.copy(
                    title = cleanTitle,
                    solvent = cleanSolvent,
                    frequencyMHz = cleanFreq,
                    notes = cleanNotes,
                    updatedAtMillis = now
                )
            } else profile
        }.sortedByDescending { it.updatedAtMillis }

        _profiles.value = updatedList
        if (_activeProfileId.value == profileId) {
            _activeProfile.value = updatedList.firstOrNull { it.id == profileId }
        }

        val store = workspaceStore ?: return
        _saveStatus.value = "Saving…"
        viewModelScope.launch(Dispatchers.IO) {
            store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = _activeProfileId.value, profiles = updatedList))
            _saveStatus.value = "Saved"
        }
    }

    fun deleteSpectrum(profileId: String) {
        val store = workspaceStore ?: return
        autoSaveJob?.cancel()
        val toDelete = _profiles.value.firstOrNull { it.id == profileId } ?: return
        val remaining = _profiles.value.filterNot { it.id == profileId }
        val wasActive = (_activeProfileId.value == profileId)

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                store.deleteImage(toDelete.imageFileName)
            }

            if (remaining.isEmpty()) {
                val now = System.currentTimeMillis()
                val fresh = ProtonNmrSpectrumProfile(
                    id = UUID.randomUUID().toString(),
                    title = "¹H Spectrum #1",
                    solvent = "CDCl₃",
                    frequencyMHz = 400,
                    notes = "",
                    imageFileName = null,
                    isSampleChart = false,
                    calibration = NmrCalibrationAxis().toRecord(),
                    peaks = emptyList(),
                    tolerancePpm = 0.20,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                val newList = listOf(fresh)
                withContext(Dispatchers.IO) {
                    store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = fresh.id, profiles = newList))
                }
                _profiles.value = newList
                _activeProfileId.value = fresh.id
                _activeProfile.value = fresh
                applyProfileToState(fresh, null)
            } else if (wasActive) {
                val nextActive = remaining.first()
                val nextBitmap = withContext(Dispatchers.IO) {
                    store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = nextActive.id, profiles = remaining))
                    store.loadImage(nextActive.imageFileName)
                }
                _profiles.value = remaining
                _activeProfileId.value = nextActive.id
                _activeProfile.value = nextActive
                applyProfileToState(nextActive, nextBitmap)
            } else {
                withContext(Dispatchers.IO) {
                    store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = _activeProfileId.value, profiles = remaining))
                }
                _profiles.value = remaining
            }

            _thumbnailCacheVersion.update { it + 1 }
            _saveStatus.value = "Saved"
        }
    }

    // --- Image & Sample Loading ---

    private fun buildSamplePeaks(defaultCal: NmrCalibrationAxis): List<NmrPeak> = listOf(
        NmrPeak(
            id = UUID.randomUUID().toString(),
            ppm = 1.25,
            multiplicity = Multiplicity.TRIPLET,
            normalizedX = NmrCalibrationEngine.calculateNormalizedX(1.25, defaultCal),
            normalizedY = 0.45f,
            isSelected = true
        ),
        NmrPeak(
            id = UUID.randomUUID().toString(),
            ppm = 2.65,
            multiplicity = Multiplicity.QUARTET,
            normalizedX = NmrCalibrationEngine.calculateNormalizedX(2.65, defaultCal),
            normalizedY = 0.50f,
            isSelected = false
        ),
        NmrPeak(
            id = UUID.randomUUID().toString(),
            ppm = 7.25,
            multiplicity = Multiplicity.MULTIPLET,
            normalizedX = NmrCalibrationEngine.calculateNormalizedX(7.25, defaultCal),
            normalizedY = 0.30f,
            isSelected = false
        ),
        NmrPeak(
            id = UUID.randomUUID().toString(),
            ppm = 0.00,
            multiplicity = Multiplicity.SINGLET,
            normalizedX = NmrCalibrationEngine.calculateNormalizedX(0.00, defaultCal),
            normalizedY = 0.40f,
            isSelected = false
        )
    )

    fun initSamplePeaks() {
        initSamplePeaksInternal(shouldPersist = true)
    }

    private fun initSamplePeaksInternal(shouldPersist: Boolean) {
        val defaultCal = NmrCalibrationAxis(
            startAnchor = NmrCalibrationAnchor(normalizedX = 0.08f, ppm = 12.0),
            endAnchor = NmrCalibrationAnchor(normalizedX = 0.95f, ppm = 0.0),
            midAnchor = null,
            axisY = 0.86f
        )
        _calibration.value = defaultCal

        val samplePeaks = buildSamplePeaks(defaultCal)
        _digitizerUiState.update {
            it.copy(
                peaks = samplePeaks,
                selectedPeakId = samplePeaks.first().id,
                selectedCalibrationPin = null,
                hasUnanalyzedChanges = false
            )
        }
        analyzeSpectrumInternal()
        if (shouldPersist) {
            scheduleAutoSave()
        }
    }

    fun loadSampleSpectrum() {
        initSamplePeaksInternal(shouldPersist = false)
        loadSampleSpectrumInternal(shouldPersist = true)
    }

    private fun loadSampleSpectrumInternal(shouldPersist: Boolean) {
        activeIsSampleChart = true
        viewModelScope.launch {
            val bmp = try {
                NmrSampleSpectrumGenerator.generateSampleSpectrumBitmap()
            } catch (_: Throwable) {
                null
            }
            _spectrumBitmap.value = bmp
            if (shouldPersist && bmp != null) {
                persistBitmapForActiveProfile(bmp, isSample = true)
            } else if (shouldPersist) {
                scheduleAutoSave()
            }
        }
    }

    fun importBitmap(bitmap: Bitmap) {
        _spectrumBitmap.value = bitmap
        activeIsSampleChart = false
        persistBitmapForActiveProfile(bitmap, isSample = false)
    }

    private fun persistBitmapForActiveProfile(bitmap: Bitmap, isSample: Boolean) {
        val store = workspaceStore ?: return
        val activeId = _activeProfileId.value ?: return
        _saveStatus.value = "Saving…"
        viewModelScope.launch {
            val savedFileName = withContext(Dispatchers.IO) {
                store.saveImage(activeId, bitmap)
            }
            if (savedFileName != null) {
                val now = System.currentTimeMillis()
                val updatedList = _profiles.value.map { profile ->
                    if (profile.id == activeId) {
                        profile.copy(
                            imageFileName = savedFileName,
                            isSampleChart = isSample,
                            calibration = _calibration.value.toRecord(),
                            peaks = _digitizerUiState.value.peaks.map { it.toRecord() },
                            tolerancePpm = _digitizerUiState.value.tolerancePpm,
                            updatedAtMillis = now
                        )
                    } else profile
                }.sortedByDescending { it.updatedAtMillis }
                _profiles.value = updatedList
                _activeProfile.value = updatedList.firstOrNull { it.id == activeId }
                withContext(Dispatchers.IO) {
                    store.saveIndex(ProtonNmrWorkspaceIndex(activeProfileId = activeId, profiles = updatedList))
                }
                _thumbnailCacheVersion.update { it + 1 }
            }
            _saveStatus.value = "Saved"
        }
    }

    // --- Calibration Controls ---

    fun updateCalibration(newCal: NmrCalibrationAxis) {
        val sy = newCal.resolvedStartY()
        val ey = newCal.resolvedEndY()
        val normalizedCal = newCal.copy(
            startAnchor = newCal.startAnchor.copy(normalizedY = sy),
            endAnchor = newCal.endAnchor.copy(normalizedY = ey),
            midAnchor = newCal.midAnchor?.let { it.copy(normalizedY = newCal.resolvedMidY()) },
            axisY = ((sy + ey) / 2f).coerceIn(0.03f, 0.97f)
        )
        _calibration.value = normalizedCal
        _digitizerUiState.update { state ->
            val updatedPeaks = state.peaks.map { peak ->
                NmrCalibrationEngine.updatePeakPpm(peak, normalizedCal)
            }
            state.copy(peaks = updatedPeaks, hasUnanalyzedChanges = true)
        }
        scheduleAutoSave()
    }

    fun setAnchorPpm(pinType: NmrCalibrationPinType, ppm: Double) {
        val current = _calibration.value
        val updated = when (pinType) {
            NmrCalibrationPinType.START -> current.copy(startAnchor = current.startAnchor.copy(ppm = ppm))
            NmrCalibrationPinType.END -> current.copy(endAnchor = current.endAnchor.copy(ppm = ppm))
            NmrCalibrationPinType.MID -> {
                val mid = current.midAnchor
                if (mid != null) current.copy(midAnchor = mid.copy(ppm = ppm)) else current
            }
        }
        updateCalibration(updated)
    }

    fun toggleSplitAnchor() {
        val current = _calibration.value
        if (current.midAnchor == null) {
            val midX = (current.startAnchor.normalizedX + current.endAnchor.normalizedX) / 2f
            val midY = (current.resolvedStartY() + current.resolvedEndY()) / 2f
            val midPpm = (current.startAnchor.ppm + current.endAnchor.ppm) / 2.0
            val updated = current.copy(
                midAnchor = NmrCalibrationAnchor(
                    normalizedX = midX,
                    ppm = NmrCalibrationEngine.roundToTwoDecimals(midPpm),
                    normalizedY = midY
                )
            )
            updateCalibration(updated)
            selectCalibrationPin(NmrCalibrationPinType.MID)
        } else {
            val updated = current.copy(midAnchor = null)
            updateCalibration(updated)
            clearCalibrationPinSelection()
        }
    }

    fun nudgeCalibrationPin(pinType: NmrCalibrationPinType, deltaPx: Int, canvasWidthPx: Float = 1200f) {
        val current = _calibration.value
        val deltaNorm = deltaPx / canvasWidthPx

        val updated = when (pinType) {
            NmrCalibrationPinType.START -> {
                val maxLim = (current.midAnchor?.normalizedX ?: current.endAnchor.normalizedX) - 0.01f
                val newX = (current.startAnchor.normalizedX + deltaNorm).coerceIn(0.001f, maxLim)
                current.copy(startAnchor = current.startAnchor.copy(normalizedX = newX))
            }
            NmrCalibrationPinType.END -> {
                val minLim = (current.midAnchor?.normalizedX ?: current.startAnchor.normalizedX) + 0.01f
                val newX = (current.endAnchor.normalizedX + deltaNorm).coerceIn(minLim, 0.999f)
                current.copy(endAnchor = current.endAnchor.copy(normalizedX = newX))
            }
            NmrCalibrationPinType.MID -> {
                val mid = current.midAnchor
                if (mid != null) {
                    val minLim = current.startAnchor.normalizedX + 0.01f
                    val maxLim = current.endAnchor.normalizedX - 0.01f
                    val newX = (mid.normalizedX + deltaNorm).coerceIn(minLim, maxLim)
                    current.copy(midAnchor = mid.copy(normalizedX = newX))
                } else current
            }
        }
        updateCalibration(updated)
    }

    fun selectCalibrationPin(pinType: NmrCalibrationPinType) {
        _digitizerUiState.update {
            it.copy(
                selectedCalibrationPin = pinType,
                selectedPeakId = null,
                peaks = it.peaks.map { p -> p.copy(isSelected = false) }
            )
        }
    }

    fun clearCalibrationPinSelection() {
        _digitizerUiState.update { it.copy(selectedCalibrationPin = null) }
    }

    // --- Peak Management ---

    fun addPeak(normalizedX: Float, normalizedY: Float = 0.5f) {
        val newPeak = NmrCalibrationEngine.createPeak(
            normalizedX = normalizedX,
            calibration = _calibration.value,
            multiplicity = Multiplicity.SINGLET,
            isSelected = true,
            normalizedY = normalizedY
        )

        _digitizerUiState.update { state ->
            val deselected = state.peaks.map { it.copy(isSelected = false) }
            state.copy(
                peaks = deselected + newPeak,
                selectedPeakId = newPeak.id,
                selectedCalibrationPin = null,
                hasUnanalyzedChanges = true
            )
        }
        scheduleAutoSave()
    }

    fun pinToDigitizer(ppm: Double, multiplicity: Multiplicity = Multiplicity.SINGLET) {
        val normX = NmrCalibrationEngine.calculateNormalizedX(ppm, _calibration.value)
        val newPeak = NmrPeak(
            id = UUID.randomUUID().toString(),
            ppm = ppm,
            multiplicity = multiplicity,
            normalizedX = normX,
            isSelected = true
        )

        _digitizerUiState.update { state ->
            val deselected = state.peaks.map { it.copy(isSelected = false) }
            state.copy(
                peaks = deselected + newPeak,
                selectedPeakId = newPeak.id,
                selectedCalibrationPin = null,
                hasUnanalyzedChanges = true
            )
        }
        analyzeSpectrumInternal()
        scheduleAutoSave()
        _selectedTab.value = 0
    }

    fun movePeak(peakId: String, newNormalizedX: Float) {
        _digitizerUiState.update { state ->
            val updated = state.peaks.map { peak ->
                if (peak.id == peakId) {
                    NmrCalibrationEngine.updatePeakPosition(peak, newNormalizedX, _calibration.value)
                } else peak
            }
            state.copy(peaks = updated, hasUnanalyzedChanges = true)
        }
        scheduleAutoSave()
    }

    fun selectPeak(peakId: String) {
        _digitizerUiState.update { state ->
            state.copy(
                selectedPeakId = peakId,
                selectedCalibrationPin = null,
                peaks = state.peaks.map { it.copy(isSelected = it.id == peakId) }
            )
        }
    }

    fun clearPeakSelection() {
        _digitizerUiState.update { state ->
            state.copy(
                selectedPeakId = null,
                peaks = state.peaks.map { it.copy(isSelected = false) }
            )
        }
    }

    fun nudgePeakPpm(deltaPpm: Double) {
        val activeId = _digitizerUiState.value.selectedPeakId ?: return
        val currentPeak = _digitizerUiState.value.peaks.firstOrNull { it.id == activeId } ?: return

        val newPpm = NmrCalibrationEngine.roundToTwoDecimals(currentPeak.ppm + deltaPpm).coerceIn(0.0, 15.0)
        val newNormX = NmrCalibrationEngine.calculateNormalizedX(newPpm, _calibration.value)

        _digitizerUiState.update { state ->
            val updated = state.peaks.map { peak ->
                if (peak.id == activeId) {
                    peak.copy(ppm = newPpm, normalizedX = newNormX)
                } else peak
            }
            state.copy(peaks = updated, hasUnanalyzedChanges = true)
        }
        scheduleAutoSave()
    }

    fun setPeakMultiplicity(peakId: String, multiplicity: Multiplicity) {
        _digitizerUiState.update { state ->
            val updated = state.peaks.map { peak ->
                if (peak.id == peakId) {
                    peak.copy(multiplicity = multiplicity)
                } else peak
            }
            state.copy(peaks = updated, hasUnanalyzedChanges = true)
        }
        analyzeSpectrumInternal()
        scheduleAutoSave()
    }

    fun deletePeak(peakId: String) {
        _digitizerUiState.update { state ->
            val remaining = state.peaks.filterNot { it.id == peakId }
            state.copy(
                peaks = remaining,
                selectedPeakId = if (state.selectedPeakId == peakId) null else state.selectedPeakId,
                hasUnanalyzedChanges = true
            )
        }
        analyzeSpectrumInternal()
        scheduleAutoSave()
    }

    fun clearAllPeaks() {
        _digitizerUiState.update {
            it.copy(
                peaks = emptyList(),
                peakMatches = emptyList(),
                selectedPeakId = null,
                hasUnanalyzedChanges = false
            )
        }
        scheduleAutoSave()
    }

    fun setTolerancePpm(tolerance: Double) {
        _digitizerUiState.update { it.copy(tolerancePpm = tolerance, hasUnanalyzedChanges = true) }
        scheduleAutoSave()
    }

    // --- Spectrum Analysis & Library Matching ---

    fun analyzeSpectrum() {
        analyzeSpectrumInternal()
        scheduleAutoSave()
    }

    private fun analyzeSpectrumInternal() {
        val state = _digitizerUiState.value
        val tolerance = state.tolerancePpm

        val matches = state.peaks.map { peak ->
            val matchedEntries = nmrDatabase.filter { ref ->
                peak.ppm >= (ref.minPpm - tolerance) && peak.ppm <= (ref.maxPpm + tolerance)
            }
            NmrPeakMatch(peak = peak, matchedShifts = matchedEntries)
        }

        _digitizerUiState.update {
            it.copy(
                peakMatches = matches,
                hasUnanalyzedChanges = false
            )
        }
    }

    fun searchInLibraryForPeak(ppm: Double) {
        _inputShift.value = String.format(Locale.US, "%.2f", ppm)
        filterResults(_inputShift.value, _selectedCategory.value)
        _selectedTab.value = 1
    }

    // --- Library Tab Search & Filtering ---

    fun updateInput(input: String) {
        _inputShift.value = input
        filterResults(input, _selectedCategory.value)
    }

    fun setCategory(category: String) {
        _selectedCategory.value = category
        filterResults(_inputShift.value, category)
    }

    private fun filterResults(input: String, category: String) {
        val query = input.trim()
        val shift = query.toDoubleOrNull()

        var filtered = nmrDatabase

        if (category != "All") {
            filtered = filtered.filter { peak ->
                when (category) {
                    "Alkyl" -> peak.functionalGroup.contains("Alkyl", ignoreCase = true)
                    "Allylic & Carbonyl" -> peak.functionalGroup.contains("Allylic", ignoreCase = true) || peak.functionalGroup.contains("Carbonyl", ignoreCase = true)
                    "Aromatic & Vinylic" -> peak.functionalGroup.contains("Aromatic", ignoreCase = true) || peak.functionalGroup.contains("Vinylic", ignoreCase = true)
                    "Heteroatoms & Halides" -> peak.functionalGroup.contains("Halide", ignoreCase = true) || peak.functionalGroup.contains("Amine", ignoreCase = true) || peak.functionalGroup.contains("Ether", ignoreCase = true)
                    "Exchangeable (OH/NH)" -> peak.functionalGroup.contains("Alcohol", ignoreCase = true) || peak.functionalGroup.contains("Phenol", ignoreCase = true) || peak.functionalGroup.contains("Amide", ignoreCase = true) || peak.functionalGroup.contains("Acid", ignoreCase = true)
                    "Polymers" -> peak.notes.contains("Polymer", ignoreCase = true) || peak.functionalGroup.contains("PEG", ignoreCase = true) || peak.functionalGroup.contains("Saccharide", ignoreCase = true)
                    else -> true
                }
            }
        }

        if (query.isNotEmpty()) {
            if (shift != null) {
                val tolerance = 0.20
                filtered = filtered.filter { peak ->
                    shift >= (peak.minPpm - tolerance) && shift <= (peak.maxPpm + tolerance)
                }
            } else {
                val normalizedQuery = normalizeChemicalText(query)
                filtered = filtered.filter { peak ->
                    normalizeChemicalText(peak.protonEnvironment).contains(normalizedQuery) ||
                        normalizeChemicalText(peak.functionalGroup).contains(normalizedQuery) ||
                        normalizeChemicalText(peak.notes).contains(normalizedQuery)
                }
            }
        }

        _searchResults.value = filtered
    }

    // --- Report Generator ---

    fun generateReport(): String {
        val state = _digitizerUiState.value
        val cal = _calibration.value
        val profile = _activeProfile.value

        return buildString {
            appendLine("=== 1H-NMR SPECTRUM ANALYSIS REPORT ===")
            if (profile != null) {
                appendLine("Spectrum: ${profile.title}")
                appendLine("Conditions: ${profile.solvent} • ${profile.frequencyMHz} MHz")
                if (profile.notes.isNotBlank()) {
                    appendLine("Notes: ${profile.notes}")
                }
            }
            appendLine("Scale Range: ${cal.startAnchor.ppm} ppm to ${cal.endAnchor.ppm} ppm")
            if (cal.midAnchor != null) {
                appendLine("Piecewise Split: ${cal.midAnchor.ppm} ppm")
            }
            appendLine("Search Window: ±${String.format(Locale.US, "%.2f", state.tolerancePpm)} ppm")
            appendLine("Total Peaks Digitized: ${state.peaks.size}")
            appendLine("----------------------------------------")

            if (state.peakMatches.isEmpty()) {
                state.peaks.forEachIndexed { i, p ->
                    appendLine("#${i + 1}: δ ${String.format(Locale.US, "%.2f", p.ppm)} ppm (${p.multiplicity.code} — ${p.multiplicity.label})")
                }
            } else {
                state.peakMatches.forEachIndexed { i, match ->
                    val p = match.peak
                    appendLine("#${i + 1}: δ ${String.format(Locale.US, "%.2f", p.ppm)} ppm [${p.multiplicity.code} — ${p.multiplicity.label}]")
                    if (match.matchedShifts.isEmpty()) {
                        appendLine("   - No database matches within tolerance window.")
                    } else {
                        match.matchedShifts.forEach { ref ->
                            appendLine("   • ${ref.protonEnvironment} (${ref.functionalGroup}) | Range: ${String.format(Locale.US, "%.2f", ref.minPpm)}–${String.format(Locale.US, "%.2f", ref.maxPpm)} ppm")
                            appendLine("     Notes: ${ref.notes}")
                        }
                    }
                    appendLine()
                }
            }
            appendLine("Generated by ¹H-NMR Peak Analyzer")
        }
    }
}
