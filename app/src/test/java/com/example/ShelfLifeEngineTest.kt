package com.example

import com.example.ui.calculators.physical.shelflife.ArrheniusPoint
import com.example.ui.calculators.physical.shelflife.AsapPoint
import com.example.ui.calculators.physical.shelflife.DataPoint
import com.example.ui.calculators.physical.shelflife.ExcursionSegment
import com.example.ui.calculators.physical.shelflife.KineticOrder
import com.example.ui.calculators.physical.shelflife.ShelfLifeEngine
import com.example.ui.calculators.physical.shelflife.ShelfLifePresets
import com.example.ui.calculators.physical.shelflife.StabilityDomain
import com.example.ui.calculators.physical.shelflife.TimeUnitOption
import com.example.ui.calculators.physical.shelflife.WeibullPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

class ShelfLifeEngineTest {

    @Test
    fun studentTCritical_matchesStandardTables() {
        assertEquals(6.3138, ShelfLifeEngine.tCriticalOneSided95(1), 1e-4)
        assertEquals(1.8125, ShelfLifeEngine.tCriticalOneSided95(10), 1e-4)
        assertEquals(1.6973, ShelfLifeEngine.tCriticalOneSided95(30), 1e-4)
        assertEquals(1.6706, ShelfLifeEngine.tCriticalOneSided95(60), 1e-4)
        assertTrue(ShelfLifeEngine.tCriticalOneSided95(120) in 1.64..1.67)

        assertEquals(12.7062, ShelfLifeEngine.tCriticalTwoSided95(1), 1e-4)
        assertEquals(2.2281, ShelfLifeEngine.tCriticalTwoSided95(10), 1e-4)
        assertEquals(2.0423, ShelfLifeEngine.tCriticalTwoSided95(30), 1e-4)
        assertEquals(2.0003, ShelfLifeEngine.tCriticalTwoSided95(60), 1e-4)
        assertTrue(ShelfLifeEngine.tCriticalTwoSided95(120) in 1.96..2.00)
    }

    @Test
    fun isothermal_zeroOrder_recoversExactKAndT90() {
        val c0 = 100.0
        val kTrue = 0.25
        val pts = listOf(0.0, 10.0, 20.0, 30.0, 40.0, 50.0).mapIndexed { i, t ->
            DataPoint("z$i", t, c0 - kTrue * t)
        }

        val res = ShelfLifeEngine.analyzeIsothermal(pts, specLowerValue = 90.0)
        assertEquals(KineticOrder.ZERO, res.bestOrder)

        val zeroFit = res.fits.first { it.order == KineticOrder.ZERO }
        assertTrue(zeroFit.isValid)
        assertTrue(zeroFit.isRecommended)
        assertEquals(kTrue, zeroFit.k, 1e-6)
        assertEquals(c0, zeroFit.fittedC0, 1e-6)
        assertEquals(1.0, zeroFit.rSquared, 1e-6)
        assertEquals(0.0, zeroFit.rmse, 1e-6)
        assertEquals(40.0, zeroFit.shelfLifePoint!!, 1e-4)
        assertEquals(200.0, zeroFit.halfLife!!, 1e-4)
        assertTrue(zeroFit.aicc.isFinite())
    }

    @Test
    fun isothermal_firstOrder_recoversK_t90_andIchQ1eLcb95() {
        val c0 = 100.0
        val kTrue = 0.005
        // Add small realistic noise so 95% LCB is strictly less than point t90
        val noise = listOf(0.15, -0.30, 0.25, -0.20, 0.35, -0.25, 0.10)
        val times = listOf(0.0, 5.0, 10.0, 15.0, 20.0, 25.0, 30.0)
        val pts = times.mapIndexed { i, t ->
            DataPoint("f$i", t, c0 * exp(-kTrue * t) + noise[i])
        }

        val res = ShelfLifeEngine.analyzeIsothermal(pts, specLowerValue = 90.0, isTwoSided = false)
        val fit = res.fits.first { it.order == KineticOrder.FIRST }
        assertTrue(fit.isValid)
        assertEquals(kTrue, fit.k, 5e-4)
        assertEquals(c0, fit.fittedC0, 0.6)
        assertTrue(fit.rSquared > 0.99)
        assertNotNull(fit.shelfLifePoint)
        assertNotNull(fit.shelfLifeLcb95)
        // Conservative ICH Q1E LCB must be strictly earlier than point estimate on noisy data
        assertTrue(fit.shelfLifeLcb95!! < fit.shelfLifePoint!!)
        val theoreticalT90 = ln(100.0 / 90.0) / kTrue
        assertEquals(theoreticalT90, fit.shelfLifePoint!!, 2.0)
    }

