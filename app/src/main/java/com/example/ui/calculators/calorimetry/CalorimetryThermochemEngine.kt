package com.example.ui.calculators.calorimetry

import java.util.Locale
import java.util.UUID
import kotlin.math.abs

enum class HessBondsMode(val label: String) {
    HESS_FORMATION("Standard Formation (ΔHf° & S°)"),
    BOND_ENTHALPY("Bond Enthalpies (BDE)")
}

enum class SafetyMediumInputMode(val label: String) {
    VOLUME_ML("Volume (mL)"),
    MASS_G("Total Mass (g)")
}

data class ThermoSpecies(
    val id: String,
    val formula: String,
    val name: String,
    val phase: String,
    val dHfKjMol: Double,
    val sJMolK: Double,
    val dGfKjMol: Double
) {
    val displayLabel: String get() = "$formula($phase)"
}

object StandardSpeciesCatalog {
    // 298.15 K standard NIST/textbook thermodynamic data (ΔHf° & ΔGf° in kJ/mol, S° in J/(mol·K))
    val species: List<ThermoSpecies> = listOf(
        ThermoSpecies("h2o_l", "H₂O", "Water (liquid)", "l", -285.83, 69.95, -237.13),
        ThermoSpecies("h2o_g", "H₂O", "Water (vapor)", "g", -241.83, 188.84, -228.57),
        ThermoSpecies("co2_g", "CO₂", "Carbon dioxide", "g", -393.51, 213.79, -394.36),
        ThermoSpecies("co_g", "CO", "Carbon monoxide", "g", -110.53, 197.66, -137.17),
        ThermoSpecies("ch4_g", "CH₄", "Methane", "g", -74.87, 186.25, -50.72),
        ThermoSpecies("c2h6_g", "C₂H₆", "Ethane", "g", -84.00, 229.16, -32.82),
        ThermoSpecies("c2h4_g", "C₂H₄", "Ethylene", "g", 52.40, 219.32, 68.46),
        ThermoSpecies("c2h2_g", "C₂H₂", "Acetylene", "g", 227.40, 200.93, 209.20),
        ThermoSpecies("c3h8_g", "C₃H₈", "Propane", "g", -103.85, 270.31, -23.47),
        ThermoSpecies("c4h10_g", "C₄H₁₀", "n-Butane", "g", -125.70, 310.20, -17.15),
        ThermoSpecies("ch3oh_l", "CH₃OH", "Methanol", "l", -238.66, 126.80, -166.27),
        ThermoSpecies("c2h5oh_l", "C₂H₅OH", "Ethanol", "l", -277.69, 160.70, -174.78),
        ThermoSpecies("c6h6_l", "C₆H₆", "Benzene", "l", 49.00, 173.40, 124.50),
        ThermoSpecies("ch3cooh_l", "CH₃COOH", "Acetic acid", "l", -484.50, 159.80, -389.90),
        ThermoSpecies("ch3coch3_l", "CH₃COCH₃", "Acetone", "l", -248.10, 200.40, -155.40),
        ThermoSpecies("glucose_s", "C₆H₁₂O₆", "D-Glucose", "s", -1273.30, 212.10, -910.40),
        ThermoSpecies("sucrose_s", "C₁₂H₂₂O₁₁", "Sucrose", "s", -2226.10, 360.20, -1544.70),
        ThermoSpecies("c_gr", "C", "Carbon (graphite)", "s", 0.0, 5.74, 0.0),
        ThermoSpecies("c_dia", "C", "Carbon (diamond)", "s", 1.895, 2.38, 2.90),
        ThermoSpecies("o2_g", "O₂", "Oxygen", "g", 0.0, 205.15, 0.0),
        ThermoSpecies("o3_g", "O₃", "Ozone", "g", 142.70, 238.93, 163.20),
        ThermoSpecies("h2_g", "H₂", "Hydrogen", "g", 0.0, 130.68, 0.0),
        ThermoSpecies("n2_g", "N₂", "Nitrogen", "g", 0.0, 191.61, 0.0),
        ThermoSpecies("nh3_g", "NH₃", "Ammonia", "g", -45.90, 192.78, -16.45),
        ThermoSpecies("nh3_aq", "NH₃", "Ammonia (aq)", "aq", -80.29, 111.30, -26.50),
        ThermoSpecies("no_g", "NO", "Nitric oxide", "g", 90.29, 210.76, 86.55),
        ThermoSpecies("no2_g", "NO₂", "Nitrogen dioxide", "g", 33.10, 240.06, 51.31),
        ThermoSpecies("n2o_g", "N₂O", "Nitrous oxide", "g", 82.05, 219.99, 104.20),
        ThermoSpecies("n2o4_g", "N₂O₄", "Dinitrogen tetroxide", "g", 9.16, 304.29, 97.89),
        ThermoSpecies("hcl_g", "HCl", "Hydrogen chloride", "g", -92.31, 186.90, -95.30),
        ThermoSpecies("hcl_aq", "HCl", "Hydrochloric acid", "aq", -167.16, 56.50, -131.23),
        ThermoSpecies("h2so4_l", "H₂SO₄", "Sulfuric acid (conc.)", "l", -814.00, 156.90, -690.00),
        ThermoSpecies("h2so4_aq", "H₂SO₄", "Sulfuric acid (aq)", "aq", -909.27, 20.10, -744.53),
        ThermoSpecies("hno3_aq", "HNO₃", "Nitric acid (aq)", "aq", -207.36, 146.40, -111.25),
        ThermoSpecies("naoh_s", "NaOH", "Sodium hydroxide (s)", "s", -425.61, 64.46, -379.49),
        ThermoSpecies("naoh_aq", "NaOH", "Sodium hydroxide (aq)", "aq", -470.11, 48.10, -419.15),
        ThermoSpecies("koh_aq", "KOH", "Potassium hydroxide (aq)", "aq", -482.37, 91.60, -440.50),
        ThermoSpecies("nacl_s", "NaCl", "Sodium chloride (s)", "s", -411.15, 72.13, -384.14),
        ThermoSpecies("nacl_aq", "NaCl", "Sodium chloride (aq)", "aq", -407.27, 115.50, -393.13),
        ThermoSpecies("kcl_s", "KCl", "Potassium chloride", "s", -436.75, 82.59, -409.14),
        ThermoSpecies("caco3_s", "CaCO₃", "Calcium carbonate", "s", -1206.92, 92.90, -1128.79),
        ThermoSpecies("cao_s", "CaO", "Calcium oxide", "s", -634.92, 38.10, -603.30),
        ThermoSpecies("na2co3_s", "Na₂CO₃", "Sodium carbonate", "s", -1130.77, 135.00, -1044.44),
        ThermoSpecies("nahco3_s", "NaHCO₃", "Sodium bicarbonate", "s", -950.81, 101.70, -851.00),
        ThermoSpecies("fe2o3_s", "Fe₂O₃", "Iron(III) oxide", "s", -824.20, 87.40, -742.20),
        ThermoSpecies("fe_s", "Fe", "Iron (solid)", "s", 0.0, 27.28, 0.0),
        ThermoSpecies("al2o3_s", "Al₂O₃", "Aluminum oxide", "s", -1675.70, 50.92, -1582.30),
        ThermoSpecies("al_s", "Al", "Aluminum (solid)", "s", 0.0, 28.30, 0.0),
        ThermoSpecies("mg_s", "Mg", "Magnesium (solid)", "s", 0.0, 32.67, 0.0),
        ThermoSpecies("mgo_s", "MgO", "Magnesium oxide", "s", -601.60, 26.95, -569.30),
        ThermoSpecies("cu_s", "Cu", "Copper (solid)", "s", 0.0, 33.15, 0.0),
        ThermoSpecies("cuo_s", "CuO", "Copper(II) oxide", "s", -157.30, 42.63, -129.70),
        ThermoSpecies("h2o2_l", "H₂O₂", "Hydrogen peroxide", "l", -187.78, 109.60, -120.35),
        ThermoSpecies("so2_g", "SO₂", "Sulfur dioxide", "g", -296.83, 248.22, -300.19),
        ThermoSpecies("so3_g", "SO₃", "Sulfur trioxide", "g", -395.72, 256.76, -371.06),
        ThermoSpecies("h2s_g", "H₂S", "Hydrogen sulfide", "g", -20.63, 205.79, -33.56),
        ThermoSpecies("cl2_g", "Cl₂", "Chlorine", "g", 0.0, 223.08, 0.0),
        ThermoSpecies("h_ion_aq", "H⁺", "Hydrogen ion (aq)", "aq", 0.0, 0.0, 0.0),
        ThermoSpecies("oh_ion_aq", "OH⁻", "Hydroxide ion (aq)", "aq", -229.99, -10.75, -157.24)
    )

