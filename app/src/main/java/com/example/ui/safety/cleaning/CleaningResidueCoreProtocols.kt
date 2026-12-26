package com.example.ui.safety.cleaning

internal data class ProtocolDraft(
    val ppe: MutableList<String> = mutableListOf(
        "Chemical splash goggles or safety glasses",
        "Laboratory coat",
        "Nitrile gloves"
    ),
    val warnings: MutableList<String> = mutableListOf(),
    var preTreatment: String? = null,
    val recipes: MutableList<String> = mutableListOf(),
    val steps: MutableList<String> = mutableListOf(),
    val dryingSteps: MutableList<String> = mutableListOf(),
    val wasteDisposal: MutableList<String> = mutableListOf()
)

internal fun applyCoreResidueProtocol(
    residue: ResidueType,
    labware: LabwareType,
    profile: MaterialProfile,
    draft: ProtocolDraft
) {
    when (residue) {
        ResidueType.GENERAL_ROUTINE -> {
            if (labware != LabwareType.DELICATE_METALS_OPTICS) {
                draft.recipes += "Routine detergent bath: 2% (v/v) phosphate-free lab detergent (e.g., Citronox, Alconox, Liquinox, Contrad NF, or Micro-90) in hot (~50°C) water (20 mL/L)."
                draft.recipes += "Tough routine / nutrient / combustion bath: 10% (v/v) Contrad NF in DI water for ≥2 hours."
            }
            draft.warnings += "Never soak glassware in detergent baths for more than 24 hours—prolonged soaking etches glass surfaces and leaves detergent films."

            val labelSolvent = if (profile.supportsAcetoneWipe) "acetone or ethanol" else "isopropanol or ethanol"
            draft.preTreatment = "Pre-rinse immediately with tap water before residue dries; remove tape/ink with $labelSolvent on a lab wipe."

            when (labware) {
                LabwareType.VOLUMETRIC_GLASS,
                LabwareType.GLASS_PIPETTES,
                LabwareType.AUTOMATED_WASHER -> {
                    draft.steps += profile.materialSteps
                }
                LabwareType.FRITTED_GLASS -> {
                    draft.steps += "Avoid standard soaps that trap inside sintered pores—attach funnel/filter stick to a vacuum filter flask/aspirator and pull warm water, compatible solvent, or mild 2% Citronox through the frit."
                    draft.steps += "Back-flush thoroughly with ≥3× warm tap water and ≥4× DI/DDW under gentle vacuum."
                }
                LabwareType.DELICATE_METALS_OPTICS -> {
                    draft.steps += "Use mild, corrosion-inhibited aqueous cleaner (Luminox for optics/delicate substrates, or Detergent 8 for electronics/fluxes to prevent conductive residues)—never strong acids, alkalis, or aggressive volatile solvents."
                    draft.steps += "Rinse thoroughly with DI water (do NOT immerse hygroscopic KBr/NaCl salt windows) and lint-free air dry."
                }
                else -> {
                    draft.steps += "Pre-rinse immediately with tap water before residue dries."
                    draft.steps += "Soak or scrub in 2% (v/v) phosphate-free lab detergent at ~50°C for 1–24 hours (never >24 h), or ≥2 h in 10% Contrad NF for tough nutrient/combustion residues."
                }
            }

            if (labware != LabwareType.DELICATE_METALS_OPTICS &&
                labware != LabwareType.AUTOMATED_WASHER &&
                labware != LabwareType.GLASS_PIPETTES
            ) {
                draft.dryingSteps += "Rinse ≥3× warm tap water, then ≥4× distilled/deionized (DI/DDW) water (fill ~10% volume, swirl/shake, empty; verify DI resistivity ≥17 MΩ·cm for analytical work)."
            }
            draft.wasteDisposal += "Dispose of non-hazardous aqueous detergent wash water to sanitary drain only if free of regulated chemicals and allowed by EHS."
            draft.wasteDisposal += "Collect solvent label-wipe pads or solvent rinses in Non-Halogenated Organic Waste."
        }

        ResidueType.ORGANIC_GREASE -> {
            draft.ppe += "Certified chemical fume hood for solvent wiping and acid/base handling"
            if (labware != LabwareType.DELICATE_METALS_OPTICS) {
                draft.recipes += "Detergent wash: 2% (v/v) phosphate-free laboratory detergent in warm water (20 mL/L)."
                draft.recipes += "Acid-detergent alternative (for fats / AA prep without base bath): 10% (v/v) DeSCAL bath for ≥2 hours."
            }

            if (profile.supportsAcetoneWipe) {
                draft.preTreatment = "Wipe bulk grease first using acetone or hexanes on a lab wipe so the surface looks visually clean (prevents contaminating the bath). Use acetone as an intermediate rinse between water-immiscible solvents and aqueous washes."
            } else {
                draft.preTreatment = "Wipe bulk grease mechanically with dry wipes; use isopropanol (or Luminox/Detergent 8 on delicate metals/optics) rather than soaking polycarbonate/rubber seals in acetone or hexanes."
            }

            when {
                profile.supportsBaseBath -> {
                    draft.ppe += "Heavy-duty chemical gloves, apron, and face shield when handling base bath or 1 M HCl"
                    draft.recipes += "Base bath (compatible borosilicate glass only): KOH in isopropanol/H₂O (soak 6–24 hours), followed by brief 1 M HCl neutralization dip."
                    draft.steps += "Wipe bulk grease with acetone or hexanes on a lab wipe; use acetone as an intermediate rinse before aqueous washes."
                    draft.steps += "Soak 6–24 hours in KOH/isopropanol base bath (or wash with liquid detergent + tap rinse, then soak ≥2 h in 10% DeSCAL for fats/AA prep)."
                    draft.steps += "Rinse thoroughly with DI water, dip briefly (seconds to minutes) in 1 M HCl to neutralize alkaline film, then rinse with DI water + final acetone rinse."
                }
                labware == LabwareType.FRITTED_GLASS -> {
                    draft.steps += "Pull acetone or hexanes through the frit using a vacuum filter flask/aspirator; NEVER submerge the frit in a KOH base bath (only the ground-glass outer joint may be briefly dipped if heavily greased)."
                    draft.steps += "Avoid standard soaps inside sintered pores; pull 10% DeSCAL (≥2 h soak if needed for fats) or brief solvent/acetone rinses through under vacuum, followed by ≥4× DI water."
                }
                labware == LabwareType.PTFE_AND_SEALS -> {
                    draft.steps += "Clean promptly after use: wipe bulk grease and perform brief acetone rinses only—NEVER soak rubber-sealed glassware overnight in acetone (use isopropanol for overnight soaking, then brief acetone rinse)."
                    draft.steps += "Wash with 2% phosphate-free detergent (or 10% DeSCAL on pure PTFE only) and rinse ≥3× with DI water."
                }
                labware == LabwareType.NMR_EPR_TUBES -> {
                    draft.steps += "NMR tubes: mount capped tube on vacuum NMR tube cleaner and draw hexanes/chloroform followed by intermediate acetone rinse (never force EPR tubes onto NMR cleaner; rinse EPR gently by hand)."
                    draft.steps += "If residual film persists, rinse with mild detergent or 10% DeSCAL, ≥4× DI water, and a final clean acetone rinse."
                }
                labware == LabwareType.GLASS_SYRINGE_BARRELS -> {
                    draft.steps += "Disassemble matched plunger and barrel (keep each pair together). Flush barrel and plunger with hexanes/appropriate solvent followed by clean acetone."
                    draft.steps += "If grease remains, wash gently with warm 2% detergent, rinse ≥4× DI water, finish with acetone, and dry disassembled completely before reassembly."
                }
                labware == LabwareType.AUTOMATED_WASHER -> {
                    draft.steps += "Wipe bulk grease/oils with acetone or hexanes in a fume hood first and let solvent evaporate completely before machine loading."
                    draft.steps += profile.materialSteps
                }
                labware == LabwareType.DELICATE_METALS_OPTICS -> {
                    draft.steps += "Avoid harsh volatile solvents and caustic base baths; use Luminox (optics/delicate substrates) or Detergent 8 (electronics/fluxes) with a soft lint-free swab."
                    draft.steps += "Rinse thoroughly with DI water and air dry on lint-free wipes."
                }
                labware == LabwareType.PLASTICWARE -> {
                    draft.steps += "Wipe excess oil/grease with a dry lab wipe (use isopropanol instead of acetone on polycarbonate/polystyrene)."
                    draft.steps += "Wash with 2% phosphate-free detergent (50°C) or soak ≥2 h in 10% DeSCAL, then rinse ≥3× with DI water."
                }
                else -> {
                    draft.steps += profile.materialSteps
                    draft.steps += "For fats/oils without a base bath (forbidden on volumetric/pipettes), wash with 2% phosphate-free detergent (or ≥2 h in 10% DeSCAL if detergent fails), then rinse ≥4× DI/DDW."
                }
            }

            if (labware != LabwareType.AUTOMATED_WASHER &&
                labware != LabwareType.DELICATE_METALS_OPTICS &&
                labware != LabwareType.GLASS_PIPETTES
            ) {
                draft.dryingSteps += "Rinse ≥3× tap water (if detergent used) and ≥3–4× DI water (≥17 MΩ·cm)."
            }
            draft.wasteDisposal += "Segregate acetone, hexanes, and isopropanol rinses into Non-Halogenated Organic Waste (or Halogenated Waste if chlorinated solvent was used)."
            draft.wasteDisposal += "Neutralize spent base-bath/1 M HCl rinse streams before EHS-compliant aqueous disposal; place solvent grease wipes in flammable solid waste."
        }

        ResidueType.STUBBORN_METALS -> {
            draft.ppe += "Certified chemical fume hood"
            if (profile.supportsStrongMineralAcid) {
                draft.ppe += "Heavy-duty acid-resistant gloves, chemical splash goggles + face shield, and acid apron"
                draft.recipes += "Primary acid soak: 1 M–6 M HCl (several hours up to 24 h) or 10% (v/v) HCl (100 mL 12M HCl + 1 L DI water) for 20 min."
            }
            if (profile.supportsAquaRegia) {
                draft.recipes += "Last resort (compatible glass/quartz only): fresh Aqua Regia (3:1 conc. HCl : conc. HNO₃) prepared in fume hood inside secondary containment."
                draft.warnings += "CRITICAL: NEVER mix Aqua Regia with acetone or organic solvents/waste (violent, explosive exothermic reaction). Always rinse thoroughly with water BEFORE and AFTER Aqua Regia."
                draft.warnings += "NEVER work alone with Aqua Regia; store spent Aqua Regia in a dedicated VENTED / loose-lid container to prevent pressure buildup."
            }

            when {
                labware == LabwareType.FRITTED_GLASS -> {
                    draft.preTreatment = "Rinse thoroughly with water FIRST so zero acetone or organic residue remains inside the frit pores."
                    draft.steps += "Pull 1 M–6 M HCl (or 10% v/v HCl for 20 min) through the frit via vacuum filter flask/aspirator; rinse with DI water before and after."
                    draft.steps += "Last resort: rinse frit thoroughly with water, place inside a secondary beaker in a fume hood, pour fresh Aqua Regia (3:1 HCl:HNO₃) through using a funnel/pipette, soak overnight, then flush thoroughly with water under vacuum."
                }
                labware == LabwareType.NMR_EPR_TUBES -> {
                    draft.preTreatment = "Rinse tubes thoroughly with water FIRST before any Aqua Regia treatment—zero acetone or organic solvent may remain inside narrow tubes."
                    draft.steps += "Try soaking first in 1 M–6 M HCl (several hours up to 24 h), followed by thorough DI water rinsing."
                    draft.steps += "NMR tubes (if Aqua Regia is needed for trace metals): perform Aqua Regia soak OFF the NMR tube cleaner (never pull Aqua Regia through plastic/rubber cleaner fittings), then flush thoroughly with DI water."
                    draft.steps += "EPR tubes (quartz): do NOT force onto an NMR tube cleaner; empty gently into a beaker, rinse with solvent/water, optionally treat with Aqua Regia (always preceded and followed by water rinses) to remove paramagnetic metals, then finish with DI water + acetone rinse."
                }
                profile.supportsAquaRegia -> {
                    draft.preTreatment = "Always rinse thoroughly with DI water BEFORE and AFTER acid or Aqua Regia exposure."
                    draft.steps += "First soak several hours up to 24 hours in 1 M–6 M HCl (or 10% v/v HCl for 20 min for acid-soluble deposits) in a fume hood, rinsing with DI water before and after."
                    draft.steps += "Last resort (borosilicate glass only, never alone): prepare fresh Aqua Regia (3:1 conc. HCl : conc. HNO₃) inside secondary containment, soak overnight in fume hood, then flush thoroughly with DI water."
                }
                profile.supportsStrongMineralAcid -> {
                    draft.preTreatment = "Rinse thoroughly with DI water before acid soaking; avoid Aqua Regia on calibrated volumetric/pipette ware unless strictly necessary and cold."
                    draft.steps += "Soak in 1 M–6 M HCl (or 10% v/v HCl for 20 min) in a fume hood, rinsing with DI water before and after."
                    if (labware == LabwareType.GLASS_PIPETTES) {
                        draft.steps += "Transfer to pipette washer for 10–12 warm tap cycles + 3× DI soak/agitate cycles + final DDW rinse."
                    }
                }
                labware == LabwareType.PLASTICWARE -> {
                    draft.steps += "Do NOT use Aqua Regia or strong oxidizing acids on plasticware."
                    draft.steps += "Soak PP/HDPE/LDPE in 10% (v/v) HCl or 10% DeSCAL (2% Citronox for sensitive polycarbonate) for 1–4 h, then rinse ≥4× with DI water."
                }
                labware == LabwareType.AUTOMATED_WASHER -> {
                    draft.warnings += "Do NOT load concentrated HCl or Aqua Regia into an automated washer."
                    draft.steps += "Pre-treat stubborn metal stains manually in a fume hood using 1 M–6 M HCl and ≥3× DI rinses, then run washer cycle with Citrajet acid rinse + DI final rinses."
                }
                else -> {
                    draft.warnings += "Do NOT use HCl, HNO₃, or Aqua Regia on delicate metals, coated optics, or metal-hub glass syringes."
                    draft.steps += "Use mild corrosion-inhibited Luminox (optics/metals) or Detergent 8 (electronics/precision parts) with soft lint-free swabs, followed by thorough DI water rinsing."
                }
            }

            if (profile.supportsAquaRegia) {
                draft.wasteDisposal += "Store spent Aqua Regia in a dedicated VENTED / loose-lid hazardous waste container to prevent pressure buildup—NEVER mix with acetone or organic waste."
            }
            draft.wasteDisposal += "Collect spent HCl and dissolved metal washes in Heavy Metal / Acid Aqueous Waste (neutralize non-heavy-metal HCl with sodium bicarbonate only if authorized)."
        }

        ResidueType.TRACE_METALS -> {
            draft.ppe += "Face shield, heavy-duty chemical gloves, and lab coat/apron"
            draft.ppe += "Fume hood mandatory for HNO₃ baths"
            draft.warnings += "Keep trace-metal glassware strictly segregated from general labware (ppb–ppm sensitivity)."
            draft.preTreatment = "Remove markings with ${if (profile.supportsAcetoneWipe) "acetone" else "isopropanol"}; pre-wash with 2% phosphate-free detergent and rinse thoroughly with tap and DI water."

            when (labware) {
                LabwareType.DELICATE_METALS_OPTICS, LabwareType.GLASS_SYRINGE_BARRELS -> {
                    draft.warnings += "CRITICAL: Do NOT immerse metal parts, coated optics, or metal-hub syringes in 7% or 20% HNO₃ baths (corrodes metals and leaches ions)."
                    draft.steps += "Use Luminox / metal-free 2% detergent on detached all-glass/quartz/PTFE surfaces only, then rinse ≥4× with high-purity DI water (≥17 MΩ·cm)."
                }
                LabwareType.AUTOMATED_WASHER -> {
                    draft.steps += "Pre-wash with detergent and load on dedicated trace-metal washer racks (graduated cylinders at an angle, flasks on spray spindles)."
                    draft.steps += "Run Tergajet/Solujet wash + Citrajet acid rinse + multiple high-purity DI water (≥17 MΩ·cm) final rinses; follow with ≥2 h 7% Trace-Metal-Grade HNO₃ soak for ICP validation if needed."
                }
                else -> {
                    draft.recipes += "ICP / P₂O₅ ICP bath: 7% (v/v) Trace-Metal-Grade HNO₃ (2.5 L conc. HNO₃ in 31.5 L DI water) or 20% (v/v) HNO₃ rinse for dedicated trace-metal glassware."
                    draft.recipes += "AA / Trace Metals alternative: 10% (v/v) DeSCAL bath soak for ≥2 hours."
                    draft.steps += "Remove markings, wash with detergent, and rinse thoroughly with tap and DI water."
                    draft.steps += "For ICP / P₂O₅ ICP: soak ≥2 hours in 7% (v/v) Trace-Metal-Grade HNO₃ (or rinse with 20% HNO₃ for dedicated ware). For AA: soak ≥2 hours in 10% DeSCAL."
                    if (labware == LabwareType.GLASS_PIPETTES) {
                        draft.steps += "Run through pipette washer DI soak/agitate cycles (≥3× DI flushes) and finish with ≥3–4× high-purity DDW wash-bottle rinses."
                    } else if (labware == LabwareType.FRITTED_GLASS) {
                        draft.steps += "Pull ≥4× high-purity DI water (≥17 MΩ·cm) through the frit via vacuum filter flask until neutral."
                    } else {
                        draft.steps += "Rinse ≥3–4× thoroughly with high-purity DI water (≥17 MΩ·cm)."
                    }
                    draft.dryingSteps.clear()
                    draft.dryingSteps += "Rinse ≥3–4× with high-purity DI water (≥17 MΩ·cm)."
                    draft.dryingSteps += "Air dry in a clean, dust-free hood (tips up for pipettes; never standard metal-rack ovens that introduce trace metal contamination)."
                }
            }
            draft.wasteDisposal += "Segregate spent HNO₃ and trace-metal DeSCAL baths into Heavy Metal / Acid Aqueous Waste (never mix nitric acid with organics)."
        }

        ResidueType.ULTRA_TRACE_METALS -> {
            draft.ppe += "Face shield, heavy-duty chemical gloves, and lab coat/apron"
            draft.ppe += "Fume hood mandatory for nitric acid bath"
            draft.warnings += "Ultra-trace ICP-MS / lead-in-milk prep requires ultra-pure DI water rinsing and dust-free air drying (avoid drying ovens)."
            draft.preTreatment = "Remove markings with ${if (profile.supportsAcetoneWipe) "acetone" else "isopropanol"}. If organic/milk matrix is present, pre-rinse strictly: tap water → 2× methanol → 3× DI water."

            if (labware == LabwareType.DELICATE_METALS_OPTICS || labware == LabwareType.GLASS_SYRINGE_BARRELS) {
                draft.warnings += "Do NOT submerge metal parts, optics, or metal-hub syringes in 1% HNO₃ (acid leaches metals and corrodes fittings). Use PP/HDPE/PFA or all-quartz/glass ware for ICP-MS."
                draft.steps += "Detach all metal components; clean only all-glass/quartz/PFA parts with tap → 2× methanol → 3× DI water, 1% Trace-Metal-Grade HNO₃ soak, and ≥3× ultra-pure DI hand-rinses."
            } else {
                draft.recipes += "Ultra-trace ICP-MS bath: 1% (v/v) Trace-Metal-Grade HNO₃ (~486 mL conc. HNO₃ in 33.5 L DI water)."
                draft.steps += "Complete organic/milk pre-rinse if applicable (tap water → 2× methanol → 3× DI water)."
                draft.steps += "Submerge completely in 1% (v/v) Trace-Metal-Grade HNO₃ bath for ≥24 hours (≥2 hours minimum for pre-rinsed milk-lead glassware)."
                draft.steps += "Hand-rinse ≥3× thoroughly with ultra-pure DI water (≥17–18.2 MΩ·cm)."
            }
            draft.dryingSteps.clear()
            draft.dryingSteps += "Hand-rinse ≥3× thoroughly with ultra-pure DI water (≥17–18.2 MΩ·cm)."
            draft.dryingSteps += "Air dry in a clean dust-free hood (tips up for pipettes; store covered once dry)."
            draft.wasteDisposal += "Dispose of methanol pre-rinses in Non-Halogenated Organic Waste and spent 1% HNO₃ in Aqueous Acid Waste."
        }

        ResidueType.ULTRA_TRACE_ORGANICS -> {
            draft.ppe += "Chemical fume hood for acetone/methanol rinsing"
            draft.warnings += "CRITICAL: Avoid harsh alkaline baths, KOH base baths, or cationic surfactants/rinse aids (e.g., Jet-Dry)—they cause severe LC-MS ion suppression and background peaks."
            draft.warnings += "CRITICAL: NEVER dry LC-MS / dioxin glassware in drying ovens, which deposit volatile organic contaminants; always air dry."
            draft.preTreatment = "Remove markings with ${if (profile.supportsAcetoneWipe) "acetone" else "isopropanol"} and rinse ≥3× with DI water."

            draft.steps += "Rinse ≥3× with high-purity DI water."
            draft.steps += "ONLY if visible residue remains: gently brush with mild liquid detergent (or Luminox/Detergent 8 for delicate parts), then rinse ≥3× with DI water."
            draft.steps += "Perform a final rinse with high-purity LC-MS grade methanol (use isopropanol on sensitive plastics/seals) and air dry."

            draft.dryingSteps.clear()
            draft.dryingSteps += "Air dry completely in a clean fume hood after the final high-purity methanol rinse—NEVER place in a drying oven."
            draft.wasteDisposal += "Collect acetone and high-purity methanol rinses in Non-Halogenated Organic Waste."
        }

        ResidueType.BIOLOGICAL_BSL2 -> {
            draft.ppe += "Fluid-resistant lab coat, double gloves, and splash goggles/face shield"
            draft.warnings += "Inactivate all BSL-2 contaminants before standard drain disposal; never pre-rinse raw proteins with hot water (>50°C)."
            draft.preTreatment = "Remove markings with ${if (profile.supportsAcetoneWipe) "acetone" else "isopropanol"} and rinse away solid particulates into biohazard liquid containment."

            when {
                labware == LabwareType.DELICATE_METALS_OPTICS || labware == LabwareType.GLASS_SYRINGE_BARRELS -> {
                    draft.warnings += "CRITICAL: Do NOT immerse stainless steel, aluminum, optics, or metal-hub syringes in 5% bleach—chlorinated bleach pits metals."
                    draft.steps += "Disinfect water-safe metal parts by steam autoclaving (121°C) or 70% ethanol/isopropanol immersion (≥15 min), followed by Luminox/mild detergent wash and ≥3× DI rinses."
                }
                labware == LabwareType.AUTOMATED_WASHER -> {
                    draft.recipes += "Validated washer cycle: high-temperature chlorinated alkaline detergent (e.g., Dri-Contrad) + RO/DI final rinse."
                    draft.steps += "Remove markings and gross particulates, then run a validated high-temp washer cycle with chlorinated alkaline detergent (e.g., Dri-Contrad) + DI rinse."
                    draft.steps += "Ensure ≥3× tap, ≥3× RO, and ≥3× DI rinses (manually DI-rinse after opening if machine only supplies tap rinse)."
                }
                else -> {
                    draft.recipes += "Fresh bleach-detergent bath: 3.3% liquid lab detergent (e.g., Aquet) + 5.0% household bleach in water (1 L detergent + 1.5 L bleach diluted to 30 L water)."
                    draft.steps += "Submerge completely for ≥2 hours in a fresh bleach-detergent bath (3.3% liquid lab detergent + 5.0% household bleach in water)."
                    draft.steps += "Rinse ≥3× tap water, ≥3× RO water, and ≥3× DI water."
                }
            }
            if (labware != LabwareType.DELICATE_METALS_OPTICS && labware != LabwareType.AUTOMATED_WASHER) {
                draft.dryingSteps.clear()
                draft.dryingSteps += "Confirm ≥3× tap, ≥3× RO, and ≥3× DI water rinses before drying."
                draft.dryingSteps += profile.defaultDryingAndCheck
            }
            draft.wasteDisposal += "Verify ≥2 h bleach-detergent inactivation (or autoclave cycle) before pouring aqueous waste down the drain per biosafety rules; place solids in Biohazard Waste."
        }

        else -> Unit
    }
}
