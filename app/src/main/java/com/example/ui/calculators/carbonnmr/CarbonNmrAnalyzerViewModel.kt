package com.example.ui.calculators.carbonnmr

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

class CarbonNmrAnalyzerViewModel : ViewModel() {

    companion object {
        // ¹³C Chemical Shift Reference Database (Unicode subscripts/superscripts & clean typography)
        val DEFAULT_NMR_DATABASE: List<CarbonNmrPeak> = listOf(
        // Aliphatic Alkyl (Unsubstituted)
        CarbonNmrPeak(8.0, 30.0, "R–CH₃", "Primary Alkyl (Methyl)", "Methyl groups. Heavily shielded. DEPT-135 positive (+)", "Aliphatic"),
        CarbonNmrPeak(15.0, 55.0, "R–CH₂–R", "Secondary Alkyl (Methylene)", "Methylene groups. DEPT-135 negative/inverted (−)", "Aliphatic"),
        CarbonNmrPeak(20.0, 60.0, "R₃–CH", "Tertiary Alkyl (Methine)", "Methine groups. DEPT-90 & DEPT-135 positive (+)", "Aliphatic"),
        CarbonNmrPeak(30.0, 70.0, "R₄–C", "Quaternary Alkyl", "Fully substituted quaternary carbon. No DEPT signal", "Aliphatic"),

        // Aliphatic (Heteroatom & Halogens)
        CarbonNmrPeak(0.0, 40.0, "C–I", "Alkyl Iodide", "Heavy-atom shielding effect causes unusual upfield shift", "Heteroatom / Halogen"),
        CarbonNmrPeak(25.0, 65.0, "C–Br", "Alkyl Bromide", "Deshielded relative to alkyl iodide", "Heteroatom / Halogen"),
        CarbonNmrPeak(35.0, 80.0, "C–Cl", "Alkyl Chloride", "Deshielded due to electronegative chlorine", "Heteroatom / Halogen"),
        CarbonNmrPeak(70.0, 95.0, "C–F", "Alkyl Fluoride", "Strongest halogen deshielding. Splits into doublets (¹J_CF)", "Heteroatom / Halogen"),
        CarbonNmrPeak(20.0, 45.0, "C–S–R", "Thioether / Thiol", "Sulfur is less electronegative than oxygen", "Heteroatom / Halogen"),
        CarbonNmrPeak(40.0, 60.0, "C–N", "Amine", "Aliphatic amines (primary, secondary, tertiary)", "Heteroatom / Halogen"),
        CarbonNmrPeak(50.0, 90.0, "C–O", "Alcohol / Ether", "Deshielded by electronegative oxygen", "Heteroatom / Halogen"),

        // Polymers & Biopolymers
        CarbonNmrPeak(50.0, 85.0, "Ring Carbons", "Saccharides", "Bulk ring carbons (C₂, C₃, C₄, C₅) in chitosan, alginate, cellulose", "Polymers"),
        CarbonNmrPeak(60.0, 65.0, "C₆–OH", "Saccharides", "Primary alcohol carbon on hexose rings (glucopyranose)", "Polymers"),
        CarbonNmrPeak(90.0, 110.0, "Anomeric (C₁)", "Saccharides / Glycosides", "Highly deshielded carbon between two oxygens (O–C–O)", "Polymers"),
        CarbonNmrPeak(65.0, 75.0, "–O–CH₂–CH₂–O–", "PEG Backbone", "Polyethylene glycol repeating units (distinct sharp resonance)", "Polymers"),
        CarbonNmrPeak(20.0, 25.0, "N-Ac CH₃", "Acetamides / Chitin", "Methyl carbon of N-acetyl group in chitin/chitosan", "Polymers"),
        CarbonNmrPeak(40.0, 45.0, "Polystyrene CH", "Polystyrene Backbone", "Methine backbone carbon", "Polymers"),
        CarbonNmrPeak(40.0, 50.0, "Polystyrene CH₂", "Polystyrene Backbone", "Methylene backbone carbon", "Polymers"),

        // Alkynes, Nitriles & Heterocumulenes
        CarbonNmrPeak(65.0, 75.0, "C≡C–H", "Terminal Alkyne", "Shielded by magnetic anisotropy of the triple bond", "Alkene & Alkyne"),
        CarbonNmrPeak(75.0, 95.0, "C≡C–R", "Internal Alkyne", "Deshielded relative to terminal alkynes", "Alkene & Alkyne"),
        CarbonNmrPeak(110.0, 125.0, "C≡N", "Nitrile", "Characteristic sharp, weak singlet", "Alkene & Alkyne"),
        CarbonNmrPeak(105.0, 120.0, "R–N=C=O", "Isocyanate", "Crucial reagent in polyurethane synthesis", "Alkene & Alkyne"),
        CarbonNmrPeak(125.0, 140.0, "R–S–C≡N", "Thiocyanate", "Downfield of nitriles", "Alkene & Alkyne"),

        // Alkenes and Aromatics (100 – 165 ppm)
        CarbonNmrPeak(100.0, 150.0, "C=C", "Alkene (Olefinic)", "Vinylic carbons; sp² hybridized", "Alkene & Alkyne"),
        CarbonNmrPeak(110.0, 160.0, "Ar–C", "Aromatic", "Benzene rings, PAHs, aromatic core (sp²)", "Aromatic"),
        CarbonNmrPeak(135.0, 160.0, "Ar–C–O / Ar–C–N", "Substituted Aromatic", "Ipso carbons with electron-donating groups (phenol, aniline)", "Aromatic"),
        CarbonNmrPeak(100.0, 120.0, "Ar–C (ortho/para)", "Substituted Aromatic", "Ortho/para carbons shielded by electron-donating groups", "Aromatic"),
        CarbonNmrPeak(145.0, 155.0, "Ar–C (Pyridine C₂/C₆)", "Pyridine / Bipyridine", "Alpha carbons adjacent to nitrogen in heterocycles", "Aromatic"),
        CarbonNmrPeak(140.0, 165.0, "C=N–OH", "Oxime", "Coordination chemistry ligands (e.g., dimethylglyoxime)", "Aromatic"),
        CarbonNmrPeak(145.0, 170.0, "C=N–R", "Imine / Schiff Base", "Dynamic covalent chemistry and hydrogel crosslinking", "Aromatic"),

        // Carbonyl Derivatives (150 – 185 ppm)
        CarbonNmrPeak(150.0, 160.0, "O–CO–O", "Carbonate", "Highly oxidized carbon, shielded for a carbonyl", "Carbonyl (C=O)"),
        CarbonNmrPeak(155.0, 165.0, "N–CO–N", "Urea", "Carbonyl flanked by two nitrogens", "Carbonyl (C=O)"),
        CarbonNmrPeak(160.0, 175.0, "R–CO–NR₂", "Amide", "Peptide bonds, polyacrylamides, chitin N-acetyl", "Carbonyl (C=O)"),
        CarbonNmrPeak(160.0, 175.0, "R–CO–O–Ar", "Aryl Ester", "Phenolic esters", "Carbonyl (C=O)"),
        CarbonNmrPeak(165.0, 180.0, "R–CO–O–R", "Alkyl Ester", "Ester linkages (e.g., PLGA, PMMA, ethyl acetate)", "Carbonyl (C=O)"),
        CarbonNmrPeak(165.0, 185.0, "R–COOH", "Carboxylic Acid", "Free carboxylic acids (e.g., polyacrylic acid, alginate)", "Carbonyl (C=O)"),
        CarbonNmrPeak(160.0, 175.0, "R–CO–X", "Acid Halide", "Acid chlorides, highly reactive carbonyls", "Carbonyl (C=O)"),
        CarbonNmrPeak(165.0, 175.0, "R–CO–O–CO–R", "Anhydride", "Typically two closely spaced signals if asymmetric", "Carbonyl (C=O)"),

        // Aldehydes & Ketones (185 – 220 ppm)
        CarbonNmrPeak(185.0, 200.0, "Ar–CO–R", "Ketone (Aromatic/Conjugated)", "Conjugation with aromatic ring shields carbonyl", "Carbonyl (C=O)"),
        CarbonNmrPeak(190.0, 205.0, "R–CHO", "Aldehyde", "Very highly deshielded carbonyl carbon", "Carbonyl (C=O)"),
        CarbonNmrPeak(195.0, 220.0, "R–CO–R", "Ketone (Aliphatic)", "Most deshielded standard organic functional group", "Carbonyl (C=O)"),
        CarbonNmrPeak(180.0, 190.0, "Quinone C=O", "Quinones", "Conjugated cyclic diones", "Carbonyl (C=O)"),
        CarbonNmrPeak(190.0, 225.0, "C=S", "Thiocarbonyl", "Extremely deshielded, further downfield than C=O (RAFT agents)", "Carbonyl (C=O)"),
        CarbonNmrPeak(200.0, 230.0, "Metal–Carbene", "Organometallic", "Carbenes (e.g., Grubbs catalyst). Extremely downfield", "Carbonyl (C=O)")
        )
    }

