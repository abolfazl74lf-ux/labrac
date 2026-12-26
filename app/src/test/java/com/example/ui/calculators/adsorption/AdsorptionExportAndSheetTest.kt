package com.example.ui.calculators.adsorption

import com.example.ui.calculators.sheet.LabCalcSheetViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

class AdsorptionExportAndSheetTest {

    private fun sampleKineticsState(): AdsorptionReleaseUiState {
        val cal = CalibrationConfig(
            mode = InputConcentrationMode.ABSORBANCE_TO_CONC,
            selectedCurveName = "MB & <664nm>",
            slopeInput = "0.05",
            interceptInput = "0.01",
            defaultDfInput = "2.0"
        )
        val rows = listOf(
            ComputedKineticRow("1", 0.0, 0.51, 2.0, 20.0, 0.0, 0.0, true),
            ComputedKineticRow("2", 15.0, 0.36, 2.0, 14.0, 30.0, 24.0, true),
            ComputedKineticRow("3", 30.0, 0.26, 2.0, 10.0, 50.0, 40.0, true),
            ComputedKineticRow("4", 60.0, 0.16, 2.0, 6.0, 70.0, 56.0, true)
        )
        val fit = KineticsFitSummary(
            pfoDecay = PfoDecayFit(kApp = 0.0201, intercept = 0.01, halfLife = 34.48, rSquared = 0.9965, validCount = 4),
            psoAdsorption = PsoAdsorptionFit(k2 = 0.0009, qeCalc = 81.2, slope = 0.0123, intercept = 0.21, rSquared = 0.9912, validCount = 3),
            bestModel = KineticsModelType.PFO_DECAY
        )
        return AdsorptionReleaseUiState(
            activeTab = AdsorptionLabTab.ADSORPTION_DEGRADATION,
            subMode = AdsorptionSubMode.KINETICS_DEGRADATION,
            calibration = cal,
            volumeMlInput = "100",
            massInput = "25",
            massUnit = MassUnit.MG,
            concUnit = ConcUnit.MG_PER_L,
            timeUnit = TimeUnit.MIN,
            resolvedC0 = 20.0,
            computedKineticRows = rows,
            kineticsFit = fit
        )
    }

    private fun sampleIsothermState(): AdsorptionReleaseUiState {
        val rows = listOf(
            ComputedIsothermRow("1", 20.0, 5.0, 1.0, 5.0, 75.0, 60.0, true),
            ComputedIsothermRow("2", 40.0, 14.0, 1.0, 14.0, 65.0, 104.0, true),
            ComputedIsothermRow("3", 80.0, 38.0, 1.0, 38.0, 52.5, 168.0, true)
        )
        val fit = IsothermFitSummary(
            langmuir = LangmuirFit(
                qMax = 215.5,
                kL = 0.082,
                rL = 0.132,
                favorabilityLabel = "Favorable (0 < R_L < 1)",
                slope = 0.00464,
                intercept = 0.0566,
                rSquared = 0.9981,
                validCount = 3
            ),
            freundlich = FreundlichFit(kF = 31.4, invN = 0.51, n = 1.96, interceptLnKf = 3.45, rSquared = 0.9854, validCount = 3),
            bestModel = IsothermModelType.LANGMUIR
        )
        return AdsorptionReleaseUiState(
            activeTab = AdsorptionLabTab.ADSORPTION_DEGRADATION,
            subMode = AdsorptionSubMode.ISOTHERM,
            volumeMlInput = "100",
            massInput = "25",
            computedIsothermRows = rows,
            isothermFit = fit
        )
    }

