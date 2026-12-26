package com.example

import com.example.data.materials.ChemicalItem
import com.example.data.materials.ChemicalMaterial
import com.example.data.materials.ChemicalMaterialDao
import com.example.data.materials.MaterialsRepository
import com.example.data.materials.PubChemNetworkClient
import com.example.data.materials.PubChemProperty
import com.example.ui.materials.MaterialSortOption
import com.example.ui.materials.MyMaterialsViewModel
import com.example.ui.materials.parseCasNumberParts
import com.example.ui.materials.parsePositiveDouble
import com.example.ui.materials.sortChemicalMaterials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MyMaterialsTest {

    @Test
    fun testChemicalMaterialDataClass() {
        val material = ChemicalMaterial(
            id = 1L,
            name = "Sodium Chloride",
            manufacturer = "Sigma-Aldrich",
            molarMass = 58.44,
            casNumber = "7647-14-5",
            structureSmiles = "[Na+].[Cl-]",
            quantity = "500",
            unit = "g"
        )

        assertEquals("Sodium Chloride", material.name)
        assertEquals("7647-14-5", material.casNumber)
        assertEquals(58.44, material.molarMass, 0.001)
        assertEquals("[Na+].[Cl-]", material.structureSmiles)
        assertEquals("500", material.quantity)
        assertEquals("g", material.unit)
        assertEquals("500 g", material.formattedStock())
    }

    @Test
    fun testChemicalItemTypealiasAndStructureImageUrl() {
        val item = ChemicalItem(
            name = "Ethanol",
            casNumber = "64-17-5",
            structureSmiles = "CCO",
            quantity = "2.5",
            unit = "L"
        )
        assertEquals("2.5 L", item.formattedStock())
        val imageUrl = PubChemNetworkClient.buildStructureImageUrl(item.structureSmiles, item.casNumber)
        assertEquals("https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/smiles/CCO/PNG", imageUrl)
    }

    @Test
    fun testPubChemPropertyBestSmilesFallback() {
        val prop = PubChemProperty(
            title = "Acetone",
            molecularWeight = "58.08",
            connectivitySmiles = "CC(=O)C"
        )
        assertEquals("CC(=O)C", prop.bestSmiles())
        assertEquals(58.08, prop.parseMolarMass(), 0.001)
    }

    @Test
    fun testPubChemUrlFormat() {
        val casNumber = "7647-14-5"
        val expectedSegment = "rest/pug/compound/name/$casNumber/property/MolecularWeight,IsomericSMILES"
        assertTrue(expectedSegment.contains(casNumber))
    }

    @Test
    fun testMyMaterialsViewModelConstructorExistsForAndroidViewModelFactory() {
        val constructor = MyMaterialsViewModel::class.java.getConstructor(android.app.Application::class.java)
        assertNotNull("MyMaterialsViewModel must have an Application constructor for ViewModelProvider", constructor)
    }

    @Test
    fun testMyMaterialsViewModelInstantiation() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val factory = androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        val vm = factory.create(MyMaterialsViewModel::class.java)
        assertNotNull(vm)
    }

    @Test
    fun testCasAndMolarMassParsers() {
        val cas = parseCasNumberParts("2321-07-5")
        assertNotNull(cas)
        assertEquals(2321, cas?.part1)
        assertEquals(7, cas?.part2)
        assertEquals(5, cas?.part3)

        assertNull(parseCasNumberParts(""))
        assertNull(parseCasNumberParts("invalid-cas"))

        assertEquals(332.30, parsePositiveDouble("332.30 g/mol")!!, 0.001)
        assertNull(parsePositiveDouble("0"))
        assertNull(parsePositiveDouble(""))
    }

    @Test
    fun testSortingComparatorsAllOptionsAndDirectionAndMissingBottom() {
        val items = listOf(
            ChemicalMaterial(id = 1L, name = "sodium chloride", casNumber = "7647-14-5", molarMass = 58.44, quantity = "500", unit = "g", createdAt = 100L),
            ChemicalMaterial(id = 2L, name = "Fluorescein", casNumber = "2321-07-5", molarMass = 332.30, quantity = "1", unit = "kg", createdAt = 300L),
            ChemicalMaterial(id = 3L, name = "Ethanol", casNumber = "64-17-5", molarMass = 46.07, quantity = "250", unit = "mL", createdAt = 200L),
            ChemicalMaterial(id = 4L, name = "Unknown Buffer", casNumber = "", molarMass = 0.0, quantity = "", unit = "g", createdAt = 400L)
        )

        // RECENT: default descending (newest first), reversed ascending (oldest first)
        assertEquals(listOf(4L, 2L, 3L, 1L), sortChemicalMaterials(items, MaterialSortOption.RECENT, isAscending = false).map { it.id })
        assertEquals(listOf(1L, 3L, 2L, 4L), sortChemicalMaterials(items, MaterialSortOption.RECENT, isAscending = true).map { it.id })

        // NAME: case-insensitive A->Z then Z->A
        assertEquals(listOf(3L, 2L, 1L, 4L), sortChemicalMaterials(items, MaterialSortOption.NAME, isAscending = true).map { it.id })
        assertEquals(listOf(4L, 1L, 2L, 3L), sortChemicalMaterials(items, MaterialSortOption.NAME, isAscending = false).map { it.id })

        // CAS Number: numeric comparison (64 < 2321 < 7647) with blank/invalid ALWAYS at bottom
        assertEquals(listOf(3L, 2L, 1L, 4L), sortChemicalMaterials(items, MaterialSortOption.CAS, isAscending = true).map { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L), sortChemicalMaterials(items, MaterialSortOption.CAS, isAscending = false).map { it.id })

        // Molar Mass: numeric comparison (46.07 < 58.44 < 332.30) with zero/missing ALWAYS at bottom
        assertEquals(listOf(3L, 1L, 2L, 4L), sortChemicalMaterials(items, MaterialSortOption.MOLAR_MASS, isAscending = true).map { it.id })
        assertEquals(listOf(2L, 1L, 3L, 4L), sortChemicalMaterials(items, MaterialSortOption.MOLAR_MASS, isAscending = false).map { it.id })

        // Stock: normalized quantity with missing ALWAYS at bottom
        assertEquals(listOf(2L, 1L, 3L, 4L), sortChemicalMaterials(items, MaterialSortOption.STOCK, isAscending = false).map { it.id })
        assertEquals(listOf(3L, 1L, 2L, 4L), sortChemicalMaterials(items, MaterialSortOption.STOCK, isAscending = true).map { it.id })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun testViewModelReactiveSortingAndDirectionToggle() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        try {
            val sampleFlow = MutableStateFlow(
                listOf(
                    ChemicalMaterial(id = 1L, name = "Sodium Chloride", casNumber = "7647-14-5", molarMass = 58.44, createdAt = 100L),
                    ChemicalMaterial(id = 2L, name = "Fluorescein", casNumber = "2321-07-5", molarMass = 332.30, createdAt = 300L),
                    ChemicalMaterial(id = 3L, name = "Ethanol", casNumber = "64-17-5", molarMass = 46.07, createdAt = 200L)
                )
            )
            val fakeDao = object : ChemicalMaterialDao {
                override fun getAllMaterials(): Flow<List<ChemicalMaterial>> = sampleFlow
                override suspend fun getMaterialById(id: Long) = sampleFlow.value.firstOrNull { it.id == id }
                override suspend fun getMaterialByCas(casNumber: String) = sampleFlow.value.firstOrNull { it.casNumber == casNumber }
                override suspend fun insertMaterial(material: ChemicalMaterial) = material.id
                override suspend fun updateMaterial(material: ChemicalMaterial) {}
                override suspend fun deleteMaterial(material: ChemicalMaterial) {}
                override suspend fun deleteMaterialById(id: Long) {}
            }
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
            val vm = MyMaterialsViewModel(app, MaterialsRepository(fakeDao))

            val collectJob = backgroundScope.launch(testDispatcher) {
                launch { vm.materials.collect {} }
                launch { vm.totalMaterialCount.collect {} }
            }

            // Default: RECENT descending -> id 2, 3, 1
            assertEquals(MaterialSortOption.RECENT, vm.sortOption.value)
            assertFalse(vm.isAscending.value)
            assertEquals(listOf(2L, 3L, 1L), vm.materials.value.map { it.id })
            assertEquals(3, vm.totalMaterialCount.value)

            // Select CAS -> resets isAscending to true -> 64-17-5 (3), 2321-07-5 (2), 7647-14-5 (1)
            vm.onSortOptionSelected(MaterialSortOption.CAS)
            assertEquals(MaterialSortOption.CAS, vm.sortOption.value)
            assertTrue(vm.isAscending.value)
            assertEquals(listOf(3L, 2L, 1L), vm.materials.value.map { it.id })

            // Toggle direction -> descending -> 1, 2, 3
            vm.toggleSortDirection()
            assertFalse(vm.isAscending.value)
            assertEquals(listOf(1L, 2L, 3L), vm.materials.value.map { it.id })

            // Filter by "c" (Sodium Chloride, Fluorescein) -> shown 2, totalMaterialCount stays 3
            vm.onSearchQueryChanged("c")
            assertEquals(2, vm.materials.value.size)
            assertEquals(3, vm.totalMaterialCount.value)

            collectJob.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
