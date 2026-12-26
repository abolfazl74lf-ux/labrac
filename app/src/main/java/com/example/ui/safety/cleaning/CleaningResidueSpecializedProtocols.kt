package com.example.ui.safety.cleaning

internal fun applySpecializedResidueProtocol(
    residue: ResidueType,
    labware: LabwareType,
    profile: MaterialProfile,
    draft: ProtocolDraft
) {
    when (residue) {
        ResidueType.CARBONIZED_ORGANIC -> {
            draft.ppe += "Chemical splash goggles + full face shield, acid-resistant gloves, and acid apron"
            draft.ppe += "Certified chemical fume hood mandatory"

            if (profile.supportsNochromix) {
                draft.recipes += "Nochromix (chromic-acid-free oxidizer): dissolve 1–2 packs in 2.5 L conc. H₂SO₄ (prepare in fume hood; use within 1 week)."
                draft.recipes += "Legacy fallback (avoid unless strictly required): dichromate/H₂SO₄—requires dedicated hazardous heavy-metal chromium waste disposal."
                draft.warnings += "CRITICAL: Only use Nochromix/H₂SO₄ when detergent, organic solvents, and HCl fail. Drain excess water from glassware first (water dilutes effectiveness and generates dangerous heat)."
                draft.preTreatment = "Pre-clean with solvents/detergent, rinse thoroughly, and drain completely free of standing water before acid contact."
                if (labware == LabwareType.FRITTED_GLASS) {
                    draft.steps += "Drain excess water completely from the frit, place inside a secondary beaker in a fume hood, and pull/soak Nochromix (1–2 packs in 2.5 L conc. H₂SO₄) for ≥15 minutes."
                    draft.steps += "Pull copious warm tap water and ≥4× DDW through the frit via vacuum filter flask until neutral."
                } else {
                    draft.steps += "Drain excess water completely from glassware, submerge in Nochromix/H₂SO₄ inside secondary containment in a fume hood, and soak ≥15 minutes."
                    draft.steps += "Drain oxidizer back into bath, flush thoroughly with warm tap water, and rinse ≥4× with DDW (DI water)."
                }
                draft.wasteDisposal += "Neutralize spent Nochromix carefully with sodium bicarbonate before authorized disposal (legacy dichromate/H₂SO₄ must go strictly to Hazardous Heavy-Metal Waste)."
            } else {
                draft.warnings += "CRITICAL: Do NOT use Nochromix/H₂SO₄ or chromic acid on ${labware.displayName} (destroys plastics/seals/metal hubs/optics, compromises calibrated volume, or damages automated washers)."
                draft.steps += if (labware == LabwareType.DELICATE_METALS_OPTICS) {
                    "Use Luminox or Detergent 8 with gentle lint-free wiping; never apply sulfuric acid or oxidizing baths to metals or coated optics."
                } else {
                    "Scrape mechanically with a soft PTFE/wooden spatula and soak in warm 2%–10% phosphate-free detergent (or safe isopropanol soak for rubber seals/plasticware); discard heavily charred disposable plastics."
                }
                draft.wasteDisposal += "Collect solvent wipes in Flammable/Organic Solid Waste and aqueous detergent washes per EHS guidelines."
            }
        }

        ResidueType.CHLORIDE_PREP -> {
            draft.warnings += "CRITICAL: NEVER use HCl acid rinses, chlorinated detergents (e.g., Dri-Contrad), or bleach—trace chloride causes false-positive contamination."
            draft.recipes += "Acid-free wash: 2% (v/v) phosphate-free, chloride-free detergent (20 mL/L Micro-90, Liquinox, or Alconox) in warm DI water."
            draft.preTreatment = "Remove markings with ${if (profile.supportsAcetoneWipe) "acetone" else "isopropanol"} and pre-rinse with chloride-free DI/DDW."

            when (labware) {
                LabwareType.AUTOMATED_WASHER -> {
                    draft.steps += "Verify the washer uses phosphate-free/chloride-free detergent (Solujet or Tergajet) with NO HCl acid rinse step enabled."
                    draft.steps += "Run main wash + ≥3× RO + ≥4× DDW (≥17 MΩ·cm DI) final rinses."
                }
                LabwareType.GLASS_PIPETTES -> {
                    draft.steps += "Soak ≥2 h upright in a pipette jar with 2% chloride-free detergent (Micro-90 or Alconox—NEVER HCl or Citronox/bleach)."
                    draft.steps += "Run pipette washer through 10–12 warm tap cycles, ≥3× DI soak/agitate cycles (10–15 min each), and ≥4× final DDW wash-bottle rinses."
                }
                LabwareType.DELICATE_METALS_OPTICS -> {
                    draft.steps += "Clean water-safe parts with mild chloride-free Luminox or Detergent 8, rinse ≥4× with DDW, and air dry."
                }
                else -> {
                    draft.steps += "Clean strictly with 2% phosphate-free, chloride-free detergent soak (never HCl acid rinses)."
                    draft.steps += "Rinse thoroughly with warm tap water followed by ≥4× DDW (DI ≥17 MΩ·cm) rinses."
                }
            }
            draft.dryingSteps.clear()
            draft.dryingSteps += "Finish with ≥4× DDW (DI ≥17 MΩ·cm) rinses to ensure zero chloride carryover."
            draft.dryingSteps += profile.defaultDryingAndCheck
            draft.wasteDisposal += "Dispose of non-hazardous chloride-free aqueous detergent waste to sanitary drain per EHS rules."
        }

        ResidueType.PHOSPHATE_SULFUR_P2O5 -> {
            draft.warnings += "CRITICAL: Use strictly PHOSPHATE-FREE detergents (2% Micro-90, Tergajet, Solujet, or 10% Contrad NF) to prevent phosphorus/phosphate background interference."
            if (labware != LabwareType.DELICATE_METALS_OPTICS) {
                draft.recipes += "Phosphate-free bath: 2% (v/v) Micro-90, Tergajet, or Solujet, OR 10% (v/v) Contrad NF bath for ≥2 hours."
            }
            if (labware == LabwareType.FRITTED_GLASS) {
                draft.ppe += "Chemical fume hood and ammonia-compatible gloves for 1:7 NH₄OH soak"
                draft.recipes += "Gravimetric P₂O₅ Gooch/frit soak: 1:7 Ammonium Hydroxide (0.4 L conc. NH₄OH + 2.8 L RO water) for ≥2 hours."
            }
            draft.preTreatment = "Pre-rinse promptly with water; remove tape/ink with ${if (profile.supportsAcetoneWipe) "acetone" else "isopropanol"}."

            when (labware) {
                LabwareType.FRITTED_GLASS -> {
                    draft.steps += "Tap rinse to remove loose residue, then soak ≥2 hours in 1:7 Ammonium Hydroxide (0.4 L NH₄OH + 2.8 L RO water) inside a fume hood to dissolve ammonium phosphomolybdate."
                    draft.steps += "Attach to vacuum filter flask/aspirator and vacuum-rinse 3× with RO water (plus 3× DI water if needed) until neutral."
                    draft.dryingSteps.clear()
                    draft.dryingSteps += "Vacuum-rinse 3× with RO water and air dry at room temperature (do not trap soaps in frit pores)."
                }
                LabwareType.GLASS_PIPETTES -> {
                    draft.steps += "Rinse immediately and soak ≥2 hours upright in a pipette jar filled with 2% Micro-90 (phosphate-free)."
                    draft.steps += "Transfer basket to pipette washer: 10–12 warm tap water cycles → ≥3× DI soak/agitate cycles (10–15 min each) → final DDW wash-bottle rinse."
                }
                LabwareType.AUTOMATED_WASHER -> {
                    draft.steps += "Use strictly phosphate-free Tergajet (powder: 0.5–1.25 oz/gal dry) or Solujet (liquid: 0.5–1% via metering pump) and load cylinders at an angle."
                    draft.steps += "Run main wash + ≥3× tap/RO + ≥3× DI final rinses (manually DI-rinse if machine provides tap rinse only)."
                }
                LabwareType.DELICATE_METALS_OPTICS -> {
                    draft.steps += "Clean with mild phosphate-free Luminox or Detergent 8, rinse 3× tap + ≥3× RO/DI water, and air dry."
                }
                else -> {
                    draft.steps += "Soak or wash using strictly phosphate-free detergent (2% Micro-90, Tergajet, Solujet, or 10% Contrad NF bath ≥2 h)."
                    draft.steps += "Rinse 3× with tap water followed by 3× with RO/DI water (≥17 MΩ·cm)."
                }
            }
            draft.wasteDisposal += if (labware == LabwareType.FRITTED_GLASS) {
                "Collect spent 1:7 NH₄OH / phosphomolybdate rinses in Regulated Heavy Metal / Aqueous Waste (contains molybdenum)."
            } else {
                "Dispose of phosphate-free aqueous washes to sanitary drain if free of Vitamin A extraction solvents or regulated analytes."
            }
        }

        ResidueType.MALODOROUS_SULFUR -> {
            draft.ppe += "Certified chemical fume hood mandatory for ALL rinsing and soaking"
            draft.ppe += "Heavy nitrile gloves, splash goggles, and lab coat"
            draft.warnings += "CRITICAL: Perform all rinsing inside a fume hood and segregate cleaning waste separately—NEVER mix bleach with acids or ammonia (toxic chlorine/chloramine gas)."
            draft.preTreatment = "Rinse initial sulfur/thiol residues inside a fume hood into a dedicated waste bottle before opening sash or moving to sink."

            if (profile.supportsBleach) {
                draft.recipes += "Sulfur deodorizing soak: dilute household bleach (5–10% NaOCl in DI water; confirm vessel is acid-free first)."
                draft.recipes += "Standard follow-up wash: 2% (v/v) phosphate-free detergent."
                draft.steps += "In a fume hood, flush initial malodorous residue into a segregated sulfur waste bottle."
                draft.steps += "Verify zero acid remains, then soak in dilute bleach (5–10% NaOCl in water) inside the fume hood until sulfur odor is completely neutralized."
                draft.steps += "Wash with 2% phosphate-free detergent and rinse ≥3× tap + ≥4× DI water."
            } else {
                draft.warnings += "Do NOT use bleach on stainless steel, delicate metals, optics, or metal-hub syringes (causes rapid pitting and corrosion)."
                draft.steps += "In a fume hood, rinse with isopropanol or mild Luminox/3% H₂O₂ (verify metal compatibility) into a segregated sulfur waste bottle, then wash and rinse thoroughly with DI water."
            }
            draft.wasteDisposal += "Segregate all initial sulfur rinses and deodorizing waste into a tightly capped, clearly labeled Malodorous Sulfur Waste bottle inside a fume hood."
        }

        ResidueType.CALCIUM_SCALE_HYDROXIDES -> {
            draft.ppe += "Splash goggles and chemical-resistant gloves"
            draft.warnings += "Alkaline washes CANNOT dissolve calcium scale, metal hydroxides, or alkaline-insoluble deposits—an acid cleaning or acid-rinse step is required."

            when (labware) {
                LabwareType.DELICATE_METALS_OPTICS -> {
                    draft.warnings += "Do NOT use HCl on delicate metals, coated optics, or salt windows."
                    draft.steps += "On water-safe stainless steel parts only, wipe gently with Luminox or brief 2% citric-acid Citronox, then rinse immediately with DI water and air dry."
                }
                LabwareType.GLASS_PIPETTES -> {
                    draft.recipes += "Pipette acid bath: 2% (v/v) Citronox acid detergent (20 mL/L) or 10% DeSCAL."
                    draft.steps += "Rinse immediately and soak ≥2 hours upright in a pipette jar filled with 2% Citronox acid detergent (or 10% DeSCAL)."
                    draft.steps += "Run pipette washer: 10–12 warm tap cycles + ≥3× DI soak/agitate cycles (10–15 min each) + final DDW rinse."
                }
                LabwareType.AUTOMATED_WASHER -> {
                    draft.recipes += "Washer acid step: Citrajet acid rinse or 2% Citronox acid detergent cycle (also run a monthly/quarterly empty acid-rinse cycle to descale washer nozzles)."
                    draft.steps += "Load vessels properly (cylinders at an angle) and run a detergent + Citrajet acid-rinse cycle followed by multiple DI water rinses."
                }
                else -> {
                    draft.recipes += "Acid scale soak: 2% (v/v) Citronox / Citrajet acid detergent OR 10% (v/v) HCl (100 mL 12M HCl + 1 L DI) soak for 20 min."
                    draft.steps += "Rinse loose particulates with warm tap water."
                    draft.steps += "Soak in 2% Citronox/Citrajet acid detergent or 10% (v/v) HCl for 20 minutes (in a fume hood for HCl) until calcium scale or metal hydroxide deposits dissolve."
                    draft.steps += "Wash with 2% detergent if needed and rinse ≥3× tap + ≥4× DI water."
                }
            }
            draft.wasteDisposal += "Neutralize spent non-heavy-metal HCl/Citronox solutions with sodium bicarbonate before authorized aqueous disposal; place dissolved heavy-metal hydroxides in Heavy Metal Waste."
        }

        ResidueType.PROTEINS_BIOFILMS -> {
            draft.ppe += "Splash goggles, lab coat, and nitrile gloves"
            draft.warnings += "CRITICAL: NEVER use hot water (>50°C) first on raw proteins or bio-films—heat coagulates proteins and bakes them onto surfaces."
            draft.recipes += "Enzyme-active soak: 1–2% Tergazyme (10–20 g/L lukewarm 35–40°C DI water) or mild alkaline Alconox."
            draft.recipes += "Amphoteric protein polish: brief 2% Citronox / dilute acid rinse if haze persists."
            draft.preTreatment = "Flush immediately with COLD/COOL tap water before proteins dry or coagulate."

            when (labware) {
                LabwareType.AUTOMATED_WASHER -> {
                    draft.steps += "Always run a COLD pre-rinse cycle first so the hot main wash does not bake protein onto labware."
                    draft.steps += "Run enzymatic/alkaline phosphate-free detergent (Tergajet/Solujet) + Citrajet acid rinse if amphoteric proteins persist + ≥3× DI final rinses."
                }
                LabwareType.DELICATE_METALS_OPTICS -> {
                    draft.steps += "Rinse water-safe parts with cold water (never soak hygroscopic optics), wash gently with lukewarm 1–2% Tergazyme or Luminox, and rinse thoroughly with DI water."
                }
                else -> {
                    draft.steps += "Rinse immediately with cold water (never hot initially)."
                    draft.steps += "Soak 1–2 hours in lukewarm (35–40°C) enzyme-active detergent (Tergazyme) or mild alkaline detergent (Alconox), then brush gently."
                    draft.steps += "Follow with a brief acid rinse (2% Citronox) if amphoteric protein films persist, then rinse ≥3× tap + ≥4× DI water."
                }
            }
            draft.wasteDisposal += "Inactivate biohazardous protein/culture media with 10% bleach (≥30 min) or autoclaving before EHS-approved drain disposal."
        }

        ResidueType.INKS_ADHESIVES -> {
            draft.ppe += "Fume hood or well-ventilated bench for solvent wiping"
            val wipeSolvent = if (profile.supportsAcetoneWipe) {
                "acetone or ethanol"
            } else {
                "isopropanol or ethanol (use isopropanol instead of acetone on polycarbonate, sensitive plastics, rubber seals, or delicate optics)"
            }
            draft.warnings += "Scrape thick tape/deposits carefully with a soft PTFE or wooden scraper—never use metal razor blades on volumetric glass, plasticware, PTFE, or optics."
            draft.preTreatment = "Scrape thick tape or adhesive backing gently without scratching the substrate."
            draft.steps += "Scrape thick tape/deposits mechanically with a soft plastic, PTFE, or wooden scraper."
            draft.steps += "Wipe permanent marker ink and residual adhesive thoroughly using $wipeSolvent on a lab wipe."
            draft.steps += if (labware == LabwareType.DELICATE_METALS_OPTICS) {
                "Finish with Luminox or Detergent 8, rinse thoroughly with DI water, and air dry lint-free."
            } else {
                "Follow with normal 2% phosphate-free detergent washing and ≥3× tap + ≥4× DI water rinses."
            }
            draft.wasteDisposal += "Discard solvent-dampened wipes in Flammable/Organic Solid Waste; collect solvent rinses in Non-Halogenated Organic Waste."
        }

        else -> Unit
    }
}
