package com.example.ui.calculators.tga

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
import java.util.UUID

private data class TgaUndoSnapshot(
    val points: List<TgaDtgPoint>,
    val calibration: TgaDtgCalibration2D
)

data class TgaDtgUiState(
    val savedProfiles: List<TgaAnalysisProfile> = emptyList(),
    val activeProfileId: String? = null,
    val activeTab: TgaDtgTab = TgaDtgTab.DIGITIZER_DATA,
    val sampleName: String = "Untitled TGA Run",
    val notes: String = "",
    val atmosphere: TgaAtmosphere = TgaAtmosphere.N2,
    val heatingRateCPerMin: Double = 10.0,
    val initialMassMg: Double = 10.0,
    val yUnit: TgaDtgYUnit = TgaDtgYUnit.WEIGHT_PCT,
    val sourceMode: TgaDtgSourceMode = TgaDtgSourceMode.RAW_CSV,
    val activeMode: TgaDtgDigitizerMode = TgaDtgDigitizerMode.CALIBRATE,
    val selectedCorner: TgaDtgCalCorner? = TgaDtgCalCorner.ORIGIN,
    val calibration: TgaDtgCalibration2D = TgaDtgEngine.defaultCalibration(),
    val points: List<TgaDtgPoint> = emptyList(),
    val activeTraceStroke: List<TgaDtgNormPoint> = emptyList(),
    val selectedPointId: String? = null,
    val steps: List<TgaDegradationStep> = emptyList(),
    val annotations: String = "",
    val activeBitmap: Bitmap? = null,
    val photoFileName: String? = null,
    val isZoomPanLocked: Boolean = false,
    val canUndo: Boolean = false,
    val showRawTable: Boolean = false,
    val statusMessage: String? = null,
    // Step 2: DTG, degradation steps & thermal benchmarks
    val smoothingLevel: TgaSmoothingLevel = TgaSmoothingLevel.MEDIUM,
    val dtgConvention: TgaDtgConvention = TgaDtgConvention.NEG_DW_DT,
    val showTgaCurve: Boolean = true,
    val showDtgCurve: Boolean = true,
    val showStepShading: Boolean = true,
    val showOnsetLines: Boolean = true,
    val residueLabel: String = "",
    val hasManualSteps: Boolean = false,
    val analysisResult: TgaAnalysisResult = TgaAnalysisResult(),
    val isAnalyzing: Boolean = false
) {
    val activeProfile: TgaAnalysisProfile?
        get() = savedProfiles.firstOrNull { it.id == activeProfileId }

    val curveSummary: TgaDtgEngine.CurveSummary
        get() = TgaDtgEngine.summarize(points)

    val selectedPoint: TgaDtgPoint?
        get() = points.firstOrNull { it.id == selectedPointId }

    fun toWorkspaceSnapshot(): TgaAnalysisWorkspace = TgaAnalysisWorkspace(
        profileId = activeProfileId ?: "temp",
        sampleName = sampleName,
        notes = notes,
        atmosphereName = atmosphere.name,
        heatingRateCPerMin = heatingRateCPerMin,
        initialMassMg = initialMassMg,
        yUnitName = yUnit.name,
        sourceModeName = sourceMode.name,
        calibration = calibration,
        points = points,
        steps = steps,
        annotations = annotations,
        photoFileName = photoFileName,
        isZoomPanLocked = isZoomPanLocked,
        smoothingLevelName = smoothingLevel.name,
        dtgConventionName = dtgConvention.name,
        residueLabel = residueLabel,
        showTgaCurve = showTgaCurve,
        showDtgCurve = showDtgCurve,
        showStepShading = showStepShading,
        showOnsetLines = showOnsetLines,
        hasManualSteps = hasManualSteps
    )
}

class TgaDtgViewModel : ViewModel() {

    private var store: TgaDtgWorkspaceStore? = null
    private var initialized = false
    private var saveJob: Job? = null
    private var analysisJob: Job? = null
    private val undoStack = ArrayDeque<TgaUndoSnapshot>()