    @Test
    fun isothermal_secondOrder_recoversExactKAndT90() {
        val c0 = 100.0
        val kTrue = 0.0001
        val pts = listOf(0.0, 10.0, 20.0, 30.0, 40.0, 50.0, 60.0).mapIndexed { i, t ->
            DataPoint("s$i", t, 1.0 / ((1.0 / c0) + kTrue * t))
        }

        val res = ShelfLifeEngine.analyzeIsothermal(pts, specLowerValue = 90.0)
        assertEquals(KineticOrder.SECOND, res.bestOrder)

        val fit = res.fits.first { it.order == KineticOrder.SECOND }
        assertTrue(fit.isValid)
        assertEquals(kTrue, fit.k, 1e-8)
        assertEquals(c0, fit.fittedC0, 1e-5)
        assertEquals(1.0, fit.rSquared, 1e-6)
        val expectedT90 = (1.0 / 90.0 - 1.0 / 100.0) / kTrue
        assertEquals(expectedT90, fit.shelfLifePoint!!, 1e-3)
        assertEquals(1.0 / (kTrue * c0), fit.halfLife!!, 1e-3)
    }

    @Test
    fun isothermal_twoSidedSensorDrift_handlesUpwardAndDownwardDrift() {
        // Upward drift: S(t) = 100 + 0.1 * t, tolerance ±10% -> [90, 110]
        val noise = listOf(-0.2, 0.25, -0.15, 0.2, -0.2, 0.15)
        val times = listOf(0.0, 15.0, 30.0, 45.0, 60.0, 75.0)
        val upPts = times.mapIndexed { i, t ->
            DataPoint("u$i", t, 100.0 + 0.1 * t + noise[i])
        }

        val upRes = ShelfLifeEngine.analyzeIsothermal(
            points = upPts,
            specLowerValue = 90.0,
            specUpperValue = 110.0,
            isTwoSided = true
        )
        val zeroUp = upRes.fits.first { it.order == KineticOrder.ZERO }
        assertTrue(zeroUp.isValid)
        assertTrue(zeroUp.k < 0.0) // upward drift convention
        assertNotNull(zeroUp.shelfLifePoint)
        assertNotNull(zeroUp.shelfLifeLcb95)
        assertEquals(100.0, zeroUp.shelfLifePoint!!, 5.0)
        assertTrue(zeroUp.shelfLifeLcb95!! < zeroUp.shelfLifePoint!!)
        assertTrue(zeroUp.shelfLifeLcb95!! > 70.0)

        // Small sample fallback (N = 3, 4) should never produce NaN/Infinity
        val smallPts = listOf(
            DataPoint("m0", 0.0, 100.0),
            DataPoint("m1", 10.0, 96.0),
            DataPoint("m2", 20.0, 92.5)
        )
        val smallRes = ShelfLifeEngine.analyzeIsothermal(smallPts, specLowerValue = 90.0)
        smallRes.fits.forEach { fit ->
            assertTrue(fit.isValid)
            assertTrue(fit.aicc.isFinite())
        }

        // Non-positive value should invalidate 1st & 2nd order gracefully while keeping 0th valid
        val zeroValPts = listOf(
            DataPoint("e0", 0.0, 10.0),
            DataPoint("e1", 5.0, 5.0),
            DataPoint("e2", 10.0, 0.0)
        )
        val zeroValRes = ShelfLifeEngine.analyzeIsothermal(zeroValPts, specLowerValue = 2.0)
        assertTrue(zeroValRes.fits.first { it.order == KineticOrder.ZERO }.isValid)
        assertFalse(zeroValRes.fits.first { it.order == KineticOrder.FIRST }.isValid)
        assertFalse(zeroValRes.fits.first { it.order == KineticOrder.SECOND }.isValid)
    }