    val nmrDatabase: List<CarbonNmrPeak> = DEFAULT_NMR_DATABASE

    // --- Tab Navigation State ---
    // 0 = "¹³C Digitizer", 1 = "Chemical Shift Library"
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    // --- Digitizer State ---
    private val _digitizerState = MutableStateFlow(CarbonNmrDigitizerUiState(tolerancePpm = 5.0))
    val digitizerState: StateFlow<CarbonNmrDigitizerUiState> = _digitizerState.asStateFlow()

    private val _calibration = MutableStateFlow(CarbonNmrCalibrationAxis())
    val calibration: StateFlow<CarbonNmrCalibrationAxis> = _calibration.asStateFlow()

    private val _spectrumBitmap = MutableStateFlow<Bitmap?>(null)
    val spectrumBitmap: StateFlow<Bitmap?> = _spectrumBitmap.asStateFlow()

    // --- Multi-Spectrum Workspace Persistence State ---
    private val _profiles = MutableStateFlow<List<CarbonNmrSpectrumProfile>>(emptyList())
    val profiles: StateFlow<List<CarbonNmrSpectrumProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val _activeProfile = MutableStateFlow<CarbonNmrSpectrumProfile?>(null)
    val activeProfile: StateFlow<CarbonNmrSpectrumProfile?> = _activeProfile.asStateFlow()

