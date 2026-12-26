package com.example.ui.safety

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.UUID

enum class HazardType(val displayName: String) {
    TOXIC_GAS("Toxic Gas"),
    EXPLOSION("Explosion"),
    FIRE("Fire"),
    HEAT_GENERATION("Heat Generation"),
    CORROSIVE_FUMES("Corrosive Fumes")
}

data class IncompatibilityRecord(
    val id: String = UUID.randomUUID().toString(),
    val chemicalName: String,
    val incompatibleWith: List<String>,
    val hazardType: HazardType,
    val description: String,
    val aliases: List<String> = emptyList()
)

class ChemicalIncompatibilityViewModel : ViewModel() {
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val allRecords = listOf(
        // Existing entries (kept intact, enriched with searchable formula aliases)
        IncompatibilityRecord(
            chemicalName = "Bleach (Sodium Hypochlorite)",
            incompatibleWith = listOf("Ammonia", "Acids", "Organic Amines"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Mixing with ammonia produces toxic chloramine gas. Mixing with acids produces toxic chlorine gas.",
            aliases = listOf("NaOCl", "NaClO")
        ),
        IncompatibilityRecord(
            chemicalName = "Nitric Acid",
            incompatibleWith = listOf("Organics", "Flammables", "Acetic Acid", "Cyanides"),
            hazardType = HazardType.EXPLOSION,
            description = "A powerful oxidizer that can cause fire or violent explosions when mixed with organic or flammable materials.",
            aliases = listOf("HNO3", "HNO₃")
        ),
        IncompatibilityRecord(
            chemicalName = "Alkali Metals (Sodium, Potassium)",
            incompatibleWith = listOf("Water", "Alcohols", "Acids"),
            hazardType = HazardType.FIRE,
            description = "Reacts violently with water to generate flammable hydrogen gas and excessive heat, often resulting in ignition or explosion.",
            aliases = listOf("Na", "K", "Li", "Lithium")
        ),
        IncompatibilityRecord(
            chemicalName = "Acetic Acid",
            incompatibleWith = listOf("Chromic Acid", "Nitric Acid", "Perchloric Acid", "Permanganates"),
            hazardType = HazardType.FIRE,
            description = "Can cause fire or explosion when mixed with strong oxidizing agents.",
            aliases = listOf("CH3COOH", "CH₃COOH", "AcOH", "Glacial Acetic Acid")
        ),
        IncompatibilityRecord(
            chemicalName = "Cyanides",
            incompatibleWith = listOf("Acids"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Reacts rapidly with all acids to evolve highly toxic, lethal hydrogen cyanide (HCN) gas.",
            aliases = listOf("NaCN", "KCN", "HCN", "Sodium Cyanide", "Potassium Cyanide")
        ),
        IncompatibilityRecord(
            chemicalName = "Acetone",
            incompatibleWith = listOf("Concentrated Sulfuric Acid", "Nitric Acid", "Hydrogen Peroxide"),
            hazardType = HazardType.EXPLOSION,
            description = "Forms explosive peroxides or undergoes violent exothermic reactions when mixed with strong oxidizers and acids.",
            aliases = listOf("CH3COCH3", "Propanone", "DMK")
        ),
        IncompatibilityRecord(
            chemicalName = "Hydrogen Peroxide (Concentrated)",
            incompatibleWith = listOf("Transition Metals (Fe, Cu, Cr)", "Most Organics", "Flammables"),
            hazardType = HazardType.EXPLOSION,
            description = "Violent, catalytic decomposition can occur producing oxygen gas, leading to rapid overpressurization and explosions.",
            aliases = listOf("H2O2", "H₂O₂", ">30% H2O2")
        ),
        IncompatibilityRecord(
            chemicalName = "Sulfides",
            incompatibleWith = listOf("Acids"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Mixing with acids releases highly toxic, foul-smelling hydrogen sulfide (H2S) gas.",
            aliases = listOf("Na2S", "Na₂S", "Sodium Sulfide", "Potassium Sulfide")
        ),
        IncompatibilityRecord(
            chemicalName = "Azides",
            incompatibleWith = listOf("Acids", "Heavy Metals (Copper, Lead, Zinc)"),
            hazardType = HazardType.EXPLOSION,
            description = "Reacts with acids to form volatile and highly explosive hydrazoic acid. Reacts with heavy metals to form friction-sensitive explosive salts.",
            aliases = listOf("NaN3", "NaN₃", "Sodium Azide", "HN3")
        ),
        IncompatibilityRecord(
            chemicalName = "Chlorates & Perchlorates",
            incompatibleWith = listOf("Organics", "Reducing Agents", "Sulfur", "Powdered Metals"),
            hazardType = HazardType.EXPLOSION,
            description = "Potent oxidizers that form highly unstable, explosive mixtures with combustible materials.",
            aliases = listOf("KClO3", "KClO₃", "NaClO3", "Potassium Chlorate", "Sodium Chlorate")
        ),
        IncompatibilityRecord(
            chemicalName = "Potassium Permanganate",
            incompatibleWith = listOf("Glycerol", "Ethylene Glycol", "Benzaldehyde", "Sulfuric Acid"),
            hazardType = HazardType.FIRE,
            description = "Spontaneous ignition or explosion occurs shortly after mixing with glycerol or other easily oxidizable organics.",
            aliases = listOf("KMnO4", "KMnO₄")
        ),
        IncompatibilityRecord(
            chemicalName = "Sodium Hydroxide (Lye)",
            incompatibleWith = listOf("Aluminum", "Zinc", "Magnesium", "Acids"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Reacts exothermically with acids. Reacts with amphoteric metals to generate highly flammable hydrogen gas.",
            aliases = listOf("NaOH", "Caustic Soda")
        ),
        IncompatibilityRecord(
            chemicalName = "Ammonium Nitrate",
            incompatibleWith = listOf("Heavy Metals", "Acids", "Flammable Liquids", "Organic Materials"),
            hazardType = HazardType.EXPLOSION,
            description = "A strong oxidizer that can detonate when contaminated with organics, metals, or confined and heated.",
            aliases = listOf("NH4NO3", "NH₄NO₃")
        ),
        IncompatibilityRecord(
            chemicalName = "Mercury",
            incompatibleWith = listOf("Ammonia", "Nitric Acid + Ethanol"),
            hazardType = HazardType.EXPLOSION,
            description = "Mixing with ammonia can form shock-sensitive, explosive compounds (e.g., Millon's base derivatives).",
            aliases = listOf("Hg", "Mercury Salts", "HgCl2", "Hg(NO3)2")
        ),
        IncompatibilityRecord(
            chemicalName = "Silver Nitrate",
            incompatibleWith = listOf("Ethanol (and other alcohols)", "Ammonia"),
            hazardType = HazardType.EXPLOSION,
            description = "Mixing with ethanol and nitric acid forms silver fulminate, a highly sensitive primary explosive. Mixing with ammonia forms explosive fulminating silver.",
            aliases = listOf("AgNO3", "AgNO₃")
        ),
        IncompatibilityRecord(
            chemicalName = "Calcium Hypochlorite",
            incompatibleWith = listOf("Phenol", "Glycerol", "Amines", "Acids"),
            hazardType = HazardType.FIRE,
            description = "Violent exothermic reaction often resulting in spontaneous ignition when mixed with various organic compounds.",
            aliases = listOf("Ca(ClO)2", "Ca(OCl)2")
        ),
        IncompatibilityRecord(
            chemicalName = "Sulfuric Acid",
            incompatibleWith = listOf("Chlorates", "Perchlorates", "Permanganates", "Water (if added improperly)"),
            hazardType = HazardType.EXPLOSION,
            description = "Reacts with chlorates/permanganates to form highly unstable and explosive chlorine dioxide or manganese heptoxide.",
            aliases = listOf("H2SO4", "H₂SO₄")
        ),
        IncompatibilityRecord(
            chemicalName = "Hydrofluoric Acid (HF)",
            incompatibleWith = listOf("Glass", "Ceramics", "Ammonia", "Silica"),
            hazardType = HazardType.CORROSIVE_FUMES,
            description = "Dissolves glass and silica, releasing toxic silicon tetrafluoride gas. Penetrates tissue deeply causing severe, delayed burns.",
            aliases = listOf("HF")
        ),
        IncompatibilityRecord(
            chemicalName = "Phosphorus (White)",
            incompatibleWith = listOf("Air", "Oxygen", "Halogens", "Oxidizing Agents"),
            hazardType = HazardType.FIRE,
            description = "Pyrophoric material that ignites spontaneously when exposed to air, producing highly toxic phosphorus pentoxide fumes.",
            aliases = listOf("P4", "Yellow Phosphorus")
        ),
        IncompatibilityRecord(
            chemicalName = "Chloroform",
            incompatibleWith = listOf("Acetone + Base", "Alkali Metals", "Aluminum"),
            hazardType = HazardType.EXPLOSION,
            description = "Reacts highly exothermically with acetone in the presence of base. Can form highly toxic phosgene gas upon prolonged exposure to light and oxygen.",
            aliases = listOf("CHCl3", "CHCl₃")
        ),
        IncompatibilityRecord(
            chemicalName = "Dimethyl Sulfoxide (DMSO)",
            incompatibleWith = listOf("Acid Chlorides", "Strong Oxidizers", "Silver Fluoride"),
            hazardType = HazardType.EXPLOSION,
            description = "Can undergo violent or explosive reactions when mixed with acid chlorides, cyanuric chloride, or strong oxidizers.",
            aliases = listOf("DMSO", "(CH3)2SO")
        ),
        IncompatibilityRecord(
            chemicalName = "Formaldehyde",
            incompatibleWith = listOf("Hydrogen Chloride", "Phenol", "Strong Oxidizers"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Mixing with hydrogen chloride yields bis(chloromethyl)ether, an extremely potent human carcinogen.",
            aliases = listOf("HCHO", "CH2O", "Formalin")
        ),
        IncompatibilityRecord(
            chemicalName = "Aniline",
            incompatibleWith = listOf("Nitric Acid", "Hydrogen Peroxide", "Strong Oxidizers"),
            hazardType = HazardType.FIRE,
            description = "Spontaneous ignition occurs when combined with strong oxidizers like nitric acid or hydrogen peroxide.",
            aliases = listOf("C6H5NH2", "Phenylamine")
        ),
        IncompatibilityRecord(
            chemicalName = "Glycerol",
            incompatibleWith = listOf("Potassium Permanganate", "Chromium Trioxide", "Calcium Hypochlorite"),
            hazardType = HazardType.FIRE,
            description = "Highly exothermic oxidation causing spontaneous combustion when mixed with strong solid oxidants.",
            aliases = listOf("Glycerin", "C3H8O3")
        ),
        IncompatibilityRecord(
            chemicalName = "Diethyl Ether",
            incompatibleWith = listOf("Oxygen/Air", "Halogens", "Strong Oxidizers"),
            hazardType = HazardType.EXPLOSION,
            description = "Forms highly explosive, shock-sensitive peroxides upon prolonged exposure to air and light. Reacts violently with halogens.",
            aliases = listOf("Et2O", "Ethyl Ether", "(C2H5)2O")
        ),
        IncompatibilityRecord(
            chemicalName = "Chromic Acid",
            incompatibleWith = listOf("Acetic Acid", "Alcohols", "Camphor", "Glycerol", "Flammables"),
            hazardType = HazardType.FIRE,
            description = "A powerful oxidizer that can ignite organic and flammable liquids/solids on contact.",
            aliases = listOf("CrO3", "CrO₃", "Chromium Trioxide", "H2CrO4")
        ),
        IncompatibilityRecord(
            chemicalName = "Hydrazine",
            incompatibleWith = listOf("Hydrogen Peroxide", "Nitric Acid", "Oxidizing Agents"),
            hazardType = HazardType.EXPLOSION,
            description = "Hypergolic fuel that ignites spontaneously and explosively upon contact with oxidizers.",
            aliases = listOf("N2H4", "N₂H₄")
        ),
        IncompatibilityRecord(
            chemicalName = "Sodium Borohydride",
            incompatibleWith = listOf("Water (if not highly alkaline)", "Acids", "Oxidizers", "Metal Salts"),
            hazardType = HazardType.FIRE,
            description = "Reacts vigorously with acids and water to release massive amounts of highly flammable hydrogen gas.",
            aliases = listOf("NaBH4", "NaBH₄")
        ),
        IncompatibilityRecord(
            chemicalName = "Nitrites",
            incompatibleWith = listOf("Amines", "Ammonium Salts", "Cyanides"),
            hazardType = HazardType.EXPLOSION,
            description = "Reacts with secondary amines to form carcinogenic nitrosamines. Can explode when mixed with cyanides or heated with ammonium salts.",
            aliases = listOf("NaNO2", "KNO2", "Sodium Nitrite")
        ),
        IncompatibilityRecord(
            chemicalName = "Phosphorus Pentoxide",
            incompatibleWith = listOf("Water", "Alcohols", "Organic compounds"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Reacts violently and highly exothermically with water and organic compounds, capable of igniting combustible materials.",
            aliases = listOf("P2O5", "P4O10", "P₂O₅")
        ),
        IncompatibilityRecord(
            chemicalName = "Isocyanates",
            incompatibleWith = listOf("Water", "Alcohols", "Amines", "Acids"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Reacts readily with water to release carbon dioxide gas, potentially leading to container rupture and dispersal of toxic material.",
            aliases = listOf("MDI", "TDI", "R-NCO")
        ),
        IncompatibilityRecord(
            chemicalName = "Carbon Tetrachloride",
            incompatibleWith = listOf("Alkali Metals", "Aluminum Powder", "Barium", "Magnesium"),
            hazardType = HazardType.EXPLOSION,
            description = "Can detonate violently upon impact or heating when mixed with reactive metals or metallic powders.",
            aliases = listOf("CCl4", "CCl₄")
        ),

        // Expanded high-priority laboratory reagents (42 additional entries)
        IncompatibilityRecord(
            chemicalName = "1,4-Dioxane",
            incompatibleWith = listOf("Oxygen / Air", "Strong Oxidizers", "Hot Raney Nickel", "Strong Reducing Agents"),
            hazardType = HazardType.EXPLOSION,
            description = "Cyclic ether prone to forming shock-sensitive organic peroxides upon exposure to air and light; concentrating peroxidized dioxane can detonate.",
            aliases = listOf("Dioxane", "C4H8O2")
        ),
        IncompatibilityRecord(
            chemicalName = "Acetic Anhydride ((CH₃CO)₂O)",
            incompatibleWith = listOf("Water", "Alcohols", "Perchloric Acid", "Chromic Acid", "Strong Bases"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Hydrolyzes exothermically in water to acetic acid and reacts explosively with perchloric acid, chromic acid, or strong oxidizers.",
            aliases = listOf("Ac2O", "(CH3CO)2O")
        ),
        IncompatibilityRecord(
            chemicalName = "Acetonitrile (MeCN)",
            incompatibleWith = listOf("Strong Oxidizers", "Hot Sulfuric Acid", "Strong Bases", "Alkali Metals"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Flammable polar solvent that can decompose or hydrolyze when heated with strong acids or oxidizers, releasing toxic cyanide and NOx fumes.",
            aliases = listOf("MeCN", "CH3CN", "ACN")
        ),
        IncompatibilityRecord(
            chemicalName = "Acetyl Chloride (CH₃COCl)",
            incompatibleWith = listOf("Water", "Alcohols", "Amines", "DMSO", "Strong Bases"),
            hazardType = HazardType.CORROSIVE_FUMES,
            description = "Reacts violently with water and alcohols to generate intense heat and dense corrosive hydrogen chloride (HCl) gas; reacts explosively with DMSO.",
            aliases = listOf("AcCl", "CH3COCl")
        ),
        IncompatibilityRecord(
            chemicalName = "Activated Charcoal",
            incompatibleWith = listOf("Strong Oxidizers (Permanganates, Chlorates)", "Calcium Hypochlorite", "Nitric Acid", "Liquid Oxygen"),
            hazardType = HazardType.FIRE,
            description = "High-surface-area carbon acts as an energetic reducing fuel that can ignite spontaneously or explode when mixed with solid oxidizers.",
            aliases = listOf("Activated Carbon", "Charcoal", "C")
        ),
        IncompatibilityRecord(
            chemicalName = "Aluminum Chloride (Anhydrous AlCl₃)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "Alkali Metals", "Strong Bases", "Alkenes (Neat)"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Powerful Lewis acid that reacts violently and exothermically with water or moisture, spattering corrosive hydrogen chloride fumes.",
            aliases = listOf("AlCl3", "Anhydrous AlCl3")
        ),
        IncompatibilityRecord(
            chemicalName = "Ammonium Hydroxide / Ammonia (NH₃)",
            incompatibleWith = listOf("Bleach (Sodium Hypochlorite)", "Halogens (Cl₂, Br₂, I₂)", "Silver Nitrate", "Mercury", "Strong Acids"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Generates toxic chloramines with bleach, shock-sensitive nitrogen triiodide or fulminating silver/mercury with halogens or metal salts, and heat with acids.",
            aliases = listOf("NH3", "NH4OH", "NH₃", "NH₄OH", "Aqueous Ammonia")
        ),
        IncompatibilityRecord(
            chemicalName = "Benzoyl Peroxide ((C₆H₅CO)₂O₂)",
            incompatibleWith = listOf("Reducing Agents", "Transition Metal Salts", "Amines", "Strong Acids", "Heat / Friction"),
            hazardType = HazardType.EXPLOSION,
            description = "Shock- and friction-sensitive organic peroxide that decomposes explosively if heated, ground dry, or contaminated with amines or metals.",
            aliases = listOf("BPO", "Dibenzoyl Peroxide")
        ),
        IncompatibilityRecord(
            chemicalName = "Boron Trifluoride Etherate (BF₃·OEt₂)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "Strong Oxidizers", "Alkali Metals", "Epoxides (Neat)"),
            hazardType = HazardType.CORROSIVE_FUMES,
            description = "Hydrolyzes rapidly on contact with moisture to release corrosive HF and boric acid fumes while posing a flammable diethyl ether vapor hazard.",
            aliases = listOf("BF3.OEt2", "BF3 etherate")
        ),
        IncompatibilityRecord(
            chemicalName = "Bromine (Br₂)",
            incompatibleWith = listOf("Alkali Metals", "Aluminum", "Ammonia", "Acetone", "Diethyl Ether", "Phosphorus"),
            hazardType = HazardType.CORROSIVE_FUMES,
            description = "Volatile, severely corrosive fuming halogen that reacts explosively with alkali metals, ammonia, phosphorus, and several ketones or ethers.",
            aliases = listOf("Br2", "Br₂")
        ),
        IncompatibilityRecord(
            chemicalName = "Calcium Carbide (CaC₂)",
            incompatibleWith = listOf("Water / Moisture", "Acids", "Copper & Silver Salts", "Halogens", "Oxidizers"),
            hazardType = HazardType.FIRE,
            description = "Reacts immediately with water or damp air to evolve highly flammable acetylene gas; forms shock-sensitive acetylides with copper or silver salts.",
            aliases = listOf("CaC2", "CaC₂")
        ),
        IncompatibilityRecord(
            chemicalName = "Chlorine (Cl₂)",
            incompatibleWith = listOf("Hydrogen", "Ammonia", "Hydrocarbons", "Alkali Metals", "Alcohols"),
            hazardType = HazardType.EXPLOSION,
            description = "Toxic oxidizing gas that forms light-initiated explosive mixtures with hydrogen and reacts violently with ammonia, hydrocarbons, and reactive metals.",
            aliases = listOf("Cl2", "Cl₂")
        ),
        IncompatibilityRecord(
            chemicalName = "Copper Salts (CuSO₄, CuCl₂, Cu(NO₃)₂)",
            incompatibleWith = listOf("Acetylene", "Sodium Azide", "Hydrazine", "Hydroxylamine", "Magnesium / Aluminum"),
            hazardType = HazardType.EXPLOSION,
            description = "Forms friction-sensitive explosive copper acetylide with acetylene and explosive copper azide with azides; reacts exothermically with active metals.",
            aliases = listOf("CuSO4", "CuCl2", "Copper(II) Sulfate", "Copper Chloride")
        ),
        IncompatibilityRecord(
            chemicalName = "Dichloromethane (DCM)",
            incompatibleWith = listOf("Alkali Metals", "Powdered Aluminum / Magnesium", "Strong Bases + Alcohols", "Nitric Acid", "Liquid Oxygen"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Reacts violently or explosively with alkali metals, powdered aluminum, and strong oxidizers; generates heat and hazardous products with concentrated alkalis.",
            aliases = listOf("DCM", "CH2Cl2", "CH₂Cl₂", "Methylene Chloride")
        ),
        IncompatibilityRecord(
            chemicalName = "Dimethylformamide (DMF)",
            incompatibleWith = listOf("Sodium Hydride (Heated)", "Halogenated Hydrocarbons", "Thionyl Chloride", "Strong Oxidizers"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Can undergo violent thermal runaway and explosion when heated with sodium hydride, carbon tetrachloride/iron, or strong acylating and oxidizing agents.",
            aliases = listOf("DMF", "HCON(CH3)2", "N,N-Dimethylformamide")
        ),
        IncompatibilityRecord(
            chemicalName = "Grignard Reagents (RMgX)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "Acids", "Air / Oxygen", "Halogenated Solvents"),
            hazardType = HazardType.FIRE,
            description = "Strongly basic organomagnesium reagents that react exothermically with water and protic solvents, frequently igniting flammable ether or THF carriers.",
            aliases = listOf("RMgX", "Organomagnesium", "MeMgBr", "PhMgBr")
        ),
        IncompatibilityRecord(
            chemicalName = "Hydrochloric Acid (HCl)",
            incompatibleWith = listOf("Bleach (Sodium Hypochlorite)", "Permanganates", "Strong Bases", "Active Metals (Zn, Al)", "Formaldehyde"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Liberates toxic chlorine gas with oxidizers such as bleach or permanganate, flammable hydrogen with active metals, and bis(chloromethyl)ether with formaldehyde.",
            aliases = listOf("HCl", "Muriatic Acid")
        ),
        IncompatibilityRecord(
            chemicalName = "Hydrogen Sulfide (H₂S)",
            incompatibleWith = listOf("Strong Oxidizers (HNO₃, Cl₂, H₂O₂)", "Soda Lime", "Copper & Silver", "Rust (Iron Oxides)"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Extremely toxic, flammable gas that can ignite spontaneously on contact with nitric acid, chlorine, or metal oxides.",
            aliases = listOf("H2S", "H₂S")
        ),
        IncompatibilityRecord(
            chemicalName = "Hydroxylamine (NH₂OH)",
            incompatibleWith = listOf("Transition Metals (Fe, Cu)", "Strong Oxidizers", "Bases + Heat", "Neat Aldehydes / Ketones"),
            hazardType = HazardType.EXPLOSION,
            description = "Thermally unstable reductant that undergoes violent exothermic decomposition or detonation when heated or contaminated with trace metal salts.",
            aliases = listOf("NH2OH", "NH₂OH")
        ),
        IncompatibilityRecord(
            chemicalName = "Iodine (I₂)",
            incompatibleWith = listOf("Ammonia / Ammonium Hydroxide", "Alkali Metals", "Acetylene", "Acetaldehyde", "White Phosphorus"),
            hazardType = HazardType.EXPLOSION,
            description = "Reacts with aqueous ammonia to form dry-detonating nitrogen triiodide (NI₃) and reacts violently with alkali metals and phosphorus.",
            aliases = listOf("I2", "I₂")
        ),
        IncompatibilityRecord(
            chemicalName = "Lithium Aluminum Hydride (LAH)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "Acids", "Halogenated Solvents", "Strong Oxidizers"),
            hazardType = HazardType.FIRE,
            description = "Pyrophoric-risk hydride that reacts violently with water, protic solvents, and acids, releasing flammable hydrogen gas and intense heat that can ignite solvents.",
            aliases = listOf("LAH", "LiAlH4", "LiAlH₄")
        ),
        IncompatibilityRecord(
            chemicalName = "meta-Chloroperoxybenzoic Acid (mCPBA)",
            incompatibleWith = listOf("Strong Reducing Agents", "Transition Metals", "Strong Bases", "Neat Reactive Alkenes / Alkynes"),
            hazardType = HazardType.EXPLOSION,
            description = "Organic peracid oxidizer that can undergo violent exothermic decomposition if heated, shock-compressed, or mixed neat with reductants.",
            aliases = listOf("mCPBA", "m-CPBA")
        ),
        IncompatibilityRecord(
            chemicalName = "Methanol (CH₃OH)",
            incompatibleWith = listOf("Strong Oxidizers (CrO₃, HNO₃)", "Alkali Metals", "Magnesium", "Acid Chlorides"),
            hazardType = HazardType.FIRE,
            description = "Flammable, toxic alcohol that ignites with strong oxidants and reacts vigorously with alkali metals, magnesium, and acyl halides.",
            aliases = listOf("MeOH", "CH3OH", "CH₃OH", "Methyl Alcohol")
        ),
        IncompatibilityRecord(
            chemicalName = "n-Butyllithium (n-BuLi)",
            incompatibleWith = listOf("Air / Oxygen", "Water / Moisture", "Alcohols", "Acids", "Carbon Dioxide", "Chlorinated Solvents"),
            hazardType = HazardType.FIRE,
            description = "Pyrophoric organolithium solution that ignites spontaneously on exposure to air or moisture and reacts explosively with protic or halogenated liquids.",
            aliases = listOf("n-BuLi", "BuLi", "Butyllithium")
        ),
        IncompatibilityRecord(
            chemicalName = "Oxalyl Chloride ((COCl)₂)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "DMSO (Uncontrolled)", "Strong Bases", "Amines"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Hydrolyzes violently in water releasing corrosive HCl and toxic carbon monoxide; uncontrolled mixing with DMSO causes violent explosions.",
            aliases = listOf("(COCl)2", "(COCl)₂")
        ),
        IncompatibilityRecord(
            chemicalName = "Perchloric Acid (HClO₄)",
            incompatibleWith = listOf("Acetic Anhydride", "Organic Solvents", "Alcohols", "Wood & Paper", "DMSO", "Bismuth"),
            hazardType = HazardType.EXPLOSION,
            description = "Hot concentrated acid (>72%) reacts explosively with organics, acetic anhydride, and DMSO, and forms shock-sensitive metal perchlorates in exhaust ducts.",
            aliases = listOf("HClO4", "HClO₄")
        ),
        IncompatibilityRecord(
            chemicalName = "Phenol (C₆H₅OH)",
            incompatibleWith = listOf("Calcium Hypochlorite", "Formaldehyde + Acid", "Strong Oxidizers", "Aluminum Chloride"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Reacts exothermically with calcium hypochlorite (ignition hazard) and strong oxidizers, and polymerizes vigorously with formaldehyde and acid.",
            aliases = listOf("C6H5OH", "Carbolic Acid")
        ),
        IncompatibilityRecord(
            chemicalName = "Phosphoric Acid (H₃PO₄)",
            incompatibleWith = listOf("Strong Bases", "Active Metals", "Sodium Borohydride", "Nitromethane"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Generates substantial neutralization heat with strong bases and releases flammable hydrogen gas when in contact with active metals or borohydrides.",
            aliases = listOf("H3PO4", "H₃PO₄")
        ),
        IncompatibilityRecord(
            chemicalName = "Phosphorus Trichloride (PCl₃)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "Acetic Acid", "Strong Oxidizers", "Alkali Metals"),
            hazardType = HazardType.CORROSIVE_FUMES,
            description = "Reacts violently with water and carboxylic acids to evolve dense corrosive HCl fumes, toxic phosphine traces, and intense heat.",
            aliases = listOf("PCl3", "PCl₃")
        ),
        IncompatibilityRecord(
            chemicalName = "Picric Acid (2,4,6-Trinitrophenol)",
            incompatibleWith = listOf("Heavy Metals (Cu, Pb, Zn)", "Concrete / Plaster", "Strong Bases", "Ammonia", "Oxidizers"),
            hazardType = HazardType.EXPLOSION,
            description = "When dry or in contact with metals or concrete, forms extremely shock- and friction-sensitive metal picrate salts capable of detonation.",
            aliases = listOf("TNP", "2,4,6-Trinitrophenol")
        ),
        IncompatibilityRecord(
            chemicalName = "Piranha Solution (H₂SO₄ + H₂O₂)",
            incompatibleWith = listOf("Organic Solvents (Acetone, Alcohols)", "Organic Materials", "Paper & Wood", "Bases", "Metal Powders"),
            hazardType = HazardType.EXPLOSION,
            description = "Extremely reactive oxidizing and dehydrating mixture; even trace acetone or organic solvents can trigger immediate detonation or violent boil-over.",
            aliases = listOf("Piranha", "H2SO4 + H2O2")
        ),
        IncompatibilityRecord(
            chemicalName = "Potassium Dichromate (K₂Cr₂O₇)",
            incompatibleWith = listOf("Reducing Agents", "Sulfuric Acid + Organics", "Alcohols", "Hydrazine", "Hydroxylamine"),
            hazardType = HazardType.FIRE,
            description = "Strong hexavalent chromium oxidizer that can ignite easily oxidizable organics and react violently with hydrazine or acid-organic mixtures.",
            aliases = listOf("K2Cr2O7", "K₂Cr₂O₇")
        ),
        IncompatibilityRecord(
            chemicalName = "Potassium Hydroxide (KOH)",
            incompatibleWith = listOf("Strong Acids", "Amphoteric Metals (Al, Zn, Sn)", "Chloroform + Acetone", "Halogenated Hydrocarbons"),
            hazardType = HazardType.HEAT_GENERATION,
            description = "Liberates intense heat upon acid neutralization, generates flammable hydrogen gas with amphoteric metals, and triggers exothermic chloroform-acetone reactions.",
            aliases = listOf("KOH", "Caustic Potash")
        ),
        IncompatibilityRecord(
            chemicalName = "Potassium Nitrate (KNO₃)",
            incompatibleWith = listOf("Reducing Agents", "Sulfur", "Activated Charcoal", "Phosphorus", "Powdered Metals"),
            hazardType = HazardType.FIRE,
            description = "Strong oxidizer that accelerates combustion and forms deflagrating or explosive mixtures when finely mixed with carbon, sulfur, or metal powders.",
            aliases = listOf("KNO3", "KNO₃", "Saltpeter")
        ),
        IncompatibilityRecord(
            chemicalName = "Pyridine (C₅H₅N)",
            incompatibleWith = listOf("Strong Oxidizers (CrO₃, HNO₃)", "Strong Acids", "Acyl Chlorides", "Maleic Anhydride"),
            hazardType = HazardType.FIRE,
            description = "Flammable aromatic base that reacts exothermically with mineral acids and acyl chlorides and can ignite or explode with chromic or nitric acid.",
            aliases = listOf("C5H5N", "Py")
        ),
        IncompatibilityRecord(
            chemicalName = "Sodium Amide (NaNH₂)",
            incompatibleWith = listOf("Water / Moisture", "Air (Prolonged Storage)", "Alcohols", "Acids", "Halogenated Compounds"),
            hazardType = HazardType.EXPLOSION,
            description = "Reacts violently with water to produce corrosive ammonia and heat; prolonged air exposure forms shock-sensitive explosive oxidation products.",
            aliases = listOf("NaNH2", "NaNH₂", "Sodamide")
        ),
        IncompatibilityRecord(
            chemicalName = "Sodium Hydride (NaH)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "Acids", "DMSO (Heated)", "DMF (Heated)"),
            hazardType = HazardType.FIRE,
            description = "Liberates flammable hydrogen gas violently upon contact with water or acids; heated mixtures with DMSO or DMF can undergo thermal runaway explosions.",
            aliases = listOf("NaH")
        ),
        IncompatibilityRecord(
            chemicalName = "Sodium Peroxide (Na₂O₂)",
            incompatibleWith = listOf("Water", "Alcohols", "Glacial Acetic Acid", "Powdered Metals", "Combustible Organics"),
            hazardType = HazardType.FIRE,
            description = "Reacts vigorously with water releasing oxygen and intense heat, causing spontaneous ignition on contact with paper, alcohols, or acetic acid.",
            aliases = listOf("Na2O2", "Na₂O₂")
        ),
        IncompatibilityRecord(
            chemicalName = "Tetrahydrofuran (THF)",
            incompatibleWith = listOf("Oxygen / Air", "Strong Oxidizers", "Strong Acids", "Bromine"),
            hazardType = HazardType.EXPLOSION,
            description = "Peroxide-forming ether solvent that accumulates shock-sensitive peroxides over time and can detonate if evaporated or distilled to dryness.",
            aliases = listOf("THF", "C4H8O")
        ),
        IncompatibilityRecord(
            chemicalName = "Thionyl Chloride (SOCl₂)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "Amines", "DMSO", "Strong Bases"),
            hazardType = HazardType.TOXIC_GAS,
            description = "Reacts violently with water to evolve toxic sulfur dioxide (SO₂) and corrosive hydrogen chloride (HCl) gases; reacts explosively with DMSO.",
            aliases = listOf("SOCl2", "SOCl₂")
        ),
        IncompatibilityRecord(
            chemicalName = "Titanium Tetrachloride (TiCl₄)",
            incompatibleWith = listOf("Water / Moisture", "Alcohols", "Alkali Metals", "Urea"),
            hazardType = HazardType.CORROSIVE_FUMES,
            description = "Reacts vigorously with water and ambient humidity to generate dense, choking clouds of corrosive hydrogen chloride gas and titanium dioxide.",
            aliases = listOf("TiCl4", "TiCl₄")
        ),
        IncompatibilityRecord(
            chemicalName = "Triethylamine (TEA)",
            incompatibleWith = listOf("Strong Oxidizers", "Strong Acids", "Acid Chlorides", "Halogenated Solvents"),
            hazardType = HazardType.FIRE,
            description = "Flammable organic amine base that reacts strongly exothermically with mineral acids and acyl halides and can ignite with strong oxidizers.",
            aliases = listOf("TEA", "Et3N", "NEt3")
        )
    ).sortedBy { it.chemicalName.lowercase() }

    val filteredRecords: StateFlow<List<IncompatibilityRecord>> = _searchQuery
        .map { query ->
            val trimmed = query.trim()
            if (trimmed.isBlank()) {
                allRecords
            } else {
                val lowerQuery = trimmed.lowercase()
                allRecords.filter { record ->
                    record.chemicalName.lowercase().contains(lowerQuery) ||
                        record.aliases.any { it.lowercase().contains(lowerQuery) } ||
                        record.incompatibleWith.any { it.lowercase().contains(lowerQuery) } ||
                        record.hazardType.displayName.lowercase().contains(lowerQuery) ||
                        record.description.lowercase().contains(lowerQuery)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = allRecords
        )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }
}