    fun findById(id: String): ThermoSpecies? = species.firstOrNull { it.id == id }
}

data class ReactionParticipantRow(
    val id: String = UUID.randomUUID().toString(),
    val speciesId: String,
    val label: String,
    val phase: String,
    val coeffText: String = "1",
    val dHfKjMol: Double,
    val sJMolK: Double,
    val dGfKjMol: Double,
    val isCustom: Boolean = false
)

enum class HessPreset(val title: String, val equation: String) {
    METHANE_COMBUSTION("Methane Combustion", "CH₄(g) + 2 O₂(g) → CO₂(g) + 2 H₂O(l)"),
    HABER_AMMONIA("Haber Ammonia", "N₂(g) + 3 H₂(g) → 2 NH₃(g)"),
    CACO3_DECOMP("CaCO₃ Decomposition", "CaCO₃(s) → CaO(s) + CO₂(g)"),
    ACID_BASE_NEUTRALIZATION("Acid–Base Neutralization", "H⁺(aq) + OH⁻(aq) → H₂O(l)")
}

object HessPresets {
    private fun row(speciesId: String, coeff: String): ReactionParticipantRow {
        val sp = StandardSpeciesCatalog.findById(speciesId)
            ?: error("Missing species $speciesId")
        return ReactionParticipantRow(
            speciesId = sp.id,
            label = sp.formula,
            phase = sp.phase,
            coeffText = coeff,
            dHfKjMol = sp.dHfKjMol,
            sJMolK = sp.sJMolK,
            dGfKjMol = sp.dGfKjMol
        )
    }

