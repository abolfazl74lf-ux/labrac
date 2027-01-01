package com.example

import com.example.ui.prelab.PreLabCanvasReducer
import com.example.ui.prelab.PreLabUiState
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabCanvasDefaults
import com.example.ui.prelab.data.PreLabElement
import com.example.ui.prelab.data.PreLabElementJsonCodec
import com.example.ui.prelab.data.PreLabImageSource
import com.example.ui.prelab.data.ReagentRow
import com.example.ui.prelab.data.SafetyBadgeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreLabPhase1Test {

    @Test
    fun jsonCodec_roundTripsAllSixElementTypesIncludingUnicode() {
        val elements: List<PreLabElement> = listOf(
            PreLabElement.TextBoxElement(
                id = "tb1",
                x = 12f,
                y = 24f,
                width = 300f,
                height = 90f,
                rotation = 5f,
                zIndex = 0,
                text = "سنتز استر — Esterification (Reflux 2h) α/β",
                isBold = true,
                backgroundColor = 0xFF0F172AL,
                borderColor = 0xFF334155L
            ),
            PreLabElement.StepCardElement(
                id = "st1",
                x = 40f,
                y = 140f,
                width = 320f,
                height = 140f,
                rotation = 0f,
                zIndex = 1,
                stepNumber = 2,
                title = "Add Catalyst",
                details = "Slowly add 2 drops of H₂SO₄ under ice bath.",
                durationHint = "10 min",
                isChecked = true
            ),
            PreLabElement.ArrowConnectorElement(
                id = "ar1",
                startX = 360f,
                startY = 200f,
                endX = 520f,
                endY = 260f,
                zIndex = 2,
                label = "Reflux 2h",
                arrowStyle = ArrowStyle.CURVED
            ),
            PreLabElement.ImageElement(
                id = "im1",
                x = 520f,
                y = 120f,
                width = 280f,
                height = 200f,
                zIndex = 3,
                localFilePath = "/data/user/0/pkg/files/prelab_assets/mol_1.png",
                sourceType = PreLabImageSource.MOLSKETCH,
                caption = "Target Product"
            ),
            PreLabElement.ReagentTableElement(
                id = "rt1",
                x = 40f,
                y = 320f,
                width = 560f,
                height = 220f,
                zIndex = 4,
                rows = listOf(
                    ReagentRow(name = "Acetic acid", mw = "60.05", amount = "1.2 mL", equiv = "1.0"),
                    ReagentRow(name = "Ethanol", mw = "46.07", amount = "2.5 mL", equiv = "2.0")
                )
            ),
            PreLabElement.SafetyBadgeElement(
                id = "sb1",
                x = 640f,
                y = 40f,
                width = 160f,
                height = 48f,
                zIndex = 5,
                badgeType = SafetyBadgeType.FUME_HOOD
            )
        )

        val encoded = PreLabElementJsonCodec.encode(elements)
        val decoded = PreLabElementJsonCodec.decode(encoded)

        assertEquals(elements, decoded)
    }

    @Test
    fun jsonCodec_handlesBlankAndMalformedInputGracefully() {
        assertTrue(PreLabElementJsonCodec.decode("").isEmpty())
        assertTrue(PreLabElementJsonCodec.decode("   ").isEmpty())
        assertTrue(PreLabElementJsonCodec.decode("{not-an-array}").isEmpty())
        assertTrue(PreLabElementJsonCodec.decode("""[{"type":"UNKNOWN_FUTURE_TYPE"}]""").isEmpty())
    }

    @Test
    fun addStepCard_autoIncrementsStepNumber() {
        var state = PreLabUiState()
        state = PreLabCanvasReducer.addElement(
            state,
            PreLabElement.StepCardElement(id = "s1", x = 20f, y = 20f, stepNumber = 99, title = "First")
        )
        state = PreLabCanvasReducer.addElement(
            state,
            PreLabElement.StepCardElement(id = "s2", x = 20f, y = 200f, stepNumber = 1, title = "Second")
        )
        state = PreLabCanvasReducer.addElement(
            state,
            PreLabElement.StepCardElement(id = "s3", x = 20f, y = 380f, stepNumber = 1, title = "Third")
        )

        val steps = state.elements.filterIsInstance<PreLabElement.StepCardElement>()
        assertEquals(listOf(1, 2, 3), steps.map { it.stepNumber })
    }

    @Test
    fun undoRedo_worksAcrossAddMoveAndDelete() {
        var state = PreLabUiState()
        val box = PreLabElement.TextBoxElement(id = "b1", x = 50f, y = 60f, text = "Notes")

        state = PreLabCanvasReducer.addElement(state, box)
        assertEquals(1, state.elements.size)
        assertTrue(state.canUndo)
        assertFalse(state.canRedo)

        state = PreLabCanvasReducer.moveElement(state, "b1", 200f, 300f)
        assertEquals(200f, state.elements.first().x, 0.001f)
        assertEquals(300f, state.elements.first().y, 0.001f)

        state = PreLabCanvasReducer.deleteElement(state, "b1")
        assertTrue(state.elements.isEmpty())
        assertNull(state.selectedElementId)

        // Undo delete
        state = PreLabCanvasReducer.undo(state)
        assertEquals(1, state.elements.size)
        assertEquals(200f, state.elements.first().x, 0.001f)
        assertTrue(state.canRedo)

        // Undo move
        state = PreLabCanvasReducer.undo(state)
        assertEquals(50f, state.elements.first().x, 0.001f)

        // Redo move
        state = PreLabCanvasReducer.redo(state)
        assertEquals(200f, state.elements.first().x, 0.001f)
    }

    @Test
    fun moveAndResize_arrowConnectorTranslatesEndpoints() {
        var state = PreLabUiState()
        val arrow = PreLabElement.ArrowConnectorElement(
            id = "a1",
            startX = 100f,
            startY = 100f,
            endX = 220f,
            endY = 140f,
            label = "Filter"
        )
        state = PreLabCanvasReducer.addElement(state, arrow)
        state = PreLabCanvasReducer.moveElement(state, "a1", 150f, 180f)

        val moved = state.elements.first() as PreLabElement.ArrowConnectorElement
        assertEquals(150f, moved.startX, 0.001f)
        assertEquals(180f, moved.startY, 0.001f)
        assertEquals(270f, moved.endX, 0.001f)
        assertEquals(220f, moved.endY, 0.001f)
    }

    @Test
    fun benchModeAndStepChecking_toggleCorrectly() {
        var state = PreLabUiState()
        state = PreLabCanvasReducer.addElement(
            state,
            PreLabElement.StepCardElement(id = "s1", x = 20f, y = 20f, stepNumber = 1, title = "Weigh")
        )
        assertNotNull(state.selectedElementId)
        assertFalse(state.isBenchMode)

        state = PreLabCanvasReducer.toggleBenchMode(state)
        assertTrue(state.isBenchMode)
        assertNull(state.selectedElementId)

        state = PreLabCanvasReducer.toggleStepChecked(state, "s1")
        val checked = state.elements.first() as PreLabElement.StepCardElement
        assertTrue(checked.isChecked)

        state = PreLabCanvasReducer.toggleStepChecked(state, "s1")
        val unchecked = state.elements.first() as PreLabElement.StepCardElement
        assertFalse(unchecked.isChecked)

        state = PreLabCanvasReducer.toggleShowGrid(state)
        assertFalse(state.showGrid)
    }

    @Test
    fun standardSynthesisTemplate_producesCompleteNonOverlappingLayout() {
        val state = PreLabCanvasReducer.applyStandardSynthesisTemplate(
            PreLabUiState(),
            templateTitle = "Suzuki Coupling"
        )
        val elements = state.elements

        assertTrue(elements.any { it is PreLabElement.TextBoxElement })
        assertTrue(elements.any { it is PreLabElement.SafetyBadgeElement })
        assertTrue(elements.any { it is PreLabElement.ReagentTableElement })
        assertTrue(elements.count { it is PreLabElement.StepCardElement } == 4)
        assertTrue(elements.count { it is PreLabElement.ArrowConnectorElement } == 3)

        // All elements sit cleanly within canvas bounds
        for (el in elements) {
            assertTrue("x out of bounds for ${el.id}", el.x >= 0f)
            assertTrue("y out of bounds for ${el.id}", el.y >= 0f)
            assertTrue(
                "right out of bounds for ${el.id}",
                el.x + el.width <= PreLabCanvasDefaults.CANVAS_WIDTH + 0.1f
            )
            assertTrue(
                "bottom out of bounds for ${el.id}",
                el.y + el.height <= PreLabCanvasDefaults.CANVAS_HEIGHT + 0.1f
            )
        }

        // Step cards must not overlap each other
        val steps = elements.filterIsInstance<PreLabElement.StepCardElement>()
        for (i in steps.indices) {
            for (j in i + 1 until steps.size) {
                val a = steps[i]
                val b = steps[j]
                val overlapsX = a.x < b.x + b.width && a.x + a.width > b.x
                val overlapsY = a.y < b.y + b.height && a.y + a.height > b.y
                assertFalse("Step cards ${a.id} and ${b.id} overlap", overlapsX && overlapsY)
            }
        }
    }
}
