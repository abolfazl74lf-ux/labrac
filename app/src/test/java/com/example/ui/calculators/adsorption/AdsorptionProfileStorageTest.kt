package com.example.ui.calculators.adsorption

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdsorptionProfileStorageTest {

    @Test
    fun encodeDecodeRoundTrip_preservesAllFieldsAndSortsNewestFirst() {
        val older = AdsorptionProfileRecord(
            id = "p-old",
            title = "MB Photocatalysis pH 7",
            type = ExperimentProfileType.ADSORPTION_KINETICS,
            createdAtMillis = 1_000L,
            updatedAtMillis = 2_000L,
            volumeMlInput = "100",
            massInput = "25",
            c0Input = "20",
            kineticRows = listOf(KineticRowInput(id = "k1", timeInput = "0", measuredInput = "20")),
            pointCount = 1,
            summaryPill = "1 pt"
        )
        val newer = AdsorptionProfileRecord(
            id = "p-new",
            title = "DOX PLGA Loading",
            type = ExperimentProfileType.DRUG_LOADING,
            createdAtMillis = 3_000L,
            updatedAtMillis = 5_000L,
            drugMassUnit = DrugMassUnit.UG,
            initialDrugInput = "5000",
            carrierMassMgInput = "40",
            cachedLoadedDrugMg = 3.8,
            pointCount = 1,
            summaryPill = "EE 76.0% • DL 8.7%"
        )

        val json = AdsorptionProfileStorage.encodeProfiles(listOf(older, newer))
        val decoded = AdsorptionProfileStorage.decodeProfiles(json)

        assertEquals(2, decoded.size)
        assertEquals("p-new", decoded[0].id)
        assertEquals(DrugMassUnit.UG, decoded[0].drugMassUnit)
        assertEquals(3.8, decoded[0].cachedLoadedDrugMg!!, 1e-9)
        assertEquals("p-old", decoded[1].id)
        assertEquals(1, decoded[1].kineticRows.size)
        assertEquals("MB Photocatalysis pH 7", decoded[1].title)
    }

    @Test
    fun decodeProfiles_handlesNullBlankAndCorruptJson() {
        assertTrue(AdsorptionProfileStorage.decodeProfiles(null).isEmpty())
        assertTrue(AdsorptionProfileStorage.decodeProfiles("   ").isEmpty())
        assertTrue(AdsorptionProfileStorage.decodeProfiles("{not valid json").isEmpty())
    }

    @Test
    fun generateDefaultTitle_incrementsPerProfileType() {
        val existing = listOf(
            AdsorptionProfileRecord(title = "Adsorption Kinetics #1", type = ExperimentProfileType.ADSORPTION_KINETICS),
            AdsorptionProfileRecord(title = "Custom Isotherm", type = ExperimentProfileType.ADSORPTION_ISOTHERM),
            AdsorptionProfileRecord(title = "Adsorption Kinetics #2", type = ExperimentProfileType.ADSORPTION_KINETICS)
        )
        assertEquals(
            "Adsorption Kinetics #3",
            AdsorptionProfileStorage.generateDefaultTitle(ExperimentProfileType.ADSORPTION_KINETICS, existing)
        )
        assertEquals(
            "Adsorption Isotherm #2",
            AdsorptionProfileStorage.generateDefaultTitle(ExperimentProfileType.ADSORPTION_ISOTHERM, existing)
        )
        assertEquals(
            "Drug Release #1",
            AdsorptionProfileStorage.generateDefaultTitle(ExperimentProfileType.DRUG_RELEASE, existing)
        )
    }

    @Test
    fun profileArchiveFilter_matchesExpectedFamilies() {
        assertTrue(ProfileArchiveFilter.ADSORPTION.matches(ExperimentProfileType.ADSORPTION_KINETICS))
        assertTrue(ProfileArchiveFilter.ADSORPTION.matches(ExperimentProfileType.ADSORPTION_ISOTHERM))
        assertFalse(ProfileArchiveFilter.ADSORPTION.matches(ExperimentProfileType.DRUG_LOADING))
        assertFalse(ProfileArchiveFilter.ADSORPTION.matches(ExperimentProfileType.DRUG_RELEASE))

        assertTrue(ProfileArchiveFilter.DRUG_LOADING.matches(ExperimentProfileType.DRUG_LOADING))
        assertFalse(ProfileArchiveFilter.DRUG_LOADING.matches(ExperimentProfileType.DRUG_RELEASE))

        assertTrue(ProfileArchiveFilter.DRUG_RELEASE.matches(ExperimentProfileType.DRUG_RELEASE))
        assertFalse(ProfileArchiveFilter.DRUG_RELEASE.matches(ExperimentProfileType.DRUG_LOADING))
    }

    @Test
    fun buildSummaryPillAndSnapshot_coverEmptyAndPopulatedStates() {
        val emptyState = AdsorptionReleaseUiState()
        assertEquals(0 to "No data yet", AdsorptionProfileStorage.buildSummaryPill(emptyState, ExperimentProfileType.ADSORPTION_KINETICS))
        assertEquals(0 to "Setup needed", AdsorptionProfileStorage.buildSummaryPill(emptyState, ExperimentProfileType.DRUG_LOADING))

        val loadedState = AdsorptionReleaseUiState(
            drugRelease = DrugReleaseUiState(
                drugMassUnit = DrugMassUnit.MG,
                initialDrugInput = "5.0",
                carrierMassMgInput = "40.0",
                loadingResult = DrugLoadingResult(mLoadedMg = 3.8, eePercent = 76.0, dlPercent = 8.68)
            )
        )
        val snap = AdsorptionProfileStorage.snapshotFromState(
            id = "dl-1",
            title = "Batch A Loading",
            type = ExperimentProfileType.DRUG_LOADING,
            createdAtMillis = 100L,
            state = loadedState,
            nowMillis = 200L
        )
        assertEquals(1, snap.pointCount)
        assertNotNull(snap.cachedLoadedDrugMg)
        assertEquals(3.8, snap.cachedLoadedDrugMg!!, 1e-9)
        assertTrue(snap.summaryPill.contains("EE 76"))
        assertTrue(snap.summaryPill.contains("DL 8.7"))
    }
}
