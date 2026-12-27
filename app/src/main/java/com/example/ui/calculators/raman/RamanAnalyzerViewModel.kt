package com.example.ui.calculators.raman

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DbLoadState
import com.example.data.ir.CalibrationAnchor
import com.example.data.ir.CalibrationPinType
import com.example.data.ir.IrCalibrationAxis
import com.example.data.ir.IrCalibrationEngine
import com.example.data.ir.IrMarker
import com.example.data.ir.NormalizedPoint
import com.example.data.raman.RamanCalHandle2D
import com.example.data.raman.RamanCalibration2D
import com.example.data.raman.RamanCalibration2DEngine
import com.example.data.raman.RamanCompoundDatabase
import com.example.data.raman.RamanCompoundMatcher
import com.example.data.raman.RamanDomainFilter
import com.example.data.raman.RamanLoadedLibrary
import com.example.data.raman.RamanMatchResult
import com.example.data.raman.RamanMatchSourceMode
import com.example.data.raman.RamanParsedXySpectrum
import com.example.data.raman.RamanPeakSortMode
import com.example.data.raman.RamanReferenceCompound
import com.example.data.raman.RamanRegionMode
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

data class RamanPeak(
    val minWavenumber: Int,
    val maxWavenumber: Int,
    val bond: String,
    val functionalGroup: String,
    val intensity: String
)

/**
 * Active reference stick overlay item pinned onto Tab 1's Raman Digitizer canvas.
 * Supports up to 2 simultaneous candidates (`colorSlot = 0` Emerald, `colorSlot = 1` Magenta).
 */
data class RamanOverlayEntry(
    val compound: RamanReferenceCompound,
    val labelName: String,
    val scoreLabel: String,
    val colorSlot: Int,
    val isVisible: Boolean = true
)

class RamanAnalyzerViewModel : ViewModel() {

