package com.example.ui.calculators.ionic

object IonicCatalog {

    const val DEFAULT_KIELLAND_PM = 450.0

    // Kielland (1937) hydrated ion diameters a₀ in pm
    object Ions {
        val H = IonDefinition("H⁺", "Hydrogen", +1, 900.0)
        val Li = IonDefinition("Li⁺", "Lithium", +1, 600.0)
        val Na = IonDefinition("Na⁺", "Sodium", +1, 450.0)
        val K = IonDefinition("K⁺", "Potassium", +1, 300.0)
        val NH4 = IonDefinition("NH₄⁺", "Ammonium", +1, 250.0)
        val Cs = IonDefinition("Cs⁺", "Cesium", +1, 250.0)
        val Ca = IonDefinition("Ca²⁺", "Calcium", +2, 600.0)
        val Mg = IonDefinition("Mg²⁺", "Magnesium", +2, 800.0)
        val Ba = IonDefinition("Ba²⁺", "Barium", +2, 500.0)
        val Zn = IonDefinition("Zn²⁺", "Zinc", +2, 600.0)
        val Cu = IonDefinition("Cu²⁺", "Copper(II)", +2, 600.0)
        val Fe2 = IonDefinition("Fe²⁺", "Iron(II)", +2, 600.0)
        val Fe3 = IonDefinition("Fe³⁺", "Iron(III)", +3, 900.0)
        val Al = IonDefinition("Al³⁺", "Aluminum", +3, 900.0)

        val Cl = IonDefinition("Cl⁻", "Chloride", -1, 300.0)
        val Br = IonDefinition("Br⁻", "Bromide", -1, 300.0)
        val I = IonDefinition("I⁻", "Iodide", -1, 300.0)
        val NO3 = IonDefinition("NO₃⁻", "Nitrate", -1, 300.0)
        val OH = IonDefinition("OH⁻", "Hydroxide", -1, 350.0)
        val CH3COO = IonDefinition("CH₃COO⁻", "Acetate", -1, 450.0)
        val HCO3 = IonDefinition("HCO₃⁻", "Bicarbonate", -1, 450.0)
        val H2PO4 = IonDefinition("H₂PO₄⁻", "Dihydrogen phosphate", -1, 450.0)
        val SO4 = IonDefinition("SO₄²⁻", "Sulfate", -2, 400.0)
        val CO3 = IonDefinition("CO₃²⁻", "Carbonate", -2, 450.0)
        val HPO4 = IonDefinition("HPO₄²⁻", "Hydrogen phosphate", -2, 400.0)
        val PO4 = IonDefinition("PO₄³⁻", "Phosphate", -3, 400.0)
    }

