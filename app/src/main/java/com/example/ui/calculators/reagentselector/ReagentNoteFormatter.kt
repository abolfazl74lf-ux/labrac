package com.example.ui.calculators.reagentselector

import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.ReagentCategory
import com.example.data.reagents.SyntheticTransformation

/**
 * Pure Kotlin helpers for:
 * 1. Unicode/ASCII-normalized reagent & transformation search (so "NaBH₄" == "NaBH4")
 * 2. Structured Lab Notebook protocol & synthesis plan note formatting
 * 3. Tidy text comparison table export for sharing
 */
object ReagentNoteFormatter {

    fun normalizeForSearch(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            sb.append(
                when (ch) {
                    '₀', '⁰' -> '0'
                    '₁', '¹' -> '1'
                    '₂', '²' -> '2'
                    '₃', '³' -> '3'
                    '₄', '⁴' -> '4'
                    '₅', '⁵' -> '5'
                    '₆', '⁶' -> '6'
                    '₇', '⁷' -> '7'
                    '₈', '⁸' -> '8'
                    '₉', '⁹' -> '9'
                    '⁺' -> '+'
                    '⁻', '–', '—', '−' -> '-'
                    '·' -> '.'
                    else -> ch.lowercaseChar()
                }
            )
        }
        return sb.toString().trim()
    }

    fun searchReagentsNormalized(
        reagents: List<ChemicalReagent>,
        query: String,
        category: ReagentCategory?
    ): List<ChemicalReagent> {
        val normQuery = normalizeForSearch(query)
        val compactQuery = normQuery.replace(" ", "")
        return reagents.filter { reagent ->
            val matchesCategory = category == null || reagent.category == category
            if (!matchesCategory) return@filter false
            if (normQuery.isEmpty()) return@filter true

            val fields = buildList {
                add(reagent.id)
                add(reagent.name)
                add(reagent.formula)
                reagent.commonName?.let(::add)
                add(reagent.primaryFunction)
                add(reagent.activeSpecies)
                add(reagent.reactionMechanism)
                addAll(reagent.compatibleTargetGroups)
                addAll(reagent.unreactiveGroups)
            }
            fields.any { field ->
                val normField = normalizeForSearch(field)
                normField.contains(normQuery) ||
                    (compactQuery.length >= 2 && normField.replace(" ", "").contains(compactQuery))
            }
        }
    }

    fun searchTransformationsNormalized(
        transformations: List<SyntheticTransformation>,
        query: String,
        reagentsMap: Map<String, ChemicalReagent> = emptyMap()
    ): List<SyntheticTransformation> {
        val normQuery = normalizeForSearch(query)
        if (normQuery.isEmpty()) return transformations
        val compactQuery = normQuery.replace(" ", "")
        return transformations.filter { tx ->
            val fields = buildList {
                add(tx.title)
                add(tx.sourceFunctionalGroup)
                add(tx.targetFunctionalGroup)
                add(tx.description)
                tx.recommendedReagents.forEach { choice ->
                    add(choice.reagentId)
                    reagentsMap[choice.reagentId]?.let { r ->
                        add(r.name)
                        add(r.formula)
                        r.commonName?.let(::add)
                    }
                }
            }
            fields.any { field ->
                val normField = normalizeForSearch(field)
                normField.contains(normQuery) ||
                    (compactQuery.length >= 2 && normField.replace(" ", "").contains(compactQuery))
            }
        }
    }

    /** Returns (title, body) ready for LabNote insertion. */
    fun formatReagentProtocolNote(
        reagent: ChemicalReagent,
        categoryLabel: String,
        timestampText: String
    ): Pair<String, String> {
        val name = formatChemicalText(reagent.name)
        val formula = formatChemicalText(reagent.formula)
        val title = "Reagent Protocol — $name ($formula)"
        val body = buildString {
            appendLine("Reagent Protocol — $name ($formula)")
            if (!reagent.commonName.isNullOrBlank()) {
                appendLine("Also known as: ${formatChemicalText(reagent.commonName)}")
            }
            appendLine("Category: $categoryLabel")
            appendLine("Logged: $timestampText")
            appendLine()
            appendLine("PRIMARY FUNCTION")
            appendLine(formatChemicalText(reagent.primaryFunction))
            appendLine()
            appendLine("ACTIVE SPECIES")
            appendLine(formatChemicalText(reagent.activeSpecies))
            appendLine()
            appendLine("MECHANISM")
            appendLine(formatChemicalText(reagent.reactionMechanism))

            if (reagent.recommendedSolvents.isNotEmpty() || reagent.labConditions.isNotEmpty()) {
                appendLine()
                appendLine("BENCHTOP CONDITIONS (SOLVENTS / TEMP)")
                if (reagent.recommendedSolvents.isNotEmpty()) {
                    appendLine("• Solvents: ${reagent.recommendedSolvents.joinToString(", ") { formatChemicalText(it) }}")
                }
                reagent.labConditions.forEach { cond ->
                    appendLine("• ${formatChemicalText(cond)}")
                }
            }

            val compat = ChemicalTextFormatter.splitGroupChips(reagent.compatibleTargetGroups)
            val unreact = ChemicalTextFormatter.splitGroupChips(reagent.unreactiveGroups)
            if (compat.isNotEmpty() || unreact.isNotEmpty()) {
                appendLine()
                appendLine("CHEMOSELECTIVITY")
                if (compat.isNotEmpty()) {
                    appendLine("• Reacts With: ${compat.joinToString(", ")}")
                }
                if (unreact.isNotEmpty()) {
                    appendLine("• Selective Against (Unreactive): ${unreact.joinToString(", ")}")
                }
            }

            if (reagent.keyAdvantages.isNotBlank()) {
                appendLine()
                appendLine("KEY ADVANTAGES")
                appendLine(formatChemicalText(reagent.keyAdvantages))
            }

            if (reagent.safetyHazards.isNotEmpty()) {
                appendLine()
                appendLine("SAFETY WARNINGS")
                reagent.safetyHazards.forEach { hazard ->
                    appendLine("⚠ ${formatChemicalText(hazard)}")
                }
            }
        }.trimEnd()

        return title to body
    }

    /** Returns (title, body) ready for LabNote insertion. */
    fun formatTransformationPlanNote(
        transformation: SyntheticTransformation,
        reagentsMap: Map<String, ChemicalReagent>,
        timestampText: String
    ): Pair<String, String> {
        val txTitle = formatChemicalText(transformation.title)
        val src = formatChemicalText(transformation.sourceFunctionalGroup)
        val dst = formatChemicalText(transformation.targetFunctionalGroup)
        val title = "Synthesis — $txTitle"
        val body = buildString {
            appendLine("Synthesis Plan — $txTitle")
            appendLine("Transformation: $src → $dst")
            appendLine("Logged: $timestampText")
            appendLine()
            appendLine("OVERVIEW & MECHANISM NOTES")
            appendLine(formatChemicalText(transformation.description))

            val firstChoices = transformation.recommendedReagents.filter { it.isFirstChoice }
            val alternatives = transformation.recommendedReagents.filterNot { it.isFirstChoice }

            if (firstChoices.isNotEmpty()) {
                appendLine()
                appendLine("1ST CHOICE REAGENTS")
                firstChoices.forEach { choice ->
                    val r = reagentsMap[choice.reagentId]
                    val label = r?.let { "${formatChemicalText(it.name)} (${formatChemicalText(it.formula)})" }
                        ?: choice.reagentId
                    appendLine("★ $label")
                    if (choice.recommendedConditions.isNotBlank()) {
                        appendLine("  Conditions: ${formatChemicalText(choice.recommendedConditions)}")
                    }
                    if (choice.selectivityNotes.isNotBlank()) {
                        appendLine("  Selectivity / Stereo: ${formatChemicalText(choice.selectivityNotes)}")
                    }
                }
            }

            if (alternatives.isNotEmpty()) {
                appendLine()
                appendLine("ALTERNATIVE REAGENTS")
                alternatives.forEach { choice ->
                    val r = reagentsMap[choice.reagentId]
                    val label = r?.let { "${formatChemicalText(it.name)} (${formatChemicalText(it.formula)})" }
                        ?: choice.reagentId
                    appendLine("• $label")
                    if (choice.recommendedConditions.isNotBlank()) {
                        appendLine("  Conditions: ${formatChemicalText(choice.recommendedConditions)}")
                    }
                    if (choice.selectivityNotes.isNotBlank()) {
                        appendLine("  Selectivity / Stereo: ${formatChemicalText(choice.selectivityNotes)}")
                    }
                }
            }
        }.trimEnd()

        return title to body
    }

    /** Formats a tidy text comparison table suitable for sharing or pasting into reports. */
    fun formatComparisonShareText(
        reagents: List<ChemicalReagent>,
        categoryLabel: (ReagentCategory) -> String
    ): String = buildString {
        appendLine("LabRAC — Side-by-Side Reagent Comparison")
        appendLine("========================================")
        appendLine(
            reagents.joinToString(" vs ") { r ->
                "${formatChemicalText(r.name)} (${formatChemicalText(r.formula)})"
            }
        )
        appendLine()

        fun writeRow(section: String, valueOf: (ChemicalReagent) -> String) {
            appendLine("[$section]")
            reagents.forEach { r ->
                appendLine("• ${formatChemicalText(r.formula)}: ${valueOf(r)}")
            }
            appendLine()
        }

        writeRow("Category / Role") { categoryLabel(it.category) }
        writeRow("Active Species") { formatChemicalText(it.activeSpecies) }
        writeRow("Mechanism") { formatChemicalText(it.reactionMechanism) }
        writeRow("Benchtop Conditions") { r ->
            val parts = buildList {
                if (r.recommendedSolvents.isNotEmpty()) {
                    add("Solvents: ${r.recommendedSolvents.joinToString(", ") { formatChemicalText(it) }}")
                }
                if (r.labConditions.isNotEmpty()) {
                    add(formatChemicalText(r.labConditions.first()))
                }
            }
            parts.joinToString(" | ").ifBlank { "Standard anhydrous / fume hood conditions" }
        }
        writeRow("Reacts With") { r ->
            ChemicalTextFormatter.splitGroupChips(r.compatibleTargetGroups)
                .joinToString(", ")
                .ifBlank { "—" }
        }
        writeRow("Selective Against") { r ->
            ChemicalTextFormatter.splitGroupChips(r.unreactiveGroups)
                .joinToString(", ")
                .ifBlank { "—" }
        }
        writeRow("Safety Warnings") { r ->
            r.safetyHazards.joinToString("; ") { formatChemicalText(it) }.ifBlank { "Standard PPE" }
        }
    }.trimEnd()
}
