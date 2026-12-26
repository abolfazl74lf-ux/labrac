package com.example.ui.calculators.adsorption

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

private val ReleaseGoodGreen = Color(0xFF2E7D32)
private val ReleaseWarnAmber = Color(0xFFE65100)
private val ReleasePoorRed = Color(0xFFC62828)

@Composable
fun DrugLoadingReleaseTab(
    state: AdsorptionReleaseUiState,
    viewModel: AdsorptionReleaseViewModel,
    onOpenInLabSheet: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportText: () -> Unit,
    onCopyText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dr = state.drugRelease

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Inline notice / error banners
        if (state.noticeMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.noticeMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.clearNotices() }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notice",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        if (state.errorMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Shared Reusable Input Mode & Calibration Module
        item {
            CalibrationInputCard(
                calibration = state.calibration,
                isExpanded = state.isCalibrationCardExpanded,
                savedCurves = state.savedCurves,
                onToggleExpanded = { viewModel.toggleCalibrationCardExpanded() },
                onModeChanged = { viewModel.setInputMode(it) },
                onRefreshSavedCurves = { viewModel.refreshSavedCurves() },
                onSelectSavedCurve = { viewModel.applySavedCurve(it) },
                onClearCurveBadge = { viewModel.clearLoadedCurveBadge() },
                onSlopeChange = { viewModel.setCalibrationSlope(it) },
                onInterceptChange = { viewModel.setCalibrationIntercept(it) },
                onDefaultDfChange = { viewModel.setDefaultDilutionFactor(it) }
            )
        }

        // Card A: Drug Encapsulation Efficiency (EE%) & Loading Capacity (DL%)
        item {
            DrugLoadingCard(
                state = dr,
                calibration = state.calibration,
                concUnit = state.concUnit,
                viewModel = viewModel
            )
        }

        // Card B: Cumulative Drug Release Profile (with sampling volume replacement correction)
        item {
            ReleaseProfileEntryCard(
                state = dr,
                calibration = state.calibration,
                concUnit = state.concUnit,
                viewModel = viewModel
            )
        }

        // Chart & 4-Model Kinetics Comparison + Mechanism Classifier
        item {
            ReleaseResultsAndModelsSection(
                state = dr,
                onSelectChartView = { viewModel.setReleaseChartView(it) },
                onSelectGeometry = { viewModel.setReleaseGeometry(it) },
                onLoadExample = { viewModel.loadExampleReleaseProfile() },
                onOpenInLabSheet = onOpenInLabSheet,
                onExportXlsx = onExportXlsx,
                onExportText = onExportText,
                onCopyText = onCopyText
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

/**
 * Dedicated tab-free workspace for a DRUG_LOADING profile.
 */
@Composable
fun DrugLoadingWorkspace(
    state: AdsorptionReleaseUiState,
    viewModel: AdsorptionReleaseViewModel,
    onCreateReleaseProfileFromM0: () -> Unit,
    onOpenInLabSheet: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportText: () -> Unit,
    onCopyText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dr = state.drugRelease
    val hasValidLoadedMass = (dr.loadingResult.mLoadedMg ?: 0.0) > 0.0

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.noticeMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.noticeMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.clearNotices() }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notice",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        if (state.errorMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            CalibrationInputCard(
                calibration = state.calibration,
                isExpanded = state.isCalibrationCardExpanded,
                savedCurves = state.savedCurves,
                onToggleExpanded = { viewModel.toggleCalibrationCardExpanded() },
                onModeChanged = { viewModel.setInputMode(it) },
                onRefreshSavedCurves = { viewModel.refreshSavedCurves() },
                onSelectSavedCurve = { viewModel.applySavedCurve(it) },
                onClearCurveBadge = { viewModel.clearLoadedCurveBadge() },
                onSlopeChange = { viewModel.setCalibrationSlope(it) },
                onInterceptChange = { viewModel.setCalibrationIntercept(it) },
                onDefaultDfChange = { viewModel.setDefaultDilutionFactor(it) }
            )
        }

        item {
            DrugLoadingCard(
                state = dr,
                calibration = state.calibration,
                concUnit = state.concUnit,
                viewModel = viewModel,
                standaloneMode = true,
                onPrimaryHandoffClick = onCreateReleaseProfileFromM0
            )
        }

        item {
            ExportAndHandoffBar(
                enabled = hasValidLoadedMass || dr.loadingResult.eePercent != null,
                onOpenInLabSheet = onOpenInLabSheet,
                onExportXlsx = onExportXlsx,
                onExportText = onExportText,
                onCopyText = onCopyText,
                tagPrefix = "drug_loading"
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

/**
 * Dedicated tab-free workspace for a DRUG_RELEASE profile.
 */
@Composable
fun DrugReleaseWorkspace(
    state: AdsorptionReleaseUiState,
    viewModel: AdsorptionReleaseViewModel,
    onOpenInLabSheet: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportText: () -> Unit,
    onCopyText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dr = state.drugRelease
    val savedDrugLoadingProfiles = remember(state.profiles) {
        state.profiles.filter {
            it.type == ExperimentProfileType.DRUG_LOADING && (it.cachedLoadedDrugMg ?: 0.0) > 0.0
        }
    }
    var showImportM0Dialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (state.noticeMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.noticeMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.clearNotices() }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notice",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        if (state.errorMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            CalibrationInputCard(
                calibration = state.calibration,
                isExpanded = state.isCalibrationCardExpanded,
                savedCurves = state.savedCurves,
                onToggleExpanded = { viewModel.toggleCalibrationCardExpanded() },
                onModeChanged = { viewModel.setInputMode(it) },
                onRefreshSavedCurves = { viewModel.refreshSavedCurves() },
                onSelectSavedCurve = { viewModel.applySavedCurve(it) },
                onClearCurveBadge = { viewModel.clearLoadedCurveBadge() },
                onSlopeChange = { viewModel.setCalibrationSlope(it) },
                onInterceptChange = { viewModel.setCalibrationIntercept(it) },
                onDefaultDfChange = { viewModel.setDefaultDilutionFactor(it) }
            )
        }

        item {
            ReleaseProfileEntryCard(
                state = dr,
                calibration = state.calibration,
                concUnit = state.concUnit,
                viewModel = viewModel,
                hasSavedLoadingProfiles = savedDrugLoadingProfiles.isNotEmpty(),
                onRequestImportM0 = { showImportM0Dialog = true }
            )
        }

        item {
            ReleaseResultsAndModelsSection(
                state = dr,
                onSelectChartView = { viewModel.setReleaseChartView(it) },
                onSelectGeometry = { viewModel.setReleaseGeometry(it) },
                onLoadExample = { viewModel.loadExampleReleaseProfile() },
                onOpenInLabSheet = onOpenInLabSheet,
                onExportXlsx = onExportXlsx,
                onExportText = onExportText,
                onCopyText = onCopyText
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showImportM0Dialog) {
        AlertDialog(
            onDismissRequest = { showImportM0Dialog = false },
            title = {
                Text(
                    text = "Import M₀ from Drug Loading",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Select a saved Drug Loading profile to copy its loaded drug mass into M₀.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    savedDrugLoadingProfiles.forEach { profile ->
                        val loadedDisplay = profile.cachedLoadedDrugMg?.let {
                            dr.drugMassUnit.fromMg(it)
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BackgroundLight,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.importM0FromSavedDrugLoading(profile.id)
                                    showImportM0Dialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Medication,
                                    contentDescription = null,
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "M₀ = ${loadedDisplay?.let { AdsorptionMathEngine.formatValue(it, 3) } ?: "—"} ${dr.drugMassUnit.symbol} · ${profile.summaryPill}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showImportM0Dialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun DrugLoadingCard(
    state: DrugReleaseUiState,
    calibration: CalibrationConfig,
    concUnit: ConcUnit,
    viewModel: AdsorptionReleaseViewModel,
    standaloneMode: Boolean = false,
    onPrimaryHandoffClick: (() -> Unit)? = null
) {
    val result = state.loadingResult
    val absMode = calibration.isAbsorbanceMode
    val unitSym = state.drugMassUnit.symbol

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_drug_loading_ee_dl"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header (collapsible when combined, static open header in standalone workspace)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!standaloneMode) Modifier.clickable { viewModel.toggleLoadingCardExpanded() }
                        else Modifier
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("header_ee_dl_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Medication,
                    contentDescription = null,
                    tint = PrimaryPurple,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Drug Loading & Encapsulation (EE% / DL%)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val summary = if (result.eePercent != null) {
                        "EE ${AdsorptionMathEngine.formatValue(result.eePercent, 1)}% · DL ${AdsorptionMathEngine.formatValue(result.dlPercent, 2)}%"
                    } else {
                        "Compute encapsulated drug mass, EE% & DL%"
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!standaloneMode) {
                    Icon(
                        imageVector = if (state.isLoadingCardExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (state.isLoadingCardExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(
                visible = standaloneMode || state.isLoadingCardExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Helper row: Drug Unit toggle + Example / Clear
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.width(116.dp)) {
                            DrugMassUnit.entries.forEachIndexed { idx, unit ->
                                SegmentedButton(
                                    selected = state.drugMassUnit == unit,
                                    onClick = { viewModel.setDrugMassUnit(unit) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, DrugMassUnit.entries.size),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                        activeContentColor = PrimaryPurple,
                                        activeBorderColor = PrimaryPurple
                                    )
                                ) {
                                    Text(unit.symbol, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = { viewModel.loadExampleDrugLoading() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("btn_ee_example")
                        ) {
                            Text("Example", fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                        TextButton(
                            onClick = { viewModel.clearDrugLoading() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("btn_ee_clear")
                        ) {
                            Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                        }
                    }

                    // Initial Drug Added & Carrier Mass (mg)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = state.initialDrugInput,
                            onValueChange = { viewModel.setInitialDrugInput(it) },
                            label = { Text("Initial Drug ($unitSym)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_ee_initial_drug")
                        )
                        OutlinedTextField(
                            value = state.carrierMassMgInput,
                            onValueChange = { viewModel.setCarrierMassMgInput(it) },
                            label = { Text("Carrier Mass (mg)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_ee_carrier_mass")
                        )
                    }

                    // Free / Unencapsulated Drug Mode toggle
                    Text(
                        text = "Free / Unencapsulated Drug Input",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        FreeDrugMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = state.freeDrugMode == mode,
                                onClick = { viewModel.setFreeDrugMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, FreeDrugMode.entries.size),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    activeContentColor = PrimaryPurple,
                                    activeBorderColor = PrimaryPurple
                                )
                            ) {
                                Text(mode.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (state.freeDrugMode == FreeDrugMode.DIRECT_MASS) {
                        OutlinedTextField(
                            value = state.freeDrugDirectInput,
                            onValueChange = { viewModel.setFreeDrugDirectInput(it) },
                            label = { Text("Free Drug Mass ($unitSym)", maxLines = 1) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_ee_free_direct")
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = state.supVolumeMlInput,
                                onValueChange = { viewModel.setSupVolumeMlInput(it) },
                                label = { Text("V_sup (mL)", maxLines = 1) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .testTag("input_ee_vsup")
                            )
                            OutlinedTextField(
                                value = state.supMeasuredInput,
                                onValueChange = { viewModel.setSupMeasuredInput(it) },
                                label = { Text(if (absMode) "A_sup" else "C_sup (${concUnit.symbol})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .testTag("input_ee_sup_measured")
                            )
                            if (absMode) {
                                OutlinedTextField(
                                    value = state.supDfOverrideInput,
                                    onValueChange = { viewModel.setSupDfOverrideInput(it) },
                                    label = { Text("DF", maxLines = 1) },
                                    placeholder = { Text(calibration.defaultDfInput) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(0.65f)
                                )
                            }
                        }
                        if (result.mFreeMg != null) {
                            val freeDisplay = state.drugMassUnit.fromMg(result.mFreeMg)
                            val concPart = if (absMode && result.resolvedSupConcMgPerL != null) {
                                "C_sup = ${AdsorptionMathEngine.formatValue(result.resolvedSupConcMgPerL, 2)} ${concUnit.symbol}  ·  "
                            } else ""
                            Text(
                                text = "${concPart}m_free = ${AdsorptionMathEngine.formatValue(freeDisplay, 3)} $unitSym",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = PrimaryPurple
                            )
                        }
                    }

                    // DL% Denominator toggle
                    Text(
                        text = "DL% Denominator Convention",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        DlDenominatorMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = state.dlDenominatorMode == mode,
                                onClick = { viewModel.setDlDenominatorMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, DlDenominatorMode.entries.size),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                    activeContentColor = PrimaryPurple,
                                    activeBorderColor = PrimaryPurple
                                )
                            ) {
                                Text(mode.shortLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    // Live KPI Pills
                    val loadedDisplay = result.mLoadedMg?.let { state.drugMassUnit.fromMg(it) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReleaseKpiTile(
                            label = "Loaded Drug",
                            value = loadedDisplay?.let { AdsorptionMathEngine.formatValue(it, 2) } ?: "—",
                            sublabel = unitSym,
                            accent = PrimaryPurple,
                            modifier = Modifier.weight(1f)
                        )
                        ReleaseKpiTile(
                            label = "EE%",
                            value = result.eePercent?.let { "${AdsorptionMathEngine.formatValue(it, 1)}%" } ?: "—",
                            sublabel = "efficiency",
                            accent = ReleaseGoodGreen,
                            modifier = Modifier.weight(1f)
                        )
                        ReleaseKpiTile(
                            label = "DL%",
                            value = result.dlPercent?.let { "${AdsorptionMathEngine.formatValue(it, 2)}%" } ?: "—",
                            sublabel = "loading",
                            accent = ReleaseWarnAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 1-tap button to either create a linked Drug Release profile or copy M0
                    FilledTonalButton(
                        onClick = {
                            if (standaloneMode && onPrimaryHandoffClick != null) {
                                onPrimaryHandoffClick()
                            } else {
                                viewModel.useLoadedDrugInReleaseProfile()
                            }
                        },
                        enabled = (result.mLoadedMg ?: 0.0) > 0.0,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = PrimaryPurple.copy(alpha = 0.14f),
                            contentColor = PrimaryPurple
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_use_loaded_drug_m0")
                    ) {
                        Text(
                            text = if (standaloneMode) {
                                "Create Drug Release Profile from this M₀"
                            } else {
                                "Use Loaded Drug in Release Profile"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = if (standaloneMode) Icons.AutoMirrored.Filled.ArrowForward else Icons.Default.ArrowDownward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseProfileEntryCard(
    state: DrugReleaseUiState,
    calibration: CalibrationConfig,
    concUnit: ConcUnit,
    viewModel: AdsorptionReleaseViewModel,
    hasSavedLoadingProfiles: Boolean = false,
    onRequestImportM0: (() -> Unit)? = null
) {
    val absMode = calibration.isAbsorbanceMode
    val unitSym = state.drugMassUnit.symbol
    var editingReleaseRow by remember { mutableStateOf<ReleaseRowInput?>(null) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_release_profile"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with Example & Clear
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = null,
                    tint = PrimaryPurple,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Cumulative Release Profile",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryPurple,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { viewModel.loadExampleReleaseProfile() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("btn_release_example")
                ) {
                    Text("Example", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = { viewModel.clearReleaseProfile() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("btn_release_clear")
                ) {
                    Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                }
            }

            // Release Setup: M0, V_total, V_sample
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = state.releaseM0Input,
                    onValueChange = { viewModel.setReleaseM0Input(it) },
                    label = { Text("M₀ ($unitSym)", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_release_m0")
                )
                OutlinedTextField(
                    value = state.releaseVTotalMlInput,
                    onValueChange = { viewModel.setReleaseVTotalInput(it) },
                    label = { Text("V_total (mL)", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_release_vtotal")
                )
                OutlinedTextField(
                    value = state.releaseVSampleMlInput,
                    onValueChange = { viewModel.setReleaseVSampleInput(it) },
                    label = { Text("V_sample", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("input_release_vsample")
                )
            }

            if (hasSavedLoadingProfiles && onRequestImportM0 != null) {
                AssistChip(
                    onClick = onRequestImportM0,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = PrimaryPurple,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = "Import M₀ from Saved Drug Loading",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        labelColor = PrimaryPurple
                    ),
                    border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("chip_import_m0_from_loading")
                )
            }

            // Compact time unit row using sleek inline dropdown badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Time Unit (sampling-volume corrected)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                InlineUnitDropdownBadge(
                    label = state.releaseTimeUnit.symbol,
                    options = TimeUnit.entries,
                    optionLabel = { it.symbol },
                    onSelect = { viewModel.setReleaseTimeUnit(it) },
                    testTag = "unit_release_time_dropdown"
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Quick-add row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.newReleaseTime,
                    onValueChange = { viewModel.setNewReleaseTime(it) },
                    label = { Text("t (${state.releaseTimeUnit.symbol})", maxLines = 1) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("input_new_release_time")
                )
                OutlinedTextField(
                    value = state.newReleaseMeasured,
                    onValueChange = { viewModel.setNewReleaseMeasured(it) },
                    label = { Text(if (absMode) "Aₜ" else "Cₜ (${concUnit.symbol})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("input_new_release_measured")
                )
                if (absMode) {
                    OutlinedTextField(
                        value = state.newReleaseDf,
                        onValueChange = { viewModel.setNewReleaseDf(it) },
                        label = { Text("DF", maxLines = 1) },
                        placeholder = { Text(calibration.defaultDfInput) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.65f)
                    )
                }
                FilledIconButton(
                    onClick = { viewModel.addReleaseRowFromInputs() },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = PrimaryPurple,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("btn_add_release_row")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add release point")
                }
            }

            // Slim Calibration-Curve-style release rows (no repeated empty DF boxes!)
            if (state.computedReleaseRows.isEmpty()) {
                Text(
                    text = "No release points yet. Add rows above or tap Example.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.computedReleaseRows.forEachIndexed { idx, row ->
                        val inputRow = state.releaseRows.find { it.id == row.id }
                        val rawPart = if (absMode) {
                            "Aₜ = ${AdsorptionMathEngine.formatValue(row.measuredValue, 3)}"
                        } else {
                            "Cₜ = ${AdsorptionMathEngine.formatValue(row.concMgPerL, 2)}"
                        }
                        SlimDataPointRow(
                            index = idx + 1,
                            primaryLine = "t = ${AdsorptionMathEngine.formatValue(row.time, 2)} ${state.releaseTimeUnit.symbol}  •  $rawPart",
                            metricOne = "Qₜ = ${AdsorptionMathEngine.formatValue(row.cumulativeMassDisplay, 3)} $unitSym",
                            metricTwo = "F = ${row.releasePercent?.let { "${AdsorptionMathEngine.formatValue(it, 1)}%" } ?: "—"}",
                            dfUsed = row.dfUsed,
                            onEdit = { editingReleaseRow = inputRow },
                            onDelete = { viewModel.deleteReleaseRow(row.id) },
                            warningNote = if (row.exceeds100) "Exceeds 100% — verify M₀ or DF" else null,
                            isWarning = row.exceeds100
                        )
                    }
                }
            }
        }
    }

    editingReleaseRow?.let { row ->
        QuickEditRowDialog(
            title = "Edit Release Point",
            firstLabel = "Time (${state.releaseTimeUnit.symbol})",
            firstInitial = row.timeInput,
            secondLabel = if (absMode) "Absorbance (Aₜ)" else "Conc. (Cₜ)",
            secondInitial = row.measuredInput,
            dfInitial = row.dfOverrideInput,
            defaultDfPlaceholder = calibration.defaultDfInput,
            onDismiss = { editingReleaseRow = null },
            onSave = { t, m, df ->
                viewModel.updateReleaseRow(row.id, t, m, df)
                editingReleaseRow = null
            }
        )
    }
}

@Composable
private fun ReleaseResultsAndModelsSection(
    state: DrugReleaseUiState,
    onSelectChartView: (ReleaseChartView) -> Unit,
    onSelectGeometry: (ReleaseGeometry) -> Unit,
    onLoadExample: () -> Unit,
    onOpenInLabSheet: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportText: () -> Unit,
    onCopyText: () -> Unit
) {
    val fit = state.releaseFit
    val maxRelease = state.computedReleaseRows.mapNotNull { it.releasePercent }.maxOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Chart & KPI Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_release_results"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoGraph,
                        contentDescription = null,
                        tint = PrimaryPurple,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Release Kinetics & Curve",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple,
                        modifier = Modifier.weight(1f)
                    )
                    fit.bestModel?.let { winner ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ReleaseGoodGreen.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = ReleaseGoodGreen, modifier = Modifier.size(14.dp))
                                Text(winner.shortName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ReleaseGoodGreen, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                // KPI Summary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReleaseKpiTile(
                        label = "Max Release",
                        value = maxRelease?.let { "${AdsorptionMathEngine.formatValue(it, 1)}%" } ?: "—",
                        accent = if (state.anyRowExceeds100) ReleaseWarnAmber else PrimaryPurple,
                        modifier = Modifier.weight(1f)
                    )
                    ReleaseKpiTile(
                        label = "Peppas n",
                        value = fit.korsmeyerPeppas?.let { AdsorptionMathEngine.formatValue(it.n, 3) } ?: "—",
                        sublabel = state.releaseGeometry.label,
                        accent = ReleaseWarnAmber,
                        modifier = Modifier.weight(1f)
                    )
                    ReleaseKpiTile(
                        label = "Best R²",
                        value = AdsorptionMathEngine.formatR2(fit.bestR2),
                        sublabel = fit.bestModel?.shortName ?: "Need 3+ pts",
                        accent = when {
                            fit.bestR2 == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            fit.bestR2!! >= 0.99 -> ReleaseGoodGreen
                            fit.bestR2!! >= 0.95 -> ReleaseWarnAmber
                            else -> ReleasePoorRed
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Chart View Chips (smooth horizontal scroll with comfortable end padding)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReleaseChartView.entries.forEach { view ->
                        FilterChip(
                            selected = state.releaseChartView == view,
                            onClick = { onSelectChartView(view) },
                            label = { Text(view.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                selectedLabelColor = PrimaryPurple
                            )
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                DrugReleaseChartCanvas(
                    rows = state.computedReleaseRows,
                    fit = fit,
                    chartView = state.releaseChartView,
                    timeUnit = state.releaseTimeUnit
                )

                // Geometry selector for Ritger–Peppas mechanism thresholds
                Text(
                    text = "Carrier Geometry (Ritger–Peppas n thresholds)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ReleaseGeometry.entries.forEachIndexed { idx, geo ->
                        SegmentedButton(
                            selected = state.releaseGeometry == geo,
                            onClick = { onSelectGeometry(geo) },
                            shape = SegmentedButtonDefaults.itemShape(idx, ReleaseGeometry.entries.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = PrimaryPurple.copy(alpha = 0.14f),
                                activeContentColor = PrimaryPurple,
                                activeBorderColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("geo_${geo.name.lowercase()}")
                        ) {
                            Text(geo.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (!fit.hasAnyFit) {
                    TextButton(onClick = onLoadExample, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Load Example 8-Point Sustained Release")
                    }
                }
            }
        }

        // Export & Lab Calc Sheet Handoff Action Bar
        ExportAndHandoffBar(
            enabled = state.computedReleaseRows.isNotEmpty(),
            onOpenInLabSheet = onOpenInLabSheet,
            onExportXlsx = onExportXlsx,
            onExportText = onExportText,
            onCopyText = onCopyText,
            tagPrefix = "tab2"
        )

        // 4 Model Comparison Cards
        if (fit.hasAnyFit) {
            Text(
                text = "Release Model Comparison",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            fit.zeroOrder?.let { zo ->
                ReleaseModelCard(
                    title = ReleaseModelType.ZERO_ORDER.title,
                    equation = "F(t) = k₀·t + b",
                    rSquared = zo.rSquared,
                    isWinner = fit.bestModel == ReleaseModelType.ZERO_ORDER,
                    params = listOf(
                        "k₀" to "${AdsorptionMathEngine.formatValue(zo.k0, 4)} %/${state.releaseTimeUnit.symbol}",
                        "Intercept (b)" to "${AdsorptionMathEngine.formatValue(zo.intercept, 2)}%",
                        "Points (n)" to "${zo.validCount}"
                    )
                )
            }

            fit.firstOrder?.let { fo ->
                ReleaseModelCard(
                    title = ReleaseModelType.FIRST_ORDER.title,
                    equation = "ln(100 − F) = ln(100) − k₁·t",
                    rSquared = fo.rSquared,
                    isWinner = fit.bestModel == ReleaseModelType.FIRST_ORDER,
                    params = listOf(
                        "k₁" to "${AdsorptionMathEngine.formatValue(fo.k1, 4)} ${state.releaseTimeUnit.symbol}⁻¹",
                        "Points (0 < F < 99.5%)" to "${fo.validCount}"
                    )
                )
            }

            fit.higuchi?.let { hg ->
                ReleaseModelCard(
                    title = ReleaseModelType.HIGUCHI.title,
                    equation = "F(t) = k_H·√t + b",
                    rSquared = hg.rSquared,
                    isWinner = fit.bestModel == ReleaseModelType.HIGUCHI,
                    params = listOf(
                        "k_H" to "${AdsorptionMathEngine.formatValue(hg.kH, 4)} %/${state.releaseTimeUnit.symbol}^½",
                        "Intercept (b)" to "${AdsorptionMathEngine.formatValue(hg.intercept, 2)}%",
                        "Points (n)" to "${hg.validCount}"
                    )
                )
            }

            fit.korsmeyerPeppas?.let { kp ->
                ReleaseModelCard(
                    title = ReleaseModelType.KORSMEYER_PEPPAS.title,
                    equation = "ln(F/100) = ln(k_KP) + n·ln(t)",
                    rSquared = kp.rSquared,
                    isWinner = fit.bestModel == ReleaseModelType.KORSMEYER_PEPPAS,
                    params = listOf(
                        "Exponent n" to AdsorptionMathEngine.formatValue(kp.n, 4),
                        "k_KP" to AdsorptionMathEngine.formatValue(kp.kKp, 4),
                        "Points (n)" to "${kp.validCount} (${if (kp.usedFallbackBeyond60) "< 100%" else "≤ 60%"})"
                    ),
                    mechanismBadge = kp.mechanismLabel,
                    captionNote = if (kp.usedFallbackBeyond60) {
                        "Note: Fitted beyond standard 60% limit due to <3 early points"
                    } else null
                )
            }
        }
    }
}

@Composable
private fun ReleaseKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    sublabel: String? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = BackgroundLight
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sublabel != null) {
                Text(sublabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ReleaseModelCard(
    title: String,
    equation: String,
    rSquared: Double,
    isWinner: Boolean,
    params: List<Pair<String, String>>,
    mechanismBadge: String? = null,
    captionNote: String? = null
) {
    val r2Color = when {
        rSquared >= 0.99 -> ReleaseGoodGreen
        rSquared >= 0.95 -> ReleaseWarnAmber
        else -> ReleasePoorRed
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (isWinner) ReleaseGoodGreen.copy(alpha = 0.07f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isWinner) 1.5.dp else 1.dp,
            color = if (isWinner) ReleaseGoodGreen else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Clean top status row: Best Fit badge + R² pill (never squeezes model title)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isWinner) {
                    Surface(shape = RoundedCornerShape(6.dp), color = ReleaseGoodGreen.copy(alpha = 0.16f)) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Best fit", tint = ReleaseGoodGreen, modifier = Modifier.size(13.dp))
                            Text("Best Fit", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ReleaseGoodGreen)
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Surface(shape = RoundedCornerShape(8.dp), color = r2Color.copy(alpha = 0.12f)) {
                    Text(
                        text = "R² ${AdsorptionMathEngine.formatR2(rSquared)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.ExtraBold,
                        color = r2Color,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Full model title allowed to wrap cleanly up to 2 lines (no truncation!)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isWinner) ReleaseGoodGreen else TextDark,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = equation,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = PrimaryPurple,
                    fontSize = 11.sp
                )
            }

            if (mechanismBadge != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PrimaryPurple.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Mechanism: $mechanismBadge",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            HorizontalDivider(color = if (isWinner) ReleaseGoodGreen.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            params.forEach { (k, v) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(v, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), fontWeight = FontWeight.SemiBold, color = TextDark)
                }
            }

            if (captionNote != null) {
                Text(
                    text = captionNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = ReleaseWarnAmber,
                    fontSize = 11.sp
                )
            }
        }
    }
}