    fun reactantsAndProducts(preset: HessPreset): Pair<List<ReactionParticipantRow>, List<ReactionParticipantRow>> =
        when (preset) {
            HessPreset.METHANE_COMBUSTION ->
                listOf(row("ch4_g", "1"), row("o2_g", "2")) to listOf(row("co2_g", "1"), row("h2o_l", "2"))
            HessPreset.HABER_AMMONIA ->
                listOf(row("n2_g", "1"), row("h2_g", "3")) to listOf(row("nh3_g", "2"))
            HessPreset.CACO3_DECOMP ->
                listOf(row("caco3_s", "1")) to listOf(row("cao_s", "1"), row("co2_g", "1"))
            HessPreset.ACID_BASE_NEUTRALIZATION ->
                listOf(row("h_ion_aq", "1"), row("oh_ion_aq", "1")) to listOf(row("h2o_l", "1"))
        }
}

data class HessResult(
    val dHrKjMol: Double,
    val dSrJMolK: Double,
    val dGrKjMol: Double,
    val dGrFromGibbsTableKjMol: Double,
    val isExothermic: Boolean,
    val isSpontaneous: Boolean,
    val equationSummary: String,
    val stepLines: List<String>
)

data class BondCatalogEntry(
    val id: String,
    val label: String,
    val bdeKjMol: Double
)

object BondCatalog {
    val entries: List<BondCatalogEntry> = listOf(
        BondCatalogEntry("c_h", "C–H", 413.0),
        BondCatalogEntry("c_c", "C–C", 348.0),
        BondCatalogEntry("c_dc", "C=C", 614.0),
        BondCatalogEntry("c_tc", "C≡C", 839.0),
        BondCatalogEntry("c_o", "C–O", 358.0),
        BondCatalogEntry("c_do_co2", "C=O (CO₂)", 799.0),
        BondCatalogEntry("c_do_carb", "C=O (C=O)", 745.0),
        BondCatalogEntry("o_h", "O–H", 463.0),
        BondCatalogEntry("o_do", "O=O", 498.0),
        BondCatalogEntry("o_o", "O–O", 146.0),
        BondCatalogEntry("n_h", "N–H", 391.0),
        BondCatalogEntry("n_tn", "N≡N", 945.0),
        BondCatalogEntry("c_n", "C–N", 305.0),
        BondCatalogEntry("c_cl", "C–Cl", 328.0),
        BondCatalogEntry("c_br", "C–Br", 276.0),
        BondCatalogEntry("h_h", "H–H", 436.0),
        BondCatalogEntry("h_cl", "H–Cl", 431.0),
        BondCatalogEntry("cl_cl", "Cl–Cl", 242.0),
        BondCatalogEntry("s_h", "S–H", 339.0)
    )
}

