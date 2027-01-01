package com.example

import com.example.ui.prelab.PreLabCanvasReducer
import com.example.ui.prelab.PreLabUiState
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.ui.prelab.bridge.PreLabInsertBridge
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
                width = 240f,
                height = 104f,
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

        // Safety Precaution Cards must be wide & unclipped and not overlap each other
        val safetyCards = elements.filterIsInstance<PreLabElement.SafetyBadgeElement>()
        assertEquals(3, safetyCards.size)
        for (card in safetyCards) {
            assertTrue("Safety card too narrow: ${card.width}", card.width >= 180f)
            assertTrue("Safety card too short: ${card.height}", card.height >= 88f)
            assertTrue("Safety card default precaution missing", card.resolvedNote.isNotBlank())
        }
        for (i in safetyCards.indices) {
            for (j in i + 1 until safetyCards.size) {
                val a = safetyCards[i]
                val b = safetyCards[j]
                val overlapsX = a.x < b.x + b.width && a.x + a.width > b.x
                val overlapsY = a.y < b.y + b.height && a.y + a.height > b.y
                assertFalse("Safety cards ${a.id} and ${b.id} overlap", overlapsX && overlapsY)
            }
        }
    }

    @Test
    fun incrementalDrag_supportsRepeatedMovesAndSnapsOnlyOnCommit() {
        var state = PreLabCanvasReducer.addElement(
            PreLabUiState(),
            PreLabElement.TextBoxElement(id = "t1", x = 100f, y = 100f, width = 280f, height = 80f, text = "Drag me")
        )
        val initialUndoCount = state.undoStack.size

        // Drag #1 (unaligned intermediate deltas)
        state = PreLabCanvasReducer.beginGestureSnapshot(state)
        state = PreLabCanvasReducer.moveItemBy(state, "t1", 13.4f, 7.2f)
        state = PreLabCanvasReducer.moveItemBy(state, "t1", 11.1f, 8.9f)
        // Before commit, position stays exact (no live snap jitter)
        assertEquals(124.5f, state.elements.first().x, 0.001f)
        assertEquals(116.1f, state.elements.first().y, 0.001f)
        // Commit snaps to 20-unit grid and keeps only 1 undo entry for the whole drag
        state = PreLabCanvasReducer.snapItemToGrid(state, "t1")
        state = PreLabCanvasReducer.pruneUnchangedSnapshot(state)
        assertEquals(120f, state.elements.first().x, 0.001f)
        assertEquals(120f, state.elements.first().y, 0.001f)
        assertEquals(initialUndoCount + 1, state.undoStack.size)

        // Drag #2 immediately afterward (regression test for stale-drag bug)
        state = PreLabCanvasReducer.beginGestureSnapshot(state)
        state = PreLabCanvasReducer.moveItemBy(state, "t1", 62f, -43f)
        state = PreLabCanvasReducer.snapItemToGrid(state, "t1")
        state = PreLabCanvasReducer.pruneUnchangedSnapshot(state)
        assertEquals(180f, state.elements.first().x, 0.001f)
        assertEquals(80f, state.elements.first().y, 0.001f)
        assertEquals(initialUndoCount + 2, state.undoStack.size)

        // Undo reverts cleanly to Drag #1 result
        state = PreLabCanvasReducer.undo(state)
        assertEquals(120f, state.elements.first().x, 0.001f)
        assertEquals(120f, state.elements.first().y, 0.001f)
    }

    @Test
    fun resizeAndArrowHandles_respectMinimumsAndMoveIndependently() {
        var state = PreLabCanvasReducer.addElement(
            PreLabUiState(),
            PreLabElement.SafetyBadgeElement(id = "s1", x = 100f, y = 100f, badgeType = SafetyBadgeType.OXIDIZER)
        )
        state = PreLabCanvasReducer.resizeItemBy(state, "s1", -500f, -500f)
        val safety = state.elements.first() as PreLabElement.SafetyBadgeElement
        assertEquals(PreLabCanvasReducer.MIN_SAFETY_WIDTH, safety.width, 0.001f)
        assertEquals(PreLabCanvasReducer.MIN_SAFETY_HEIGHT, safety.height, 0.001f)

        state = PreLabCanvasReducer.addElement(
            state,
            PreLabElement.ArrowConnectorElement(id = "a1", startX = 100f, startY = 200f, endX = 300f, endY = 200f)
        )
        state = PreLabCanvasReducer.moveArrowStartBy(state, "a1", -20f, 30f)
        state = PreLabCanvasReducer.moveArrowEndBy(state, "a1", 40f, -10f)
        state = PreLabCanvasReducer.moveArrowControlBy(state, "a1", 0f, -60f)

        val arrow = state.elements.last() as PreLabElement.ArrowConnectorElement
        assertEquals(80f, arrow.startX, 0.001f)
        assertEquals(230f, arrow.startY, 0.001f)
        assertEquals(340f, arrow.endX, 0.001f)
        assertEquals(190f, arrow.endY, 0.001f)
        assertEquals(ArrowStyle.CURVED, arrow.arrowStyle)
        assertTrue(arrow.hasCustomControl)
    }

    @Test
    fun canvasBounds_autoExpandInAllFourDirectionsWithoutShiftingItems() {
        var state = PreLabCanvasReducer.addElement(
            PreLabUiState(),
            PreLabElement.TextBoxElement(id = "anchor", x = 400f, y = 400f, width = 200f, height = 80f, text = "Anchor")
        )
        val startBounds = state.canvasBounds

        // Move near left & top edge (and into negative world coords)
        state = PreLabCanvasReducer.moveItemBy(state, "anchor", -450f, -450f)
        assertEquals(-50f, state.elements.first().x, 0.001f)
        assertEquals(-50f, state.elements.first().y, 0.001f)
        assertTrue("Expected left bound to expand", state.canvasBounds.left < startBounds.left)
        assertTrue("Expected top bound to expand", state.canvasBounds.top < startBounds.top)

        // Move past initial right & bottom edges
        state = PreLabCanvasReducer.moveItemBy(state, "anchor", 2500f, 3300f)
        assertTrue("Expected right bound to expand", state.canvasBounds.right > startBounds.right)
        assertTrue("Expected bottom bound to expand", state.canvasBounds.bottom > startBounds.bottom)

        val tight = PreLabCanvasDefaults.computeContentBounds(state.elements, margin = 48f)
        assertEquals(2402f, tight.left, 0.001f)
        assertEquals(3202f, tight.top, 0.001f)
    }

    @Test
    fun jsonCodec_decodesLegacyPhase1JsonGracefully() {
        val legacyJson = """
            [
              {"type":"TEXT_BOX","id":"old_tb","x":10,"y":20,"width":220,"height":60,"text":"Legacy note","isBold":false},
              {"type":"SAFETY_BADGE","id":"old_sb","x":40,"y":120,"width":140,"height":40,"badgeType":"TOXIC"},
              {"type":"ARROW_CONNECTOR","id":"old_ar","startX":10,"startY":10,"endX":110,"endY":10,"label":"","arrowStyle":"STRAIGHT"}
            ]
        """.trimIndent()
        val decoded = PreLabElementJsonCodec.decode(legacyJson)
        assertEquals(3, decoded.size)

        val tb = decoded[0] as PreLabElement.TextBoxElement
        assertEquals(14f, tb.fontSizeSp, 0.001f)

        val sb = decoded[1] as PreLabElement.SafetyBadgeElement
        assertTrue(sb.width >= 180f)
        assertTrue(sb.height >= 88f)
        assertEquals(SafetyBadgeType.TOXIC.defaultPrecaution, sb.resolvedNote)

        val ar = decoded[2] as PreLabElement.ArrowConnectorElement
        assertEquals("", ar.label)
        assertFalse(ar.hasCustomControl)
    }

    @Test
    fun estimateTextBoxHeight_growsForMultiLineBilingualText() {
        val shortH = PreLabCanvasDefaults.estimateTextBoxHeight("Short", width = 280f, fontSizeSp = 14f, isBold = false)
        val longText = "توضیحات آزمایش با جزییات کامل\nHeat mixture to 80°C under N2 for 2 hours and monitor conversion by TLC every 30 minutes until starting material disappears."
        val longH = PreLabCanvasDefaults.estimateTextBoxHeight(longText, width = 280f, fontSizeSp = 14f, isBold = false)
        assertTrue("Long bilingual text should yield taller box ($longH <= $shortH)", longH > shortH + 40f)
    }

    @Test
    fun insertBridge_roundTripsSheetContextAndResultOnce() {
        PreLabInsertBridge.clear()
        PreLabInsertBridge.prepareReturnContext(sheetId = "sheet-42", centerX = 520f, centerY = 640f)
        assertEquals("sheet-42", PreLabInsertBridge.activeSheetId)

        PreLabInsertBridge.publishResult(
            imageFilePath = "/data/user/0/pkg/files/prelab_assets/asset_123.png",
            label = "C6H6",
            sourceType = PreLabImageSource.MOLSKETCH
        )
        val first = PreLabInsertBridge.consumeResult()
        assertNotNull(first)
        assertEquals("C6H6", first!!.label)
        assertEquals(PreLabImageSource.MOLSKETCH, first.sourceType)
        assertEquals(520f, first.targetCenterX!!, 0.001f)
        assertEquals(640f, first.targetCenterY!!, 0.001f)

        // Consuming again returns null so diagrams never duplicate
        assertNull(PreLabInsertBridge.consumeResult())
        PreLabInsertBridge.clear()
    }

    @Test
    fun computeDiagramDisplaySize_preservesAspectRatio() {
        val (wideW, wideH) = PreLabAssetBridge.computeDiagramDisplaySize(1600, 800, maxWidth = 360f, maxHeight = 260f)
        assertEquals(360f, wideW, 0.01f)
        assertEquals(180f, wideH, 0.01f)

        val (tallW, tallH) = PreLabAssetBridge.computeDiagramDisplaySize(600, 1200, maxWidth = 360f, maxHeight = 260f)
        assertEquals(260f, tallH, 0.01f)
        assertEquals(130f, tallW, 0.01f)
    }

    @Test
    fun resizeImageElement_preservesAspectRatio() {
        var state = PreLabCanvasReducer.addElement(
            PreLabUiState(),
            PreLabElement.ImageElement(
                id = "img1",
                x = 100f,
                y = 100f,
                width = 300f,
                height = 150f,
                localFilePath = "/data/user/0/pkg/files/prelab_assets/asset_1.png",
                sourceType = PreLabImageSource.LABSETUP,
                caption = "Apparatus Setup"
            )
        )
        state = PreLabCanvasReducer.resizeItemBy(state, "img1", 100f, 10f)
        val resized = state.elements.first() as PreLabElement.ImageElement
        assertEquals(400f, resized.width, 0.01f)
        assertEquals(200f, resized.height, 0.01f)
    }
}