    // 29 common lab electrolytes with exact stoichiometric dissociation
    val electrolytes: List<ElectrolyteDefinition> = listOf(
        // 1:1 Salts
        ElectrolyteDefinition("nacl", "NaCl", "Sodium chloride", "1:1 Salts", listOf(IonStoich(Ions.Na, 1), IonStoich(Ions.Cl, 1))),
        ElectrolyteDefinition("kcl", "KCl", "Potassium chloride", "1:1 Salts", listOf(IonStoich(Ions.K, 1), IonStoich(Ions.Cl, 1))),
        ElectrolyteDefinition("kno3", "KNO₃", "Potassium nitrate", "1:1 Salts", listOf(IonStoich(Ions.K, 1), IonStoich(Ions.NO3, 1))),
        ElectrolyteDefinition("nano3", "NaNO₃", "Sodium nitrate", "1:1 Salts", listOf(IonStoich(Ions.Na, 1), IonStoich(Ions.NO3, 1))),
        ElectrolyteDefinition("nh4cl", "NH₄Cl", "Ammonium chloride", "1:1 Salts", listOf(IonStoich(Ions.NH4, 1), IonStoich(Ions.Cl, 1))),
        ElectrolyteDefinition("licl", "LiCl", "Lithium chloride", "1:1 Salts", listOf(IonStoich(Ions.Li, 1), IonStoich(Ions.Cl, 1))),
        ElectrolyteDefinition("cscl", "CsCl", "Cesium chloride", "1:1 Salts", listOf(IonStoich(Ions.Cs, 1), IonStoich(Ions.Cl, 1))),
        ElectrolyteDefinition("nabr", "NaBr", "Sodium bromide", "1:1 Salts", listOf(IonStoich(Ions.Na, 1), IonStoich(Ions.Br, 1))),
        ElectrolyteDefinition("ki", "KI", "Potassium iodide", "1:1 Salts", listOf(IonStoich(Ions.K, 1), IonStoich(Ions.I, 1))),
        ElectrolyteDefinition("ch3coona", "CH₃COONa", "Sodium acetate", "1:1 Salts", listOf(IonStoich(Ions.Na, 1), IonStoich(Ions.CH3COO, 1))),

        // 2:1 / 1:2 & 2:2 Salts
        ElectrolyteDefinition("cacl2", "CaCl₂", "Calcium chloride", "Multivalent Salts", listOf(IonStoich(Ions.Ca, 1), IonStoich(Ions.Cl, 2))),
        ElectrolyteDefinition("mgcl2", "MgCl₂", "Magnesium chloride", "Multivalent Salts", listOf(IonStoich(Ions.Mg, 1), IonStoich(Ions.Cl, 2))),
        ElectrolyteDefinition("bacl2", "BaCl₂", "Barium chloride", "Multivalent Salts", listOf(IonStoich(Ions.Ba, 1), IonStoich(Ions.Cl, 2))),
        ElectrolyteDefinition("na2so4", "Na₂SO₄", "Sodium sulfate", "Multivalent Salts", listOf(IonStoich(Ions.Na, 2), IonStoich(Ions.SO4, 1))),
        ElectrolyteDefinition("k2so4", "K₂SO₄", "Potassium sulfate", "Multivalent Salts", listOf(IonStoich(Ions.K, 2), IonStoich(Ions.SO4, 1))),
        ElectrolyteDefinition("mgso4", "MgSO₄", "Magnesium sulfate", "Multivalent Salts", listOf(IonStoich(Ions.Mg, 1), IonStoich(Ions.SO4, 1))),
        ElectrolyteDefinition("znso4", "ZnSO₄", "Zinc sulfate", "Multivalent Salts", listOf(IonStoich(Ions.Zn, 1), IonStoich(Ions.SO4, 1))),
        ElectrolyteDefinition("cuso4", "CuSO₄", "Copper(II) sulfate", "Multivalent Salts", listOf(IonStoich(Ions.Cu, 1), IonStoich(Ions.SO4, 1))),
        ElectrolyteDefinition("fecl2", "FeCl₂", "Iron(II) chloride", "Multivalent Salts", listOf(IonStoich(Ions.Fe2, 1), IonStoich(Ions.Cl, 2))),

        // Trivalent Salts
        ElectrolyteDefinition("alcl3", "AlCl₃", "Aluminum chloride", "Trivalent Salts", listOf(IonStoich(Ions.Al, 1), IonStoich(Ions.Cl, 3))),
        ElectrolyteDefinition("fecl3", "FeCl₃", "Iron(III) chloride", "Trivalent Salts", listOf(IonStoich(Ions.Fe3, 1), IonStoich(Ions.Cl, 3))),
        ElectrolyteDefinition("al2so43", "Al₂(SO₄)₃", "Aluminum sulfate", "Trivalent Salts", listOf(IonStoich(Ions.Al, 2), IonStoich(Ions.SO4, 3))),

        // Buffer Species
        ElectrolyteDefinition("na2hpo4", "Na₂HPO₄", "Disodium hydrogen phosphate", "Buffer Species", listOf(IonStoich(Ions.Na, 2), IonStoich(Ions.HPO4, 1))),
        ElectrolyteDefinition("kh2po4", "KH₂PO₄", "Potassium dihydrogen phosphate", "Buffer Species", listOf(IonStoich(Ions.K, 1), IonStoich(Ions.H2PO4, 1))),
        ElectrolyteDefinition("nahco3", "NaHCO₃", "Sodium bicarbonate", "Buffer Species", listOf(IonStoich(Ions.Na, 1), IonStoich(Ions.HCO3, 1))),
        ElectrolyteDefinition("na2co3", "Na₂CO₃", "Sodium carbonate", "Buffer Species", listOf(IonStoich(Ions.Na, 2), IonStoich(Ions.CO3, 1))),

        // Strong Acids & Bases
        ElectrolyteDefinition("hcl", "HCl", "Hydrochloric acid", "Acids & Bases", listOf(IonStoich(Ions.H, 1), IonStoich(Ions.Cl, 1))),
        ElectrolyteDefinition("naoh", "NaOH", "Sodium hydroxide", "Acids & Bases", listOf(IonStoich(Ions.Na, 1), IonStoich(Ions.OH, 1))),
        ElectrolyteDefinition("h2so4", "H₂SO₄", "Sulfuric acid (complete dissociation)", "Acids & Bases", listOf(IonStoich(Ions.H, 2), IonStoich(Ions.SO4, 1)))
    )

