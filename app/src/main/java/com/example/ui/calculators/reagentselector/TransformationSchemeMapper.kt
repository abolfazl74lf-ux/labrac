package com.example.ui.calculators.reagentselector

import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.SyntheticTransformation

private data class MotifPair(
    val reactant: FunctionalGroupMotif,
    val product: FunctionalGroupMotif,
    val isEquilibrium: Boolean = false,
    val stereoBadge: String? = null,
    val reagentOverride: String? = null,
    val conditionsOverride: String? = null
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
        "t2" to MotifPair(FunctionalGroupMotif.ESTER, FunctionalGroupMotif.ALDEHYDE, reagentOverride = "DIBAL-H"),
        "t3" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ALDEHYDE, reagentOverride = "DMP"),
        "t4" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.CARBOXYLIC_ACID),
        "t5" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.SECONDARY_AMINE, reagentOverride = "R''NH₂, NaBH(OAc)₃"),
        "t6" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.EPOXIDE, stereoBadge = "syn", reagentOverride = "m-CPBA"),
        "t7" to MotifPair(FunctionalGroupMotif.ALDEHYDE, FunctionalGroupMotif.ALKENE, reagentOverride = "Ph₃P=CHR''", conditionsOverride = "THF"),
        "t8" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ESTER, reagentOverride = "Ac₂O"),
        "t9" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ACYL_ARENE, reagentOverride = "AcCl / AlCl₃"),
        "t10" to MotifPair(FunctionalGroupMotif.ALDEHYDE, FunctionalGroupMotif.CARBOXYLIC_ACID),
        "t11" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.PRIMARY_ALCOHOL, stereoBadge = "Sₙ1"),
        "t12" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.ALKANE, reagentOverride = "Bu₃SnH, AIBN"),
        "t13" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Anti-Markovnikov", reagentOverride = "HBr, AIBN"),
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
        "t23" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.AMIDE, reagentOverride = "DCC, R'NH₂"),
        "t24" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.ALDEHYDE, reagentOverride = "1. O₃, −78 °C", conditionsOverride = "2. Me₂S, DCM"),
        "t25" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.ESTER, reagentOverride = "CH₂N₂"),
        "t26" to MotifPair(FunctionalGroupMotif.GRIGNARD_RMGX, FunctionalGroupMotif.GENERIC_SUBSTRATE("R–D")),
        "t27" to MotifPair(FunctionalGroupMotif.ESTER, FunctionalGroupMotif.ALDEHYDE, reagentOverride = "DIBAL-H"),
        "t28" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ALDEHYDE, reagentOverride = "DMP"),
        "t29" to MotifPair(FunctionalGroupMotif.NITROARENE, FunctionalGroupMotif.ANILINE),
        "t30" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ARYL_HALIDE, reagentOverride = "Br₂ / FeBr₃"),
        "t31" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ARYL_HALIDE, reagentOverride = "Cl₂ / FeCl₃"),
        "t32" to MotifPair(FunctionalGroupMotif.ALDEHYDE, FunctionalGroupMotif.SECONDARY_ALCOHOL),
        "t33" to MotifPair(FunctionalGroupMotif.EPOXIDE, FunctionalGroupMotif.PRIMARY_ALCOHOL, stereoBadge = "anti"),
        "t34" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.ALKANE, stereoBadge = "syn", reagentOverride = "H₂, Pd/C"),
        "t35" to MotifPair(FunctionalGroupMotif.SECONDARY_ALCOHOL, FunctionalGroupMotif.ALKENE, stereoBadge = "Zaitsev"),
        "t36" to MotifPair(FunctionalGroupMotif.ACETAL, FunctionalGroupMotif.KETONE, isEquilibrium = true),
        "t37" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Markovnikov"),
        "t38" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Anti-Markovnikov"),
        "t39" to MotifPair(FunctionalGroupMotif.TERTIARY_ALCOHOL, FunctionalGroupMotif.ALKYL_HALIDE, stereoBadge = "Sₙ1"),
        "t40" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.CARBOXYLIC_ACID, reagentOverride = "Jones (CrO₃)"),

        // t41 – t60
        "t41" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.SECONDARY_ALCOHOL, stereoBadge = "Markovnikov"),
        "t42" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKYNE, FunctionalGroupMotif.METHYL_KETONE, stereoBadge = "Markovnikov", reagentOverride = "HgSO₄, H₂SO₄", conditionsOverride = "Aq. H₂O"),
        "t43" to MotifPair(FunctionalGroupMotif.ETHER, FunctionalGroupMotif.ETHER_CLEAVAGE_PRODUCT("I")),
        "t44" to MotifPair(FunctionalGroupMotif.VICINAL_DIOL, FunctionalGroupMotif.DUAL_ALDEHYDE),
        "t45" to MotifPair(FunctionalGroupMotif.ANILINE, FunctionalGroupMotif.DIAZONIUM, reagentOverride = "NaNO₂, HCl", conditionsOverride = "H₂O, 0–5 °C"),
        "t46" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.NITROARENE, reagentOverride = "HNO₃ / H₂SO₄"),
        "t47" to MotifPair(FunctionalGroupMotif.ALKYLBORANE, FunctionalGroupMotif.PRIMARY_ALCOHOL, stereoBadge = "syn", reagentOverride = "H₂O₂, NaOH"),
        "t48" to MotifPair(FunctionalGroupMotif.SECONDARY_ALCOHOL, FunctionalGroupMotif.ALKENE, stereoBadge = "Zaitsev"),
        "t49" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.ESTER, isEquilibrium = true),
        "t50" to MotifPair(FunctionalGroupMotif.METHYL_KETONE, FunctionalGroupMotif.HALOFORM_PRODUCT, reagentOverride = "I₂, NaOH", conditionsOverride = "H₂O, then H₃O⁺"),
        "t51" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.VICINAL_DIOL, stereoBadge = "syn"),
        "t52" to MotifPair(FunctionalGroupMotif.ALKYLARENE, FunctionalGroupMotif.BENZOIC_ACID),
        "t53" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.TERMINAL_ALKENE, stereoBadge = "Hofmann"),
        "t54" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.PRIMARY_AMINE, stereoBadge = "Sₙ2", reagentOverride = "1. K-Phthalimide", conditionsOverride = "2. N₂H₄, EtOH"),
        "t55" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ENOLATE, stereoBadge = "Kinetic", reagentOverride = "LDA"),
        "t56" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.CYCLOHEXADIENE_1_4, reagentOverride = "Li, NH₃(l)", conditionsOverride = "THF, t-BuOH, −33 °C"),
        "t57" to MotifPair(FunctionalGroupMotif.ALKYNE, FunctionalGroupMotif.CIS_ALKENE, stereoBadge = "cis (Z)", reagentOverride = "H₂, Lindlar cat."),
        "t58" to MotifPair(FunctionalGroupMotif.ACID_CHLORIDE, FunctionalGroupMotif.ALDEHYDE),
        "t59" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.EPOXIDE, stereoBadge = "syn", reagentOverride = "m-CPBA"),
        "t60" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ESTER, reagentOverride = "m-CPBA"),

        // t61 – t80
        "t61" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.GRIGNARD_RMGX),
        "t62" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.SULFONATE_ESTER("OMs")),
        "t63" to MotifPair(FunctionalGroupMotif.ALKYL_HALIDE, FunctionalGroupMotif.AZIDE, stereoBadge = "Inversion (Sₙ2)"),
        "t64" to MotifPair(FunctionalGroupMotif.ALKYNE, FunctionalGroupMotif.TRANS_ALKENE, stereoBadge = "trans (E)"),
        "t65" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.BRANCHED_SECONDARY_AMINE, reagentOverride = "R''NH₂, NaBH(OAc)₃"),
        "t66" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.BRANCHED_SECONDARY_AMINE, reagentOverride = "R''NH₂, NaBH₃CN"),
        "t67" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ALKOXIDE_SALT),
        "t68" to MotifPair(FunctionalGroupMotif.VICINAL_DIOL, FunctionalGroupMotif.DUAL_ALDEHYDE),
        "t69" to MotifPair(FunctionalGroupMotif.VIC_DIHALIDE, FunctionalGroupMotif.ALKYNE, stereoBadge = "2 × E2"),
        "t70" to MotifPair(FunctionalGroupMotif.ESTER, FunctionalGroupMotif.CARBOXYLIC_ACID),
        "t71" to MotifPair(FunctionalGroupMotif.SECONDARY_ALKYL_HALIDE("Br"), FunctionalGroupMotif.ALKENE, stereoBadge = "Zaitsev (E2)"),
        "t72" to MotifPair(FunctionalGroupMotif.TOLUENE, FunctionalGroupMotif.BENZYL_HALIDE, reagentOverride = "NBS, hν"),
        "t73" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.HALOHYDRIN, stereoBadge = "anti", reagentOverride = "NBS, H₂O"),
        "t74" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.OXIME, isEquilibrium = true),
        "t75" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ALKANE),
        "t76" to MotifPair(FunctionalGroupMotif.ALKYNE, FunctionalGroupMotif.CIS_ALKENE, stereoBadge = "cis (Z)", reagentOverride = "H₂, Ni₂B (P-2)"),
        "t77" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.DUAL_ALDEHYDE, reagentOverride = "1. O₃, −78 °C", conditionsOverride = "2. Me₂S or Zn/AcOH"),
        "t78" to MotifPair(FunctionalGroupMotif.ENONE, FunctionalGroupMotif.BETA_SUBSTITUTED_KETONE, stereoBadge = "1,4-Addition", reagentOverride = "R₂CuLi"),
        "t79" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.TERTIARY_ALCOHOL),
        "t80" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.VICINAL_DIOL, stereoBadge = "syn", reagentOverride = "OsO₄ (cat.), NMO"),

        // t81 – t104
        "t81" to MotifPair(FunctionalGroupMotif.VICINAL_DIOL, FunctionalGroupMotif.DUAL_ALDEHYDE),
        "t82" to MotifPair(FunctionalGroupMotif.SECONDARY_ALCOHOL, FunctionalGroupMotif.SECONDARY_ALKYL_HALIDE("Br"), stereoBadge = "Inversion (Sₙ2)"),
        "t83" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.ACID_CHLORIDE),
        "t84" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.GEM_DIHALIDE("Cl")),
        "t85" to MotifPair(FunctionalGroupMotif.CARBOXYLIC_ACID, FunctionalGroupMotif.ANHYDRIDE),
        "t86" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.ALKANE, stereoBadge = "syn", reagentOverride = "H₂, Pd/C"),
        "t87" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.CYCLOHEXANE, reagentOverride = "H₂, PtO₂"),
        "t88" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.ALDEHYDE, reagentOverride = "PCC"),
        "t89" to MotifPair(FunctionalGroupMotif.SECONDARY_ALCOHOL, FunctionalGroupMotif.ALKENE, stereoBadge = "Zaitsev"),
        "t90" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ALKENE, reagentOverride = "Ph₃P=CHR''", conditionsOverride = "THF"),
        "t91" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.TOSYLATE_MESYLATE, reagentOverride = "TsCl, Pyridine"),
        "t92" to MotifPair(FunctionalGroupMotif.THIOACETAL, FunctionalGroupMotif.ALKANE),
        "t93" to MotifPair(FunctionalGroupMotif.TERMINAL_ALKENE, FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Br"), stereoBadge = "Anti-Markovnikov", reagentOverride = "HBr, RO–OR", conditionsOverride = "CCl₄ or heptane, hν"),
        "t94" to MotifPair(FunctionalGroupMotif.BENZENE, FunctionalGroupMotif.ARYL_SULFONIC_ACID, isEquilibrium = true),
        "t95" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Br"), reagentOverride = "SOBr₂"),
        "t96" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.PRIMARY_ALKYL_HALIDE("Cl"), reagentOverride = "SOCl₂"),
        "t97" to MotifPair(FunctionalGroupMotif.NITROARENE, FunctionalGroupMotif.ANILINE, reagentOverride = "Sn, HCl"),
        "t98" to MotifPair(FunctionalGroupMotif.SILYL_ETHER, FunctionalGroupMotif.PRIMARY_ALCOHOL, reagentOverride = "TBAF"),
        "t99" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.SILYL_ETHER, reagentOverride = "TMSCl, Et₃N"),
        "t100" to MotifPair(FunctionalGroupMotif.PRIMARY_ALCOHOL, FunctionalGroupMotif.TOSYLATE_MESYLATE, reagentOverride = "TsCl, Pyridine"),
        "t101" to MotifPair(FunctionalGroupMotif.KETONE, FunctionalGroupMotif.ACETAL, isEquilibrium = true, reagentOverride = "HOCH₂CH₂OH, cat. TsOH"),
        "t102" to MotifPair(FunctionalGroupMotif.SECONDARY_OZONIDE, FunctionalGroupMotif.DUAL_ALDEHYDE, reagentOverride = "1. O₃, −78 °C", conditionsOverride = "2. Me₂S or Zn/AcOH"),
        "t103" to MotifPair(FunctionalGroupMotif.ALKENE, FunctionalGroupMotif.SUBSTITUTED_CYCLOPROPANE, stereoBadge = "syn", reagentOverride = "CH₂I₂, Zn(Cu)"),
        "t104" to MotifPair(FunctionalGroupMotif.ACYL_ARENE, FunctionalGroupMotif.ETHYL_BENZENE, reagentOverride = "Zn(Hg), HCl")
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
        val conditionsBelow = pair.conditionsOverride
            ?: conciseConditions(primaryChoice?.recommendedConditions)

        return ReactionSchemeSpec(
            reactantMotif = pair.reactant,
            productMotif = pair.product,
            reagentAboveArrow = reagentAbove,
            conditionsBelowArrow = conditionsBelow,
            isEquilibrium = pair.isEquilibrium,
            stereoBadge = pair.stereoBadge
        )
    }

    private val FORMULA_ABBREVIATIONS: Map<String, String> = mapOf(
        "C7H5ClO3" to "m-CPBA",
        "C4H4BrNO2" to "NBS",
        "C4H4ClNO2" to "NCS",
        "C4H4INO2" to "NIS",
        "C8H4KNO2" to "K-Phthalimide",
        "C5H5N" to "Pyridine",
        "C7H7ClO2S" to "TsCl",
        "C7H8O3S" to "TsOH",
        "(C4H9)4NF" to "TBAF",
        "(CH3)3SiCl" to "TMSCl",
        "LiN(CH(CH3)2)2" to "LDA",
        "R2CuLi" to "R₂CuLi",
        "C13H13IO8" to "DMP",
        "C11H13IO8" to "DMP",
        "C13H22N2" to "DCC",
        "C8H12N4" to "AIBN",
        "C2H6S" to "Me₂S",
        "[(CH3)2CHCH2]2AlH" to "DIBAL-H"
    )

    private val NON_BREAKING_ABBREVIATIONS = setOf(
        "conc", "aq", "cat", "eq", "equiv", "anhyd", "rt", "temp", "sat", "dil",
        "min", "hr", "hrs", "approx", "esp", "eg", "e.g", "ie", "i.e", "mp", "m.p",
        "bp", "b.p", "wt", "vol", "no", "vs", "ref", "deg", "soln", "std"
    )

    private const val MAX_CONDITION_LENGTH = 34

    private fun conciseReagentLabel(reagent: ChemicalReagent?, fallbackId: String?): String {
        if (reagent == null) {
            return fallbackId?.replace("_", " ")?.replaceFirstChar { it.uppercase() } ?: "Reagent"
        }
        val rawFormula = reagent.formula
            .substringBefore(" (")
            .trim()
        FORMULA_ABBREVIATIONS[rawFormula]?.let { return it }
        // Use formula when concise & readable; otherwise use commonName/short name
        return when {
            rawFormula.isNotBlank() && rawFormula.length <= 16 -> rawFormula
            !reagent.commonName.isNullOrBlank() && reagent.commonName.length <= 16 -> reagent.commonName
            else -> reagent.name.substringBefore(" (").take(18).trim()
        }
    }

    /**
     * Abbreviation-safe condition shortener that preserves step prefixes ("1.", "2."),
     * chemical abbreviations ("Conc.", "aq.", "cat.", "eq.", "anhyd.", "rt."), and decimals ("0.5").
     */
    internal fun conciseConditions(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val normalized = raw.trim().replace(Regex("\\s+"), " ")
        val beforeSemicolon = normalized.substringBefore(";").trim()
        val firstSentence = takeFirstSafeSentence(beforeSemicolon)
        if (firstSentence.length <= MAX_CONDITION_LENGTH) return firstSentence

        val window = firstSentence.take(MAX_CONDITION_LENGTH - 1)
        val lastComma = window.lastIndexOf(',')
        val cutIndex = when {
            lastComma >= 14 -> lastComma
            else -> window.lastIndexOf(' ').takeIf { it >= 12 } ?: window.length
        }
        return firstSentence.substring(0, cutIndex)
            .trimEnd(',', ';', '-', '–', '(', '/')
            .trim() + "…"
    }

    private fun takeFirstSafeSentence(text: String): String {
        var i = 0
        while (i < text.length - 1) {
            if (text[i] == '.' && text[i + 1] == ' ') {
                if (!isNonBreakingPeriod(text, i)) {
                    return text.substring(0, i).trim()
                }
            }
            i++
        }
        return text.trim()
    }

    private fun isNonBreakingPeriod(text: String, periodIndex: Int): Boolean {
        val before = text.substring(0, periodIndex)
        val tokenStart = before.indexOfLast { it.isWhitespace() || it == '(' || it == '[' || it == ',' || it == '/' } + 1
        val token = before.substring(tokenStart).lowercase()
        // Never break on step numbers ("1.", "2.") or purely numeric tokens
        if (token.isNotEmpty() && token.all { it.isDigit() }) return true
        // Never break on decimal values (digit immediately before '.' and digit immediately after)
        val prev = text.getOrNull(periodIndex - 1)
        val next = text.getOrNull(periodIndex + 1)
        if (prev != null && prev.isDigit() && next != null && next.isDigit()) return true
        // Never break on known chemical/experimental abbreviations
        if (token in NON_BREAKING_ABBREVIATIONS) return true
        return false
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
