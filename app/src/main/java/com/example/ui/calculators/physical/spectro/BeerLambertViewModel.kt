package com.example.ui.calculators.physical.spectro

import android.content.Context
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class BeerLambertUiState(
    val solveTarget: BeerLambertSolveTarget = BeerLambertSolveTarget.CONCENTRATION,
    val customPresets: List<ChromophorePreset> = emptyList(),
    val selectedPresetId: String? = "nadh",
    val selectedPresetName: String = "NADH",
    val wavelengthText: String = "340 nm",

    // Inputs
    val absorbanceText: String = "0.622",
    val transmittancePctText: String = "23.88",
    val blankAbsorbanceText: String = "0.000",
    val lastOpticalSource: OpticalInputSource = OpticalInputSource.ABSORBANCE,
    val epsilonText: String = "6220", // M^-1 * cm^-1
    val pathLengthCmText: String = "1.0", // cm
    val concentrationText: String = "1.0e-4", // M
    val dilutionFactorText: String = "1.0",
    val molecularWeightText: String = "663.43",

    // Computed optical values
    val rawAbsorbance: Double? = null,
    val blankAbsorbance: Double = 0.0,
    val correctedAbsorbance: Double? = null,
    val calculatedTransmittancePct: Double? = null,
    val transmittanceError: String? = null,

    // Solved & converted results (cuvette & stock)
    val solvedValue: Double? = null,
    val dilutionFactor: Double = 1.0,
    val concentrationMolar: Double? = null,
    val concentrationMillimolar: Double? = null,
    val concentrationMicromolar: Double? = null,
    val concentrationPpm: Double? = null,
    val stockConcentrationMolar: Double? = null,
    val stockConcentrationMillimolar: Double? = null,
    val stockConcentrationMicromolar: Double? = null,
    val stockConcentrationPpm: Double? = null,

    // Quality check
    val linearRangeStatus: String = "",
    val linearRangeColorHex: Long = 0xFF2E7D32,
    val explanation: String = "",

    // Optional Standard Curve (Linear Fit)
    val isCalibrationExpanded: Boolean = false,
    val calibrationXUnit: String = "µM",
    val calibrationPoints: List<CalibrationPoint> = defaultCalibrationPoints(),
    val linearFitResult: LinearFitResult? = null
) {
    val allPresets: List<ChromophorePreset>
        get() = BUILT_IN_CHROMOPHORES + customPresets

    // Convenience alias kept for any callers referencing calculatedAbsorbance
    val calculatedAbsorbance: Double?
        get() = correctedAbsorbance
}

private fun defaultCalibrationPoints(): List<CalibrationPoint> = listOf(
    CalibrationPoint(concentrationText = "", absorbanceText = ""),
    CalibrationPoint(concentrationText = "", absorbanceText = ""),
    CalibrationPoint(concentrationText = "", absorbanceText = "")
)

class BeerLambertViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(BeerLambertUiState())
    val uiState: StateFlow<BeerLambertUiState> = _uiState.asStateFlow()

    private var presetsLoaded = false

    init {
        recalculate()
    }

    fun loadCustomPresetsIfNeeded(context: Context) {
        if (presetsLoaded) return
        presetsLoaded = true
        val saved = BeerLambertPresetStore.load(context)
        if (saved.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(customPresets = saved)
        }
    }

    fun setSolveTarget(target: BeerLambertSolveTarget) {
        _uiState.value = _uiState.value.copy(solveTarget = target)
        recalculate()
    }

    fun selectPreset(preset: ChromophorePreset) {
        val current = _uiState.value
        _uiState.value = current.copy(
            selectedPresetId = preset.id,
            selectedPresetName = preset.name,
            wavelengthText = preset.wavelength,
            epsilonText = BeerLambertMath.formatCompact(preset.epsilon, 2),
            pathLengthCmText = if (current.solveTarget == BeerLambertSolveTarget.PATH_LENGTH) {
                current.pathLengthCmText
            } else {
                BeerLambertMath.formatCompact(preset.defaultPathLengthCm, 3)
            },
            molecularWeightText = preset.molecularWeightGPerMol?.let {
                BeerLambertMath.formatCompact(it, 2)
            } ?: current.molecularWeightText
        )
        recalculate()
    }

    fun saveCustomPreset(
        context: Context,
        name: String,
        wavelength: String,
        epsilon: Double,
        defaultPathLengthCm: Double,
        molecularWeight: Double?
    ): ChromophorePreset {
        val trimmedName = name.trim()
        val formattedWavelength = wavelength.trim().let { wl ->
            when {
                wl.isEmpty() -> "Custom"
                wl.endsWith("nm", ignoreCase = true) -> wl
                else -> "$wl nm"
            }
        }
        val preset = ChromophorePreset(
            id = "custom_${UUID.randomUUID()}",
            name = trimmedName,
            wavelength = formattedWavelength,
            epsilon = epsilon,
            notes = "Custom user preset",
            defaultPathLengthCm = defaultPathLengthCm.coerceAtLeast(0.001),
            molecularWeightGPerMol = molecularWeight?.takeIf { it > 0.0 },
            isCustom = true
        )
        val updated = _uiState.value.customPresets + preset
        BeerLambertPresetStore.save(context, updated)
        _uiState.value = _uiState.value.copy(
            customPresets = updated,
            selectedPresetId = preset.id,
            selectedPresetName = preset.name,
            wavelengthText = preset.wavelength,
            epsilonText = BeerLambertMath.formatCompact(preset.epsilon, 2),
            pathLengthCmText = BeerLambertMath.formatCompact(preset.defaultPathLengthCm, 3),
            molecularWeightText = preset.molecularWeightGPerMol?.let {
                BeerLambertMath.formatCompact(it, 2)
            } ?: _uiState.value.molecularWeightText
        )
        recalculate()
        return preset
    }

    fun deleteCustomPreset(context: Context, presetId: String) {
        val updated = _uiState.value.customPresets.filterNot { it.id == presetId }
        BeerLambertPresetStore.save(context, updated)
        val clearedSelection = _uiState.value.selectedPresetId == presetId
        _uiState.value = _uiState.value.copy(
            customPresets = updated,
            selectedPresetId = if (clearedSelection) null else _uiState.value.selectedPresetId,
            selectedPresetName = if (clearedSelection) "Custom" else _uiState.value.selectedPresetName
        )
    }

    fun onAbsorbanceChanged(text: String) {
        val a = BeerLambertMath.parseNumber(text)
        val syncedPct = when {
            text.isBlank() -> ""
            a != null && a.isFinite() && a >= 0.0 -> {
                String.format(Locale.US, "%.2f", BeerLambertMath.absorbanceToTransmittancePct(a))
            }
            else -> ""
        }
        _uiState.value = _uiState.value.copy(
            absorbanceText = text,
            transmittancePctText = syncedPct,
            transmittanceError = null,
            lastOpticalSource = OpticalInputSource.ABSORBANCE
        )
        recalculate()
    }

    fun onTransmittancePctChanged(text: String) {
        val pct = BeerLambertMath.parseNumber(text)
        val (syncedA, err) = when {
            text.isBlank() -> "" to null
            pct == null || !pct.isFinite() -> "" to "Enter a valid %T value"
            pct <= 0.0 || pct > 100.0 -> "" to "%T must be in (0, 100]"
            else -> {
                val a = BeerLambertMath.transmittancePctToAbsorbance(pct)
                (if (a != null) String.format(Locale.US, "%.4f", a) else "") to null
            }
        }
        _uiState.value = _uiState.value.copy(
            transmittancePctText = text,
            absorbanceText = syncedA,
            transmittanceError = err,
            lastOpticalSource = OpticalInputSource.TRANSMITTANCE
        )
        recalculate()
    }

    fun onBlankAbsorbanceChanged(text: String) {
        _uiState.value = _uiState.value.copy(blankAbsorbanceText = text)
        recalculate()
    }

    fun onEpsilonChanged(text: String) {
        _uiState.value = _uiState.value.copy(
            epsilonText = text,
            selectedPresetId = null
        )
        recalculate()
    }

    fun onPathLengthChanged(text: String) {
        _uiState.value = _uiState.value.copy(pathLengthCmText = text)
        recalculate()
    }

    fun onConcentrationChanged(text: String) {
        _uiState.value = _uiState.value.copy(concentrationText = text)
        recalculate()
    }

    fun onDilutionFactorChanged(text: String) {
        _uiState.value = _uiState.value.copy(dilutionFactorText = text)
        recalculate()
    }

    fun onMolecularWeightChanged(text: String) {
        _uiState.value = _uiState.value.copy(molecularWeightText = text)
        recalculate()
    }

    fun onWavelengthChanged(text: String) {
        _uiState.value = _uiState.value.copy(wavelengthText = text)
    }

    // --- Calibration Curve (Linear Fit) ---

    fun toggleCalibrationExpanded() {
        _uiState.value = _uiState.value.copy(
            isCalibrationExpanded = !_uiState.value.isCalibrationExpanded
        )
    }

    fun setCalibrationXUnit(unit: String) {
        _uiState.value = _uiState.value.copy(calibrationXUnit = unit)
    }

    fun addCalibrationPoint() {
        _uiState.value = _uiState.value.copy(
            calibrationPoints = _uiState.value.calibrationPoints + CalibrationPoint()
        )
    }

    fun removeCalibrationPoint(id: String) {
        val current = _uiState.value.calibrationPoints
        if (current.size <= 2) return
        _uiState.value = _uiState.value.copy(
            calibrationPoints = current.filterNot { it.id == id }
        )
        recalculateLinearFit()
    }

    fun updateCalibrationPoint(id: String, concentrationText: String? = null, absorbanceText: String? = null) {
        val updated = _uiState.value.calibrationPoints.map { pt ->
            if (pt.id == id) {
                pt.copy(
                    concentrationText = concentrationText ?: pt.concentrationText,
                    absorbanceText = absorbanceText ?: pt.absorbanceText
                )
            } else pt
        }
        _uiState.value = _uiState.value.copy(calibrationPoints = updated)
        recalculateLinearFit()
    }

    fun clearCalibrationCurve() {
        _uiState.value = _uiState.value.copy(
            calibrationPoints = defaultCalibrationPoints(),
            linearFitResult = null
        )
    }

    private fun recalculateLinearFit() {
        val state = _uiState.value
        val fit = BeerLambertMath.computeLinearFit(
            rawPoints = state.calibrationPoints,
            unknownAbsorbance = state.correctedAbsorbance
        )
        _uiState.value = state.copy(linearFitResult = fit)
    }

    private fun recalculate() {
        val state = _uiState.value
        val eps = BeerLambertMath.parseNumber(state.epsilonText)
        val b = BeerLambertMath.parseNumber(state.pathLengthCmText)
        val blankA = (BeerLambertMath.parseNumber(state.blankAbsorbanceText) ?: 0.0).coerceAtLeast(0.0)
        val dfRaw = BeerLambertMath.parseNumber(state.dilutionFactorText)
        val df = if (dfRaw != null && dfRaw.isFinite() && dfRaw > 0.0) dfRaw else 1.0
        val mw = BeerLambertMath.parseNumber(state.molecularWeightText)?.takeIf { it.isFinite() && it > 0.0 }

        when (state.solveTarget) {
            BeerLambertSolveTarget.ABSORBANCE -> {
                val c = BeerLambertMath.parseNumber(state.concentrationText)
                if (eps == null || b == null || c == null || eps < 0 || b <= 0 || c < 0) {
                    setIncompleteState("Enter valid ε, path length b (> 0), and cuvette concentration c.", blankA, df)
                    return
                }
                val aCorr = eps * b * c
                val aRaw = aCorr + blankA
                val pctT = BeerLambertMath.absorbanceToTransmittancePct(aRaw)
                val explain = buildString {
                    append("A_corr = ε · b · c = ")
                    append("${BeerLambertMath.formatCompact(eps, 2)} × ${BeerLambertMath.formatCompact(b, 3)} cm × ${String.format(Locale.US, "%.3e", c)} M")
                    append(" = ${String.format(Locale.US, "%.4f", aCorr)}")
                    if (blankA > 0.0) {
                        append("\nA_raw = A_corr + A_blank = ${String.format(Locale.US, "%.4f", aRaw)}")
                    }
                }
                updateResultState(
                    solved = aCorr,
                    aRaw = aRaw,
                    aBlank = blankA,
                    aCorr = aCorr,
                    transPct = pctT,
                    cM = c,
                    df = df,
                    mw = mw,
                    explanation = explain
                )
            }

            BeerLambertSolveTarget.CONCENTRATION -> {
                val aRaw = BeerLambertMath.parseNumber(state.absorbanceText)
                if (aRaw == null || eps == null || b == null || aRaw < 0 || eps <= 0 || b <= 0) {
                    setIncompleteState("Enter valid Absorbance (or %T), ε (> 0), and path length b (> 0).", blankA, df)
                    return
                }
                val aCorr = BeerLambertMath.blankCorrectAbsorbance(aRaw, blankA)
                val cCuvette = aCorr / (eps * b)
                val pctT = BeerLambertMath.absorbanceToTransmittancePct(aRaw)
                val explain = buildString {
                    if (blankA > 0.0) {
                        append("A_corr = max(0, ${String.format(Locale.US, "%.4f", aRaw)} − ${String.format(Locale.US, "%.4f", blankA)}) = ${String.format(Locale.US, "%.4f", aCorr)}\n")
                    }
                    append("c = A_corr / (ε · b) = ${String.format(Locale.US, "%.4f", aCorr)} / (${BeerLambertMath.formatCompact(eps, 2)} × ${BeerLambertMath.formatCompact(b, 3)} cm) = ${String.format(Locale.US, "%.4e", cCuvette)} M")
                    if (df != 1.0) {
                        append("\nc_stock = c × DF (${BeerLambertMath.formatCompact(df, 3)}) = ${String.format(Locale.US, "%.4e", cCuvette * df)} M")
                    }
                }
                updateResultState(
                    solved = cCuvette,
                    aRaw = aRaw,
                    aBlank = blankA,
                    aCorr = aCorr,
                    transPct = pctT,
                    cM = cCuvette,
                    df = df,
                    mw = mw,
                    explanation = explain
                )
            }

            BeerLambertSolveTarget.EPSILON -> {
                val aRaw = BeerLambertMath.parseNumber(state.absorbanceText)
                val c = BeerLambertMath.parseNumber(state.concentrationText)
                if (aRaw == null || b == null || c == null || aRaw < 0 || b <= 0 || c <= 0) {
                    setIncompleteState("Enter valid Absorbance, path length b (> 0), and concentration c (> 0).", blankA, df)
                    return
                }
                val aCorr = BeerLambertMath.blankCorrectAbsorbance(aRaw, blankA)
                val calcEps = aCorr / (b * c)
                val pctT = BeerLambertMath.absorbanceToTransmittancePct(aRaw)
                val explain = buildString {
                    if (blankA > 0.0) {
                        append("A_corr = max(0, ${String.format(Locale.US, "%.4f", aRaw)} − ${String.format(Locale.US, "%.4f", blankA)}) = ${String.format(Locale.US, "%.4f", aCorr)}\n")
                    }
                    append("ε = A_corr / (b · c) = ${String.format(Locale.US, "%.4f", aCorr)} / (${BeerLambertMath.formatCompact(b, 3)} cm × ${String.format(Locale.US, "%.3e", c)} M) = ${String.format(Locale.US, "%.2f", calcEps)} M⁻¹·cm⁻¹")
                }
                updateResultState(
                    solved = calcEps,
                    aRaw = aRaw,
                    aBlank = blankA,
                    aCorr = aCorr,
                    transPct = pctT,
                    cM = c,
                    df = df,
                    mw = mw,
                    explanation = explain
                )
            }

            BeerLambertSolveTarget.PATH_LENGTH -> {
                val aRaw = BeerLambertMath.parseNumber(state.absorbanceText)
                val c = BeerLambertMath.parseNumber(state.concentrationText)
                if (aRaw == null || eps == null || c == null || aRaw < 0 || eps <= 0 || c <= 0) {
                    setIncompleteState("Enter valid Absorbance, ε (> 0), and concentration c (> 0).", blankA, df)
                    return
                }
                val aCorr = BeerLambertMath.blankCorrectAbsorbance(aRaw, blankA)
                val calcB = aCorr / (eps * c)
                val pctT = BeerLambertMath.absorbanceToTransmittancePct(aRaw)
                val explain = buildString {
                    if (blankA > 0.0) {
                        append("A_corr = max(0, ${String.format(Locale.US, "%.4f", aRaw)} − ${String.format(Locale.US, "%.4f", blankA)}) = ${String.format(Locale.US, "%.4f", aCorr)}\n")
                    }
                    append("b = A_corr / (ε · c) = ${String.format(Locale.US, "%.4f", aCorr)} / (${BeerLambertMath.formatCompact(eps, 2)} × ${String.format(Locale.US, "%.3e", c)} M) = ${String.format(Locale.US, "%.4f", calcB)} cm (${String.format(Locale.US, "%.2f", calcB * 10.0)} mm)")
                }
                updateResultState(
                    solved = calcB,
                    aRaw = aRaw,
                    aBlank = blankA,
                    aCorr = aCorr,
                    transPct = pctT,
                    cM = c,
                    df = df,
                    mw = mw,
                    explanation = explain
                )
            }
        }
    }

    private fun updateResultState(
        solved: Double,
        aRaw: Double,
        aBlank: Double,
        aCorr: Double,
        transPct: Double,
        cM: Double?,
        df: Double,
        mw: Double?,
        explanation: String
    ) {
        val (qualityStatus, qualityColor) = BeerLambertMath.evaluateLinearity(aCorr)
        val stockM = cM?.times(df)
        val fit = BeerLambertMath.computeLinearFit(
            rawPoints = _uiState.value.calibrationPoints,
            unknownAbsorbance = aCorr
        )

        _uiState.value = _uiState.value.copy(
            solvedValue = solved,
            rawAbsorbance = aRaw,
            blankAbsorbance = aBlank,
            correctedAbsorbance = aCorr,
            calculatedTransmittancePct = transPct,
            dilutionFactor = df,
            concentrationMolar = cM,
            concentrationMillimolar = cM?.times(1_000.0),
            concentrationMicromolar = cM?.times(1_000_000.0),
            concentrationPpm = cM?.let { BeerLambertMath.molarToPpm(it, mw) },
            stockConcentrationMolar = stockM,
            stockConcentrationMillimolar = stockM?.times(1_000.0),
            stockConcentrationMicromolar = stockM?.times(1_000_000.0),
            stockConcentrationPpm = stockM?.let { BeerLambertMath.molarToPpm(it, mw) },
            linearRangeStatus = qualityStatus,
            linearRangeColorHex = qualityColor,
            explanation = explanation,
            linearFitResult = fit
        )
    }

    private fun setIncompleteState(msg: String, blankA: Double, df: Double) {
        _uiState.value = _uiState.value.copy(
            solvedValue = null,
            rawAbsorbance = null,
            blankAbsorbance = blankA,
            correctedAbsorbance = null,
            calculatedTransmittancePct = null,
            dilutionFactor = df,
            concentrationMolar = null,
            concentrationMillimolar = null,
            concentrationMicromolar = null,
            concentrationPpm = null,
            stockConcentrationMolar = null,
            stockConcentrationMillimolar = null,
            stockConcentrationMicromolar = null,
            stockConcentrationPpm = null,
            linearRangeStatus = "",
            explanation = msg,
            linearFitResult = BeerLambertMath.computeLinearFit(_uiState.value.calibrationPoints, null)
        )
    }

    fun buildLabSummaryReport(): String {
        val s = _uiState.value
        val lines = mutableListOf<String>()
        lines += "LabRAC — Beer-Lambert & Spectrophotometry Report"
        lines += "Mode: Solve ${s.solveTarget.label}"
        lines += "Analyte / Preset: ${s.selectedPresetName} (λ = ${s.wavelengthText.ifBlank { "—" }})"
        lines += "Optical: A_raw = ${s.rawAbsorbance?.let { String.format(Locale.US, "%.4f", it) } ?: "—"}, " +
            "%T = ${s.calculatedTransmittancePct?.let { String.format(Locale.US, "%.2f%%", it) } ?: "—"}"
        lines += "Blank Correction: A_blank = ${String.format(Locale.US, "%.4f", s.blankAbsorbance)}, " +
            "A_corr = ${s.correctedAbsorbance?.let { String.format(Locale.US, "%.4f", it) } ?: "—"}"
        lines += "Parameters: b = ${s.pathLengthCmText} cm, ε = ${s.epsilonText} M⁻¹·cm⁻¹, DF = ${BeerLambertMath.formatCompact(s.dilutionFactor, 3)}"
        val mw = BeerLambertMath.parseNumber(s.molecularWeightText)
        if (mw != null && mw > 0.0) {
            lines += "MW: ${BeerLambertMath.formatCompact(mw, 2)} g/mol"
        }

        if (s.solvedValue != null) {
            when (s.solveTarget) {
                BeerLambertSolveTarget.ABSORBANCE -> {
                    lines += "Result (A_corr): ${String.format(Locale.US, "%.4f", s.correctedAbsorbance ?: 0.0)}"
                }
                BeerLambertSolveTarget.CONCENTRATION -> {
                    val cuvettePpm = s.concentrationPpm?.let { ", ${BeerLambertMath.formatCompact(it, 3)} mg/L (ppm)" }.orEmpty()
                    lines += "Cuvette c: ${String.format(Locale.US, "%.4e M", s.concentrationMolar)} " +
                        "(${BeerLambertMath.formatCompact(s.concentrationMillimolar ?: 0.0, 4)} mM, " +
                        "${BeerLambertMath.formatCompact(s.concentrationMicromolar ?: 0.0, 2)} µM$cuvettePpm)"
                    if (s.dilutionFactor != 1.0) {
                        val stockPpm = s.stockConcentrationPpm?.let { ", ${BeerLambertMath.formatCompact(it, 3)} mg/L (ppm)" }.orEmpty()
                        lines += "Original Stock c (×DF): ${String.format(Locale.US, "%.4e M", s.stockConcentrationMolar)} " +
                            "(${BeerLambertMath.formatCompact(s.stockConcentrationMillimolar ?: 0.0, 4)} mM, " +
                            "${BeerLambertMath.formatCompact(s.stockConcentrationMicromolar ?: 0.0, 2)} µM$stockPpm)"
                    }
                }
                BeerLambertSolveTarget.EPSILON -> {
                    lines += "Result (ε): ${String.format(Locale.US, "%.2f", s.solvedValue)} M⁻¹·cm⁻¹"
                }
                BeerLambertSolveTarget.PATH_LENGTH -> {
                    lines += "Result (b): ${String.format(Locale.US, "%.4f cm (%.2f mm)", s.solvedValue, s.solvedValue * 10.0)}"
                }
            }
        }

        s.linearFitResult?.let { fit ->
            lines += "Calibration Curve (${fit.points.size} pts, X in ${s.calibrationXUnit}): " +
                "slope = ${BeerLambertMath.formatCompact(fit.slope, 4)}, " +
                "intercept = ${BeerLambertMath.formatCompact(fit.intercept, 4)}, " +
                "R² = ${String.format(Locale.US, "%.4f", fit.rSquared)}"
            fit.unknownConcentration?.let { unk ->
                lines += "Curve Unknown C (at A_corr): ${BeerLambertMath.formatCompact(unk, 4)} ${s.calibrationXUnit}"
            }
        }

        if (s.linearRangeStatus.isNotBlank()) {
            lines += "Linearity Note: ${s.linearRangeStatus}"
        }
        return lines.joinToString("\n")
    }

    fun resetInputs() {
        val keepCustom = _uiState.value.customPresets
        _uiState.value = BeerLambertUiState(customPresets = keepCustom)
        recalculate()
    }
}
