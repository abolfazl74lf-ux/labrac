package com.example.ui.calculators.physical.kissinger

import android.content.Context
import androidx.lifecycle.ViewModel
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.example.ui.calculators.physical.thermal.KissingerToArrheniusPayload
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.round

data class KissingerUiState(
    val activeTab: ThermalKineticsTab = ThermalKineticsTab.KISSINGER,
    // Tab 1: Kissinger (Tp) — preserved intact
    val betaUnit: HeatingRateUnit = HeatingRateUnit.C_PER_MIN,
    val tempUnit: ArrheniusTempUnit = ArrheniusTempUnit.CELSIUS,
    val runs: List<KissingerRunRow> = KissingerMathEngine.defaultSampleRuns(),
    val regression: KissingerRegressionResult? = null,
    val errorMessage: String? = null,
    // Tab 2: TGA Digitizer
    val tgaCurves: List<TgaCurve> = TgaMathEngine.defaultCurves(),
    val activeTgaCurveId: String = "beta_5",
    val tgaCalibration: TgaCalibration2D = TgaSampleGenerator.sampleCalibration(TgaTempUnit.CELSIUS),
    val tgaTempUnit: TgaTempUnit = TgaTempUnit.CELSIUS,
    val tgaYMode: TgaYMode = TgaYMode.WEIGHT_PCT,
    val tgaToolMode: TgaToolMode = TgaToolMode.TRACE,
    val tgaTMinText: String = "100",
    val tgaTMaxText: String = "600",
    val tgaYMinText: String = "0",
    val tgaYMaxText: String = "100",
    val tgaUseGlobalBaseline: Boolean = false,
    val tgaGlobalW0Text: String = "100",
    val tgaGlobalWInfText: String = "12.4",
    val extractedTgaCurves: List<ExtractedTgaCurveData> = emptyList(),
    // Tab 3 handoff matrix persisted across sessions
    val extractedIsoMatrix: TgaIsoMatrix? = IsoconversionalThermalEngine.sampleSingleStepPolymer(),
    // Tab 3: OFW, KAS & Starink Isoconversional Analysis
    val isoFocusMethod: IsoMethod = IsoMethod.STARINK,
    val isoChartMode: IsoChartMode = IsoChartMode.EA_PROFILE,
    val isoSourceLabel: String = "Built-in Sample · Single-Step Polymer",
    val isoLifetimeAlpha: Double = 0.10,
    val isoServiceTempText: String = "120",
    val isoAnalysis: IsoAnalysisResult = IsoconversionalThermalEngine.computeAnalysis(null),
    val isoLifetimeResult: IsoLifetimeResult? = null,
    val statusMessage: String? = null
)

class KissingerViewModel : ViewModel() {

    private var storage: KissingerStorage? = null

    private val _uiState = MutableStateFlow(KissingerUiState())
    val uiState: StateFlow<KissingerUiState> = _uiState.asStateFlow()

    private val tgaUndoStacks = mutableMapOf<String, ArrayDeque<List<TgaTracePoint>>>()
    private val maxUndoDepth = 25

    fun canUndoActiveTgaCurve(): Boolean {
        val activeId = _uiState.value.activeTgaCurveId
        if (!tgaUndoStacks[activeId].isNullOrEmpty()) return true
        return _uiState.value.tgaCurves.firstOrNull { it.id == activeId }?.points?.isNotEmpty() == true
    }

    private fun pushTgaUndoSnapshot(curveId: String, snapshot: List<TgaTracePoint>) {
        val stack = tgaUndoStacks.getOrPut(curveId) { ArrayDeque() }
        stack.addLast(snapshot)
        while (stack.size > maxUndoDepth) stack.removeFirst()
    }

    init {
        recalculate()
        recomputeTgaExtractions()
        recomputeIsoAnalysis()
    }

