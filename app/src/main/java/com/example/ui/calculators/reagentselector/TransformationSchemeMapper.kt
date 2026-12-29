package com.example.ui.calculators.reagentselector

import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.SyntheticTransformation

private data class MotifPair(
    val reactant: FunctionalGroupMotif,
    val product: FunctionalGroupMotif,
    val isEquilibrium: Boolean = false,
    val stereoBadge: String? = null,
    val reagentOverride: String? = null
)

/**
 * Maps every SyntheticTransformation in LabRAC's curated database (t1–t104)
 * to a chemically accurate offline ReactionSchemeSpec, with a smart keyword
 * fallback for any future entries added to the repository.
 */
object TransformationSchemeMapper {

    private val EXPLICIT_SCHEMES: Map<String, MotifPair> = mapOf(
        // t1 – t20
        "t1" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.SECONDARY_ALCOHOL),
        "t2" to MotifPair(FunctionalGroupMotif.ESTER, FunctionalGroupMotif.ALDEHYDE),
        "t3" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ALDEHYDE),
        "t4" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.CARBOXYLIC_ACID),
        "t5" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.SECONDARY_AMINE),
        "t6" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.EPOXIDE, stereoBadge = "syn"),
        "t7" to MotifPair(FunctionalGroupMotif.ALDEHYDE, FunctionalGroupMotif.ALKENE),
        "t8" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ESTER, reagentOverride = "Ac₂O"),
        "t9" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ACYL_ARENE, reagentOverride = "AcCl / AlCl₃"),
        "t10" to MotifPair(FunctionalGroupMotif.ALDEHYDE, FunctionalGroupMotif.CARBOXYLIC_ACID),
        "t11" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.PRIMARY_ALCOHOL, stereoBadge = "Sₙ1"),
        "t12" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.ALKANE),
        "t13" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Anti-Markovnikov"),
        "t14" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ARYL_HALIDE, reagentOverride = "Br₂ / FeBr₃"),
        "t15" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ARYL_HALIDE, reagentOverride = "Cl₂ / FeCl₃"),
        "t16" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ALKYLARENE),
        "t17" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.THIOACETAL, isEquilibrium = true),
        "t18" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.PRIMARY_ALCOHOL, stereoBadge = "Anti-Markovnikov"),
        "t19" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKYNE, FunctionalGroupMotif.ALDEHYDE, stereoBadge = "Anti-Markovnikov"),
        "t20" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.VIC_DIHALIDE, stereoBadge = "anti"),

        // t21 – t40
        "t21" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.TOSYLATE_MESYLATE),
        "t22" to MotifPair(FunctionalGroupMotif.AMIDE, FunctionalGroupMotif.PRIMARY_AMINE),
        "t23" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.AMIDE),
        "t24" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.ALDEHYDE),
        "t25" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.ESTER, reagentOverride = "CH₂N₂"),
        "t26" to MotifPair(FunctionalGroupMotif.GRIGNARD_RMGX, FunctionalGroupMotif.GENERIC_SUBSTRATE("R–D")),
        "t27" to MotifPair(FunctionalGroupMotif.ESTER, FunctionalGroupMotif.ALDEHYDE),
        "t28" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ALDEHYDE, reagentOverride = "DMP"),
        "t29" to MotifPair(FunctionalGroupMotif.NITROARENE, FunctionalGroupMotif.ANILINE),
        "t30" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ARYL_HALIDE, reagentOverride = "Br₂ / FeBr₃"),
        "t31" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ARYL_HALIDE, reagentOverride = "Cl₂ / FeCl₃"),
        "t32" to MotifPair(FunctionalGroupMotif.ALDEHYDE, FunctionalGroupMotif.SECONDARY_ALCOHOL),
        "t33" to MotifPair(FunctionalGroupMotif.EPOXIDE, FunctionalGroupMotif.PRIMARY_ALCOHOL, stereoBadge = "anti"),
        "t34" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.ALKANE, stereoBadge = "syn"),
        "t35" to MotifPair(FunctionalGroupMotif.SECONDARY_ALCOHOL, FunctionalGroupMotif.ALKENE, stereoBadge = "Zaitsev"),
        "t36" to MotifPair(FunctionalGroupMotif.ACETAL, FunctionalGroupMotif.KETONE, isEquilibrium = true),
        "t37" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Markovnikov"),
        "t38" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Anti-Markovnikov"),
        "t39" to MotifPair(FunctionalGroupMotif.TERTIARY_ALCOHOL, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Sₙ1"),
        "t40" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.CARBOXYLIC_ACID, reagentOverride = "Jones (CrO₃)"),

        // t41 – t60
        "t41" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.SECONDARY_ALCOHOL, stereoBadge = "Markovnikov"),
        "t42" to MotifPair(FunctionalGroupMotif.ALKYNE, FunctionalGroupMotif.KETONE, stereoBadge = "Markovnikov"),
        "t43" to MotifPair(FunctionalGroupMotif.ETHER, FunctionalGroupMotif.ALKYL_HALIDE),
        "t44" to MotifPair(FunctionalGroupMotif.VICINAL_DIOL, FunctionalGroupMotif.ALDEHYDE),
        "t45" to MotifPair(FunctionalGroupMotif.ANILINE, FunctionalGroupMotif.DIAZONIUM),
        "t46" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.NITROARENE, reagentOverride = "HNO₃ / H₂SO₄"),
        "t47" to MotifPair(FunctionalGroupMotif.ALKYLBORANE, FunctionalGroupMotif.PRIMARY_ALCOHOL, stereoBadge = "syn"),
        "t48" to MotifPair(FunctionalGroupMotif.SECONDARY_ALCOHOL, FunctionalGroupMotif.ALKENE, stereoBadge = "Zaitsev"),
        "t49" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.ESTER, isEquilibrium = true),
        "t50" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.CARBOXYLIC_ACID),
        "t51" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.VICINAL_DIOL, stereoBadge = "syn"),
        "t52" to MotifPair(FunctionalGroupMotif.ALKYLARENE, FunctionalGroupMotif.BENZOIC_ACID),
        "t53" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.TERMINAL_ALKENE, stereoBadge = "Hofmann"),
        "t54" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.PRIMARY_AMINE, stereoBadge = "Sₙ2"),
        "t55" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ENOLATE, stereoBadge = "Kinetic"),
        "t56" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.CYCLOHEXADIENE),
        "t57" to MotifPair(FunctionalGroupMotif.ALKYNE, FunctionalGroupMotif.CIS_ALKENE, stereoBadge = "cis (Z)"),
        "t58" to MotifPair(FunctionalGroupMotif.ACID_CHLORIDE, FunctionalGroupMotif.ALDEHYDE),
        "t59" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.EPOXIDE, stereoBadge = "syn"),
        "t60" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ESTER),

        // t61 – t80
        "t61" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.GRIGNARD_RMGX),
        "t62" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.TOSYLATE_MESYLATE),
        "t63" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.AZIDE, stereoBadge = "Inversion (Sₙ2)"),
        "t64" to MotifPair(FunctionalGroupMotif.ALKYNE, FunctionalGroupMotif.TRANS_ALKENE, stereoBadge = "trans (E)"),
        "t65" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.SECONDARY_AMINE),
        "t66" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.SECONDARY_AMINE),
        "t67" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.GENERIC_SUBSTRATE("R–O⁻ Na⁺")),
        "t68" to MotifPair(FunctionalGroupMotif.VICINAL_DIOL, FunctionalGroupMotif.ALDEHYDE),
        "t69" to MotifPair(FunctionalGroupMotif.VIC_DIHALIDE, FunctionalGroupMotif.ALKYNE, stereoBadge = "2 × E2"),
        "t70" to MotifPair(FunctionalGroupMotif.ESTER, FunctionalGroupMotif.CARBOXYLIC_ACID),
        "t71" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.ALKENE, stereoBadge = "Zaitsev (E2)"),
        "t72" to MotifPair(FunctionalGroupMotif.ALKYLARENE, FunctionalGroupMotif.BENZYL_HALIDE),
        "t73" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.HALOHYDRIN, stereoBadge = "anti"),
        "t74" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.OXIME, isEquilibrium = true),
        "t75" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ALKANE),
        "t76" to MotifPair(FunctionalGroupMotif.ALKYNE, FunctionalGroupMotif.CIS_ALKENE, stereoBadge = "cis (Z)"),
        "t77" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.ALDEHYDE),
        "t78" to MotifPair(FunctionalGroupMotif.ENONE, FunctionalGroupMotif.KETONE, stereoBadge = "1,4-Addition"),
        "t79" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.TERTIARY_ALCOHOL),
        "t80" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.VICINAL_DIOL, stereoBadge = "syn"),

        // t81 – t104
        "t81" to MotifPair(FunctionalGroupMotif.VICINAL_DIOL, FunctionalGroupMotif.ALDEHYDE),
        "t82" to MotifPair(FunctionalGroupMotif.SECONDARY_ALCOHOL, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Inversion (Sₙ2)"),
        "t83" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.ACID_CHLORIDE),
        "t84" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.GEM_DIHALIDE),
        "t85" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.ANHYDRIDE),
        "t86" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.ALKANE, stereoBadge = "syn"),
        "t87" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.CYCLOHEXANE),
        "t88" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ALDEHYDE, reagentOverride = "PCC"),
        "t89" to MotifPair(FunctionalGroupMotif.SECONDARY_ALCOHOL, FunctionalGroupMotif.ALKENE, stereoBadge = "Zaitsev"),
        "t90" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ALKENE),
        "t91" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.TOSYLATE_MESYLATE),
        "t92" to MotifPair(FunctionalGroupMotif.THIOACETAL, FunctionalGroupMotif.ALKANE),
        "t93" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Anti-Markovnikov"),
        "t94" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ARYL_SULFONIC_ACID, isEquilibrium = true),
        "t95" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ALKYL_HALIDE, reagentOverride = "SOBr₂"),
        "t96" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ACID_CHLORIDE, reagentOverride = "SOCl₂"),
        "t97" to MotifPair(FunctionalGroupMotif.NITROARENE, FunctionalGroupMotif.ANILINE),
        "t98" to MotifPair(FunctionalGroupMotif.SILYL_ETHER, FunctionalGroupMotif.PRIMARY_ALCOHOL),
        "t99" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.SILYL_ETHER),
        "t100" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.TOSYLATE_MESYLATE),
        "t101" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ACETAL, isEquilibrium = true),
        "t102" to MotifPair(FunctionalGroupMotif.OZONIDE, FunctionalGroupMotif.ALDEHYDE),
        "t103" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.CYCLOPROPANE, stereoBadge = "syn"),
        "t104" to MotifPair(FunctionalGroupMotif.ACYL_ARENE, FunctionalGroupMotif.ALKYLARENE)
    )

    fun resolveScheme(
        transformation: SyntheticTransformation,
        reagentsMap: Map<String, ChemicalReagent> = emptyMap()
    ): ReactionSchemeSpec {
        val pair = EXPLICIT_SCHEMES[transformation.id] ?: MotifPair(
            reactant = inferMotifFromText(transformation.sourceFunctionalGroup),
            product = inferMotifFromText(transformation.targetFunctionalGroup),
            isEquilibrium = transformation.description.contains("equilibrium", ignoreCase = true) ||
                transformation.title.contains("esterification", ignoreCase = true),
            stereoBadge = inferStereoBadge("${transformation.title} ${transformation.targetFunctionalGroup}")
        )

        val primaryChoice = transformation.recommendedReagents.firstOrNull { it.isFirstChoice }
            ?: transformation.recommendedReagents.firstOrNull()

        val primaryReagent = primaryChoice?.let { reagentsMap[it.reagentId] }
        val reagentAbove = pair.reagentOverride
            ?: conciseReagentLabel(primaryReagent, primaryChoice?.reagentId)
        val conditionsBelow = conciseConditions(primaryChoice?.recommendedConditions)

        return ReactionSchemeSpec(
            reactantMotif = pair.reactant,
            productMotif = pair.product,
            reagentAboveArrow = reagentAbove,
            conditionsBelowArrow = conditionsBelow,
            isEquilibrium = pair.isEquilibrium,
            stereoBadge = pair.stereoBadge
        )
    }

    private fun conciseReagentLabel(reagent: ChemicalReagent?, fallbackId: String?): String {
        if (reagent == null) {
            return fallbackId?.replace("_", " ")?.replaceFirstChar { it.uppercase() } ?: "Reagent"
        }
        val rawFormula = reagent.formula
            .substringBefore(" (")
            .trim()
        // Use formula when concise & readable; otherwise use commonName/short name
        return when {
            rawFormula.isNotBlank() && rawFormula.length <= 16 -> rawFormula
            !reagent.commonName.isNullOrBlank() && reagent.commonName.length <= 16 -> reagent.commonName
            else -> reagent.name.substringBefore(" (").take(18).trim()
        }
    }

    private fun conciseConditions(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val firstClause = raw
            .substringBefore(";")
            .substringBefore(". ")
            .trim()
        return if (firstClause.length <= 24) {
            firstClause
        } else {
            val trimmed = firstClause.take(22)
            val lastSpace = trimmed.lastIndexOf(' ')
            (if (lastSpace > 10) trimmed.substring(0, lastSpace) else trimmed).trimEnd(',', ';') + "…"
        }
    }

    private fun inferStereoBadge(text: String): String? {
        val lower = text.lowercase()
        return when {
            "anti-markovnikov" in lower -> "Anti-Markovnikov"
            "markovnikov" in lower -> "Markovnikov"
            "cis-alkene" in lower || "(z)" in lower -> "cis (Z)"
            "trans-alkene" in lower || "(e)" in lower -> "trans (E)"
            "syn-" in lower || "syn " in lower -> "syn"
            "anti-" in lower || "trans-halohydrin" in lower -> "anti"
            "inversion" in lower -> "Inversion (Sₙ2)"
            "zaitsev" in lower -> "Zaitsev"
            "hofmann" in lower -> "Hofmann"
            else -> null
        }
    }

    fun inferMotifFromText(raw: String): FunctionalGroupMotif {
        val lower = raw.lowercase()
        return when {
            "diazonium" in lower -> FunctionalGroupMotif.DIAZONIUM
            "sulfonic" in lower -> FunctionalGroupMotif.ARYL_SULFONIC_ACID
            "benzoic" in lower -> FunctionalGroupMotif.BENZOIC_ACID
            "benzyl" in lower && ("halide" in lower || "brom" in lower || "chlor" in lower) -> FunctionalGroupMotif.BENZYL_HALIDE
            "nitroarene" in lower || ("aromatic" in lower && "nitro" in lower) -> FunctionalGroupMotif.NITROARENE
            "aniline" in lower -> FunctionalGroupMotif.ANILINE
            "phenol" in lower -> FunctionalGroupMotif.PHENOL
            "aryl" in lower && ("halide" in lower || "brom" in lower || "chlor" in lower || "iod" in lower) -> FunctionalGroupMotif.ARYL_HALIDE
            "acyl" in lower && ("arene" in lower || "aryl" in lower || "ketone" in lower) -> FunctionalGroupMotif.ACYL_ARENE
            "alkylarene" in lower || "alkylbenzene" in lower -> FunctionalGroupMotif.ALKYLARENE
            "benzene" in lower || "aromatic ring" in lower || "arene" in lower -> FunctionalGroupMotif.BENZENE
            "cyclohexadiene" in lower -> FunctionalGroupMotif.CYCLOHEXADIENE
            "cyclohexane" in lower -> FunctionalGroupMotif.CYCLOHEXANE
            "cyclopropane" in lower -> FunctionalGroupMotif.CYCLOPROPANE
            "ozonide" in lower -> FunctionalGroupMotif.OZONIDE
            "enolate" in lower -> FunctionalGroupMotif.ENOLATE
            "enone" in lower || "unsaturated ketone" in lower -> FunctionalGroupMotif.ENONE
            "epoxide" in lower || "oxirane" in lower -> FunctionalGroupMotif.EPOXIDE
            "vicinal diol" in lower || "1,2-diol" in lower || "glycol" in lower -> FunctionalGroupMotif.VICINAL_DIOL
            "thioacetal" in lower || "thioketal" in lower || "dithiane" in lower -> FunctionalGroupMotif.THIOACETAL
            "acetal" in lower || "ketal" in lower -> FunctionalGroupMotif.ACETAL
            "silyl ether" in lower || "tms" in lower -> FunctionalGroupMotif.SILYL_ETHER
            "tosylate" in lower || "mesylate" in lower || "brosylate" in lower || "sulfonate" in lower -> FunctionalGroupMotif.TOSYLATE_MESYLATE
            "halohydrin" in lower -> FunctionalGroupMotif.HALOHYDRIN
            "vicinal" in lower && ("dibrom" in lower || "dihal" in lower) -> FunctionalGroupMotif.VIC_DIHALIDE
            "gem-" in lower && ("dichl" in lower || "dihal" in lower) -> FunctionalGroupMotif.GEM_DIHALIDE
            "grignard" in lower || "r-mg" in lower -> FunctionalGroupMotif.GRIGNARD_RMGX
            "borane" in lower -> FunctionalGroupMotif.ALKYLBORANE
            "azide" in lower -> FunctionalGroupMotif.AZIDE
            "oxime" in lower -> FunctionalGroupMotif.OXIME
            "imine" in lower -> FunctionalGroupMotif.IMINE
            "nitrile" in lower -> FunctionalGroupMotif.NITRILE
            "amide" in lower -> FunctionalGroupMotif.AMIDE
            "secondary amine" in lower || "substituted amine" in lower -> FunctionalGroupMotif.SECONDARY_AMINE
            "amine" in lower -> FunctionalGroupMotif.PRIMARY_AMINE
            "nitro" in lower -> FunctionalGroupMotif.NITRO_ALKANE
            "thiol" in lower -> FunctionalGroupMotif.THIOL
            "sulfone" in lower -> FunctionalGroupMotif.SULFONE
            "sulfoxide" in lower -> FunctionalGroupMotif.SULFOXIDE
            "sulfide" in lower -> FunctionalGroupMotif.SULFIDE
            "anhydride" in lower -> FunctionalGroupMotif.ANHYDRIDE
            "acid chloride" in lower || "acyl chloride" in lower || "acyl halide" in lower -> FunctionalGroupMotif.ACID_CHLORIDE
            "carboxylic" in lower -> FunctionalGroupMotif.CARBOXYLIC_ACID
            "ester" in lower || "lactone" in lower -> FunctionalGroupMotif.ESTER
            "aldehyde" in lower -> FunctionalGroupMotif.ALDEHYDE
            "ketone" in lower -> FunctionalGroupMotif.KETONE
            "tertiary alcohol" in lower -> FunctionalGroupMotif.TERTIARY_ALCOHOL
            "secondary alcohol" in lower -> FunctionalGroupMotif.SECONDARY_ALCOHOL
            "alcohol" in lower -> FunctionalGroupMotif.PRIMARY_ALCOHOL
            "ether" in lower -> FunctionalGroupMotif.ETHER
            "halide" in lower || "bromide" in lower || "chloride" in lower || "iodide" in lower -> FunctionalGroupMotif.ALKYL_HALIDE
            "terminal alkyne" in lower -> FunctionalGroupMotif.TERMINAL_ALKYNE
            "alkyne" in lower -> FunctionalGroupMotif.ALKYNE
            "cis-alkene" in lower -> FunctionalGroupMotif.CIS_ALKENE
            "trans-alkene" in lower -> FunctionalGroupMotif.TRANS_ALKENE
            "diene" in lower -> FunctionalGroupMotif.CONJUGATED_DIENE
            "alkene" in lower || "olefin" in lower -> FunctionalGroupMotif.ALKENE
            "alkane" in lower -> FunctionalGroupMotif.ALKANE
            else -> FunctionalGroupMotif.GENERIC_SUBSTRATE(raw.substringBefore(" (").take(18).trim().ifBlank { "Substrate" })
        }
    }
}
