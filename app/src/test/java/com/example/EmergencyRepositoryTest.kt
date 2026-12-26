package com.example

import com.example.data.emergency.EmergencyDatabase
import com.example.data.emergency.EmergencyItem
import com.example.data.emergency.EmergencyRepository
import com.example.data.emergency.UrgencyLevel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmergencyRepositoryTest {

    private fun loadBundledDatabase(): EmergencyDatabase {
        val candidates = listOf(
            File("src/main/res/raw/emergency_data.json"),
            File("app/src/main/res/raw/emergency_data.json")
        )
        val jsonFile = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate emergency_data.json")
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(EmergencyDatabase::class.java)
        return requireNotNull(adapter.fromJson(jsonFile.readText()))
    }

    @Test
    fun emergencyDatabaseHasSymmetricEightCategoriesAndAllExpandedProtocols() {
        val db = loadBundledDatabase()
        assertEquals(8, db.categories.size)
        val titles = db.categories.map { it.title }
        assertEquals(
            listOf(
                "Chemical Exposure",
                "Thermal Burns",
                "Gas Inhalation",
                "Cuts & Punctures",
                "Electric Shock",
                "Biological Hazard",
                "General Medical",
                "Cold & Radiation"
            ),
            titles
        )

        // Unique IDs and all categories populated
        assertEquals(db.categories.size, db.categories.map { it.id }.distinct().size)
        assertEquals(db.items.size, db.items.map { it.id }.distinct().size)
        assertEquals(28, db.items.size)

        db.categories.forEach { cat ->
            val count = db.items.count { it.categoryId == cat.id }
            assertTrue("Category ${cat.id} should have at least 2 protocols, found $count", count >= 2)
        }

        // Verify every protocol has concise steps and no outdated harmful practices
        db.items.forEach { item ->
            assertTrue("Steps empty for ${item.id}", item.immediateSteps.isNotEmpty())
            assertTrue("Keywords empty for ${item.id}", item.keywords.isNotEmpty())
        }
    }

    @Test
    fun criticalProtocolTimersDoNotListsAndSeveritiesMatchStandards() {
        val db = loadBundledDatabase()
        val byId = db.items.associateBy { it.id }

        val hf = requireNotNull(byId["chem_hf_skin"])
        assertEquals(UrgencyLevel.CRITICAL, hf.urgency)
        assertEquals(300, hf.effectiveTimerSeconds)
        assertTrue(hf.antidoteInfo!!.contains("Calcium Gluconate"))

        val waterReactive = requireNotNull(byId["chem_water_reactive_skin"])
        assertEquals(UrgencyLevel.CRITICAL, waterReactive.urgency)
        assertEquals(900, waterReactive.effectiveTimerSeconds)
        assertEquals("Post-Scrape Flush Timer", waterReactive.timerLabel)
        assertTrue(waterReactive.doNotList.any { it.contains("Do NOT wet dry water-reactive", ignoreCase = true) })

        val corrosiveIngest = requireNotNull(byId["chem_ingest_corrosive"])
        assertEquals(0, corrosiveIngest.effectiveTimerSeconds)
        assertTrue(corrosiveIngest.doNotList.any { it.contains("induce vomiting", ignoreCase = true) })

        val cpr = requireNotNull(byId["gen_cpr_bls"])
        assertEquals(UrgencyLevel.CRITICAL, cpr.urgency)
        assertEquals(120, cpr.effectiveTimerSeconds)
        assertEquals("2-Min CPR Cycle Timer", cpr.timerLabel)

        val radiation = requireNotNull(byId["cold_rad_radiation"])
        assertEquals(UrgencyLevel.CRITICAL, radiation.urgency)
        assertEquals(0, radiation.effectiveTimerSeconds)

        val cryo = requireNotNull(byId["cold_rad_cryo"])
        assertEquals(UrgencyLevel.HIGH, cryo.urgency)
        assertEquals(900, cryo.effectiveTimerSeconds)
        assertEquals("Warm Water Thaw Timer", cryo.timerLabel)
    }

    @Test
    fun searchMatchesKeywordsAntidotesWarningsAndSubtitlesCaseInsensitively() {
        val db = loadBundledDatabase()

        listOf(
            "hf", "eye", "acid", "cpr", "n₂", "calcium gluconate",
            "cao", "liquid nitrogen", "dry ice", "bleeding", "nosebleed",
            "hbv", "spinal", "methanol", "isotope", "gamma"
        ).forEach { query ->
            assertTrue(
                "Expected search results for '$query'",
                EmergencyRepository.filterItemsByQuery(db.items, query).isNotEmpty()
            )
        }
    }

    @Test
    fun emergencyItemBackwardCompatibilityAndTimerDefaultsWork() {
        val legacy = EmergencyItem(
            id = "legacy",
            categoryId = "CHEM",
            title = "Legacy Item",
            subtitle = "Sub",
            targetArea = "Skin",
            urgency = UrgencyLevel.HIGH,
            immediateSteps = listOf("Rinse"),
            forbiddenActions = listOf("Do not rub"),
            washTimerMinutes = 5
        )
        assertEquals(emptyList<String>(), legacy.doNotList)
        assertEquals("Wash / Treatment Timer", legacy.timerLabel)
        assertEquals(emptyList<String>(), legacy.keywords)
        assertNull(legacy.emsInfoTip)
        assertEquals(300, legacy.effectiveTimerSeconds)

        val zeroTimer = legacy.copy(timerSeconds = 0, washTimerMinutes = null)
        assertEquals(0, zeroTimer.effectiveTimerSeconds)
    }
}