    fun initialize(context: Context) {
        if (storage != null) return
        val loadedStorage = KissingerStorage.fromContext(context)
        storage = loadedStorage
        val saved = loadedStorage.load()
        if (saved != null) {
            val loadedCurves = saved.tgaCurves?.takeIf { it.isNotEmpty() } ?: TgaMathEngine.defaultCurves()
            val activeId = saved.activeTgaCurveId?.takeIf { id -> loadedCurves.any { it.id == id } }
                ?: loadedCurves.first().id
            val tab = ThermalKineticsTab.entries.firstOrNull { it.name == saved.activeTab } ?: ThermalKineticsTab.KISSINGER
            val tUnit = TgaTempUnit.entries.firstOrNull { it.name == saved.tgaTempUnit } ?: TgaTempUnit.CELSIUS
            val yMode = TgaYMode.entries.firstOrNull { it.name == saved.tgaYMode } ?: TgaYMode.WEIGHT_PCT
            val cal = saved.tgaCalibration ?: TgaSampleGenerator.sampleCalibration(tUnit)
            val focusMethod = IsoMethod.entries.firstOrNull { it.name == saved.isoFocusMethod } ?: IsoMethod.STARINK
            val chartMode = IsoChartMode.entries.firstOrNull { it.name == saved.isoChartMode } ?: IsoChartMode.EA_PROFILE
            val resolvedMatrix = saved.extractedIsoMatrix ?: IsoconversionalThermalEngine.sampleSingleStepPolymer()
            val resolvedSourceLabel = saved.isoSourceLabel ?: if (saved.extractedIsoMatrix != null) {
                "Saved T(α, β) Matrix (${resolvedMatrix.rows.size} rates)"
            } else {
                "Built-in Sample · Single-Step Polymer"
            }
            _uiState.update {
                it.copy(
                    activeTab = tab,
                    betaUnit = saved.betaUnit,
                    tempUnit = saved.tempUnit,
                    runs = saved.runs ?: KissingerMathEngine.defaultSampleRuns(),
                    tgaCurves = loadedCurves,
                    activeTgaCurveId = activeId,
                    tgaCalibration = cal,
                    tgaTempUnit = tUnit,
                    tgaYMode = yMode,
                    tgaTMinText = saved.tgaTMinText ?: TgaMathEngine.formatCompact(cal.tMin, 0),
                    tgaTMaxText = saved.tgaTMaxText ?: TgaMathEngine.formatCompact(cal.tMax, 0),
                    tgaYMinText = saved.tgaYMinText ?: TgaMathEngine.formatCompact(cal.yMin, 0),
                    tgaYMaxText = saved.tgaYMaxText ?: TgaMathEngine.formatCompact(cal.yMaxVal, 0),
                    tgaUseGlobalBaseline = saved.tgaUseGlobalBaseline ?: false,
                    tgaGlobalW0Text = saved.tgaGlobalW0Text ?: "100",
                    tgaGlobalWInfText = saved.tgaGlobalWInfText ?: "12.4",
                    extractedIsoMatrix = resolvedMatrix,
                    isoFocusMethod = focusMethod,
                    isoChartMode = chartMode,
                    isoSourceLabel = resolvedSourceLabel,
                    isoLifetimeAlpha = saved.isoLifetimeAlpha ?: 0.10,
                    isoServiceTempText = saved.isoServiceTempText ?: "120"
                )
            }
            recalculate()
            recomputeTgaExtractions()
            recomputeIsoAnalysis()
        }
    }

    fun selectTab(tab: ThermalKineticsTab) {
        _uiState.update { it.copy(activeTab = tab) }
        persist()
    }

