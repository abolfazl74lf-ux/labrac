package com.example.ui.calculators.molarmass

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MolSketchTransfer(
    val formula: String,
    val molarMass: Double,
    val smiles: String? = null,
    val graphJson: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

object MolSketchBridge {
    private val _pendingResult = MutableStateFlow<MolSketchTransfer?>(null)
    val pendingResult: StateFlow<MolSketchTransfer?> = _pendingResult.asStateFlow()

    @Volatile
    private var pendingEditSeedJson: String? = null

    fun publishResult(transfer: MolSketchTransfer) {
        _pendingResult.value = transfer
    }

    fun consumeResult(): MolSketchTransfer? {
        val current = _pendingResult.value
        _pendingResult.value = null
        return current
    }

    fun setEditSeed(graphJson: String?) {
        pendingEditSeedJson = graphJson
    }

    fun consumeEditSeed(): String? {
        val current = pendingEditSeedJson
        pendingEditSeedJson = null
        return current
    }
}