    companion object {
        private const val AUTO_SAVE_DEBOUNCE_MS = 300L
        private const val COMPOUND_MATCH_DEBOUNCE_MS = 80L

        /**
         * Curated characteristic Raman shift database with proper Unicode chemical subscripts,
         * superscripts, and en-dashes. Exposed on companion object so pure JVM tests can inspect
         * notation and search normalization without Android Bitmap initialization.
         */
        val DEFAULT_RAMAN_DATABASE: List<RamanPeak> = listOf(
            // Polymer & Biopolymer Specific
            RamanPeak(500, 540, "S–S stretch", "Disulfides (Proteins, Cross-linking)", "Strong"),
            RamanPeak(600, 700, "C–S stretch", "Thioethers, Cysteine", "Medium"),
            RamanPeak(800, 900, "O–O stretch", "Peroxides (Initiators)", "Strong"),
            RamanPeak(1050, 1150, "C–O–C stretch", "Glycosidic Linkages (Alginate, Chitosan, PEG)", "Strong"),
            RamanPeak(1000, 1100, "C–C alicyclic/aliphatic chain", "Polymer Backbones", "Medium-Strong"),
            RamanPeak(1620, 1680, "C=C stretch", "Alkenes (Unsaturated polymers, Monomers)", "Strong"),
            RamanPeak(1580, 1620, "C=C stretch", "Aromatic rings (Polystyrene, Lignin)", "Strong"),

            // Carbon & Hybridization (sp² / sp³)
            RamanPeak(1320, 1360, "sp³ diamond / D-band", "Carbon (sp³ C–C, Disordered sp² edges)", "Strong"),
            RamanPeak(1570, 1600, "sp² G-band (E₂g)", "Graphene, Carbon Nanotubes, sp² Carbon", "Very Strong"),
            RamanPeak(2650, 2720, "sp² 2D-band", "Graphene & Graphitic Carbon Layers", "Strong"),

            // Proteins & Amino Acids
            RamanPeak(1630, 1680, "Amide I (C=O stretch)", "Proteins / Peptides", "Medium-Strong"),
            RamanPeak(1510, 1580, "Amide II (N–H bend, C–N stretch)", "Proteins / Peptides", "Weak"),
            RamanPeak(1250, 1350, "Amide III (C–N stretch, N–H bend)", "Proteins / Peptides", "Medium"),
            RamanPeak(1000, 1005, "Phenyl ring breathing", "Phenylalanine (Very sharp)", "Very Strong"),
            RamanPeak(830, 850, "Tyrosine doublet", "Tyrosine", "Medium"),
            RamanPeak(750, 760, "Indole ring breathing", "Tryptophan", "Strong"),

            // Nucleotides, Phosphates & Oxyanions
            RamanPeak(1080, 1100, "PO₂⁻ symmetric stretch", "DNA/RNA Backbone", "Strong"),
            RamanPeak(950, 980, "PO₄³⁻ symmetric stretch", "Phosphates, Hydroxyapatite", "Strong"),
            RamanPeak(780, 800, "O–P–O stretch", "Nucleic Acids", "Medium"),
            RamanPeak(980, 995, "SO₄²⁻ symmetric stretch", "Sulfates (Inorganic Oxyanion)", "Very Strong"),
            RamanPeak(1070, 1095, "CO₃²⁻ symmetric stretch", "Carbonates (Calcite, Aragonite)", "Strong"),
            RamanPeak(1040, 1070, "NO₃⁻ symmetric stretch", "Nitrates (Inorganic Oxyanion)", "Very Strong"),
            RamanPeak(925, 945, "ClO₄⁻ symmetric stretch", "Perchlorates (Reference Standard)", "Very Strong"),

            // Common Organic & Aliphatic
            RamanPeak(2100, 2260, "C≡C stretch", "Alkynes", "Very Strong"),
            RamanPeak(2220, 2260, "C≡N stretch", "Nitriles", "Strong"),
            RamanPeak(1400, 1450, "N=N stretch", "Azo compounds", "Strong"),
            RamanPeak(2550, 2600, "S–H stretch", "Thiols", "Strong"),
            RamanPeak(2850, 2950, "C–H stretch", "Aliphatic (Symmetric & Asymmetric)", "Strong"),
            RamanPeak(3000, 3100, "C–H stretch", "Aromatic & Alkene", "Medium"),
            RamanPeak(3200, 3600, "O–H stretch", "H₂O, Alcohols (Broad & Weak in Raman)", "Weak/Broad"),
            RamanPeak(3300, 3500, "N–H / –NH₂ stretch", "Amines, Amides", "Medium"),
            RamanPeak(1650, 1750, "C=O stretch", "Carbonyls (Esters, Ketones)", "Medium-Strong"),
            RamanPeak(1440, 1465, "CH₂ / CH₃ deformation", "Aliphatic bending", "Medium-Strong"),
            RamanPeak(1370, 1390, "CH₃ symmetric deformation", "Alkyl groups", "Medium"),

            // Inorganic Oxides & Metal-Ligands
            RamanPeak(400, 600, "M–O stretch", "Metal–Oxygen bonds", "Strong"),
            RamanPeak(200, 400, "M–N stretch", "Metal–Nitrogen (Coordination complexes)", "Medium"),
            RamanPeak(300, 400, "M–S stretch", "Metal–Sulfur", "Strong"),
            RamanPeak(140, 155, "TiO₂ Eg mode", "Anatase TiO₂ Nanoparticles", "Very Strong"),
            RamanPeak(440, 470, "SiO₂ / Si–O–Si bend", "Quartz, Silica Glass (SiO₂)", "Strong"),
            RamanPeak(660, 680, "Fe₃O₄ A₁g mode", "Magnetite (Fe₃O₄) Iron Oxide", "Strong"),

            // Halogens & Specialized Rings
            RamanPeak(550, 750, "C–Cl stretch", "Alkyl chlorides", "Strong"),
            RamanPeak(500, 600, "C–Br stretch", "Alkyl bromides", "Strong"),
            RamanPeak(450, 500, "C–I stretch", "Alkyl iodides", "Strong"),
            RamanPeak(1000, 1400, "C–F stretch", "Fluorocarbons", "Medium"),
            RamanPeak(450, 550, "Si–O–Si stretch", "Siloxanes (PDMS)", "Strong"),
            RamanPeak(700, 800, "C–Si stretch", "Silanes, Silicones", "Strong"),
            RamanPeak(1300, 1370, "N–O symmetric stretch", "Nitro compounds", "Strong"),
            RamanPeak(1030, 1060, "S=O stretch", "Sulfoxides", "Strong"),
            RamanPeak(1120, 1160, "SO₂ symmetric stretch", "Sulfones", "Strong"),
            RamanPeak(1050, 1250, "C=S stretch", "Thiocarbonyls", "Strong"),
            RamanPeak(990, 1010, "Pyridine ring breathing", "Pyridine derivatives", "Very Strong"),
            RamanPeak(1330, 1350, "Imidazolium ring breathing", "Ionic liquids, Histidine", "Strong"),
            RamanPeak(1250, 1260, "Epoxide ring breathing", "Epoxies, Cross-linkers", "Medium-Strong")
        )

        /**
         * Normalizes chemical Unicode subscripts, superscripts, charges, and dashes into lowercase
         * plain ASCII so searches match both `PO4` / `PO4 3-` / `TiO2` / `CH2` / `sp2` / `C-F`
         * and `PO₄³⁻` / `TiO₂` / `CH₂` / `sp²` / `C–F`.
         */
        fun normalizeChemicalText(input: String): String {
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    '₀' -> sb.append('0')
                    '₁' -> sb.append('1')
                    '₂' -> sb.append('2')
                    '₃' -> sb.append('3')
                    '₄' -> sb.append('4')
                    '₅' -> sb.append('5')
                    '₆' -> sb.append('6')
                    '₇' -> sb.append('7')
                    '₈' -> sb.append('8')
                    '₉' -> sb.append('9')
                    '⁰' -> sb.append('0')
                    '¹' -> sb.append('1')
                    '²' -> sb.append('2')
                    '³' -> sb.append('3')
                    '⁴' -> sb.append('4')
                    '⁵' -> sb.append('5')
                    '⁶' -> sb.append('6')
                    '⁷' -> sb.append('7')
                    '⁸' -> sb.append('8')
                    '⁹' -> sb.append('9')
                    '⁺' -> sb.append('+')
                    '⁻' -> sb.append('-')
                    '–', '—', '−' -> sb.append('-')
                    '≡' -> sb.append("≡")
                    else -> sb.append(ch.lowercaseChar())
                }
            }
            return sb.toString()
        }

        private fun normalizeCompact(input: String): String =
            normalizeChemicalText(input).replace(" ", "")
    }

    // Tab Selection: 0 = Raman Digitizer, 1 = Raman Library, 2 = Compound Match
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    // --- Workspace Persistence State ---
    private var store: RamanWorkspaceStore? = null
    private var isInitialized = false
    private var autoSaveJob: Job? = null
    private var activeIsSampleChart = false
    private var activeImageFileName: String? = null

    private val _profiles = MutableStateFlow<List<RamanSpectrumProfile>>(emptyList())
    val profiles: StateFlow<List<RamanSpectrumProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    val activeProfile: StateFlow<RamanSpectrumProfile?> = combine(_profiles, _activeProfileId) { list, id ->
        list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _saveStatus = MutableStateFlow("Saved")
    val saveStatus: StateFlow<String> = _saveStatus.asStateFlow()

    private val _thumbnailCacheVersion = MutableStateFlow(0)
    val thumbnailCacheVersion: StateFlow<Int> = _thumbnailCacheVersion.asStateFlow()

    // --- Raman Digitizer State ---
    private val _spectrumBitmap = MutableStateFlow<Bitmap?>(null)
    val spectrumBitmap: StateFlow<Bitmap?> = _spectrumBitmap.asStateFlow()

    // Per-marker Y positions and optional assignment notes (kept separate so shared IrMarker stays untouched)
    private val _markerYPositions = MutableStateFlow<Map<String, Float>>(emptyMap())
    private val _markerNotes = MutableStateFlow<Map<String, String>>(emptyMap())
    val markerNotes: StateFlow<Map<String, String>> = _markerNotes.asStateFlow()

    // Default Raman Calibration: Left Anchor 0 cm⁻¹ (normalizedX = 0.08f), Right Anchor 3500 cm⁻¹ (normalizedX = 0.95f)
    private val _calibration = MutableStateFlow(
        IrCalibrationAxis(
            startAnchor = CalibrationAnchor(normalizedX = 0.08f, wavenumber = 0f, normalizedY = 0.86f),
            endAnchor = CalibrationAnchor(normalizedX = 0.95f, wavenumber = 3500f, normalizedY = 0.86f),
            midAnchor = null,
            axisY = 0.86f
        )
    )
    val calibration: StateFlow<IrCalibrationAxis> = _calibration.asStateFlow()

    private val _calibration2D = MutableStateFlow(RamanCalibration2D())
    val calibration2D: StateFlow<RamanCalibration2D> = _calibration2D.asStateFlow()

    private val _digitizerUiState = MutableStateFlow(RamanDigitizerUiState())
    val digitizerUiState: StateFlow<RamanDigitizerUiState> = _digitizerUiState.asStateFlow()

    // Database
    val ramanDatabase: List<RamanPeak> = DEFAULT_RAMAN_DATABASE

    // --- Search & Library State ---
    private val _inputWavenumber = MutableStateFlow("")
    val inputWavenumber: StateFlow<String> = _inputWavenumber.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    val categories = listOf(
        "All",
        "Polymers & Backbone",
        "Carbon & sp²/sp³",
        "Proteins & Amino Acids",
        "Nucleic Acids & Oxyanions",
        "C–H & Aliphatic",
        "Double & Triple Bonds",
        "Inorganic & Rings"
    )

    private val _searchResults = MutableStateFlow<List<RamanPeak>>(ramanDatabase)
    val searchResults: StateFlow<List<RamanPeak>> = _searchResults.asStateFlow()

    // --- Tab 3: Offline Raman Compound Match State ---
    private val _loadedCompoundLibrary = MutableStateFlow(RamanCompoundDatabase.starterLibrary())
    val dbLoadState: StateFlow<DbLoadState> = RamanCompoundDatabase.loadState

    private val _compoundDbStatus = MutableStateFlow("Loading offline library...")
    val compoundDbStatus: StateFlow<String> = _compoundDbStatus.asStateFlow()

    private val _isCompoundDbLoading = MutableStateFlow(false)
    val isCompoundDbLoading: StateFlow<Boolean> = _isCompoundDbLoading.asStateFlow()

    private val _compoundDomainFilter = MutableStateFlow(RamanDomainFilter.ALL)
    val compoundDomainFilter: StateFlow<RamanDomainFilter> = _compoundDomainFilter.asStateFlow()

    private val _compoundRegionMode = MutableStateFlow(RamanRegionMode.FULL_SPECTRUM)
    val compoundRegionMode: StateFlow<RamanRegionMode> = _compoundRegionMode.asStateFlow()

    private val _compoundSearchQuery = MutableStateFlow("")
    val compoundSearchQuery: StateFlow<String> = _compoundSearchQuery.asStateFlow()

    private val _compoundMatchResults = MutableStateFlow<List<RamanMatchResult>>(emptyList())
    val compoundMatchResults: StateFlow<List<RamanMatchResult>> = _compoundMatchResults.asStateFlow()

    private val _isMatchingCompounds = MutableStateFlow(false)
    val isMatchingCompounds: StateFlow<Boolean> = _isMatchingCompounds.asStateFlow()

    private val _matchSourceMode = MutableStateFlow(RamanMatchSourceMode.PHOTO_PINS)
    val matchSourceMode: StateFlow<RamanMatchSourceMode> = _matchSourceMode.asStateFlow()

    private val _rawXyInputText = MutableStateFlow("")
    val rawXyInputText: StateFlow<String> = _rawXyInputText.asStateFlow()

    private val _parsedXySpectrum = MutableStateFlow<RamanParsedXySpectrum?>(null)
    val parsedXySpectrum: StateFlow<RamanParsedXySpectrum?> = _parsedXySpectrum.asStateFlow()

    private val _xyParseError = MutableStateFlow<String?>(null)
    val xyParseError: StateFlow<String?> = _xyParseError.asStateFlow()

    private val _expandedMatchId = MutableStateFlow<String?>(null)
    val expandedMatchId: StateFlow<String?> = _expandedMatchId.asStateFlow()

    // Max 2 live reference stick overlays on Tab 1 (slot 0 = Emerald, slot 1 = Magenta)
    private val _overlayCompounds = MutableStateFlow<List<RamanOverlayEntry>>(emptyList())
    val overlayCompounds: StateFlow<List<RamanOverlayEntry>> = _overlayCompounds.asStateFlow()

    val overlayCompoundIds: StateFlow<Set<String>> = _overlayCompounds
        .combine(_selectedTab) { list, _ -> list.map { it.compound.id }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private data class RamanMatchQueryInput(
        val sourceMode: RamanMatchSourceMode,
        val pinShifts: List<Float>,
        val pinIntensities: List<Float>,
        val rawXy: RamanParsedXySpectrum?,
        val toleranceCm: Float,
        val minShift: Float,
        val maxShift: Float,
        val domainFilter: RamanDomainFilter,
        val regionMode: RamanRegionMode,
        val library: RamanLoadedLibrary
    )

    init {
        viewModelScope.launch {
            val baseInputs = combine(
                _digitizerUiState,
                _calibration,
                _compoundDomainFilter,
                _compoundRegionMode
            ) { digitizer, cal, domain, region ->
                val minShift = minOf(cal.startAnchor.wavenumber, cal.endAnchor.wavenumber)
                val maxShift = maxOf(cal.startAnchor.wavenumber, cal.endAnchor.wavenumber)
                val shifts = digitizer.markers.map { it.wavenumber }
                val relInts = digitizer.markers.map { m ->
                    digitizer.pinRelIntensities[m.id] ?: m.transmission.coerceIn(0f, 100f)
                }
                RamanMatchQueryInput(
                    sourceMode = _matchSourceMode.value,
                    pinShifts = shifts,
                    pinIntensities = relInts,
                    rawXy = _parsedXySpectrum.value,
                    toleranceCm = digitizer.toleranceCm,
                    minShift = minShift,
                    maxShift = maxShift,
                    domainFilter = domain,
                    regionMode = region,
                    library = _loadedCompoundLibrary.value
                )
            }
            val modeAndXy = combine(_matchSourceMode, _parsedXySpectrum) { mode, xy -> mode to xy }
            combine(baseInputs, _loadedCompoundLibrary, modeAndXy) { base, lib, (mode, xy) ->
                base.copy(library = lib, sourceMode = mode, rawXy = xy)
            }
                .distinctUntilChanged()
                .collectLatest { input ->
                    when (input.sourceMode) {
                        RamanMatchSourceMode.PHOTO_PINS -> {
                            if (input.pinShifts.isEmpty()) {
                                _compoundMatchResults.value = emptyList()
                                _isMatchingCompounds.value = false
                                return@collectLatest
                            }
                            _isMatchingCompounds.value = true
                            delay(COMPOUND_MATCH_DEBOUNCE_MS)
                            val results = withContext(Dispatchers.Default) {
                                RamanCompoundMatcher.matchCompounds(
                                    userPinShifts = input.pinShifts,
                                    library = input.library.compounds,
                                    toleranceCm = input.toleranceCm,
                                    minShift = input.minShift,
                                    maxShift = input.maxShift,
                                    domainFilter = input.domainFilter,
                                    regionMode = input.regionMode,
                                    userPinIntensities = input.pinIntensities
                                )
                            }
                            _compoundMatchResults.value = results
                            _isMatchingCompounds.value = false
                        }
                        RamanMatchSourceMode.RAW_XY_HQI -> {
                            val xy = input.rawXy
                            if (xy == null) {
                                _compoundMatchResults.value = emptyList()
                                _isMatchingCompounds.value = false
                                return@collectLatest
                            }
                            _isMatchingCompounds.value = true
                            delay(COMPOUND_MATCH_DEBOUNCE_MS)
                            val results = withContext(Dispatchers.Default) {
                                RamanCompoundMatcher.matchFullSpectrumHqi(
                                    spectrum = xy,
                                    library = input.library.compounds,
                                    domainFilter = input.domainFilter,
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
        val wsStore = RamanWorkspaceStore.fromContext(context)
        store = wsStore

        viewModelScope.launch {
            val loadedIndex = withContext(Dispatchers.IO) { wsStore.loadIndex() }
            if (loadedIndex.profiles.isEmpty()) {
                val seededProfile = withContext(Dispatchers.IO) {
                    val sampleBitmap = RamanSampleSpectrumGenerator.generateSampleSpectrumBitmap()
                    val profileId = UUID.randomUUID().toString()
                    val cal = defaultCalibration()
                    val cal2d = defaultCalibration2D()
                    val peaks = buildPolystyrenePresetRecords(cal, cal2d)
                    val imageName = wsStore.saveImage(profileId, sampleBitmap)
                    val now = System.currentTimeMillis()
                    val profile = RamanSpectrumProfile(
                        id = profileId,
                        title = "Polystyrene Std",
                        laserWavelengthNm = 532,
                        sampleState = "Film",
                        notes = "Built-in Raman reference spectrum (0–3500 cm⁻¹, 0–100%).",
                        imageFileName = imageName,
                        isSampleChart = true,
                        calibration = cal.toRamanRecord(cal2d),
                        peaks = peaks,
                        toleranceCm = 25f,
                        createdAtMillis = now,
                        updatedAtMillis = now
                    )
                    wsStore.saveIndex(
                        RamanWorkspaceIndex(
                            activeProfileId = profile.id,
                            profiles = listOf(profile)
                        )
                    )
                    profile to sampleBitmap
                }
                _profiles.value = listOf(seededProfile.first)
                _activeProfileId.value = seededProfile.first.id
                applyProfileToUi(seededProfile.first, seededProfile.second, autoAnalyze = true)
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
        startAnchor = CalibrationAnchor(normalizedX = 0.08f, wavenumber = 0f, normalizedY = 0.86f),
        endAnchor = CalibrationAnchor(normalizedX = 0.95f, wavenumber = 3500f, normalizedY = 0.86f),
        midAnchor = null,
        axisY = 0.86f
    )

    private fun defaultCalibration2D(): RamanCalibration2D = RamanCalibration2D(
        iMin = 0f,
        iMax = 100f,
        yMaxAnchorX = 0.08f,
        yMaxAnchorY = 0.08f,
        autoNormalize = true
    )

    /**
     * Exact 5-pin Polystyrene Std preset sitting cleanly on each Lorentzian peak apex:
     * 1002 cm⁻¹ · 100%, 1438 cm⁻¹ · 55%, 1602 cm⁻¹ · 78%, 2920 cm⁻¹ · 88%, 3059 cm⁻¹ · 68%.
     */
    private fun buildPolystyrenePresetRecords(
        cal: IrCalibrationAxis,
        cal2d: RamanCalibration2D
    ): List<RamanPeakRecord> {
        val specs = listOf(
            Pair(1002f, 98.0f),
            Pair(1438f, 53.9f),
            Pair(1602f, 76.44f),
            Pair(2920f, 86.24f),
            Pair(3059f, 66.64f)
        )
        val rawMap = LinkedHashMap<String, Float>()
        val ids = specs.map { UUID.randomUUID().toString() }
        specs.forEachIndexed { idx, (_, rawInt) -> rawMap[ids[idx]] = rawInt }
        val relMap = RamanCalibration2DEngine.computeRelativeIntensities(
            rawIntensities = rawMap,
            iMin = cal2d.iMin,
            iMax = cal2d.iMax,
            autoNormalize = cal2d.autoNormalize
        )
        return specs.mapIndexed { idx, (shift, rawInt) ->
            val (nx, ny) = RamanCalibration2DEngine.projectToNormalized(shift, rawInt, cal, cal2d)
            val id = ids[idx]
            val rel = relMap[id] ?: rawInt
            RamanPeakRecord(
                id = id,
                normalizedX = nx,
                normalizedY = ny,
                wavenumber = shift,
                transmission = rel,
                intensity = rawInt,
                relIntensity = rel,
                assignmentNote = ""
            )
        }
    }

    private fun computePinIntensityPair(
        markers: List<IrMarker>,
        yMap: Map<String, Float>,
        cal: IrCalibrationAxis,
        cal2d: RamanCalibration2D
    ): Pair<Map<String, Float>, Map<String, Float>> {
        val rawMap = LinkedHashMap<String, Float>(markers.size)
        for (m in markers) {
            val ny = yMap[m.id] ?: cal.axisY
            val raw = RamanCalibration2DEngine.calculateIntensity(m.normalizedX, ny, cal, cal2d)
            rawMap[m.id] = raw
        }
        val relMap = RamanCalibration2DEngine.computeRelativeIntensities(
            rawIntensities = rawMap,
            iMin = cal2d.iMin,
            iMax = cal2d.iMax,
            autoNormalize = cal2d.autoNormalize
        )
        return rawMap to relMap
    }

    private fun applyProfileToUi(
        profile: RamanSpectrumProfile,
        bitmap: Bitmap?,
        autoAnalyze: Boolean
    ) {
        activeIsSampleChart = profile.isSampleChart
        activeImageFileName = profile.imageFileName
        val cal = profile.calibration.toAxis()
        val cal2d = profile.calibration.toCalibration2D()
        val baseMarkers = profile.peaks.map { it.toMarker() }
        val yMap = profile.peaks.associate { it.id to it.normalizedY }
        val noteMap = profile.peaks.associate { it.id to it.assignmentNote }.filterValues { it.isNotBlank() }

        // If a legacy sample chart was saved with old centered Y=0.50, preserve exact Y coordinates
        // unless it's a fresh profile. Compute calibrated raw & relative intensities live.
        val (rawMap, relMap) = computePinIntensityPair(baseMarkers, yMap, cal, cal2d)
        val markers = baseMarkers.map { m ->
            m.copy(transmission = relMap[m.id] ?: m.transmission)
        }

        _spectrumBitmap.value = bitmap
        _calibration.value = cal
        _calibration2D.value = cal2d
        _markerYPositions.value = yMap
        _markerNotes.value = noteMap

        val matches = if (autoAnalyze && markers.isNotEmpty()) {
            markers.map { marker ->
                RamanPeakMatch(
                    marker = marker,
                    matchedPeaks = findMatchingPeaks(marker.wavenumber, profile.toleranceCm),
                    intensity = rawMap[marker.id] ?: 0f,
                    relIntensity = relMap[marker.id] ?: 0f
                )
            }.sortedBy { it.marker.wavenumber }
        } else {
            emptyList()
        }

        val firstId = markers.firstOrNull()?.id
        val highlightedMarkers = markers.map { it.copy(isSelected = it.id == firstId) }
        _digitizerUiState.value = RamanDigitizerUiState(
            markers = highlightedMarkers,
            peakMatches = matches.map { m ->
                m.copy(marker = m.marker.copy(isSelected = m.marker.id == firstId))
            },
            selectedMarkerId = firstId,
            selectedPeakId = firstId,
            selectedCalibrationPin = null,
            selectedCalHandle2D = null,
            calibration2D = cal2d,
            markerNormY = yMap,
            pinIntensities = rawMap,
            pinRelIntensities = relMap,
            peakSortMode = _digitizerUiState.value.peakSortMode,
            hasUnanalyzedChanges = !autoAnalyze && markers.isNotEmpty(),
            isAnalyzing = false,
            toleranceCm = profile.toleranceCm
        )
    }

    private fun snapshotActiveProfile(): RamanSpectrumProfile? {
        val id = _activeProfileId.value ?: return null
        val existing = _profiles.value.firstOrNull { it.id == id } ?: return null
        val yMap = _markerYPositions.value
        val noteMap = _markerNotes.value
        val state = _digitizerUiState.value
        val peakRecords = state.markers.map { marker ->
            marker.toRamanRecord(
                normalizedY = yMap[marker.id] ?: _calibration.value.axisY,
                intensity = state.pinIntensities[marker.id],
                relIntensity = state.pinRelIntensities[marker.id],
                assignmentNote = noteMap[marker.id] ?: ""
            )
        }
        return existing.copy(
            imageFileName = activeImageFileName,
            isSampleChart = activeIsSampleChart,
            calibration = _calibration.value.toRamanRecord(_calibration2D.value),
            peaks = peakRecords,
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
            val indexToSave = RamanWorkspaceIndex(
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
        val indexToSave = RamanWorkspaceIndex(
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

    suspend fun loadThumbnailForProfile(profile: RamanSpectrumProfile): Bitmap? {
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

        // Synchronously snapshot current profile into list before switching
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
                    RamanWorkspaceIndex(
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
        laserWavelengthNm: Int,
        sampleState: String,
        notes: String
    ) {
        val snapshot = snapshotActiveProfile()
        val baseList = if (snapshot != null) {
            _profiles.value.map { if (it.id == snapshot.id) snapshot else it }
        } else {
            _profiles.value
        }
        val nextNum = baseList.size + 1
        val safeTitle = title.trim().ifBlank { "Raman Spectrum #$nextNum" }
        val now = System.currentTimeMillis()
        val newProfile = RamanSpectrumProfile(
            id = UUID.randomUUID().toString(),
            title = safeTitle,
            laserWavelengthNm = laserWavelengthNm,
            sampleState = sampleState.ifBlank { "Powder" },
            notes = notes.trim(),
            imageFileName = null,
            isSampleChart = false,
            calibration = defaultCalibration().toRamanRecord(defaultCalibration2D()),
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
                        RamanWorkspaceIndex(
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
        laserWavelengthNm: Int,
        sampleState: String,
        notes: String
    ) {
        val safeTitle = title.trim().ifBlank { "Untitled Raman Spectrum" }
        val now = System.currentTimeMillis()
        _profiles.value = _profiles.value.map { profile ->
            if (profile.id == profileId) {
                profile.copy(
                    title = safeTitle,
                    laserWavelengthNm = laserWavelengthNm,
                    sampleState = sampleState.ifBlank { "Powder" },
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
            val fresh = RamanSpectrumProfile(
                id = UUID.randomUUID().toString(),
                title = "Raman Spectrum #1",
                laserWavelengthNm = 532,
                sampleState = "Powder",
                notes = "",
                imageFileName = null,
                isSampleChart = false,
                calibration = defaultCalibration().toRamanRecord(defaultCalibration2D()),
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
                            RamanWorkspaceIndex(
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

    // --- Tab & Image Actions ---

    fun setTab(index: Int) {
        _selectedTab.value = index
    }

    fun loadDatabase(context: Context) {
        ensureCompoundLibraryLoaded(context.applicationContext)
    }

    private fun ensureCompoundLibraryLoaded(appContext: Context) {
        if (_loadedCompoundLibrary.value.isFullAssetLoaded || dbLoadState.value.isLoading) return
        _isCompoundDbLoading.value = true
        viewModelScope.launch {
            val loaded = RamanCompoundDatabase.loadDatabase(appContext)
            _loadedCompoundLibrary.value = loaded
            _compoundDbStatus.value = loaded.statusLabel
            _isCompoundDbLoading.value = false
        }
    }

    fun setCompoundDomainFilter(filter: RamanDomainFilter) {
        _compoundDomainFilter.value = filter
    }

    fun setCompoundRegionMode(mode: RamanRegionMode) {
        _compoundRegionMode.value = mode
    }

    fun setCompoundSearchQuery(query: String) {
        _compoundSearchQuery.value = query
    }

    fun setMatchSourceMode(mode: RamanMatchSourceMode) {
        _matchSourceMode.value = mode
    }

    fun setExpandedMatchId(compoundId: String?) {
        _expandedMatchId.value = compoundId
    }

    fun importRawXyText(rawText: String, sourceLabel: String = "Pasted XY"): Boolean {
        _rawXyInputText.value = rawText
        val parsed = RamanCompoundMatcher.parseRawXySpectrum(rawText, sourceLabel)
        return parsed.fold(
            onSuccess = { spectrum ->
                _parsedXySpectrum.value = spectrum
                _xyParseError.value = null
                _matchSourceMode.value = RamanMatchSourceMode.RAW_XY_HQI
                true
            },
            onFailure = { error ->
                _xyParseError.value = error.message ?: "Unable to parse Raman XY data."
                false
            }
        )
    }

    fun loadSampleXySpectrum(useAnatase: Boolean = false) {
        val (csv, label) = if (useAnatase) {
            RamanCompoundMatcher.buildSampleAnataseXyCsv() to "Sample Anatase TiO₂ XY"
        } else {
            RamanCompoundMatcher.buildSamplePolystyreneXyCsv() to "Sample Polystyrene XY"
        }
        importRawXyText(csv, sourceLabel = label)
    }

    fun clearRawXySpectrum() {
        _rawXyInputText.value = ""
        _parsedXySpectrum.value = null
        _xyParseError.value = null
    }

    fun toggleOverlayCompound(compoundId: String) {
        val current = _overlayCompounds.value
        val existingIdx = current.indexOfFirst { it.compound.id == compoundId }
        if (existingIdx >= 0) {
            _overlayCompounds.value = current.filterNot { it.compound.id == compoundId }
            return
        }
        val match = _compoundMatchResults.value.firstOrNull { it.compound.id == compoundId }
        val compound = match?.compound
            ?: _loadedCompoundLibrary.value.compounds.firstOrNull { it.id == compoundId }
            ?: return

        val scoreLabel = when {
            match?.hqiPct != null -> String.format(Locale.US, "HQI %.1f%%", match.hqiPct)
            match != null -> "${match.scorePct}%"
            else -> "Ref"
        }

        val usedSlots = current.map { it.colorSlot }.toSet()
        val updated = if (current.size < 2) {
            val freeSlot = if (0 !in usedSlots) 0 else 1
            current + RamanOverlayEntry(
                compound = compound,
                labelName = compound.name,
                scoreLabel = scoreLabel,
                colorSlot = freeSlot,
                isVisible = true
            )
        } else {
            // Replace the oldest entry while keeping the remaining entry's color slot steady.
            val reusedSlot = current.first().colorSlot
            current.drop(1) + RamanOverlayEntry(
                compound = compound,
                labelName = compound.name,
                scoreLabel = scoreLabel,
                colorSlot = reusedSlot,
                isVisible = true
            )
        }
        _overlayCompounds.value = updated
    }

    fun toggleOverlayVisibility(compoundId: String) {
        _overlayCompounds.update { list ->
            list.map { entry ->
                if (entry.compound.id == compoundId) entry.copy(isVisible = !entry.isVisible) else entry
            }
        }
    }

    fun removeOverlayCompound(compoundId: String) {
        _overlayCompounds.update { list ->
            list.filterNot { it.compound.id == compoundId }
        }
    }

    fun generateCompoundMatchReportText(): String {
        val profile = activeProfile.value
        val tol = _digitizerUiState.value.toleranceCm
        val mode = _matchSourceMode.value
        val domain = _compoundDomainFilter.value
        val region = _compoundRegionMode.value
        val pins = _digitizerUiState.value.markers.map { it.wavenumber.roundToInt() }.sorted()
        val rawXy = _parsedXySpectrum.value
        val results = _compoundMatchResults.value
        val expandedId = _expandedMatchId.value

        return buildString {
            appendLine("=== Labrac Raman Identification Report ===")
            if (profile != null) {
                appendLine("Spectrum: ${profile.title} (${profile.laserWavelengthNm} nm · ${profile.sampleState})")
            }
            appendLine("Database: ${_compoundDbStatus.value}")
            appendLine("Mode: ${mode.label}")
            appendLine("Domain: ${domain.label} | Region: ${region.label}")
            appendLine("Search Window: ±${tol.roundToInt()} cm⁻¹")
            if (mode == RamanMatchSourceMode.RAW_XY_HQI) {
                if (rawXy != null) {
                    appendLine(
                        "Raw XY Input: ${rawXy.sourceLabel} (${rawXy.points.size} pts, " +
                            "${rawXy.minShift.roundToInt()}–${rawXy.maxShift.roundToInt()} cm⁻¹)"
                    )
                } else {
                    appendLine("Raw XY Input: None loaded")
                }
            } else {
                val relMap = _digitizerUiState.value.pinRelIntensities
                val pinSummary = _digitizerUiState.value.markers
                    .sortedBy { it.wavenumber }
                    .joinToString(", ") { m ->
                        val rel = (relMap[m.id] ?: m.transmission).roundToInt()
                        "${m.wavenumber.roundToInt()} cm⁻¹ ($rel%)"
                    }
                appendLine("Pinned Peaks (${pins.size}): ${if (pins.isEmpty()) "None" else pinSummary}")
            }
            appendLine()
            if (results.isEmpty()) {
                appendLine("No compound matches available.")
            } else {
                appendLine("Top Matches:")
                results.take(5).forEachIndexed { idx, hit ->
                    val formula = hit.compound.formula.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    val scoreText = if (hit.hqiPct != null) {
                        String.format(Locale.US, "HQI %.1f%%", hit.hqiPct)
                    } else {
                        "${hit.scorePct}% (${hit.matchedUserPeaks}/${hit.totalUserPeaks} pins)"
                    }
                    appendLine("#${idx + 1} ${hit.compound.name}$formula — $scoreText")
                    appendLine("    Source: ${hit.compound.source} | ${hit.compound.category}")
                }

                val detailHit = results.firstOrNull { it.compound.id == expandedId } ?: results.first()
                if (detailHit.peakMatches.isNotEmpty()) {
                    appendLine()
                    val detailFormula = detailHit.compound.formula.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    appendLine("Peak Comparison — ${detailHit.compound.name}$detailFormula")
                    appendLine("Ref cm⁻¹ | Pin cm⁻¹ | Δν | Ref I% | Pin I% | Status")
                    detailHit.peakMatches.forEach { row ->
                        val refTxt = String.format(Locale.US, "%.1f", row.refShift)
                        val obsTxt = row.userShift?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
                        val deltaTxt = row.deltaShift?.let { d ->
                            val r = d.roundToInt()
                            if (r > 0) "+$r" else "$r"
                        } ?: "—"
                        val pinIntTxt = row.userIntensityPct?.let { "${it.roundToInt()}%" } ?: "—"
                        val status = when {
                            row.isMatched -> "Matched"
                            row.isMajor -> "Major missing"
                            else -> "Minor"
                        }
                        appendLine("$refTxt | $obsTxt | $deltaTxt | ${row.refIntensity.roundToInt()}% | $pinIntTxt | $status")
                    }
                }
            }
            appendLine()
            appendLine("Reference Raman spectra derived from ROD (CC0) and Open Specy (CC BY 4.0) — Labrac Offline Library.")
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
        val bitmap = RamanSampleSpectrumGenerator.generateSampleSpectrumBitmap()
        _spectrumBitmap.value = bitmap
        activeIsSampleChart = true

        // Standard 2D Raman calibration: 0..3500 cm⁻¹, 0..100%
        val cal = defaultCalibration()
        val cal2d = defaultCalibration2D()
        _calibration.value = cal
        _calibration2D.value = cal2d

        // Pre-drop all 5 Polystyrene Std pins directly at peak tips
        val records = buildPolystyrenePresetRecords(cal, cal2d)
        val initialMarkers = records.map { it.toMarker() }
        val yMap = records.associate { it.id to it.normalizedY }
        val (rawMap, relMap) = computePinIntensityPair(initialMarkers, yMap, cal, cal2d)
        _markerYPositions.value = yMap
        _markerNotes.value = emptyMap()

        val firstId = initialMarkers.firstOrNull()?.id
        val initialMatches = initialMarkers.map { marker ->
            val matched = findMatchingPeaks(marker.wavenumber, _digitizerUiState.value.toleranceCm)
            RamanPeakMatch(
                marker = marker.copy(transmission = relMap[marker.id] ?: marker.transmission),
                matchedPeaks = matched,
                intensity = rawMap[marker.id] ?: 0f,
                relIntensity = relMap[marker.id] ?: 0f
            )
        }.sortedBy { it.marker.wavenumber }

        _digitizerUiState.update { current ->
            current.copy(
                markers = initialMarkers.map { m ->
                    m.copy(
                        isSelected = m.id == firstId,
                        transmission = relMap[m.id] ?: m.transmission
                    )
                },
                peakMatches = initialMatches.map { m ->
                    m.copy(marker = m.marker.copy(isSelected = m.marker.id == firstId))
                },
                selectedMarkerId = firstId,
                selectedPeakId = firstId,
                selectedCalibrationPin = null,
                selectedCalHandle2D = null,
                calibration2D = cal2d,
                markerNormY = yMap,
                pinIntensities = rawMap,
                pinRelIntensities = relMap,
                hasUnanalyzedChanges = false
            )
        }
        persistActiveBitmapAsync(bitmap)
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
                markerNormY = emptyMap(),
                pinIntensities = emptyMap(),
                pinRelIntensities = emptyMap(),
                hasUnanalyzedChanges = false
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

    // --- Calibration & Marker Operations ---

    fun updateCalibration(axis: IrCalibrationAxis) {
        val safeStartY = axis.resolvedStartY()
        val safeEndY = axis.resolvedEndY()
        val safeMid = axis.midAnchor?.let { mid ->
            val fallbackMidY = IrCalibrationEngine.interpolateSegmentY(
                normalizedX = mid.normalizedX,
                x1 = axis.startAnchor.normalizedX,
                y1 = safeStartY,
                x2 = axis.endAnchor.normalizedX,
                y2 = safeEndY
            )
            mid.copy(normalizedY = mid.resolvedY(fallbackMidY))
        }
        val normalizedAxis = axis.copy(
            startAnchor = axis.startAnchor.copy(normalizedY = safeStartY),
            endAnchor = axis.endAnchor.copy(normalizedY = safeEndY),
            midAnchor = safeMid,
            axisY = ((safeStartY + safeEndY) / 2f).coerceIn(0.03f, 0.97f)
        )
        _calibration.value = normalizedAxis
        val cal2d = _calibration2D.value
        val yMap = _markerYPositions.value
        _digitizerUiState.update { current ->
            val shiftedMarkers = current.markers.map { marker ->
                val ny = yMap[marker.id] ?: normalizedAxis.axisY
                val newShift = RamanCalibration2DEngine.calculateShift2D(marker.normalizedX, ny, normalizedAxis, cal2d)
                marker.copy(wavenumber = newShift)
            }
            val (rawMap, relMap) = computePinIntensityPair(shiftedMarkers, yMap, normalizedAxis, cal2d)
            val updated = shiftedMarkers.map { m -> m.copy(transmission = relMap[m.id] ?: m.transmission) }
            current.copy(
                markers = updated,
                calibration2D = cal2d,
                pinIntensities = rawMap,
                pinRelIntensities = relMap,
                hasUnanalyzedChanges = updated.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    fun updateCalibration2D(cal2d: RamanCalibration2D) {
        val safeIMin = if (cal2d.iMin.isFinite()) cal2d.iMin else 0f
        val safeIMax = if (cal2d.iMax.isFinite() && kotlin.math.abs(cal2d.iMax - safeIMin) > 1e-4f) {
            cal2d.iMax
        } else {
            safeIMin + 100f
        }
        val cleanCal2d = cal2d.copy(
            iMin = safeIMin,
            iMax = safeIMax,
            yMaxAnchorX = cal2d.yMaxAnchorX.coerceIn(0.001f, 0.999f),
            yMaxAnchorY = cal2d.yMaxAnchorY.coerceIn(0.02f, 0.97f)
        )
        _calibration2D.value = cleanCal2d
        val cal = _calibration.value
        val yMap = _markerYPositions.value
        _digitizerUiState.update { current ->
            val shiftedMarkers = current.markers.map { marker ->
                val ny = yMap[marker.id] ?: cal.axisY
                val newShift = RamanCalibration2DEngine.calculateShift2D(marker.normalizedX, ny, cal, cleanCal2d)
                marker.copy(wavenumber = newShift)
            }
            val (rawMap, relMap) = computePinIntensityPair(shiftedMarkers, yMap, cal, cleanCal2d)
            val updated = shiftedMarkers.map { m -> m.copy(transmission = relMap[m.id] ?: m.transmission) }
            current.copy(
                markers = updated,
                calibration2D = cleanCal2d,
                pinIntensities = rawMap,
                pinRelIntensities = relMap,
                hasUnanalyzedChanges = updated.isNotEmpty()
            )
        }
        scheduleAutoSave()
    }

    fun updateYBounds(iMin: Float, iMax: Float) {
        val current = _calibration2D.value
        updateCalibration2D(current.copy(iMin = iMin, iMax = iMax))
    }

    fun toggleAutoNormalize() {
        val current = _calibration2D.value
        updateCalibration2D(current.copy(autoNormalize = !current.autoNormalize))
    }

    fun setPeakSortMode(mode: RamanPeakSortMode) {
        _digitizerUiState.update { it.copy(peakSortMode = mode) }
    }

    fun selectCalHandle2D(handle: RamanCalHandle2D?) {
        val mappedPin = when (handle) {
            RamanCalHandle2D.ORIGIN -> CalibrationPinType.START
            RamanCalHandle2D.X_MAX -> CalibrationPinType.END
            RamanCalHandle2D.SPLIT -> CalibrationPinType.MID
            RamanCalHandle2D.Y_MAX, null -> null
        }
        _digitizerUiState.update { current ->
            val updatedMarkers = if (handle != null) {
                current.markers.map { it.copy(isSelected = false) }
            } else {
                current.markers
            }
            current.copy(
                selectedCalHandle2D = handle,
                selectedCalibrationPin = mappedPin,
                selectedMarkerId = if (handle != null) null else current.selectedMarkerId,
                selectedPeakId = if (handle != null) null else current.selectedPeakId,
                markers = updatedMarkers
            )
        }
    }

    fun nudgeCalibrationHandle2D(handle: RamanCalHandle2D, deltaX: Int, deltaY: Int = 0) {
        val stepX = 0.001f * deltaX
        val stepY = 0.001f * deltaY
        val cal = _calibration.value
        val cal2d = _calibration2D.value
        when (handle) {
            RamanCalHandle2D.ORIGIN -> {
                val nx = (cal.startAnchor.normalizedX + stepX).coerceIn(0.001f, 0.98f)
                val ny = (cal.resolvedStartY() + stepY).coerceIn(0.03f, 0.97f)
                updateCalibration(cal.copy(startAnchor = cal.startAnchor.copy(normalizedX = nx, normalizedY = ny)))
            }
            RamanCalHandle2D.X_MAX -> {
                val nx = (cal.endAnchor.normalizedX + stepX).coerceIn(0.02f, 0.999f)
                val ny = (cal.resolvedEndY() + stepY).coerceIn(0.03f, 0.97f)
                updateCalibration(cal.copy(endAnchor = cal.endAnchor.copy(normalizedX = nx, normalizedY = ny)))
            }
            RamanCalHandle2D.Y_MAX -> {
                val nx = (cal2d.yMaxAnchorX + stepX).coerceIn(0.001f, 0.999f)
                val ny = (cal2d.yMaxAnchorY + stepY).coerceIn(0.02f, 0.97f)
                updateCalibration2D(cal2d.copy(yMaxAnchorX = nx, yMaxAnchorY = ny))
            }
            RamanCalHandle2D.SPLIT -> {
                val mid = cal.midAnchor ?: return
                val nx = (mid.normalizedX + stepX).coerceIn(0.01f, 0.99f)
                val ny = (cal.resolvedMidY() + stepY).coerceIn(0.03f, 0.97f)
                updateCalibration(cal.copy(midAnchor = mid.copy(normalizedX = nx, normalizedY = ny)))
            }
        }
    }

    fun onMarkerDrag(markerId: String, newNormalizedX: Float) {
        val currentY = _markerYPositions.value[markerId] ?: _calibration.value.axisY
        onMarkerDrag2D(markerId, newNormalizedX, currentY)
    }

    fun onMarkerDrag2D(markerId: String, newNormalizedX: Float, newNormalizedY: Float) {
        val cal = _calibration.value
        val cal2d = _calibration2D.value
        val clampedX = newNormalizedX.coerceIn(0f, 1f)
        val clampedY = newNormalizedY.coerceIn(0f, 1f)
        val newYMap = _markerYPositions.value + (markerId to clampedY)
        _markerYPositions.value = newYMap
        var changed = false
        _digitizerUiState.update { current ->
            val shifted = current.markers.map { marker ->
                if (marker.id == markerId) {
                    changed = true
                    val newShift = RamanCalibration2DEngine.calculateShift2D(clampedX, clampedY, cal, cal2d)
                    marker.copy(normalizedX = clampedX, wavenumber = newShift)
                } else {
                    marker
                }
            }
            if (changed) {
                val (rawMap, relMap) = computePinIntensityPair(shifted, newYMap, cal, cal2d)
                val updated = shifted.map { m -> m.copy(transmission = relMap[m.id] ?: m.transmission) }
                current.copy(
                    markers = updated,
                    markerNormY = newYMap,
                    pinIntensities = rawMap,
                    pinRelIntensities = relMap,
                    hasUnanalyzedChanges = true
                )
            } else {
                current
            }
        }
        if (changed) scheduleAutoSave()
    }

    fun addMarker(point: NormalizedPoint) {
        val cal = _calibration.value
        val cal2d = _calibration2D.value
        val cx = point.x.coerceIn(0f, 1f)
        val cy = point.y.coerceIn(0f, 1f)
        val shift = RamanCalibration2DEngine.calculateShift2D(cx, cy, cal, cal2d)
        val newMarker = IrMarker(
            id = UUID.randomUUID().toString(),
            normalizedX = cx,
            wavenumber = shift,
            isSelected = true,
            transmission = 0f
        )
        val newYMap = _markerYPositions.value + (newMarker.id to cy)
        _markerYPositions.value = newYMap
        _digitizerUiState.update { current ->
            val combined = current.markers.map { it.copy(isSelected = false) } + newMarker
            val (rawMap, relMap) = computePinIntensityPair(combined, newYMap, cal, cal2d)
            val updated = combined.map { m -> m.copy(transmission = relMap[m.id] ?: m.transmission) }
            current.copy(
                markers = updated,
                selectedMarkerId = newMarker.id,
                selectedPeakId = newMarker.id,
                selectedCalibrationPin = null,
                selectedCalHandle2D = null,
                markerNormY = newYMap,
                pinIntensities = rawMap,
                pinRelIntensities = relMap,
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
                selectedCalibrationPin = if (cleanId != null) null else current.selectedCalibrationPin,
                selectedCalHandle2D = if (cleanId != null) null else current.selectedCalHandle2D
            )
        }
    }

    fun selectCalibrationPin(pinType: CalibrationPinType?) {
        val handle = when (pinType) {
            CalibrationPinType.START -> RamanCalHandle2D.ORIGIN
            CalibrationPinType.END -> RamanCalHandle2D.X_MAX
            CalibrationPinType.MID -> RamanCalHandle2D.SPLIT
            null -> null
        }
        selectCalHandle2D(handle)
    }

    fun nudgeCalibrationPin(pinType: CalibrationPinType, delta: Int) {
        val handle = when (pinType) {
            CalibrationPinType.START -> RamanCalHandle2D.ORIGIN
            CalibrationPinType.END -> RamanCalHandle2D.X_MAX
            CalibrationPinType.MID -> RamanCalHandle2D.SPLIT
        }
        nudgeCalibrationHandle2D(handle, deltaX = delta, deltaY = 0)
    }

    fun nudgeMarkerWavenumber(markerId: String, deltaCm: Float) {
        val cal = _calibration.value
        val cal2d = _calibration2D.value
        val minWn = minOf(cal.startAnchor.wavenumber, cal.endAnchor.wavenumber)
        val maxWn = maxOf(cal.startAnchor.wavenumber, cal.endAnchor.wavenumber)
        val yMap = _markerYPositions.value
        var newYMap = yMap
        var changed = false
        _digitizerUiState.update { current ->
            val shifted = current.markers.map { marker ->
                if (marker.id == markerId) {
                    changed = true
                    val currentRawInt = current.pinIntensities[markerId] ?: cal2d.iMin
                    val newWn = (marker.wavenumber + deltaCm).coerceIn(minWn, maxWn)
                    val (nx, ny) = RamanCalibration2DEngine.projectToNormalized(newWn, currentRawInt, cal, cal2d)
                    newYMap = newYMap + (markerId to ny)
                    marker.copy(
                        normalizedX = nx.coerceIn(0f, 1f),
                        wavenumber = newWn
                    )
                } else {
                    marker
                }
            }
            if (changed) {
                _markerYPositions.value = newYMap
                val (rawMap, relMap) = computePinIntensityPair(shifted, newYMap, cal, cal2d)
                val updated = shifted.map { m -> m.copy(transmission = relMap[m.id] ?: m.transmission) }
                current.copy(
                    markers = updated,
                    markerNormY = newYMap,
                    pinIntensities = rawMap,
                    pinRelIntensities = relMap,
                    hasUnanalyzedChanges = true
                )
            } else {
                current
            }
        }
        if (changed) scheduleAutoSave()
    }

    fun deleteMarker(markerId: String) {
        val newYMap = _markerYPositions.value - markerId
        _markerYPositions.value = newYMap
        _markerNotes.update { it - markerId }
        val cal = _calibration.value
        val cal2d = _calibration2D.value
        _digitizerUiState.update { current ->
            val remaining = current.markers.filterNot { it.id == markerId }
            val (rawMap, relMap) = computePinIntensityPair(remaining, newYMap, cal, cal2d)
            val updated = remaining.map { m -> m.copy(transmission = relMap[m.id] ?: m.transmission) }
            val isCurrentSelected = (current.selectedMarkerId == markerId || current.selectedPeakId == markerId)
            val newSelectedId = if (isCurrentSelected) null else current.selectedMarkerId
            val filteredMatches = current.peakMatches.filterNot { it.marker.id == markerId }
            current.copy(
                markers = updated,
                peakMatches = filteredMatches,
                selectedMarkerId = newSelectedId,
                selectedPeakId = newSelectedId,
                markerNormY = newYMap,
                pinIntensities = rawMap,
                pinRelIntensities = relMap,
                hasUnanalyzedChanges = updated.isNotEmpty()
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
                markerNormY = emptyMap(),
                pinIntensities = emptyMap(),
                pinRelIntensities = emptyMap(),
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
            val matched = findMatchingPeaks(marker.wavenumber, tol)
            RamanPeakMatch(
                marker = marker,
                matchedPeaks = matched,
                intensity = state.pinIntensities[marker.id] ?: 0f,
                relIntensity = state.pinRelIntensities[marker.id] ?: 0f
            )
        }.sortedBy { it.marker.wavenumber }

        _digitizerUiState.update { current ->
            current.copy(
                peakMatches = matches,
                hasUnanalyzedChanges = false
            )
        }
    }

    private fun findMatchingPeaks(wavenumber: Float, tolerance: Float): List<RamanPeak> {
        return ramanDatabase.filter { peak ->
            wavenumber >= (peak.minWavenumber - tolerance) &&
                wavenumber <= (peak.maxWavenumber + tolerance)
        }
    }

    // --- Search in Library from Digitizer ---
    fun searchInLibrary(wavenumber: Float) {
        val rounded = wavenumber.roundToInt().toString()
        _inputWavenumber.value = rounded
        filterResults(rounded, _selectedCategory.value)
        _selectedTab.value = 1 // Switch to library tab
    }

    fun pinToDigitizer(wavenumber: Float) {
        val cal = _calibration.value
        val cal2d = _calibration2D.value
        val defaultIntensity = cal2d.iMin + 0.5f * cal2d.intensitySpan
        val (nx, ny) = RamanCalibration2DEngine.projectToNormalized(wavenumber, defaultIntensity, cal, cal2d)
        addMarker(NormalizedPoint(nx, ny))
        _selectedTab.value = 0 // Switch to digitizer tab
    }

    fun updateInput(input: String) {
        _inputWavenumber.value = input
        filterResults(input, _selectedCategory.value)
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
        filterResults(_inputWavenumber.value, category)
    }

    private fun filterResults(input: String, category: String) {
        var list = ramanDatabase

        if (category != "All") {
            list = when (category) {
                "Polymers & Backbone" -> list.filter {
                    it.functionalGroup.contains("Polymer") ||
                        it.functionalGroup.contains("Disulfide") ||
                        it.functionalGroup.contains("Linkage")
                }
                "Carbon & sp²/sp³" -> list.filter {
                    it.bond.contains("sp²") || it.bond.contains("sp³") || it.functionalGroup.contains("Graphene")
                }
                "Proteins & Amino Acids" -> list.filter {
                    it.functionalGroup.contains("Protein") ||
                        it.functionalGroup.contains("Peptide") ||
                        it.functionalGroup.contains("Phenylalanine") ||
                        it.functionalGroup.contains("Tyrosine") ||
                        it.functionalGroup.contains("Tryptophan")
                }
                "Nucleic Acids & Oxyanions" -> list.filter {
                    it.functionalGroup.contains("DNA") ||
                        it.functionalGroup.contains("RNA") ||
                        it.functionalGroup.contains("Phosphate") ||
                        it.functionalGroup.contains("Nucleic") ||
                        it.functionalGroup.contains("Oxyanion") ||
                        it.functionalGroup.contains("Carbonates") ||
                        it.functionalGroup.contains("Perchlorates")
                }
                "C–H & Aliphatic" -> list.filter {
                    it.bond.contains("C–H") ||
                        it.functionalGroup.contains("Aliphatic") ||
                        it.functionalGroup.contains("Alkyl")
                }
                "Double & Triple Bonds" -> list.filter {
                    it.bond.contains("C=C") ||
                        it.bond.contains("C≡C") ||
                        it.bond.contains("C≡N") ||
                        it.bond.contains("C=O") ||
                        it.bond.contains("N=N")
                }
                "Inorganic & Rings" -> list.filter {
                    it.bond.startsWith("M–") ||
                        it.bond.contains("TiO₂") ||
                        it.bond.contains("SiO₂") ||
                        it.bond.contains("Fe₃O₄") ||
                        it.functionalGroup.contains("Pyridine") ||
                        it.functionalGroup.contains("Imidazolium") ||
                        it.functionalGroup.contains("Epox") ||
                        it.bond.contains("Cl") ||
                        it.bond.contains("Br") ||
                        it.bond.contains("I") ||
                        it.bond.contains("Si")
                }
                else -> list
            }
        }

        val trimmed = input.trim()
        if (trimmed.isNotBlank()) {
            val wavenumber = trimmed.toIntOrNull()
            list = if (wavenumber != null) {
                val tolerance = 25
                list.filter { peak ->
                    wavenumber >= (peak.minWavenumber - tolerance) &&
                        wavenumber <= (peak.maxWavenumber + tolerance)
                }
            } else {
                val normQuery = normalizeChemicalText(trimmed)
                val compactQuery = normalizeCompact(trimmed)
                list.filter { peak ->
                    val normBond = normalizeChemicalText(peak.bond)
                    val normGroup = normalizeChemicalText(peak.functionalGroup)
                    val normInt = normalizeChemicalText(peak.intensity)
                    normBond.contains(normQuery) ||
                        normGroup.contains(normQuery) ||
                        normInt.contains(normQuery) ||
                        normalizeCompact(peak.bond).contains(compactQuery) ||
                        normalizeCompact(peak.functionalGroup).contains(compactQuery)
                }
            }
        }

        _searchResults.value = list
    }

    fun generateReportText(): String {
        val state = _digitizerUiState.value
        val matches = state.peakMatches
        val cal = _calibration.value
        val cal2d = _calibration2D.value
        val tol = state.toleranceCm
        val profile = activeProfile.value
        val notesMap = _markerNotes.value
        return buildString {
            appendLine("=== RAMAN PEAK ANALYZER REPORT ===")
            if (profile != null) {
                appendLine("Spectrum: ${profile.title}")
                appendLine("Conditions: ${profile.laserWavelengthNm} nm laser • ${profile.sampleState}")
                if (profile.notes.isNotBlank()) {
                    appendLine("Notes: ${profile.notes}")
                }
            }
            appendLine("X-Axis Calibration: ${cal.startAnchor.wavenumber.roundToInt()} cm⁻¹ → ${cal.endAnchor.wavenumber.roundToInt()} cm⁻¹")
            appendLine("Y-Axis Calibration: I Min ${cal2d.iMin.roundToInt()} → I Max ${cal2d.iMax.roundToInt()}${if (cal2d.autoNormalize) " (Auto-Normalized I/I₀)" else ""}")
            if (cal.midAnchor != null) {
                appendLine("Piecewise Split Point: ${cal.midAnchor.wavenumber.roundToInt()} cm⁻¹")
            }
            appendLine("Tolerance Window: ±${tol.roundToInt()} cm⁻¹")
            appendLine("Total Pins Detected: ${state.markers.size}")
            appendLine("Analyzed Peaks: ${matches.size}")
            appendLine()
            if (matches.isEmpty()) {
                if (state.markers.isEmpty()) {
                    appendLine("No peak pins placed on the Raman spectrum canvas.")
                } else {
                    appendLine("Peak pins placed (${state.markers.size} pins). Tap 'Analyze Spectrum' to calculate matches.")
                    state.markers.sortedBy { it.wavenumber }.forEachIndexed { i, m ->
                        val rel = (state.pinRelIntensities[m.id] ?: m.transmission).roundToInt()
                        val note = notesMap[m.id]?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""
                        appendLine("Pin #${i + 1}: ${m.wavenumber.roundToInt()} cm⁻¹ · I/I₀ $rel%$note")
                    }
                }
            } else {
                matches.forEachIndexed { index, match ->
                    val rel = (state.pinRelIntensities[match.marker.id] ?: match.relIntensity).roundToInt()
                    val note = notesMap[match.marker.id]?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    appendLine(String.format(Locale.US, "Peak #%d: %d cm⁻¹ · I/I₀ %d%%%s", index + 1, match.marker.wavenumber.roundToInt(), rel, note))
                    if (match.matchedPeaks.isEmpty()) {
                        appendLine("  • Unassigned Raman band")
                    } else {
                        match.matchedPeaks.forEach { peak ->
                            appendLine("  • ${peak.bond} (${peak.functionalGroup}) [${peak.minWavenumber}–${peak.maxWavenumber} cm⁻¹] Intensity: ${peak.intensity}")
                        }
                    }
                    appendLine()
                }
            }
        }
    }
}