    private fun sampleDrugReleaseState(): AdsorptionReleaseUiState {
        val rows = listOf(
            ComputedReleaseRow("1", 1.0, 4.0, 1.0, 4.0, 0.20, 0.20, 10.0, false, true),
            ComputedReleaseRow("2", 2.0, 8.0, 1.0, 8.0, 0.41, 0.41, 20.5, false, true),
            ComputedReleaseRow("3", 4.0, 14.0, 1.0, 14.0, 0.72, 0.72, 36.0, false, true),
            ComputedReleaseRow("4", 8.0, 20.0, 1.0, 20.0, 1.05, 1.05, 52.5, false, true)
        )
        val fit = ReleaseFitSummary(
            zeroOrder = ZeroOrderFit(k0 = 5.8, intercept = 7.2, rSquared = 0.9620, validCount = 4),
            higuchi = HiguchiFit(kH = 22.8, intercept = -12.1, rSquared = 0.9975, validCount = 4),
            korsmeyerPeppas = KorsmeyerPeppasFit(
                kKp = 0.11,
                n = 0.42,
                interceptLnK = -2.2,
                rSquared = 0.9951,
                validCount = 4,
                usedFallbackBeyond60 = false,
                mechanismLabel = "Fickian Diffusion",
                geometry = ReleaseGeometry.SPHERE
            ),
            bestModel = ReleaseModelType.HIGUCHI
        )
        return AdsorptionReleaseUiState(
            activeTab = AdsorptionLabTab.DRUG_LOADING_RELEASE,
            drugRelease = DrugReleaseUiState(
                drugMassUnit = DrugMassUnit.MG,
                releaseM0Input = "2.0",
                releaseVTotalMlInput = "50",
                releaseVSampleMlInput = "2",
                releaseTimeUnit = TimeUnit.H,
                releaseGeometry = ReleaseGeometry.SPHERE,
                loadingResult = DrugLoadingResult(eePercent = 82.5, dlPercent = 14.2),
                computedReleaseRows = rows,
                releaseFit = fit
            )
        )
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(StandardCharsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return entries
    }

    @Test
    fun tab1Kinetics_buildsFreshSheetWithSevenColumnsAndLiveFormulas() {
        val state = sampleKineticsState()
        val s1 = AdsorptionExportAndSheetBuilder.buildLabSheetSession(state, 1_700_000_000_000L)
        val s2 = AdsorptionExportAndSheetBuilder.buildLabSheetSession(state, 1_700_000_000_000L)

        assertNotEquals(s1.id, s2.id)
        assertTrue(s1.name.startsWith("Adsorption Kinetics"))
        assertEquals("Point #", s1.cellsData["A4"])
        assertEquals("Capacity q (mg/g)", s1.cellsData["G4"])
        assertEquals("=AVERAGE(G5:G8)", s1.cellsData["G9"])
        assertEquals("=MAX(F5:F8)", s1.cellsData["F10"])

        // Evaluate inside upgraded LabCalcSheetViewModel (columns A..G + MAX/MIN)
        val vm = LabCalcSheetViewModel()
        vm.loadSheet(s1)
        assertEquals("56", vm.getEvaluatedValue("G10"))
        assertEquals("70", vm.getEvaluatedValue("F10"))
        assertEquals("30", vm.getEvaluatedValue("G9"))
        // Verify MIN works on column G too
        vm.rawCells["G11"] = "=MIN(G5:G8)"
        assertEquals("0", vm.getEvaluatedValue("G11"))
    }

    @Test
    fun tab1Isotherm_buildsSevenColumnSheet() {
        val session = AdsorptionExportAndSheetBuilder.buildLabSheetSession(sampleIsothermState(), 1_700_000_000_000L)
        assertEquals("Capacity qₑ (mg/g)", session.cellsData["G4"])
        assertEquals("=MAX(G5:G7)", session.cellsData["G9"])
        assertEquals("Langmuir", session.cellsData["F2"])
    }

    @Test
    fun tab2DrugRelease_buildsSheetWithLoadingMetadataAndPeppasInfo() {
        val session = AdsorptionExportAndSheetBuilder.buildLabSheetSession(sampleDrugReleaseState(), 1_700_000_000_000L)
        assertTrue(session.name.startsWith("Drug Release"))
        assertEquals("82.5", session.cellsData["D1"])
        assertEquals("14.2", session.cellsData["F1"])
        assertEquals("0.42", session.cellsData["D3"])
        assertEquals("Fickian Diffusion", session.cellsData["F3"])
        assertEquals("Cumulative Release (%)", session.cellsData["G5"])
        assertEquals("=MAX(G6:G9)", session.cellsData["G11"])

        val vm = LabCalcSheetViewModel()
        vm.loadSheet(session)
        assertEquals("52.5", vm.getEvaluatedValue("G11"))
    }

    @Test
    fun xlsxExport_tab1Kinetics_hasValidOoxmlNumericCellsAndEscapesXml() {
        val bytes = AdsorptionExportAndSheetBuilder.buildXlsxBytes(sampleKineticsState(), 1_700_000_000_000L)
        val entries = readZipEntries(bytes)

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/_rels/workbook.xml.rels"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))

        val sheetXml = entries["xl/worksheets/sheet1.xml"]!!
        // XML escaping for "&" and "<" in selected curve name "MB & <664nm>"
        assertTrue(sheetXml.contains("MB &amp; &lt;664nm&gt;"))
        assertFalse(sheetXml.contains("MB & <664nm>"))
        // True numeric cells
        assertTrue(sheetXml.contains("t=\"n\""))
        // Complete model comparison section
        assertTrue(sheetXml.contains("Model Comparison Summary"))
        assertTrue(sheetXml.contains("Photocatalysis / PFO Decay"))
        assertTrue(sheetXml.contains("Pseudo-Second-Order (Ho &amp; McKay)"))
    }

    @Test
    fun xlsxExport_tab2DrugRelease_includesPeppasMechanismAndNumericCells() {
        val bytes = AdsorptionExportAndSheetBuilder.buildXlsxBytes(sampleDrugReleaseState(), 1_700_000_000_000L)
        val entries = readZipEntries(bytes)
        val sheetXml = entries["xl/worksheets/sheet1.xml"]!!
        assertTrue(sheetXml.contains("Fickian Diffusion"))
        assertTrue(sheetXml.contains("Higuchi (Diffusion)"))
        assertTrue(sheetXml.contains("Korsmeyer–Peppas"))
        assertTrue(sheetXml.contains("t=\"n\""))
    }

    @Test
    fun plainTextReports_containKeyParametersAndModels() {
        val kinReport = AdsorptionExportAndSheetBuilder.generatePlainTextReport(sampleKineticsState(), 1_700_000_000_000L)
        assertTrue(kinReport.contains("Kinetics / Degradation"))
        assertTrue(kinReport.contains("MB & <664nm>"))
        assertTrue(kinReport.contains("[BEST FIT]"))

        val drReport = AdsorptionExportAndSheetBuilder.generatePlainTextReport(sampleDrugReleaseState(), 1_700_000_000_000L)
        assertTrue(drReport.contains("EE%"))
        assertTrue(drReport.contains("82.5%"))
        assertTrue(drReport.contains("Fickian Diffusion"))
    }
}
