package com.example.ui.calculators.pka

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class PKaMethod(val title: String, val tabLabel: String) {
    POTENTIOMETRIC("Potentiometric & pH", "pH / Titr."),
    SPECTROPHOTOMETRIC("UV-Vis Spectrophotometry", "UV-Vis"),
    CONDUCTOMETRIC("Conductometric (Ostwald)", "Conduct."),
    THERMODYNAMIC("Thermodynamics (ΔG°)", "Thermo")
}

enum class PotentiometricSubMode(val title: String) {
    DIRECT_EQUILIBRIUM("Direct pH & C₀"),
    TITRATION_HALF_POINT("Titration Half-Point (Veq/2)")
}

enum class PKaConcUnit(val label: String, val multiplier: Double) {
    Molar("M", 1.0),
    Millimolar("mM", 1e-3),
    Micromolar("µM", 1e-6)
}

class PKaViewModel : ViewModel() {

    // Method Selection
    private val _selectedMethod = MutableStateFlow(PKaMethod.POTENTIOMETRIC)
    val selectedMethod: StateFlow<PKaMethod> = _selectedMethod.asStateFlow()

    fun selectMethod(method: PKaMethod) {
        _selectedMethod.value = method
        recalculate()
    }

    // Global Temperature (°C)
    val temperatureC = MutableStateFlow("25.0")

    // --- Tab 1: Potentiometric & pH ---
    val potentiometricSubMode = MutableStateFlow(PotentiometricSubMode.DIRECT_EQUILIBRIUM)
    val electrolyteType = MutableStateFlow(ElectrolyteType.WEAK_ACID)
    val directConc = MutableStateFlow("0.1")
    val directConcUnit = MutableStateFlow(PKaConcUnit.Molar)
    val directPH = MutableStateFlow("2.88") // Default acetic acid ~ 0.1 M -> pH 2.88

    // Titration inputs
    val vEquiv = MutableStateFlow("20.0") // mL
    val halfVPH = MutableStateFlow("4.76") // pH at Veq / 2

    // Tab 1 Results
    private val _directPHResult = MutableStateFlow<PKaDeterminationEngine.DirectPHResult?>(null)
    val directPHResult: StateFlow<PKaDeterminationEngine.DirectPHResult?> = _directPHResult.asStateFlow()

    private val _titrationResult = MutableStateFlow<PKaDeterminationEngine.TitrationHalfPointResult?>(null)
    val titrationResult: StateFlow<PKaDeterminationEngine.TitrationHalfPointResult?> = _titrationResult.asStateFlow()

    // --- Tab 2: UV-Vis Spectrophotometric ---
    val uvvisPH = MutableStateFlow("7.00")
    val uvvisAbsHA = MutableStateFlow("0.020")
    val uvvisAbsAminus = MutableStateFlow("0.850")
    val uvvisAbsIntermediate = MutableStateFlow("0.420")

    private val _uvvisResult = MutableStateFlow<PKaDeterminationEngine.UVVisResult?>(null)
    val uvvisResult: StateFlow<PKaDeterminationEngine.UVVisResult?> = _uvvisResult.asStateFlow()

    // --- Tab 3: Conductometric (Ostwald Law) ---
    val conductConc = MutableStateFlow("0.01")
    val conductConcUnit = MutableStateFlow(PKaConcUnit.Molar)
    val conductInputMode = MutableStateFlow(ConductivityInputMode.MOLAR)
    val conductLambdaM = MutableStateFlow("16.3") // S·cm²/mol
    val conductKappa = MutableStateFlow("163.0") // µS/cm (corresponds to 16.3 S·cm²/mol at 0.01 M)
    val conductKappaUnit = MutableStateFlow(ConductivityMeterUnit.MICRO_S_CM)
    val conductLambda0 = MutableStateFlow("390.6") // S·cm²/mol

    private val _computedLambdaM = MutableStateFlow<Double?>(null)
    val computedLambdaM: StateFlow<Double?> = _computedLambdaM.asStateFlow()

