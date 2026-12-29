package com.example

import com.example.ui.calculators.molarmassgas.DumasInputStyle
import com.example.ui.calculators.molarmassgas.GasCalcMode
import com.example.ui.calculators.molarmassgas.GasCalculationOutcome
import com.example.ui.calculators.molarmassgas.GasDensityUnit
import com.example.ui.calculators.molarmassgas.GasMixtureComponent
import com.example.ui.calculators.molarmassgas.GasMixturePreset
import com.example.ui.calculators.molarmassgas.GasMolarMassEngine
import com.example.ui.calculators.molarmassgas.GasTempUnit
import com.example.ui.calculators.molarmassgas.GasVolUnit
import com.example.ui.calculators.molarmassgas.GrahamMeasureMode
import com.example.ui.calculators.molarmassgas.GrahamRefGas
import com.example.ui.calculators.molarmassgas.MassUnit
import com.example.ui.calculators.molarmassgas.PressureUnit
import com.example.ui.calculators.molarmassgas.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GasMolarMassEngineTest {

    @Test
    fun unitConversions_matchPhysicalConstants() {
        // Temperature
        assertEquals(273.15, GasTempUnit.CELSIUS.toKelvin(0.0), 1e-6)
        assertEquals(298.15, GasTempUnit.FAHRENHEIT.toKelvin(77.0), 1e-4)
        assertEquals(300.0, GasTempUnit.KELVIN.toKelvin(300.0), 1e-6)

        // Pressure -> atm
        assertEquals(1.0, 760.0 * PressureUnit.MMHG.toAtm, 1e-6)
        assertEquals(1.0, 760.0 * PressureUnit.TORR.toAtm, 1e-6)
        assertEquals(1.0, 101.325 * PressureUnit.KPA.toAtm, 1e-6)
        assertEquals(1.0, 101325.0 * PressureUnit.PA.toAtm, 1e-6)
        assertEquals(1.0, 1.01325 * PressureUnit.BAR.toAtm, 1e-6)
        assertEquals(1.0, 1013.25 * PressureUnit.MBAR.toAtm, 1e-6)
        assertEquals(1.0, 0.101325 * PressureUnit.MPA.toAtm, 1e-6)
        assertEquals(1.0, 14.69594877551345 * PressureUnit.PSI.toAtm, 1e-6)

        // Volume -> L
        assertEquals(1.0, 1000.0 * GasVolUnit.ML.toLiters, 1e-6)
        assertEquals(1.0, 1_000_000.0 * GasVolUnit.UL.toLiters, 1e-6)
        assertEquals(1000.0, 1.0 * GasVolUnit.M3.toLiters, 1e-6)
        assertEquals(28.316846592, 1.0 * GasVolUnit.FT3.toLiters, 1e-6)

        // Mass -> g
        assertEquals(1.0, 1000.0 * MassUnit.MG.toGrams, 1e-6)
        assertEquals(1000.0, 1.0 * MassUnit.KG.toGrams, 1e-6)
        assertEquals(28.349523125, 1.0 * MassUnit.OZ.toGrams, 1e-6)
        assertEquals(453.59237, 1.0 * MassUnit.LB.toGrams, 1e-5)

        // Density -> g/L
        assertEquals(1.0, 1.0 * GasDensityUnit.KG_PER_M3.toGramsPerLiter, 1e-6)
        assertEquals(1.0, 1.0 * GasDensityUnit.MG_PER_ML.toGramsPerLiter, 1e-6)
        assertEquals(1000.0, 1.0 * GasDensityUnit.G_PER_CM3.toGramsPerLiter, 1e-6)
    }

    @Test
    fun idealDumas_massAndVolume_identifiesCO2AndDerivedProperties() {
        // 1.000 mol CO2 (44.009 g) at 0 °C, 1 atm occupies 22.414 L
        val outcome = GasMolarMassEngine.calculateIdealDumas(
            inputStyle = DumasInputStyle.MASS_VOLUME,
            massStr = "44.009",
            massUnit = MassUnit.G,
            volStr = "22.414",
            volUnit = GasVolUnit.L,
            densityStr = "",
            densityUnit = GasDensityUnit.G_PER_L,
            pressureStr = "1",
            pressureUnit = PressureUnit.ATM,
            tempStr = "0",
            tempUnit = GasTempUnit.CELSIUS,
            collectedOverWater = false,
            realGasEnabled = false,
            zFactorStr = "1.0"
        )
        assertTrue(outcome is GasCalculationOutcome.Success)
        val result = (outcome as GasCalculationOutcome.Success).result
        assertEquals(GasCalcMode.IDEAL_DUMAS, result.mode)
        assertEquals(44.009, result.molarMassGPerMol, 0.05)
        assertEquals("CO₂", result.candidateMatches.first().gas.formula)

        val props = result.derivedProperties
        assertNotNull(props)
        assertEquals(1.0, props!!.moles!!, 0.002)
        assertEquals(22.414, props.molarVolumeLPerMol, 0.02)
        assertFalse(props.isLighterThanAir)
        assertTrue(props.vRmsMetersPerSec in 390.0..400.0) // CO2 at 273.15 K ≈ 393 m/s
    }

    @Test
    fun idealDumas_densityMode_computesMolarMass() {
        // O2 density at STP (0 °C, 1 atm) ≈ 1.428 g/L
        val outcome = GasMolarMassEngine.calculateIdealDumas(
            inputStyle = DumasInputStyle.DENSITY,
            massStr = "",
            massUnit = MassUnit.G,
            volStr = "",
            volUnit = GasVolUnit.L,
            densityStr = "1.428",
            densityUnit = GasDensityUnit.KG_PER_M3,
            pressureStr = "101.325",
            pressureUnit = PressureUnit.KPA,
            tempStr = "273.15",
            tempUnit = GasTempUnit.KELVIN,
            collectedOverWater = false,
            realGasEnabled = false,
            zFactorStr = "1.0"
        )
        assertTrue(outcome is GasCalculationOutcome.Success)
        val result = (outcome as GasCalculationOutcome.Success).result
        assertEquals(32.0, result.molarMassGPerMol, 0.05)
        assertEquals("O₂", result.candidateMatches.first().gas.formula)
    }

    @Test
    fun antoineWaterVaporPressure_at25C_matchesLiterature() {
        val pWaterMmHg = GasMolarMassEngine.waterVaporPressureMmHg(25.0)
        // Expected ~23.76 mmHg at 25 °C
        assertEquals(23.76, pWaterMmHg, 0.15)
    }

    @Test
    fun wetGasCorrection_subtractsWaterVaporAndValidatesTotalPressure() {
        // Dry pressure should equal 760 - ~23.76 ≈ 736.24 mmHg
        val outcome = GasMolarMassEngine.calculateIdealDumas(
            inputStyle = DumasInputStyle.MASS_VOLUME,
            massStr = "1.2",
            massUnit = MassUnit.G,
            volStr = "1.0",
            volUnit = GasVolUnit.L,
            densityStr = "",
            densityUnit = GasDensityUnit.G_PER_L,
            pressureStr = "760",
            pressureUnit = PressureUnit.MMHG,
            tempStr = "25",
            tempUnit = GasTempUnit.CELSIUS,
            collectedOverWater = true,
            realGasEnabled = false,
            zFactorStr = "1.0"
        )
        assertTrue(outcome is GasCalculationOutcome.Success)
        val res = (outcome as GasCalculationOutcome.Success).result
        assertEquals(23.76, res.waterVaporPressureMmHg!!, 0.15)
        val expectedDryAtm = (760.0 - res.waterVaporPressureMmHg!!) / 760.0
        assertEquals(expectedDryAtm, res.dryPressureAtm!!, 1e-6)

        // When P_total <= P_H2O, must show polite warning
        val lowP = GasMolarMassEngine.calculateIdealDumas(
            inputStyle = DumasInputStyle.MASS_VOLUME,
            massStr = "1.0",
            massUnit = MassUnit.G,
            volStr = "1.0",
            volUnit = GasVolUnit.L,
            densityStr = "",
            densityUnit = GasDensityUnit.G_PER_L,
            pressureStr = "20",
            pressureUnit = PressureUnit.MMHG,
            tempStr = "25",
            tempUnit = GasTempUnit.CELSIUS,
            collectedOverWater = true,
            realGasEnabled = false,
            zFactorStr = "1.0"
        )
        assertTrue(lowP is GasCalculationOutcome.Warning)
    }

    @Test
    fun realGasCorrectionZ_scalesMolarMassLinearly() {
        val ideal = GasMolarMassEngine.calculateIdealDumas(
            DumasInputStyle.MASS_VOLUME, "2.0", MassUnit.G, "1.0", GasVolUnit.L,
            "", GasDensityUnit.G_PER_L, "1", PressureUnit.ATM, "25", GasTempUnit.CELSIUS,
            collectedOverWater = false, realGasEnabled = false, zFactorStr = "1.0"
        ) as GasCalculationOutcome.Success

        val real = GasMolarMassEngine.calculateIdealDumas(
            DumasInputStyle.MASS_VOLUME, "2.0", MassUnit.G, "1.0", GasVolUnit.L,
            "", GasDensityUnit.G_PER_L, "1", PressureUnit.ATM, "25", GasTempUnit.CELSIUS,
            collectedOverWater = false, realGasEnabled = true, zFactorStr = "0.95"
        ) as GasCalculationOutcome.Success

        assertEquals(ideal.result.molarMassGPerMol * 0.95, real.result.molarMassGPerMol, 1e-6)
    }

    @Test
    fun grahamsLaw_effusionTimeAndRate_computeAccurateUnknownMolarMass() {
        // N2 (28.014) vs CO2 (44.009): t2/t1 = sqrt(44.009/28.014) ≈ 1.25338
        val timeOutcome = GasMolarMassEngine.calculateGrahamsLaw(
            measureMode = GrahamMeasureMode.TIME,
            refGas = GrahamRefGas.N2,
            customRefMassStr = "",
            refValueStr = "1.0",
            unknownValueStr = "1.25338",
            timeUnit = TimeUnit.MIN
        )
        assertTrue(timeOutcome is GasCalculationOutcome.Success)
        val timeRes = (timeOutcome as GasCalculationOutcome.Success).result
        assertEquals(44.01, timeRes.molarMassGPerMol, 0.05)
        assertEquals("CO₂", timeRes.candidateMatches.first().gas.formula)

        // He (4.0026) vs CH4 (16.043): r_He / r_CH4 ≈ 2.002
        val rateOutcome = GasMolarMassEngine.calculateGrahamsLaw(
            measureMode = GrahamMeasureMode.RATE,
            refGas = GrahamRefGas.HE,
            customRefMassStr = "",
            refValueStr = "2.002",
            unknownValueStr = "1.0",
            timeUnit = TimeUnit.S
        )
        assertTrue(rateOutcome is GasCalculationOutcome.Success)
        val rateRes = (rateOutcome as GasCalculationOutcome.Success).result
        assertEquals(16.04, rateRes.molarMassGPerMol, 0.05)
        assertEquals("CH₄", rateRes.candidateMatches.first().gas.formula)
    }

    @Test
    fun gasMixture_dryAir_matchesExpected28_97AndNormalizesFractions() {
        val dryAir = GasMolarMassEngine.calculateGasMixture(
            components = GasMixturePreset.DRY_AIR.components,
            pressureStr = "1",
            pressureUnit = PressureUnit.ATM,
            tempStr = "25",
            tempUnit = GasTempUnit.CELSIUS
        )
        assertTrue(dryAir is GasCalculationOutcome.Success)
        val res = (dryAir as GasCalculationOutcome.Success).result
        assertEquals(28.97, res.molarMassGPerMol, 0.03)
        assertFalse(res.mixtureNormalizedWarning)
        assertEquals(100.0, res.mixtureBreakdown.sumOf { it.massFractionPct }, 0.01)

        // Fractions summing to 50% should normalize cleanly with warning flag
        val nonHundred = GasMolarMassEngine.calculateGasMixture(
            components = listOf(
                GasMixtureComponent("1", "He", "4.0026", "25"),
                GasMixtureComponent("2", "N₂", "28.014", "25")
            ),
            pressureStr = "1",
            pressureUnit = PressureUnit.ATM,
            tempStr = "25",
            tempUnit = GasTempUnit.CELSIUS
        )
        assertTrue(nonHundred is GasCalculationOutcome.Success)
        val normRes = (nonHundred as GasCalculationOutcome.Success).result
        assertTrue(normRes.mixtureNormalizedWarning)
        assertEquals((4.0026 + 28.014) / 2.0, normRes.molarMassGPerMol, 0.01)
        assertTrue(normRes.derivedProperties!!.isLighterThanAir)
    }

    @Test
    fun invalidInputs_returnPoliteWarnings() {
        val belowAbsZero = GasMolarMassEngine.calculateIdealDumas(
            DumasInputStyle.MASS_VOLUME, "1", MassUnit.G, "1", GasVolUnit.L,
            "", GasDensityUnit.G_PER_L, "1", PressureUnit.ATM, "-300", GasTempUnit.CELSIUS,
            collectedOverWater = false, realGasEnabled = false, zFactorStr = "1.0"
        )
        assertTrue(belowAbsZero is GasCalculationOutcome.Warning)

        val zeroVol = GasMolarMassEngine.calculateIdealDumas(
            DumasInputStyle.MASS_VOLUME, "1", MassUnit.G, "0", GasVolUnit.L,
            "", GasDensityUnit.G_PER_L, "1", PressureUnit.ATM, "25", GasTempUnit.CELSIUS,
            collectedOverWater = false, realGasEnabled = false, zFactorStr = "1.0"
        )
        assertTrue(zeroVol is GasCalculationOutcome.Warning)
    }

    @Test
    fun buildFormattedReport_containsKeyMetadata() {
        val outcome = GasMolarMassEngine.calculateGasMixture(
            GasMixturePreset.DRY_AIR.components, "1", PressureUnit.ATM, "25", GasTempUnit.CELSIUS
        ) as GasCalculationOutcome.Success
        val report = GasMolarMassEngine.buildFormattedReport(outcome.result, true, "2026-12-29 01:50")
        assertTrue(report.contains("Molar Mass of Gas — Gas Mixture"))
        assertTrue(report.contains("2026-12-29 01:50"))
        assertTrue(report.contains("g/mol"))
        assertTrue(report.contains("Derived Gas Properties"))
    }
}
