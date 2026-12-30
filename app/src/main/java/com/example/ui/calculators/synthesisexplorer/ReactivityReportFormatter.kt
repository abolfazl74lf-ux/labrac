package com.example.ui.calculators.synthesisexplorer

import com.example.ui.calculators.reagentselector.formatChemicalText
import java.util.Locale

/**
 * Formats a clean plain-Unicode reactivity & chemoselectivity report for
 * Lab Notebook export and Android share sheets.
 */
object ReactivityReportFormatter {

    fun buildReport(
        title: String,
        sourceLabel: String,
        report: FullMolecularAdvisoryReport,
        selectedBundle: AdvisorySiteBundle? = null,
        timestampText: String? = null
    ): String = buildString {
        appendLine("Synthesis Explorer — Reactivity Report")
        if (!timestampText.isNullOrBlank()) {
            appendLine("Generated: $timestampText")
        }
        appendLine()
        appendLine("Molecule: $title")
        appendLine("Formula: ${report.formula}  |  MW: ${String.format(Locale.US, "%.2f", report.molarMass)} g/mol")
        if (sourceLabel.isNotBlank()) {
            appendLine("Source: $sourceLabel")
        }
        appendLine("Atoms: ${report.heavyAtomCount} heavy (${report.totalAtomCount} total)  |  Fragments: ${report.fragmentCount}")

        if (report.valenceWarnings.isNotEmpty()) {
            appendLine()
            appendLine("Drawing Check Warnings:")
            report.valenceWarnings.forEach { w ->
                appendLine("• ${formatChemicalText(w.message)}")
            }
        }

        appendLine()
        appendLine("Detected Functional Groups (${report.functionalGroups.size}):")
        if (report.functionalGroups.isEmpty()) {
            appendLine("• None detected (hydrocarbon / C–H scaffold)")
        } else {
            report.functionalGroups.forEach { g ->
                val detail = if (!g.subClass.isNullOrBlank()) " (${g.subClass})" else ""
                appendLine("• ${formatChemicalText(g.displayName)}$detail")
            }
        }

        val easPositions = report.electronicReport.easPositions
        if (report.aromaticRings.isNotEmpty() || report.michaelAcceptors.isNotEmpty()) {
            appendLine()
            appendLine("Electronic & Aromatic Profile:")
            if (report.aromaticRings.isNotEmpty()) {
                val firstEas = easPositions.firstOrNull()
                if (firstEas != null) {
                    appendLine("• Ring state: ${firstEas.ringElectronicState.label}")
                    val favored = easPositions.filter {
                        it.favoredLevel == EasFavoredLevel.MAJOR_FAVORED || it.favoredLevel == EasFavoredLevel.SNAR_FAVORED
                    }.map { it.positionLabel.ifBlank { it.favoredLevel.label } }.distinct()
                    if (favored.isNotEmpty()) {
                        appendLine("• Favored EAS/SₙAr positions: ${favored.joinToString(", ")}")
                    }
                    if (firstEas.friedelCraftsBlocked && !firstEas.friedelCraftsBlockReason.isNullOrBlank()) {
                        appendLine("• Friedel–Crafts: Blocked — ${formatChemicalText(firstEas.friedelCraftsBlockReason)}")
                    } else {
                        appendLine("• Friedel–Crafts: Eligible")
                    }
                }
            }
            report.michaelAcceptors.forEach { m ->
                appendLine("• α,β-Unsaturated ${formatChemicalText(m.ewgLabel)}: supports 1,2- vs 1,4-Michael addition")
            }
            report.conjugatedDienes.forEach { d ->
                appendLine("• ${formatChemicalText(d.note)}")
            }
        }

        report.mostAcidicProton?.let { p ->
            appendLine()
            appendLine("Most Acidic Proton:")
            appendLine("• ${formatChemicalText(p.groupLabel)} — est. pKa ${p.pkaRangeLabel}")
            appendLine("  ${formatChemicalText(p.explanation)}")
        }

        appendLine()
        if (selectedBundle != null) {
            appendLine("Selected Site Recommendations — ${formatChemicalText(selectedBundle.title)}:")
            if (!selectedBundle.subtitle.isNullOrBlank()) {
                appendLine("(${formatChemicalText(selectedBundle.subtitle)})")
            }
            appendOptionsSection(selectedBundle.options, limit = 10)
        } else {
            appendLine("Top Chemoselective Highlights:")
            val keyBundles = report.siteBundles.filter { it.options.isNotEmpty() }.take(6)
            if (keyBundles.isEmpty()) {
                appendLine("• No reaction recommendations available.")
            } else {
                keyBundles.forEach { bundle ->
                    appendLine()
                    appendLine("▸ ${formatChemicalText(bundle.title)}")
                    appendOptionsSection(bundle.options, limit = 2)
                }
            }
        }
    }.trimEnd()

    private fun StringBuilder.appendOptionsSection(
        options: List<ChemoselectivityEvaluation>,
        limit: Int
    ) {
        if (options.isEmpty()) {
            appendLine("• No registered transformations for this site.")
            return
        }
        options.take(limit).forEach { eval ->
            val opt = eval.option
            val statusIcon = when {
                eval.finalFeasibility == FeasibilityLevel.UNFAVORABLE_BLOCKED ||
                    eval.selectivityStatus == SelectivityStatus.BLOCKED_UNFAVORABLE -> "✕ Blocked"
                eval.selectivityStatus == SelectivityStatus.CAUTION_COMPETING_GROUP ||
                    eval.finalFeasibility == FeasibilityLevel.CONDITIONAL -> "⚠ Caution"
                else -> "✓ Chemoselective"
            }
            appendLine("• ${formatChemicalText(opt.title)} → ${formatChemicalText(opt.productSummary)} [$statusIcon]")
            appendLine("  Reagent: ${formatChemicalText(opt.primaryReagent)} • ${formatChemicalText(opt.conditions)}")
            if (eval.summaryNote.isNotBlank()) {
                appendLine("  Note: ${formatChemicalText(eval.summaryNote)}")
            }
            eval.protectingSuggestions.forEach { tip ->
                appendLine("  Strategy Tip: ${formatChemicalText(tip.strategyTitle)} (${formatChemicalText(tip.reagentLabel)})")
            }
        }
    }
}