data class BondCountRow(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val bdeKjMol: Double,
    val countText: String = "1",
    val isCustom: Boolean = false
)

data class BdeResult(
    val sumBrokenKj: Double,
    val sumFormedKj: Double,
    val deltaHEstKjMol: Double,
    val isExothermic: Boolean,
    val stepLines: List<String>
)

enum class SafetySolventPreset(
    val label: String,
    val cpJPerGC: Double?,
    val densityGPerMl: Double?,
    val boilingPointC: Double?
) {
    WATER("Water", 4.184, 1.000, 100.0),
    METHANOL("Methanol", 2.51, 0.792, 65.0),
    ETHANOL("Ethanol", 2.44, 0.789, 78.0),
    THF("THF", 1.72, 0.889, 66.0),
    DCM("DCM", 1.19, 1.327, 40.0),
    ACETONE("Acetone", 2.17, 0.784, 56.0),
    ETHYL_ACETATE("EtOAc", 1.94, 0.902, 77.0),
    TOLUENE("Toluene", 1.71, 0.867, 111.0),
    DMF("DMF", 2.05, 0.944, 153.0),
    CUSTOM("Custom", null, null, null)
}

enum class SafetyEnthalpyPreset(val label: String, val dHKjMol: Double) {
    ACID_BASE_QUENCH("Acid-Base Quench", -57.0),
    GRIGNARD("Grignard / Organomet.", -250.0),
    NITRATION("Nitration", -135.0),
    PEROXIDE_DECOMP("Peroxide Decomp.", -98.0)
}

enum class StoesselSeverity(val label: String) {
    ENDOTHERMIC("Endothermic Cooling"),
    LOW("Low Severity"),
    MODERATE("Moderate"),
    HIGH("High Severity"),
    CRITICAL("Critical / Runaway Risk")
}

data class SafetyResult(
    val qTotalKj: Double,
    val signedHeatReleasedKj: Double,
    val deltaTadC: Double,
    val tInitC: Double,
    val tMaxC: Double,
    val tBpC: Double,
    val boilOverExcessC: Double,
    val isBoilOverRisk: Boolean,
    val coolingPowerW: Double?,
    val batchMassG: Double,
    val batchVolumeMl: Double,
    val severity: StoesselSeverity,
    val isExothermic: Boolean,
    val targetSafeDeltaTC: Double?,
    val minSafeVolumeMl: Double?,
    val maxSafeMolarityM: Double?,
    val stepLines: List<String>
)

object CalorimetryThermochemEngine {

    const val STANDARD_TEMP_K = 298.15