    @Test
    fun arrhenius_recoversExactEaAndStorageShelfLife() {
        val eaTrueKj = 70.0
        val lnATrue = 21.0
        val r = ShelfLifeEngine.GAS_CONSTANT_J_PER_MOL_K
        val temps = listOf(40.0, 50.0, 60.0, 70.0)
        val pts = temps.mapIndexed { i, tC ->
            val k = exp(lnATrue - (eaTrueKj * 1000.0) / (r * (tC + 273.15)))
            ArrheniusPoint("a$i", tC, k)
        }

        val res = ShelfLifeEngine.analyzeArrhenius(
            points = pts,
            storageTempC = 25.0,
            order = KineticOrder.FIRST,
            c0 = 100.0,
            specFraction = 0.90,
            rateTimeUnit = TimeUnitOption.DAYS
        )

        assertTrue(res.isValid)
        assertEquals(eaTrueKj, res.eaKjPerMol, 1e-4)
        assertEquals(eaTrueKj / ShelfLifeEngine.KJ_PER_KCAL, res.eaKcalPerMol, 1e-4)
        assertEquals(lnATrue, res.lnA, 1e-4)
        assertEquals(1.0, res.rSquared, 1e-6)
        assertEquals(0.0, res.eaStandardErrorKj!!, 1e-5)

        val expectedK25 = exp(lnATrue - (eaTrueKj * 1000.0) / (r * 298.15))
        assertEquals(expectedK25, res.kAtStorage, 1e-10)
        val expectedT90 = ln(100.0 / 90.0) / expectedK25
        assertEquals(expectedT90, res.shelfLifeDays!!, 1e-3)
        assertEquals(5, res.sensitivityTable.size)
        assertEquals(4, res.regressionPoints.size)
        assertTrue(res.effectiveQ10 in 2.3..2.7)

        // Two-stage fitting directly from TempGroupDatasets preset
        val grpRes = ShelfLifeEngine.analyzeArrheniusFromGroups(
            groups = ShelfLifePresets.pharmaAspirinHydrolysis.tempGroups,
            order = KineticOrder.FIRST,
            storageTempC = 25.0
        )
        assertTrue(grpRes.isValid)
        assertTrue(grpRes.rSquared > 0.999)
        assertTrue(grpRes.eaKjPerMol in 65.0..75.0)
    }

    @Test
    fun q10_astmF1980_exactAccelerationFactorAndCautions() {
        // 55 °C vs 25 °C with Q10 = 2.0 -> ΔT = 30 -> AF = 2^3 = 8.0
        val resPredict = ShelfLifeEngine.calculateQ10(
            q10 = 2.0,
            accelTempC = 55.0,
            storageTempC = 25.0,
            inputDurationDays = 45.0,
            domain = StabilityDomain.PHARMA,
            predictRealTimeFromAccel = true
        )
        assertTrue(resPredict.isValid)
        assertEquals(8.0, resPredict.accelerationFactor, 1e-6)
        assertEquals(360.0, resPredict.resultDurationDays, 1e-6)
        assertFalse(resPredict.isHighTempCaution)

        // Bidirectional planning mode: 360 d real-time needs 45 d at 55 °C
        val resPlan = ShelfLifeEngine.calculateQ10(
            q10 = 2.0,
            accelTempC = 55.0,
            storageTempC = 25.0,
            inputDurationDays = 360.0,
            domain = StabilityDomain.SENSOR_KIT,
            predictRealTimeFromAccel = false
        )
        assertTrue(resPlan.isValid)
        assertEquals(45.0, resPlan.resultDurationDays, 1e-6)
        // Sensor / Kit caution triggers above 45 °C
        assertTrue(resPlan.isHighTempCaution)
        assertNotNull(resPlan.cautionMessage)

        // computeQ10FromEa helper consistency
        val q10FromEa = ShelfLifeEngine.computeQ10FromEa(52.0, 25.0, 35.0)
        assertEquals(1.975, q10FromEa, 0.02)
    }

