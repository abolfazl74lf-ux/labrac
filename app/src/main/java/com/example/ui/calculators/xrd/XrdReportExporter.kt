package com.example.ui.calculators.xrd

import java.util.Locale

/**
 * Formats publication-ready plain-text & CSV reports for Android Share Sheet export
 * tailored specifically to the active tab of XRD Phase Analyzer.
 */
object XrdReportExporter {

    fun buildReport(state: XrdUiState, scherrerResult: ScherrerAnalysisResult, ciResult: CrystallinityResult?): String {
        val sampleName = state.activeProfile?.title ?: "XRD Pattern"
        val lambda = state.effectiveLambdaA
        val anodeLabel = if (state.anode == XrdAnode.CUSTOM) {
            String.format(Locale.US, "Custom (λ = %.4f Å)", lambda)
        } else {
            state.anode.displayLabel
        }

        return when (state.activeTab) {
            XrdTab.DIGITIZER_PEAKS -> buildTab1Report(sampleName, anodeLabel, lambda, state.sortedPeaks)
            XrdTab.PHASE_ID -> buildTab2Report(sampleName, anodeLabel, state)
            XrdTab.SCHERRER_WH -> buildTab3Report(sampleName, anodeLabel, state, scherrerResult, ciResult)
        }
    }

    private fun buildTab1Report(
        sampleName: String,
        anodeLabel: String,
        lambda: Double,
        peaks: List<XrdPeak>
    ): String = buildString {
        appendLine("XRD Phase Analyzer — Peak List Report")
        appendLine("Sample: $sampleName")
        appendLine("Radiation: $anodeLabel")
        appendLine("Peaks Extracted: ${peaks.size}")
        appendLine()
        appendLine("2theta_deg,d_angstrom,rel_intensity_pct,fwhm_deg")
        peaks.forEach { pk ->
            val dStr = XrdMathEngine.dSpacingAngstrom(pk.twoThetaDeg, lambda)
                ?.let { String.format(Locale.US, "%.4f", it) } ?: ""
            val fwhmStr = pk.fwhmDeg?.let { String.format(Locale.US, "%.3f", it) } ?: ""
            appendLine(
                String.format(
                    Locale.US,
                    "%.3f,%s,%.1f,%s",
                    pk.twoThetaDeg,
                    dStr,
                    pk.relIntensity,
                    fwhmStr
                )
            )
        }
    }.trimEnd()

    private fun buildTab2Report(
        sampleName: String,
        anodeLabel: String,
        state: XrdUiState
    ): String = buildString {
        appendLine("XRD Phase Analyzer — Phase ID Report")
        appendLine("Sample: $sampleName")
        appendLine("Radiation: $anodeLabel")
        appendLine(String.format(Locale.US, "Match Tolerance: ±%.2f°", state.matchToleranceDeg))
        appendLine()

        val allMatches = (state.matchResults + state.codMatchResults).distinctBy { it.phase.id }
        val accepted = allMatches.filter { it.phase.id in state.acceptedPhaseIds }
        val topCandidates = allMatches.sortedByDescending { it.scorePct }.take(5)

        if (accepted.isNotEmpty()) {
            appendLine("=== ACCEPTED PHASES (${accepted.size}) ===")
            accepted.forEach { appendPhaseBlock(it) }
            appendLine()
        }

        appendLine("=== TOP RANKED CANDIDATES ===")
        if (topCandidates.isEmpty()) {
            appendLine("No matched candidate phases for the current filters.")
        } else {
            topCandidates.forEach { appendPhaseBlock(it) }
        }
    }.trimEnd()

