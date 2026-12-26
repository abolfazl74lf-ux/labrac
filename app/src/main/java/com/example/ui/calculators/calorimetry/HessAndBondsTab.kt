package com.example.ui.calculators.calorimetry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark

private val ExoOrange = Color(0xFFEA580C)
private val ExoRed = Color(0xFFDC2626)
private val EndoBlue = Color(0xFF0284C7)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HessAndBondsTab(
    uiState: CalorimetryUiState,
    viewModel: CalorimetryViewModel,
    onSendToGibbs: () -> Unit
) {
    val session = uiState.session
    val mode = session.hessBondsModeEnum()
    val energyUnit = session.energyUnitEnum()

    // Dialog states
    var speciesPickerForProduct by remember { mutableStateOf<Boolean?>(null) }
    var bondPickerForFormed by remember { mutableStateOf<Boolean?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Mode toggle + Energy unit + Reset
        item(key = "hess_mode_bar") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Thermochemistry Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EnergyUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = energyUnit == u,
                                    onClick = { viewModel.setEnergyUnit(u) },
                                    label = { Text(u.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        selectedLabelColor = PrimaryPurple
                                    )
                                )
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        HessBondsMode.entries.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { viewModel.setHessBondsMode(m) },
                                label = { Text(m.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    selectedLabelColor = PrimaryPurple
                                ),
                                modifier = Modifier.testTag("hess_mode_${m.name.lowercase()}")
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = viewModel::resetHessBonds,
                            leadingIcon = { Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Reset", fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        if (mode == HessBondsMode.HESS_FORMATION) {
            // Presets
            item(key = "hess_presets") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(HessPreset.entries) { preset ->
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.loadHessPreset(preset) },
                            label = { Text(preset.title, fontSize = 12.sp) },
                            modifier = Modifier.testTag("hess_preset_${preset.name.lowercase()}")
                        )
                    }
                }
            }

            // Reactants card
            item(key = "hess_reactants") {
                SpeciesListCard(
                    title = "Reactants (Σν subtracted)",
                    accentColor = EndoBlue,
                    rows = session.safeHessReactants(),
                    onAddClick = { speciesPickerForProduct = false },
                    onCoeffChange = { id, txt -> viewModel.updateHessCoeff(false, id, txt) },
                    onDeleteRow = { id -> viewModel.deleteHessRow(false, id) }
                )
            }

            // Products card
            item(key = "hess_products") {
                SpeciesListCard(
                    title = "Products (Σν added)",
                    accentColor = ScienceEmerald,
                    rows = session.safeHessProducts(),
                    onAddClick = { speciesPickerForProduct = true },
                    onCoeffChange = { id, txt -> viewModel.updateHessCoeff(true, id, txt) },
                    onDeleteRow = { id -> viewModel.deleteHessRow(true, id) }
                )
            }

            // Hero Hess Result Card + cross-tool buttons
            item(key = "hess_results") {
                val res = uiState.hessResult
                if (res != null) {
                    val dhPrimary = if (energyUnit == EnergyUnit.KJ_MOL) {
                        "${CalorimetryEngine.formatSigned(res.dHrKjMol, 2)} kJ/mol"
                    } else {
                        "${CalorimetryEngine.formatSigned(res.dHrKjMol / CalorimetryEngine.KJ_PER_KCAL, 2)} kcal/mol"
                    }
                    val dgPrimary = if (energyUnit == EnergyUnit.KJ_MOL) {
                        "${CalorimetryEngine.formatSigned(res.dGrKjMol, 2)} kJ/mol"
                    } else {
                        "${CalorimetryEngine.formatSigned(res.dGrKjMol / CalorimetryEngine.KJ_PER_KCAL, 2)} kcal/mol"
                    }
                    val gradStart = if (res.isExothermic) ExoRed else EndoBlue
                    val gradEnd = if (res.isExothermic) ExoOrange else ScienceTeal

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.linearGradient(listOf(gradStart, gradEnd)))
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(res.equationSummary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.92f))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    WhitePill(if (res.isExothermic) "Exothermic" else "Endothermic")
                                    WhitePill(if (res.isSpontaneous) "Spontaneous @ 298.15 K" else "Non-Spontaneous @ 298.15 K")
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("ΔH°rxn", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                                        Text(dhPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("ΔS°rxn", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                                        Text("${CalorimetryEngine.formatSigned(res.dSrJMolK, 2)} J/mol·K", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                                Text("ΔG°rxn (298.15 K) = $dgPrimary", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onSendToGibbs,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("send_hess_to_gibbs_button")
                    ) {
                        Text("Send ΔH° & ΔS° to Gibbs ΔG(T)")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = viewModel::sendHessOrBdeToSafety,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("send_hess_to_safety_button")
                    ) {
                        Text("Check Scale-Up ΔTad")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Surface(shape = RoundedCornerShape(12.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Text(uiState.hessError ?: "Add reactants and products.", fontSize = 12.sp, color = Color(0xFFB45309), modifier = Modifier.padding(14.dp))
                    }
                }
            }
        } else {
            // Mode B: Bond Enthalpies (BDE)
            item(key = "bde_broken") {
                BondListCard(
                    title = "Bonds Broken (Reactants, +)",
                    accentColor = ExoOrange,
                    rows = session.safeBdeBroken(),
                    onAddClick = { bondPickerForFormed = false },
                    onCountChange = { id, txt -> viewModel.updateBondCount(false, id, txt) },
                    onDeleteRow = { id -> viewModel.deleteBondRow(false, id) }
                )
            }

            item(key = "bde_formed") {
                BondListCard(
                    title = "Bonds Formed (Products, −)",
                    accentColor = ScienceEmerald,
                    rows = session.safeBdeFormed(),
                    onAddClick = { bondPickerForFormed = true },
                    onCountChange = { id, txt -> viewModel.updateBondCount(true, id, txt) },
                    onDeleteRow = { id -> viewModel.deleteBondRow(true, id) }
                )
            }

            item(key = "bde_results") {
                val res = uiState.bdeResult
                if (res != null) {
                    val dhDisplay = if (energyUnit == EnergyUnit.KJ_MOL) {
                        "${CalorimetryEngine.formatSigned(res.deltaHEstKjMol, 1)} kJ/mol"
                    } else {
                        "${CalorimetryEngine.formatSigned(res.deltaHEstKjMol / CalorimetryEngine.KJ_PER_KCAL, 1)} kcal/mol"
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        if (res.isExothermic) listOf(ExoRed, ExoOrange) else listOf(EndoBlue, ScienceTeal)
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Estimated ΔH_rxn (Bond Enthalpies)", fontSize = 12.sp, color = Color.White.copy(alpha = 0.88f))
                                Text(dhDisplay, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    WhitePill("Broken: +${CalorimetryEngine.formatNum(res.sumBrokenKj, 0)} kJ")
                                    WhitePill("Formed: −${CalorimetryEngine.formatNum(res.sumFormedKj, 0)} kJ")
                                    WhitePill(if (res.isExothermic) "Exothermic" else "Endothermic")
                                }
                                Text(
                                    text = "Note: Average gas-phase bond dissociation energies provide estimates; phase changes and resonance are not included.",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = viewModel::sendHessOrBdeToSafety,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Check Scale-Up ΔTad")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Surface(shape = RoundedCornerShape(12.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                        Text(uiState.bdeError ?: "Add broken and formed bonds.", fontSize = 12.sp, color = Color(0xFFB45309), modifier = Modifier.padding(14.dp))
                    }
                }
            }
        }

        item(key = "hess_bottom_space") { Spacer(Modifier.height(24.dp)) }
    }

    // Searchable Species Picker Dialog
    speciesPickerForProduct?.let { isProd ->
        SpeciesPickerDialog(
            title = if (isProd) "Add Product Species" else "Add Reactant Species",
            onDismiss = { speciesPickerForProduct = null },
            onSelectCatalog = { sp ->
                viewModel.addHessSpecies(isProd, sp)
                speciesPickerForProduct = null
            },
            onAddCustom = { label, phase, dHf, sVal, dGf ->
                viewModel.addCustomHessSpecies(isProd, label, phase, dHf, sVal, dGf)
                speciesPickerForProduct = null
            }
        )
    }

    // Bond Picker Dialog
    bondPickerForFormed?.let { isFormed ->
        BondPickerDialog(
            title = if (isFormed) "Add Bond Formed (−)" else "Add Bond Broken (+)",
            onDismiss = { bondPickerForFormed = null },
            onAddBond = { label, bde, isCustom ->
                viewModel.addBond(isFormed, label, bde, isCustom = isCustom)
                bondPickerForFormed = null
            }
        )
    }
}

@Composable
private fun WhitePill(text: String) {
    Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.22f)) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
    }
}

