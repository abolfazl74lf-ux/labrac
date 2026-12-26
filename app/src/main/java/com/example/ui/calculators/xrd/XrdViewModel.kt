package com.example.ui.calculators.xrd

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

data class XrdUiState(
    val savedProfiles: List<XrdPatternProfile> = emptyList(),
    val activeProfile: XrdPatternProfile? = null,
    val activeTab: XrdTab = XrdTab.DIGITIZER_PEAKS,
    val activeMode: XrdDigitizerMode = XrdDigitizerMode.CALIBRATE,
    val anode: XrdAnode = XrdAnode.CU_KA,
    val customLambdaA: Double = 1.5406,
    val sourceMode: XrdSourceMode = XrdSourceMode.PHOTO,
    val calibration: XrdCalibration2D = XrdMathEngine.defaultSampleCalibration(),
    val activeBitmap: Bitmap? = null,
    val activePhotoFileName: String? = null,
    val rawXyPoints: List<XrdXyPoint> = emptyList(),
    val prominencePct: Double = 6.0,
    val peaks: List<XrdPeak> = emptyList(),
    val sortMode: XrdPeakSortMode = XrdPeakSortMode.TWO_THETA,
    val selectedCorner: XrdCalCorner? = null,
    val selectedPeakId: String? = null,
    val isZoomPanLocked: Boolean = false,
    // Reserved overlay hook for Step 2 stick patterns
    val overlayPhases: List<XrdOverlayPhase> = emptyList(),
    // Step 2: Offline DB & Hanawalt Phase ID state
    val isDbLoading: Boolean = true,
    val dbPhaseCount: Int = 0,
    val dbSourceLabel: String = "Offline DB",
    val phaseSourceTab: PhaseSourceTab = PhaseSourceTab.OFFLINE,
    val elementFilters: Map<String, ElementFilterState> = emptyMap(),
    val strictElementsOnly: Boolean = false,
    val matchToleranceDeg: Double = 0.25,
    val searchRemainingOnly: Boolean = false,
    val matchResults: List<XrdPhaseMatchResult> = emptyList(),
    val isSearchingPhases: Boolean = false,
    val overlayPhaseIds: List<String> = emptyList(),
    val acceptedPhaseIds: List<String> = emptyList(),
    val assignedPeakIds: Set<String> = emptySet(),
    val showStickOverlay: Boolean = true,
    // Step 3: Online COD search & saved local library
    val savedCustomPhaseIds: Set<String> = emptySet(),
    val codTextQuery: String = "",
    val codFormulaQuery: String = "",
    val isCodSearching: Boolean = false,
    val codProgressText: String? = null,
    val codErrorMessage: String? = null,
    val codCandidates: List<CodSearchCandidate> = emptyList(),
    val codSimulatedPhases: List<XrdReferencePhase> = emptyList(),
    val codMatchResults: List<XrdPhaseMatchResult> = emptyList(),
    val codFetchedCount: Int = 0,
    // Step 4: Scherrer, Williamson–Hall & Crystallinity Index
    val scherrerK: Double = 0.90,
    val betaInstDeg: Double = 0.00,
    val broadeningModel: BroadeningModel = BroadeningModel.GAUSSIAN,
    val useCustomScherrerPeaks: Boolean = false,
    val scherrerCustomPeaks: List<ScherrerInputPeak> = emptyList(),
    val ciMethod: CrystallinityMethod = CrystallinityMethod.AREA_RATIO,
    val ciAcInput: String = "",
    val ciAaInput: String = "",
    val ciI200Input: String = "",
    val ciIamInput: String = "",
    val statusMessage: String? = null
) {
    val effectiveLambdaA: Double
        get() = if (anode == XrdAnode.CUSTOM && customLambdaA > 0.05) customLambdaA else anode.wavelengthA

    val sortedPeaks: List<XrdPeak>
        get() = XrdMathEngine.sortPeaks(peaks, sortMode)

    val selectedPeak: XrdPeak?
        get() = peaks.firstOrNull { it.id == selectedPeakId }

    val unmatchedPeakCount: Int
        get() = peaks.count { it.id !in assignedPeakIds }

    val effectiveScherrerPeaks: List<ScherrerInputPeak>
        get() = if (useCustomScherrerPeaks) {
            scherrerCustomPeaks
        } else {
            peaks.filter { it.fwhmDeg != null && it.fwhmDeg > 0.0 }.map { pk ->
                ScherrerInputPeak(
                    id = pk.id,
                    twoThetaDeg = pk.twoThetaDeg,
                    fwhmObsDeg = pk.fwhmDeg!!,
                    isFromTab1 = true
                )
            }
        }

    val scherrerAnalysis: ScherrerAnalysisResult
        get() = XrdScherrerEngine.analyze(
            peaks = effectiveScherrerPeaks,
            wavelengthA = effectiveLambdaA,
            shapeFactorK = scherrerK,
            betaInstDeg = betaInstDeg,
            broadeningModel = broadeningModel
        )

    val crystallinityResult: CrystallinityResult?
        get() = when (ciMethod) {
            CrystallinityMethod.AREA_RATIO ->
                XrdScherrerEngine.calculateAreaRatioCi(
                    XrdMathEngine.parseDouble(ciAcInput),
                    XrdMathEngine.parseDouble(ciAaInput)
                )
            CrystallinityMethod.SEGAL ->
                XrdScherrerEngine.calculateSegalCi(
                    XrdMathEngine.parseDouble(ciI200Input),
                    XrdMathEngine.parseDouble(ciIamInput)
                )
        }
}

class XrdViewModel : ViewModel() {
    private var store: XrdWorkspaceStore? = null
    private var baseDatabase: XrdLoadedDatabase = XrdPhaseDatabase.builtInDatabase()
    private var customPhases: List<XrdReferencePhase> = emptyList()
    private var database: XrdLoadedDatabase = baseDatabase
    private val _uiState = MutableStateFlow(XrdUiState(dbPhaseCount = database.size, isDbLoading = false))
    val uiState: StateFlow<XrdUiState> = _uiState.asStateFlow()