    private val _conductResult = MutableStateFlow<PKaDeterminationEngine.ConductometryResult?>(null)
    val conductResult: StateFlow<PKaDeterminationEngine.ConductometryResult?> = _conductResult.asStateFlow()

    // --- Tab 4: Thermodynamic (Gibbs Free Energy) ---
    val thermoInputMode = MutableStateFlow(ThermoInputMode.DIRECT_DG)
    val thermoEnergyUnit = MutableStateFlow(EnergyUnit.KJ_MOL)
    val thermoDeltaG = MutableStateFlow("27.15") // kJ/mol (Acetic acid at 25°C)
    val thermoDeltaH = MutableStateFlow("-0.41") // kJ/mol (Acetic acid approx.)
    val thermoDeltaS = MutableStateFlow("-92.4") // J/(mol·K)

    private val _computedDeltaGKj = MutableStateFlow<Double?>(null)
    val computedDeltaGKj: StateFlow<Double?> = _computedDeltaGKj.asStateFlow()

    private val _thermoResult = MutableStateFlow<PKaDeterminationEngine.ThermodynamicResult?>(null)
    val thermoResult: StateFlow<PKaDeterminationEngine.ThermodynamicResult?> = _thermoResult.asStateFlow()

    // Active error message across methods
    private val _activeError = MutableStateFlow<String?>(null)
    val activeError: StateFlow<String?> = _activeError.asStateFlow()

    init {
        recalculate()
    }

    fun onTemperatureChanged(newTemp: String) {
        temperatureC.value = newTemp
        recalculate()
    }

    fun selectElectrolyteType(type: ElectrolyteType) {
        if (electrolyteType.value == type) return
        electrolyteType.value = type
        // Switch default pH into a sensible region when switching from untouched opposite default
        val ph = directPH.value.parseDoubleSafe()
        if (type == ElectrolyteType.WEAK_BASE && ph != null && ph < 7.0 && directPH.value == "2.88") {
            directPH.value = "11.13" // 0.1 M NH₃
        } else if (type == ElectrolyteType.WEAK_ACID && ph != null && ph > 7.0 && directPH.value == "11.13") {
            directPH.value = "2.88" // 0.1 M Acetic Acid
        }
        recalculate()
    }

    fun selectConductInputMode(mode: ConductivityInputMode) {
        conductInputMode.value = mode
        recalculate()
    }

    fun selectConductKappaUnit(unit: ConductivityMeterUnit) {
        val oldUnit = conductKappaUnit.value
        if (oldUnit == unit) return
        val currentVal = conductKappa.value.parseDoubleSafe()
        conductKappaUnit.value = unit
        if (currentVal != null && currentVal > 0.0) {
            val sPerCm = currentVal * oldUnit.toSPerCm
            val converted = sPerCm / unit.toSPerCm
            conductKappa.value = formatCompact(converted, 3)
        }
        recalculate()
    }

    fun selectThermoInputMode(mode: ThermoInputMode) {
        thermoInputMode.value = mode
        recalculate()
    }

    fun selectThermoEnergyUnit(unit: EnergyUnit) {
        val oldUnit = thermoEnergyUnit.value
        if (oldUnit == unit) return
        val currentVal = thermoDeltaG.value.parseDoubleSafe()
        thermoEnergyUnit.value = unit
        if (currentVal != null) {
            val kjVal = currentVal * oldUnit.toKjPerMol
            val converted = kjVal / unit.toKjPerMol
            thermoDeltaG.value = formatCompact(converted, 2)
        }
        recalculate()
    }

    private fun String.parseDoubleSafe(): Double? =
        trim().replace(',', '.').toDoubleOrNull()

    private fun formatCompact(value: Double, decimals: Int): String {
        return String.format(Locale.US, "%.${decimals}f", value).trimEnd('0').trimEnd('.')
            .ifEmpty { "0" }
    }

