package com.example.data.databases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseRepositoryTest {

    private val repository = DatabaseRepository()

    @Test
    fun builtInCatalogContainsAll19UniqueHttpsPortals() {
        val all = repository.getAllBuiltIn()
        assertEquals(19, all.size)
        assertEquals(19, all.map { it.id }.toSet().size)

        val expectedIds = setOf(
            "pubchem", "chemspider", "nist", "sdbs", "spectrabase",
            "massbank", "nmrshiftdb2", "orgsyn", "cod",
            "materials_project", "rruff", "cameo_chemicals", "echa_infocards",
            "ilo_icsc", "niosh_pocket_guide", "chebi", "orgchemportal", "hmdb", "chemrxiv"
        )
        assertEquals(expectedIds, all.map { it.id }.toSet())

        all.forEach { db ->
            assertTrue("Expected https:// URL for ${db.id}", db.mainUrl.startsWith("https://"))
            assertTrue("Expected valid HTTP URL for ${db.id}", isValidHttpUrl(db.mainUrl))
            if (db.supportsDirectSearch) {
                assertNotNull(
                    "Expected valid search URL for ${db.id}",
                    db.buildDirectSearchUrl("benzoic acid")
                )
            }
        }
    }

    @Test
    fun newCategoriesArePopulated() {
        val all = repository.getAllBuiltIn()
        assertTrue(all.any { it.category == DatabaseCategory.Materials && it.id == "materials_project" })
        assertTrue(all.any { it.category == DatabaseCategory.Materials && it.id == "rruff" })
        assertEquals("Safety & SDS", DatabaseCategory.SafetySds.displayName)
        val safetyIds = all.filter { it.category == DatabaseCategory.SafetySds }.map { it.id }.toSet()
        assertEquals(setOf("cameo_chemicals", "echa_infocards", "ilo_icsc", "niosh_pocket_guide"), safetyIds)
    }

    @Test
    fun nonGetSearchPortalsDisableDirectSearch() {
        val byId = repository.getAllBuiltIn().associateBy { it.id }
        assertFalse(byId.getValue("sdbs").supportsDirectSearch)
        assertNull(byId.getValue("sdbs").buildDirectSearchUrl("acetone"))
        assertFalse(byId.getValue("cameo_chemicals").supportsDirectSearch)
        assertFalse(byId.getValue("ilo_icsc").supportsDirectSearch)
        assertTrue(byId.getValue("pubchem").supportsDirectSearch)
    }

    @Test
    fun directSearchEncodesSpacesAndSpecialChars() {
        val pubchem = repository.getAllBuiltIn().first { it.id == "pubchem" }
        val url = pubchem.buildDirectSearchUrl("acetic acid")
        assertEquals("https://pubchem.ncbi.nlm.nih.gov/#query=acetic%20acid", url)
        assertNull(pubchem.buildDirectSearchUrl("   "))
    }

    @Test
    fun domainExtractionAndUrlValidationWorkSafely() {
        assertEquals("pubchem.ncbi.nlm.nih.gov", extractDatabaseDomain("https://pubchem.ncbi.nlm.nih.gov/"))
        assertEquals("chemspider.com", extractDatabaseDomain("https://www.chemspider.com/Search.aspx?q=test"))
        assertEquals("https://example.edu/lab", normalizeDatabaseUrl("example.edu/lab"))
        assertTrue(isValidHttpUrl("https://example.edu/lab"))
        assertTrue(isValidHttpUrl("http://internal.lab/sds"))
        assertFalse(isValidHttpUrl("javascript:alert(1)"))
        assertFalse(isValidHttpUrl("file:///etc/passwd"))
        assertFalse(isValidHttpUrl("not a url"))
    }

    @Test
    fun filterDatabasesSortsPinnedFirstAndMatchesDomainAndTags() {
        val custom = ChemicalDatabaseItem(
            id = "custom_1",
            name = "Lab Inventory",
            description = "Department chemical inventory portal",
            category = DatabaseCategory.SafetySds,
            supportTags = listOf("Inventory", "Local"),
            searchUrlTemplate = "https://lab.example.edu/find?q=%s",
            mainUrl = "https://lab.example.edu/",
            accessType = DatabaseAccessType.FREE_ACCOUNT,
            isCustom = true
        )

        val allSorted = repository.filterDatabases(
            query = "",
            category = null,
            pinnedOnly = false,
            pinnedIds = setOf("rruff", "custom_1"),
            customDatabases = listOf(custom)
        )
        assertEquals(20, allSorted.size)
        assertTrue(allSorted.take(2).map { it.id }.toSet() == setOf("rruff", "custom_1"))

        val pinnedOnly = repository.filterDatabases(
            query = "",
            category = null,
            pinnedOnly = true,
            pinnedIds = setOf("rruff"),
            customDatabases = listOf(custom)
        )
        assertEquals(listOf("rruff"), pinnedOnly.map { it.id })

        val byDomain = repository.filterDatabases(
            query = "aist.go.jp",
            category = null,
            pinnedOnly = false,
            pinnedIds = emptySet(),
            customDatabases = emptyList()
        )
        assertEquals(listOf("sdbs"), byDomain.map { it.id })

        val byTag = repository.filterDatabases(
            query = "Band Gap",
            category = DatabaseCategory.Materials,
            pinnedOnly = false,
            pinnedIds = emptySet(),
            customDatabases = emptyList()
        )
        assertEquals(listOf("materials_project"), byTag.map { it.id })
    }
}
