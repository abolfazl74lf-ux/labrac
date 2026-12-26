package com.example.ui.calculators.voltammetry

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

data class RandlesSevcikPoint(
    val id: String = UUID.randomUUID().toString(),
    val scanRateMvS: Double,
    val ipa: Double?,
    val ipc: Double?,
    val currentUnit: CvCurrentUnit,
    val epaV: Double?,
    val epcV: Double?,
    val sourceTitle: String,
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class SupercapLoopHandoff(
    val loopAreaAV: Double,
    val deltaVV: Double,
    val scanRateMvS: Double,
    val activeMassMg: Double?,
    val electrodeAreaCm2: Double?,
    val specificCapacitanceFg: Double?,
    val arealCapacitanceMfCm2: Double?,
    val sourceTitle: String
)

data class RefElectrodeHandoff(
    val potentialVolts: Double,
    val refElectrode: CvRefElectrode,
    val sourceLabel: String
)

/**
 * Shared in-memory bridge (mirroring ThermalKineticsBridge) for 1-click handoffs
 * between Voltammetry Digitizer tabs and the Electrochemistry Suite's Ref Electrodes tab.
 */
object ElectrochemDigitizerBridge {
    private val _randlesPoints = MutableStateFlow<List<RandlesSevcikPoint>>(emptyList())
    val randlesPoints: StateFlow<List<RandlesSevcikPoint>> = _randlesPoints.asStateFlow()

    private val _supercapPayload = MutableStateFlow<SupercapLoopHandoff?>(null)
    val supercapPayload: StateFlow<SupercapLoopHandoff?> = _supercapPayload.asStateFlow()

    private val _refElectrodePayload = MutableStateFlow<RefElectrodeHandoff?>(null)
    val refElectrodePayload: StateFlow<RefElectrodeHandoff?> = _refElectrodePayload.asStateFlow()

    fun addRandlesPoint(point: RandlesSevcikPoint) {
        _randlesPoints.update { existing ->
            (existing + point).sortedBy { it.scanRateMvS }
        }
    }

    fun removeRandlesPoint(id: String) {
        _randlesPoints.update { existing -> existing.filterNot { it.id == id } }
    }

    fun clearRandlesPoints() {
        _randlesPoints.value = emptyList()
    }

    fun sendLoopToSupercap(payload: SupercapLoopHandoff) {
        _supercapPayload.value = payload
    }

    fun consumeSupercapPayload(): SupercapLoopHandoff? {
        val current = _supercapPayload.value
        _supercapPayload.value = null
        return current
    }

    fun sendPotentialToRefConverter(payload: RefElectrodeHandoff) {
        _refElectrodePayload.value = payload
    }

    fun consumeRefElectrodePayload(): RefElectrodeHandoff? {
        val current = _refElectrodePayload.value
        _refElectrodePayload.value = null
        return current
    }
}