    fun recalculate() {
        _activeError.value = null
        val temp = temperatureC.value.parseDoubleSafe() ?: 25.0

        when (_selectedMethod.value) {
            PKaMethod.POTENTIOMETRIC -> {
                if (potentiometricSubMode.value == PotentiometricSubMode.DIRECT_EQUILIBRIUM) {
                    val cRaw = directConc.value.parseDoubleSafe()
                    val ph = directPH.value.parseDoubleSafe()
                    if (cRaw != null && ph != null) {
                        val c = cRaw * directConcUnit.value.multiplier
                        val res = PKaDeterminationEngine.calcPkaFromPH(
                            initialConcentration = c,
                            measuredPH = ph,
                            tempC = temp,
                            electrolyteType = electrolyteType.value
                        )
                        res.onSuccess {
                            _directPHResult.value = it
                            _activeError.value = null
                        }.onFailure {
                            _directPHResult.value = null
                            _activeError.value = it.message
                        }
                    } else {
                        _directPHResult.value = null
                    }
                } else {
                    val veq = vEquiv.value.parseDoubleSafe()
                    val phHalf = halfVPH.value.parseDoubleSafe()
                    if (veq != null && phHalf != null) {
                        val res = PKaDeterminationEngine.calcPkaFromTitrationHalfPoint(veq, phHalf, temp)
                        res.onSuccess {
                            _titrationResult.value = it
                            _activeError.value = null
                        }.onFailure {
                            _titrationResult.value = null
                            _activeError.value = it.message
                        }
                    } else {
                        _titrationResult.value = null
                    }
                }
            }

            PKaMethod.SPECTROPHOTOMETRIC -> {
                val ph = uvvisPH.value.parseDoubleSafe()
                val aHA = uvvisAbsHA.value.parseDoubleSafe()
                val aA = uvvisAbsAminus.value.parseDoubleSafe()
                val a = uvvisAbsIntermediate.value.parseDoubleSafe()
                if (ph != null && aHA != null && aA != null && a != null) {
                    val res = PKaDeterminationEngine.calcPkaFromSpectrophotometry(ph, aHA, aA, a, temp)
                    res.onSuccess {
                        _uvvisResult.value = it
                        _activeError.value = null
                    }.onFailure {
                        _uvvisResult.value = null
                        _activeError.value = it.message
                    }
                } else {
                    _uvvisResult.value = null
                }
            }

            PKaMethod.CONDUCTOMETRIC -> {
                val cRaw = conductConc.value.parseDoubleSafe()
                val l0 = conductLambda0.value.parseDoubleSafe()
                if (cRaw == null || l0 == null) {
                    _computedLambdaM.value = null
                    _conductResult.value = null
                    return
                }
                val c = cRaw * conductConcUnit.value.multiplier
                val lm: Double? = when (conductInputMode.value) {
                    ConductivityInputMode.MOLAR -> {
                        _computedLambdaM.value = null
                        conductLambdaM.value.parseDoubleSafe()
                    }
                    ConductivityInputMode.METER -> {
                        val kappaRaw = conductKappa.value.parseDoubleSafe()
                        if (kappaRaw == null) {
                            _computedLambdaM.value = null
                            null
                        } else {
                            val lmRes = PKaDeterminationEngine.kappaToMolarConductivity(
                                kappaValue = kappaRaw,
                                unit = conductKappaUnit.value,
                                concentrationMolPerL = c
                            )
                            lmRes.getOrNull().also { computed ->
                                _computedLambdaM.value = computed
                                if (computed == null) {
                                    _conductResult.value = null
                                    _activeError.value = lmRes.exceptionOrNull()?.message
                                    return
                                }
                            }
                        }
                    }
                }

                if (lm != null) {
                    val res = PKaDeterminationEngine.calcPkaFromConductivity(c, lm, l0, temp)
                    res.onSuccess {
                        _conductResult.value = it
                        _activeError.value = null
                    }.onFailure {
                        _conductResult.value = null
                        _activeError.value = it.message
                    }
                } else {
                    _conductResult.value = null
                }
            }

            PKaMethod.THERMODYNAMIC -> {
                val dgKj: Double? = when (thermoInputMode.value) {
                    ThermoInputMode.DIRECT_DG -> {
                        _computedDeltaGKj.value = null
                        thermoDeltaG.value.parseDoubleSafe()?.let { it * thermoEnergyUnit.value.toKjPerMol }
                    }
                    ThermoInputMode.FROM_DH_DS -> {
                        val dh = thermoDeltaH.value.parseDoubleSafe()
                        val ds = thermoDeltaS.value.parseDoubleSafe()
                        if (dh == null || ds == null) {
                            _computedDeltaGKj.value = null
                            null
                        } else {
                            val dgRes = PKaDeterminationEngine.computeDeltaGKj(dh, ds, temp)
                            dgRes.getOrNull().also { computed ->
                                _computedDeltaGKj.value = computed
                                if (computed == null) {
                                    _thermoResult.value = null
                                    _activeError.value = dgRes.exceptionOrNull()?.message
                                    return
                                }
                            }
                        }
                    }
                }

                if (dgKj != null) {
                    val res = PKaDeterminationEngine.calcPkaFromThermodynamics(dgKj, temp)
                    res.onSuccess {
                        _thermoResult.value = it
                        _activeError.value = null
                    }.onFailure {
                        _thermoResult.value = null
                        _activeError.value = it.message
                    }
                } else {
                    _thermoResult.value = null
                }
            }
        }
    }

