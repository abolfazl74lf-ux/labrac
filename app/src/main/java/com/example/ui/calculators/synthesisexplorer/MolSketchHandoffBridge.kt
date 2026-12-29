package com.example.ui.calculators.synthesisexplorer

import com.example.ui.calculators.molarmass.MolSketchBridge
import com.example.ui.calculators.structure.MoleculeGraphState
import com.example.ui.calculators.structure.serializeGraph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight in-memory handoff bridge passing live molecular graphs between
 * MolSketch and Synthesis Explorer without altering saved archive formats.
 */
object MolSketchHandoffBridge {

    private val _pendingMolecule = MutableStateFlow<SynthesisMolecule?>(null)
    val pendingMolecule: StateFlow<SynthesisMolecule?> = _pendingMolecule.asStateFlow()

    fun publishFromMolSketch(graph: MoleculeGraphState, title: String = "Imported from MolSketch") {
        if (graph.atoms.isEmpty()) return
        val converted = MolSketchGraphAdapter.fromMolSketch(graph, title = title)
        _pendingMolecule.value = converted
    }

    fun consumePendingMolecule(): SynthesisMolecule? {
        val current = _pendingMolecule.value
        _pendingMolecule.value = null
        return current
    }

    /** Seeds MolSketch's editor canvas so the user can edit or inspect the structure in MolSketch. */
    fun seedMolSketchEditor(molecule: SynthesisMolecule) {
        val molSketchGraph = MolSketchGraphAdapter.toMolSketch(molecule)
        val json = serializeGraph(molSketchGraph)
        MolSketchBridge.setEditSeed(json)
    }
}
