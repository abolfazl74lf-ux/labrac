package com.example.ui.calculators.adsorption

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.ui.calculators.sheet.LabSheetSession
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Self-contained exporter and Lab Calc Sheet handoff builder for Adsorption & Release Lab.
 *
 * - Builds fresh [LabSheetSession] objects (columns A..G, rows 1..30) with metadata rows,
 *   numeric data cells, and live `=AVERAGE(...)` / `=MAX(...)` summary formulas.
 * - Generates OOXML Excel (`.xlsx`) workbooks via Android's built-in [ZipOutputStream]
 *   matching the project's `PhExcelExporter` style.
 * - Generates clean UTF-8 plain text (`.txt`) scientific summary reports.
 */
object AdsorptionExportAndSheetBuilder {

    private const val LAB_SHEETS_PREFS = "lab_calc_sheets_prefs"
    private const val SAVED_SHEETS_KEY = "saved_lab_sheets_list"
    private const val MAX_SHEET_ROW = 30

    private val fileTimestampFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)

    private val sheetNameTimestampFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMM d HH:mm", Locale.US)

    private val fullTimestampFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun hasExportableData(state: AdsorptionReleaseUiState): Boolean {
        return when (state.activeTab) {
            AdsorptionLabTab.ADSORPTION_DEGRADATION -> when (state.subMode) {
                AdsorptionSubMode.KINETICS_DEGRADATION -> state.computedKineticRows.isNotEmpty()
                AdsorptionSubMode.ISOTHERM -> state.computedIsothermRows.isNotEmpty()
            }
            AdsorptionLabTab.DRUG_LOADING_RELEASE -> state.drugRelease.computedReleaseRows.isNotEmpty()
        }
    }

    fun defaultXlsxFilename(
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val prefix = when (state.activeTab) {
            AdsorptionLabTab.ADSORPTION_DEGRADATION -> when (state.subMode) {
                AdsorptionSubMode.KINETICS_DEGRADATION -> "Adsorption_Kinetics"
                AdsorptionSubMode.ISOTHERM -> "Adsorption_Isotherm"
            }
            AdsorptionLabTab.DRUG_LOADING_RELEASE -> "Drug_Release"
        }
        return "${prefix}_${fileTimestampFormat.format(Date(nowMillis))}.xlsx"
    }

    fun defaultTextFilename(
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ): String = defaultXlsxFilename(state, nowMillis).removeSuffix(".xlsx") + ".txt"

    // =========================================================================
    // Lab Calc Sheet Handoff
    // =========================================================================

    /**
     * Packages the active tab's dataset into a brand-new [LabSheetSession] using columns A..G
     * and native `=AVERAGE(...)` / `=MAX(...)` summary rows. Never overwrites existing sheets.
     */
    fun buildLabSheetSession(
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ): LabSheetSession {
        val ts = sheetNameTimestampFormat.format(Date(nowMillis))
        val cells = linkedMapOf<String, String>()
        val sheetName: String

        when (state.activeTab) {
            AdsorptionLabTab.ADSORPTION_DEGRADATION -> {
                val calLabel = calibrationSummaryLabel(state.calibration)
                if (state.subMode == AdsorptionSubMode.KINETICS_DEGRADATION) {
                    sheetName = "Adsorption Kinetics ($ts)"
                    cells["A1"] = "Mode"
                    cells["B1"] = "Kinetics / Degradation"
                    cells["C1"] = "V (mL)"
                    cells["D1"] = state.volumeMlInput.ifBlank { "—" }
                    cells["E1"] = "Mass (${state.massUnit.symbol})"
                    cells["F1"] = state.massInput.ifBlank { "—" }

                    cells["A2"] = "C₀ (${state.concUnit.symbol})"
                    cells["B2"] = state.resolvedC0?.let { plainNum(it, 4) } ?: "—"
                    cells["C2"] = "Calibration"
                    cells["D2"] = calLabel
                    cells["E2"] = "Best Model"
                    cells["F2"] = state.kineticsFit.bestModel?.shortName ?: "—"
                    cells["G2"] = state.kineticsFit.bestR2?.let { "R²=${plainNum(it, 4)}" } ?: "—"

                    cells["A4"] = "Point #"
                    cells["B4"] = "Time (${state.timeUnit.symbol})"
                    cells["C4"] = if (state.calibration.isAbsorbanceMode) "Raw Input (Aₜ)" else "Raw Input (Cₜ)"
                    cells["D4"] = "DF"
                    cells["E4"] = "Conc. C (${state.concUnit.symbol})"
                    cells["F4"] = "Removal / Deg. (%)"
                    cells["G4"] = "Capacity q (mg/g)"

                    val dataStartRow = 5
                    // Leave 2 rows at bottom for Average & Maximum summary formulas
                    val maxDataRows = (MAX_SHEET_ROW - 2) - dataStartRow + 1
                    val rows = state.computedKineticRows.take(maxDataRows)
                    rows.forEachIndexed { idx, row ->
                        val r = dataStartRow + idx
                        cells["A$r"] = (idx + 1).toString()
                        cells["B$r"] = plainNum(row.time, 4)
                        cells["C$r"] = plainNum(row.measuredValue, 4)
                        cells["D$r"] = plainNum(row.dfUsed, 3)
                        cells["E$r"] = plainNum(row.ct, 4)
                        row.removalPercent?.let { cells["F$r"] = plainNum(it, 3) }
                        row.qtMgPerG?.let { cells["G$r"] = plainNum(it, 4) }
                    }
                    if (rows.isNotEmpty()) {
                        val lastRow = dataStartRow + rows.size - 1
                        val avgRow = lastRow + 1
                        val maxRow = lastRow + 2
                        cells["A$avgRow"] = "AVG"
                        cells["B$avgRow"] = "Average"
                        cells["E$avgRow"] = "=AVERAGE(E$dataStartRow:E$lastRow)"
                        cells["F$avgRow"] = "=AVERAGE(F$dataStartRow:F$lastRow)"
                        cells["G$avgRow"] = "=AVERAGE(G$dataStartRow:G$lastRow)"

                        cells["A$maxRow"] = "MAX"
                        cells["B$maxRow"] = "Maximum"
                        cells["E$maxRow"] = "=MAX(E$dataStartRow:E$lastRow)"
                        cells["F$maxRow"] = "=MAX(F$dataStartRow:F$lastRow)"
                        cells["G$maxRow"] = "=MAX(G$dataStartRow:G$lastRow)"
                    }
                } else {
                    sheetName = "Adsorption Isotherm ($ts)"
                    cells["A1"] = "Mode"
                    cells["B1"] = "Isotherm (vs. Conc.)"
                    cells["C1"] = "V (mL)"
                    cells["D1"] = state.volumeMlInput.ifBlank { "—" }
                    cells["E1"] = "Mass (${state.massUnit.symbol})"
                    cells["F1"] = state.massInput.ifBlank { "—" }

                    cells["A2"] = "Conc. Unit"
                    cells["B2"] = state.concUnit.symbol
                    cells["C2"] = "Calibration"
                    cells["D2"] = calLabel
                    cells["E2"] = "Best Model"
                    cells["F2"] = state.isothermFit.bestModel?.shortName ?: "—"
                    cells["G2"] = state.isothermFit.bestR2?.let { "R²=${plainNum(it, 4)}" } ?: "—"

                    cells["A4"] = "Point #"
                    cells["B4"] = "Initial C₀ (${state.concUnit.symbol})"
                    cells["C4"] = if (state.calibration.isAbsorbanceMode) "Raw Input (Aₑ)" else "Raw Input (Cₑ)"
                    cells["D4"] = "DF"
                    cells["E4"] = "Conc. Cₑ (${state.concUnit.symbol})"
                    cells["F4"] = "Removal / Deg. (%)"
                    cells["G4"] = "Capacity qₑ (mg/g)"

                    val dataStartRow = 5
                    val maxDataRows = (MAX_SHEET_ROW - 2) - dataStartRow + 1
                    val rows = state.computedIsothermRows.take(maxDataRows)
                    rows.forEachIndexed { idx, row ->
                        val r = dataStartRow + idx
                        cells["A$r"] = (idx + 1).toString()
                        cells["B$r"] = plainNum(row.c0, 4)
                        cells["C$r"] = plainNum(row.measuredValue, 4)
                        cells["D$r"] = plainNum(row.dfUsed, 3)
                        cells["E$r"] = plainNum(row.ce, 4)
                        row.removalPercent?.let { cells["F$r"] = plainNum(it, 3) }
                        row.qeMgPerG?.let { cells["G$r"] = plainNum(it, 4) }
                    }
                    if (rows.isNotEmpty()) {
                        val lastRow = dataStartRow + rows.size - 1
                        val avgRow = lastRow + 1
                        val maxRow = lastRow + 2
                        cells["A$avgRow"] = "AVG"
                        cells["B$avgRow"] = "Average"
                        cells["E$avgRow"] = "=AVERAGE(E$dataStartRow:E$lastRow)"
                        cells["F$avgRow"] = "=AVERAGE(F$dataStartRow:F$lastRow)"
                        cells["G$avgRow"] = "=AVERAGE(G$dataStartRow:G$lastRow)"

                        cells["A$maxRow"] = "MAX"
                        cells["B$maxRow"] = "Maximum"
                        cells["E$maxRow"] = "=MAX(E$dataStartRow:E$lastRow)"
                        cells["F$maxRow"] = "=MAX(F$dataStartRow:F$lastRow)"
                        cells["G$maxRow"] = "=MAX(G$dataStartRow:G$lastRow)"
                    }
                }
            }

            AdsorptionLabTab.DRUG_LOADING_RELEASE -> {
                val dr = state.drugRelease
                val massSym = dr.drugMassUnit.symbol
                sheetName = "Drug Release ($ts)"
                cells["A1"] = "Mode"
                cells["B1"] = "Drug Loading & Release"
                cells["C1"] = "EE%"
                cells["D1"] = dr.loadingResult.eePercent?.let { plainNum(it, 2) } ?: "—"
                cells["E1"] = "DL%"
                cells["F1"] = dr.loadingResult.dlPercent?.let { plainNum(it, 2) } ?: "—"

                cells["A2"] = "M₀ ($massSym)"
                cells["B2"] = dr.releaseM0Input.ifBlank { "—" }
                cells["C2"] = "V_total (mL)"
                cells["D2"] = dr.releaseVTotalMlInput.ifBlank { "—" }
                cells["E2"] = "V_sample (mL)"
                cells["F2"] = dr.releaseVSampleMlInput.ifBlank { "—" }

                cells["A3"] = "Best Model"
                cells["B3"] = dr.releaseFit.bestModel?.shortName ?: "—"
                cells["C3"] = "Peppas n"
                cells["D3"] = dr.releaseFit.korsmeyerPeppas?.let { plainNum(it.n, 4) } ?: "—"
                cells["E3"] = "Mechanism"
                cells["F3"] = dr.releaseFit.korsmeyerPeppas?.mechanismLabel ?: "—"
                cells["G3"] = dr.releaseFit.bestR2?.let { "R²=${plainNum(it, 4)}" } ?: "—"

                cells["A4"] = "Calibration"
                cells["B4"] = calibrationSummaryLabel(state.calibration)

                cells["A5"] = "Point #"
                cells["B5"] = "Time (${dr.releaseTimeUnit.symbol})"
                cells["C5"] = if (state.calibration.isAbsorbanceMode) "Raw Input (Aₜ)" else "Raw Input (Cₜ)"
                cells["D5"] = "DF"
                cells["E5"] = "Conc. C (${state.concUnit.symbol})"
                cells["F5"] = "Cumulative Mass Q ($massSym)"
                cells["G5"] = "Cumulative Release (%)"

                val dataStartRow = 6
                val maxDataRows = (MAX_SHEET_ROW - 2) - dataStartRow + 1
                val rows = dr.computedReleaseRows.take(maxDataRows)
                rows.forEachIndexed { idx, row ->
                    val r = dataStartRow + idx
                    cells["A$r"] = (idx + 1).toString()
                    cells["B$r"] = plainNum(row.time, 4)
                    cells["C$r"] = plainNum(row.measuredValue, 4)
                    cells["D$r"] = plainNum(row.dfUsed, 3)
                    cells["E$r"] = plainNum(row.concMgPerL, 4)
                    cells["F$r"] = plainNum(row.cumulativeMassDisplay, 4)
                    row.releasePercent?.let { cells["G$r"] = plainNum(it, 3) }
                }
                if (rows.isNotEmpty()) {
                    val lastRow = dataStartRow + rows.size - 1
                    val avgRow = lastRow + 1
                    val maxRow = lastRow + 2
                    cells["A$avgRow"] = "AVG"
                    cells["B$avgRow"] = "Average"
                    cells["E$avgRow"] = "=AVERAGE(E$dataStartRow:E$lastRow)"
                    cells["F$avgRow"] = "=AVERAGE(F$dataStartRow:F$lastRow)"
                    cells["G$avgRow"] = "=AVERAGE(G$dataStartRow:G$lastRow)"

                    cells["A$maxRow"] = "MAX"
                    cells["B$maxRow"] = "Maximum"
                    cells["E$maxRow"] = "=MAX(E$dataStartRow:E$lastRow)"
                    cells["F$maxRow"] = "=MAX(F$dataStartRow:F$lastRow)"
                    cells["G$maxRow"] = "=MAX(G$dataStartRow:G$lastRow)"
                }
            }
        }

        return LabSheetSession(
            id = UUID.randomUUID().toString(),
            name = sheetName,
            cellsData = cells,
            lastModified = nowMillis
        )
    }

    /**
     * Persists [session] as a brand-new entry at the top of `"saved_lab_sheets_list"`
     * in `"lab_calc_sheets_prefs"` without modifying any existing sheet.
     */
    fun saveNewSheetToPrefs(context: Context, session: LabSheetSession): String {
        val prefs = context.getSharedPreferences(LAB_SHEETS_PREFS, Context.MODE_PRIVATE)
        val gson = Gson()
        val existing: List<LabSheetSession> = runCatching {
            val raw = prefs.getString(SAVED_SHEETS_KEY, null) ?: return@runCatching emptyList()
            val type = object : TypeToken<List<LabSheetSession>>() {}.type
            gson.fromJson<List<LabSheetSession>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())

        val updated = listOf(session) + existing.filter { it.id != session.id }
        prefs.edit().putString(SAVED_SHEETS_KEY, gson.toJson(updated)).apply()
        return session.id
    }

    // =========================================================================
    // Plain Text (.txt) Report Export
    // =========================================================================

    fun generatePlainTextReport(
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ): String = buildString {
        val exportTime = fullTimestampFormat.format(Date(nowMillis))
        val calLine = calibrationSummaryLabel(state.calibration)

        appendLine("LabRAC — Adsorption & Release Lab")
        appendLine("==========================================================")
        appendLine("Exported    : $exportTime")

        when (state.activeTab) {
            AdsorptionLabTab.ADSORPTION_DEGRADATION -> {
                val isKinetics = state.subMode == AdsorptionSubMode.KINETICS_DEGRADATION
                appendLine("Analysis    : ${state.subMode.fullLabel}")
                appendLine("Volume (V)  : ${state.volumeMlInput} mL")
                appendLine("Mass (m)    : ${state.massInput} ${state.massUnit.symbol}")
                appendLine("Conc. Unit  : ${state.concUnit.symbol}")
                if (isKinetics) {
                    appendLine("Initial C₀  : ${state.resolvedC0?.let { plainNum(it, 4) } ?: "—"} ${state.concUnit.symbol}")
                    appendLine("Time Unit   : ${state.timeUnit.symbol}")
                }
                appendLine("Calibration : $calLine")
                appendLine()

                if (isKinetics) {
                    appendLine("Kinetics / Degradation Data (${state.computedKineticRows.size} points)")
                    appendLine("----------------------------------------------------------")
                    appendLine("#  | t (${state.timeUnit.symbol}) | Raw     | DF   | Cₜ       | R (%)  | qₜ (mg/g)")
                    state.computedKineticRows.forEachIndexed { i, r ->
                        appendLine(
                            String.format(
                                Locale.US,
                                "%-2d | %-7s | %-7s | %-4s | %-8s | %-6s | %s",
                                i + 1,
                                plainNum(r.time, 2),
                                plainNum(r.measuredValue, 4),
                                plainNum(r.dfUsed, 2),
                                plainNum(r.ct, 3),
                                r.removalPercent?.let { plainNum(it, 2) } ?: "—",
                                r.qtMgPerG?.let { plainNum(it, 3) } ?: "—"
                            )
                        )
                    }
                    appendLine()
                    appendLine("Model Comparison Summary")
                    appendLine("----------------------------------------------------------")
                    val fit = state.kineticsFit
                    fit.pfoDecay?.let { p ->
                        val best = if (fit.bestModel == KineticsModelType.PFO_DECAY) " [BEST FIT]" else ""
                        appendLine("${KineticsModelType.PFO_DECAY.title}$best")
                        appendLine("  R² = ${AdsorptionMathEngine.formatR2(p.rSquared)} | k_app = ${plainNum(p.kApp, 5)} ${state.timeUnit.symbol}⁻¹ | t½ = ${p.halfLife?.let { "${plainNum(it, 2)} ${state.timeUnit.symbol}" } ?: "—"} | n = ${p.validCount}")
                    }
                    fit.psoAdsorption?.let { p ->
                        val best = if (fit.bestModel == KineticsModelType.PSO_ADSORPTION) " [BEST FIT]" else ""
                        appendLine("${KineticsModelType.PSO_ADSORPTION.title}$best")
                        appendLine("  R² = ${AdsorptionMathEngine.formatR2(p.rSquared)} | qₑ = ${p.qeCalc?.let { plainNum(it, 3) } ?: "—"} mg/g | k₂ = ${p.k2?.let { plainNum(it, 5) } ?: "—"} g/(mg·${state.timeUnit.symbol}) | n = ${p.validCount}")
                    }
                    fit.lagergrenPfo?.let { p ->
                        val best = if (fit.bestModel == KineticsModelType.LAGERGREN_PFO) " [BEST FIT]" else ""
                        appendLine("${KineticsModelType.LAGERGREN_PFO.title}$best")
                        appendLine("  R² = ${AdsorptionMathEngine.formatR2(p.rSquared)} | k₁ = ${plainNum(p.k1, 5)} ${state.timeUnit.symbol}⁻¹ | qₑ(exp) = ${plainNum(p.qeExp, 3)} | qₑ(calc) = ${p.qeCalc?.let { plainNum(it, 3) } ?: "—"} mg/g | n = ${p.validCount}")
                    }
                    if (!fit.hasAnyFit) appendLine("  (Insufficient valid points for model fitting)")
                } else {
                    appendLine("Isotherm Data (${state.computedIsothermRows.size} points)")
                    appendLine("----------------------------------------------------------")
                    appendLine("#  | C₀      | Raw     | DF   | Cₑ       | R (%)  | qₑ (mg/g)")
                    state.computedIsothermRows.forEachIndexed { i, r ->
                        appendLine(
                            String.format(
                                Locale.US,
                                "%-2d | %-7s | %-7s | %-4s | %-8s | %-6s | %s",
                                i + 1,
                                plainNum(r.c0, 3),
                                plainNum(r.measuredValue, 4),
                                plainNum(r.dfUsed, 2),
                                plainNum(r.ce, 3),
                                r.removalPercent?.let { plainNum(it, 2) } ?: "—",
                                r.qeMgPerG?.let { plainNum(it, 3) } ?: "—"
                            )
                        )
                    }
                    appendLine()
                    appendLine("Model Comparison Summary")
                    appendLine("----------------------------------------------------------")
                    val fit = state.isothermFit
                    fit.langmuir?.let { l ->
                        val best = if (fit.bestModel == IsothermModelType.LANGMUIR) " [BEST FIT]" else ""
                        appendLine("${IsothermModelType.LANGMUIR.title}$best")
                        appendLine("  R² = ${AdsorptionMathEngine.formatR2(l.rSquared)} | q_max = ${l.qMax?.let { plainNum(it, 3) } ?: "—"} mg/g | K_L = ${l.kL?.let { plainNum(it, 5) } ?: "—"} L/mg | R_L = ${l.rL?.let { plainNum(it, 4) } ?: "—"} (${l.favorabilityLabel})")
                    }
                    fit.freundlich?.let { f ->
                        val best = if (fit.bestModel == IsothermModelType.FREUNDLICH) " [BEST FIT]" else ""
                        appendLine("${IsothermModelType.FREUNDLICH.title}$best")
                        appendLine("  R² = ${AdsorptionMathEngine.formatR2(f.rSquared)} | K_F = ${f.kF?.let { plainNum(it, 4) } ?: "—"} | 1/n = ${plainNum(f.invN, 4)} | n = ${f.n?.let { plainNum(it, 3) } ?: "—"}")
                    }
                    if (!fit.hasAnyFit) appendLine("  (Insufficient valid points for model fitting)")
                }
            }

            AdsorptionLabTab.DRUG_LOADING_RELEASE -> {
                val dr = state.drugRelease
                val massSym = dr.drugMassUnit.symbol
                appendLine("Analysis    : Drug Loading & Cumulative Release")
                appendLine("EE%         : ${dr.loadingResult.eePercent?.let { "${plainNum(it, 2)}%" } ?: "—"}")
                appendLine("DL%         : ${dr.loadingResult.dlPercent?.let { "${plainNum(it, 2)}%" } ?: "—"} (${dr.dlDenominatorMode.shortLabel})")
                appendLine("M₀          : ${dr.releaseM0Input.ifBlank { "—" }} $massSym")
                appendLine("V_total     : ${dr.releaseVTotalMlInput.ifBlank { "—" }} mL")
                appendLine("V_sample    : ${dr.releaseVSampleMlInput.ifBlank { "—" }} mL")
                appendLine("Geometry    : ${dr.releaseGeometry.label}")
                appendLine("Calibration : $calLine")
                appendLine()
                appendLine("Cumulative Release Profile (${dr.computedReleaseRows.size} points)")
                appendLine("----------------------------------------------------------")
                appendLine("#  | t (${dr.releaseTimeUnit.symbol}) | Raw     | DF   | C (${state.concUnit.symbol}) | Q ($massSym) | Release (%)")
                dr.computedReleaseRows.forEachIndexed { i, r ->
                    appendLine(
                        String.format(
                            Locale.US,
                            "%-2d | %-7s | %-7s | %-4s | %-9s | %-8s | %s",
                            i + 1,
                            plainNum(r.time, 2),
                            plainNum(r.measuredValue, 4),
                            plainNum(r.dfUsed, 2),
                            plainNum(r.concMgPerL, 3),
                            plainNum(r.cumulativeMassDisplay, 4),
                            r.releasePercent?.let { "${plainNum(it, 2)}%" } ?: "—"
                        )
                    )
                }
                appendLine()
                appendLine("Release Model Comparison Summary")
                appendLine("----------------------------------------------------------")
                val fit = dr.releaseFit
                fit.zeroOrder?.let { zo ->
                    val best = if (fit.bestModel == ReleaseModelType.ZERO_ORDER) " [BEST FIT]" else ""
                    appendLine("${ReleaseModelType.ZERO_ORDER.title}$best")
                    appendLine("  R² = ${AdsorptionMathEngine.formatR2(zo.rSquared)} | k₀ = ${plainNum(zo.k0, 4)} %/${dr.releaseTimeUnit.symbol} | Intercept = ${plainNum(zo.intercept, 2)}% | n = ${zo.validCount}")
                }
                fit.firstOrder?.let { fo ->
                    val best = if (fit.bestModel == ReleaseModelType.FIRST_ORDER) " [BEST FIT]" else ""
                    appendLine("${ReleaseModelType.FIRST_ORDER.title}$best")
                    appendLine("  R² = ${AdsorptionMathEngine.formatR2(fo.rSquared)} | k₁ = ${plainNum(fo.k1, 5)} ${dr.releaseTimeUnit.symbol}⁻¹ | n = ${fo.validCount}")
                }
                fit.higuchi?.let { hg ->
                    val best = if (fit.bestModel == ReleaseModelType.HIGUCHI) " [BEST FIT]" else ""
                    appendLine("${ReleaseModelType.HIGUCHI.title}$best")
                    appendLine("  R² = ${AdsorptionMathEngine.formatR2(hg.rSquared)} | k_H = ${plainNum(hg.kH, 4)} %/${dr.releaseTimeUnit.symbol}^½ | Intercept = ${plainNum(hg.intercept, 2)}% | n = ${hg.validCount}")
                }
                fit.korsmeyerPeppas?.let { kp ->
                    val best = if (fit.bestModel == ReleaseModelType.KORSMEYER_PEPPAS) " [BEST FIT]" else ""
                    appendLine("${ReleaseModelType.KORSMEYER_PEPPAS.title}$best")
                    appendLine("  R² = ${AdsorptionMathEngine.formatR2(kp.rSquared)} | n = ${plainNum(kp.n, 4)} | k_KP = ${plainNum(kp.kKp, 4)} | Mechanism: ${kp.mechanismLabel}")
                }
                if (!fit.hasAnyFit) appendLine("  (Insufficient valid points for model fitting)")
            }
        }
    }

    // =========================================================================
    // OOXML Excel (.xlsx) Workbook Export
    // =========================================================================

    fun writeXlsxWorkbook(
        outputStream: OutputStream,
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val sheetTitle = when (state.activeTab) {
            AdsorptionLabTab.ADSORPTION_DEGRADATION -> when (state.subMode) {
                AdsorptionSubMode.KINETICS_DEGRADATION -> "Kinetics"
                AdsorptionSubMode.ISOTHERM -> "Isotherm"
            }
            AdsorptionLabTab.DRUG_LOADING_RELEASE -> "Drug Release"
        }
        val sheetXml = buildWorksheetXml(state, nowMillis)
        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${escapeXml(sheetTitle)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        ZipOutputStream(outputStream).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", CONTENT_TYPES_XML)
            writeZipEntry(zos, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zos, "xl/workbook.xml", workbookXml)
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            writeZipEntry(zos, "xl/styles.xml", STYLES_XML)
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    fun buildXlsxBytes(
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        writeXlsxWorkbook(baos, state, nowMillis)
        return baos.toByteArray()
    }

    fun createShareableXlsxUri(
        context: Context,
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ): Uri {
        val dir = File(context.cacheDir, "adsorption_exports").apply { mkdirs() }
        val file = File(dir, defaultXlsxFilename(state, nowMillis))
        file.outputStream().use { out -> writeXlsxWorkbook(out, state, nowMillis) }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun createShareableTextUri(
        context: Context,
        state: AdsorptionReleaseUiState,
        nowMillis: Long = System.currentTimeMillis()
    ): Uri {
        val dir = File(context.cacheDir, "adsorption_exports").apply { mkdirs() }
        val file = File(dir, defaultTextFilename(state, nowMillis))
        file.writeText(generatePlainTextReport(state, nowMillis), StandardCharsets.UTF_8)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun buildWorksheetXml(
        state: AdsorptionReleaseUiState,
        nowMillis: Long
    ): String {
        val rows = StringBuilder()
        var r = 1

        fun addKvRow(label: String, value: String) {
            rows.append("<row r=\"$r\">")
            rows.append(inlineStrCell(r, 0, label, styleId = 4))
            rows.append(inlineStrCell(r, 1, value, styleId = 0))
            rows.append("</row>")
            r++
        }

        fun addHeaderRow(headers: List<String>) {
            rows.append("<row r=\"$r\">")
            headers.forEachIndexed { c, h -> rows.append(inlineStrCell(r, c, h, styleId = 2)) }
            rows.append("</row>")
            r++
        }

        fun addBlankRow() {
            r++
        }

        // Title
        rows.append("<row r=\"$r\">")
        rows.append(inlineStrCell(r, 0, "LabRAC — Adsorption & Release Lab", styleId = 1))
        rows.append("</row>")
        r++
        addKvRow("Exported", fullTimestampFormat.format(Date(nowMillis)))
        addKvRow("Calibration", calibrationSummaryLabel(state.calibration))

        when (state.activeTab) {
            AdsorptionLabTab.ADSORPTION_DEGRADATION -> {
                val isKinetics = state.subMode == AdsorptionSubMode.KINETICS_DEGRADATION
                addKvRow("Mode", state.subMode.fullLabel)
                addKvRow("Volume V (mL)", state.volumeMlInput.ifBlank { "—" })
                addKvRow("Mass m (${state.massUnit.symbol})", state.massInput.ifBlank { "—" })
                addKvRow("Conc. Unit", state.concUnit.symbol)
                if (isKinetics) {
                    addKvRow("Initial C₀ (${state.concUnit.symbol})", state.resolvedC0?.let { plainNum(it, 4) } ?: "—")
                    addKvRow("Time Unit", state.timeUnit.symbol)
                }
                addBlankRow()

                if (isKinetics) {
                    addHeaderRow(
                        listOf(
                            "Point #",
                            "Time (${state.timeUnit.symbol})",
                            if (state.calibration.isAbsorbanceMode) "Raw Input (Aₜ)" else "Raw Input (Cₜ)",
                            "DF",
                            "Conc. Cₜ (${state.concUnit.symbol})",
                            "Removal / Deg. (%)",
                            "Capacity qₜ (mg/g)"
                        )
                    )
                    state.computedKineticRows.forEachIndexed { idx, item ->
                        rows.append("<row r=\"$r\">")
                        rows.append(numericCell(r, 0, (idx + 1).toDouble(), styleId = 5))
                        rows.append(numericCell(r, 1, item.time, styleId = 3))
                        rows.append(numericCell(r, 2, item.measuredValue, styleId = 6))
                        rows.append(numericCell(r, 3, item.dfUsed, styleId = 3))
                        rows.append(numericCell(r, 4, item.ct, styleId = 6))
                        rows.append(item.removalPercent?.let { numericCell(r, 5, it, styleId = 3) } ?: inlineStrCell(r, 5, "—", 0))
                        rows.append(item.qtMgPerG?.let { numericCell(r, 6, it, styleId = 6) } ?: inlineStrCell(r, 6, "—", 0))
                        rows.append("</row>")
                        r++
                    }

                    addBlankRow()
                    rows.append("<row r=\"$r\">${inlineStrCell(r, 0, "Model Comparison Summary", styleId = 1)}</row>")
                    r++
                    addHeaderRow(listOf("Model", "R²", "Best Fit", "Rate / Key Param", "Secondary Param", "Points (n)"))
                    val fit = state.kineticsFit
                    fit.pfoDecay?.let { p ->
                        rows.append("<row r=\"$r\">")
                        rows.append(inlineStrCell(r, 0, KineticsModelType.PFO_DECAY.title, 0))
                        rows.append(numericCell(r, 1, p.rSquared, 6))
                        rows.append(inlineStrCell(r, 2, if (fit.bestModel == KineticsModelType.PFO_DECAY) "Yes" else "No", 0))
                        rows.append(inlineStrCell(r, 3, "k_app = ${plainNum(p.kApp, 5)} ${state.timeUnit.symbol}⁻¹", 0))
                        rows.append(inlineStrCell(r, 4, "t½ = ${p.halfLife?.let { "${plainNum(it, 2)} ${state.timeUnit.symbol}" } ?: "—"}", 0))
                        rows.append(numericCell(r, 5, p.validCount.toDouble(), 5))
                        rows.append("</row>")
                        r++
                    }
                    fit.psoAdsorption?.let { p ->
                        rows.append("<row r=\"$r\">")
                        rows.append(inlineStrCell(r, 0, KineticsModelType.PSO_ADSORPTION.title, 0))
                        rows.append(numericCell(r, 1, p.rSquared, 6))
                        rows.append(inlineStrCell(r, 2, if (fit.bestModel == KineticsModelType.PSO_ADSORPTION) "Yes" else "No", 0))
                        rows.append(inlineStrCell(r, 3, "k₂ = ${p.k2?.let { plainNum(it, 5) } ?: "—"} g/(mg·${state.timeUnit.symbol})", 0))
                        rows.append(inlineStrCell(r, 4, "qₑ = ${p.qeCalc?.let { plainNum(it, 3) } ?: "—"} mg/g", 0))
                        rows.append(numericCell(r, 5, p.validCount.toDouble(), 5))
                        rows.append("</row>")
                        r++
                    }
                    fit.lagergrenPfo?.let { p ->
                        rows.append("<row r=\"$r\">")
                        rows.append(inlineStrCell(r, 0, KineticsModelType.LAGERGREN_PFO.title, 0))
                        rows.append(numericCell(r, 1, p.rSquared, 6))
                        rows.append(inlineStrCell(r, 2, if (fit.bestModel == KineticsModelType.LAGERGREN_PFO) "Yes" else "No", 0))
                        rows.append(inlineStrCell(r, 3, "k₁ = ${plainNum(p.k1, 5)} ${state.timeUnit.symbol}⁻¹", 0))
                        rows.append(inlineStrCell(r, 4, "qₑ(exp)=${plainNum(p.qeExp, 3)}, qₑ(calc)=${p.qeCalc?.let { plainNum(it, 3) } ?: "—"} mg/g", 0))
                        rows.append(numericCell(r, 5, p.validCount.toDouble(), 5))
                        rows.append("</row>")
                        r++
                    }
                } else {
                    addHeaderRow(
                        listOf(
                            "Point #",
                            "Initial C₀ (${state.concUnit.symbol})",
                            if (state.calibration.isAbsorbanceMode) "Raw Input (Aₑ)" else "Raw Input (Cₑ)",
                            "DF",
                            "Conc. Cₑ (${state.concUnit.symbol})",
                            "Removal (%)",
                            "Capacity qₑ (mg/g)"
                        )
                    )
                    state.computedIsothermRows.forEachIndexed { idx, item ->
                        rows.append("<row r=\"$r\">")
                        rows.append(numericCell(r, 0, (idx + 1).toDouble(), styleId = 5))
                        rows.append(numericCell(r, 1, item.c0, styleId = 3))
                        rows.append(numericCell(r, 2, item.measuredValue, styleId = 6))
                        rows.append(numericCell(r, 3, item.dfUsed, styleId = 3))
                        rows.append(numericCell(r, 4, item.ce, styleId = 6))
                        rows.append(item.removalPercent?.let { numericCell(r, 5, it, styleId = 3) } ?: inlineStrCell(r, 5, "—", 0))
                        rows.append(item.qeMgPerG?.let { numericCell(r, 6, it, styleId = 6) } ?: inlineStrCell(r, 6, "—", 0))
                        rows.append("</row>")
                        r++
                    }

                    addBlankRow()
                    rows.append("<row r=\"$r\">${inlineStrCell(r, 0, "Model Comparison Summary", styleId = 1)}</row>")
                    r++
                    addHeaderRow(listOf("Model", "R²", "Best Fit", "Key Parameter", "Secondary Param", "Points (n)"))
                    val fit = state.isothermFit
                    fit.langmuir?.let { l ->
                        rows.append("<row r=\"$r\">")
                        rows.append(inlineStrCell(r, 0, IsothermModelType.LANGMUIR.title, 0))
                        rows.append(numericCell(r, 1, l.rSquared, 6))
                        rows.append(inlineStrCell(r, 2, if (fit.bestModel == IsothermModelType.LANGMUIR) "Yes" else "No", 0))
                        rows.append(inlineStrCell(r, 3, "q_max = ${l.qMax?.let { plainNum(it, 3) } ?: "—"} mg/g, K_L = ${l.kL?.let { plainNum(it, 5) } ?: "—"} L/mg", 0))
                        rows.append(inlineStrCell(r, 4, "R_L = ${l.rL?.let { plainNum(it, 4) } ?: "—"} (${l.favorabilityLabel})", 0))
                        rows.append(numericCell(r, 5, l.validCount.toDouble(), 5))
                        rows.append("</row>")
                        r++
                    }
                    fit.freundlich?.let { f ->
                        rows.append("<row r=\"$r\">")
                        rows.append(inlineStrCell(r, 0, IsothermModelType.FREUNDLICH.title, 0))
                        rows.append(numericCell(r, 1, f.rSquared, 6))
                        rows.append(inlineStrCell(r, 2, if (fit.bestModel == IsothermModelType.FREUNDLICH) "Yes" else "No", 0))
                        rows.append(inlineStrCell(r, 3, "K_F = ${f.kF?.let { plainNum(it, 4) } ?: "—"}", 0))
                        rows.append(inlineStrCell(r, 4, "1/n = ${plainNum(f.invN, 4)}, n = ${f.n?.let { plainNum(it, 3) } ?: "—"}", 0))
                        rows.append(numericCell(r, 5, f.validCount.toDouble(), 5))
                        rows.append("</row>")
                        r++
                    }
                }
            }

            AdsorptionLabTab.DRUG_LOADING_RELEASE -> {
                val dr = state.drugRelease
                val massSym = dr.drugMassUnit.symbol
                addKvRow("Mode", "Drug Loading & Cumulative Release")
                addKvRow("EE%", dr.loadingResult.eePercent?.let { "${plainNum(it, 2)}%" } ?: "—")
                addKvRow("DL%", dr.loadingResult.dlPercent?.let { "${plainNum(it, 2)}% (${dr.dlDenominatorMode.shortLabel})" } ?: "—")
                addKvRow("M₀ ($massSym)", dr.releaseM0Input.ifBlank { "—" })
                addKvRow("V_total (mL)", dr.releaseVTotalMlInput.ifBlank { "—" })
                addKvRow("V_sample (mL)", dr.releaseVSampleMlInput.ifBlank { "—" })
                addKvRow("Carrier Geometry", dr.releaseGeometry.label)
                addBlankRow()

                addHeaderRow(
                    listOf(
                        "Point #",
                        "Time (${dr.releaseTimeUnit.symbol})",
                        if (state.calibration.isAbsorbanceMode) "Raw Input (Aₜ)" else "Raw Input (Cₜ)",
                        "DF",
                        "Conc. C (${state.concUnit.symbol})",
                        "Cumulative Mass Q ($massSym)",
                        "Cumulative Release (%)"
                    )
                )
                dr.computedReleaseRows.forEachIndexed { idx, item ->
                    rows.append("<row r=\"$r\">")
                    rows.append(numericCell(r, 0, (idx + 1).toDouble(), styleId = 5))
                    rows.append(numericCell(r, 1, item.time, styleId = 3))
                    rows.append(numericCell(r, 2, item.measuredValue, styleId = 6))
                    rows.append(numericCell(r, 3, item.dfUsed, styleId = 3))
                    rows.append(numericCell(r, 4, item.concMgPerL, styleId = 6))
                    rows.append(numericCell(r, 5, item.cumulativeMassDisplay, styleId = 6))
                    rows.append(item.releasePercent?.let { numericCell(r, 6, it, styleId = 3) } ?: inlineStrCell(r, 6, "—", 0))
                    rows.append("</row>")
                    r++
                }

                addBlankRow()
                rows.append("<row r=\"$r\">${inlineStrCell(r, 0, "Model Comparison Summary", styleId = 1)}</row>")
                r++
                addHeaderRow(listOf("Model", "R²", "Best Fit", "Key Parameter", "Mechanism / Notes", "Points (n)"))
                val fit = dr.releaseFit
                fit.zeroOrder?.let { zo ->
                    rows.append("<row r=\"$r\">")
                    rows.append(inlineStrCell(r, 0, ReleaseModelType.ZERO_ORDER.title, 0))
                    rows.append(numericCell(r, 1, zo.rSquared, 6))
                    rows.append(inlineStrCell(r, 2, if (fit.bestModel == ReleaseModelType.ZERO_ORDER) "Yes" else "No", 0))
                    rows.append(inlineStrCell(r, 3, "k₀ = ${plainNum(zo.k0, 4)} %/${dr.releaseTimeUnit.symbol}", 0))
                    rows.append(inlineStrCell(r, 4, "Intercept = ${plainNum(zo.intercept, 2)}%", 0))
                    rows.append(numericCell(r, 5, zo.validCount.toDouble(), 5))
                    rows.append("</row>")
                    r++
                }
                fit.firstOrder?.let { fo ->
                    rows.append("<row r=\"$r\">")
                    rows.append(inlineStrCell(r, 0, ReleaseModelType.FIRST_ORDER.title, 0))
                    rows.append(numericCell(r, 1, fo.rSquared, 6))
                    rows.append(inlineStrCell(r, 2, if (fit.bestModel == ReleaseModelType.FIRST_ORDER) "Yes" else "No", 0))
                    rows.append(inlineStrCell(r, 3, "k₁ = ${plainNum(fo.k1, 5)} ${dr.releaseTimeUnit.symbol}⁻¹", 0))
                    rows.append(inlineStrCell(r, 4, "0 < F < 99.5%", 0))
                    rows.append(numericCell(r, 5, fo.validCount.toDouble(), 5))
                    rows.append("</row>")
                    r++
                }
                fit.higuchi?.let { hg ->
                    rows.append("<row r=\"$r\">")
                    rows.append(inlineStrCell(r, 0, ReleaseModelType.HIGUCHI.title, 0))
                    rows.append(numericCell(r, 1, hg.rSquared, 6))
                    rows.append(inlineStrCell(r, 2, if (fit.bestModel == ReleaseModelType.HIGUCHI) "Yes" else "No", 0))
                    rows.append(inlineStrCell(r, 3, "k_H = ${plainNum(hg.kH, 4)} %/${dr.releaseTimeUnit.symbol}^½", 0))
                    rows.append(inlineStrCell(r, 4, "Intercept = ${plainNum(hg.intercept, 2)}%", 0))
                    rows.append(numericCell(r, 5, hg.validCount.toDouble(), 5))
                    rows.append("</row>")
                    r++
                }
                fit.korsmeyerPeppas?.let { kp ->
                    rows.append("<row r=\"$r\">")
                    rows.append(inlineStrCell(r, 0, ReleaseModelType.KORSMEYER_PEPPAS.title, 0))
                    rows.append(numericCell(r, 1, kp.rSquared, 6))
                    rows.append(inlineStrCell(r, 2, if (fit.bestModel == ReleaseModelType.KORSMEYER_PEPPAS) "Yes" else "No", 0))
                    rows.append(inlineStrCell(r, 3, "n = ${plainNum(kp.n, 4)}, k_KP = ${plainNum(kp.kKp, 4)}", 0))
                    rows.append(inlineStrCell(r, 4, kp.mechanismLabel, 0))
                    rows.append(numericCell(r, 5, kp.validCount.toDouble(), 5))
                    rows.append("</row>")
                    r++
                }
            }
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <cols>
    <col min="1" max="1" width="22" customWidth="1"/>
    <col min="2" max="2" width="18" customWidth="1"/>
    <col min="3" max="3" width="18" customWidth="1"/>
    <col min="4" max="4" width="26" customWidth="1"/>
    <col min="5" max="5" width="26" customWidth="1"/>
    <col min="6" max="6" width="22" customWidth="1"/>
    <col min="7" max="7" width="22" customWidth="1"/>
  </cols>
  <sheetData>$rows</sheetData>
</worksheet>"""
    }

    internal fun calibrationSummaryLabel(cal: CalibrationConfig): String {
        if (!cal.isAbsorbanceMode) return "Direct Concentration"
        val slope = cal.slope?.let { plainNum(it, 5) } ?: "?"
        val intercept = plainNum(cal.intercept, 5)
        val sign = if (cal.intercept >= 0.0) "+" else "-"
        val absInt = plainNum(kotlin.math.abs(cal.intercept), 5)
        val prefix = cal.selectedCurveName?.let { "$it · " } ?: ""
        return "${prefix}A = ${slope}·C $sign $absInt (DF=${plainNum(cal.defaultDf, 2)})"
    }

    private fun plainNum(value: Double, decimals: Int): String {
        if (!value.isFinite()) return "0"
        val formatted = String.format(Locale.US, "%.${decimals}f", value)
        return if (formatted.contains('.')) {
            formatted.trimEnd('0').trimEnd('.')
        } else {
            formatted
        }.ifEmpty { "0" }
    }

    private fun colLetter(colIndex: Int): String = ('A' + colIndex).toString()

    private fun inlineStrCell(row: Int, col: Int, text: String, styleId: Int): String {
        val ref = "${colLetter(col)}$row"
        return "<c r=\"$ref\" t=\"inlineStr\" s=\"$styleId\"><is><t xml:space=\"preserve\">${escapeXml(text)}</t></is></c>"
    }

    private fun numericCell(row: Int, col: Int, value: Double, styleId: Int): String {
        val ref = "${colLetter(col)}$row"
        val safeVal = if (value.isFinite()) value.toString() else "0"
        return "<c r=\"$ref\" t=\"n\" s=\"$styleId\"><v>$safeVal</v></c>"
    }

    fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            val code = ch.code
            val valid = code == 0x9 || code == 0xA || code == 0xD ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (!valid) continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun writeZipEntry(zos: ZipOutputStream, entryName: String, content: String) {
        val entry = ZipEntry(entryName)
        zos.putNextEntry(entry)
        zos.write(content.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    // Style IDs:
    // 0 = Normal, 1 = Bold Title (13pt), 2 = Bold Header (purple tint),
    // 3 = Numeric 2-dec, 4 = Bold Label, 5 = Integer Centered, 6 = Numeric 4-dec
    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="2">
    <numFmt numFmtId="164" formatCode="0.00"/>
    <numFmt numFmtId="165" formatCode="0.0000"/>
  </numFmts>
  <fonts count="3">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="13"/><color rgb="FF4A148C"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF1F1F1F"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFEDE7F6"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFD1C4E9"/></left>
      <right style="thin"><color rgb="FFD1C4E9"/></right>
      <top style="thin"><color rgb="FFD1C4E9"/></top>
      <bottom style="thin"><color rgb="FFD1C4E9"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="7">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="1" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="center"/></xf>
    <xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
  </cellXfs>
</styleSheet>"""
}