    private val _saveStatus = MutableStateFlow("Saved")
    val saveStatus: StateFlow<String> = _saveStatus.asStateFlow()

    private val _isWorkspaceReady = MutableStateFlow(false)
    val isWorkspaceReady: StateFlow<Boolean> = _isWorkspaceReady.asStateFlow()

    private val _thumbnailCacheVersion = MutableStateFlow(0)
    val thumbnailCacheVersion: StateFlow<Int> = _thumbnailCacheVersion.asStateFlow()

    private var workspaceStore: CarbonNmrWorkspaceStore? = null
    private var autoSaveJob: Job? = null
    private var isRestoringState = false
    private var hasInitializedWorkspace = false
    private var activeIsSampleChart = true

    // --- Chemical Shift Library State ---
    private val _inputShift = MutableStateFlow("")
    val inputShift: StateFlow<String> = _inputShift.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _searchResults = MutableStateFlow<List<CarbonNmrPeak>>(nmrDatabase)
    val searchResults: StateFlow<List<CarbonNmrPeak>> = _searchResults.asStateFlow()

    init {
        // Immediately show a sample chart for standalone/preview usage before disk load finishes
        loadSampleSpectrumInternal(shouldPersist = false)
    }

    // --- Workspace Initialization & Persistence ---

    fun initializeWorkspace(context: Context) {
        if (hasInitializedWorkspace) return
        hasInitializedWorkspace = true
        val store = CarbonNmrWorkspaceStore.fromContext(context)
        workspaceStore = store

        viewModelScope.launch {
            val loadedIndex = withContext(Dispatchers.IO) {
                store.loadIndex()
            }

            if (loadedIndex.profiles.isEmpty()) {
                val now = System.currentTimeMillis()
                val sampleId = UUID.randomUUID().toString()
                val defaultCal = CarbonNmrCalibrationAxis()
                val sampleBmp = withContext(Dispatchers.Default) {
                    CarbonNmrSampleSpectrumGenerator.generateSampleBitmap(calibration = defaultCal)
                }
                val samplePeaks = buildSamplePeaks(defaultCal)
                val savedImageName = withContext(Dispatchers.IO) {
                    store.saveImage(sampleId, sampleBmp)
                }

                val sampleProfile = CarbonNmrSpectrumProfile(
                    id = sampleId,
                    title = "Sample Compound",
                    solvent = "CDCl₃",
                    frequencyMHz = 100,
                    notes = "Built-in ethyl ester / aromatic reference chart with CDCl₃ triplet (δ 77.16 ppm) and TMS (0.0 ppm).",
                    imageFileName = savedImageName,
                    isSampleChart = true,
                    calibration = defaultCal.toRecord(),
                    peaks = samplePeaks.map { it.toRecord() },
                    tolerancePpm = 5.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )

                val newIndex = CarbonNmrWorkspaceIndex(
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

    private fun applyProfileToState(profile: CarbonNmrSpectrumProfile, bitmap: Bitmap?) {
        isRestoringState = true
        try {
            val restoredCal = profile.calibration.toAxis()
            val restoredPeaks = profile.peaks.map { it.toPeak() }.sortedByDescending { it.ppm }
            activeIsSampleChart = profile.isSampleChart
            _calibration.value = restoredCal
            _spectrumBitmap.value = bitmap
            _digitizerState.value = CarbonNmrDigitizerUiState(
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

    private fun buildUpdatedIndexWithCurrentActive(): CarbonNmrWorkspaceIndex? {
        val activeId = _activeProfileId.value ?: return null
        val currentList = _profiles.value
        val existing = currentList.firstOrNull { it.id == activeId } ?: return null
        val now = System.currentTimeMillis()
        val updatedProfile = existing.copy(
            isSampleChart = activeIsSampleChart,
            calibration = _calibration.value.toRecord(),
            peaks = _digitizerState.value.peaks.map { it.toRecord() },
            tolerancePpm = _digitizerState.value.tolerancePpm,
            updatedAtMillis = now
        )
        val newList = currentList.map { if (it.id == activeId) updatedProfile else it }
            .sortedByDescending { it.updatedAtMillis }
        _profiles.value = newList
        _activeProfile.value = updatedProfile
        return CarbonNmrWorkspaceIndex(
            activeProfileId = activeId,
            profiles = newList
        )
    }

    suspend fun loadThumbnailForProfile(profile: CarbonNmrSpectrumProfile): Bitmap? {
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
        val cleanTitle = title.trim().ifBlank { "¹³C Spectrum #${_profiles.value.size + 1}" }
        val cleanSolvent = solvent.trim().ifBlank { "CDCl₃" }
        val cleanFreq = if (frequencyMHz > 0) frequencyMHz else 100
        val cleanNotes = notes.trim()
        val now = System.currentTimeMillis()

        val newProfile = CarbonNmrSpectrumProfile(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            solvent = cleanSolvent,
            frequencyMHz = cleanFreq,
            notes = cleanNotes,
            imageFileName = null,
            isSampleChart = false,
            calibration = CarbonNmrCalibrationAxis().toRecord(),
            peaks = emptyList(),
            tolerancePpm = 5.0,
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
                store.saveIndex(CarbonNmrWorkspaceIndex(activeProfileId = newProfile.id, profiles = updatedList))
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
                store.saveIndex(CarbonNmrWorkspaceIndex(activeProfileId = target.id, profiles = flushedProfiles))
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
        val cleanTitle = title.trim().ifBlank { "Untitled ¹³C Spectrum" }
        val cleanSolvent = solvent.trim().ifBlank { "CDCl₃" }
        val cleanFreq = if (frequencyMHz > 0) frequencyMHz else 100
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
            store.saveIndex(CarbonNmrWorkspaceIndex(activeProfileId = _activeProfileId.value, profiles = updatedList))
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
                val fresh = CarbonNmrSpectrumProfile(
                    id = UUID.randomUUID().toString(),
                    title = "¹³C Spectrum #1",
                    solvent = "CDCl₃",
                    frequencyMHz = 100,
                    notes = "",
                    imageFileName = null,
                    isSampleChart = false,
                    calibration = CarbonNmrCalibrationAxis().toRecord(),
                    peaks = emptyList(),
                    tolerancePpm = 5.0,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                val newList = listOf(fresh)
                withContext(Dispatchers.IO) {
                    store.saveIndex(CarbonNmrWorkspaceIndex(activeProfileId = fresh.id, profiles = newList))
                }
                _profiles.value = newList
                _activeProfileId.value = fresh.id
                _activeProfile.value = fresh
                applyProfileToState(fresh, null)
            } else if (wasActive) {
                val nextActive = remaining.first()
                val nextBitmap = withContext(Dispatchers.IO) {
                    store.saveIndex(CarbonNmrWorkspaceIndex(activeProfileId = nextActive.id, profiles = remaining))
                    store.loadImage(nextActive.imageFileName)
                }
                _profiles.value = remaining
                _activeProfileId.value = nextActive.id
                _activeProfile.value = nextActive
                applyProfileToState(nextActive, nextBitmap)
            } else {
                withContext(Dispatchers.IO) {
                    store.saveIndex(CarbonNmrWorkspaceIndex(activeProfileId = _activeProfileId.value, profiles = remaining))
                }
                _profiles.value = remaining
            }

            _thumbnailCacheVersion.update { it + 1 }
            _saveStatus.value = "Saved"
        }
    }

    // --- Tab Switching ---
    fun setSelectedTab(index: Int) {
        _selectedTab.value = index
    }

    // --- Digitizer Actions ---

    fun addPeak(normalizedX: Float, carbonType: CarbonType = CarbonType.UNASSIGNED) {
        val currentCal = _calibration.value
        val newPeak = CarbonNmrCalibrationEngine.createPeak(
            normalizedX = normalizedX,
            calibration = currentCal,
            carbonType = carbonType,
            isSelected = true
        )
        _digitizerState.update { state ->
            val unselectedExisting = state.peaks.map { it.copy(isSelected = false) }
            state.copy(
                peaks = (unselectedExisting + newPeak).sortedByDescending { it.ppm },
                selectedPeakId = newPeak.id,
                hasUnanalyzedChanges = true
            )
        }
        scheduleAutoSave()
    }

    fun movePeak(id: String, newNormalizedX: Float) {
        val currentCal = _calibration.value
        _digitizerState.update { state ->
            val updated = state.peaks.map { peak ->
                if (peak.id == id) {
                    CarbonNmrCalibrationEngine.updatePeakPosition(peak, newNormalizedX, currentCal)
                } else peak
            }.sortedByDescending { it.ppm }
            state.copy(peaks = updated, hasUnanalyzedChanges = true)
        }
        scheduleAutoSave()
    }

    fun selectPeak(id: String?) {
        _digitizerState.update { state ->
            val updated = state.peaks.map { it.copy(isSelected = it.id == id) }
            state.copy(
                peaks = updated,
                selectedPeakId = id,
                selectedCalibrationPin = null
            )
        }
    }

    fun deletePeak(id: String) {
        _digitizerState.update { state ->
            val updated = state.peaks.filterNot { it.id == id }
            val nextSelectedId = if (state.selectedPeakId == id) null else state.selectedPeakId
            state.copy(
                peaks = updated,
                selectedPeakId = nextSelectedId,
                hasUnanalyzedChanges = true
            )
        }
        analyzeSpectrumInternal()
        scheduleAutoSave()
    }

    fun clearAllPeaks() {
        _digitizerState.update { state ->
            state.copy(
                peaks = emptyList(),
                peakMatches = emptyList(),
                selectedPeakId = null,
                hasUnanalyzedChanges = false
            )
        }
        scheduleAutoSave()
    }

    fun nudgePeakPpm(deltaPpm: Double) {
        val state = _digitizerState.value
        val selId = state.selectedPeakId ?: return
        val currentCal = _calibration.value

        val peak = state.peaks.firstOrNull { it.id == selId } ?: return
        val minP = minOf(currentCal.startAnchor.ppm, currentCal.endAnchor.ppm)
        val maxP = maxOf(currentCal.startAnchor.ppm, currentCal.endAnchor.ppm)
        val targetPpm = (peak.ppm + deltaPpm).coerceIn(minP, maxP)
        val newNormX = CarbonNmrCalibrationEngine.calculateNormalizedX(targetPpm, currentCal)

        val updated = CarbonNmrCalibrationEngine.updatePeakPosition(peak, newNormX, currentCal)
        _digitizerState.update { s ->
            val newPeaks = s.peaks.map { if (it.id == selId) updated else it }.sortedByDescending { it.ppm }
            s.copy(peaks = newPeaks, hasUnanalyzedChanges = true)
        }
        scheduleAutoSave()
    }

    fun setPeakPpm(id: String, targetPpm: Double) {
        val currentCal = _calibration.value
        val minP = minOf(currentCal.startAnchor.ppm, currentCal.endAnchor.ppm)
        val maxP = maxOf(currentCal.startAnchor.ppm, currentCal.endAnchor.ppm)
        val clampedPpm = targetPpm.coerceIn(minP, maxP)
        val newNormX = CarbonNmrCalibrationEngine.calculateNormalizedX(clampedPpm, currentCal)

        _digitizerState.update { state ->
            val newPeaks = state.peaks.map { peak ->
                if (peak.id == id) {
                    CarbonNmrCalibrationEngine.updatePeakPosition(peak, newNormX, currentCal)
                } else peak
            }.sortedByDescending { it.ppm }
            state.copy(peaks = newPeaks, hasUnanalyzedChanges = true)
        }
        scheduleAutoSave()
    }

    fun setPeakCarbonType(id: String, carbonType: CarbonType) {
        _digitizerState.update { state ->
            val newPeaks = state.peaks.map { peak ->
                if (peak.id == id) peak.copy(carbonType = carbonType) else peak
            }
            state.copy(peaks = newPeaks, hasUnanalyzedChanges = true)
        }
        analyzeSpectrumInternal()
        scheduleAutoSave()
    }

    /**
     * Cross-Reference action:
     * Automatically switches to "Chemical Shift Library" tab and filters functional ranges
     * within ±5.0 ppm around active peak.
     */
    fun searchInLibraryForPeak(ppm: Double) {
        val formattedPpm = String.format(Locale.US, "%.1f", ppm)
        _inputShift.value = formattedPpm
        _selectedCategory.value = "All"
        filterResults(formattedPpm, "All")
        _selectedTab.value = 1 // Switch to Chemical Shift Library tab
    }

    /**
     * Pin a reference entry from Library directly onto the ¹³C Digitizer canvas.
     */
    fun pinToDigitizer(ppm: Double, carbonType: CarbonType = CarbonType.UNASSIGNED) {
        val currentCal = _calibration.value
        val normX = CarbonNmrCalibrationEngine.calculateNormalizedX(ppm, currentCal)
        val newPeak = Carbon13Peak(
            ppm = CarbonNmrCalibrationEngine.roundToOneDecimal(ppm),
            carbonType = carbonType,
            normalizedX = normX,
            isSelected = true
        )
        _digitizerState.update { state ->
            val unselected = state.peaks.map { it.copy(isSelected = false) }
            state.copy(
                peaks = (unselected + newPeak).sortedByDescending { it.ppm },
                selectedPeakId = newPeak.id,
                hasUnanalyzedChanges = true
            )
        }
        analyzeSpectrumInternal()
        scheduleAutoSave()
        _selectedTab.value = 0 // Switch to ¹³C Digitizer tab
    }

    fun setTolerancePpm(tolerance: Double) {
        _digitizerState.update { it.copy(tolerancePpm = tolerance, hasUnanalyzedChanges = true) }
        analyzeSpectrumInternal()
        scheduleAutoSave()
    }

    // --- Calibration Controls ---

    fun updateCalibration(newCal: CarbonNmrCalibrationAxis) {
        val sy = newCal.resolvedStartY()
        val ey = newCal.resolvedEndY()
        val normalizedCal = newCal.copy(
            startAnchor = newCal.startAnchor.copy(normalizedY = sy),
            endAnchor = newCal.endAnchor.copy(normalizedY = ey),
            midAnchor = newCal.midAnchor?.let { it.copy(normalizedY = newCal.resolvedMidY()) },
            axisY = ((sy + ey) / 2f).coerceIn(0.03f, 0.97f)
        )
        _calibration.value = normalizedCal
        // Recalculate ppm for all peaks based on new axis coordinates
        _digitizerState.update { state ->
            val updatedPeaks = state.peaks.map { peak ->
                CarbonNmrCalibrationEngine.updatePeakPpm(peak, normalizedCal)
            }.sortedByDescending { it.ppm }
            state.copy(peaks = updatedPeaks, hasUnanalyzedChanges = true)
        }
        scheduleAutoSave()
    }

    fun selectCalibrationPin(pinType: CarbonNmrCalibrationPinType?) {
        _digitizerState.update { state ->
            state.copy(
                selectedCalibrationPin = pinType,
                selectedPeakId = null,
                peaks = state.peaks.map { it.copy(isSelected = false) }
            )
        }
    }

    fun nudgeCalibrationPin(pinType: CarbonNmrCalibrationPinType, deltaPx: Int, canvasWidth: Float = 1000f) {
        val cal = _calibration.value
        val deltaNorm = deltaPx / canvasWidth

        val updatedCal = when (pinType) {
            CarbonNmrCalibrationPinType.START -> {
                val maxLim = (cal.midAnchor?.normalizedX ?: cal.endAnchor.normalizedX) - 0.01f
                val newX = (cal.startAnchor.normalizedX + deltaNorm).coerceIn(0.001f, maxLim)
                cal.copy(startAnchor = cal.startAnchor.copy(normalizedX = newX))
            }
            CarbonNmrCalibrationPinType.END -> {
                val minLim = (cal.midAnchor?.normalizedX ?: cal.startAnchor.normalizedX) + 0.01f
                val newX = (cal.endAnchor.normalizedX + deltaNorm).coerceIn(minLim, 0.999f)
                cal.copy(endAnchor = cal.endAnchor.copy(normalizedX = newX))
            }
            CarbonNmrCalibrationPinType.MID -> {
                val mid = cal.midAnchor
                if (mid != null) {
                    val minLim = cal.startAnchor.normalizedX + 0.01f
                    val maxLim = cal.endAnchor.normalizedX - 0.01f
                    val newX = (mid.normalizedX + deltaNorm).coerceIn(minLim, maxLim)
                    cal.copy(midAnchor = mid.copy(normalizedX = newX))
                } else cal
            }
        }
        updateCalibration(updatedCal)
    }

    fun setAnchorPpm(pinType: CarbonNmrCalibrationPinType, newPpm: Double) {
        val cal = _calibration.value
        val rounded = CarbonNmrCalibrationEngine.roundToOneDecimal(newPpm)
        val updatedCal = when (pinType) {
            CarbonNmrCalibrationPinType.START -> cal.copy(startAnchor = cal.startAnchor.copy(ppm = rounded))
            CarbonNmrCalibrationPinType.END -> cal.copy(endAnchor = cal.endAnchor.copy(ppm = rounded))
            CarbonNmrCalibrationPinType.MID -> {
                if (cal.midAnchor != null) {
                    cal.copy(midAnchor = cal.midAnchor.copy(ppm = rounded))
                } else cal
            }
        }
        updateCalibration(updatedCal)
    }

    fun toggleSplitAnchor() {
        val cal = _calibration.value
        val updatedCal = if (cal.midAnchor == null) {
            val midX = (cal.startAnchor.normalizedX + cal.endAnchor.normalizedX) / 2f
            val midY = (cal.resolvedStartY() + cal.resolvedEndY()) / 2f
            val midPpm = CarbonNmrCalibrationEngine.roundToOneDecimal((cal.startAnchor.ppm + cal.endAnchor.ppm) / 2.0)
            cal.copy(midAnchor = CarbonNmrCalibrationAnchor(normalizedX = midX, ppm = midPpm, normalizedY = midY))
        } else {
            cal.copy(midAnchor = null)
        }
        updateCalibration(updatedCal)
    }

    fun loadSampleSpectrum() {
        loadSampleSpectrumInternal(shouldPersist = true)
    }

    private fun buildSamplePeaks(cal: CarbonNmrCalibrationAxis): List<Carbon13Peak> {
        // 171.2 (C=O), 128.5 (Arom), 60.5 (CH₂), 21.0 (CH₃), 14.2 (CH₃)
        val samplePeakConfigs = listOf(
            Pair(171.2, CarbonType.CARBONYL),
            Pair(128.5, CarbonType.AROMATIC_OLEFINIC),
            Pair(60.5, CarbonType.METHYLENE),
            Pair(21.0, CarbonType.METHYL),
            Pair(14.2, CarbonType.METHYL)
        )
        return samplePeakConfigs.map { (ppm, type) ->
            val normX = CarbonNmrCalibrationEngine.calculateNormalizedX(ppm, cal)
            Carbon13Peak(
                ppm = ppm,
                carbonType = type,
                normalizedX = normX,
                isSelected = false
            )
        }.sortedByDescending { it.ppm }
    }

    private fun loadSampleSpectrumInternal(shouldPersist: Boolean) {
        val cal = _calibration.value
        val sampleBmp = CarbonNmrSampleSpectrumGenerator.generateSampleBitmap(calibration = cal)
        _spectrumBitmap.value = sampleBmp
        activeIsSampleChart = true

        val generatedPeaks = buildSamplePeaks(cal)

        _digitizerState.update { state ->
            state.copy(
                peaks = generatedPeaks,
                selectedPeakId = null,
                hasUnanalyzedChanges = true
            )
        }
        analyzeSpectrumInternal()

        if (shouldPersist) {
            persistBitmapForActiveProfile(sampleBmp, isSample = true)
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
                            peaks = _digitizerState.value.peaks.map { it.toRecord() },
                            tolerancePpm = _digitizerState.value.tolerancePpm,
                            updatedAtMillis = now
                        )
                    } else profile
                }.sortedByDescending { it.updatedAtMillis }
                _profiles.value = updatedList
                _activeProfile.value = updatedList.firstOrNull { it.id == activeId }
                withContext(Dispatchers.IO) {
                    store.saveIndex(CarbonNmrWorkspaceIndex(activeProfileId = activeId, profiles = updatedList))
                }
                _thumbnailCacheVersion.update { it + 1 }
            }
            _saveStatus.value = "Saved"
        }
    }

    // --- Peak Spectral Matching & Analysis ---

    fun analyzeSpectrum() {
        analyzeSpectrumInternal()
        scheduleAutoSave()
    }

    private fun analyzeSpectrumInternal() {
        val state = _digitizerState.value
        val tol = state.tolerancePpm

        val matches = state.peaks.map { peak ->
            val matchingShifts = nmrDatabase.filter { ref ->
                peak.ppm >= (ref.minPpm - tol) && peak.ppm <= (ref.maxPpm + tol)
            }
            Carbon13PeakMatch(peak, matchingShifts)
        }

        _digitizerState.update {
            it.copy(
                peakMatches = matches,
                hasUnanalyzedChanges = false,
                isAnalyzing = false
            )
        }
    }

    fun generateReport(): String {
        val state = _digitizerState.value
        val cal = _calibration.value
        val profile = _activeProfile.value

        val sb = StringBuilder()
        sb.appendLine("13C-NMR SPECTRAL DIGITIZER REPORT")
        sb.appendLine("=================================")
        if (profile != null) {
            sb.appendLine("Spectrum: ${profile.title}")
            sb.appendLine("Conditions: ${profile.solvent} • ${profile.frequencyMHz} MHz")
            if (profile.notes.isNotBlank()) {
                sb.appendLine("Notes: ${profile.notes}")
            }
        }
        sb.appendLine("Calibration Range: ${String.format(Locale.US, "%.1f", cal.startAnchor.ppm)} ppm → ${String.format(Locale.US, "%.1f", cal.endAnchor.ppm)} ppm")
        sb.appendLine("Tolerance Window: ±${String.format(Locale.US, "%.1f", state.tolerancePpm)} ppm")
        sb.appendLine("Digitized Peaks Count: ${state.peaks.size}")
        sb.appendLine()

        state.peakMatches.forEachIndexed { index, match ->
            val p = match.peak
            val typeStr = if (p.carbonType != CarbonType.UNASSIGNED) " (${p.carbonType.code})" else ""
            sb.appendLine("[Peak ${index + 1}] δ ${String.format(Locale.US, "%.1f", p.ppm)} ppm$typeStr")
            sb.appendLine("  Classification: ${p.carbonType.label} — ${p.carbonType.deptHint}")
            if (match.matchedShifts.isEmpty()) {
                sb.appendLine("  No database shift match within ±${String.format(Locale.US, "%.1f", state.tolerancePpm)} ppm.")
            } else {
                sb.appendLine("  Matched Functional Environments (${match.matchedShifts.size}):")
                match.matchedShifts.forEach { ref ->
                    sb.appendLine("   • ${ref.carbonEnvironment} (${ref.functionalGroup}, ${String.format(Locale.US, "%.1f", ref.minPpm)} – ${String.format(Locale.US, "%.1f", ref.maxPpm)} ppm)")
                    sb.appendLine("     Note: ${ref.notes}")
                }
            }
            sb.appendLine()
        }

        return sb.toString()
    }

    // --- Chemical Shift Library Actions ---

    fun updateInput(input: String) {
        _inputShift.value = input
        filterResults(input, _selectedCategory.value)
    }

    fun setCategory(category: String) {
        _selectedCategory.value = category
        filterResults(_inputShift.value, category)
    }

    private fun filterResults(input: String, category: String) {
        val shift = input.trim().toDoubleOrNull()
        val tolerance = 5.0 // ¹³C standard tolerance window ±5.0 ppm

        val categoryFiltered = if (category == "All") {
            nmrDatabase
        } else {
            nmrDatabase.filter { it.category.equals(category, ignoreCase = true) }
        }

        if (shift == null) {
            _searchResults.value = categoryFiltered
            return
        }

        val filteredList = categoryFiltered.filter { peak ->
            shift >= (peak.minPpm - tolerance) && shift <= (peak.maxPpm + tolerance)
        }

        _searchResults.value = filteredList
    }
}
