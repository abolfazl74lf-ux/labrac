package com.example.data.databases

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class DatabaseRepository {
    private val builtInDatabases = listOf(
        // --- Properties & Bio ---
        ChemicalDatabaseItem(
            id = "pubchem",
            name = "PubChem",
            description = "Open chemistry database at the NIH covering chemical structures, identifiers, physical properties, bioactivity, patents, health, safety, and toxicity data.",
            category = DatabaseCategory.Properties,
            supportTags = listOf("Physical Properties", "Safety", "Bioactivity", "Toxicity"),
            searchUrlTemplate = "https://pubchem.ncbi.nlm.nih.gov/#query=%s",
            mainUrl = "https://pubchem.ncbi.nlm.nih.gov/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "chemspider",
            name = "ChemSpider",
            description = "Free chemical structure database by the RSC providing fast text and structure search across over 100 million structures from hundreds of data sources.",
            category = DatabaseCategory.Properties,
            supportTags = listOf("Properties", "Structures", "Spectra", "Patents"),
            searchUrlTemplate = "https://www.chemspider.com/Search.aspx?q=%s",
            mainUrl = "https://www.chemspider.com/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "chebi",
            name = "ChEBI",
            description = "Chemical Entities of Biological Interest: curated dictionary and ontology of small molecular entities focused on biochemistry, metabolites, and drugs.",
            category = DatabaseCategory.Properties,
            supportTags = listOf("Ontology", "Biochemistry", "Identifiers", "Structures"),
            searchUrlTemplate = "https://www.ebi.ac.uk/chebi/advancedSearchFT.do?searchString=%s",
            mainUrl = "https://www.ebi.ac.uk/chebi/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "hmdb",
            name = "HMDB",
            description = "Human Metabolome Database containing detailed chemical, clinical, and molecular data along with reference NMR and MS spectra for small-molecule metabolites.",
            category = DatabaseCategory.Properties,
            supportTags = listOf("Metabolomics", "NMR", "MS", "Bioactivity"),
            searchUrlTemplate = "https://hmdb.ca/unearth/q?query=%s&searcher=metabolites",
            mainUrl = "https://hmdb.ca/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "chemrxiv",
            name = "ChemRxiv",
            description = "Free open-access preprint server for the global chemistry community covering organic, inorganic, analytical, physical, and materials research.",
            category = DatabaseCategory.Properties,
            supportTags = listOf("Preprints", "Literature", "Open Access", "Research"),
            searchUrlTemplate = "https://chemrxiv.org/engage/chemrxiv/search-dashboard?text=%s",
            mainUrl = "https://chemrxiv.org/",
            accessType = DatabaseAccessType.OPEN
        ),

        // --- Spectroscopy ---
        ChemicalDatabaseItem(
            id = "nist",
            name = "NIST WebBook",
            description = "Thermochemical, thermophysical, ion energetics, and spectral reference data compiled by NIST under the Standard Reference Data Program.",
            category = DatabaseCategory.Spectroscopy,
            supportTags = listOf("IR", "Mass Spectra", "UV-Vis", "Thermochemistry"),
            searchUrlTemplate = "https://webbook.nist.gov/cgi/cbook.cgi?Name=%s&Units=SI",
            mainUrl = "https://webbook.nist.gov/chemistry/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "sdbs",
            name = "SDBS",
            description = "Spectral Database for Organic Compounds maintained by AIST, featuring integrated MS, ¹³C-NMR, ¹H-NMR, IR, Raman, and ESR reference spectra.",
            category = DatabaseCategory.Spectroscopy,
            supportTags = listOf("MS", "13C-NMR", "1H-NMR", "IR", "Raman", "ESR"),
            searchUrlTemplate = "", // SDBS does not support direct GET query URLs
            mainUrl = "https://sdbs.db.aist.go.jp/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "spectrabase",
            name = "SpectraBase",
            description = "Free spectral library from Wiley offering access to hundreds of thousands of NMR, IR, Raman, UV-Vis, and mass spectra.",
            category = DatabaseCategory.Spectroscopy,
            supportTags = listOf("NMR", "IR", "Raman", "UV-Vis", "MS"),
            searchUrlTemplate = "https://spectrabase.com/search?q=%s",
            mainUrl = "https://spectrabase.com/",
            accessType = DatabaseAccessType.FREE_ACCOUNT
        ),
        ChemicalDatabaseItem(
            id = "massbank",
            name = "MassBank",
            description = "High-quality open-access mass spectral repository supporting LC-MS, GC-MS, and compound identification across analytical and life sciences.",
            category = DatabaseCategory.Spectroscopy,
            supportTags = listOf("Mass Spectra", "LC-MS", "GC-MS"),
            searchUrlTemplate = "https://massbank.eu/MassBank/Search?query=%s",
            mainUrl = "https://massbank.eu/MassBank/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "nmrshiftdb2",
            name = "NMRShiftDB2",
            description = "Open-source, open-access database for organic chemical structures, experimental NMR spectra, and community-backed shift prediction.",
            category = DatabaseCategory.Spectroscopy,
            supportTags = listOf("NMR", "13C-NMR", "1H-NMR", "Prediction"),
            searchUrlTemplate = "https://nmrshiftdb.nmr.uni-koeln.de/portal/js_pane/P-QuickLocation?text=%s",
            mainUrl = "https://nmrshiftdb.nmr.uni-koeln.de/",
            accessType = DatabaseAccessType.OPEN
        ),

        // --- Synthesis ---
        ChemicalDatabaseItem(
            id = "orgsyn",
            name = "Organic Syntheses",
            description = "Peer-reviewed, independently checked, and reproducible laboratory procedures for preparing organic compounds and intermediates.",
            category = DatabaseCategory.Synthesis,
            supportTags = listOf("Reactions", "Procedures", "Organic Chemistry"),
            searchUrlTemplate = "https://www.orgsyn.org/search.aspx?query=%s",
            mainUrl = "https://www.orgsyn.org/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "orgchemportal",
            name = "Organic Chemistry Portal",
            description = "Comprehensive resource for organic chemists featuring named reactions, synthetic methodologies, protecting groups, and literature highlights.",
            category = DatabaseCategory.Synthesis,
            supportTags = listOf("Reactions", "Synthesis", "Protecting Groups", "Organic Chemistry"),
            searchUrlTemplate = "https://www.organic-chemistry.org/search/search.shtm?query=%s",
            mainUrl = "https://www.organic-chemistry.org/",
            accessType = DatabaseAccessType.OPEN
        ),

        // --- Crystallography ---
        ChemicalDatabaseItem(
            id = "cod",
            name = "Crystallography Open Database (COD)",
            description = "Open-access collection of crystal structures for organic, inorganic, metal-organic compounds, and minerals with downloadable CIF files.",
            category = DatabaseCategory.Crystallography,
            supportTags = listOf("Crystal Structures", "CIF", "X-Ray Diffraction"),
            searchUrlTemplate = "https://www.crystallography.net/cod/result.php?text=%s",
            mainUrl = "https://www.crystallography.net/cod/",
            accessType = DatabaseAccessType.OPEN
        ),

        // --- Materials ---
        ChemicalDatabaseItem(
            id = "materials_project",
            name = "Materials Project",
            description = "Computed properties of inorganic materials including DFT band gaps, electronic band structures, simulated XRD patterns, and crystal structures.",
            category = DatabaseCategory.Materials,
            supportTags = listOf("Band Gap", "DFT", "XRD", "Crystal Structures", "CIF"),
            searchUrlTemplate = "https://next-gen.materialsproject.org/materials?formula=%s",
            mainUrl = "https://next-gen.materialsproject.org/",
            accessType = DatabaseAccessType.FREE_ACCOUNT
        ),
        ChemicalDatabaseItem(
            id = "rruff",
            name = "RRUFF Project",
            description = "Integrated database of Raman spectra, X-ray diffraction patterns, infrared spectra, and chemistry data for minerals and inorganic solids.",
            category = DatabaseCategory.Materials,
            supportTags = listOf("Raman", "XRD", "IR", "Minerals", "CIF"),
            searchUrlTemplate = "https://rruff.info/mineral=%s",
            mainUrl = "https://rruff.info/",
            accessType = DatabaseAccessType.OPEN
        ),

        // --- Safety & SDS ---
        ChemicalDatabaseItem(
            id = "cameo_chemicals",
            name = "CAMEO Chemicals (NOAA)",
            description = "Database of hazardous materials featuring chemical reactivity predictions, physical hazards, fire/health data, and emergency response guidance.",
            category = DatabaseCategory.SafetySds,
            supportTags = listOf("Safety", "SDS", "Reactivity", "Hazards"),
            searchUrlTemplate = "",
            mainUrl = "https://cameochemicals.noaa.gov/",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "echa_infocards",
            name = "ECHA Substance Infocards",
            description = "European Chemicals Agency summaries covering GHS hazard classifications, REACH registrations, environmental fate, and regulatory status.",
            category = DatabaseCategory.SafetySds,
            supportTags = listOf("Safety", "GHS", "REACH", "SDS"),
            searchUrlTemplate = "https://echa.europa.eu/search-for-chemicals?p_p_id=disssimplesearch_WAR_disssearchportlet&p_p_lifecycle=0&_disssimplesearch_WAR_disssearchportlet_searchCriteria=%s",
            mainUrl = "https://echa.europa.eu/information-on-chemicals",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "ilo_icsc",
            name = "ILO-WHO ICSC",
            description = "International Chemical Safety Cards summarizing essential health, safety, fire, spill response, and first-aid information in a concise sheet.",
            category = DatabaseCategory.SafetySds,
            supportTags = listOf("Safety", "SDS", "GHS", "First Aid"),
            searchUrlTemplate = "",
            mainUrl = "https://www.ilo.org/dyn/icsc/showcard.home",
            accessType = DatabaseAccessType.OPEN
        ),
        ChemicalDatabaseItem(
            id = "niosh_pocket_guide",
            name = "NIOSH Pocket Guide",
            description = "Concise industrial hygiene reference detailing occupational exposure limits (REL/IDLH), respirators, PPE, incompatibilities, and first aid.",
            category = DatabaseCategory.SafetySds,
            supportTags = listOf("Safety", "PPE", "Exposure Limits", "IDLH"),
            searchUrlTemplate = "https://search.cdc.gov/search/?query=%s&subset=niosh",
            mainUrl = "https://www.cdc.gov/niosh/npg/",
            accessType = DatabaseAccessType.OPEN
        )
    )

    fun getAllBuiltIn(): List<ChemicalDatabaseItem> = builtInDatabases

    fun getDatabases(): Flow<List<ChemicalDatabaseItem>> = flow {
        emit(builtInDatabases)
    }

    fun filterDatabases(
        query: String,
        category: DatabaseCategory?,
        pinnedOnly: Boolean,
        pinnedIds: Set<String>,
        customDatabases: List<ChemicalDatabaseItem>
    ): List<ChemicalDatabaseItem> {
        val q = query.trim()
        val combined = builtInDatabases + customDatabases
        return combined
            .filter { db ->
                val matchesCategory = category == null || db.category == category
                val matchesPinned = !pinnedOnly || db.id in pinnedIds
                val matchesQuery = q.isEmpty() ||
                    db.name.contains(q, ignoreCase = true) ||
                    db.description.contains(q, ignoreCase = true) ||
                    db.domain.contains(q, ignoreCase = true) ||
                    db.category.displayName.contains(q, ignoreCase = true) ||
                    db.accessType.label.contains(q, ignoreCase = true) ||
                    db.supportTags.any { tag -> tag.contains(q, ignoreCase = true) }
                matchesCategory && matchesPinned && matchesQuery
            }
            .sortedByDescending { it.id in pinnedIds }
    }

    fun searchDatabases(query: String, category: DatabaseCategory?): List<ChemicalDatabaseItem> =
        filterDatabases(
            query = query,
            category = category,
            pinnedOnly = false,
            pinnedIds = emptySet(),
            customDatabases = emptyList()
        )
}
