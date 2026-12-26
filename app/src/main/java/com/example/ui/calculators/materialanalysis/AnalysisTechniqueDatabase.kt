package com.example.ui.calculators.materialanalysis

/**
 * Curated database of 40 laboratory characterization techniques across 7 analytical goal categories.
 * Ordered cleanly by recommended non-destructive-first testing workflow within each category.
 */
object AnalysisTechniqueDatabase {

    val allTechniques: List<AnalysisTechnique> = listOf(
        // =========================================================================
        // 1. MORPHOLOGY & SIZE (9)
        // =========================================================================
        AnalysisTechnique(
            id = "sem",
            name = "Scanning Electron Microscopy",
            acronym = "SEM",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM
            ),
            measures = "Micro- to nanoscale surface topography, particle shape, agglomeration, and hydrogel pore architecture.",
            compatibleStates = listOf("Dry Powder", "Lyophilized Hydrogel", "Thin Film", "Bulk Solid"),
            typicalSampleAmount = "1–10 mg",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (conductive coating)",
            samplePrepSteps = listOf(
                "Completely dry powders/films; for wet hydrogels, flash-freeze in liquid N₂ and lyophilize (freeze-dry) to preserve 3D pore structure.",
                "Mount securely onto an aluminum stub using double-sided conductive carbon tape; blow off loose particles gently with N₂.",
                "Sputter-coat insulating samples (polymers, oxides, MOFs) with 5–10 nm of Au, Pt, or C to prevent electron charging.",
                "Image cross-sections of hydrogels or coatings using a clean razor fracture performed in liquid N₂."
            ),
            limitations = "Cannot image wet or outgassing samples in standard high-vacuum mode; surface-only view (~1–10 nm SE escape depth); coating can obscure sub-5 nm texture.",
            pairedWith = listOf("EDS / EDX", "FESEM", "TEM", "BET / BJH"),
            testingOrderPriority = 3
        ),
        AnalysisTechnique(
            id = "fesem",
            name = "Field Emission SEM",
            acronym = "FESEM",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM
            ),
            measures = "Ultra-high-resolution surface morphology (down to ~1–2 nm) of nanostructures, catalysts, and coatings.",
            compatibleStates = listOf("Dry Powder", "Lyophilized Hydrogel", "Thin Film"),
            typicalSampleAmount = "1–5 mg",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (ultra-thin coating)",
            samplePrepSteps = listOf(
                "Ensure complete drying under vacuum (40–60 °C) or lyophilization for soft hydrogels to avoid chamber contamination.",
                "Disperse nanoparticles sparsely onto a clean Si wafer or carbon tape for crisp edge contrast instead of thick clumps.",
                "Apply only a 2–5 nm Pt/Ir or Cr coating (avoid thick Au) when insulating samples charge at high magnification.",
                "Keep accelerating voltage low (1–5 kV) for beam-sensitive organic polymers and MOFs."
            ),
            limitations = "Highly sensitive to hydrocarbon contamination and charging; small field of view can bias particle size statistics without multi-spot imaging.",
            pairedWith = listOf("EDS / EDX", "TEM", "XPS", "GI-XRD"),
            testingOrderPriority = 3
        ),
        AnalysisTechnique(
            id = "tem",
            name = "Transmission Electron Microscopy",
            acronym = "TEM",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.LIQUID_COLLOID,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Internal nanostructure, core-shell architecture, true primary particle diameter, and lattice contrast.",
            compatibleStates = listOf("Dilute Suspension", "Dry Powder", "Ultrathin Section"),
            typicalSampleAmount = "< 1 mg",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (grid prep & beam)",
            samplePrepSteps = listOf(
                "Disperse ~0.5 mg of powder in 2–5 mL ethanol, isopropanol, or deionized water and bath-sonicate for 10–15 min to break soft agglomerates.",
                "Drop-cast 5–10 μL of the faint, well-dispersed suspension onto a carbon-coated Cu (or Ni/Au for Cu samples) TEM grid.",
                "Blot excess liquid with filter paper after 30 s and dry completely in air or a vacuum desiccator overnight before loading.",
                "For soft polymers/hydrogels, stain negatively with uranyl acetate or phosphotungstic acid if contrast is low."
            ),
            limitations = "Extremely small sampling volume may not represent the bulk batch; electron beam can damage MOFs, polymers, and organic ligands.",
            pairedWith = listOf("SAED", "HRTEM / STEM", "DLS", "PXRD"),
            testingOrderPriority = 3
        ),
        AnalysisTechnique(
            id = "hrtem_stem",
            name = "High-Resolution / Scanning TEM",
            acronym = "HRTEM / STEM",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM
            ),
            measures = "Atomic-scale lattice fringes (d-spacing), single-atom catalysts, defects, and HAADF Z-contrast elemental maps.",
            compatibleStates = listOf("Dry Powder", "Dilute Suspension", "FIB Lamella"),
            typicalSampleAmount = "< 1 mg",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (focused beam)",
            samplePrepSteps = listOf(
                "Use ultra-thin or holey-carbon Cu/Au grids so nanoparticles sit over vacuum gaps without background carbon interference.",
                "Plasma-clean loaded grids briefly (if sample tolerates air plasma) to prevent carbon build-up under the focused STEM probe.",
                "For thin films or bulk interfaces, prepare a < 100 nm cross-section lamella via focused ion beam (FIB) milling.",
                "Confirm dispersion uniformity under conventional TEM first to save instrument time."
            ),
            limitations = "Costly and time-intensive; high electron dose causes knock-on damage or sintering in oxides, zeolites, and MOFs.",
            pairedWith = listOf("SAED", "EDS / EDX", "PXRD", "XPS"),
            testingOrderPriority = 3
        ),
        AnalysisTechnique(
            id = "afm",
            name = "Atomic Force Microscopy",
            acronym = "AFM",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.THIN_FILM,
                MaterialType.NANOPARTICLES,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Nanoscale 3D surface topography, RMS roughness, film step height, and local Young's modulus.",
            compatibleStates = listOf("Thin Film", "Immobilized NPs", "Wet Hydrogel"),
            typicalSampleAmount = "1 cm² chip",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Deposit or spin-coat samples onto an atomically flat substrate such as freshly cleaved mica, Si wafer, or glass.",
                "For nanoparticles, use ultra-dilute dispersions so individual particles sit isolated on the substrate background.",
                "Use tapping/peak-force mode for soft polymers and wet hydrogels to avoid dragging or tearing features.",
                "Mount the substrate flat on a magnetic steel puck with minimal drift."
            ),
            limitations = "Slow scan rate; lateral dimensions are broadened by tip convolution; typical max scan area is ~100 × 100 μm.",
            pairedWith = listOf("WCA", "GI-XRD", "SEM", "FESEM"),
            testingOrderPriority = 2
        ),
        AnalysisTechnique(
            id = "dls",
            name = "Dynamic Light Scattering",
            acronym = "DLS",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.LIQUID_COLLOID,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Hydrodynamic diameter (Z-average), polydispersity index (PDI), and real-time colloidal aggregation.",
            compatibleStates = listOf("Dilute Liquid Suspension", "Colloid"),
            typicalSampleAmount = "1–2 mL",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Dilute suspension until faintly opalescent/clear (avoid multiple scattering or turbid liquids) in the exact synthesis buffer or solvent.",
                "Sonicate gently if needed and pass through a 0.22–0.45 μm syringe filter only if dust exceeds target particle size.",
                "Fill a clean disposable cuvette (or glass cuvette for organic solvents) bubble-free and equilibrate at 25 °C for 2 min.",
                "Verify solvent viscosity and refractive index settings in the instrument software before running triplicate scans."
            ),
            limitations = "Strongly biased toward large aggregates (intensity scales with r⁶); assumes spherical particles; poor resolution for closely spaced bimodal peaks.",
            pairedWith = listOf("Zeta", "TEM", "NTA", "SAXS"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "nta",
            name = "Nanoparticle Tracking Analysis",
            acronym = "NTA",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.LIQUID_COLLOID
            ),
            measures = "Number-weighted particle size distribution and absolute particle concentration (particles/mL) of polydisperse colloids.",
            compatibleStates = listOf("Ultra-dilute Liquid Suspension"),
            typicalSampleAmount = "0.5–1 mL",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Dilute sample heavily in particle-free buffer/water to reach ~10⁷–10⁹ particles/mL (roughly 20–80 particles visible per frame).",
                "Flush the sample chamber thoroughly with filtered ultrapure water between runs to remove carryover particles.",
                "Load slowly with a 1 mL syringe to eliminate trapped microbubbles inside the laser path.",
                "Record 3–5 videos (30–60 s each) at constant temperature for statistically reliable D10/D50/D90 values."
            ),
            limitations = "Lower detection limit (~10–30 nm for metals, ~50–70 nm for organics/exosomes); sensitive to bright dust and camera gain settings.",
            pairedWith = listOf("DLS", "Zeta", "TEM"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "saxs",
            name = "Small-Angle X-Ray Scattering",
            acronym = "SAXS",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.LIQUID_COLLOID,
                MaterialType.POWDER_MOF_CATALYST
            ),
            measures = "Ensemble-averaged particle shape, core-shell dimensions, mesh/pore spacing, and ordered mesophases (1–100 nm).",
            compatibleStates = listOf("Liquid Suspension", "Wet Hydrogel", "Dry Powder", "Thin Film"),
            typicalSampleAmount = "20–100 μL or 5 mg",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Load liquid or colloidal samples into thin-walled quartz/borosilicate capillaries (1–1.5 mm) or Kapton-window cells.",
                "Always measure a matched blank (pure solvent/buffer in an identical capillary) for accurate background subtraction.",
                "Seal wet hydrogels between low-scattering Kapton or mica windows so they do not dry during exposure.",
                "Keep solids uniform and ~0.5–1 mm thick to avoid excessive X-ray absorption or multiple scattering."
            ),
            limitations = "Model-dependent data fitting requires prior shape assumptions; high-flux measurements often need synchrotron beamlines.",
            pairedWith = listOf("DLS", "TEM", "BET / BJH", "PXRD"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "confocal",
            name = "Confocal / Fluorescence Microscopy",
            acronym = "Confocal",
            category = AnalysisCategory.MORPHOLOGY,
            compatibleMaterials = listOf(
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.NANOPARTICLES,
                MaterialType.LIQUID_COLLOID,
                MaterialType.THIN_FILM
            ),
            measures = "3D optical sectioning of hydrated hydrogels, fluorescently tagged drug/NP distribution, and cellular uptake.",
            compatibleStates = listOf("Wet Hydrogel", "Liquid Suspension", "Stained Film"),
            typicalSampleAmount = "10–100 μL or thin slice",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Mount hydrated hydrogels or cells in a glass-bottom dish (#1.5 coverslip) to prevent spherical aberration.",
                "Label non-emissive matrices sparingly with a compatible fluorophore and rinse away unbound dye before imaging.",
                "Match laser excitation lines and emission filters to avoid channel bleed-through in multi-color Z-stacks.",
                "Keep laser power low to minimize photobleaching during 3D reconstruction."
            ),
            limitations = "Diffraction-limited resolution (~200–250 nm lateral); requires fluorescent species or staining; limited depth in opaque samples.",
            pairedWith = listOf("PL", "SEM", "Swelling", "Rheometry"),
            testingOrderPriority = 1
        ),

        // =========================================================================
        // 2. STRUCTURE & BONDING (10)
        // =========================================================================
        AnalysisTechnique(
            id = "ftir",
            name = "Fourier Transform Infrared Spectroscopy",
            acronym = "FTIR",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.LIQUID_COLLOID,
                MaterialType.ORGANIC_SMALL_MOL
            ),
            measures = "Functional groups, crosslinking bonds, ligand coordination, and hydrogen-bonding shifts (400–4000 cm⁻¹).",
            compatibleStates = listOf("Dry Powder", "Liquid", "Thin Film", "Dry Hydrogel"),
            typicalSampleAmount = "1–5 mg",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive (ATR)",
            samplePrepSteps = listOf(
                "Dry powders and hydrogels thoroughly (vacuum oven or lyophilizer) because free H₂O causes a broad O–H band obscuring 3200–3600 cm⁻¹.",
                "For ATR-FTIR: clean crystal with ethanol, collect a background scan, then press sample firmly for intimate contact.",
                "For KBr pellets (transmission): grind 1–2 mg sample with ~100 mg oven-dried KBr in an agate mortar and press into a clear disc.",
                "Run 32–64 co-added scans at 4 cm⁻¹ resolution for clean signal-to-noise on weak peaks."
            ),
            limitations = "Weak for homonuclear bonds (C=C, O₂, N₂); strong water absorption hampers aqueous solutions; KBr pellet pressing is mildly destructive.",
            pairedWith = listOf("Raman", "NMR", "XPS", "TGA"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "raman",
            name = "Raman Spectroscopy",
            acronym = "Raman",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.LIQUID_COLLOID,
                MaterialType.ORGANIC_SMALL_MOL,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Polarizable vibrational modes, carbon graphitization (D/G ratio), polymorphs, and M–O bonds in aqueous media.",
            compatibleStates = listOf("Solid Powder", "Liquid", "Wet Hydrogel", "Thin Film"),
            typicalSampleAmount = "1–10 mg or 100 μL",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Zero prep needed for most solids/liquids—place flat powder on a clean glass slide or Al foil (avoid fluorescent tape).",
                "Choose a longer excitation wavelength (785 or 1064 nm) if visible lasers (532 nm) trigger sample fluorescence.",
                "Start at low laser power (1–5%) on dark carbon, organic dyes, or Fe₃O₄ to prevent local laser heating/phase oxidation.",
                "Can scan directly through clear glass vials or aqueous hydrogels since water is a very weak Raman scatterer."
            ),
            limitations = "Weak signal easily overwhelmed by fluorescence; dark samples can burn or transform under focused laser illumination.",
            pairedWith = listOf("FTIR", "PXRD", "PL", "XPS"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "uv_vis_drs",
            name = "UV-Vis / Diffuse Reflectance",
            acronym = "UV-Vis / DRS",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.LIQUID_COLLOID,
                MaterialType.ORGANIC_SMALL_MOL
            ),
            measures = "Electronic transitions, surface plasmon resonance (Au/Ag NPs), Beer–Lambert concentration, and optical band gap (Tauc).",
            compatibleStates = listOf("Liquid Solution", "Dry Powder (DRS)", "Thin Film"),
            typicalSampleAmount = "2 mL or 50–200 mg (DRS)",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "For liquids: dilute to keep peak absorbance within 0.1–1.2 AU; use quartz cuvettes below 340 nm and run a solvent blank first.",
                "For opaque powders/photocatalysts (DRS): pack dry powder tightly into the integrating-sphere sample cup with a flat surface.",
                "Record BaSO₄ or Spectralon as the 100% reflectance white baseline before scanning the powder.",
                "Apply the Kubelka–Munk transform F(R) = (1 − R)² / (2R) to generate Tauc plots for band gap (Eg) estimation."
            ),
            limitations = "Broad overlapping bands rarely resolve subtle chemical structures; scattering artifacts distort solution absorbance of turbid colloids.",
            pairedWith = listOf("PL", "FTIR", "XPS", "Raman"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "pl",
            name = "Photoluminescence Spectroscopy",
            acronym = "PL",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.LIQUID_COLLOID,
                MaterialType.ORGANIC_SMALL_MOL
            ),
            measures = "Emission maxima, charge-carrier recombination rate (photocatalysts), defects, quantum dots, and quantum yield.",
            compatibleStates = listOf("Liquid Solution", "Dry Powder", "Thin Film"),
            typicalSampleAmount = "2–3 mL or 20 mg",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "First measure UV-Vis absorption to choose an excitation wavelength away from strong scatter/second-order diffraction.",
                "For liquids: dilute to absorbance ≤ 0.1 at the excitation wavelength to prevent inner-filter self-absorption artifacts.",
                "Use 4-side-polished quartz cuvettes for liquids or a fixed solid-state front-face holder for powders/films.",
                "Degass oxygen-sensitive phosphorescent samples with N₂/Ar when measuring quantum yield or lifetime."
            ),
            limitations = "Only works for emissive materials; oxygen, pH, and trace quenchers strongly alter intensity; Raman water peaks can appear in spectra.",
            pairedWith = listOf("UV-Vis / DRS", "Confocal", "Raman"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "nmr",
            name = "Solution NMR Spectroscopy (¹H / ¹³C)",
            acronym = "NMR",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.ORGANIC_SMALL_MOL,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.LIQUID_COLLOID
            ),
            measures = "Exact molecular connectivity, stereochemistry, purity, reaction conversion, and polymer end-groups.",
            compatibleStates = listOf("Dissolved Liquid Solution"),
            typicalSampleAmount = "5–20 mg (¹H), 20–50 mg (¹³C)",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive (recoverable)",
            samplePrepSteps = listOf(
                "Dissolve 5–15 mg sample completely in ~0.6 mL of a suitable deuterated solvent (e.g., CDCl₃, DMSO-d₆, D₂O, CD₃OD).",
                "Filter through a tiny cotton plug or PTFE syringe filter into a clean 5 mm NMR tube if any insolubles remain.",
                "Ensure liquid column height is ~4–5 cm for optimal shimming; cap tightly to prevent CDCl₃ evaporation.",
                "Remove paramagnetic impurities or magnetic nanoparticles (e.g., Fe₃O₄) completely before running."
            ),
            limitations = "Requires full solubility; insoluble crosslinked hydrogels/MOFs cannot be run directly; inherently lower sensitivity than MS.",
            pairedWith = listOf("ESI-MS / MALDI", "FTIR", "GPC / SEC", "ssNMR"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "ssnmr",
            name = "Solid-State NMR (MAS)",
            acronym = "ssNMR",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.NANOPARTICLES
            ),
            measures = "Local atomic environments, crosslinking chemistry, guest-host interactions, and polymorphism in insoluble solids.",
            compatibleStates = listOf("Dry Fine Powder", "Lyophilized Hydrogel"),
            typicalSampleAmount = "50–200 mg",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive (recoverable)",
            samplePrepSteps = listOf(
                "Grind dry sample into a fine, uniform powder so it packs symmetrically inside a zirconia MAS rotor (no imbalance).",
                "Dry moisture-sensitive samples under vacuum before packing and cap the rotor tightly.",
                "Screen with a magnet first—ferromagnetic particles (e.g., Fe₃O₄, Ni, Co) will distort the field and cannot spin safely.",
                "Record acquisition nucleus (¹³C CP-MAS, ²⁹Si, ³¹P, ²⁷Al, ¹⁹F) and target spin rate (typically 8–15 kHz)."
            ),
            limitations = "Broader peaks and spinning sidebands compared to solution NMR; requires larger sample mass and long acquisition times.",
            pairedWith = listOf("FTIR", "PXRD", "TGA", "NMR"),
            testingOrderPriority = 2
        ),
        AnalysisTechnique(
            id = "xps",
            name = "X-Ray Photoelectron Spectroscopy",
            acronym = "XPS",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Surface elemental composition (at.%) and chemical/oxidation states within the top ~1–10 nm.",
            compatibleStates = listOf("Dry Powder", "Thin Film", "Dry Hydrogel"),
            typicalSampleAmount = "2–10 mg or 0.5×0.5 cm",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Dry/lyophilize completely and pump overnight in a vacuum desiccator—any residual solvent outgasses in UHV.",
                "Handle exclusively with clean tweezers and nitrile gloves to avoid silicone/hydrocarbon surface contamination.",
                "Press dry powder evenly onto clean carbon tape or indium foil so the substrate does not show through.",
                "Always calibrate charging shifts using adventitious C 1s (284.8 eV) or a verified internal reference."
            ),
            limitations = "Extreme surface only (1–10 nm, may miss bulk core); cannot detect H or He; slow UHV pumping and expensive beamtime.",
            pairedWith = listOf("EDS / EDX", "PXRD", "FTIR", "Raman"),
            testingOrderPriority = 2
        ),
        AnalysisTechnique(
            id = "ms",
            name = "Mass Spectrometry (ESI-MS / MALDI-TOF)",
            acronym = "ESI-MS / MALDI",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.ORGANIC_SMALL_MOL,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.LIQUID_COLLOID
            ),
            measures = "Exact molecular mass, molecular formula (HRMS), peptide/polymer repeat-unit distribution, and fragmentation.",
            compatibleStates = listOf("Ultra-dilute Solution", "Matrix Spot (MALDI)"),
            typicalSampleAmount = "< 0.1–1 mg",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive",
            samplePrepSteps = listOf(
                "For ESI-MS: dissolve in LC-MS grade MeOH, MeCN, or H₂O/MeCN (0.1% formic acid) at ~1–10 μg/mL; strictly avoid non-volatile salts (PBS, NaCl).",
                "Filter through a 0.22 μm PTFE/nylon syringe filter to prevent clogging the electrospray capillary.",
                "For MALDI-TOF: mix analyte solution with an appropriate UV matrix (e.g., DHB, DCTB, or CHCA) and spot 1 μL onto the target plate.",
                "Run a solvent/matrix blank to distinguish background plasticizer or PEG peaks."
            ),
            limitations = "Destructive; salt suppression ruins ESI signal; cannot distinguish constitutional isomers or stereoisomers without MS/MS or chromatography.",
            pairedWith = listOf("NMR", "GC-MS", "GPC / SEC"),
            testingOrderPriority = 4
        ),
        AnalysisTechnique(
            id = "gc_ms",
            name = "Gas Chromatography–Mass Spectrometry",
            acronym = "GC-MS",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.ORGANIC_SMALL_MOL,
                MaterialType.LIQUID_COLLOID
            ),
            measures = "Volatile/semi-volatile mixture separation, reaction yield, residual solvents, and NIST library compound ID.",
            compatibleStates = listOf("Volatile Liquid", "Organic Extract"),
            typicalSampleAmount = "0.1–1 mL (10–1000 ppm)",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive",
            samplePrepSteps = listOf(
                "Dissolve/extract analyte in a volatile GC-compatible solvent (EtOAc, CH₂Cl₂, hexane, or MeCN) at ~100–500 ppm.",
                "Dry strictly over anhydrous Na₂SO₄ or MgSO₄—water and acids quickly degrade capillary GC columns.",
                "Filter out all salts, catalysts, or inorganic solids using a 0.22 μm syringe filter into a septum-capped GC vial.",
                "Derivatize highly polar acids/alcohols (e.g., silylation with BSTFA) if they do not volatilize below ~300 °C."
            ),
            limitations = "Restricted to thermally stable, volatile compounds (typically MW < 600 Da); unsuitable for polymers, salts, or MOFs.",
            pairedWith = listOf("NMR", "ESI-MS / MALDI", "FTIR"),
            testingOrderPriority = 4
        ),
        AnalysisTechnique(
            id = "gpc_sec",
            name = "Gel Permeation / Size-Exclusion Chromatography",
            acronym = "GPC / SEC",
            category = AnalysisCategory.STRUCTURE,
            compatibleMaterials = listOf(
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.ORGANIC_SMALL_MOL
            ),
            measures = "Number/weight-average molecular weight (Mn, Mw), dispersity (Đ = Mw/Mn), and degradation kinetics.",
            compatibleStates = listOf("Filtered Polymer Solution"),
            typicalSampleAmount = "2–10 mg",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive (typically discarded)",
            samplePrepSteps = listOf(
                "Dissolve 2–5 mg/mL of linear/soluble polymer completely in the exact mobile phase (THF, DMF, CHCl₃, or aqueous buffer) overnight.",
                "Filter carefully through a 0.22–0.45 μm PTFE (organic) or nylon/PVDF (aqueous) syringe filter to protect column frits.",
                "Verify standards match polymer polarity (PS, PMMA, or PEG) or use multi-angle light scattering (MALS) for absolute Mw.",
                "Add a flow-rate marker (e.g., toluene) if using conventional refractive-index (RI) calibration."
            ),
            limitations = "Insoluble crosslinked hydrogels cannot pass through columns; apparent Mw depends strongly on calibration standard choice.",
            pairedWith = listOf("NMR", "DSC", "Rheometry", "ESI-MS / MALDI"),
            testingOrderPriority = 3
        ),

        // =========================================================================
        // 3. CRYSTAL & PHASE (4)
        // =========================================================================
        AnalysisTechnique(
            id = "pxrd",
            name = "Powder X-Ray Diffraction",
            acronym = "PXRD",
            category = AnalysisCategory.CRYSTAL,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.ORGANIC_SMALL_MOL
            ),
            measures = "Bulk crystalline phase purity, lattice parameters, crystallite size (Scherrer), and degree of crystallinity.",
            compatibleStates = listOf("Fine Dry Powder", "Bulk Solid", "Thick Film"),
            typicalSampleAmount = "20–200 mg",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive (recoverable)",
            samplePrepSteps = listOf(
                "Grind dry sample gently in an agate mortar to a fine, homogeneous flour (< 50 μm) for random crystallite orientation.",
                "Pack flat and flush into the sample holder well (or use a zero-background Si wafer for tiny < 10 mg batches).",
                "Level the surface gently with a glass slide—avoid over-pressing platelet crystals to minimize preferred orientation.",
                "For air-sensitive MOFs/catalysts, seal under Ar in a Kapton-covered dome holder or borosilicate capillary."
            ),
            limitations = "Poor signal for amorphous solids; minor impurity phases below ~1–5 wt.% are often undetectable; peak broadening mixes size and strain.",
            pairedWith = listOf("SEM", "TEM", "SAED", "Raman"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "sc_xrd",
            name = "Single-Crystal XRD",
            acronym = "SC-XRD",
            category = AnalysisCategory.CRYSTAL,
            compatibleMaterials = listOf(
                MaterialType.ORGANIC_SMALL_MOL,
                MaterialType.POWDER_MOF_CATALYST
            ),
            measures = "Unambiguous 3D atomic coordinates, exact bond lengths/angles, absolute stereochemistry, and MOF topology.",
            compatibleStates = listOf("Single Crystal (~50–300 μm)"),
            typicalSampleAmount = "1 single crystal",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Grow defect-free, non-twinned single crystals (50–300 μm) via slow evaporation, vapor diffusion, or solvothermal cooling.",
                "Screen under a polarized optical microscope for uniform extinction when rotated (reject cracked or intergrown twins).",
                "Pick a crystal immediately from mother liquor into inert cryoprotectant oil (Paratone-N) to prevent desolvation.",
                "Mount on a nylon loop or glass fiber and flash-cool under the N₂ cryostream (100 K) for minimal thermal motion."
            ),
            limitations = "Requires a high-quality single crystal; represents only one picked crystal (pair with PXRD to prove bulk phase purity).",
            pairedWith = listOf("PXRD", "NMR", "TGA", "CHNS/O"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "saed",
            name = "Selected-Area Electron Diffraction",
            acronym = "SAED",
            category = AnalysisCategory.CRYSTAL,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM
            ),
            measures = "Local nanoscale crystallinity (single-crystal spots vs polycrystalline rings) and d-spacing indexing.",
            compatibleStates = listOf("TEM Grid Specimen"),
            typicalSampleAmount = "< 1 mg (same TEM grid)",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (beam exposure)",
            samplePrepSteps = listOf(
                "Reuse the exact drop-cast grid prepared for TEM/HRTEM—no extra sample mass is required.",
                "Center the selected-area aperture over an isolated nanoparticle, nanowire, or thin edge of a flake.",
                "Confirm the microscope camera length calibration against a standard Au/Al ring pattern before measuring d-spacings.",
                "Use low beam current for electron-sensitive MOFs or organic crystals to preserve diffraction spots."
            ),
            limitations = "Probes only a localized sub-micron region; thick particles cause dynamical multiple scattering that complicates intensity ratios.",
            pairedWith = listOf("TEM", "HRTEM / STEM", "PXRD"),
            testingOrderPriority = 3
        ),
        AnalysisTechnique(
            id = "gi_xrd",
            name = "Grazing-Incidence XRD",
            acronym = "GI-XRD",
            category = AnalysisCategory.CRYSTAL,
            compatibleMaterials = listOf(
                MaterialType.THIN_FILM,
                MaterialType.NANOPARTICLES
            ),
            measures = "Crystal phase, thickness sensitivity, and texture of ultrathin films (10 nm–1 μm) without substrate overwhelm.",
            compatibleStates = listOf("Thin Film on Flat Substrate"),
            typicalSampleAmount = "1×1 cm² wafer/slide",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Deposit a smooth, continuous film on a flat Si, glass, FTO, or quartz substrate at least 1 × 1 cm in size.",
                "Align sample height and surface tilt carefully at a shallow fixed incidence angle (ω ≈ 0.3–1.5°).",
                "Run a reference scan of the bare substrate if film thickness is under ~30 nm to confirm background peaks.",
                "Use longer dwell time per step because shallow incidence spreads the beam across a smaller effective volume."
            ),
            limitations = "Requires parallel-beam optics and very flat substrates; peak positions can shift slightly with refraction near the critical angle.",
            pairedWith = listOf("AFM", "XPS", "UV-Vis / DRS", "FESEM"),
            testingOrderPriority = 1
        ),

        // =========================================================================
        // 4. THERMAL & ELEMENTAL (6)
        // =========================================================================
        AnalysisTechnique(
            id = "tga",
            name = "Thermogravimetric Analysis",
            acronym = "TGA",
            category = AnalysisCategory.THERMAL_ELEMENTAL,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.ORGANIC_SMALL_MOL
            ),
            measures = "Thermal stability, decomposition onset, adsorbed solvent/moisture loss, organic grafting wt.%, and ash residue.",
            compatibleStates = listOf("Dry Powder", "Polymer Piece", "Dry Hydrogel"),
            typicalSampleAmount = "5–20 mg",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive",
            samplePrepSteps = listOf(
                "Tare a clean, flame-baked alumina (or Pt) crucible carefully on the microbalance.",
                "Pack 5–20 mg of representative dry powder evenly; do not overfill or touch the furnace wall.",
                "Choose purge gas based on goal: inert N₂/Ar for pyrolysis/stability, or air/O₂ to burn off organics and quantify metal oxide ash.",
                "Use a standard 10 °C/min ramp (5 °C/min for better separation of overlapping weight-loss steps)."
            ),
            limitations = "Destructive; cannot identify evolved gases unless hyphenated to FTIR or MS (TGA-MS/FTIR).",
            pairedWith = listOf("DSC", "FTIR", "BET / BJH", "CHNS/O"),
            testingOrderPriority = 4
        ),
        AnalysisTechnique(
            id = "dsc",
            name = "Differential Scanning Calorimetry",
            acronym = "DSC",
            category = AnalysisCategory.THERMAL_ELEMENTAL,
            compatibleMaterials = listOf(
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.ORGANIC_SMALL_MOL,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM
            ),
            measures = "Glass transition (Tg), melting (Tm), crystallization, curing enthalpy, and polymorphism.",
            compatibleStates = listOf("Dry Solid", "Powder", "Film", "Wet Hydrogel (sealed pan)"),
            typicalSampleAmount = "2–10 mg",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive (sealed pan)",
            samplePrepSteps = listOf(
                "Run TGA first to know the decomposition temperature—never heat a DSC sample past degradation inside the cell.",
                "Weigh 3–8 mg into an Al pan and flatten to maximize thermal contact with the pan bottom; crimp lid tightly.",
                "Use hermetic sealed pans for wet hydrogels or volatile compounds to prevent mass loss and baseline drift.",
                "Run a Heat–Cool–Heat cycle under N₂ (10 °C/min) to erase thermal history before reading Tg."
            ),
            limitations = "Peak positions shift with heating rate; overlapping transitions can mask weak Tg events without modulated DSC.",
            pairedWith = listOf("TGA", "GPC / SEC", "DMA", "PXRD"),
            testingOrderPriority = 4
        ),
        AnalysisTechnique(
            id = "eds_edx",
            name = "Energy-Dispersive X-Ray Spectroscopy",
            acronym = "EDS / EDX",
            category = AnalysisCategory.THERMAL_ELEMENTAL,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Localized elemental composition (atomic/wt.%) and 2D spatial elemental mapping coupled to SEM or TEM.",
            compatibleStates = listOf("Dry SEM/TEM Specimen"),
            typicalSampleAmount = "1–5 mg (same SEM/TEM prep)",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (beam/coating)",
            samplePrepSteps = listOf(
                "Use a conductive coating that does NOT overlap elements of interest (e.g., use C coating if measuring Au or Pt NPs).",
                "For TEM-EDS of Cu-containing catalysts, mount on Ni, Mo, or Au grids instead of Cu grids.",
                "Ensure accelerating voltage is at least 2× the energy of your highest X-ray emission line (e.g., 15–20 kV for Fe/Cu Kα).",
                "Acquire maps across multiple fields for representative semi-quantitative ratios."
            ),
            limitations = "Semi-quantitative for light elements (C, N, O; cannot detect H/Li); overlapping peaks (e.g., S Kα / Mo Lα) require careful deconvolution.",
            pairedWith = listOf("SEM", "TEM", "XPS", "ICP-OES / MS"),
            testingOrderPriority = 3
        ),
        AnalysisTechnique(
            id = "icp",
            name = "ICP-OES / ICP-MS",
            acronym = "ICP-OES / MS",
            category = AnalysisCategory.THERMAL_ELEMENTAL,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.LIQUID_COLLOID,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Gold-standard bulk elemental quantification: ppm–ppb (ICP-OES) down to ppt trace levels (ICP-MS).",
            compatibleStates = listOf("Clear Digested Acid Solution"),
            typicalSampleAmount = "5–25 mg (digested)",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive (acid digestion)",
            samplePrepSteps = listOf(
                "Completely digest weighed solid in high-purity acid (e.g., HNO₃, aqua regia, or H₂O₂/HNO₃ via microwave digestion) until optically clear.",
                "Dilute with ultrapure 18.2 MΩ·cm water to keep total acid below 2–5% HNO₃ and dissolve zero suspended particulates.",
                "Filter through a 0.22 μm acid-resistant PTFE syringe filter before autosampler loading.",
                "Prepare a matrix-matched multi-point calibration curve (plus method blank and internal standard like Y or Rh)."
            ),
            limitations = "Fully destructive; incomplete digestion biases metal loadings low; cannot quantify C, H, N, O, or most halogens cleanly.",
            pairedWith = listOf("EDS / EDX", "TGA", "XRF", "CHNS/O"),
            testingOrderPriority = 4
        ),
        AnalysisTechnique(
            id = "chns",
            name = "CHNS/O Elemental Analysis",
            acronym = "CHNS/O",
            category = AnalysisCategory.THERMAL_ELEMENTAL,
            compatibleMaterials = listOf(
                MaterialType.ORGANIC_SMALL_MOL,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.NANOPARTICLES
            ),
            measures = "Bulk weight percentages of C, H, N, S (and optionally O) to confirm empirical formula and organic functionalization.",
            compatibleStates = listOf("Dry Homogeneous Powder", "Dry Solid"),
            typicalSampleAmount = "2–5 mg (per run)",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive (combustion)",
            samplePrepSteps = listOf(
                "Dry completely under vacuum (even 1–2% residual water or ethanol throws off C/H ratios noticeably).",
                "Homogenize and accurately weigh 2–3 mg into a tin (Sn) capsule on a microbalance (use Ag capsules for O mode).",
                "Fold and crimp the capsule tightly to trap zero air bubbles inside.",
                "Run duplicates alongside a combustion standard (e.g., acetanilide or sulfanilamide)."
            ),
            limitations = "Destructive; cannot identify molecular structure or distinguish solvent impurities matching C/H/N ratios.",
            pairedWith = listOf("NMR", "TGA", "ICP-OES / MS", "SC-XRD"),
            testingOrderPriority = 4
        ),
        AnalysisTechnique(
            id = "xrf",
            name = "X-Ray Fluorescence",
            acronym = "XRF",
            category = AnalysisCategory.THERMAL_ELEMENTAL,
            compatibleMaterials = listOf(
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.NANOPARTICLES,
                MaterialType.THIN_FILM,
                MaterialType.LIQUID_COLLOID
            ),
            measures = "Rapid, bulk multi-element screening and composition ratios for elements from Na/Mg to U.",
            compatibleStates = listOf("Dry Powder", "Pressed Pellet", "Thin Film", "Liquid"),
            typicalSampleAmount = "0.2–5 g (bulk) or film",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "For best accuracy, grind dry powder finely and press into a flat pellet (optionally with boric acid/wax binder) or pack smoothly in a Mylar-film cup.",
                "Ensure sufficient sample thickness (infinite-thickness criterion) for reproducible quantification.",
                "For trace liquids, load into disposable XRF cups covered with thin polypropylene or Mylar film.",
                "Compare against matrix-matched standards if reporting exact wt.% rather than semi-quantitative screening."
            ),
            limitations = "Poor sensitivity for light elements (Z < 11); generally requires more mass than EDS or ICP-OES for reliable bulk stats.",
            pairedWith = listOf("ICP-OES / MS", "PXRD", "EDS / EDX"),
            testingOrderPriority = 1
        ),

        // =========================================================================
        // 5. SURFACE & POROSITY (4)
        // =========================================================================
        AnalysisTechnique(
            id = "bet_bjh",
            name = "BET Surface Area & BJH Pore Size (N₂)",
            acronym = "BET / BJH",
            category = AnalysisCategory.SURFACE_POROSITY,
            compatibleMaterials = listOf(
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.NANOPARTICLES,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Specific surface area (m²/g), micropore/mesopore volume, and pore diameter distribution via N₂ physisorption.",
            compatibleStates = listOf("Dry Porous Powder", "Lyophilized Aerogel/Hydrogel"),
            typicalSampleAmount = "50–200 mg",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive (vacuum heat)",
            samplePrepSteps = listOf(
                "Check TGA first so degassing temperature stays safely below thermal decomposition (or MOF linker collapse).",
                "Load 50–150 mg dry sample (use enough mass for ≥ 10–20 m² total surface area inside the bulb tube) and record exact empty vs filled mass.",
                "Vacuum degas at 100–200 °C for 6–12 h (use gentle 60–100 °C for polymers/lyophilized hydrogels) to clear adsorbed H₂O and guests.",
                "Re-weigh after degassing to get accurate dry mass before running N₂ adsorption/desorption at 77 K."
            ),
            limitations = "Time-consuming degassing; N₂ struggles with ultramicropores (< 0.7 nm, use Ar/CO₂) and low-area solids (< 1 m²/g, use Kr).",
            pairedWith = listOf("TGA", "PXRD", "SEM", "TPD / TPR"),
            testingOrderPriority = 2
        ),
        AnalysisTechnique(
            id = "zeta",
            name = "Zeta Potential",
            acronym = "Zeta",
            category = AnalysisCategory.SURFACE_POROSITY,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.LIQUID_COLLOID
            ),
            measures = "Surface charge (mV), isoelectric point (pI vs pH), and electrostatic colloidal stability (|ζ| > 30 mV = stable).",
            compatibleStates = listOf("Dilute Aqueous Suspension"),
            typicalSampleAmount = "0.8–1 mL",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Disperse sample weakly in low-salt water or dilute buffer (1–10 mM KCl/NaCl preferred; high-salt PBS degrades electrodes).",
                "Record exact solution pH—zeta potential is meaningless without reporting pH and ionic strength.",
                "Fill the folded capillary cell slowly from the bottom using a syringe so zero air bubbles touch the gold electrodes.",
                "Equilibrate at 25 °C for 2 min and measure in triplicate."
            ),
            limitations = "High ionic strength compresses the electrical double layer and causes Joule heating/electrode blackening; non-polar solvents need specialized cells.",
            pairedWith = listOf("DLS", "NTA", "TEM"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "wca",
            name = "Water Contact Angle",
            acronym = "WCA",
            category = AnalysisCategory.SURFACE_POROSITY,
            compatibleMaterials = listOf(
                MaterialType.THIN_FILM,
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.POWDER_MOF_CATALYST
            ),
            measures = "Surface wettability, hydrophilicity (θ < 90°) vs hydrophobicity (θ > 90°), and surface free energy.",
            compatibleStates = listOf("Flat Coating", "Film", "Pressed Powder Pellet"),
            typicalSampleAmount = "1×1 cm² surface",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Ensure surface is flat, clean, and blown dry with N₂ (press powders into smooth pellets if necessary).",
                "Dispense a small sessile drop (2–5 μL) of ultrapure deionized water gently onto the surface without vibration.",
                "Capture droplet profile quickly (within 1–5 s) to minimize evaporation or water absorption on porous films.",
                "Repeat at ≥ 3–5 random spots across the surface and report mean ± SD."
            ),
            limitations = "Surface roughness strongly inflates contact angles (Wenzel/Cassie–Baxter effects); porous hydrogels absorb droplets rapidly.",
            pairedWith = listOf("AFM", "XPS", "FTIR", "GI-XRD"),
            testingOrderPriority = 1
        ),
        AnalysisTechnique(
            id = "tpd_tpr",
            name = "TPD / TPR Chemisorption",
            acronym = "TPD / TPR",
            category = AnalysisCategory.SURFACE_POROSITY,
            compatibleMaterials = listOf(
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.NANOPARTICLES
            ),
            measures = "Acid/base active-site density (NH₃/CO₂-TPD), catalyst reducibility (H₂-TPR), and metal-support interaction.",
            compatibleStates = listOf("Dry Catalyst Powder / Pellets"),
            typicalSampleAmount = "50–150 mg",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive (chemical reduction/heat)",
            samplePrepSteps = listOf(
                "Sieve powder to uniform mesh (e.g., 40–60 mesh) so gas flows cleanly without channeling or clogging the quartz U-tube.",
                "Plug sample neatly between quartz wool beds inside the reactor tube.",
                "Pre-treat in situ with inert He/Ar (for TPD) or oxidizing gas (for TPR) to strip adsorbed moisture/carbonates.",
                "Keep ramp rate moderate (5–10 °C/min) while monitoring TCD or MS signal."
            ),
            limitations = "High-temperature reduction or probe gas irreversibly alters the catalyst; overlapping desorption peaks need careful fitting.",
            pairedWith = listOf("BET / BJH", "PXRD", "XPS", "TGA"),
            testingOrderPriority = 4
        ),

        // =========================================================================
        // 6. MECHANICAL & HYDROGEL (4)
        // =========================================================================
        AnalysisTechnique(
            id = "rheometry",
            name = "Oscillatory Rheometry",
            acronym = "Rheometry",
            category = AnalysisCategory.MECHANICAL_HYDROGEL,
            compatibleMaterials = listOf(
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.LIQUID_COLLOID
            ),
            measures = "Storage/loss moduli (G′, G″), gelation time, shear-thinning viscosity, yield stress, and self-healing recovery.",
            compatibleStates = listOf("Wet Hydrogel", "Pre-gel Liquid", "Viscous Paste"),
            typicalSampleAmount = "0.3–1.5 mL",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (shear/trimming)",
            samplePrepSteps = listOf(
                "Choose matching geometry: cone-plate for low-viscosity liquids, parallel-plate (20–40 mm, roughened/sandblasted) for soft hydrogels to stop slip.",
                "Load gently without trapping air bubbles; trim excess gel flush at the plate edge.",
                "Place a solvent trap or thin silicone oil seal around the perimeter to stop hydrogel evaporation during sweeps.",
                "Run strain sweep first to find the linear viscoelastic region (LVR), then run frequency/time/step-strain sweeps inside LVR."
            ),
            limitations = "Wall slip and edge fracture corrupt high-strain data; evaporation hardens hydrogels during long temperature/time sweeps.",
            pairedWith = listOf("Swelling", "UTM", "Confocal", "FTIR"),
            testingOrderPriority = 2
        ),
        AnalysisTechnique(
            id = "dma",
            name = "Dynamic Mechanical Analysis",
            acronym = "DMA",
            category = AnalysisCategory.MECHANICAL_HYDROGEL,
            compatibleMaterials = listOf(
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.THIN_FILM
            ),
            measures = "Solid viscoelasticity (E′, E″, tan δ), accurate Tg (much more sensitive than DSC), and damping behavior.",
            compatibleStates = listOf("Machined Solid Bar", "Dry Polymer Film"),
            typicalSampleAmount = "30×5×1 mm strip",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (thermal/clamping)",
            samplePrepSteps = listOf(
                "Mold or cut bubble-free, uniform rectangular strips matching the selected clamp (tension for thin films, dual-cantilever/3-point bend for rigid bars).",
                "Measure length, width, and thickness at 3 points with a digital caliper—small thickness errors cube into modulus errors.",
                "Verify clamp torque is tight enough to prevent slippage without crushing soft elastomers.",
                "Pre-test frequency/amplitude at room temperature inside the linear elastic range before running temperature ramps."
            ),
            limitations = "Extremely sensitive to specimen geometry errors and voids; unsuitable for weak liquids or un-self-supporting soft gels.",
            pairedWith = listOf("DSC", "TGA", "UTM", "Rheometry"),
            testingOrderPriority = 3
        ),
        AnalysisTechnique(
            id = "utm",
            name = "Tensile / Compression Testing (UTM)",
            acronym = "UTM",
            category = AnalysisCategory.MECHANICAL_HYDROGEL,
            compatibleMaterials = listOf(
                MaterialType.HYDROGEL_POLYMER,
                MaterialType.THIN_FILM
            ),
            measures = "Young's modulus, ultimate tensile/compressive strength, elongation at break, toughness, and cyclic hysteresis.",
            compatibleStates = listOf("Dog-bone Film", "Hydrogel Cylinder"),
            typicalSampleAmount = "3–5 replicate specimens",
            isDestructive = true,
            destructiveness = Destructiveness.DESTRUCTIVE,
            destructivenessNote = "Destructive (pulled/crushed)",
            samplePrepSteps = listOf(
                "Prepare standardized dimensions: dog-bone strips (ASTM D638/D882) for tensile films, or flat-parallel cylinders (aspect ratio ~1:1) for hydrogel compression.",
                "Equilibrate hydrogels in PBS/water right before testing and dab excess surface moisture lightly.",
                "Select a load cell matched to expected force (e.g., 10–100 N for soft hydrogels, kN for tough plastics) for low noise.",
                "Test at least n = 3–5 replicates at a constant crosshead speed (e.g., 5–10 mm/min) for meaningful mean ± SD."
            ),
            limitations = "Destructive; grip slippage or uneven cylinder ends invalidate modulus calculations; requires larger sample mass than thermal/optical tests.",
            pairedWith = listOf("Rheometry", "Swelling", "DMA", "SEM"),
            testingOrderPriority = 4
        ),
        AnalysisTechnique(
            id = "swelling",
            name = "Swelling Ratio & Gel Fraction",
            acronym = "Swelling",
            category = AnalysisCategory.MECHANICAL_HYDROGEL,
            compatibleMaterials = listOf(
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Equilibrium water uptake capacity (%), swelling kinetics, pH/temp responsiveness, and covalent crosslinking efficiency.",
            compatibleStates = listOf("Dry Lyophilized / Xerogel Disk"),
            typicalSampleAmount = "3 disks (~20–100 mg each)",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive (swelling step)",
            samplePrepSteps = listOf(
                "Dry or lyophilize freshly cast hydrogel disks to constant mass and record initial dry weight (Wd).",
                "Immerse fully in DI water or PBS (pH 7.4) at controlled temperature (e.g., 25 or 37 °C).",
                "At scheduled intervals, lift gently, blot ONLY surface droplets on lint-free paper without squeezing, and weigh (Ws).",
                "For gel fraction, dry the fully leached equilibrium gel again (Wdf) and compute GF% = (Wdf / Wd) × 100%."
            ),
            limitations = "Weakly crosslinked gels can erode/disintegrate; inconsistent blotting causes large scatter in replicate weights.",
            pairedWith = listOf("Rheometry", "FTIR", "SEM", "UTM"),
            testingOrderPriority = 1
        ),

        // =========================================================================
        // 7. ELECTROCHEM & MAGNETIC (3)
        // =========================================================================
        AnalysisTechnique(
            id = "cv",
            name = "Cyclic Voltammetry",
            acronym = "CV",
            category = AnalysisCategory.ELECTROCHEM_MAGNETIC,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.LIQUID_COLLOID,
                MaterialType.ORGANIC_SMALL_MOL
            ),
            measures = "Redox potentials (E₁/₂), electrochemical reversibility, HOMO/LUMO gap, capacitance, and electrocatalytic onset.",
            compatibleStates = listOf("Conductive Film/Ink", "Electrolyte Solution"),
            typicalSampleAmount = "1–5 mg ink or 1 mM soln.",
            isDestructive = false,
            destructiveness = Destructiveness.SEMI_DESTRUCTIVE,
            destructivenessNote = "Semi-destructive (electrode ink/cycling)",
            samplePrepSteps = listOf(
                "Polish glassy carbon working electrode cleanly with 0.05 μm alumina slurry, rinse, and sonicate before loading.",
                "For powder catalysts/MOFs: prepare ink (e.g., 2–5 mg powder + Nafion + ethanol/water), sonicate, drop-cast onto GC, and dry.",
                "Use supporting electrolyte (0.1 M KCl/KOH/H₂SO₄ aqueous, or 0.1 M TBAPF₆ in dry MeCN) and purge dissolved O₂ with N₂/Ar for 15 min.",
                "Always reference potentials clearly (Ag/AgCl, SCE, RHE, or internal Fc/Fc⁺ standard for organic solvents)."
            ),
            limitations = "Sensitive to iR drop in resistive solvents/MOFs, O₂ contamination, and binder mass-transport resistance.",
            pairedWith = listOf("EIS", "XPS", "UV-Vis / DRS", "PXRD"),
            testingOrderPriority = 2
        ),
        AnalysisTechnique(
            id = "eis",
            name = "Electrochemical Impedance Spectroscopy",
            acronym = "EIS",
            category = AnalysisCategory.ELECTROCHEM_MAGNETIC,
            compatibleMaterials = listOf(
                MaterialType.THIN_FILM,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.NANOPARTICLES,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Charge-transfer resistance (Rct), solution resistance (Rs), ionic conductivity, and double-layer capacitance.",
            compatibleStates = listOf("Modified Electrode", "Conductive Hydrogel/Film"),
            typicalSampleAmount = "1 electrode or gel disk",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive (small AC perturbation)",
            samplePrepSteps = listOf(
                "Set up the same 3-electrode cell used for CV (commonly in 5 mM [Fe(CN)₆]³⁻/⁴⁻ probe for sensor surface checks).",
                "Hold at open-circuit potential (OCP) or desired catalytic bias and apply a small AC sine wave (5–10 mV amplitude) from 100 kHz down to 0.01 Hz.",
                "Keep leads short and shielded inside a Faraday cage to suppress 50/60 Hz ambient noise.",
                "Fit the Nyquist plot using a physically justified equivalent circuit (e.g., Randles circuit)—avoid over-parameterizing."
            ),
            limitations = "Equivalent circuits are non-unique; requires steady-state linear system behavior during frequency sweep.",
            pairedWith = listOf("CV", "XPS", "SEM"),
            testingOrderPriority = 2
        ),
        AnalysisTechnique(
            id = "vsm",
            name = "Vibrating Sample Magnetometry",
            acronym = "VSM",
            category = AnalysisCategory.ELECTROCHEM_MAGNETIC,
            compatibleMaterials = listOf(
                MaterialType.NANOPARTICLES,
                MaterialType.POWDER_MOF_CATALYST,
                MaterialType.THIN_FILM,
                MaterialType.HYDROGEL_POLYMER
            ),
            measures = "Saturation magnetization (Ms), coercivity (Hc), remanence (Mr), and superparamagnetism (M–H hysteresis loop).",
            compatibleStates = listOf("Dry Powder", "Thin Film", "Dry Magnetic Gel"),
            typicalSampleAmount = "5–30 mg",
            isDestructive = false,
            destructiveness = Destructiveness.NON_DESTRUCTIVE,
            destructivenessNote = "Non-destructive",
            samplePrepSteps = listOf(
                "Weigh 5–20 mg of completely dry powder (e.g., Fe₃O₄, CoFe₂O₄, or magnetic composites) into a non-magnetic diamagnetic gelatin/PTFE capsule.",
                "Pack tightly with non-magnetic cotton/PTFE tape so particles cannot physically rotate in the magnetic field.",
                "Avoid metal spatulas during transfer (use plastic/ceramic spatulas) to prevent ferromagnetic dust contamination.",
                "Normalize magnetization cleanly to total sample mass (emu/g) and subtract holder background if signal is weak."
            ),
            limitations = "Measures total magnetic moment per gram (organic coatings dilute Ms); cannot identify crystal phase on its own.",
            pairedWith = listOf("PXRD", "TEM", "TGA", "XPS"),
            testingOrderPriority = 1
        )
    )
}
