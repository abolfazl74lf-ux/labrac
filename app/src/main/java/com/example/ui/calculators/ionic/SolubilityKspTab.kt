package com.example.ui.calculators.ionic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OutlineColor
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceBlue
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale

private val WarnBg = Color(0xFFFFFBEB)
private val WarnBorder = Color(0xFFF59E0B)
private val WarnText = Color(0xFF92400E)
private val PrecipRedBg = Color(0xFFFEF2F2)
private val PrecipRedBorder = Color(0xFFEF4444)
private val PrecipRedText = Color(0xFF991B1B)
private val SafeGreenBg = Color(0xFFECFDF5)
private val SafeGreenBorder = Color(0xFF10B981)
private val SafeGreenText = Color(0xFF065F46)

@Composable
fun SolubilityKspTab(
    uiState: IonicUiState,
    viewModel: IonicViewModel
) {
    val session = uiState.session
    val mode = session.kspSubModeEnum()
    val salt = remember(session.kspSaltId, session.kspCustomName, session.kspCustomKsp, session.kspCustomA, session.kspCustomB, session.kspCustomZPlus, session.kspCustomZMinus, session.kspCustomMw) {
        IonicKspEngine.resolveSalt(session)
    }
    var showSaltPicker by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ksp_tab_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            KspHeaderCard(
                mode = mode,
                onSelectMode = viewModel::selectKspSubMode,
                onReset = viewModel::resetTab2
            )
        }

        if (session.kspSyncedFromTab1 == true) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ScienceTeal.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, ScienceTeal.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ksp_synced_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = ScienceTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Synced I_bg = ${session.safeKspBgIonicStrength()} M from Tab 1",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ScienceTeal,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = viewModel::dismissKspSyncBanner,
                            modifier = Modifier.testTag("ksp_synced_banner_dismiss")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = ScienceTeal, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        item {
            SaltSelectionCard(
                session = session,
                salt = salt,
                onOpenPicker = { showSaltPicker = true },
                onUpdateCustom = viewModel::updateKspCustomFields
            )
        }

        if (mode == KspSubMode.SOLUBILITY) {
            item {
                KspSolubilityInputsCard(
                    session = session,
                    salt = salt,
                    onSelectCommonType = viewModel::selectKspCommonType,
                    onUpdateCommonConc = viewModel::updateKspCommonConc,
                    onSelectCommonUnit = viewModel::selectKspCommonUnit,
                    onUpdateBgI = viewModel::updateKspBgIonicStrength
                )
            }
            item {
                KspSolubilityHeroCard(result = uiState.kspSolubilityResult)
            }
            item {
                KspSolubilityChartCard(result = uiState.kspSolubilityResult)
            }
        } else {
            item {
                KspPrecipitationInputsCard(
                    session = session,
                    salt = salt,
                    onUpdateCation = viewModel::updateKspPrecipCation,
                    onSelectCationUnit = viewModel::selectKspPrecipCationUnit,
                    onUpdateAnion = viewModel::updateKspPrecipAnion,
                    onSelectAnionUnit = viewModel::selectKspPrecipAnionUnit,
                    onUpdateBgI = viewModel::updateKspBgIonicStrength
                )
            }
            item {
                KspPrecipitationResultCard(result = uiState.kspPrecipitationResult)
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showSaltPicker) {
        KspSaltPickerDialog(
            selectedId = session.kspSaltId ?: "baso4",
            onDismiss = { showSaltPicker = false },
            onSelect = {
                viewModel.selectKspSalt(it)
                showSaltPicker = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KspHeaderCard(
    mode: KspSubMode,
    onSelectMode: (KspSubMode) -> Unit,
    onReset: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Solubility & Ksp Mode",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextDark
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, OutlineColor),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onReset)
                        .testTag("ksp_reset_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Reset Ksp", tint = TextDark, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = TextDark)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                KspSubMode.entries.forEach { item ->
                    FilterChip(
                        selected = mode == item,
                        onClick = { onSelectMode(item) },
                        label = { Text(item.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                            selectedLabelColor = PrimaryPurple
                        ),
                        modifier = Modifier.testTag("ksp_mode_${item.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
private fun SaltSelectionCard(
    session: IonicSession,
    salt: SparinglySolubleSalt,
    onOpenPicker: () -> Unit,
    onUpdateCustom: (name: String?, ksp: String?, a: String?, b: String?, zPlus: String?, zMinus: String?, mw: String?) -> Unit
) {
    val isCustom = session.kspSaltId == IonicKspCatalog.CUSTOM_SALT_ID
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Sparingly Soluble Salt (25 °C)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextDark
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, OutlineColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenPicker)
                    .testTag("ksp_salt_selector")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${salt.formula}  —  ${salt.name}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${salt.dissociationText}  ·  Ksp = ${IonicKspEngine.formatScientific(salt.ksp25C, 2)}  ·  Mw = ${IonicEngine.formatNumber(salt.molarMassGPerMol, 2)} g/mol",
                            style = MaterialTheme.typography.labelSmall,
                            color = ScienceTeal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose salt", tint = PrimaryPurple)
                }
            }

            if (isCustom) {
                HorizontalDivider(color = OutlineColor)
                OutlinedTextField(
                    value = session.safeKspCustomName(),
                    onValueChange = { onUpdateCustom(it, null, null, null, null, null, null) },
                    label = { Text("Formula / Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = session.safeKspCustomKsp(),
                        onValueChange = { onUpdateCustom(null, it, null, null, null, null, null) },
                        label = { Text("Ksp (e.g. 1.77e-10)") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = session.safeKspCustomMw(),
                        onValueChange = { onUpdateCustom(null, null, null, null, null, null, it) },
                        label = { Text("Mw (g/mol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = session.safeKspCustomA(),
                        onValueChange = { onUpdateCustom(null, null, it, null, null, null, null) },
                        label = { Text("a") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = session.safeKspCustomB(),
                        onValueChange = { onUpdateCustom(null, null, null, it, null, null, null) },
                        label = { Text("b") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = session.safeKspCustomZPlus(),
                        onValueChange = { onUpdateCustom(null, null, null, null, it, null, null) },
                        label = { Text("z+") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = session.safeKspCustomZMinus(),
                        onValueChange = { onUpdateCustom(null, null, null, null, null, it, null) },
                        label = { Text("z−") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun KspSolubilityInputsCard(
    session: IonicSession,
    salt: SparinglySolubleSalt,
    onSelectCommonType: (CommonIonType) -> Unit,
    onUpdateCommonConc: (String) -> Unit,
    onSelectCommonUnit: (ConcUnit) -> Unit,
    onUpdateBgI: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = session.safeKspBgIonicStrength(),
                onValueChange = onUpdateBgI,
                label = { Text("Background Diverse-Ion I_bg (M)") },
                supportingText = { Text("Enter 0 for pure water, or sync from Tab 1") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ksp_bg_i_input")
            )

            Text(
                text = "Optional Common Ion",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = TextDark
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CommonIonType.entries.forEach { t ->
                    val label = when (t) {
                        CommonIonType.NONE -> "None"
                        CommonIonType.CATION -> "Cation [${salt.cationSymbol}]"
                        CommonIonType.ANION -> "Anion [${salt.anionSymbol}]"
                    }
                    FilterChip(
                        selected = session.kspCommonTypeEnum() == t,
                        onClick = { onSelectCommonType(t) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ScienceTeal.copy(alpha = 0.14f),
                            selectedLabelColor = ScienceTeal
                        ),
                        modifier = Modifier.testTag("ksp_common_type_${t.name.lowercase()}")
                    )
                }
            }

            if (session.kspCommonTypeEnum() != CommonIonType.NONE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = session.safeKspCommonConc(),
                        onValueChange = onUpdateCommonConc,
                        label = { Text("Common Ion Conc.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ksp_common_conc_input")
                    )
                    ConcUnit.entries.forEach { u ->
                        FilterChip(
                            selected = session.kspCommonUnitEnum() == u,
                            onClick = { onSelectCommonUnit(u) },
                            label = { Text(u.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ScienceBlue.copy(alpha = 0.14f),
                                selectedLabelColor = ScienceBlue
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KspSolubilityHeroCard(result: KspSolubilityResult) {
    val pctSign = if (result.percentChangeFromIdeal >= 0.0) "+" else ""
    val pctColor = if (result.percentChangeFromIdeal >= 0.0) ScienceTeal else PrimaryPurple

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.25f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ksp_solubility_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            ScienceTeal.copy(alpha = 0.09f),
                            PrimaryPurple.copy(alpha = 0.09f)
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "IDEAL VS. ACTIVITY-CORRECTED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        ),
                        color = PrimaryPurple
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = pctColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "$pctSign${IonicEngine.formatNumber(result.percentChangeFromIdeal, 1)}% vs. ideal",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = pctColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, OutlineColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Ideal (γ = 1)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = IonicKspEngine.formatScientific(result.idealSolubilityM, 2),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextDark
                            )
                            Text(text = "mol/L", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = IonicKspEngine.formatSolubilityMgL(result.idealSolubilityMgL),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ScienceBlue
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                        border = BorderStroke(1.5.dp, ScienceTeal.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Real (Davies)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = ScienceTeal
                            )
                            Text(
                                text = IonicKspEngine.formatScientific(result.realSolubilityM, 2),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = TextDark
                            )
                            Text(text = "mol/L", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = IonicKspEngine.formatSolubilityMgL(result.realSolubilityMgL),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = ScienceTeal
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = result.effectLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextDark
                        )
                        Text(
                            text = "Total I = ${IonicEngine.formatIonicStrengthM(result.totalIonicStrengthM)} M  ·  " +
                                "γ+ = ${IonicEngine.formatNumber(result.gammaPlus, 3)}  ·  " +
                                "γ− = ${IonicEngine.formatNumber(result.gammaMinus, 3)}  ·  " +
                                "${result.iterations} iters",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (result.exceedsDaviesRange) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WarnBg,
                        border = BorderStroke(1.dp, WarnBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = WarnText, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Total I > 0.5 M — Davies approximation loses quantitative accuracy at high salt concentration.",
                                style = MaterialTheme.typography.labelSmall,
                                color = WarnText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KspSolubilityChartCard(result: KspSolubilityResult) {
    val textMeasurer = rememberTextMeasurer()
    val useMgL = result.realSolubilityMgL >= 1e-3 && result.idealSolubilityMgL >= 1e-3
    val unitLabel = if (useMgL) "mg/L" else "mol/L"
    val idealY = if (useMgL) result.idealSolubilityMgL else result.idealSolubilityM
    val ys = result.curvePoints.map { if (useMgL) it.realSolubilityMgL else it.realSolubilityM }
    val maxY = maxOf(idealY, ys.maxOrNull() ?: 0.0, 1e-30) * 1.15
    val xMax = 0.5

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Solubility vs. Ionic Strength (I_bg)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextDark
            )
            Text(
                text = "Solid teal: activity-corrected s_real ($unitLabel) · Dashed gray: ideal s_ideal",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            val axisStyle = TextStyle(color = Color(0xFF64748B), fontSize = 10.sp)
            val subStyle = TextStyle(color = Color(0xFF94A3B8), fontSize = 9.sp)
            val gridColor = OutlineColor

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            ) {
                val leftPad = 52.dp.toPx()
                val rightPad = 14.dp.toPx()
                val topPad = 12.dp.toPx()
                val bottomPad = 32.dp.toPx()
                val plotW = size.width - leftPad - rightPad
                val plotH = size.height - topPad - bottomPad

                fun toX(iVal: Double): Float = leftPad + (iVal / xMax).coerceIn(0.0, 1.0).toFloat() * plotW
                fun toY(yVal: Double): Float = topPad + (1.0 - (yVal / maxY).coerceIn(0.0, 1.0)).toFloat() * plotH

                listOf(0.0, 0.25, 0.5, 0.75, 1.0).forEach { frac ->
                    val yVal = maxY * frac
                    val py = toY(yVal)
                    drawLine(
                        color = gridColor,
                        start = Offset(leftPad, py),
                        end = Offset(leftPad + plotW, py),
                        strokeWidth = if (frac == 0.0) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                    val label = if (useMgL) {
                        if (yVal >= 10) String.format(Locale.US, "%.0f", yVal)
                        else if (yVal >= 0.1) String.format(Locale.US, "%.2f", yVal)
                        else String.format(Locale.US, "%.1e", yVal)
                    } else String.format(Locale.US, "%.1e", yVal)
                    val t = textMeasurer.measure(label, axisStyle)
                    drawText(t, topLeft = Offset(leftPad - t.size.width - 5.dp.toPx(), py - t.size.height / 2f))
                }

                listOf(0.0, 0.1, 0.2, 0.3, 0.4, 0.5).forEach { iTick ->
                    val px = toX(iTick)
                    drawLine(
                        color = gridColor,
                        start = Offset(px, topPad),
                        end = Offset(px, topPad + plotH),
                        strokeWidth = if (iTick == 0.0) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                    val t = textMeasurer.measure(IonicEngine.formatNumber(iTick, 1), axisStyle)
                    drawText(t, topLeft = Offset(px - t.size.width / 2f, topPad + plotH + 4.dp.toPx()))
                }
                val xTitle = textMeasurer.measure("Background Ionic Strength I_bg (M)", subStyle)
                drawText(xTitle, topLeft = Offset(leftPad + (plotW - xTitle.size.width) / 2f, topPad + plotH + 18.dp.toPx()))

                // Flat dashed ideal line
                val idealPy = toY(idealY)
                drawLine(
                    color = Color(0xFF64748B),
                    start = Offset(leftPad, idealPy),
                    end = Offset(leftPad + plotW, idealPy),
                    strokeWidth = 1.8.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )

                // Real solubility curve
                val path = Path()
                result.curvePoints.forEachIndexed { idx, pt ->
                    val px = toX(pt.iBgM)
                    val py = toY(if (useMgL) pt.realSolubilityMgL else pt.realSolubilityM)
                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(
                    path = path,
                    color = ScienceTeal,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Current I_bg marker
                val markX = toX(result.backgroundIonicStrengthM.coerceIn(0.0, xMax))
                val markY = toY(if (useMgL) result.realSolubilityMgL else result.realSolubilityM)
                drawLine(
                    color = PrimaryPurple,
                    start = Offset(markX, topPad),
                    end = Offset(markX, topPad + plotH),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f))
                )
                drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(markX, markY))
                drawCircle(PrimaryPurple, radius = 4.2.dp.toPx(), center = Offset(markX, markY))
            }
        }
    }
}

@Composable
private fun KspPrecipitationInputsCard(
    session: IonicSession,
    salt: SparinglySolubleSalt,
    onUpdateCation: (String) -> Unit,
    onSelectCationUnit: (ConcUnit) -> Unit,
    onUpdateAnion: (String) -> Unit,
    onSelectAnionUnit: (ConcUnit) -> Unit,
    onUpdateBgI: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Mixed Solution Ion Concentrations",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextDark
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = session.safeKspPrecipCation(),
                    onValueChange = onUpdateCation,
                    label = { Text("[${salt.cationSymbol}]") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ksp_precip_cation_input")
                )
                ConcUnit.entries.forEach { u ->
                    FilterChip(
                        selected = session.kspPrecipCationUnitEnum() == u,
                        onClick = { onSelectCationUnit(u) },
                        label = { Text(u.label) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = session.safeKspPrecipAnion(),
                    onValueChange = onUpdateAnion,
                    label = { Text("[${salt.anionSymbol}]") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ksp_precip_anion_input")
                )
                ConcUnit.entries.forEach { u ->
                    FilterChip(
                        selected = session.kspPrecipAnionUnitEnum() == u,
                        onClick = { onSelectAnionUnit(u) },
                        label = { Text(u.label) }
                    )
                }
            }

            OutlinedTextField(
                value = session.safeKspBgIonicStrength(),
                onValueChange = onUpdateBgI,
                label = { Text("Background Ionic Strength I_bg (M)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun KspPrecipitationResultCard(result: KspPrecipitationResult) {
    val (bg, border, fg, icon) = when (result.status) {
        SaturationStatus.SUPERSATURATED -> Quad(PrecipRedBg, PrecipRedBorder, PrecipRedText, Icons.Default.WarningAmber)
        SaturationStatus.EQUILIBRIUM -> Quad(PrimaryPurple.copy(alpha = 0.1f), PrimaryPurple, PrimaryPurple, Icons.Default.Sync)
        SaturationStatus.UNDERSATURATED -> Quad(SafeGreenBg, SafeGreenBorder, SafeGreenText, Icons.Default.CheckCircle)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, OutlineColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ksp_precip_result_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = bg,
                border = BorderStroke(1.5.dp, border),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ksp_precip_status_banner")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = result.status.headline,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = fg
                        )
                        Text(
                            text = result.status.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = fg.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox("Raw Qsp", IonicKspEngine.formatScientific(result.qsp, 2), TextDark, Modifier.weight(1f))
                MetricBox("Activity IAP", IonicKspEngine.formatScientific(result.iap, 2), ScienceTeal, Modifier.weight(1f))
                MetricBox(
                    "SI = log₁₀(IAP/Ksp)",
                    if (result.saturationIndex.isFinite()) IonicEngine.formatNumber(result.saturationIndex, 2) else "—",
                    fg,
                    Modifier.weight(1f)
                )
            }

            Text(
                text = "Ksp = ${IonicKspEngine.formatScientific(result.salt.ksp25C, 2)} · " +
                    "Total I = ${IonicEngine.formatIonicStrengthM(result.totalIonicStrengthM)} M · " +
                    "γ+ = ${IonicEngine.formatNumber(result.gammaPlus, 3)} · γ− = ${IonicEngine.formatNumber(result.gammaMinus, 3)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, OutlineColor),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace), color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun KspSaltPickerDialog(
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) IonicKspCatalog.salts
        else IonicKspCatalog.salts.filter {
            it.formula.lowercase().contains(q) || it.name.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Select Sparingly Soluble Salt",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextDark
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search formula or name...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selectedId == IonicKspCatalog.CUSTOM_SALT_ID) PrimaryPurple.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selectedId == IonicKspCatalog.CUSTOM_SALT_ID) PrimaryPurple else OutlineColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(IonicKspCatalog.CUSTOM_SALT_ID) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Custom Salt (enter Ksp, a, b, z+, z−, Mw)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = PrimaryPurple)
                            }
                        }
                    }
                    items(filtered, key = { it.id }) { salt ->
                        val active = salt.id == selectedId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) ScienceTeal.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (active) ScienceTeal else OutlineColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(salt.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${salt.formula} — ${salt.name}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = TextDark)
                                    Text(
                                        "${salt.dissociationText} · Ksp = ${IonicKspEngine.formatScientific(salt.ksp25C, 2)} · Mw ${IonicEngine.formatNumber(salt.molarMassGPerMol, 1)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (active) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ScienceTeal, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