    fun initialize(context: Context) {
        if (store != null) return
        val appCtx = context.applicationContext
        val wsStore = XrdWorkspaceStore(appCtx)
        store = wsStore
        val profiles = wsStore.loadProfiles()
        _uiState.update { it.copy(savedProfiles = profiles, isDbLoading = true) }

        viewModelScope.launch {
            val (loaded, savedCustom) = withContext(Dispatchers.IO) {
                XrdPhaseDatabase.loadDatabase(appCtx) to wsStore.loadCustomPhases()
            }
            baseDatabase = loaded
            customPhases = savedCustom
            database = XrdPhaseDatabase.withAdditionalPhases(loaded, savedCustom)
            _uiState.update {
                it.copy(
                    isDbLoading = false,
                    dbPhaseCount = database.size,
                    dbSourceLabel = database.sourceDescription,
                    savedCustomPhaseIds = savedCustom.map { p -> p.id }.toSet()
                )
            }
            recomputeOverlaysAndAssigned()
            runPhaseSearch()
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun notifyMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    // ---- Landing Screen CRUD ----
    fun createPattern(title: String, anode: XrdAnode, notes: String): XrdPatternProfile {
        val cleanTitle = title.trim().ifEmpty { "Untitled XRD Pattern" }
        val profile = XrdPatternProfile(
            id = "xrd_${UUID.randomUUID().toString().take(8)}",
            title = cleanTitle,
            notes = notes.trim(),
            anodeName = anode.name,
            customLambdaA = anode.wavelengthA,
            sourceModeName = XrdSourceMode.PHOTO.name,
            peakCount = 0,
            updatedAtMs = System.currentTimeMillis()
        )
        val workspace = XrdPatternWorkspace(
            profileId = profile.id,
            anodeName = anode.name,
            customLambdaA = anode.wavelengthA,
            sourceModeName = XrdSourceMode.PHOTO.name,
            calibration = XrdMathEngine.defaultSampleCalibration(),
            peaks = emptyList(),
            rawXyPoints = emptyList(),
            photoFileName = null
        )
        val updatedProfiles = listOf(profile) + _uiState.value.savedProfiles
        store?.saveWorkspace(workspace)
        store?.saveProfiles(updatedProfiles)
        _uiState.update {
            it.copy(
                savedProfiles = updatedProfiles,
                activeProfile = profile,
                activeTab = XrdTab.DIGITIZER_PEAKS,
                activeMode = XrdDigitizerMode.CALIBRATE,
                anode = anode,
                customLambdaA = anode.wavelengthA,
                sourceMode = XrdSourceMode.PHOTO,
                calibration = workspace.calibration,
                activeBitmap = null,
                activePhotoFileName = null,
                rawXyPoints = emptyList(),
                prominencePct = workspace.prominencePct,
                peaks = emptyList(),
                sortMode = XrdPeakSortMode.TWO_THETA,
                selectedCorner = null,
                selectedPeakId = null,
                overlayPhases = emptyList(),
                overlayPhaseIds = emptyList(),
                acceptedPhaseIds = emptyList(),
                assignedPeakIds = emptySet(),
                elementFilters = emptyMap(),
                strictElementsOnly = false,
                searchRemainingOnly = false,
                matchToleranceDeg = 0.25,
                matchResults = emptyList(),
                showStickOverlay = true,
                scherrerK = 0.90,
                betaInstDeg = 0.00,
                broadeningModel = BroadeningModel.GAUSSIAN,
                useCustomScherrerPeaks = false,
                scherrerCustomPeaks = emptyList(),
                ciMethod = CrystallinityMethod.AREA_RATIO,
                ciAcInput = "",
                ciAaInput = "",
                ciI200Input = "",
                ciIamInput = ""
            )
        }
        return profile
    }

    fun openPattern(profileId: String) {
        val wsStore = store ?: return
        val profile = _uiState.value.savedProfiles.firstOrNull { it.id == profileId } ?: return
        val ws = wsStore.loadWorkspace(profileId) ?: XrdPatternWorkspace(
            profileId = profileId,
            anodeName = profile.anodeName,
            customLambdaA = profile.customLambdaA,
            sourceModeName = profile.sourceModeName
        )
        val bmp = if (ws.resolveSourceMode() == XrdSourceMode.PHOTO) {
            wsStore.loadBitmap(ws.photoFileName)
        } else null
        val defaultTol = if (ws.resolveSourceMode() == XrdSourceMode.RAW_XY) 0.10 else 0.25
        _uiState.update {
            it.copy(
                activeProfile = profile,
                activeTab = XrdTab.DIGITIZER_PEAKS,
                activeMode = if (ws.peaks.isNotEmpty()) XrdDigitizerMode.PICK_PEAKS else XrdDigitizerMode.CALIBRATE,
                anode = ws.resolveAnode(),
                customLambdaA = ws.customLambdaA,
                sourceMode = ws.resolveSourceMode(),
                calibration = ws.calibration,
                activeBitmap = bmp,
                activePhotoFileName = ws.photoFileName,
                rawXyPoints = ws.rawXyPoints,
                prominencePct = ws.prominencePct,
                peaks = ws.peaks,
                sortMode = ws.resolveSortMode(),
                selectedCorner = null,
                selectedPeakId = null,
                matchToleranceDeg = ws.matchToleranceDeg ?: defaultTol,
                overlayPhaseIds = ws.overlayPhaseIds.orEmpty().take(3),
                acceptedPhaseIds = ws.acceptedPhaseIds.orEmpty(),
                showStickOverlay = ws.showStickOverlay ?: true,
                searchRemainingOnly = false,
                elementFilters = emptyMap(),
                strictElementsOnly = false,
                scherrerK = ws.scherrerK ?: 0.90,
                betaInstDeg = ws.betaInstDeg ?: 0.00,
                broadeningModel = BroadeningModel.entries.firstOrNull { it.name == ws.broadeningModelName }
                    ?: BroadeningModel.GAUSSIAN,
                useCustomScherrerPeaks = ws.useCustomScherrerPeaks ?: false,
                scherrerCustomPeaks = ws.scherrerCustomPeaks.orEmpty(),
                ciMethod = CrystallinityMethod.entries.firstOrNull { it.name == ws.ciMethodName }
                    ?: CrystallinityMethod.AREA_RATIO,
                ciAcInput = ws.ciAc.orEmpty(),
                ciAaInput = ws.ciAa.orEmpty(),
                ciI200Input = ws.ciI200.orEmpty(),
                ciIamInput = ws.ciIam.orEmpty()
            )
        }
        recomputeOverlaysAndAssigned()
        runPhaseSearch()
    }

    fun updatePatternMetadata(id: String, title: String, anode: XrdAnode, notes: String) {
        val cleanTitle = title.trim().ifEmpty { return }
        val updated = _uiState.value.savedProfiles.map { p ->
            if (p.id == id) {
                p.copy(
                    title = cleanTitle,
                    anodeName = anode.name,
                    customLambdaA = if (anode == XrdAnode.CUSTOM) p.customLambdaA else anode.wavelengthA,
                    notes = notes.trim(),
                    updatedAtMs = System.currentTimeMillis()
                )
            } else p
        }.sortedByDescending { it.updatedAtMs }
        store?.saveProfiles(updated)
        val isActive = _uiState.value.activeProfile?.id == id
        _uiState.update { s ->
            s.copy(
                savedProfiles = updated,
                activeProfile = if (isActive) updated.firstOrNull { it.id == id } else s.activeProfile,
                anode = if (isActive) anode else s.anode,
                customLambdaA = if (isActive && anode != XrdAnode.CUSTOM) anode.wavelengthA else s.customLambdaA
            )
        }
        if (isActive) flushPendingSave()
    }

    fun deletePattern(id: String) {
        store?.deleteWorkspace(id)
        val remaining = _uiState.value.savedProfiles.filterNot { it.id == id }
        store?.saveProfiles(remaining)
        _uiState.update { s ->
            s.copy(
                savedProfiles = remaining,
                activeProfile = if (s.activeProfile?.id == id) null else s.activeProfile
            )
        }
    }

    // ---- Editor Navigation & Mode ----
    fun selectTab(tab: XrdTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == XrdTab.PHASE_ID) {
            runPhaseSearch()
        }
    }

    fun selectMode(mode: XrdDigitizerMode) {
        _uiState.update { s ->
            val autoPeakId = if (mode == XrdDigitizerMode.MEASURE_FWHM && s.selectedPeakId == null) {
                s.peaks.maxByOrNull { it.relIntensity }?.id
            } else {
                s.selectedPeakId
            }
            s.copy(
                activeMode = mode,
                selectedCorner = if (mode == XrdDigitizerMode.CALIBRATE) s.selectedCorner else null,
                selectedPeakId = if (mode == XrdDigitizerMode.CALIBRATE) null else autoPeakId
            )
        }
    }

    fun toggleZoomPanLock() {
        _uiState.update { it.copy(isZoomPanLocked = !it.isZoomPanLocked) }
    }

    fun setSortMode(mode: XrdPeakSortMode) {
        _uiState.update { it.copy(sortMode = mode) }
        flushPendingSave()
    }

    // ---- Radiation Source ----
    fun setAnode(anode: XrdAnode) {
        _uiState.update {
            it.copy(
                anode = anode,
                customLambdaA = if (anode == XrdAnode.CUSTOM) it.customLambdaA else anode.wavelengthA
            )
        }
        recomputeOverlaysAndAssigned()
        runPhaseSearch()
        flushPendingSave()
    }

    fun setCustomLambda(text: String) {
        val parsed = XrdMathEngine.parseDouble(text) ?: return
        if (parsed in 0.1..10.0) {
            _uiState.update { it.copy(anode = XrdAnode.CUSTOM, customLambdaA = parsed) }
            recomputeOverlaysAndAssigned()
            runPhaseSearch()
            flushPendingSave()
        }
    }

    // ---- Data Sources: Sample / Photo / Raw XY ----
    fun loadSampleXrd(asRawXy: Boolean = false) {
        val profileId = _uiState.value.activeProfile?.id ?: return
        viewModelScope.launch {
            if (asRawXy) {
                val raw = withContext(Dispatchers.Default) { XrdMathEngine.generateAnataseSampleData() }
                val cal = XrdMathEngine.calibrationForXyData(raw)
                val peaks = withContext(Dispatchers.Default) {
                    XrdMathEngine.autoFindPeaks(raw, _uiState.value.prominencePct)
                }
                _uiState.update {
                    it.copy(
                        sourceMode = XrdSourceMode.RAW_XY,
                        anode = XrdAnode.CU_KA,
                        customLambdaA = 1.5406,
                        rawXyPoints = raw,
                        calibration = cal,
                        peaks = peaks,
                        selectedPeakId = null,
                        matchToleranceDeg = 0.10,
                        activeMode = XrdDigitizerMode.PICK_PEAKS,
                        statusMessage = "Loaded Anatase TiO₂ raw curve (${peaks.size} peaks detected)"
                    )
                }
            } else {
                val bmp = withContext(Dispatchers.Default) { XrdMathEngine.generateSampleAnataseBitmap() }
                val fileName = withContext(Dispatchers.IO) { store?.saveBitmap(profileId, bmp) }
                val cal = XrdMathEngine.defaultSampleCalibration()
                val peaks = XrdMathEngine.sampleAnatasePeaks()
                _uiState.update {
                    it.copy(
                        sourceMode = XrdSourceMode.PHOTO,
                        anode = XrdAnode.CU_KA,
                        customLambdaA = 1.5406,
                        activeBitmap = bmp,
                        activePhotoFileName = fileName,
                        rawXyPoints = emptyList(),
                        calibration = cal,
                        peaks = peaks,
                        selectedPeakId = null,
                        matchToleranceDeg = 0.25,
                        activeMode = XrdDigitizerMode.PICK_PEAKS,
                        statusMessage = "Loaded Anatase TiO₂ sample XRD (7 peaks)"
                    )
                }
            }
            recomputeOverlaysAndAssigned()
            runPhaseSearch()
            flushPendingSave()
        }
    }

    fun setImportedBitmap(bitmap: Bitmap) {
        val profileId = _uiState.value.activeProfile?.id ?: return
        viewModelScope.launch {
            val fileName = withContext(Dispatchers.IO) { store?.saveBitmap(profileId, bitmap) }
            val defaultCal = XrdCalibration2D(
                origin = XrdNormPoint(0.10f, 0.85f),
                xMax = XrdNormPoint(0.92f, 0.85f),
                yMax = XrdNormPoint(0.10f, 0.12f),
                twoThetaMin = _uiState.value.calibration.twoThetaMin,
                twoThetaMax = _uiState.value.calibration.twoThetaMax,
                intensityMin = _uiState.value.calibration.intensityMin,
                intensityMax = _uiState.value.calibration.intensityMax
            )
            _uiState.update {
                it.copy(
                    sourceMode = XrdSourceMode.PHOTO,
                    activeBitmap = bitmap,
                    activePhotoFileName = fileName,
                    rawXyPoints = emptyList(),
                    calibration = defaultCal,
                    peaks = emptyList(),
                    selectedPeakId = null,
                    activeMode = XrdDigitizerMode.CALIBRATE,
                    statusMessage = "Photo loaded — align Origin, X-Max & Y-Max crosshairs"
                )
            }
            flushPendingSave()
        }
    }

    fun importRawXyText(rawText: String, sourceLabel: String = "XY data") {
        val points = XrdMathEngine.parseXyData(rawText)
        if (points.size < 5) {
            notifyMessage("Need at least 5 valid '2θ, Intensity' pairs.")
            return
        }
        val cal = XrdMathEngine.calibrationForXyData(points)
        val peaks = XrdMathEngine.autoFindPeaks(points, _uiState.value.prominencePct)
        _uiState.update {
            it.copy(
                sourceMode = XrdSourceMode.RAW_XY,
                rawXyPoints = points,
                calibration = cal,
                peaks = peaks,
                selectedPeakId = null,
                activeMode = XrdDigitizerMode.PICK_PEAKS,
                matchToleranceDeg = 0.10,
                statusMessage = "Imported ${points.size} pts from $sourceLabel · Found ${peaks.size} peaks"
            )
        }
        recomputeOverlaysAndAssigned()
        runPhaseSearch()
        flushPendingSave()
    }

    fun updateProminenceThreshold(pct: Double) {
        val clamped = pct.coerceIn(1.0, 40.0)
        _uiState.update { it.copy(prominencePct = clamped) }
    }

    fun runAutoPeakFinder() {
        val s = _uiState.value
        val source = if (s.rawXyPoints.isNotEmpty()) s.rawXyPoints else return
        val peaks = XrdMathEngine.autoFindPeaks(source, s.prominencePct)
        _uiState.update {
            it.copy(
                peaks = peaks,
                selectedPeakId = null,
                statusMessage = "Auto-detected ${peaks.size} peaks (prominence ≥ ${String.format(Locale.US, "%.0f", s.prominencePct)}%)"
            )
        }
        flushPendingSave()
    }

    // ---- Calibration & Bounds ----
    fun selectCorner(corner: XrdCalCorner?) {
        _uiState.update { it.copy(selectedCorner = corner) }
    }

    fun moveCalibrationCorner(corner: XrdCalCorner, pt: XrdNormPoint) {
        val clamped = XrdNormPoint(pt.u.coerceIn(0f, 1f), pt.v.coerceIn(0f, 1f))
        _uiState.update { s ->
            val cal = when (corner) {
                XrdCalCorner.ORIGIN -> s.calibration.copy(origin = clamped)
                XrdCalCorner.X_MAX -> s.calibration.copy(xMax = clamped)
                XrdCalCorner.Y_MAX -> s.calibration.copy(yMax = clamped)
            }
            s.copy(calibration = cal)
        }
        flushPendingSave()
    }

    fun resetCalibration() {
        val cal = if (_uiState.value.sourceMode == XrdSourceMode.RAW_XY && _uiState.value.rawXyPoints.isNotEmpty()) {
            XrdMathEngine.calibrationForXyData(_uiState.value.rawXyPoints)
        } else {
            XrdMathEngine.defaultSampleCalibration()
        }
        _uiState.update { it.copy(calibration = cal, statusMessage = "Reset calibration crosshairs") }
        flushPendingSave()
    }

    fun updateAxisBound(field: XrdAxisBoundField, rawValue: String) {
        val v = XrdMathEngine.parseDouble(rawValue) ?: return
        _uiState.update { s ->
            val c = s.calibration
            val updated = when (field) {
                XrdAxisBoundField.TWO_THETA_MIN -> if (v < c.twoThetaMax - 0.5 && v >= 0.0) c.copy(twoThetaMin = v) else c
                XrdAxisBoundField.TWO_THETA_MAX -> if (v > c.twoThetaMin + 0.5 && v <= 180.0) c.copy(twoThetaMax = v) else c
                XrdAxisBoundField.INTENSITY_MIN -> if (v < c.intensityMax - 1e-3) c.copy(intensityMin = v) else c
                XrdAxisBoundField.INTENSITY_MAX -> if (v > c.intensityMin + 1e-3) c.copy(intensityMax = v) else c
            }
            s.copy(calibration = updated)
        }
        flushPendingSave()
    }

    // ---- Peak Picking, Nudging & FWHM Calipers ----
    fun selectPeak(peakId: String?) {
        _uiState.update { it.copy(selectedPeakId = peakId) }
    }

    fun addPeakAtNorm(norm: XrdNormPoint) {
        val s = _uiState.value
        val (twoTheta, intensity) = s.calibration.normToData(norm.u, norm.v) ?: return
        if (twoTheta <= 0.5 || twoTheta >= 179.5) return
        val netRaw = (intensity - s.calibration.intensityMin).coerceAtLeast(1.0)
        val newPeak = XrdPeak(
            id = "pk_${UUID.randomUUID().toString().take(8)}",
            twoThetaDeg = twoTheta,
            rawIntensity = netRaw,
            relIntensity = netRaw,
            normU = norm.u,
            normV = norm.v
        )
        val normalized = XrdMathEngine.normalizePeaks(s.peaks + newPeak)
        _uiState.update {
            it.copy(
                peaks = normalized,
                selectedPeakId = newPeak.id
            )
        }
        flushPendingSave()
    }

    fun movePeakToNorm(peakId: String, norm: XrdNormPoint) {
        val s = _uiState.value
        val (twoTheta, intensity) = s.calibration.normToData(norm.u, norm.v) ?: return
        val netRaw = (intensity - s.calibration.intensityMin).coerceAtLeast(0.5)
        val updated = s.peaks.map { pk ->
            if (pk.id == peakId) {
                pk.copy(
                    twoThetaDeg = twoTheta.coerceIn(0.5, 179.5),
                    rawIntensity = netRaw,
                    normU = norm.u,
                    normV = norm.v
                )
            } else pk
        }
        _uiState.update { it.copy(peaks = XrdMathEngine.normalizePeaks(updated)) }
        flushPendingSave()
    }

    fun nudgeSelectedPeak(deltaDeg: Double) {
        val s = _uiState.value
        val id = s.selectedPeakId ?: return
        val updated = s.peaks.map { pk ->
            if (pk.id == id) {
                val nextTwoTheta = (pk.twoThetaDeg + deltaDeg).coerceIn(0.5, 179.5)
                val shift = nextTwoTheta - pk.twoThetaDeg
                val nextNorm = s.calibration.dataToNorm(nextTwoTheta, s.calibration.intensityMin + pk.rawIntensity)
                pk.copy(
                    twoThetaDeg = nextTwoTheta,
                    fwhmLeftDeg = pk.fwhmLeftDeg?.plus(shift),
                    fwhmRightDeg = pk.fwhmRightDeg?.plus(shift),
                    normU = nextNorm?.u ?: pk.normU,
                    normV = nextNorm?.v ?: pk.normV
                )
            } else pk
        }
        _uiState.update { it.copy(peaks = updated) }
        flushPendingSave()
    }

    fun updatePeakFwhmCalipers(peakId: String, leftDeg: Double, rightDeg: Double) {
        val lo = minOf(leftDeg, rightDeg).coerceIn(0.5, 179.5)
        val hi = maxOf(leftDeg, rightDeg).coerceIn(0.5, 179.5)
        val width = (hi - lo).coerceAtLeast(0.01)
        _uiState.update { s ->
            s.copy(
                peaks = s.peaks.map { pk ->
                    if (pk.id == peakId) {
                        pk.copy(fwhmLeftDeg = lo, fwhmRightDeg = hi, fwhmDeg = width)
                    } else pk
                }
            )
        }
        flushPendingSave()
    }

    fun updatePeakManual(peakId: String, twoThetaDeg: Double, relIntensity: Double, fwhmDeg: Double?) {
        val s = _uiState.value
        val safeTwoTheta = twoThetaDeg.coerceIn(0.5, 179.5)
        val safeI = relIntensity.coerceIn(0.1, 100.0)
        val safeFwhm = fwhmDeg?.takeIf { it > 0.01 && it < 15.0 }
        val updated = s.peaks.map { pk ->
            if (pk.id == peakId) {
                val nPt = s.calibration.dataToNorm(safeTwoTheta, s.calibration.intensityMin + (safeI / 100.0) * (s.calibration.intensityMax - s.calibration.intensityMin))
                pk.copy(
                    twoThetaDeg = safeTwoTheta,
                    rawIntensity = safeI,
                    relIntensity = safeI,
                    fwhmDeg = safeFwhm,
                    fwhmLeftDeg = safeFwhm?.let { safeTwoTheta - it * 0.5 },
                    fwhmRightDeg = safeFwhm?.let { safeTwoTheta + it * 0.5 },
                    normU = nPt?.u ?: pk.normU,
                    normV = nPt?.v ?: pk.normV
                )
            } else pk
        }
        _uiState.update { it.copy(peaks = updated) }
        flushPendingSave()
    }

    fun deletePeak(peakId: String) {
        val remaining = XrdMathEngine.normalizePeaks(_uiState.value.peaks.filterNot { it.id == peakId })
        _uiState.update { s ->
            s.copy(
                peaks = remaining,
                selectedPeakId = if (s.selectedPeakId == peakId) null else s.selectedPeakId
            )
        }
        flushPendingSave()
    }

    fun clearPeaks() {
        _uiState.update {
            it.copy(
                peaks = emptyList(),
                selectedPeakId = null,
                assignedPeakIds = emptySet(),
                statusMessage = "Cleared all peaks"
            )
        }
        runPhaseSearch()
        flushPendingSave()
    }

    fun autoNormalizePeaks() {
        val normalized = XrdMathEngine.normalizePeaks(_uiState.value.peaks)
        _uiState.update { it.copy(peaks = normalized, statusMessage = "Normalized strongest peak to I/I₀ = 100%") }
        runPhaseSearch()
        flushPendingSave()
    }

    // ---- Step 2: Phase ID, Periodic Table Element Filter & Stick Overlay ----
    fun selectPhaseSourceTab(tab: PhaseSourceTab) {
        _uiState.update { it.copy(phaseSourceTab = tab) }
    }

    fun cycleElementFilter(symbol: String) {
        _uiState.update { s ->
            val current = s.elementFilters[symbol] ?: ElementFilterState.NEUTRAL
            val next = when (current) {
                ElementFilterState.NEUTRAL -> ElementFilterState.INCLUDE
                ElementFilterState.INCLUDE -> ElementFilterState.EXCLUDE
                ElementFilterState.EXCLUDE -> ElementFilterState.NEUTRAL
            }
            val updated = s.elementFilters.toMutableMap()
            if (next == ElementFilterState.NEUTRAL) updated.remove(symbol) else updated[symbol] = next
            s.copy(elementFilters = updated)
        }
        runPhaseSearch()
    }

    fun setStrictElementsOnly(enabled: Boolean) {
        _uiState.update { it.copy(strictElementsOnly = enabled) }
        runPhaseSearch()
    }

    fun clearElementFilters() {
        _uiState.update { it.copy(elementFilters = emptyMap(), strictElementsOnly = false) }
        runPhaseSearch()
    }

    fun updateMatchTolerance(tolDeg: Double) {
        _uiState.update { it.copy(matchToleranceDeg = tolDeg.coerceIn(0.10, 0.60)) }
        recomputeOverlaysAndAssigned()
        runPhaseSearch()
        flushPendingSave()
    }

    fun toggleSearchRemainingOnly() {
        _uiState.update { it.copy(searchRemainingOnly = !it.searchRemainingOnly) }
        runPhaseSearch()
    }

    fun toggleShowStickOverlay() {
        _uiState.update { it.copy(showStickOverlay = !it.showStickOverlay) }
        recomputeOverlaysAndAssigned()
        flushPendingSave()
    }

    fun toggleOverlayPhase(phaseId: String) {
        val current = _uiState.value.overlayPhaseIds
        val updated = if (phaseId in current) {
            current.filterNot { it == phaseId }
        } else {
            if (current.size >= 3) {
                notifyMessage("Maximum 3 simultaneous stick overlays (toggled off oldest)")
                current.drop(1) + phaseId
            } else {
                current + phaseId
            }
        }
        _uiState.update { it.copy(overlayPhaseIds = updated, showStickOverlay = true) }
        recomputeOverlaysAndAssigned()
        flushPendingSave()
    }

    fun toggleAcceptPhase(phaseId: String) {
        val current = _uiState.value.acceptedPhaseIds
        val adding = phaseId !in current
        val updatedAccepted = if (adding) current + phaseId else current.filterNot { it == phaseId }
        val updatedOverlay = if (adding && phaseId !in _uiState.value.overlayPhaseIds && _uiState.value.overlayPhaseIds.size < 3) {
            _uiState.value.overlayPhaseIds + phaseId
        } else {
            _uiState.value.overlayPhaseIds
        }
        _uiState.update {
            it.copy(
                acceptedPhaseIds = updatedAccepted,
                overlayPhaseIds = updatedOverlay,
                showStickOverlay = true,
                searchRemainingOnly = if (updatedAccepted.isEmpty()) false else it.searchRemainingOnly
            )
        }
        recomputeOverlaysAndAssigned()
        runPhaseSearch()
        flushPendingSave()
    }

    fun getOverlayColorForPhase(phaseId: String): Long? {
        val idx = _uiState.value.overlayPhaseIds.indexOf(phaseId)
        return if (idx >= 0) XrdPhaseDatabase.OVERLAY_COLORS[idx % XrdPhaseDatabase.OVERLAY_COLORS.size] else null
    }

    fun runPhaseSearch() {
        val s = _uiState.value
        val activePeaks = if (s.searchRemainingOnly && s.assignedPeakIds.isNotEmpty()) {
            s.peaks.filter { it.id !in s.assignedPeakIds }
        } else {
            s.peaks
        }
        val dbSnapshot = database
        val codSnapshot = s.codSimulatedPhases
        val lambda = s.effectiveLambdaA
        val ttMin = s.calibration.twoThetaMin
        val ttMax = s.calibration.twoThetaMax
        val tol = s.matchToleranceDeg
        val filters = s.elementFilters
        val strict = s.strictElementsOnly

        _uiState.update { it.copy(isSearchingPhases = true) }
        viewModelScope.launch {
            val (ranked, codRanked) = withContext(Dispatchers.Default) {
                val offlineRes = XrdPhaseDatabase.searchAndMatch(
                    database = dbSnapshot,
                    experimentalPeaks = activePeaks,
                    wavelengthA = lambda,
                    twoThetaMin = ttMin,
                    twoThetaMax = ttMax,
                    toleranceDeg = tol,
                    elementFilters = filters,
                    strictElementsOnly = strict
                )
                val onlineRes = if (codSnapshot.isNotEmpty()) {
                    val codDb = XrdPhaseDatabase.databaseFromPhases(codSnapshot, "COD Online")
                    XrdPhaseDatabase.searchAndMatch(
                        database = codDb,
                        experimentalPeaks = activePeaks,
                        wavelengthA = lambda,
                        twoThetaMin = ttMin,
                        twoThetaMax = ttMax,
                        toleranceDeg = tol,
                        elementFilters = filters,
                        strictElementsOnly = strict,
                        maxResults = codSnapshot.size
                    )
                } else {
                    emptyList()
                }
                offlineRes to onlineRes
            }
            _uiState.update {
                it.copy(
                    matchResults = ranked,
                    codMatchResults = codRanked,
                    isSearchingPhases = false
                )
            }
            updateTopPhaseSummaryOnProfile(ranked + codRanked)
        }
    }

    // ---- Step 3: Online COD Search, CIF Simulation & Local Bookmarking ----
    fun updateCodTextQuery(text: String) {
        _uiState.update { it.copy(codTextQuery = text, codErrorMessage = null) }
    }

    fun updateCodFormulaQuery(text: String) {
        _uiState.update { it.copy(codFormulaQuery = text, codErrorMessage = null) }
    }

    fun searchOnlineCod() {
        val s = _uiState.value
        if (s.isCodSearching) return
        val includedElements = s.elementFilters.filterValues { it == ElementFilterState.INCLUDE }.keys.toList()
        val textQuery = s.codTextQuery.trim()
        val formulaQuery = s.codFormulaQuery.trim()
        if (includedElements.isEmpty() && textQuery.isEmpty() && formulaQuery.isEmpty()) {
            _uiState.update {
                it.copy(codErrorMessage = "Select at least 1 'Must Include' element or enter a mineral name / chemical formula.")
            }
            return
        }

        _uiState.update {
            it.copy(
                isCodSearching = true,
                codErrorMessage = null,
                codProgressText = "Querying Crystallography Open Database...",
                codCandidates = emptyList(),
                codSimulatedPhases = emptyList(),
                codMatchResults = emptyList(),
                codFetchedCount = 0
            )
        }

        viewModelScope.launch {
            val result = CodOnlineClient.searchDistinctCandidates(
                includedElements = includedElements,
                strictElementsOnly = s.strictElementsOnly,
                textQuery = textQuery,
                formulaQuery = formulaQuery
            )
            val candidates = result.getOrElse { err ->
                val msg = friendlyCodError(err)
                _uiState.update {
                    it.copy(isCodSearching = false, codProgressText = null, codErrorMessage = msg)
                }
                return@launch
            }
            if (candidates.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isCodSearching = false,
                        codProgressText = null,
                        codErrorMessage = "No COD crystal structures matched your query. Try disabling Strict mode or broadening terms."
                    )
                }
                return@launch
            }
            _uiState.update { it.copy(codCandidates = candidates) }
            fetchCodSlice(candidates.take(COD_BATCH_SIZE), append = false)
        }
    }

    fun loadMoreCodStructures() {
        val s = _uiState.value
        if (s.isCodSearching) return
        val nextBatch = s.codCandidates.drop(s.codFetchedCount).take(COD_BATCH_SIZE)
        if (nextBatch.isEmpty()) return
        _uiState.update {
            it.copy(
                isCodSearching = true,
                codErrorMessage = null,
                codProgressText = "Simulating 0/${nextBatch.size} additional COD structures..."
            )
        }
        viewModelScope.launch {
            fetchCodSlice(nextBatch, append = true)
        }
    }

    private suspend fun fetchCodSlice(batch: List<CodSearchCandidate>, append: Boolean) {
        val s = _uiState.value
        _uiState.update { it.copy(codProgressText = "Simulating 0/${batch.size} COD structures...") }
        val simulated = runCatching {
            CodOnlineClient.fetchAndSimulateBatch(
                candidates = batch,
                wavelengthA = s.effectiveLambdaA,
                twoThetaMin = s.calibration.twoThetaMin,
                twoThetaMax = s.calibration.twoThetaMax,
                onProgress = { done, total ->
                    _uiState.update { it.copy(codProgressText = "Simulating $done/$total COD structures...") }
                }
            )
        }.getOrElse { err ->
            _uiState.update {
                it.copy(
                    isCodSearching = false,
                    codProgressText = null,
                    codErrorMessage = friendlyCodError(err)
                )
            }
            return
        }

        val combined = if (append) {
            val map = LinkedHashMap<String, XrdReferencePhase>(_uiState.value.codSimulatedPhases.size + simulated.size)
            _uiState.value.codSimulatedPhases.forEach { map[it.id] = it }
            simulated.forEach { map[it.id] = it }
            map.values.toList()
        } else {
            simulated
        }

        val nextFetched = if (append) _uiState.value.codFetchedCount + batch.size else batch.size
        val errorNote = if (combined.isEmpty()) {
            "Structures were found, but none could be simulated from their CIF files. Try Load More or another query."
        } else null

        _uiState.update {
            it.copy(
                isCodSearching = false,
                codProgressText = null,
                codSimulatedPhases = combined,
                codFetchedCount = nextFetched,
                codErrorMessage = errorNote,
                statusMessage = if (combined.isNotEmpty()) {
                    "Simulated ${simulated.size} of ${batch.size} COD structures"
                } else it.statusMessage
            )
        }
        recomputeOverlaysAndAssigned()
        runPhaseSearch()
    }

    fun toggleSaveLocalPhase(phase: XrdReferencePhase) {
        val exists = customPhases.any { it.id == phase.id }
        val updated = if (exists) {
            customPhases.filterNot { it.id == phase.id }
        } else {
            listOf(phase) + customPhases
        }
        customPhases = updated
        store?.saveCustomPhases(updated)
        database = XrdPhaseDatabase.withAdditionalPhases(baseDatabase, updated)
        _uiState.update {
            it.copy(
                savedCustomPhaseIds = updated.map { p -> p.id }.toSet(),
                dbPhaseCount = database.size,
                dbSourceLabel = database.sourceDescription,
                statusMessage = if (exists) {
                    "Removed ${phase.name} from local library"
                } else {
                    "Saved ${phase.name} (${phase.source}) for offline search"
                }
            )
        }
        recomputeOverlaysAndAssigned()
        runPhaseSearch()
    }

    private fun friendlyCodError(err: Throwable): String {
        val msg = err.message.orEmpty()
        return when {
            err is java.net.UnknownHostException -> "No internet connection. Switch to Offline Database or reconnect to search COD."
            err is java.net.SocketTimeoutException -> "COD server timed out (12s). Try narrowing your element filter."
            msg.contains("HTTP") -> "COD service error ($msg). Please try again shortly."
            else -> "Could not reach COD (${msg.ifBlank { "network error" }})."
        }
    }

    private fun allKnownPhasesMap(): Map<String, XrdReferencePhase> {
        val map = LinkedHashMap<String, XrdReferencePhase>(database.phases.size + _uiState.value.codSimulatedPhases.size)
        database.phases.forEach { map[it.id] = it }
        _uiState.value.codSimulatedPhases.forEach { map.putIfAbsent(it.id, it) }
        return map
    }

    private fun recomputeOverlaysAndAssigned() {
        val s = _uiState.value
        val phaseMap = allKnownPhasesMap()
        val overlays = if (s.showStickOverlay) {
            s.overlayPhaseIds.mapIndexedNotNull { idx, id ->
                val ref = phaseMap[id] ?: return@mapIndexedNotNull null
                val color = XrdPhaseDatabase.OVERLAY_COLORS[idx % XrdPhaseDatabase.OVERLAY_COLORS.size]
                XrdPhaseDatabase.toOverlayPhase(ref, s.effectiveLambdaA, color)
            }
        } else {
            emptyList()
        }

        // Compute which experimental peaks are explained by accepted phases
        val assigned = mutableSetOf<String>()
        val tol = s.matchToleranceDeg
        for (accId in s.acceptedPhaseIds) {
            val ref = phaseMap[accId] ?: continue
            for (rp in ref.peaks) {
                val refTt = XrdMathEngine.twoThetaFromDSpacing(rp.dSpacing.toDouble(), s.effectiveLambdaA) ?: continue
                s.peaks.filter { abs(it.twoThetaDeg - refTt) <= tol }.forEach { assigned += it.id }
            }
        }
        _uiState.update { it.copy(overlayPhases = overlays, assignedPeakIds = assigned) }
    }

    private fun updateTopPhaseSummaryOnProfile(ranked: List<XrdPhaseMatchResult>) {
        val s = _uiState.value
        val active = s.activeProfile ?: return
        val preferred = if (s.acceptedPhaseIds.isNotEmpty()) {
            val phaseMap = allKnownPhasesMap()
            val firstAcc = phaseMap[s.acceptedPhaseIds.first()]
            val matchScore = ranked.firstOrNull { it.phase.id == firstAcc?.id }?.scorePct
                ?: s.matchResults.firstOrNull { it.phase.id == firstAcc?.id }?.scorePct
                ?: s.codMatchResults.firstOrNull { it.phase.id == firstAcc?.id }?.scorePct
            firstAcc?.let { "${it.name} ${it.formula}" to matchScore }
        } else {
            val top = ranked.maxByOrNull { it.scorePct }?.takeIf { it.scorePct >= 45 }
            top?.let { "${it.phase.name} ${it.phase.formula}" to it.scorePct }
        }
        val nextLabel = preferred?.first
        val nextScore = preferred?.second
        if (nextLabel == active.topPhaseLabel && nextScore == active.topPhaseScorePct) return

        val updatedProfile = active.copy(topPhaseLabel = nextLabel, topPhaseScorePct = nextScore)
        val updatedList = s.savedProfiles.map { if (it.id == active.id) updatedProfile else it }
        store?.saveProfiles(updatedList)
        _uiState.update { it.copy(activeProfile = updatedProfile, savedProfiles = updatedList) }
    }

    fun flushPendingSave() {
        val wsStore = store ?: return
        val s = _uiState.value
        val active = s.activeProfile ?: return
        val ws = XrdPatternWorkspace(
            profileId = active.id,
            anodeName = s.anode.name,
            customLambdaA = s.customLambdaA,
            sourceModeName = s.sourceMode.name,
            calibration = s.calibration,
            peaks = s.peaks,
            rawXyPoints = s.rawXyPoints,
            prominencePct = s.prominencePct,
            peakSortModeName = s.sortMode.name,
            photoFileName = s.activePhotoFileName,
            matchToleranceDeg = s.matchToleranceDeg,
            overlayPhaseIds = s.overlayPhaseIds,
            acceptedPhaseIds = s.acceptedPhaseIds,
            showStickOverlay = s.showStickOverlay,
            scherrerK = s.scherrerK,
            betaInstDeg = s.betaInstDeg,
            broadeningModelName = s.broadeningModel.name,
            useCustomScherrerPeaks = s.useCustomScherrerPeaks,
            scherrerCustomPeaks = s.scherrerCustomPeaks,
            ciMethodName = s.ciMethod.name,
            ciAc = s.ciAcInput,
            ciAa = s.ciAaInput,
            ciI200 = s.ciI200Input,
            ciIam = s.ciIamInput
        )
        wsStore.saveWorkspace(ws)

        val updatedProfile = active.copy(
            anodeName = s.anode.name,
            customLambdaA = s.customLambdaA,
            sourceModeName = s.sourceMode.name,
            peakCount = s.peaks.size,
            updatedAtMs = System.currentTimeMillis()
        )
        val updatedList = s.savedProfiles.map {
            if (it.id == active.id) updatedProfile else it
        }.sortedByDescending { it.updatedAtMs }
        wsStore.saveProfiles(updatedList)
        _uiState.update {
            if (it.activeProfile?.id == active.id) {
                it.copy(activeProfile = updatedProfile, savedProfiles = updatedList)
            } else it
        }
    }

    // ---- Step 4: Scherrer, Williamson–Hall & Crystallinity Controls ----
    fun setScherrerK(k: Double) {
        val clamped = k.coerceIn(0.50, 1.50)
        _uiState.update { it.copy(scherrerK = clamped) }
        flushPendingSave()
    }

    fun setBetaInstDeg(beta: Double) {
        val clamped = beta.coerceIn(0.0, 2.0)
        _uiState.update { it.copy(betaInstDeg = clamped) }
        flushPendingSave()
    }

    fun setBroadeningModel(model: BroadeningModel) {
        _uiState.update { it.copy(broadeningModel = model) }
        flushPendingSave()
    }

    fun syncScherrerPeaksFromTab1() {
        _uiState.update {
            val count = it.peaks.count { pk -> pk.fwhmDeg != null && pk.fwhmDeg > 0.0 }
            it.copy(
                useCustomScherrerPeaks = false,
                scherrerCustomPeaks = emptyList(),
                statusMessage = "Synced $count peak(s) with FWHM from Tab 1"
            )
        }
        flushPendingSave()
    }

    fun loadSampleScherrerWhPeaks() {
        _uiState.update {
            it.copy(
                useCustomScherrerPeaks = true,
                scherrerCustomPeaks = XrdScherrerEngine.SAMPLE_ZNO_WH_PEAKS,
                anode = XrdAnode.CU_KA,
                customLambdaA = XrdAnode.CU_KA.wavelengthA,
                scherrerK = 0.90,
                betaInstDeg = 0.08,
                broadeningModel = BroadeningModel.GAUSSIAN,
                statusMessage = "Loaded 5 nanocrystalline ZnO peaks (β_inst = 0.08° Gaussian)"
            )
        }
        flushPendingSave()
    }

    fun addScherrerPeak(twoThetaDeg: Double, fwhmObsDeg: Double) {
        if (twoThetaDeg !in 0.5..179.5 || fwhmObsDeg <= 0.01) return
        _uiState.update { s ->
            val base = s.effectiveScherrerPeaks.map { it.copy(isFromTab1 = false) }
            val next = (base + ScherrerInputPeak(
                id = "sch_${UUID.randomUUID().toString().take(8)}",
                twoThetaDeg = twoThetaDeg,
                fwhmObsDeg = fwhmObsDeg,
                isFromTab1 = false
            )).sortedBy { it.twoThetaDeg }
            s.copy(useCustomScherrerPeaks = true, scherrerCustomPeaks = next)
        }
        flushPendingSave()
    }

    fun updateScherrerPeak(id: String, twoThetaDeg: Double, fwhmObsDeg: Double) {
        if (twoThetaDeg !in 0.5..179.5 || fwhmObsDeg <= 0.01) return
        _uiState.update { s ->
            val updated = s.effectiveScherrerPeaks.map { pk ->
                if (pk.id == id) pk.copy(twoThetaDeg = twoThetaDeg, fwhmObsDeg = fwhmObsDeg, isFromTab1 = false)
                else pk
            }.sortedBy { it.twoThetaDeg }
            s.copy(useCustomScherrerPeaks = true, scherrerCustomPeaks = updated)
        }
        flushPendingSave()
    }

    fun deleteScherrerPeak(id: String) {
        _uiState.update { s ->
            val updated = s.effectiveScherrerPeaks.filterNot { it.id == id }
            s.copy(useCustomScherrerPeaks = true, scherrerCustomPeaks = updated)
        }
        flushPendingSave()
    }

    fun setCrystallinityMethod(method: CrystallinityMethod) {
        _uiState.update { it.copy(ciMethod = method) }
        flushPendingSave()
    }

    fun updateCiAc(value: String) {
        _uiState.update { it.copy(ciAcInput = value) }
        flushPendingSave()
    }

    fun updateCiAa(value: String) {
        _uiState.update { it.copy(ciAaInput = value) }
        flushPendingSave()
    }

    fun updateCiI200(value: String) {
        _uiState.update { it.copy(ciI200Input = value) }
        flushPendingSave()
    }

    fun updateCiIam(value: String) {
        _uiState.update { it.copy(ciIamInput = value) }
        flushPendingSave()
    }

    fun autoEstimateCiFromRawXy() {
        val est = XrdScherrerEngine.estimateAreaRatioFromRawXy(_uiState.value.rawXyPoints)
        if (est == null) {
            notifyMessage("Import a Raw XY curve in Tab 1 to auto-estimate Ac and Aa.")
            return
        }
        val (ac, aa) = est
        _uiState.update {
            it.copy(
                ciMethod = CrystallinityMethod.AREA_RATIO,
                ciAcInput = String.format(Locale.US, "%.1f", ac),
                ciAaInput = String.format(Locale.US, "%.1f", aa),
                statusMessage = "Estimated Ac/Aa from Raw XY lower-envelope baseline"
            )
        }
        flushPendingSave()
    }

    // Helper for crisp FWHM caliper initialization when switching into Measure FWHM mode
    fun ensureFwhmCalipersForPeak(peakId: String) {
        val s = _uiState.value
        val pk = s.peaks.firstOrNull { it.id == peakId } ?: return
        if (pk.fwhmLeftDeg != null && pk.fwhmRightDeg != null && abs(pk.fwhmRightDeg - pk.fwhmLeftDeg) > 0.01) return
        val defaultHalf = (pk.fwhmDeg ?: 0.80) * 0.5
        updatePeakFwhmCalipers(peakId, pk.twoThetaDeg - defaultHalf, pk.twoThetaDeg + defaultHalf)
    }

    companion object {
        private const val COD_BATCH_SIZE = 15
    }
}