    @Test
    fun asap_recoversThreeParametersFromSyntheticGrid() {
        val lnATrue = 20.5
        val eaTrueKj = 78.0
        val bTrue = 0.032
        val r = ShelfLifeEngine.GAS_CONSTANT_J_PER_MOL_K

        val grid = listOf(
            50.0 to 30.0,
            50.0 to 65.0,
            60.0 to 40.0,
            60.0 to 75.0,
            70.0 to 35.0,
            70.0 to 80.0
        )
        val pts = grid.mapIndexed { i, (tC, rh) ->
            val k = exp(lnATrue - (eaTrueKj * 1000.0) / (r * (tC + 273.15)) + bTrue * rh)
            AsapPoint("as$i", tC, rh, k)
        }

        val res = ShelfLifeEngine.analyzeAsapRegression(
            points = pts,
            storageTempC = 25.0,
            storageRhPercent = 60.0,
            order = KineticOrder.FIRST
        )

        assertTrue(res.isValid)
        assertEquals(lnATrue, res.lnA, 1e-4)
        assertEquals(eaTrueKj, res.eaKjPerMol, 1e-4)
        assertEquals(bTrue, res.humidityCoeffB, 1e-5)
        assertEquals(1.0, res.rSquared, 1e-6)
        assertNotNull(res.shelfLifeDays)
        assertTrue(res.shelfLifeDays!! > 0.0)

        // Collinear RH values should fail gracefully
        val collinear = listOf(
            AsapPoint("c1", 50.0, 50.0, 0.001),
            AsapPoint("c2", 60.0, 50.0, 0.002),
            AsapPoint("c3", 70.0, 50.0, 0.004)
        )
        assertFalse(ShelfLifeEngine.analyzeAsapRegression(collinear).isValid)
    }

    @Test
    fun weightedMkt_matchesUsp1079AndHandlesExcursionsAndSubZero() {
        // Constant temperature returns exact same temperature for MKT and arithmetic mean
        val constant = listOf(
            ExcursionSegment("c1", 5.0, 24.0, TimeUnitOption.HOURS),
            ExcursionSegment("c2", 5.0, 2.0, TimeUnitOption.DAYS)
        )
        val constRes = ShelfLifeEngine.calculateWeightedMkt(constant, eaKjPerMol = 83.144, nominalTempC = 5.0)
        assertTrue(constRes.isValid)
        assertEquals(5.0, constRes.mktCelsius, 1e-6)
        assertEquals(5.0, constRes.arithmeticMeanCelsius, 1e-6)
        assertEquals(72.0, constRes.totalDurationHours, 1e-6)
        assertEquals(3.0, constRes.equivalentNominalDays, 1e-5)

        // Excursion elevates MKT strictly above arithmetic mean
        val excursion = ShelfLifePresets.pharmaColdChainMkt.excursionSegments
        val excRes = ShelfLifeEngine.calculateWeightedMkt(
            segments = excursion,
            eaKjPerMol = 83.144,
            nominalTempC = 5.0,
            baselineShelfLifeDays = 365.0
        )
        assertTrue(excRes.isValid)
        assertTrue(excRes.mktCelsius > excRes.arithmeticMeanCelsius)
        assertEquals(240.0, excRes.totalDurationHours, 1e-6)
        assertTrue(excRes.equivalentNominalDays > 10.0)
        assertNotNull(excRes.remainingShelfLifeDays)
        assertEquals(365.0 - excRes.equivalentNominalDays, excRes.remainingShelfLifeDays!!, 1e-6)

        // Sub-zero extreme Ea must NOT underflow to NaN/Infinity
        val ultraCold = listOf(
            ExcursionSegment("u1", -80.0, 48.0, TimeUnitOption.HOURS),
            ExcursionSegment("u2", -20.0, 2.0, TimeUnitOption.HOURS)
        )
        val coldRes = ShelfLifeEngine.calculateWeightedMkt(ultraCold, eaKjPerMol = 200.0, nominalTempC = -70.0)
        assertTrue(coldRes.isValid)
        assertTrue(coldRes.mktCelsius.isFinite())
        assertTrue(coldRes.mktCelsius > -80.0 && coldRes.mktCelsius < -20.0)
    }