    fun notifyMessage(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // ---- Tab 1 Actions (preserved intact) ----
    fun setBetaUnit(unit: HeatingRateUnit) {
        val current = _uiState.value
        if (current.betaUnit == unit) return
        val converted = current.runs.map { row ->
            val v = KissingerMathEngine.parseDouble(row.betaText)
            if (v != null) {
                val target = unit.fromKelvinPerSecond(current.betaUnit.toKelvinPerSecond(v))
                row.copy(betaText = String.format(Locale.US, "%.4g", target))
            } else row
        }
        _uiState.update { it.copy(betaUnit = unit, runs = converted) }
        persist()
        recalculate()
    }

    fun setTempUnit(unit: ArrheniusTempUnit) {
        val current = _uiState.value
        if (current.tempUnit == unit) return
        val converted = current.runs.map { row ->
            val v = KissingerMathEngine.parseDouble(row.peakTempText)
            if (v != null) {
                val target = unit.fromKelvin(current.tempUnit.toKelvin(v))
                val formatted = if (abs(target - round(target)) < 0.01) {
                    round(target).toInt().toString()
                } else {
                    String.format(Locale.US, "%.2f", target)
                }
                row.copy(peakTempText = formatted)
            } else row
        }
        _uiState.update { it.copy(tempUnit = unit, runs = converted) }
        persist()
        recalculate()
    }

    fun updateRunBeta(id: String, text: String) {
        _uiState.update { s ->
            s.copy(runs = s.runs.map { if (it.id == id) it.copy(betaText = text) else it })
        }
        persist()
        recalculate()
    }

    fun updateRunPeakTemp(id: String, text: String) {
        _uiState.update { s ->
            s.copy(runs = s.runs.map { if (it.id == id) it.copy(peakTempText = text) else it })
        }
        persist()
        recalculate()
    }

    fun addRun() {
        _uiState.update { s ->
            s.copy(runs = s.runs + KissingerRunRow("kr_${UUID.randomUUID()}", "", ""))
        }
        persist()
        recalculate()
    }

    fun removeRun(id: String) {
        _uiState.update { s ->
            if (s.runs.size <= 2) return@update s
            s.copy(runs = s.runs.filterNot { it.id == id })
        }
        persist()
        recalculate()
    }

    fun loadSample() {
        val base = KissingerMathEngine.defaultSampleRuns()
        val adjusted = base.map { row ->
            val beta = row.betaText.toDoubleOrNull() ?: return@map row
            val tpC = row.peakTempText.toDoubleOrNull() ?: return@map row
            val bText = if (_uiState.value.betaUnit == HeatingRateUnit.K_PER_S) {
                String.format(Locale.US, "%.4g", beta / 60.0)
            } else row.betaText
            val tText = if (_uiState.value.tempUnit == ArrheniusTempUnit.KELVIN) {
                String.format(Locale.US, "%.2f", tpC + 273.15)
            } else row.peakTempText
            row.copy(betaText = bText, peakTempText = tText)
        }
        _uiState.update { it.copy(runs = adjusted) }
        persist()
        recalculate()
    }

    fun resetRuns() {
        _uiState.update {
            it.copy(
                runs = listOf(
                    KissingerRunRow("r1", "", ""),
                    KissingerRunRow("r2", "", ""),
                    KissingerRunRow("r3", "", ""),
                    KissingerRunRow("r4", "", "")
                )
            )
        }
        persist()
        recalculate()
    }

    fun buildArrheniusPayload(): KissingerToArrheniusPayload? {
        val reg = _uiState.value.regression ?: return null
        return KissingerToArrheniusPayload(
            eaKjPerMol = reg.eaKjPerMol,
            preExpFactorA = reg.preExpFactorAPerSec,
            refPeakTempK = reg.meanPeakTempK
        )
    }

    // ---- Tab 2 Actions: TGA Digitizer ----
    fun loadSampleTgaSetup(autoTrace: Boolean) {
        val unit = _uiState.value.tgaTempUnit
        val cal = TgaSampleGenerator.sampleCalibration(unit)
        val curves = if (autoTrace) {
            TgaSampleGenerator.generateSampleCurves(unit)
        } else {
            TgaMathEngine.defaultCurves()
        }
        _uiState.update {
            it.copy(
                tgaCalibration = cal,
                tgaCurves = curves,
                activeTgaCurveId = curves.first().id,
                tgaYMode = TgaYMode.WEIGHT_PCT,
                tgaTMinText = TgaMathEngine.formatCompact(cal.tMin, 0),
                tgaTMaxText = TgaMathEngine.formatCompact(cal.tMax, 0),
                tgaYMinText = TgaMathEngine.formatCompact(cal.yMin, 0),
                tgaYMaxText = TgaMathEngine.formatCompact(cal.yMaxVal, 0),
                tgaToolMode = if (autoTrace) TgaToolMode.ADJUST else TgaToolMode.TRACE,
                statusMessage = if (autoTrace) "Auto-traced 4 sample TGA curves" else "Loaded sample TGA plot — tap curves to trace or use Actions → Auto-Trace"
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun selectTgaCurve(id: String) {
        _uiState.update { it.copy(activeTgaCurveId = id) }
        persist()
    }

    fun addTgaCurve(betaText: String) {
        val current = _uiState.value.tgaCurves
        val color = TgaMathEngine.DEFAULT_COLORS[current.size % TgaMathEngine.DEFAULT_COLORS.size]
        val newCurve = TgaCurve("beta_${UUID.randomUUID().toString().take(6)}", betaText, color)
        _uiState.update {
            it.copy(
                tgaCurves = it.tgaCurves + newCurve,
                activeTgaCurveId = newCurve.id,
                statusMessage = "Added β = $betaText °C/min"
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun renameTgaCurve(id: String, newBetaText: String) {
        _uiState.update { s ->
            s.copy(tgaCurves = s.tgaCurves.map { if (it.id == id) it.copy(betaText = newBetaText) else it })
        }
        recomputeTgaExtractions()
        persist()
    }

    fun deleteTgaCurve(id: String) {
        val current = _uiState.value.tgaCurves
        if (current.size <= 1) return
        val remaining = current.filterNot { it.id == id }
        val nextActive = if (_uiState.value.activeTgaCurveId == id) remaining.first().id else _uiState.value.activeTgaCurveId
        _uiState.update { it.copy(tgaCurves = remaining, activeTgaCurveId = nextActive) }
        recomputeTgaExtractions()
        persist()
    }

    fun setTgaTempUnit(unit: TgaTempUnit) {
        val cur = _uiState.value
        if (cur.tgaTempUnit == unit) return
        val nextCal = TgaMathEngine.convertCalibrationTempUnit(cur.tgaCalibration, cur.tgaTempUnit, unit)
        _uiState.update {
            it.copy(
                tgaTempUnit = unit,
                tgaCalibration = nextCal,
                tgaTMinText = TgaMathEngine.formatCompact(nextCal.tMin, 0),
                tgaTMaxText = TgaMathEngine.formatCompact(nextCal.tMax, 0)
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun setTgaYMode(mode: TgaYMode) {
        _uiState.update { it.copy(tgaYMode = mode) }
        recomputeTgaExtractions()
        persist()
    }

    fun setTgaToolMode(mode: TgaToolMode) {
        _uiState.update { it.copy(tgaToolMode = mode) }
    }

    fun updateTgaCorner(corner: TgaCalCorner, pt: TgaNormPoint) {
        _uiState.update { s ->
            val cal = s.tgaCalibration
            val nextCal = when (corner) {
                TgaCalCorner.ORIGIN -> cal.copy(origin = pt)
                TgaCalCorner.X_MAX -> cal.copy(xMax = pt)
                TgaCalCorner.Y_MAX -> cal.copy(yMax = pt)
            }
            s.copy(tgaCalibration = nextCal)
        }
        recomputeTgaExtractions()
        persist()
    }

    fun updateTgaAxisBounds(
        tMin: String? = null,
        tMax: String? = null,
        yMin: String? = null,
        yMax: String? = null
    ) {
        _uiState.update { s ->
            val nextTMinStr = tMin ?: s.tgaTMinText
            val nextTMaxStr = tMax ?: s.tgaTMaxText
            val nextYMinStr = yMin ?: s.tgaYMinText
            val nextYMaxStr = yMax ?: s.tgaYMaxText
            val cal = s.tgaCalibration.copy(
                tMin = KissingerMathEngine.parseDouble(nextTMinStr) ?: s.tgaCalibration.tMin,
                tMax = KissingerMathEngine.parseDouble(nextTMaxStr) ?: s.tgaCalibration.tMax,
                yMin = KissingerMathEngine.parseDouble(nextYMinStr) ?: s.tgaCalibration.yMin,
                yMaxVal = KissingerMathEngine.parseDouble(nextYMaxStr) ?: s.tgaCalibration.yMaxVal
            )
            s.copy(
                tgaTMinText = nextTMinStr,
                tgaTMaxText = nextTMaxStr,
                tgaYMinText = nextYMinStr,
                tgaYMaxText = nextYMaxStr,
                tgaCalibration = cal
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun beginTgaNodeEditUndoSnapshot() {
        val activeId = _uiState.value.activeTgaCurveId
        val activeCurve = _uiState.value.tgaCurves.firstOrNull { it.id == activeId } ?: return
        pushTgaUndoSnapshot(activeId, activeCurve.points)
    }

    fun replaceActiveTgaCurveWithStroke(rawPoints: List<TgaNormPoint>) {
        val s = _uiState.value
        val activeId = s.activeTgaCurveId
        val activeCurve = s.tgaCurves.firstOrNull { it.id == activeId } ?: return
        val simplified = TgaKineticsSplineEngine.simplifyAndResampleTrace(
            rawPoints = rawPoints,
            calibration = s.tgaCalibration,
            targetMinNodes = 12,
            targetMaxNodes = 24
        )
        if (simplified.size < 2) {
            notifyMessage("Trace along the β = ${activeCurve.betaText} °C/min curve inside the calibrated axes")
            return
        }
        pushTgaUndoSnapshot(activeId, activeCurve.points)
        val newNodes = simplified.mapIndexed { idx, pt ->
            TgaTracePoint("tp_${idx}_${UUID.randomUUID().toString().take(6)}", pt.x, pt.y)
        }
        _uiState.update { cur ->
            cur.copy(
                tgaCurves = cur.tgaCurves.map { c ->
                    if (c.id == activeId) c.copy(points = newNodes) else c
                },
                statusMessage = "Traced ${newNodes.size} smooth nodes for β = ${activeCurve.betaText} °C/min"
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun insertTgaTracePointOnCurve(tapNorm: TgaNormPoint): Boolean {
        val s = _uiState.value
        val activeId = s.activeTgaCurveId
        val activeCurve = s.tgaCurves.firstOrNull { it.id == activeId } ?: return false
        val nodeNorms = activeCurve.points.map { TgaNormPoint(it.nx, it.ny) }
        val insertPt = TgaKineticsSplineEngine.findCurveInsertionPoint(tapNorm, nodeNorms) ?: return false
        pushTgaUndoSnapshot(activeId, activeCurve.points)
        val created = TgaTracePoint("tp_${UUID.randomUUID().toString().take(8)}", insertPt.x, insertPt.y)
        val updatedPoints = (activeCurve.points + created).sortedBy { it.nx }
        _uiState.update { cur ->
            cur.copy(
                tgaCurves = cur.tgaCurves.map { c ->
                    if (c.id == activeId) c.copy(points = updatedPoints) else c
                }
            )
        }
        recomputeTgaExtractions()
        persist()
        return true
    }

    fun addTgaTracePoint(pt: TgaNormPoint) {
        val activeId = _uiState.value.activeTgaCurveId
        val activeCurve = _uiState.value.tgaCurves.firstOrNull { it.id == activeId } ?: return
        pushTgaUndoSnapshot(activeId, activeCurve.points)
        val node = TgaTracePoint("tp_${UUID.randomUUID().toString().take(8)}", pt.x, pt.y)
        _uiState.update { s ->
            s.copy(
                tgaCurves = s.tgaCurves.map { c ->
                    if (c.id == activeId) c.copy(points = c.points + node) else c
                }
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun moveTgaTracePoint(pointId: String, pt: TgaNormPoint, persistChanges: Boolean = false) {
        val activeId = _uiState.value.activeTgaCurveId
        _uiState.update { s ->
            s.copy(
                tgaCurves = s.tgaCurves.map { c ->
                    if (c.id != activeId) c
                    else c.copy(points = c.points.map { if (it.id == pointId) it.copy(nx = pt.x, ny = pt.y) else it })
                }
            )
        }
        recomputeTgaExtractions()
        if (persistChanges) persist()
    }

    fun undoLastTgaPoint() {
        val activeId = _uiState.value.activeTgaCurveId
        val stack = tgaUndoStacks[activeId]
        if (stack != null && stack.isNotEmpty()) {
            val previous = stack.removeLast()
            _uiState.update { s ->
                s.copy(
                    tgaCurves = s.tgaCurves.map { c ->
                        if (c.id == activeId) c.copy(points = previous) else c
                    }
                )
            }
        } else {
            _uiState.update { s ->
                s.copy(
                    tgaCurves = s.tgaCurves.map { c ->
                        if (c.id == activeId && c.points.isNotEmpty()) c.copy(points = c.points.dropLast(1)) else c
                    }
                )
            }
        }
        recomputeTgaExtractions()
        persist()
    }

    fun clearActiveTgaCurve() {
        val activeId = _uiState.value.activeTgaCurveId
        _uiState.value.tgaCurves.firstOrNull { it.id == activeId }?.let { cur ->
            if (cur.points.isNotEmpty()) pushTgaUndoSnapshot(activeId, cur.points)
        }
        _uiState.update { s ->
            s.copy(
                tgaCurves = s.tgaCurves.map { c ->
                    if (c.id == activeId) c.copy(points = emptyList()) else c
                },
                statusMessage = "Cleared active curve"
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun clearAllTgaCurves() {
        _uiState.update { s ->
            s.copy(
                tgaCurves = s.tgaCurves.map { it.copy(points = emptyList()) },
                statusMessage = "Cleared all traced curves"
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun resetTgaCalibration() {
        val cal = TgaSampleGenerator.sampleCalibration(_uiState.value.tgaTempUnit)
        _uiState.update {
            it.copy(
                tgaCalibration = cal,
                tgaTMinText = TgaMathEngine.formatCompact(cal.tMin, 0),
                tgaTMaxText = TgaMathEngine.formatCompact(cal.tMax, 0),
                tgaYMinText = TgaMathEngine.formatCompact(cal.yMin, 0),
                tgaYMaxText = TgaMathEngine.formatCompact(cal.yMaxVal, 0),
                statusMessage = "Reset calibration crosshairs"
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun importTgaCsvToActiveCurve(csv: String) {
        val pairs = TgaMathEngine.parseTgaCsv(csv)
        if (pairs.size < 2) {
            notifyMessage("Need at least 2 numeric Temp, Weight pairs")
            return
        }
        val cal = _uiState.value.tgaCalibration
        val activeId = _uiState.value.activeTgaCurveId
        val tracePoints = pairs.mapNotNull { (t, w) ->
            cal.dataToNorm(t, w)?.let { n ->
                TgaTracePoint("csv_${UUID.randomUUID().toString().take(8)}", n.x, n.y)
            }
        }
        if (tracePoints.isEmpty()) {
            notifyMessage("Failed to project CSV onto axis calibration")
            return
        }
        _uiState.update { s ->
            s.copy(
                tgaCurves = s.tgaCurves.map { c ->
                    if (c.id == activeId) c.copy(points = tracePoints) else c
                },
                statusMessage = "Imported ${tracePoints.size} points onto active curve"
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun setTgaUseGlobalBaseline(enabled: Boolean) {
        _uiState.update { it.copy(tgaUseGlobalBaseline = enabled) }
        recomputeTgaExtractions()
        persist()
    }

    fun updateTgaGlobalBaseline(w0: String? = null, wInf: String? = null) {
        _uiState.update { s ->
            s.copy(
                tgaGlobalW0Text = w0 ?: s.tgaGlobalW0Text,
                tgaGlobalWInfText = wInf ?: s.tgaGlobalWInfText
            )
        }
        recomputeTgaExtractions()
        persist()
    }

    fun analyzeInOfwKasTab() {
        val s = _uiState.value
        val matrix = TgaMathEngine.buildIsoMatrix(s.extractedTgaCurves, s.tgaTempUnit)
        if (matrix.rows.size < 2) {
            notifyMessage("Trace at least 2 TGA curves before sending to OFW & KAS")
            return
        }
        _uiState.update {
            it.copy(
                extractedIsoMatrix = matrix,
                isoSourceLabel = "Synced from TGA Digitizer (${matrix.rows.size} rates)",
                activeTab = ThermalKineticsTab.OFW_KAS,
                statusMessage = "Extracted ${matrix.rows.size} curves into OFW & KAS"
            )
        }
        recomputeIsoAnalysis()
        persist()
    }

    // ---- Tab 3 Actions: OFW, KAS & Starink Isoconversional Analysis ----
    fun loadIsoSampleSingleStep() {
        _uiState.update {
            it.copy(
                extractedIsoMatrix = IsoconversionalThermalEngine.sampleSingleStepPolymer(),
                isoSourceLabel = "Built-in Sample · Single-Step Polymer (Ea ≈ 168 kJ/mol)",
                statusMessage = "Loaded single-step polymer sample (4 heating rates)"
            )
        }
        recomputeIsoAnalysis()
        persist()
    }

    fun loadIsoSampleMultiStep() {
        _uiState.update {
            it.copy(
                extractedIsoMatrix = IsoconversionalThermalEngine.sampleMultiStepComposite(),
                isoSourceLabel = "Built-in Sample · Multi-Step Composite (95 → 185 kJ/mol)",
                statusMessage = "Loaded multi-step composite sample (4 heating rates)"
            )
        }
        recomputeIsoAnalysis()
        persist()
    }

    fun importIsoMatrixCsv(csv: String) {
        val parsed = IsoconversionalThermalEngine.parseIsoMatrixCsv(csv, _uiState.value.tgaTempUnit)
        if (parsed == null || parsed.rows.size < 2) {
            notifyMessage("Need α rows and at least 2 heating rate columns")
            return
        }
        _uiState.update {
            it.copy(
                extractedIsoMatrix = parsed,
                isoSourceLabel = "Imported CSV Matrix (${parsed.rows.size} rates × ${parsed.alphas.size} α)",
                statusMessage = "Imported ${parsed.alphas.size} conversion slices"
            )
        }
        recomputeIsoAnalysis()
        persist()
    }

    fun updateIsoMatrixCellTempC(betaCPerMin: Double, alpha: Double, tempCText: String) {
        val tempC = KissingerMathEngine.parseDouble(tempCText) ?: return
        if (!tempC.isFinite() || tempC <= -273.15) return
        val tempK = tempC + 273.15
        val currentMatrix = _uiState.value.extractedIsoMatrix ?: return
        val updatedRows = currentMatrix.rows.map { row ->
            if (abs(row.betaCPerMin - betaCPerMin) < 1e-6) {
                val nextMap = row.tempsAtAlphaK.toMutableMap()
                nextMap[alpha] = tempK
                row.copy(tempsAtAlphaK = nextMap)
            } else {
                row
            }
        }
        _uiState.update {
            it.copy(
                extractedIsoMatrix = currentMatrix.copy(rows = updatedRows),
                isoSourceLabel = "Edited T(α, β) Matrix (${updatedRows.size} rates)"
            )
        }
        recomputeIsoAnalysis()
        persist()
    }

    fun selectIsoFocusMethod(method: IsoMethod) {
        _uiState.update { it.copy(isoFocusMethod = method) }
        recomputeIsoAnalysis()
        persist()
    }

    fun selectIsoChartMode(mode: IsoChartMode) {
        _uiState.update { it.copy(isoChartMode = mode) }
        persist()
    }

    fun selectIsoLifetimeAlpha(alpha: Double) {
        _uiState.update { it.copy(isoLifetimeAlpha = alpha) }
        recomputeIsoAnalysis()
        persist()
    }

    fun updateIsoServiceTemp(text: String) {
        _uiState.update { it.copy(isoServiceTempText = text) }
        recomputeIsoAnalysis()
        persist()
    }

    fun buildIsoArrheniusPayload(): KissingerToArrheniusPayload? {
        val s = _uiState.value
        val summary = s.isoAnalysis.summaries[s.isoFocusMethod] ?: return null
        val refTempK = s.isoAnalysis.medianT50K ?: s.regression?.meanPeakTempK ?: 600.0
        return KissingerToArrheniusPayload(
            eaKjPerMol = summary.meanEaKj,
            preExpFactorA = s.regression?.preExpFactorAPerSec,
            refPeakTempK = refTempK
        )
    }

    fun sendDtgPeaksToKissinger() {
        val s = _uiState.value
        val peaks = s.extractedTgaCurves.filter { it.dtgPeakTemp != null }.sortedBy { it.betaValue }
        if (peaks.size < 2) {
            notifyMessage("Need at least 2 curves with valid DTG peaks")
            return
        }
        val newRuns = peaks.map { ex ->
            val betaVal = s.betaUnit.fromKelvinPerSecond(HeatingRateUnit.C_PER_MIN.toKelvinPerSecond(ex.betaValue))
            val tpK = s.tgaTempUnit.toKelvin(ex.dtgPeakTemp!!)
            val tpDisplay = s.tempUnit.fromKelvin(tpK)
            KissingerRunRow(
                id = "dtg_${UUID.randomUUID().toString().take(8)}",
                betaText = String.format(Locale.US, "%.4g", betaVal),
                peakTempText = String.format(Locale.US, "%.2f", tpDisplay)
            )
        }
        _uiState.update {
            it.copy(
                runs = newRuns,
                activeTab = ThermalKineticsTab.KISSINGER,
                statusMessage = "Sent ${newRuns.size} DTG peaks (β, Tp) to Kissinger"
            )
        }
        recalculate()
        persist()
    }

    private fun recomputeTgaExtractions() {
        val s = _uiState.value
        val gW0 = if (s.tgaUseGlobalBaseline) KissingerMathEngine.parseDouble(s.tgaGlobalW0Text) else null
        val gWInf = if (s.tgaUseGlobalBaseline) KissingerMathEngine.parseDouble(s.tgaGlobalWInfText) else null
        val extracted = s.tgaCurves.mapNotNull { curve ->
            TgaMathEngine.extractCurve(curve, s.tgaCalibration, s.tgaYMode, gW0, gWInf)
        }
        val matrix = TgaMathEngine.buildIsoMatrix(extracted, s.tgaTempUnit)
        _uiState.update {
            it.copy(
                extractedTgaCurves = extracted,
                extractedIsoMatrix = if (matrix.rows.size >= 2) matrix else it.extractedIsoMatrix
            )
        }
        if (matrix.rows.size >= 2) {
            recomputeIsoAnalysis()
        }
    }

    private fun recomputeIsoAnalysis() {
        val s = _uiState.value
        val analysis = IsoconversionalThermalEngine.computeAnalysis(s.extractedIsoMatrix)
        val serviceTempC = KissingerMathEngine.parseDouble(s.isoServiceTempText)
        val lifetime = if (serviceTempC != null && serviceTempC > -273.15) {
            IsoconversionalThermalEngine.computeLifetime(
                matrix = s.extractedIsoMatrix,
                analysis = analysis,
                method = s.isoFocusMethod,
                alphaFail = s.isoLifetimeAlpha,
                serviceTempC = serviceTempC
            )
        } else null
        _uiState.update {
            it.copy(
                isoAnalysis = analysis,
                isoLifetimeResult = lifetime
            )
        }
    }

    private fun recalculate() {
        val s = _uiState.value
        val result = KissingerMathEngine.computeKissingerRegression(
            runs = s.runs,
            betaUnit = s.betaUnit,
            tempUnit = s.tempUnit
        )
        _uiState.update { current ->
            result.fold(
                onSuccess = { current.copy(regression = it, errorMessage = null) },
                onFailure = { current.copy(regression = null, errorMessage = it.message) }
            )
        }
    }

    private fun persist() {
        val s = _uiState.value
        storage?.save(
            PersistedKissingerDataset(
                betaUnit = s.betaUnit,
                tempUnit = s.tempUnit,
                runs = s.runs,
                activeTab = s.activeTab.name,
                tgaCurves = s.tgaCurves,
                activeTgaCurveId = s.activeTgaCurveId,
                tgaCalibration = s.tgaCalibration,
                tgaTempUnit = s.tgaTempUnit.name,
                tgaYMode = s.tgaYMode.name,
                tgaTMinText = s.tgaTMinText,
                tgaTMaxText = s.tgaTMaxText,
                tgaYMinText = s.tgaYMinText,
                tgaYMaxText = s.tgaYMaxText,
                tgaUseGlobalBaseline = s.tgaUseGlobalBaseline,
                tgaGlobalW0Text = s.tgaGlobalW0Text,
                tgaGlobalWInfText = s.tgaGlobalWInfText,
                extractedIsoMatrix = s.extractedIsoMatrix,
                isoFocusMethod = s.isoFocusMethod.name,
                isoChartMode = s.isoChartMode.name,
                isoSourceLabel = s.isoSourceLabel,
                isoLifetimeAlpha = s.isoLifetimeAlpha,
                isoServiceTempText = s.isoServiceTempText
            )
        )
    }
}