@Composable
private fun SpeciesListCard(
    title: String,
    accentColor: Color,
    rows: List<ReactionParticipantRow>,
    onAddClick: () -> Unit,
    onCoeffChange: (String, String) -> Unit,
    onDeleteRow: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accentColor)
                OutlinedButton(
                    onClick = onAddClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Species", fontSize = 12.sp)
                }
            }
            if (rows.isEmpty()) {
                Text("No species added yet.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = row.coeffText,
                            onValueChange = { onCoeffChange(row.id, it) },
                            label = { Text("ν", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(68.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${row.label}(${row.phase})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("ΔHf° ${row.dHfKjMol} kJ · S° ${row.sJMolK} J/K", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDeleteRow(row.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove species", tint = ExoRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BondListCard(
    title: String,
    accentColor: Color,
    rows: List<BondCountRow>,
    onAddClick: () -> Unit,
    onCountChange: (String, String) -> Unit,
    onDeleteRow: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accentColor)
                OutlinedButton(onClick = onAddClick, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Bond", fontSize = 12.sp)
                }
            }
            if (rows.isEmpty()) {
                Text("No bonds added yet.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = row.countText,
                            onValueChange = { onCountChange(row.id, it) },
                            label = { Text("#", fontSize = 10.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(68.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextDark)
                            Text("${CalorimetryEngine.formatNum(row.bdeKjMol, 0)} kJ/mol per bond", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDeleteRow(row.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove bond", tint = ExoRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeciesPickerDialog(
    title: String,
    onDismiss: () -> Unit,
    onSelectCatalog: (ThermoSpecies) -> Unit,
    onAddCustom: (label: String, phase: String, dHf: Double, sVal: Double, dGf: Double) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var customMode by remember { mutableStateOf(false) }
    var cLabel by remember { mutableStateOf("") }
    var cPhase by remember { mutableStateOf("l") }
    var cDh by remember { mutableStateOf("") }
    var cS by remember { mutableStateOf("") }
    var cDg by remember { mutableStateOf("") }

    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) StandardSpeciesCatalog.species
        else StandardSpeciesCatalog.species.filter {
            it.formula.lowercase().contains(q) || it.name.lowercase().contains(q) || it.phase.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !customMode, onClick = { customMode = false }, label = { Text("NIST Database", fontSize = 11.sp) })
                    FilterChip(selected = customMode, onClick = { customMode = true }, label = { Text("+ Custom Species", fontSize = 11.sp) })
                }
                if (!customMode) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search H₂O, CO₂, ethanol...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                        items(filtered, key = { it.id }) { sp ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectCatalog(sp) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${sp.displayLabel} — ${sp.name}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextDark)
                                    Text("ΔHf° ${sp.dHfKjMol} kJ/mol · S° ${sp.sJMolK} J/K", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider(color = Color(0xFFF1F5F9))
                        }
                    }
                } else {
                    OutlinedTextField(value = cLabel, onValueChange = { cLabel = it }, label = { Text("Formula / Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cPhase, onValueChange = { cPhase = it }, label = { Text("Phase (g, l, s, aq)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cDh, onValueChange = { cDh = it }, label = { Text("ΔHf° (kJ/mol)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cS, onValueChange = { cS = it }, label = { Text("S° (J/mol·K)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cDg, onValueChange = { cDg = it }, label = { Text("Optional ΔGf° (kJ/mol)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (customMode) {
                Button(
                    onClick = {
                        val dh = CalorimetryEngine.parseDouble(cDh) ?: 0.0
                        val sv = CalorimetryEngine.parseDouble(cS) ?: 0.0
                        val dg = CalorimetryEngine.parseDouble(cDg) ?: (dh - 298.15 * sv / 1000.0)
                        onAddCustom(cLabel, cPhase, dh, sv, dg)
                    }
                ) { Text("Add") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun BondPickerDialog(
    title: String,
    onDismiss: () -> Unit,
    onAddBond: (label: String, bdeKjMol: Double, isCustom: Boolean) -> Unit
) {
    var customMode by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf("") }
    var bdeText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !customMode, onClick = { customMode = false }, label = { Text("BDE Table", fontSize = 11.sp) })
                    FilterChip(selected = customMode, onClick = { customMode = true }, label = { Text("+ Custom Bond", fontSize = 11.sp) })
                }
                if (!customMode) {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                        items(BondCatalog.entries, key = { it.id }) { entry ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Transparent,
                                border = BorderStroke(0.5.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clickable { onAddBond(entry.label, entry.bdeKjMol, false) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(entry.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TextDark)
                                    Text("${entry.bdeKjMol.toInt()} kJ/mol", fontSize = 12.sp, color = PrimaryPurple, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Bond Label (e.g., C–F)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bdeText, onValueChange = { bdeText = it }, label = { Text("BDE (kJ/mol)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (customMode) {
                Button(
                    onClick = {
                        val v = CalorimetryEngine.parseDouble(bdeText) ?: return@Button
                        if (v > 0.0) onAddBond(label.trim().ifEmpty { "Custom Bond" }, v, true)
                    }
                ) { Text("Add") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