    @Test
    fun labuzaWvtr_matchesAnalyticalFormulaAndCurve() {
        val ws = 100.0
        val mi = 2.0
        val mc = 5.0
        val me = 15.0
        val rhOut = 75.0
        val rhTest = 90.0
        val awI = 0.20
        val area = 0.05
        val wvtr = 1.2

        val expected = (ws * ((me - mi) / 100.0) * (rhTest / 100.0)) /
            (area * wvtr * (rhOut / 100.0 - awI)) *
            ln((me - mi) / (me - mc))

        val res = ShelfLifeEngine.calculateLabuzaWvtr(
            drySolidWeightG = ws,
            initialMoisturePct = mi,
            criticalMoisturePct = mc,
            equilibriumMoisturePct = me,
            rhOutPercent = rhOut,
            rhTestDeltaPercent = rhTest,
            initialAw = awI,
            packageAreaM2 = area,
            wvtrGPerM2Day = wvtr,
            targetShelfLifeDays = 365.0
        )

        assertTrue(res.isValid)
        assertEquals(expected, res.shelfLifeDays, 1e-6)
        assertEquals(3.0, res.criticalWaterGainGrams, 1e-6)
        assertEquals(wvtr * (expected / 365.0), res.requiredMaxWvtrForTarget!!, 1e-6)
        assertTrue(res.curvePoints.isNotEmpty())
        assertEquals(mi, res.curvePoints.first().second, 1e-6)

        // Invalid: critical moisture outside (Mi, Me)
        val invalid = ShelfLifeEngine.calculateLabuzaWvtr(
            drySolidWeightG = ws,
            initialMoisturePct = 2.0,
            criticalMoisturePct = 16.0,
            equilibriumMoisturePct = 15.0,
            rhOutPercent = rhOut,
            initialAw = awI,
            packageAreaM2 = area,
            wvtrGPerM2Day = wvtr
        )
        assertFalse(invalid.isValid)
    }

    @Test
    fun weibull_recoversBetaEtaB10B50AndSurvivalCurve() {
        val betaTrue = 2.4
        val etaTrue = 16.0
        val times = listOf(4.0, 8.0, 12.0, 16.0, 20.0, 24.0)
        val pts = times.mapIndexed { i, t ->
            val f = (1.0 - exp(-(t / etaTrue).pow(betaTrue))) * 100.0
            WeibullPoint("w$i", t, f)
        }

        val res = ShelfLifeEngine.analyzeWeibull(pts, targetFailurePercent = 50.0)
        assertTrue(res.isValid)
        assertEquals(betaTrue, res.beta, 1e-5)
        assertEquals(etaTrue, res.eta, 1e-5)
        assertEquals(1.0, res.rSquared, 1e-6)
        assertEquals("Wear-Out / Aging", res.failureModeLabel)

        val expectedB10 = etaTrue * (-ln(0.90)).pow(1.0 / betaTrue)
        val expectedB50 = etaTrue * (-ln(0.50)).pow(1.0 / betaTrue)
        assertEquals(expectedB10, res.b10, 1e-5)
        assertEquals(expectedB50, res.b50, 1e-5)
        assertEquals(expectedB50, res.tTarget!!, 1e-5)
        assertEquals(100.0, res.survivalCurve.first().second, 1e-6)
    }

    @Test
    fun microbialSpoilage_handlesMuMaxDoublingTimeAndQ10() {
        // Direct mu_max
        val resDirect = ShelfLifeEngine.calculateMicrobialSpoilage(
            n0LogCfu = 2.0,
            nMaxLogCfu = 7.0,
            lagPhase = 1.5,
            muMaxLogPerUnit = 0.5
        )
        assertTrue(resDirect.isValid)
        assertEquals(11.5, resDirect.spoilageTime, 1e-6)
        assertEquals(0.5, resDirect.effectiveGrowthRate, 1e-6)

        // Doubling time input: mu = log10(2) / td
        val td = 0.5
        val resTd = ShelfLifeEngine.calculateMicrobialSpoilage(
            n0LogCfu = 2.0,
            nMaxLogCfu = 7.0,
            lagPhase = 1.0,
            doublingTime = td
        )
        assertTrue(resTd.isValid)
        assertEquals(log10(2.0) / td, resTd.effectiveGrowthRate, 1e-6)
        assertEquals(1.0 + 5.0 / (log10(2.0) / td), resTd.spoilageTime, 1e-5)

        // Q10 = 2.0 with +10 °C shift doubles rate and halves lag & log phase
        val resShifted = ShelfLifeEngine.calculateMicrobialSpoilage(
            n0LogCfu = 2.0,
            nMaxLogCfu = 7.0,
            lagPhase = 2.0,
            muMaxLogPerUnit = 0.5,
            q10 = 2.0,
            refTempC = 4.0,
            storageTempC = 14.0
        )
        assertTrue(resShifted.isValid)
        assertEquals(1.0, resShifted.effectiveGrowthRate, 1e-6)
        assertEquals(6.0, resShifted.spoilageTime, 1e-6)
    }

