package com.example.ui.calculators.physical.thermal

import com.example.ui.calculators.physical.arrhenius.ArrheniusInputMode
import com.example.ui.calculators.physical.arrhenius.ArrheniusTempUnit
import com.example.ui.calculators.physical.arrhenius.RateConstantUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ArrheniusToEyringPoint(
    val tempKelvin: Double,
    val value: Double
)

data class ArrheniusToEyringPayload(
    val points: List<ArrheniusToEyringPoint>,
    val originalTempUnit: ArrheniusTempUnit,
    val inputMode: ArrheniusInputMode,
    val rateUnit: RateConstantUnit,
    val sourceLabel: String
)

data class KissingerToArrheniusPayload(
    val eaKjPerMol: Double,
    val preExpFactorA: Double? = null,
    val refPeakTempK: Double
)

/**
 * Lightweight shared in-memory bridge for 1-click dataset handoffs between
 * Arrhenius, Eyring-Polanyi, and Kissinger thermal/kinetics analyzers.
 */
object ThermalKineticsBridge {
    private val _eyringPayload = MutableStateFlow<ArrheniusToEyringPayload?>(null)
    val eyringPayload: StateFlow<ArrheniusToEyringPayload?> = _eyringPayload.asStateFlow()

    private val _kissingerPayload = MutableStateFlow<KissingerToArrheniusPayload?>(null)
    val kissingerPayload: StateFlow<KissingerToArrheniusPayload?> = _kissingerPayload.asStateFlow()

    fun sendArrheniusToEyring(payload: ArrheniusToEyringPayload) {
        _eyringPayload.value = payload
    }

    fun consumeEyringPayload(): ArrheniusToEyringPayload? {
        val current = _eyringPayload.value
        _eyringPayload.value = null
        return current
    }

    fun clearEyringPayload() {
        _eyringPayload.value = null
    }

    fun sendKissingerToArrhenius(payload: KissingerToArrheniusPayload) {
        _kissingerPayload.value = payload
    }

    fun consumeKissingerPayload(): KissingerToArrheniusPayload? {
        val current = _kissingerPayload.value
        _kissingerPayload.value = null
        return current
    }

    fun clearKissingerPayload() {
        _kissingerPayload.value = null
    }

    private val _eyringToArrheniusPayload = MutableStateFlow<ArrheniusToEyringPayload?>(null)
    val eyringToArrheniusPayload: StateFlow<ArrheniusToEyringPayload?> = _eyringToArrheniusPayload.asStateFlow()

    fun sendEyringToArrhenius(payload: ArrheniusToEyringPayload) {
        _eyringToArrheniusPayload.value = payload
    }

    fun consumeEyringToArrheniusPayload(): ArrheniusToEyringPayload? {
        val current = _eyringToArrheniusPayload.value
        _eyringToArrheniusPayload.value = null
        return current
    }

    fun clearEyringToArrheniusPayload() {
        _eyringToArrheniusPayload.value = null
    }

    private val _kineticRatePointPayload = MutableStateFlow<KineticRateToArrheniusPayload?>(null)
    val kineticRatePointPayload: StateFlow<KineticRateToArrheniusPayload?> = _kineticRatePointPayload.asStateFlow()

    fun sendKineticRateToArrhenius(payload: KineticRateToArrheniusPayload) {
        _kineticRatePointPayload.value = payload
    }

    fun consumeKineticRateToArrhenius(): KineticRateToArrheniusPayload? {
        val current = _kineticRatePointPayload.value
        _kineticRatePointPayload.value = null
        return current
    }

    private val _isothermToVanTHoffPayload = MutableStateFlow<IsothermToVanTHoffPayload?>(null)
    val isothermToVanTHoffPayload: StateFlow<IsothermToVanTHoffPayload?> = _isothermToVanTHoffPayload.asStateFlow()

    fun sendIsothermToVanTHoff(payload: IsothermToVanTHoffPayload) {
        _isothermToVanTHoffPayload.value = payload
    }

    fun consumeIsothermToVanTHoff(): IsothermToVanTHoffPayload? {
        val current = _isothermToVanTHoffPayload.value
        _isothermToVanTHoffPayload.value = null
        return current
    }

    private val _calorimetryToGibbsPayload = MutableStateFlow<CalorimetryToGibbsPayload?>(null)
    val calorimetryToGibbsPayload: StateFlow<CalorimetryToGibbsPayload?> = _calorimetryToGibbsPayload.asStateFlow()

    fun sendCalorimetryToGibbs(payload: CalorimetryToGibbsPayload) {
        _calorimetryToGibbsPayload.value = payload
    }

    fun consumeCalorimetryToGibbs(): CalorimetryToGibbsPayload? {
        val current = _calorimetryToGibbsPayload.value
        _calorimetryToGibbsPayload.value = null
        return current
    }
}

data class KineticRateToArrheniusPayload(
    val tempKelvin: Double,
    val rateConstant: Double,
    val rateUnit: RateConstantUnit?,
    val sourceExperimentName: String,
    val modelName: String
)

data class IsothermToVanTHoffPayload(
    val tempKelvin: Double,
    val kEqDimensionless: Double,
    val sourceExperimentName: String,
    val modelName: String
)

data class CalorimetryToGibbsPayload(
    val deltaHKjPerMol: Double,
    val deltaSJPerMolK: Double,
    val equationLabel: String
)

