package com.example.ui.calculators.synthesisexplorer

import com.example.ui.calculators.structure.MoleculeGraphState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight in-memory handoff bridge passing live molecular graphs from
 * MolSketch into read-only Synthesis Explorer without altering saved archive formats.
 */
object MolSketchHandoffBridge {

    private val _pendingMolecule = MutableStateFlow<SynthesisMolecule?>(null)
    val pendingMolecule: StateFlow<SynthesisMolecule?> = _pendingMolecule.asStateFlow()

    fun publishFromMolSketch(graph: MoleculeGraphState, title: String = "Imported from MolSketch") {
        if (graph.atoms.isEmpty()) return
        val cleanTitle = SynthesisTitleFormatter.cleanTitle(title, fallback = "Imported from MolSketch")
        val converted = MolSketchGraphAdapter.fromMolSketch(graph, title = cleanTitle)
        _pendingMolecule.value = converted
    }

    fun consumePendingMolecule(): SynthesisMolecule? {
        val current = _pendingMolecule.value
        _pendingMolecule.value = null
        return current
    }
}