    @Test
    fun allDomainPresets_produceValidFiniteOutputs() {
        assertEquals(10, ShelfLifePresets.allPresets.size)
        assertEquals(3, ShelfLifePresets.presetsForDomain(StabilityDomain.PHARMA).size)
        assertEquals(3, ShelfLifePresets.presetsForDomain(StabilityDomain.SENSOR_KIT).size)
        assertEquals(4, ShelfLifePresets.presetsForDomain(StabilityDomain.FOOD).size)

        // Verify representative presets across engines
        val aspIso = ShelfLifeEngine.analyzeIsothermal(
            ShelfLifePresets.pharmaAspirinHydrolysis.dataPoints,
            specLowerValue = 90.0
        )
        assertTrue(aspIso.bestOrder != null && aspIso.fits.all { it.isValid })

        val asap = ShelfLifeEngine.analyzeAsapRegression(ShelfLifePresets.pharmaSolidTabletAsap.asapPoints)
        assertTrue(asap.isValid && asap.rSquared > 0.99)

        val sensor = ShelfLifeEngine.analyzeIsothermal(
            ShelfLifePresets.sensorHydrogelDrift.dataPoints,
            specLowerValue = 90.0,
            specUpperValue = 110.0,
            isTwoSided = true
        )
        assertTrue(sensor.bestOrder != null && sensor.fits.first { it.isRecommended }.shelfLifeLcb95 != null)

        val wvtr = ShelfLifeEngine.calculateLabuzaWvtr(
            drySolidWeightG = ShelfLifePresets.foodDryPowderWvtr.drySolidWeightG,
            initialMoisturePct = ShelfLifePresets.foodDryPowderWvtr.initialMoisturePct,
            criticalMoisturePct = ShelfLifePresets.foodDryPowderWvtr.criticalMoisturePct,
            equilibriumMoisturePct = ShelfLifePresets.foodDryPowderWvtr.equilibriumMoisturePct,
            rhOutPercent = ShelfLifePresets.foodDryPowderWvtr.rhOutPercent,
            rhTestDeltaPercent = ShelfLifePresets.foodDryPowderWvtr.rhTestDeltaPercent,
            initialAw = ShelfLifePresets.foodDryPowderWvtr.initialAw,
            packageAreaM2 = ShelfLifePresets.foodDryPowderWvtr.packageAreaM2,
            wvtrGPerM2Day = ShelfLifePresets.foodDryPowderWvtr.wvtrGPerM2Day,
            targetShelfLifeDays = ShelfLifePresets.foodDryPowderWvtr.targetShelfLifeDays
        )
        assertTrue(wvtr.isValid && wvtr.shelfLifeDays > 0.0)

        val weibull = ShelfLifeEngine.analyzeWeibull(ShelfLifePresets.foodSensoryWeibull.weibullPoints)
        assertTrue(weibull.isValid && abs(weibull.rSquared) > 0.95)

        val micro = ShelfLifeEngine.calculateMicrobialSpoilage(
            n0LogCfu = ShelfLifePresets.foodChilledMicrobial.n0LogCfu,
            nMaxLogCfu = ShelfLifePresets.foodChilledMicrobial.nMaxLogCfu,
            lagPhase = ShelfLifePresets.foodChilledMicrobial.lagPhase,
            muMaxLogPerUnit = ShelfLifePresets.foodChilledMicrobial.growthRateLogPerUnit
        )
        assertTrue(micro.isValid && micro.spoilageTime > 0.0)
    }
}