    fun computeHess(
        reactants: List<ReactionParticipantRow>,
        products: List<ReactionParticipantRow>
    ): Pair<HessResult?, String?> {
        if (reactants.isEmpty() || products.isEmpty()) {
            return null to "Add at least one reactant and one product species."
        }
        var sumHReact = 0.0
        var sumSReact = 0.0
        var sumGReact = 0.0
        var sumHProd = 0.0
        var sumSProd = 0.0
        var sumGProd = 0.0

        val rTerms = mutableListOf<String>()
        val pTerms = mutableListOf<String>()

        for (r in reactants) {
            val nu = CalorimetryEngine.parseDouble(r.coeffText) ?: return null to "Invalid coefficient for ${r.label}."
            if (nu <= 0.0) return null to "Stoichiometric coefficients must be positive."
            sumHReact += nu * r.dHfKjMol
            sumSReact += nu * r.sJMolK
            sumGReact += nu * r.dGfKjMol
            rTerms.add("${if (nu == 1.0) "" else "${CalorimetryEngine.formatNum(nu, 2)} "}${r.label}(${r.phase})")
        }
        for (p in products) {
            val nu = CalorimetryEngine.parseDouble(p.coeffText) ?: return null to "Invalid coefficient for ${p.label}."
            if (nu <= 0.0) return null to "Stoichiometric coefficients must be positive."
            sumHProd += nu * p.dHfKjMol
            sumSProd += nu * p.sJMolK
            sumGProd += nu * p.dGfKjMol
            pTerms.add("${if (nu == 1.0) "" else "${CalorimetryEngine.formatNum(nu, 2)} "}${p.label}(${p.phase})")
        }

        val dHr = sumHProd - sumHReact
        val dSr = sumSProd - sumSReact
        val dGrCalc = dHr - (STANDARD_TEMP_K * dSr) / 1000.0
        val dGrTable = sumGProd - sumGReact
        val eq = "${rTerms.joinToString(" + ")} → ${pTerms.joinToString(" + ")}"

        val steps = listOf(
            "Σν·ΔHf°(prod) = ${CalorimetryEngine.formatSigned(sumHProd, 2)} kJ/mol",
            "Σν·ΔHf°(react) = ${CalorimetryEngine.formatSigned(sumHReact, 2)} kJ/mol",
            "ΔH°rxn = Σprod − Σreact = ${CalorimetryEngine.formatSigned(dHr, 2)} kJ/mol",
            "ΔS°rxn = ${CalorimetryEngine.formatSigned(sumSProd, 2)} − (${CalorimetryEngine.formatSigned(sumSReact, 2)}) = ${CalorimetryEngine.formatSigned(dSr, 2)} J/(mol·K)",
            "ΔG°rxn (298.15 K) = ΔH° − T·ΔS° = ${CalorimetryEngine.formatSigned(dGrCalc, 2)} kJ/mol"
        )

        return HessResult(
            dHrKjMol = dHr,
            dSrJMolK = dSr,
            dGrKjMol = dGrCalc,
            dGrFromGibbsTableKjMol = dGrTable,
            isExothermic = dHr <= 0.0,
            isSpontaneous = dGrCalc < 0.0,
            equationSummary = eq,
            stepLines = steps
        ) to null
    }

    fun computeBde(
        broken: List<BondCountRow>,
        formed: List<BondCountRow>
    ): Pair<BdeResult?, String?> {
        if (broken.isEmpty() && formed.isEmpty()) {
            return null to "Add bonds broken in reactants and bonds formed in products."
        }
        var sumBroken = 0.0
        var sumFormed = 0.0
        for (b in broken) {
            val count = CalorimetryEngine.parseDouble(b.countText) ?: return null to "Invalid bond count for ${b.label}."
            if (count < 0.0) return null to "Bond counts must be non-negative."
            sumBroken += count * b.bdeKjMol
        }
        for (f in formed) {
            val count = CalorimetryEngine.parseDouble(f.countText) ?: return null to "Invalid bond count for ${f.label}."
            if (count < 0.0) return null to "Bond counts must be non-negative."
            sumFormed += count * f.bdeKjMol
        }
        val dH = sumBroken - sumFormed
        val steps = listOf(
            "Σ BDE_broken (reactants, +) = +${CalorimetryEngine.formatNum(sumBroken, 1)} kJ/mol",
            "Σ BDE_formed (products, −) = −${CalorimetryEngine.formatNum(sumFormed, 1)} kJ/mol",
            "ΔH_rxn ≈ Σbroken − Σformed = ${CalorimetryEngine.formatSigned(dH, 1)} kJ/mol"
        )
        return BdeResult(
            sumBrokenKj = sumBroken,
            sumFormedKj = sumFormed,
            deltaHEstKjMol = dH,
            isExothermic = dH <= 0.0,
            stepLines = steps
        ) to null
    }