    private val electrolyteMap = electrolytes.associateBy { it.id }

    fun findElectrolyte(id: String?): ElectrolyteDefinition? = id?.let { electrolyteMap[it] }

    fun defaultEntries(): List<SolutionEntry> = presets.first { it.id == "saline" }.entries

    val presets: List<ElectrolytePreset> = listOf(
        ElectrolytePreset(
            id = "saline",
            chipLabel = "0.154 M NaCl",
            description = "Physiological Saline (0.9% w/v)",
            entries = listOf(
                SolutionEntry(
                    id = "preset_saline_nacl",
                    electrolyteId = "nacl",
                    displayLabel = "NaCl",
                    concentrationText = "0.154",
                    unit = ConcUnit.M.name
                )
            )
        ),
        ElectrolytePreset(
            id = "pbs",
            chipLabel = "1× PBS Buffer",
            description = "NaCl 137, KCl 2.7, Na₂HPO₄ 10, KH₂PO₄ 1.8 mM",
            entries = listOf(
                SolutionEntry("preset_pbs_nacl", electrolyteId = "nacl", displayLabel = "NaCl", concentrationText = "137", unit = ConcUnit.MM.name),
                SolutionEntry("preset_pbs_kcl", electrolyteId = "kcl", displayLabel = "KCl", concentrationText = "2.7", unit = ConcUnit.MM.name),
                SolutionEntry("preset_pbs_na2hpo4", electrolyteId = "na2hpo4", displayLabel = "Na₂HPO₄", concentrationText = "10", unit = ConcUnit.MM.name),
                SolutionEntry("preset_pbs_kh2po4", electrolyteId = "kh2po4", displayLabel = "KH₂PO₄", concentrationText = "1.8", unit = ConcUnit.MM.name)
            )
        ),
        ElectrolytePreset(
            id = "cacl2",
            chipLabel = "0.05 M CaCl₂",
            description = "2:1 divalent cation electrolyte",
            entries = listOf(
                SolutionEntry("preset_cacl2", electrolyteId = "cacl2", displayLabel = "CaCl₂", concentrationText = "0.05", unit = ConcUnit.M.name)
            )
        ),
        ElectrolytePreset(
            id = "mgso4",
            chipLabel = "0.02 M MgSO₄",
            description = "2:2 symmetric divalent electrolyte",
            entries = listOf(
                SolutionEntry("preset_mgso4", electrolyteId = "mgso4", displayLabel = "MgSO₄", concentrationText = "0.02", unit = ConcUnit.M.name)
            )
        ),
        ElectrolytePreset(
            id = "alcl3",
            chipLabel = "0.01 M AlCl₃",
            description = "3:1 trivalent coagulant electrolyte",
            entries = listOf(
                SolutionEntry("preset_alcl3", electrolyteId = "alcl3", displayLabel = "AlCl₃", concentrationText = "0.01", unit = ConcUnit.M.name)
            )
        )
    )

    fun representativeKiellandPm(absCharge: Int): Double = when (absCharge.coerceIn(1, 4)) {
        1 -> 400.0
        2 -> 600.0
        3 -> 900.0
        else -> 900.0
    }
}