    // Preset applicators
    fun applyDirectPreset(
        c: Double,
        ph: Double,
        type: ElectrolyteType = ElectrolyteType.WEAK_ACID
    ) {
        electrolyteType.value = type
        directConc.value = c.toString()
        directConcUnit.value = PKaConcUnit.Molar
        directPH.value = ph.toString()
        recalculate()
    }

    fun applyUVVisPreset(ph: Double, aha: Double, aAminus: Double, a: Double) {
        uvvisPH.value = ph.toString()
        uvvisAbsHA.value = aha.toString()
        uvvisAbsAminus.value = aAminus.toString()
        uvvisAbsIntermediate.value = a.toString()
        recalculate()
    }

    fun applyConductivityPreset(c: Double, lm: Double, l0: Double) {
        conductInputMode.value = ConductivityInputMode.MOLAR
        conductConc.value = c.toString()
        conductConcUnit.value = PKaConcUnit.Molar
        conductLambdaM.value = lm.toString()
        conductLambda0.value = l0.toString()
        recalculate()
    }

    fun applyConductivityKappaPreset(
        c: Double,
        kappa: Double,
        unit: ConductivityMeterUnit,
        l0: Double
    ) {
        conductInputMode.value = ConductivityInputMode.METER
        conductConc.value = c.toString()
        conductConcUnit.value = PKaConcUnit.Molar
        conductKappa.value = kappa.toString()
        conductKappaUnit.value = unit
        conductLambda0.value = l0.toString()
        recalculate()
    }

    fun applyThermodynamicPreset(dgKj: Double, temp: Double = 25.0) {
        thermoInputMode.value = ThermoInputMode.DIRECT_DG
        val displayVal = dgKj / thermoEnergyUnit.value.toKjPerMol
        thermoDeltaG.value = formatCompact(displayVal, 2)
        temperatureC.value = temp.toString()
        recalculate()
    }

    fun applyThermoEnthalpyPreset(dhKj: Double, dsJPerMolK: Double, temp: Double = 25.0) {
        thermoInputMode.value = ThermoInputMode.FROM_DH_DS
        thermoDeltaH.value = dhKj.toString()
        thermoDeltaS.value = dsJPerMolK.toString()
        temperatureC.value = temp.toString()
        recalculate()
    }
}
