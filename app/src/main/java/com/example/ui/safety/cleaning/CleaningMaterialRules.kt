package com.example.ui.safety.cleaning

internal data class MaterialProfile(
    val supportsBaseBath: Boolean,
    val supportsStrongMineralAcid: Boolean,
    val supportsAquaRegia: Boolean,
    val supportsNochromix: Boolean,
    val supportsBleach: Boolean,
    val supportsAcetoneWipe: Boolean,
    val supportsOven110C: Boolean,
    val supportsWaterSheetingCheck: Boolean,
    val materialWarnings: List<String>,
    val materialRecipes: List<String> = emptyList(),
    val materialSteps: List<String> = emptyList(),
    val defaultDryingAndCheck: List<String>,
    val preHandlingNote: String? = null
)

internal fun materialProfileFor(labware: LabwareType): MaterialProfile = when (labware) {
    LabwareType.BOROSILICATE_GLASS -> MaterialProfile(
        supportsBaseBath = true,
        supportsStrongMineralAcid = true,
        supportsAquaRegia = true,
        supportsNochromix = true,
        supportsBleach = true,
        supportsAcetoneWipe = true,
        supportsOven110C = true,
        supportsWaterSheetingCheck = true,
        materialWarnings = listOf(
            "Do not soak borosilicate glass in strongly alkaline detergents or base baths for more than 24 hours—prolonged caustic exposure etches silica and clouds ground-glass joints.",
            "Never subject hot glassware to cold water rinses or expose borosilicate glass to hydrofluoric acid (HF)."
        ),
        defaultDryingAndCheck = listOf(
            "Oven dry at 110°C (105–120°C; remove any plastic caps, septa, or rubber seals first) or air dry inverted on a clean pegboard.",
            "Cleanliness check: DI water must drain uniformly as a continuous thin film (\"sheeting\"); beading or droplets indicate residual contamination requiring rewashing."
        )
    )

    LabwareType.VOLUMETRIC_GLASS -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = true,
        supportsAquaRegia = false,
        supportsNochromix = false,
        supportsBleach = true,
        supportsAcetoneWipe = true,
        supportsOven110C = false,
        supportsWaterSheetingCheck = true,
        preHandlingNote = "Disassemble glass or PTFE stopcock plugs from burettes and volumetric flasks before soaking.",
        materialWarnings = listOf(
            "STRICT WARNING: NEVER place volumetric flasks or burettes in a KOH base bath or prolonged hot alkaline storage—alkali slowly etches glass and permanently destroys volumetric calibration.",
            "STRICT WARNING: NEVER dry volumetric glassware in a hot oven (110°C thermal expansion permanently shifts calibration)—air dry inverted or store volumetric flasks filled with DI water and discard before next use."
        ),
        materialSteps = listOf(
            "Clean via 2% phosphate-free detergent soak (fill and shake vigorously) followed by warm tap rinse and ≥4× DDW rinses; use a brief mild acid rinse only if detergent fails."
        ),
        defaultDryingAndCheck = listOf(
            "Air dry inverted at room temperature (strictly never 110°C oven), or fill volumetric flasks with DI water for storage and discard right before next use.",
            "Cleanliness check: final DI water rinse must sheet evenly down the calibrated neck and burette barrel with zero beading or meniscus hang-up."
        )
    )

    LabwareType.GLASS_PIPETTES -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = true,
        supportsAquaRegia = false,
        supportsNochromix = false,
        supportsBleach = true,
        supportsAcetoneWipe = true,
        supportsOven110C = false,
        supportsWaterSheetingCheck = true,
        preHandlingNote = "Rinse immediately after use and place upright in a cushioned pipette storage jar (foam/rubber pad at base to protect tips).",
        materialWarnings = listOf(
            "STRICT WARNING: NEVER place calibrated volumetric pipettes in a KOH base bath or 110°C drying oven—only non-calibrated/standard glass pipettes may enter a 110°C oven; air dry Class A volumetric pipettes.",
            "Avoid vigorous shaking or hard impacts that chip fragile drawn delivery tips."
        ),
        materialRecipes = listOf(
            "Pipette soaking jar fill: 2% acid detergent (e.g., Citronox), 2% Micro-90 (for phosphate/sulfur/Vitamin A), or 10% DeSCAL (for AA/trace metals) for ≥2 hours."
        ),
        materialSteps = listOf(
            "Rinse immediately after use and soak ≥2 hours upright in a pipette jar filled with 2% acid detergent (Citronox), 2% Micro-90 (phosphate/sulfur/Vitamin A), or 10% DeSCAL (AA/trace metals).",
            "Transfer pipette basket to a pipette washer: run 10–12 warm tap water cycles → drain and refill with DI water → agitate basket up/down and soak 10–15 min → repeat DI soak/flush at least 3× → finish with a DDW wash-bottle rinse."
        ),
        defaultDryingAndCheck = listOf(
            "Dry on a pipette rack with tips pointing up (air dry Class A volumetric pipettes; 110°C oven is permitted ONLY for non-calibrated/standard glass pipettes).",
            "Cleanliness check: verify uniform water drainage inside the bore with zero trapped droplets or water breaks along graduation marks."
        )
    )

    LabwareType.FRITTED_GLASS -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = true,
        supportsAquaRegia = true,
        supportsNochromix = true,
        supportsBleach = true,
        supportsAcetoneWipe = true,
        supportsOven110C = true,
        supportsWaterSheetingCheck = false,
        preHandlingNote = "Attach fritted funnel/filter stick to a vacuum filter flask or aspirator to pull rinse solvents through the frit before particulates dry.",
        materialWarnings = listOf(
            "STRICT WARNING: NEVER submerge fritted/sintered glassware or Gooch crucibles in a KOH base bath (degrades and enlarges frit pores) and avoid standard soaps (trap inside pores and are hard to rinse out). Only the ground-glass outer joint may be briefly dipped in a base bath if heavily greased.",
            "Never scrape sintered discs with metal spatulas or use prolonged ultrasonic cleaning on fine/ultra-fine frits."
        ),
        defaultDryingAndCheck = listOf(
            "Pull ≥5× DI water through the frit via vacuum filter flask/aspirator until filtrate pH matches pure DI water.",
            "Air dry at room temperature (for Gooch P₂O₅ prep) or dry borosilicate frits in an oven up to 110°C once completely free of volatile solvents; verify unobstructed flow rate."
        )
    )

    LabwareType.NMR_EPR_TUBES -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = true,
        supportsAquaRegia = true,
        supportsNochromix = false,
        supportsBleach = true,
        supportsAcetoneWipe = true,
        supportsOven110C = false,
        supportsWaterSheetingCheck = false,
        preHandlingNote = "NMR Tubes: discard contents to waste, cap the closed end, and mount on an NMR tube cleaner with vacuum suction. EPR Tubes: NEVER force onto an NMR tube cleaner (wrong diameter/fragile quartz)—empty gently by flicking into a beaker.",
        materialWarnings = listOf(
            "CRITICAL: Never use strong KOH base baths or abrasive brushes that scratch precision NMR/EPR tubes, and never bake NMR/EPR tubes in a 110°C oven (heat bows tubes and ruins spinning/shimming).",
            "CRITICAL: If Aqua Regia is needed for paramagnetic/trace metals in NMR tubes, perform it OFF the NMR tube cleaner (never pull Aqua Regia through plastic/rubber cleaner fittings). For EPR tubes, NEVER force onto an NMR tube cleaner."
        ),
        defaultDryingAndCheck = listOf(
            "NMR tubes: draw final acetone rinse on the vacuum NMR tube cleaner, then dry inverted at <50°C or under filtered N₂. EPR tubes: finish with DI water + acetone rinse and air dry.",
            "Cleanliness check: inspect precision walls visually for zero film or droplets so deuterated solvents/EPR samples remain artifact-free."
        )
    )

    LabwareType.GLASS_SYRINGE_BARRELS -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = false,
        supportsAquaRegia = false,
        supportsNochromix = false,
        supportsBleach = false,
        supportsAcetoneWipe = true,
        supportsOven110C = false,
        supportsWaterSheetingCheck = false,
        preHandlingNote = "Disassemble plunger and barrel immediately after use and KEEP EACH MATCHED PLUNGER AND BARREL PAIR TOGETHER (ground-glass syringe parts are individually fitted and non-interchangeable).",
        materialWarnings = listOf(
            "CRITICAL: Ground-glass syringe plungers and barrels are individually fitted and non-interchangeable—always keep each matched pair together and disassemble completely to dry before reassembly or gentle oven drying.",
            "Never soak matched glass syringe barrels in KOH base baths (destroys bore tolerance) or place metal-hub syringes into strong mineral acids, Aqua Regia, Nochromix, or bleach."
        ),
        defaultDryingAndCheck = listOf(
            "If used with clean solvents only, an acetone rinse is sufficient; otherwise flush with residue-appropriate solvents followed by acetone.",
            "Disassemble plunger and barrel to air dry completely (or dry under clean N₂) BEFORE reassembly and gentle oven drying (never >75°C if metal/cemented Luer fittings are attached); keep matched pairs together."
        )
    )

    LabwareType.PTFE_AND_SEALS -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = true,
        supportsAquaRegia = false,
        supportsNochromix = false,
        supportsBleach = true,
        supportsAcetoneWipe = true,
        supportsOven110C = false,
        supportsWaterSheetingCheck = false,
        preHandlingNote = "Clean promptly after use. Brief acetone rinses are acceptable, but NEVER soak rubber-sealed glassware or O-rings overnight in acetone—use isopropanol (iPrOH) for overnight soaking instead, then briefly rinse with acetone.",
        materialWarnings = listOf(
            "CRITICAL: Brief acetone rinses are acceptable, but NEVER soak rubber O-rings or seals overnight in acetone (causes rubber seals to swell and degrade). Use isopropanol (iPrOH) for overnight soaking, followed by a brief acetone rinse.",
            "CRITICAL: Dry glassware containing rubber seals or plastic fittings at ≤75°C (never 110°C) or air dry. Never place rubber seals into base baths, Nochromix/H₂SO₄, or Aqua Regia."
        ),
        defaultDryingAndCheck = listOf(
            "Dry glassware containing rubber seals, O-rings, or plastic fittings at ≤75°C (never 110°C) or air dry completely.",
            "Cleanliness check: inspect rubber/Viton seals for swelling, tackiness, or hairline cracks before reassembly."
        )
    )

    LabwareType.PLASTICWARE -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = false,
        supportsAquaRegia = false,
        supportsNochromix = false,
        supportsBleach = true,
        supportsAcetoneWipe = false,
        supportsOven110C = false,
        supportsWaterSheetingCheck = false,
        materialWarnings = listOf(
            "STRICT WARNING: NEVER use strong oxidizing baths (Nochromix, dichromate, Aqua Regia), aggressive ketones/chlorinated solvents (e.g., acetone on polycarbonate/polystyrene), or concentrated base baths on plasticware.",
            "Avoid scratching walls with stiff wire brushes (scratches trap trace analytes and bio-films). Dry plasticware in a 75°C max oven or air dry (never 110°C)."
        ),
        materialRecipes = listOf(
            "Plasticware-safe baths: 2% phosphate-free detergent (50°C), 10% DeSCAL, 1–7% dilute HNO₃ (for PP/HDPE/PFA trace-metal ware), or 5% bleach + detergent bath (for BSL-2)."
        ),
        defaultDryingAndCheck = listOf(
            "Dry plasticware in a 75°C max oven (PP/PMP) or air dry at <50°C (HDPE, LDPE, Polycarbonate)—never place in a 110°C glass oven.",
            "Cleanliness check: inspect walls for zero haze, solvent crazing, or trapped residue."
        )
    )

    LabwareType.AUTOMATED_WASHER -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = false,
        supportsAquaRegia = false,
        supportsNochromix = false,
        supportsBleach = true,
        supportsAcetoneWipe = true,
        supportsOven110C = true,
        supportsWaterSheetingCheck = true,
        preHandlingNote = "Load graduated cylinders AT AN ANGLE so bases do not trap dirty washwater; use flow-through racks for pipettes and internal spray spindles for narrow-neck flasks.",
        materialWarnings = listOf(
            "CRITICAL: NEVER pour liquid detergent into a powder cup (it washes away during the cold pre-wash). NEVER use household cationic rinse aids (e.g., Jet-Dry—leaves hydrophobic interfering films).",
            "CRITICAL: NEVER load volatile solvents (acetone, hexanes), unquenched pyrophorics, Aqua Regia, Nochromix, or KOH base-bath solutions into an automated washer. Run a periodic (monthly/quarterly) empty acid-rinse cycle to clear calcium scale from nozzles."
        ),
        materialRecipes = listOf(
            "Environmental / Water / Micro labs: low-foaming phosphate-free Tergajet (powder) or Solujet (liquid). General analytical & pharma: Alcojet / Detojet. Trace-metal acid rinse: Citrajet.",
            "Automated washer dosing: dose powder at 0.5–1.25 oz (5–10 g) per gallon (store dry, add right before start); dose liquid at 0.5–1% (5–10 mL/L) via reservoir/metering pump."
        ),
        materialSteps = listOf(
            "Dose detergent properly (0.5–1.25 oz/gal powder added dry right before start, or 0.5–1% liquid via metering pump—never liquid in powder cup) and load graduated cylinders at an angle, pipettes in flow-through racks, and flasks on spray spindles.",
            "Run multiple DI water final rinses (if washer uses tap water only, interrupt/open after rinse and manually rinse with DI water before drying); never add household cationic rinse aids."
        ),
        defaultDryingAndCheck = listOf(
            "If the washer provides tap rinses only, open after rinsing and manually flush ≥3× with DI water before drying; otherwise run HEPA-filtered washer drying (110°C borosilicate, ≤75°C plastics/seals, heat-off for volumetric).",
            "Cleanliness check: inspect finished items for uniform water sheeting and zero mineral or surfactant spotting."
        )
    )

    LabwareType.DELICATE_METALS_OPTICS -> MaterialProfile(
        supportsBaseBath = false,
        supportsStrongMineralAcid = false,
        supportsAquaRegia = false,
        supportsNochromix = false,
        supportsBleach = false,
        supportsAcetoneWipe = false,
        supportsOven110C = false,
        supportsWaterSheetingCheck = false,
        preHandlingNote = "Verify whether optics are water-sensitive IR salt windows (KBr, NaCl, CsI) or coated glass/metal precision parts before applying aqueous solutions.",
        materialWarnings = listOf(
            "CRITICAL: Avoid volatile solvents, strong acids (HCl, HNO₃, Aqua Regia, Nochromix), bleach, and caustic alkalis that corrode metals (Al, brass, stainless steel) or strip optical coatings.",
            "Never immerse hygroscopic IR salt windows (KBr, NaCl) in water; clean salt windows strictly with dry anhydrous spectro-grade solvent."
        ),
        materialRecipes = listOf(
            "Mild corrosion-inhibited aqueous cleaners: Luminox (for optics and delicate metal/glass substrates) or Detergent 8 (for electronics/fluxes to avoid conductive residues)."
        ),
        defaultDryingAndCheck = listOf(
            "Rinse water-safe delicate metals/optics thoroughly with DI water and air dry on lint-free wipes or under clean, oil-free nitrogen (never bake coated optics or glued mounts at 110°C).",
            "Cleanliness check: inspect under oblique light for zero streaks, conductive film, corrosion pits, or fogging."
        )
    )
}
