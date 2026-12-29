package com.example.ui.calculators.molarity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class MolarityViewModel : ViewModel() {
    val inputState = MutableStateFlow(MolarityInput())

    fun updateInput(updater: (MolarityInput) -> MolarityInput) {
        val prev = inputState.value
        val rawNext = updater(prev)
        inputState.value = normalizeInput(prev, rawNext)
    }

    fun updateField(field: MolarityField, rawValue: String) {
        val prev = inputState.value
        val updatedOrder = if (rawValue.isNotBlank()) {
            listOf(field) + prev.editOrder.filter { it != field }
        } else {
            prev.editOrder.filter { it != field }
        }
        val rawNext = when (field) {
            MolarityField.MASS -> prev.copy(mass = rawValue, editOrder = updatedOrder)
            MolarityField.MW -> prev.copy(mw = rawValue, editOrder = updatedOrder)
            MolarityField.VOLUME -> prev.copy(volume = rawValue, editOrder = updatedOrder)
            MolarityField.CONC -> prev.copy(conc = rawValue, editOrder = updatedOrder)
            MolarityField.MOLARITY -> prev.copy(molarity = rawValue, editOrder = updatedOrder)
        }
        inputState.value = pruneOverconstrainedInputs(rawNext)
    }

    private fun normalizeInput(prev: MolarityInput, next: MolarityInput): MolarityInput {
        val changedField = when {
            next.mass != prev.mass -> MolarityField.MASS to next.mass
            next.mw != prev.mw -> MolarityField.MW to next.mw
            next.volume != prev.volume -> MolarityField.VOLUME to next.volume
            next.conc != prev.conc -> MolarityField.CONC to next.conc
            next.molarity != prev.molarity -> MolarityField.MOLARITY to next.molarity
            else -> null
        }
        if (changedField != null) {
            val (field, value) = changedField
            val updatedOrder = if (value.isNotBlank()) {
                listOf(field) + next.editOrder.filter { it != field }
            } else {
                next.editOrder.filter { it != field }
            }
            return pruneOverconstrainedInputs(next.copy(editOrder = updatedOrder))
        }
        return pruneOverconstrainedInputs(next)
    }

    /**
     * Ensures at most 3 independent inputs are active at once, and at most 2 within
     * either coupled triangle ({MASS, VOLUME, CONC} or {CONC, MW, MOLARITY}), keeping
     * the most recently edited fields and clearing the oldest conflicting field so it
     * can be recalculated automatically.
     */
    private fun pruneOverconstrainedInputs(input: MolarityInput): MolarityInput {
        val mvcGroup = setOf(MolarityField.MASS, MolarityField.VOLUME, MolarityField.CONC)
        val cmmGroup = setOf(MolarityField.CONC, MolarityField.MW, MolarityField.MOLARITY)

        fun hasValue(field: MolarityField): Boolean = when (field) {
            MolarityField.MASS -> input.mass.isNotBlank()
            MolarityField.MW -> input.mw.isNotBlank()
            MolarityField.VOLUME -> input.volume.isNotBlank()
            MolarityField.CONC -> input.conc.isNotBlank()
            MolarityField.MOLARITY -> input.molarity.isNotBlank()
        }

        val orderedNonEmpty = (input.editOrder + MolarityField.entries)
            .distinct()
            .filter { hasValue(it) }

        val kept = mutableSetOf<MolarityField>()
        for (field in orderedNonEmpty) {
            val candidate = kept + field
            val mvcCount = candidate.count { it in mvcGroup }
            val cmmCount = candidate.count { it in cmmGroup }
            if (candidate.size <= 3 && mvcCount <= 2 && cmmCount <= 2) {
                kept.add(field)
            }
        }

        return input.copy(
            mass = if (MolarityField.MASS in kept) input.mass else "",
            mw = if (MolarityField.MW in kept) input.mw else "",
            volume = if (MolarityField.VOLUME in kept) input.volume else "",
            conc = if (MolarityField.CONC in kept) input.conc else "",
            molarity = if (MolarityField.MOLARITY in kept) input.molarity else "",
            editOrder = orderedNonEmpty.filter { it in kept }
        )
    }

    fun clearAll() {
        inputState.value = MolarityInput()
    }

    val uiState = inputState.map { input ->
        var m = input.mass.toDoubleOrNull()?.times(input.massUnit.multiplier)
        var mw = input.mw.toDoubleOrNull()?.times(input.mwUnit.multiplier)
        var v = input.volume.toDoubleOrNull()?.times(input.volUnit.multiplier)
        var c = input.conc.toDoubleOrNull()?.times(input.concUnit.multiplier)
        var mol = input.molarity.toDoubleOrNull()?.times(input.molarityUnit.multiplier)

        var changed = true
        var iterations = 0
        while (changed && iterations < 5) {
            changed = false
            iterations++

            if (c == null && m != null && v != null && v != 0.0) { c = m / v; changed = true }
            if (m == null && c != null && v != null) { m = c * v; changed = true }
            if (v == null && m != null && c != null && c != 0.0) { v = m / c; changed = true }

            if (c == null && mol != null && mw != null) { c = mol * mw; changed = true }
            if (mol == null && c != null && mw != null && mw != 0.0) { mol = c / mw; changed = true }
            if (mw == null && c != null && mol != null && mol != 0.0) { mw = c / mol; changed = true }
            
            if (m == null && mol != null && v != null && mw != null) { m = mol * v * mw; changed = true }
            if (mol == null && m != null && v != null && v != 0.0 && mw != null && mw != 0.0) { mol = (m / mw) / v; changed = true }
            if (v == null && m != null && mw != null && mw != 0.0 && mol != null && mol != 0.0) { v = (m / mw) / mol; changed = true }
            if (mw == null && m != null && v != null && v != 0.0 && mol != null && mol != 0.0) { mw = m / (mol * v); changed = true }
        }

        fun makeField(raw: String, calcVal: Double?, divider: Double): FieldState {
            return if (raw.isNotEmpty()) {
                FieldState(raw, false)
            } else if (calcVal != null && !calcVal.isNaN() && !calcVal.isInfinite()) {
                FieldState(format(calcVal / divider), true)
            } else {
                FieldState("", false)
            }
        }

        MolarityUiState(
            mass = makeField(input.mass, m, input.massUnit.multiplier),
            massUnit = input.massUnit,
            mw = makeField(input.mw, mw, input.mwUnit.multiplier),
            mwUnit = input.mwUnit,
            volume = makeField(input.volume, v, input.volUnit.multiplier),
            volUnit = input.volUnit,
            conc = makeField(input.conc, c, input.concUnit.multiplier),
            concUnit = input.concUnit,
            molarity = makeField(input.molarity, mol, input.molarityUnit.multiplier),
            molarityUnit = input.molarityUnit,
            rawMassBaseG = m,
            rawMwBaseGMol = mw,
            rawVolBaseL = v,
            rawConcBaseGL = c,
            rawMolarityBaseM = mol
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MolarityUiState())

    private fun format(value: Double): String {
        if (value == 0.0) return "0"
        val abs = kotlin.math.abs(value)
        return if (abs < 1e-3 || abs >= 1e5) {
            String.format(java.util.Locale.US, "%.4e", value)
                .replace("e+0", "e")
                .replace("e+", "e")
        } else {
            String.format(java.util.Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    private fun formatExactFormulaNumber(baseVal: Double): String {
        if (baseVal == 0.0) return "0"
        val absVal = kotlin.math.abs(baseVal)
        return if (baseVal % 1.0 == 0.0 && absVal < 1e9) {
            baseVal.toLong().toString()
        } else {
            val s = String.format(java.util.Locale.US, "%.8g", baseVal)
            if (s.contains(".") && !s.contains("e", ignoreCase = true)) {
                s.trimEnd('0').trimEnd('.')
            } else {
                s.replace("e+0", "e").replace("e+", "e")
            }
        }
    }

    /**
     * Builds a full-precision [TapeImportResult] respecting the solved field's active unit dropdown
     * and embedding the exact unit conversion factor directly in the Smart Lab Tape expression.
     */
    fun getTapeImportResult(uiState: MolarityUiState): com.example.ui.calculators.labtape.TapeImportResult? {
        val mBase = uiState.rawMassBaseG ?: uiState.mass.text.toDoubleOrNull()?.times(uiState.massUnit.multiplier)
        val mwBase = uiState.rawMwBaseGMol ?: uiState.mw.text.toDoubleOrNull()?.times(uiState.mwUnit.multiplier)
        val vBase = uiState.rawVolBaseL ?: uiState.volume.text.toDoubleOrNull()?.times(uiState.volUnit.multiplier)
        val cBase = uiState.rawConcBaseGL ?: uiState.conc.text.toDoubleOrNull()?.times(uiState.concUnit.multiplier)
        val molBase = uiState.rawMolarityBaseM ?: uiState.molarity.text.toDoubleOrNull()?.times(uiState.molarityUnit.multiplier)

        val factorFromBase: (Double) -> Double = { unitMultiplier -> 1.0 / unitMultiplier }

        return when {
            uiState.mass.isCalculated && mBase != null && mBase.isFinite() -> {
                val factor = factorFromBase(uiState.massUnit.multiplier)
                val baseExpr = when {
                    molBase != null && mwBase != null && vBase != null ->
                        "${formatExactFormulaNumber(molBase)} * ${formatExactFormulaNumber(mwBase)} * ${formatExactFormulaNumber(vBase)}"
                    cBase != null && vBase != null ->
                        "${formatExactFormulaNumber(cBase)} * ${formatExactFormulaNumber(vBase)}"
                    else -> formatExactFormulaNumber(mBase)
                }
                val expr = com.example.ui.calculators.labtape.TapeUnitConverter.wrapWithFactor(baseExpr, factor)
                com.example.ui.calculators.labtape.TapeImportResult(
                    label = "Mass",
                    expression = expr,
                    value = mBase * factor,
                    unit = uiState.massUnit.label
                )
            }
            uiState.volume.isCalculated && vBase != null && vBase.isFinite() -> {
                val factor = factorFromBase(uiState.volUnit.multiplier)
                val baseExpr = when {
                    mBase != null && mwBase != null && molBase != null ->
                        "${formatExactFormulaNumber(mBase)} / (${formatExactFormulaNumber(mwBase)} * ${formatExactFormulaNumber(molBase)})"
                    mBase != null && cBase != null ->
                        "${formatExactFormulaNumber(mBase)} / ${formatExactFormulaNumber(cBase)}"
                    else -> formatExactFormulaNumber(vBase)
                }
                val expr = com.example.ui.calculators.labtape.TapeUnitConverter.wrapWithFactor(baseExpr, factor)
                com.example.ui.calculators.labtape.TapeImportResult(
                    label = "Volume",
                    expression = expr,
                    value = vBase * factor,
                    unit = uiState.volUnit.label
                )
            }
            uiState.mw.isCalculated && mwBase != null && mwBase.isFinite() -> {
                val factor = factorFromBase(uiState.mwUnit.multiplier)
                val baseExpr = when {
                    mBase != null && molBase != null && vBase != null ->
                        "${formatExactFormulaNumber(mBase)} / (${formatExactFormulaNumber(molBase)} * ${formatExactFormulaNumber(vBase)})"
                    cBase != null && molBase != null ->
                        "${formatExactFormulaNumber(cBase)} / ${formatExactFormulaNumber(molBase)}"
                    else -> formatExactFormulaNumber(mwBase)
                }
                val expr = com.example.ui.calculators.labtape.TapeUnitConverter.wrapWithFactor(baseExpr, factor)
                com.example.ui.calculators.labtape.TapeImportResult(
                    label = "Molar Mass",
                    expression = expr,
                    value = mwBase * factor,
                    unit = uiState.mwUnit.label
                )
            }
            uiState.conc.isCalculated && !uiState.molarity.isCalculated && cBase != null && cBase.isFinite() -> {
                val factor = factorFromBase(uiState.concUnit.multiplier)
                val baseExpr = when {
                    mBase != null && vBase != null ->
                        "${formatExactFormulaNumber(mBase)} / ${formatExactFormulaNumber(vBase)}"
                    molBase != null && mwBase != null ->
                        "${formatExactFormulaNumber(molBase)} * ${formatExactFormulaNumber(mwBase)}"
                    else -> formatExactFormulaNumber(cBase)
                }
                val expr = com.example.ui.calculators.labtape.TapeUnitConverter.wrapWithFactor(baseExpr, factor)
                com.example.ui.calculators.labtape.TapeImportResult(
                    label = "Concentration",
                    expression = expr,
                    value = cBase * factor,
                    unit = uiState.concUnit.label
                )
            }
            uiState.molarity.isCalculated && molBase != null && molBase.isFinite() -> {
                val factor = factorFromBase(uiState.molarityUnit.multiplier)
                val baseExpr = when {
                    mBase != null && mwBase != null && vBase != null ->
                        "${formatExactFormulaNumber(mBase)} / (${formatExactFormulaNumber(mwBase)} * ${formatExactFormulaNumber(vBase)})"
                    cBase != null && mwBase != null ->
                        "${formatExactFormulaNumber(cBase)} / ${formatExactFormulaNumber(mwBase)}"
                    else -> formatExactFormulaNumber(molBase)
                }
                val expr = com.example.ui.calculators.labtape.TapeUnitConverter.wrapWithFactor(baseExpr, factor)
                com.example.ui.calculators.labtape.TapeImportResult(
                    label = "Molarity",
                    expression = expr,
                    value = molBase * factor,
                    unit = uiState.molarityUnit.label
                )
            }
            else -> null
        }
    }

    /**
     * Dynamically constructs the mathematical formula and clean step label based on
     * which field in the omni-directional calculator was calculated/targeted.
     */
    fun getExportFormula(uiState: MolarityUiState): Pair<String, String> {
        val result = getTapeImportResult(uiState)
        if (result != null) {
            return result.expression to result.label
        }
        val mBase = uiState.rawMassBaseG ?: uiState.mass.text.toDoubleOrNull()?.times(uiState.massUnit.multiplier) ?: 1.0
        val mwBase = uiState.rawMwBaseGMol ?: uiState.mw.text.toDoubleOrNull()?.times(uiState.mwUnit.multiplier) ?: 177.0
        val vBase = uiState.rawVolBaseL ?: uiState.volume.text.toDoubleOrNull()?.times(uiState.volUnit.multiplier) ?: 1.0
        val baseExpr = "${formatExactFormulaNumber(mBase)} / (${formatExactFormulaNumber(mwBase)} * ${formatExactFormulaNumber(vBase)})"
        val expr = com.example.ui.calculators.labtape.TapeUnitConverter.wrapWithFactor(baseExpr, 1.0 / uiState.molarityUnit.multiplier)
        return expr to "Molarity"
    }
}

enum class MolarityField {
    MASS, MW, VOLUME, CONC, MOLARITY
}

data class MolarityInput(
    val mass: String = "", val massUnit: MassUnit = MassUnit.g,
    val mw: String = "", val mwUnit: MwUnit = MwUnit.g_mol,
    val volume: String = "", val volUnit: VolUnit = VolUnit.L,
    val conc: String = "", val concUnit: ConcUnit = ConcUnit.g_L,
    val molarity: String = "", val molarityUnit: MolUnit = MolUnit.M,
    val editOrder: List<MolarityField> = emptyList()
)

data class FieldState(val text: String = "", val isCalculated: Boolean = false)

data class MolarityUiState(
    val mass: FieldState = FieldState(), val massUnit: MassUnit = MassUnit.g,
    val mw: FieldState = FieldState(), val mwUnit: MwUnit = MwUnit.g_mol,
    val volume: FieldState = FieldState(), val volUnit: VolUnit = VolUnit.L,
    val conc: FieldState = FieldState(), val concUnit: ConcUnit = ConcUnit.g_L,
    val molarity: FieldState = FieldState(), val molarityUnit: MolUnit = MolUnit.M,
    val rawMassBaseG: Double? = null,
    val rawMwBaseGMol: Double? = null,
    val rawVolBaseL: Double? = null,
    val rawConcBaseGL: Double? = null,
    val rawMolarityBaseM: Double? = null
)

enum class MassUnit(val label: String, val multiplier: Double) {
    ug("µg", 1e-6), mg("mg", 1e-3), g("g", 1.0), kg("kg", 1e3)
}
enum class MwUnit(val label: String, val multiplier: Double) {
    g_mol("g/mol", 1.0),
    Da("Da", 1.0),
    kDa("kDa", 1e3),
    kg_mol("kg/mol", 1e3)
}
enum class VolUnit(val label: String, val multiplier: Double) {
    uL("µL", 1e-6), mL("mL", 1e-3), L("L", 1.0)
}
enum class ConcUnit(val label: String, val multiplier: Double) {
    ug_L("µg/L", 1e-6),
    mg_L("mg/L", 1e-3),
    g_L("g/L", 1.0),
    ng_mL("ng/mL", 1e-6),
    ug_mL("µg/mL", 1e-3),
    mg_mL("mg/mL", 1.0)
}
enum class MolUnit(val label: String, val multiplier: Double) {
    M("M", 1.0), mM("mM", 1e-3), uM("µM", 1e-6), nM("nM", 1e-9), pM("pM", 1e-12)
}
