package com.example.ui.calculators.pka

import com.example.ui.dashboard.categories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PKaDeterminationEngineTest {

    @Test
    fun testCategoryMigration_TaskBasedTitlesAndBeerLambertMoved() {
        val solutionsCategory = categories.find { it.id == "solutions" }
        val thermoCategory = categories.find { it.id == "physical" }
        val spectroscopyCategory = categories.find { it.id == "spectroscopy" }
        val referenceCategory = categories.find { it.id == "reference" }

        assertNotNull(solutionsCategory)
        assertNotNull(thermoCategory)
        assertNotNull(spectroscopyCategory)
        assertNotNull(referenceCategory)

        assertEquals("Solutions & Buffers", solutionsCategory!!.name)
        assertEquals("Thermodynamics & Kinetics", thermoCategory!!.name)
        assertEquals("Lab References & Data", referenceCategory!!.name)

        // All 8 categories have descriptive subtitles
        assertEquals(8, categories.size)
        assertTrue(categories.all { !it.subtitle.isNullOrBlank() })

        // Solutions & Buffers has 12 tools, first item is Target pH Adjuster, and pKa Calculator is removed
        assertEquals(12, solutionsCategory.calculators.size)
        assertEquals("Target pH Adjuster", solutionsCategory.calculators.first().name)
        assertEquals("target_ph_adjuster", solutionsCategory.calculators.first().route)
        assertFalse(solutionsCategory.calculators.any { it.route == "pka" || it.name == "pKa Calculator" })

        // Thermodynamics & Kinetics now has 8 tools including Arrhenius, Eyring-Polanyi, and Kissinger
        assertEquals(8, thermoCategory.calculators.size)
        assertTrue(thermoCategory.calculators.any { it.route == "arrhenius_activation_energy" })
        assertTrue(thermoCategory.calculators.any { it.route == "eyring_polanyi_analyzer" })
        assertTrue(thermoCategory.calculators.any { it.route == "kissinger_thermal_kinetics" })
        assertFalse(thermoCategory.calculators.any { it.route == "beer_lambert" })

        assertEquals(13, spectroscopyCategory!!.calculators.size)
        assertTrue(spectroscopyCategory.calculators.any { it.route == "beer_lambert" })
        val pkaItem = spectroscopyCategory.calculators.find { it.route == "pka" }
        assertNotNull(pkaItem)
        assertEquals("pKa Calculator", pkaItem!!.name)
    }

    @Test
    fun testGetKwAtTemperature_25CelsiusIsStrictly14() {
        val (kw, pKw) = PKaDeterminationEngine.getKwAtTemperature(25.0)
        assertEquals(14.00, pKw, 0.0001)
        assertEquals(1.0e-14, kw, 1.0e-18)
    }

    @Test
    fun testAllDeterminationMethods_usePKw14ForPKbAt25C() {
        // 1. Direct pH method (0.1 M Acetic Acid, pH 2.88)
        val directRes = PKaDeterminationEngine.calcPkaFromPH(0.1, 2.88, 25.0).getOrThrow()
        assertEquals(14.00, directRes.pKw, 0.0001)
        assertEquals(14.00 - directRes.pKa, directRes.pKb, 0.0001)

        // 2. Titration Half-Point method (Veq = 20 mL, pH_half = 4.76)
        val titrationRes = PKaDeterminationEngine.calcPkaFromTitrationHalfPoint(20.0, 4.76, 25.0).getOrThrow()
        assertEquals(4.76, titrationRes.pKa, 0.0001)
        assertEquals(14.00, titrationRes.pKw, 0.0001)
        assertEquals(9.24, titrationRes.pKb, 0.0001)

        // 3. UV-Vis Spectrophotometry method
        val uvRes = PKaDeterminationEngine.calcPkaFromSpectrophotometry(7.00, 0.020, 0.850, 0.420, 25.0).getOrThrow()
        assertEquals(14.00, uvRes.pKw, 0.0001)
        assertEquals(14.00 - uvRes.pKa, uvRes.pKb, 0.0001)

        // 4. Conductometric method
        val condRes = PKaDeterminationEngine.calcPkaFromConductivity(0.01, 16.3, 390.6, 25.0).getOrThrow()
        assertEquals(14.00, condRes.pKw, 0.0001)
        assertEquals(14.00 - condRes.pKa, condRes.pKb, 0.0001)

        // 5. Thermodynamic method
        val thermoRes = PKaDeterminationEngine.calcPkaFromThermodynamics(27.15, 25.0).getOrThrow()
        assertEquals(14.00, thermoRes.pKw, 0.0001)
        assertEquals(14.00 - thermoRes.pKa, thermoRes.pKb, 0.0001)
    }

    @Test
    fun testWeakBaseDirectPH_ammoniaMatchesLiterature() {
        // 0.1 M NH3 at pH 11.13 -> pKb ~ 4.74, conjugate acid pKa ~ 9.26
        val res = PKaDeterminationEngine.calcPkaFromPH(
            initialConcentration = 0.1,
            measuredPH = 11.13,
            tempC = 25.0,
            electrolyteType = ElectrolyteType.WEAK_BASE
        ).getOrThrow()
        assertEquals(ElectrolyteType.WEAK_BASE, res.electrolyteType)
        assertEquals(4.74, res.pKb, 0.05)
        assertEquals(9.26, res.pKa, 0.05)
        assertEquals(14.00, res.pKa + res.pKb, 0.0001)
    }

    @Test
    fun testWeakAcidDiluteChargeBalance_remainsFiniteAndAppliesCorrection() {
        // Very dilute weak acid where [OH-] is significant relative to [H+]
        val res = PKaDeterminationEngine.calcPkaFromPH(
            initialConcentration = 1e-6,
            measuredPH = 6.5,
            tempC = 25.0,
            electrolyteType = ElectrolyteType.WEAK_ACID
        ).getOrThrow()
        assertTrue(res.pKa.isFinite())
        assertTrue(res.Ka.isFinite() && res.Ka > 0.0)
        assertTrue(res.waterAutoionizationSignificant)
    }

    @Test
    fun testUvVisBidirectional_acceptsReverseSlopeAndRejectsOutOfRange() {
        // Acidic lambda max: A(HA) > A(A-)
        val reverseRes = PKaDeterminationEngine.calcPkaFromSpectrophotometry(
            pH = 3.50,
            absorbanceHA = 0.920,
            absorbanceAminus = 0.120,
            absorbanceIntermediate = 0.520,
            tempC = 25.0
        ).getOrThrow()
        assertEquals(3.50, reverseRes.pKa, 0.001)
        assertEquals(50.0, reverseRes.alphaPct, 0.01)

        // Out of range fails
        assertTrue(
            PKaDeterminationEngine.calcPkaFromSpectrophotometry(3.50, 0.920, 0.120, 0.950).isFailure
        )
    }

    @Test
    fun testKappaToMolarConductivity_microAndMilliUnitsMatch() {
        val fromMicro = PKaDeterminationEngine.kappaToMolarConductivity(
            kappaValue = 163.0,
            unit = ConductivityMeterUnit.MICRO_S_CM,
            concentrationMolPerL = 0.01
        ).getOrThrow()
        val fromMilli = PKaDeterminationEngine.kappaToMolarConductivity(
            kappaValue = 0.163,
            unit = ConductivityMeterUnit.MILLI_S_CM,
            concentrationMolPerL = 0.01
        ).getOrThrow()
        assertEquals(16.3, fromMicro, 0.001)
        assertEquals(16.3, fromMilli, 0.001)
    }

    @Test
    fun testThermodynamicsFromEnthalpyAndEntropy_andUnitConversion() {
        // Acetic acid approx at 25°C: ΔH° = -0.41 kJ/mol, ΔS° = -92.4 J/(mol·K)
        val dgKj = PKaDeterminationEngine.computeDeltaGKj(-0.41, -92.4, 25.0).getOrThrow()
        assertEquals(27.14, dgKj, 0.05)
        val dgKcal = dgKj / EnergyUnit.KCAL_MOL.toKjPerMol
        assertEquals(6.49, dgKcal, 0.05)
    }

    @Test
    fun testSpeciesFractions_crossAt50PercentAtPKa() {
        val (a0, a1) = PKaDeterminationEngine.speciesFractions(pH = 4.76, pKa = 4.76)
        assertEquals(0.5, a0, 1e-6)
        assertEquals(0.5, a1, 1e-6)
    }

    @Test
    fun testClosestReferenceMatch_findsAceticAcidWithinWindow() {
        val match = PKaDeterminationEngine.findClosestReference(4.75, maxDelta = 0.5)
        assertNotNull(match)
        assertEquals("Acetic Acid", match!!.name)
        assertEquals("CH₃COOH", match.formula)
        assertEquals(null, PKaDeterminationEngine.findClosestReference(-15.0, maxDelta = 0.5))
    }
}