    fun computeSafety(session: CalorimetrySession): Pair<SafetyResult?, String?> {
        val dH = CalorimetryEngine.parseDouble(session.safetyDeltaHKjText.orEmpty())
            ?: return null to "Enter reaction enthalpy ΔH_rxn (kJ/mol)."
        val molesRaw = CalorimetryEngine.parseDouble(session.safetyMolesText.orEmpty())
            ?: return null to "Enter limiting reagent moles n."
        if (molesRaw <= 0.0) return null to "Moles n must be positive."
        val moles = molesRaw * session.safetyMolesUnitEnum().toMolFactor

        val cp = CalorimetryEngine.parseDouble(session.safetyCpText.orEmpty())
            ?: return null to "Enter medium specific heat cp (J/g·°C)."
        val density = CalorimetryEngine.parseDouble(session.safetyDensityText.orEmpty())
            ?: return null to "Enter solvent density ρ (g/mL)."
        val tBp = CalorimetryEngine.parseDouble(session.safetyBoilingPointCText.orEmpty())
            ?: return null to "Enter solvent boiling point T_bp (°C)."
        if (cp <= 0.0 || density <= 0.0) return null to "Specific heat cp and density ρ must be positive."

        val batchMassG: Double
        val batchVolMl: Double
        if (session.safetyMediumModeEnum() == SafetyMediumInputMode.VOLUME_ML) {
            val v = CalorimetryEngine.parseDouble(session.safetyVolumeMlText.orEmpty())
                ?: return null to "Enter solvent volume (mL)."
            if (v <= 0.0) return null to "Solvent volume must be positive."
            batchVolMl = v
            batchMassG = v * density
        } else {
            val m = CalorimetryEngine.parseDouble(session.safetyMassGText.orEmpty())
                ?: return null to "Enter total batch mass (g)."
            if (m <= 0.0) return null to "Total batch mass must be positive."
            batchMassG = m
            batchVolMl = m / density
        }

        val tInit = CalorimetryEngine.parseDouble(session.safetyInitialTempCText.orEmpty())
            ?: return null to "Enter initial batch temperature T₀ (°C)."
        val addTimeMin = CalorimetryEngine.parseDouble(session.safetyAdditionTimeMinText.orEmpty())?.takeIf { it > 0.0 }

        // q_released = -n * dH (positive when exothermic dH < 0)
        val signedHeatReleasedKj = -moles * dH
        val qTotalKj = abs(signedHeatReleasedKj)
        val deltaTadC = (signedHeatReleasedKj * 1000.0) / (batchMassG * cp)
        val tMaxC = tInit + deltaTadC
        val isExo = dH <= 0.0
        val boilOverExcess = (tMaxC - tBp).coerceAtLeast(0.0)
        val isBoilOver = isExo && tMaxC >= tBp

        val coolingPowerW = addTimeMin?.let { (qTotalKj * 1000.0) / (it * 60.0) }

        val severity = when {
            !isExo -> StoesselSeverity.ENDOTHERMIC
            deltaTadC < 50.0 -> StoesselSeverity.LOW
            deltaTadC < 100.0 -> StoesselSeverity.MODERATE
            deltaTadC < 200.0 -> StoesselSeverity.HIGH
            else -> StoesselSeverity.CRITICAL
        }

        val targetSafeDt = CalorimetryEngine.parseDouble(session.safetyTargetSafeDtText.orEmpty())?.takeIf { it > 0.0 }
        val minSafeVolMl = if (isExo && targetSafeDt != null && qTotalKj > 0.0) {
            val minMassG = (qTotalKj * 1000.0) / (cp * targetSafeDt)
            minMassG / density
        } else null
        val maxSafeMolarity = minSafeVolMl?.takeIf { it > 0.0 }?.let { moles / (it / 1000.0) }

        val steps = buildList {
            add("Q_total = |n · ΔH| = ${CalorimetryEngine.formatNum(moles, 4)} mol × ${CalorimetryEngine.formatNum(abs(dH), 2)} kJ/mol = ${CalorimetryEngine.formatNum(qTotalKj, 2)} kJ")
            add("m_total = ${CalorimetryEngine.formatNum(batchMassG, 1)} g (${CalorimetryEngine.formatNum(batchVolMl, 1)} mL @ ${CalorimetryEngine.formatNum(density, 3)} g/mL)")
            add("ΔT_ad = −n·ΔH / (m·cp) = ${CalorimetryEngine.formatSigned(deltaTadC, 2)} °C")
            add("T_max = T₀ + ΔT_ad = ${CalorimetryEngine.formatNum(tInit, 1)} + (${CalorimetryEngine.formatSigned(deltaTadC, 2)}) = ${CalorimetryEngine.formatNum(tMaxC, 1)} °C (T_bp = ${CalorimetryEngine.formatNum(tBp, 1)} °C)")
            coolingPowerW?.let {
                add("P_cool = Q / t_add = ${CalorimetryEngine.formatNum(it, 1)} W (${CalorimetryEngine.formatNum(it / 1000.0, 3)} kW) over ${CalorimetryEngine.formatNum(addTimeMin, 1)} min")
            }
        }

        return SafetyResult(
            qTotalKj = qTotalKj,
            signedHeatReleasedKj = signedHeatReleasedKj,
            deltaTadC = deltaTadC,
            tInitC = tInit,
            tMaxC = tMaxC,
            tBpC = tBp,
            boilOverExcessC = boilOverExcess,
            isBoilOverRisk = isBoilOver,
            coolingPowerW = coolingPowerW,
            batchMassG = batchMassG,
            batchVolumeMl = batchVolMl,
            severity = severity,
            isExothermic = isExo,
            targetSafeDeltaTC = targetSafeDt,
            minSafeVolumeMl = minSafeVolMl,
            maxSafeMolarityM = maxSafeMolarity,
            stepLines = steps
        ) to null
    }