    private fun StringBuilder.appendPhaseBlock(result: XrdPhaseMatchResult) {
        val p = result.phase
        appendLine("${p.name} (${p.formula}) | SG: ${p.spaceGroup} | Source: ${p.source} | Match: ${result.scorePct}% (${result.matchedCount}/${result.totalInRange})")
        appendLine("ref_2theta_deg,exp_2theta_deg,delta_2theta_deg,d_angstrom,rel_intensity_pct,hkl")
        result.rows.forEach { row ->
            val expStr = row.expTwoThetaDeg?.let { String.format(Locale.US, "%.2f", it) } ?: ""
            val deltaStr = row.deltaTwoThetaDeg?.let { String.format(Locale.US, "%+.2f", it) } ?: ""
            appendLine(
                String.format(
                    Locale.US,
                    "%.2f,%s,%s,%.3f,%.0f,%s",
                    row.refTwoThetaDeg,
                    expStr,
                    deltaStr,
                    row.dSpacingA,
                    row.refIntensity,
                    row.hkl
                )
            )
        }
        appendLine()
    }

    private fun buildTab3Report(
        sampleName: String,
        anodeLabel: String,
        state: XrdUiState,
        analysis: ScherrerAnalysisResult,
        ciResult: CrystallinityResult?
    ): String = buildString {
        appendLine("XRD Phase Analyzer — Scherrer & Williamson–Hall Report")
        appendLine("Sample: $sampleName")
        appendLine("Radiation: $anodeLabel")
        appendLine(
            String.format(
                Locale.US,
                "Shape Factor K: %.2f | β_inst: %.3f° (%s)",
                state.scherrerK,
                state.betaInstDeg,
                state.broadeningModel.shortLabel
            )
        )
        appendLine()

        appendLine("=== SCHERRER SUMMARY ===")
        val meanStr = analysis.meanSizeNm?.let { String.format(Locale.US, "%.2f", it) } ?: "—"
        val sdStr = analysis.sdSizeNm?.let { String.format(Locale.US, " ± %.2f", it) } ?: ""
        appendLine("Mean Crystallite Size D: $meanStr$sdStr nm (${analysis.validCount} valid peaks)")
        analysis.meanDislocationM2?.let {
            appendLine("Mean Dislocation Density δ: ${XrdScherrerEngine.formatScientific(it)} lines/m²")
        }
        appendLine()

        appendLine("2theta_deg,fwhm_obs_deg,beta_corr_deg,D_nm,dislocation_m2,microstrain_pct")
        analysis.peakResults.forEach { pk ->
            val dStr = pk.crystalliteSizeNm?.let { String.format(Locale.US, "%.2f", it) } ?: ""
            val disStr = pk.dislocationDensityM2?.let { XrdScherrerEngine.formatScientific(it) } ?: ""
            val epsStr = pk.microstrainSingle?.let { String.format(Locale.US, "%.4f", it * 100.0) } ?: ""
            appendLine(
                String.format(
                    Locale.US,
                    "%.2f,%.3f,%.3f,%s,%s,%s",
                    pk.twoThetaDeg,
                    pk.fwhmObsDeg,
                    pk.betaCorrDeg,
                    dStr,
                    disStr,
                    epsStr
                )
            )
        }

        analysis.whResult?.let { wh ->
            appendLine()
            appendLine("=== WILLIAMSON–HALL (UDM) ===")
            appendLine(wh.equationText)
            val dWh = wh.crystalliteSizeNm?.let { String.format(Locale.US, "%.2f nm", it) } ?: "Undefined (c ≤ 0)"
            val epsPct = wh.microstrain?.let { String.format(Locale.US, "%+.4f%%", it * 100.0) } ?: "—"
            appendLine("D_WH: $dWh")
            appendLine("Microstrain ε_WH: $epsPct (R² = ${String.format(Locale.US, "%.4f", wh.rSquared)})")
            wh.warningMessage?.let { appendLine("Note: $it") }
        }

        ciResult?.let { ci ->
            appendLine()
            appendLine("=== CRYSTALLINITY INDEX ===")
            appendLine("${ci.method.label}: ${ci.summaryText}")
        }
    }.trimEnd()
}
