package com.example

import com.example.data.reagents.ReagentRepository
import com.example.ui.calculators.reagentselector.ReagentNoteFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReagentNoteFormatterTest {

    private val repository = ReagentRepository()
    private val reagentsMap = repository.reagents.associateBy { it.id }

    @Test
    fun unicodeAndAsciiSearch_matchesIdentically() {
        val ascii = ReagentNoteFormatter.searchReagentsNormalized(repository.reagents, "NaBH4", null)
        val unicode = ReagentNoteFormatter.searchReagentsNormalized(repository.reagents, "NaBH₄", null)
        assertTrue("ASCII NaBH4 search should find nabh4", ascii.any { it.id == "nabh4" })
        assertTrue("Unicode NaBH₄ search should find nabh4", unicode.any { it.id == "nabh4" })
        assertEquals(ascii.map { it.id }, unicode.map { it.id })

        val lialhAscii = ReagentNoteFormatter.searchReagentsNormalized(repository.reagents, "LiAlH4", null)
        val lialhUnicode = ReagentNoteFormatter.searchReagentsNormalized(repository.reagents, "LiAlH₄", null)
        assertTrue(lialhAscii.any { it.id == "lialh4" })
        assertEquals(lialhAscii.map { it.id }, lialhUnicode.map { it.id })
    }

    @Test
    fun transformationSearch_findsByReagentFormulaUnicodeOrAscii() {
        val viaAscii = ReagentNoteFormatter.searchTransformationsNormalized(repository.transformations, "NaBH4", reagentsMap)
        val viaUnicode = ReagentNoteFormatter.searchTransformationsNormalized(repository.transformations, "NaBH₄", reagentsMap)
        assertTrue("Should find transformations using NaBH4", viaAscii.isNotEmpty())
        assertEquals(viaAscii.map { it.id }, viaUnicode.map { it.id })
    }

    @Test
    fun formatReagentProtocolNote_containsRequiredSectionsAndTimestamp() {
        val nabh4 = repository.reagents.first { it.id == "nabh4" }
        val (title, body) = ReagentNoteFormatter.formatReagentProtocolNote(
            reagent = nabh4,
            categoryLabel = "Reductant",
            timestampText = "2026-12-29 03:30"
        )
        assertTrue(title.startsWith("Reagent Protocol — "))
        assertTrue(title.contains("NaBH₄"))
        assertTrue(body.contains("MECHANISM"))
        assertTrue(body.contains("ACTIVE SPECIES"))
        assertTrue(body.contains("CHEMOSELECTIVITY"))
        assertTrue(body.contains("2026-12-29 03:30"))
    }

    @Test
    fun formatTransformationPlanNote_containsRouteAndReagents() {
        val t1 = repository.transformations.first { it.id == "t1" }
        val (title, body) = ReagentNoteFormatter.formatTransformationPlanNote(
            transformation = t1,
            reagentsMap = reagentsMap,
            timestampText = "2026-12-29 03:30"
        )
        assertTrue(title.startsWith("Synthesis — "))
        assertTrue(body.contains("→"))
        assertTrue(body.contains("1ST CHOICE REAGENTS"))
        assertTrue(body.contains("2026-12-29 03:30"))
    }

    @Test
    fun formatComparisonShareText_containsSideBySideSections() {
        val nabh4 = repository.reagents.first { it.id == "nabh4" }
        val lialh4 = repository.reagents.first { it.id == "lialh4" }
        val text = ReagentNoteFormatter.formatComparisonShareText(
            reagents = listOf(nabh4, lialh4),
            categoryLabel = { it.name }
        )
        assertTrue(text.contains("NaBH₄"))
        assertTrue(text.contains("LiAlH₄"))
        assertTrue(text.contains(" vs "))
        assertTrue(text.contains("[Reacts With]"))
        assertTrue(text.contains("[Selective Against]"))
        assertTrue(text.contains("[Safety Warnings]"))
    }
}