    fun buildShareReport(uiState: CalorimetryUiState): String {
        val session = uiState.session
        val tab = session.activeTabEnum()
        val energyUnit = session.energyUnitEnum()
        val sb = StringBuilder()
        sb.appendLine("Calorimetry & Reaction Heat Report")
        sb.appendLine("Tab: ${tab.title}")
        sb.appendLine("Display Unit: ${energyUnit.label}")
        sb.appendLine()

        when (tab) {
            CalorimetryTab.LAB_CALORIMETRY -> {
                val mode = session.labModeEnum()
                sb.appendLine("Mode: ${mode.label}")
                when (mode) {
                    LabCalorimetryMode.COFFEE_CUP -> uiState.coffeeCupResult?.let { r ->
                        sb.appendLine("Reaction: ${if (r.isExothermic) "Exothermic" else "Endothermic"}")
                        sb.appendLine("ΔH_rxn = ${CalorimetryEngine.formatSigned(r.deltaHKjPerMol, 2)} kJ/mol (${CalorimetryEngine.formatSigned(r.deltaHKcalPerMol, 2)} kcal/mol)")
                        r.stepLines.forEach { sb.appendLine(it) }
                    } ?: sb.appendLine(uiState.coffeeCupError ?: "Incomplete Coffee-Cup data.")

                    LabCalorimetryMode.BOMB -> uiState.bombResult?.let { r ->
                        sb.appendLine("Reaction: ${if (r.isExothermic) "Exothermic" else "Endothermic"}")
                        sb.appendLine("ΔU_rxn = ${CalorimetryEngine.formatSigned(r.deltaUKjPerMol, 2)} kJ/mol")
                        sb.appendLine("ΔH_rxn = ${CalorimetryEngine.formatSigned(r.deltaHKjPerMol, 2)} kJ/mol (${CalorimetryEngine.formatSigned(r.deltaHKcalPerMol, 2)} kcal/mol)")
                        r.stepLines.forEach { sb.appendLine(it) }
                    } ?: sb.appendLine(uiState.bombError ?: "Incomplete Bomb data.")

                    LabCalorimetryMode.CALIBRATE -> {
                        if (session.calSubModeEnum() == CalibrateSubMode.BENZOIC_ACID) {
                            uiState.benzoicResult?.stepLines?.forEach { sb.appendLine(it) }
                        } else {
                            uiState.waterMixResult?.stepLines?.forEach { sb.appendLine(it) }
                        }
                    }
                }
                uiState.coolingResult?.let { c ->
                    sb.appendLine()
                    sb.appendLine("Cooling-Curve ΔT Extrapolation (t₀ = ${CalorimetryEngine.formatNum(c.mixingTimeT0, 1)} s):")
                    sb.appendLine("Pre @ t₀ = ${CalorimetryEngine.formatNum(c.tPreAtT0, 3)} °C (R²=${String.format(Locale.US, "%.4f", c.preLine.r2)})")
                    sb.appendLine("Post @ t₀ = ${CalorimetryEngine.formatNum(c.tPostAtT0, 3)} °C (R²=${String.format(Locale.US, "%.4f", c.postLine.r2)})")
                    sb.appendLine("ΔT_corr = ${CalorimetryEngine.formatSigned(c.deltaTCorr, 3)} °C")
                }
            }

            CalorimetryTab.HESS_BONDS -> {
                val hMode = session.hessBondsModeEnum()
                sb.appendLine("Mode: ${hMode.label}")
                if (hMode == HessBondsMode.HESS_FORMATION) {
                    uiState.hessResult?.let { h ->
                        sb.appendLine("Equation: ${h.equationSummary}")
                        sb.appendLine("Type: ${if (h.isExothermic) "Exothermic" else "Endothermic"} · ${if (h.isSpontaneous) "Spontaneous (298.15 K)" else "Non-Spontaneous (298.15 K)"}")
                        sb.appendLine()
                        sb.appendLine("Reactants:")
                        session.safeHessReactants().forEach {
                            sb.appendLine("  ${it.coeffText} × ${it.label}(${it.phase}) | ΔHf°=${it.dHfKjMol}, S°=${it.sJMolK}")
                        }
                        sb.appendLine("Products:")
                        session.safeHessProducts().forEach {
                            sb.appendLine("  ${it.coeffText} × ${it.label}(${it.phase}) | ΔHf°=${it.dHfKjMol}, S°=${it.sJMolK}")
                        }
                        sb.appendLine()
                        sb.appendLine("ΔH°rxn = ${CalorimetryEngine.formatSigned(h.dHrKjMol, 2)} kJ/mol")
                        sb.appendLine("ΔS°rxn = ${CalorimetryEngine.formatSigned(h.dSrJMolK, 2)} J/(mol·K)")
                        sb.appendLine("ΔG°rxn = ${CalorimetryEngine.formatSigned(h.dGrKjMol, 2)} kJ/mol")
                    } ?: sb.appendLine(uiState.hessError ?: "Add reactants and products.")
                } else {
                    uiState.bdeResult?.let { b ->
                        sb.appendLine("Bonds Broken (+):")
                        session.safeBdeBroken().forEach { sb.appendLine("  ${it.countText} × ${it.label} (${it.bdeKjMol} kJ/mol)") }
                        sb.appendLine("Bonds Formed (−):")
                        session.safeBdeFormed().forEach { sb.appendLine("  ${it.countText} × ${it.label} (${it.bdeKjMol} kJ/mol)") }
                        sb.appendLine()
                        sb.appendLine("Estimated ΔH_rxn ≈ ${CalorimetryEngine.formatSigned(b.deltaHEstKjMol, 1)} kJ/mol (gas-phase average BDEs)")
                    } ?: sb.appendLine(uiState.bdeError ?: "Add broken and formed bonds.")
                }
            }

            CalorimetryTab.SAFETY_DTAD -> {
                uiState.safetyResult?.let { s ->
                    sb.appendLine("Thermal Severity (Stoessel): ${s.severity.label}")
                    sb.appendLine("Solvent: ${session.safetySolventPresetEnum().label} (T_bp = ${CalorimetryEngine.formatNum(s.tBpC, 1)} °C)")
                    sb.appendLine("Total Heat: ${CalorimetryEngine.formatNum(s.qTotalKj, 2)} kJ")
                    sb.appendLine("ΔT_ad = ${CalorimetryEngine.formatSigned(s.deltaTadC, 2)} °C")
                    sb.appendLine("T_max = ${CalorimetryEngine.formatNum(s.tMaxC, 1)} °C (from T₀ = ${CalorimetryEngine.formatNum(s.tInitC, 1)} °C)")
                    if (s.isBoilOverRisk) {
                        sb.appendLine("WARNING: Boil-over risk! T_max exceeds T_bp by +${CalorimetryEngine.formatNum(s.boilOverExcessC, 1)} °C")
                    }
                    s.coolingPowerW?.let {
                        sb.appendLine("Required Avg Cooling Power: ${CalorimetryEngine.formatNum(it, 1)} W (${CalorimetryEngine.formatNum(it / 1000.0, 3)} kW)")
                    }
                    if (s.minSafeVolumeMl != null && s.maxSafeMolarityM != null && s.targetSafeDeltaTC != null) {
                        sb.appendLine("Safe Dilution (Target ΔT_ad ≤ ${CalorimetryEngine.formatNum(s.targetSafeDeltaTC, 1)} °C): ≥ ${CalorimetryEngine.formatNum(s.minSafeVolumeMl, 1)} mL (≤ ${CalorimetryEngine.formatNum(s.maxSafeMolarityM, 3)} M)")
                    }
                } ?: sb.appendLine(uiState.safetyError ?: "Enter safety parameters.")
            }
        }
        return sb.toString().trimEnd()
    }
}