    private val _uiState = MutableStateFlow(TgaDtgUiState())
    val uiState: StateFlow<TgaDtgUiState> = _uiState.asStateFlow()

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val localStore = TgaDtgWorkspaceStore(context.applicationContext)
        store = localStore
        val profiles = localStore.loadProfiles()
        _uiState.update { it.copy(savedProfiles = profiles) }
        profiles.firstOrNull()?.let { openAnalysis(it.id) }
    }

    fun selectTab(tab: TgaDtgTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectMode(mode: TgaDtgDigitizerMode) {
        _uiState.update { it.copy(activeMode = mode) }
    }

    fun selectCorner(corner: TgaDtgCalCorner?) {
        _uiState.update { it.copy(selectedCorner = corner) }
    }

    fun selectPoint(pointId: String?) {
        _uiState.update { it.copy(selectedPointId = pointId) }
    }

    fun toggleZoomPanLock() {
        _uiState.update { it.copy(isZoomPanLocked = !it.isZoomPanLocked) }
        scheduleSave()
    }

    fun toggleRawTable() {
        _uiState.update { it.copy(showRawTable = !it.showRawTable) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun openAnalysis(profileId: String) {
        val s = store ?: return
        flushPendingSave()
        undoStack.clear()
        val profile = _uiState.value.savedProfiles.firstOrNull { it.id == profileId } ?: return
        val ws = s.loadWorkspace(profileId)
        val bmp = ws?.photoFileName?.let { s.loadBitmap(it) }
        val resolvedYUnit = ws?.resolveYUnit() ?: profile.resolveYUnit()
        val resolvedM0 = ws?.initialMassMg ?: profile.initialMassMg

        _uiState.update {
            it.copy(
                activeProfileId = profileId,
                sampleName = ws?.sampleName ?: profile.title,
                notes = ws?.notes ?: profile.notes,
                atmosphere = ws?.resolveAtmosphere() ?: profile.resolveAtmosphere(),
                heatingRateCPerMin = ws?.heatingRateCPerMin ?: profile.heatingRateCPerMin,
                initialMassMg = resolvedM0,
                yUnit = resolvedYUnit,
                sourceMode = ws?.resolveSourceMode() ?: profile.resolveSourceMode(),
                calibration = ws?.calibration ?: TgaDtgEngine.defaultCalibration(yUnit = resolvedYUnit, initialMassMg = resolvedM0),
                points = ws?.points ?: emptyList(),
                activeTraceStroke = emptyList(),
                selectedPointId = null,
                steps = ws?.steps ?: emptyList(),
                annotations = ws?.annotations ?: "",
                activeBitmap = bmp,
                photoFileName = ws?.photoFileName,
                isZoomPanLocked = ws?.isZoomPanLocked ?: false,
                activeMode = if ((ws?.points?.isNotEmpty() == true) && (ws.resolveSourceMode() == TgaDtgSourceMode.RAW_CSV)) {
                    TgaDtgDigitizerMode.ADJUST
                } else {
                    TgaDtgDigitizerMode.CALIBRATE
                },
                canUndo = false,
                smoothingLevel = ws?.resolveSmoothingLevel() ?: TgaSmoothingLevel.MEDIUM,
                dtgConvention = ws?.resolveDtgConvention() ?: TgaDtgConvention.NEG_DW_DT,
                showTgaCurve = ws?.showTgaCurve ?: true,
                showDtgCurve = ws?.showDtgCurve ?: true,
                showStepShading = ws?.showStepShading ?: true,
                showOnsetLines = ws?.showOnsetLines ?: true,
                residueLabel = ws?.residueLabel.orEmpty(),
                hasManualSteps = ws?.hasManualSteps ?: (ws?.steps?.isNotEmpty() == true),
                analysisResult = TgaAnalysisResult()
            )
        }
        recomputeAnalysis(autoDetectSteps = ws?.steps.isNullOrEmpty())
    }

    fun createAnalysis(
        title: String,
        atmosphere: TgaAtmosphere,
        heatingRateCPerMin: Double,
        initialMassMg: Double,
        notes: String
    ) {
        val s = store ?: return
        flushPendingSave()
        undoStack.clear()
        val cleanTitle = title.trim().ifBlank { "TGA Run #${_uiState.value.savedProfiles.size + 1}" }
        val cleanRate = heatingRateCPerMin.takeIf { it.isFinite() && it > 0.0 } ?: 10.0
        val cleanMass = initialMassMg.takeIf { it.isFinite() && it > 0.0 } ?: 10.0
        val id = "tga_${UUID.randomUUID().toString().take(8)}"
        val now = System.currentTimeMillis()
        val cal = TgaDtgEngine.defaultCalibration(yUnit = TgaDtgYUnit.WEIGHT_PCT, initialMassMg = cleanMass)

        val profile = TgaAnalysisProfile(
            id = id,
            title = cleanTitle,
            notes = notes.trim(),
            atmosphereName = atmosphere.name,
            heatingRateCPerMin = cleanRate,
            initialMassMg = cleanMass,
            yUnitName = TgaDtgYUnit.WEIGHT_PCT.name,
            sourceModeName = TgaDtgSourceMode.PHOTO.name,
            pointCount = 0,
            stepCount = 0,
            updatedAtMs = now
        )
        val workspace = TgaAnalysisWorkspace(
            profileId = id,
            sampleName = cleanTitle,
            notes = notes.trim(),
            atmosphereName = atmosphere.name,
            heatingRateCPerMin = cleanRate,
            initialMassMg = cleanMass,
            yUnitName = TgaDtgYUnit.WEIGHT_PCT.name,
            sourceModeName = TgaDtgSourceMode.PHOTO.name,
            calibration = cal
        )
        val updatedProfiles = listOf(profile) + _uiState.value.savedProfiles
        s.saveWorkspace(workspace)
        s.saveProfiles(updatedProfiles)

        _uiState.update {
            it.copy(
                savedProfiles = updatedProfiles,
                activeProfileId = id,
                activeTab = TgaDtgTab.DIGITIZER_DATA,
                sampleName = cleanTitle,
                notes = notes.trim(),
                atmosphere = atmosphere,
                heatingRateCPerMin = cleanRate,
                initialMassMg = cleanMass,
                yUnit = TgaDtgYUnit.WEIGHT_PCT,
                sourceMode = TgaDtgSourceMode.PHOTO,
                activeMode = TgaDtgDigitizerMode.CALIBRATE,
                calibration = cal,
                points = emptyList(),
                activeTraceStroke = emptyList(),
                selectedPointId = null,
                steps = emptyList(),
                annotations = notes.trim(),
                activeBitmap = null,
                photoFileName = null,
                isZoomPanLocked = false,
                canUndo = false,
                showRawTable = false,
                smoothingLevel = TgaSmoothingLevel.MEDIUM,
                dtgConvention = TgaDtgConvention.NEG_DW_DT,
                showTgaCurve = true,
                showDtgCurve = true,
                showStepShading = true,
                showOnsetLines = true,
                residueLabel = "",
                hasManualSteps = false,
                analysisResult = TgaAnalysisResult()
            )
        }
    }

    fun updateProfileMetadata(
        id: String,
        title: String,
        atmosphere: TgaAtmosphere,
        heatingRateCPerMin: Double,
        initialMassMg: Double,
        notes: String
    ) {
        val s = store ?: return
        val cleanTitle = title.trim().ifBlank { "Untitled TGA Run" }
        val cleanRate = heatingRateCPerMin.takeIf { it.isFinite() && it > 0.0 } ?: 10.0
        val cleanMass = initialMassMg.takeIf { it.isFinite() && it > 0.0 } ?: 10.0
        val updatedList = _uiState.value.savedProfiles.map { p ->
            if (p.id == id) {
                p.copy(
                    title = cleanTitle,
                    atmosphereName = atmosphere.name,
                    heatingRateCPerMin = cleanRate,
                    initialMassMg = cleanMass,
                    notes = notes.trim(),
                    updatedAtMs = System.currentTimeMillis()
                )
            } else p
        }.sortedByDescending { it.updatedAtMs }
        s.saveProfiles(updatedList)

        if (_uiState.value.activeProfileId == id) {
            _uiState.update {
                it.copy(
                    savedProfiles = updatedList,
                    sampleName = cleanTitle,
                    atmosphere = atmosphere,
                    heatingRateCPerMin = cleanRate,
                    initialMassMg = cleanMass,
                    notes = notes.trim()
                )
            }
            scheduleSave()
        } else {
            s.loadWorkspace(id)?.let { ws ->
                s.saveWorkspace(
                    ws.copy(
                        sampleName = cleanTitle,
                        atmosphereName = atmosphere.name,
                        heatingRateCPerMin = cleanRate,
                        initialMassMg = cleanMass,
                        notes = notes.trim()
                    )
                )
            }
            _uiState.update { it.copy(savedProfiles = updatedList) }
        }
    }

    fun deleteAnalysis(id: String) {
        val s = store ?: return
        s.deleteWorkspace(id)
        val remaining = _uiState.value.savedProfiles.filterNot { it.id == id }
        s.saveProfiles(remaining)
        val wasActive = _uiState.value.activeProfileId == id
        _uiState.update {
            it.copy(
                savedProfiles = remaining,
                activeProfileId = if (wasActive) remaining.firstOrNull()?.id else it.activeProfileId,
                statusMessage = "Deleted TGA analysis"
            )
        }
        if (wasActive && remaining.isNotEmpty()) {
            openAnalysis(remaining.first().id)
        }
    }

    // ---------- Metadata & Settings (Tab 1 Card) ----------

    fun setSampleName(name: String) {
        _uiState.update { it.copy(sampleName = name) }
        scheduleSave()
    }

    fun setAtmosphere(atmosphere: TgaAtmosphere) {
        _uiState.update { it.copy(atmosphere = atmosphere) }
        scheduleSave()
    }

    fun setHeatingRate(rateCPerMin: Double) {
        if (!rateCPerMin.isFinite() || rateCPerMin <= 0.0) return
        _uiState.update { it.copy(heatingRateCPerMin = rateCPerMin) }
        recomputeAnalysis(autoDetectSteps = false)
        scheduleSave()
    }

    fun setInitialMassMg(massMg: Double) {
        if (!massMg.isFinite() || massMg <= 0.0) return
        _uiState.update { st ->
            val nextCal = if (st.yUnit == TgaDtgYUnit.MASS_MG) {
                st.calibration.copy(
                    yMin = 0.0,
                    yMaxVal = (massMg * 1.05)
                )
            } else st.calibration
            st.copy(initialMassMg = massMg, calibration = nextCal)
        }
        recomputeAnalysis(autoDetectSteps = false)
        scheduleSave()
    }

    fun setYUnit(targetUnit: TgaDtgYUnit) {
        _uiState.update { st ->
            if (st.yUnit == targetUnit) return@update st
            val m0 = st.initialMassMg.coerceAtLeast(0.0001)
            val newYMin = if (targetUnit == TgaDtgYUnit.WEIGHT_PCT) {
                (st.calibration.yMin / m0) * 100.0
            } else {
                (st.calibration.yMin / 100.0) * m0
            }
            val newYMax = if (targetUnit == TgaDtgYUnit.WEIGHT_PCT) {
                (st.calibration.yMaxVal / m0) * 100.0
            } else {
                (st.calibration.yMaxVal / 100.0) * m0
            }
            val nextCal = st.calibration.copy(
                yMin = newYMin.coerceAtLeast(0.0),
                yMaxVal = newYMax.coerceAtLeast(newYMin + 0.1)
            )
            st.copy(yUnit = targetUnit, calibration = nextCal)
        }
        scheduleSave()
    }

    // ---------- Sample Presets / Photo / CSV Import ----------

    fun loadSamplePreset(preset: TgaDtgSamplePreset) {
        val s = store ?: return
        val profileId = _uiState.value.activeProfileId ?: return
        pushUndo()

        val points = TgaDtgEngine.generateSamplePoints(preset)
        val bitmap = TgaDtgEngine.generateSampleBitmap(preset)
        val photoName = s.saveBitmap(profileId, bitmap)
        val m0 = preset.initialMassMg
        val yUnit = _uiState.value.yUnit
        val cal = TgaDtgEngine.defaultCalibration(preset.tMinC, preset.tMaxC, yUnit, m0)

        val mappedPoints = points.map { pt ->
            val yDisp = pt.displayY(yUnit, m0)
            val norm = cal.dataToNorm(pt.temperatureC, yDisp)
            pt.copy(normU = norm?.u, normV = norm?.v)
        }

        _uiState.update {
            it.copy(
                sampleName = preset.defaultSampleName,
                notes = preset.defaultNotes,
                atmosphere = preset.atmosphere,
                heatingRateCPerMin = preset.heatingRateCPerMin,
                initialMassMg = m0,
                sourceMode = TgaDtgSourceMode.PHOTO,
                activeMode = TgaDtgDigitizerMode.CALIBRATE,
                calibration = cal,
                points = mappedPoints,
                selectedPointId = null,
                activeBitmap = bitmap,
                photoFileName = photoName,
                annotations = preset.defaultNotes,
                steps = emptyList(),
                hasManualSteps = false,
                residueLabel = when (preset) {
                    TgaDtgSamplePreset.HYDROGEL_NANOCOMPOSITE -> "Inorganic TiO₂ Ash"
                    TgaDtgSamplePreset.CALCIUM_OXALATE -> "CaO Residue"
                    TgaDtgSamplePreset.FLAME_RETARDANT_POLYMER -> "Carbonaceous Char"
                },
                statusMessage = "Loaded ${preset.menuTitle} (${mappedPoints.size} pts)"
            )
        }
        recomputeAnalysis(autoDetectSteps = true, persistAfter = true)
    }

    fun setImportedBitmap(bitmap: Bitmap, sourceLabel: String = "photo") {
        val s = store ?: return
        val profileId = _uiState.value.activeProfileId ?: return
        pushUndo()
        val fileName = s.saveBitmap(profileId, bitmap)
        _uiState.update {
            it.copy(
                sourceMode = TgaDtgSourceMode.PHOTO,
                activeMode = TgaDtgDigitizerMode.CALIBRATE,
                activeBitmap = bitmap,
                photoFileName = fileName,
                selectedCorner = TgaDtgCalCorner.ORIGIN,
                selectedPointId = null,
                statusMessage = "Imported $sourceLabel. Drag crosshairs onto axis ticks."
            )
        }
        flushPendingSave()
    }

    fun importCsvText(rawText: String, sourceLabel: String = "CSV") {
        val st = _uiState.value
        val parsed = TgaDtgEngine.parseRawCsv(rawText, st.yUnit, st.initialMassMg)
        if (parsed.size < 2) {
            _uiState.update {
                it.copy(statusMessage = "Could not parse valid (Temperature, Weight) pairs.")
            }
            return
        }
        pushUndo()
        val minT = parsed.first().temperatureC
        val maxT = parsed.last().temperatureC.coerceAtLeast(minT + 1.0)
        val maxYData = parsed.maxOf { it.displayY(st.yUnit, st.initialMassMg) }
        val minYData = parsed.minOf { it.displayY(st.yUnit, st.initialMassMg) }
        val cal = TgaDtgCalibration2D(
            origin = TgaDtgNormPoint(TgaDtgEngine.DEFAULT_ORIGIN_U, TgaDtgEngine.DEFAULT_ORIGIN_V),
            xMax = TgaDtgNormPoint(TgaDtgEngine.DEFAULT_XMAX_U, TgaDtgEngine.DEFAULT_ORIGIN_V),
            yMax = TgaDtgNormPoint(TgaDtgEngine.DEFAULT_ORIGIN_U, TgaDtgEngine.DEFAULT_YMAX_V),
            tMinC = minT,
            tMaxC = maxT,
            yMin = (minYData - (maxYData - minYData) * 0.04).coerceAtLeast(0.0),
            yMaxVal = (maxYData + (maxYData - minYData) * 0.06).coerceAtLeast(minYData + 1.0)
        )
        val withNorms = parsed.map { pt ->
            val norm = cal.dataToNorm(pt.temperatureC, pt.displayY(st.yUnit, st.initialMassMg))
            pt.copy(normU = norm?.u, normV = norm?.v)
        }
        _uiState.update {
            it.copy(
                sourceMode = TgaDtgSourceMode.RAW_CSV,
                activeMode = TgaDtgDigitizerMode.ADJUST,
                calibration = cal,
                points = withNorms,
                selectedPointId = null,
                steps = emptyList(),
                hasManualSteps = false,
                statusMessage = "Imported ${withNorms.size} points from $sourceLabel"
            )
        }
        recomputeAnalysis(autoDetectSteps = true, persistAfter = true)
    }

    // ---------- Calibration & Curve Editing ----------

    fun updateAxisBound(field: TgaAxisBoundField, rawValue: Double) {
        if (!rawValue.isFinite()) return
        pushUndo()
        _uiState.update { st ->
            val cal = st.calibration
            val updated = when (field) {
                TgaAxisBoundField.T_MIN -> cal.copy(tMinC = rawValue)
                TgaAxisBoundField.T_MAX -> cal.copy(tMaxC = rawValue)
                TgaAxisBoundField.Y_MIN -> cal.copy(yMin = rawValue)
                TgaAxisBoundField.Y_MAX -> cal.copy(yMaxVal = rawValue)
            }
            val recomputedPoints = if (st.sourceMode == TgaDtgSourceMode.PHOTO) {
                recomputePointsFromNorm(st.points, updated, st.yUnit, st.initialMassMg)
            } else {
                st.points
            }
            st.copy(calibration = updated, points = recomputedPoints)
        }
        scheduleSave()
    }

    fun moveCalibrationCorner(corner: TgaDtgCalCorner, norm: TgaDtgNormPoint) {
        val clamped = TgaDtgNormPoint(norm.u.coerceIn(0f, 1f), norm.v.coerceIn(0f, 1f))
        _uiState.update { st ->
            val cal = when (corner) {
                TgaDtgCalCorner.ORIGIN -> st.calibration.copy(origin = clamped)
                TgaDtgCalCorner.X_MAX -> st.calibration.copy(xMax = clamped)
                TgaDtgCalCorner.Y_MAX -> st.calibration.copy(yMax = clamped)
            }
            val recomputedPoints = if (st.sourceMode == TgaDtgSourceMode.PHOTO) {
                recomputePointsFromNorm(st.points, cal, st.yUnit, st.initialMassMg)
            } else st.points
            st.copy(calibration = cal, points = recomputedPoints, selectedCorner = corner)
        }
        scheduleSave()
    }

    fun recordUndoCheckpoint() {
        pushUndo()
    }

    fun startFreehandTrace(norm: TgaDtgNormPoint) {
        _uiState.update {
            it.copy(
                activeTraceStroke = listOf(norm),
                selectedPointId = null
            )
        }
    }

    fun appendFreehandTrace(norm: TgaDtgNormPoint) {
        _uiState.update { current ->
            val last = current.activeTraceStroke.lastOrNull()
            if (last != null) {
                val du = norm.u - last.u
                val dv = norm.v - last.v
                if (du * du + dv * dv < 0.00001f) return@update current
            }
            current.copy(activeTraceStroke = current.activeTraceStroke + norm)
        }
    }

    fun cancelFreehandTrace() {
        _uiState.update { current ->
            if (current.activeTraceStroke.isEmpty()) current
            else current.copy(activeTraceStroke = emptyList())
        }
    }

    fun finishFreehandTrace() {
        val st = _uiState.value
        val stroke = st.activeTraceStroke
        if (stroke.size < 2) {
            _uiState.update { it.copy(activeTraceStroke = emptyList()) }
            return
        }

        val simplifiedNorms = TgaSplineEngine.simplifyAndResampleTrace(
            rawPoints = stroke,
            calibration = st.calibration,
            targetMinNodes = 12,
            targetMaxNodes = 28
        )

        if (simplifiedNorms.size < 2) {
            _uiState.update {
                it.copy(
                    activeTraceStroke = emptyList(),
                    statusMessage = "Trace a wider curve across the calibrated temperature axis."
                )
            }
            return
        }

        val newPoints = TgaSplineEngine.nodesToCalibratedPoints(
            nodes = simplifiedNorms,
            calibration = st.calibration,
            yUnit = st.yUnit,
            initialMassMg = st.initialMassMg
        )

        if (newPoints.size < 2) {
            _uiState.update {
                it.copy(
                    activeTraceStroke = emptyList(),
                    statusMessage = "Could not map trace to calibrated bounds. Check calibration pins."
                )
            }
            return
        }

        pushUndo()
        _uiState.update {
            it.copy(
                points = newPoints,
                activeTraceStroke = emptyList(),
                selectedPointId = null,
                activeMode = TgaDtgDigitizerMode.ADJUST,
                hasManualSteps = false,
                statusMessage = "${newPoints.size} control nodes generated. Drag any node to refine, or tap the curve to insert."
            )
        }
        recomputeAnalysis(autoDetectSteps = true, persistAfter = true)
    }

    fun insertNodeOnCurve(tapNorm: TgaDtgNormPoint): Boolean {
        val st = _uiState.value
        val currentNodes = st.points.mapNotNull { pt ->
            val u = pt.normU
            val v = pt.normV
            if (st.sourceMode == TgaDtgSourceMode.PHOTO && u != null && v != null) {
                TgaDtgNormPoint(u, v)
            } else {
                st.calibration.dataToNorm(pt.temperatureC, pt.displayY(st.yUnit, st.initialMassMg))
            }
        }
        val insertion = TgaSplineEngine.findCurveInsertionPoint(tapNorm, currentNodes) ?: return false

        // Avoid inserting directly on top of an existing node
        val tooClose = currentNodes.any { node ->
            val du = node.u - insertion.u
            val dv = node.v - insertion.v
            du * du + dv * dv < 0.00025f
        }
        if (tooClose) return false

        val insertedList = TgaSplineEngine.nodesToCalibratedPoints(
            nodes = listOf(insertion),
            calibration = st.calibration,
            yUnit = st.yUnit,
            initialMassMg = st.initialMassMg
        )
        val newPt = insertedList.firstOrNull() ?: return false

        pushUndo()
        val updated = (st.points + newPt).sortedBy { it.temperatureC }
        _uiState.update {
            it.copy(
                points = updated,
                selectedPointId = newPt.id,
                statusMessage = "Inserted node #${updated.indexOfFirst { p -> p.id == newPt.id } + 1} (${updated.size} nodes)"
            )
        }
        recomputeAnalysis(autoDetectSteps = !_uiState.value.hasManualSteps)
        scheduleSave()
        return true
    }

    fun addTracePointAtNorm(norm: TgaDtgNormPoint) {
        val st = _uiState.value
        val newPt = TgaSplineEngine.nodesToCalibratedPoints(
            nodes = listOf(norm),
            calibration = st.calibration,
            yUnit = st.yUnit,
            initialMassMg = st.initialMassMg
        ).firstOrNull() ?: return

        pushUndo()
        val nextPoints = (st.points + newPt).sortedBy { it.temperatureC }
        _uiState.update {
            it.copy(
                points = nextPoints,
                selectedPointId = newPt.id
            )
        }
        recomputeAnalysis(autoDetectSteps = !_uiState.value.hasManualSteps)
        scheduleSave()
    }

    fun movePointToNorm(pointId: String, norm: TgaDtgNormPoint) {
        val st = _uiState.value
        val sorted = st.points.sortedBy { it.temperatureC }
        val idx = sorted.indexOfFirst { it.id == pointId }
        if (idx == -1) return

        // Keep horizontal drag monotonic between neighboring nodes so the spline never folds over
        val minGapU = 0.004f
        fun normOf(pt: TgaDtgPoint): TgaDtgNormPoint? =
            if (st.sourceMode == TgaDtgSourceMode.PHOTO && pt.normU != null && pt.normV != null) {
                TgaDtgNormPoint(pt.normU, pt.normV)
            } else {
                st.calibration.dataToNorm(pt.temperatureC, pt.displayY(st.yUnit, st.initialMassMg))
            }

        val leftU = if (idx > 0) (normOf(sorted[idx - 1])?.u ?: 0f) + minGapU else 0f
        val rightU = if (idx < sorted.lastIndex) (normOf(sorted[idx + 1])?.u ?: 1f) - minGapU else 1f
        val clampedNorm = TgaDtgNormPoint(
            u = norm.u.coerceIn(leftU.coerceAtMost(rightU), rightU.coerceAtLeast(leftU)).coerceIn(0f, 1f),
            v = norm.v.coerceIn(0f, 1f)
        )

        val mapped = TgaSplineEngine.nodesToCalibratedPoints(
            nodes = listOf(clampedNorm),
            calibration = st.calibration,
            yUnit = st.yUnit,
            initialMassMg = st.initialMassMg
        ).firstOrNull() ?: return

        val updated = sorted.toMutableList()
        updated[idx] = updated[idx].copy(
            temperatureC = mapped.temperatureC,
            weightPct = mapped.weightPct,
            normU = mapped.normU,
            normV = mapped.normV
        )
        _uiState.update { it.copy(points = updated.sortedBy { p -> p.temperatureC }, selectedPointId = pointId) }
        recomputeAnalysis(autoDetectSteps = !_uiState.value.hasManualSteps)
        scheduleSave()
    }

    fun updatePointValues(pointId: String, temperatureC: Double, displayY: Double) {
        if (!temperatureC.isFinite() || !displayY.isFinite()) return
        pushUndo()
        val st = _uiState.value
        val m0 = st.initialMassMg.coerceAtLeast(0.0001)
        val weightPct = when (st.yUnit) {
            TgaDtgYUnit.WEIGHT_PCT -> displayY
            TgaDtgYUnit.MASS_MG -> (displayY / m0) * 100.0
        }.coerceIn(0.0, 130.0)
        val norm = st.calibration.dataToNorm(temperatureC, displayY)
        val updated = st.points.map { pt ->
            if (pt.id == pointId) {
                pt.copy(
                    temperatureC = temperatureC,
                    weightPct = weightPct,
                    normU = norm?.u,
                    normV = norm?.v
                )
            } else pt
        }.sortedBy { it.temperatureC }
        _uiState.update { it.copy(points = updated) }
        recomputeAnalysis(autoDetectSteps = !_uiState.value.hasManualSteps)
        scheduleSave()
    }

    fun deletePoint(pointId: String) {
        pushUndo()
        _uiState.update { st ->
            st.copy(
                points = st.points.filterNot { it.id == pointId },
                selectedPointId = if (st.selectedPointId == pointId) null else st.selectedPointId
            )
        }
        recomputeAnalysis(autoDetectSteps = !_uiState.value.hasManualSteps)
        scheduleSave()
    }

    fun clearTrace() {
        if (_uiState.value.points.isEmpty()) return
        pushUndo()
        _uiState.update {
            it.copy(
                points = emptyList(),
                activeTraceStroke = emptyList(),
                selectedPointId = null,
                steps = emptyList(),
                hasManualSteps = false,
                analysisResult = TgaAnalysisResult(),
                statusMessage = "Trace cleared"
            )
        }
        flushPendingSave()
    }

    fun resetCalibration() {
        pushUndo()
        _uiState.update { st ->
            val cal = TgaDtgEngine.defaultCalibration(
                tMinC = st.calibration.tMinC,
                tMaxC = st.calibration.tMaxC,
                yUnit = st.yUnit,
                initialMassMg = st.initialMassMg
            )
            st.copy(
                calibration = cal,
                selectedCorner = TgaDtgCalCorner.ORIGIN,
                statusMessage = "Calibration crosshairs reset"
            )
        }
        scheduleSave()
    }

    fun sortAndNormalizeTrace() {
        val st = _uiState.value
        if (st.points.isEmpty()) return
        pushUndo()
        val normalized = TgaDtgEngine.sortAndNormalizeTo100(st.points, st.calibration)
        _uiState.update {
            it.copy(
                points = normalized,
                statusMessage = "Sorted by T & normalized start to 100.0%"
            )
        }
        recomputeAnalysis(autoDetectSteps = !_uiState.value.hasManualSteps, persistAfter = true)
    }

    fun undo() {
        val snap = undoStack.removeLastOrNull() ?: return
        _uiState.update {
            it.copy(
                points = snap.points,
                activeTraceStroke = emptyList(),
                selectedPointId = it.selectedPointId?.takeIf { sel -> snap.points.any { p -> p.id == sel } },
                calibration = snap.calibration,
                canUndo = undoStack.isNotEmpty()
            )
        }
        recomputeAnalysis(autoDetectSteps = !_uiState.value.hasManualSteps)
        scheduleSave()
    }

    // ---------- Tab 2: DTG, Smoothing & Degradation Steps ----------

    fun setSmoothingLevel(level: TgaSmoothingLevel) {
        if (_uiState.value.smoothingLevel == level) return
        _uiState.update { it.copy(smoothingLevel = level) }
        recomputeAnalysis(autoDetectSteps = false, persistAfter = true)
    }

    fun setDtgConvention(convention: TgaDtgConvention) {
        _uiState.update { it.copy(dtgConvention = convention) }
        scheduleSave()
    }

    fun toggleShowTgaCurve() {
        _uiState.update { it.copy(showTgaCurve = !it.showTgaCurve) }
        scheduleSave()
    }

    fun toggleShowDtgCurve() {
        _uiState.update { it.copy(showDtgCurve = !it.showDtgCurve) }
        scheduleSave()
    }

    fun toggleShowStepShading() {
        _uiState.update { it.copy(showStepShading = !it.showStepShading) }
        scheduleSave()
    }

    fun toggleShowOnsetLines() {
        _uiState.update { it.copy(showOnsetLines = !it.showOnsetLines) }
        scheduleSave()
    }

    fun setResidueLabel(label: String) {
        _uiState.update { it.copy(residueLabel = label) }
        scheduleSave()
    }

    fun autoDetectSteps() {
        if (_uiState.value.points.size < 2) {
            _uiState.update { it.copy(statusMessage = "Load or trace a TGA curve first.") }
            return
        }
        _uiState.update { it.copy(hasManualSteps = false) }
        recomputeAnalysis(autoDetectSteps = true, persistAfter = true) { result ->
            _uiState.update {
                it.copy(statusMessage = "Detected ${result.steps.size} degradation step${if (result.steps.size == 1) "" else "s"}")
            }
        }
    }

    fun addManualStep() {
        val st = _uiState.value
        val grid = st.analysisResult.gridPoints
        val tMin = if (grid.isNotEmpty()) grid.first().temperatureC else st.calibration.tMinC
        val tMax = if (grid.isNotEmpty()) grid.last().temperatureC else st.calibration.tMaxC
        val span = (tMax - tMin).coerceAtLeast(20.0)

        val lastEnd = st.steps.maxOfOrNull { it.tEndC }
        val newStart = if (lastEnd != null && lastEnd + 20.0 < tMax) {
            lastEnd
        } else {
            tMin + span * 0.25
        }
        val newEnd = (newStart + (span * 0.20).coerceAtLeast(40.0)).coerceAtMost(tMax)
        val idx = st.steps.size + 1

        val newStep = if (grid.size >= 2) {
            TgaAnalysisEngine.computeStepMetrics(
                stepId = "step_${UUID.randomUUID().toString().take(8)}",
                label = "Step $idx",
                tStartInput = newStart,
                tEndInput = newEnd,
                componentAssignment = "",
                grid = grid,
                beta = st.heatingRateCPerMin,
                initialMassMg = st.initialMassMg
            )
        } else {
            TgaDegradationStep(
                label = "Step $idx",
                tStartC = newStart,
                tEndC = newEnd
            )
        }

        val updated = (st.steps + newStep).sortedBy { it.tStartC }
            .mapIndexed { i, s -> s.copy(label = "Step ${i + 1}") }
        _uiState.update {
            it.copy(
                steps = updated,
                hasManualSteps = true,
                analysisResult = it.analysisResult.copy(steps = updated)
            )
        }
        flushPendingSave()
    }

    fun updateStepWindow(stepId: String, tStartC: Double, tEndC: Double) {
        if (!tStartC.isFinite() || !tEndC.isFinite()) return
        val st = _uiState.value
        val grid = st.analysisResult.gridPoints
        val updated = st.steps.map { step ->
            if (step.id == stepId) {
                if (grid.size >= 2) {
                    TgaAnalysisEngine.computeStepMetrics(
                        stepId = step.id,
                        label = step.label,
                        tStartInput = tStartC,
                        tEndInput = tEndC,
                        componentAssignment = step.componentAssignment,
                        grid = grid,
                        beta = st.heatingRateCPerMin,
                        initialMassMg = st.initialMassMg
                    )
                } else {
                    step.copy(tStartC = minOf(tStartC, tEndC), tEndC = maxOf(tStartC, tEndC))
                }
            } else step
        }.sortedBy { it.tStartC }
            .mapIndexed { i, s -> s.copy(label = "Step ${i + 1}") }

        _uiState.update {
            it.copy(
                steps = updated,
                hasManualSteps = true,
                analysisResult = it.analysisResult.copy(steps = updated)
            )
        }
        scheduleSave()
    }

    fun updateStepAssignment(stepId: String, assignment: String) {
        _uiState.update { st ->
            val updated = st.steps.map { step ->
                if (step.id == stepId) step.copy(componentAssignment = assignment) else step
            }
            st.copy(
                steps = updated,
                analysisResult = st.analysisResult.copy(steps = updated)
            )
        }
        scheduleSave()
    }

    fun deleteStep(stepId: String) {
        _uiState.update { st ->
            val updated = st.steps.filterNot { it.id == stepId }
                .mapIndexed { i, s -> s.copy(label = "Step ${i + 1}") }
            st.copy(
                steps = updated,
                hasManualSteps = true,
                analysisResult = st.analysisResult.copy(steps = updated)
            )
        }
        flushPendingSave()
    }

    private fun recomputeAnalysis(
        autoDetectSteps: Boolean,
        persistAfter: Boolean = false,
        onComplete: ((TgaAnalysisResult) -> Unit)? = null
    ) {
        val snapshot = _uiState.value
        if (snapshot.points.size < 2) {
            _uiState.update { it.copy(analysisResult = TgaAnalysisResult(), isAnalyzing = false) }
            return
        }
        analysisJob?.cancel()
        _uiState.update { it.copy(isAnalyzing = true) }
        analysisJob = viewModelScope.launch(Dispatchers.Default) {
            val result = TgaAnalysisEngine.analyze(
                rawPoints = snapshot.points,
                heatingRateCPerMin = snapshot.heatingRateCPerMin,
                initialMassMg = snapshot.initialMassMg,
                smoothingLevel = snapshot.smoothingLevel,
                existingSteps = snapshot.steps,
                autoDetect = autoDetectSteps
            )
            _uiState.update { cur ->
                cur.copy(
                    analysisResult = result,
                    steps = result.steps,
                    isAnalyzing = false
                )
            }
            if (persistAfter) {
                persistNow()
            }
            onComplete?.invoke(result)
        }
    }

    private fun pushUndo() {
        val st = _uiState.value
        if (undoStack.size >= 25) undoStack.removeFirst()
        undoStack.addLast(TgaUndoSnapshot(st.points, st.calibration))
        _uiState.update { it.copy(canUndo = true) }
    }

    private fun recomputePointsFromNorm(
        points: List<TgaDtgPoint>,
        cal: TgaDtgCalibration2D,
        yUnit: TgaDtgYUnit,
        initialMassMg: Double
    ): List<TgaDtgPoint> {
        val m0 = initialMassMg.coerceAtLeast(0.0001)
        return points.map { pt ->
            val u = pt.normU
            val v = pt.normV
            if (u != null && v != null) {
                val data = cal.normToData(u, v)
                if (data != null) {
                    val weightPct = when (yUnit) {
                        TgaDtgYUnit.WEIGHT_PCT -> data.second
                        TgaDtgYUnit.MASS_MG -> (data.second / m0) * 100.0
                    }.coerceIn(0.0, 130.0)
                    pt.copy(temperatureC = data.first, weightPct = weightPct)
                } else pt
            } else pt
        }.sortedBy { it.temperatureC }
    }

    // ---------- Auto-Save Persistence ----------

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            delay(300)
            persistNow()
        }
    }

    fun flushPendingSave(stepCountOverride: Int? = null) {
        saveJob?.cancel()
        persistNow(stepCountOverride)
    }

    private fun persistNow(stepCountOverride: Int? = null) {
        val s = store ?: return
        val st = _uiState.value
        val activeId = st.activeProfileId ?: return
        val ws = st.toWorkspaceSnapshot()
        s.saveWorkspace(ws)

        val summary = TgaDtgEngine.summarize(st.points)
        val res = st.analysisResult
        val effectiveT5 = res.t5PctC ?: summary.t5PctC
        val effectiveAsh = res.residualPct ?: summary.finalResiduePct
        val effectiveStepCount = stepCountOverride ?: if (st.steps.isNotEmpty()) st.steps.size else 0

        val updatedProfiles = st.savedProfiles.map { p ->
            if (p.id == activeId) {
                p.copy(
                    title = st.sampleName.ifBlank { p.title },
                    notes = st.notes,
                    atmosphereName = st.atmosphere.name,
                    heatingRateCPerMin = st.heatingRateCPerMin,
                    initialMassMg = st.initialMassMg,
                    yUnitName = st.yUnit.name,
                    sourceModeName = st.sourceMode.name,
                    pointCount = st.points.size,
                    stepCount = effectiveStepCount,
                    t5PctC = effectiveT5,
                    ashPct = effectiveAsh,
                    updatedAtMs = System.currentTimeMillis()
                )
            } else p
        }.sortedByDescending { it.updatedAtMs }
        s.saveProfiles(updatedProfiles)
        _uiState.update { it.copy(savedProfiles = updatedProfiles) }
    }
}
