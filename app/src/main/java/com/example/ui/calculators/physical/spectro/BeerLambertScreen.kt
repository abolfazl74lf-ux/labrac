package com.example.ui.calculators.physical.spectro

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeOutputOption
import com.example.ui.calculators.labtape.returnTapeImportResult
import com.example.ui.calculators.physical.kinetics.ResultItemRow
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.Bento1
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BeerLambertScreen(
    viewModel: BeerLambertViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((String, String) -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showSavePresetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        viewModel.loadCustomPresetsIfNeeded(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Beer-Lambert & Spectrophotometry",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Absorbance, %T, Blank Correction & Calibration",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (importMode) {
                        SmartLabTapeTopBarBadge(modifier = Modifier.padding(end = 2.dp))
                    }
                    IconButton(
                        onClick = {
                            val report = viewModel.buildLabSummaryReport()
                            copyToClipboard(context, report, "Beer-Lambert Report")
                            scope.launch { snackbarHostState.showSnackbar("Lab summary copied") }
                        },
                        modifier = Modifier.testTag("beer_lambert_copy_report_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy lab report")
                    }
                    IconButton(
                        onClick = { shareLabReport(context, viewModel.buildLabSummaryReport()) },
                        modifier = Modifier.testTag("beer_lambert_share_report_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share lab report")
                    }
                    IconButton(onClick = {
                        viewModel.resetInputs()
                        scope.launch { snackbarHostState.showSnackbar("Values reset to default") }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset")
                    }
                }
            )
        },
        bottomBar = {
            if (importMode) {
                val options = remember(state) {
                    val solved = state.solvedValue
                    if (solved == null || !solved.isFinite()) emptyList()
                    else when (state.solveTarget) {
                        BeerLambertSolveTarget.ABSORBANCE -> buildList {
                            state.correctedAbsorbance?.let {
                                add(TapeOutputOption("Absorbance A_corr", "A = ε·b·c = ${String.format(Locale.US, "%.4f", it)}", it, "none"))
                            }
                            state.calculatedTransmittancePct?.let {
                                add(TapeOutputOption("Transmittance %T", "10^(2−A) = ${String.format(Locale.US, "%.2f", it)}", it, "%"))
                            }
                        }
                        BeerLambertSolveTarget.CONCENTRATION -> buildList {
                            state.concentrationMolar?.let {
                                add(TapeOutputOption("Cuvette c (M)", "A_corr/(ε·b) = ${String.format(Locale.US, "%.4e", it)}", it, "M"))
                            }
                            state.stockConcentrationMolar?.takeIf { state.dilutionFactor != 1.0 }?.let {
                                add(TapeOutputOption("Stock c (M)", "c × DF = ${String.format(Locale.US, "%.4e", it)}", it, "M"))
                            }
                            state.concentrationMillimolar?.let {
                                add(TapeOutputOption("Conc. c (mM)", "c × 1000 = ${String.format(Locale.US, "%.4f", it)}", it, "mM"))
                            }
                            state.concentrationMicromolar?.let {
                                add(TapeOutputOption("Conc. c (µM)", "c × 10^6 = ${String.format(Locale.US, "%.2f", it)}", it, "µM"))
                            }
                            state.concentrationPpm?.let {
                                add(TapeOutputOption("Conc. (mg/L)", "c × MW × 1000 = ${BeerLambertMath.formatCompact(it, 3)}", it, "ppm"))
                            }
                        }
                        BeerLambertSolveTarget.EPSILON -> listOf(
                            TapeOutputOption("Absorptivity ε", "A_corr/(b·c) = ${String.format(Locale.US, "%.2f", solved)}", solved, "M⁻¹·cm⁻¹")
                        )
                        BeerLambertSolveTarget.PATH_LENGTH -> listOf(
                            TapeOutputOption("Path Length b", "A_corr/(ε·c) = ${String.format(Locale.US, "%.4f", solved)}", solved, "cm"),
                            TapeOutputOption("Path Length b (mm)", "b × 10 = ${String.format(Locale.US, "%.2f", solved * 10.0)}", solved * 10.0, "mm")
                        )
                    }
                }
                SmartLabTapeReturnBar(
                    options = options,
                    selectionKey = state.solveTarget,
                    onReturn = { opt ->
                        returnTapeImportResult(navController, onSendToTape, opt.toImportResult())
                    }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = BackgroundLight
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (importMode) {
                SmartLabTapeModeBanner(
                    hint = "Select A, c, ε, or b to solve with Beer-Lambert Law, then return the computed value and unit to Tape."
                )
            }

            // Solve Target Chips
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Variable to Solve (A = ε · b · c)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BeerLambertSolveTarget.entries.forEach { target ->
                            FilterChip(
                                selected = state.solveTarget == target,
                                onClick = { viewModel.setSolveTarget(target) },
                                label = { Text(target.label) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Expanded Chromophore Presets + Custom Offline Presets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Chromophore / Analyte Presets",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { showSavePresetDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("beer_lambert_save_preset_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save Preset")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.allPresets.forEach { preset ->
                        val isSelected = state.selectedPresetId == preset.id
                        InputChip(
                            selected = isSelected,
                            onClick = { viewModel.selectPreset(preset) },
                            label = {
                                Text(
                                    text = "${preset.name} (${preset.wavelength})",
                                    maxLines = 1
                                )
                            },
                            trailingIcon = if (preset.isCustom) {
                                {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(28.dp)
                                            .clickable {
                                                viewModel.deleteCustomPreset(context, preset.id)
                                                scope.launch { snackbarHostState.showSnackbar("Deleted preset ${preset.name}") }
                                            }
                                            .testTag("beer_lambert_delete_preset_${preset.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Delete ${preset.name}",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else null,
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            // Optical Measurements Card (Synced A ↔ %T, Blank Correction, DF, optional MW)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Optical Measurements",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (state.solveTarget != BeerLambertSolveTarget.ABSORBANCE) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = state.absorbanceText,
                                onValueChange = viewModel::onAbsorbanceChanged,
                                label = { Text("Absorbance (A)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("beer_lambert_absorbance_input"),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = state.transmittancePctText,
                                onValueChange = viewModel::onTransmittancePctChanged,
                                label = { Text("Transmittance (%T)") },
                                isError = state.transmittanceError != null,
                                supportingText = state.transmittanceError?.let { msg -> { Text(msg) } },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("beer_lambert_transmittance_input"),
                                singleLine = true
                            )
                        }
                    }

                    // Blank / Background Absorbance + live A_corrected badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = state.blankAbsorbanceText,
                            onValueChange = viewModel::onBlankAbsorbanceChanged,
                            label = { Text("Blank / Background A") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("beer_lambert_blank_input"),
                            singleLine = true
                        )
                        val corrLabel = state.correctedAbsorbance?.let {
                            String.format(Locale.US, "%.4f", it)
                        } ?: "—"
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(
                                    text = "A_corrected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = corrLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (state.solveTarget != BeerLambertSolveTarget.EPSILON) {
                            OutlinedTextField(
                                value = state.epsilonText,
                                onValueChange = viewModel::onEpsilonChanged,
                                label = { Text("ε (M⁻¹·cm⁻¹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1.2f),
                                singleLine = true
                            )
                        }
                        if (state.solveTarget != BeerLambertSolveTarget.PATH_LENGTH) {
                            OutlinedTextField(
                                value = state.pathLengthCmText,
                                onValueChange = viewModel::onPathLengthChanged,
                                label = { Text("Path Length b (cm)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(0.8f),
                                singleLine = true
                            )
                        }
                    }

                    if (state.solveTarget != BeerLambertSolveTarget.CONCENTRATION) {
                        OutlinedTextField(
                            value = state.concentrationText,
                            onValueChange = viewModel::onConcentrationChanged,
                            label = { Text("Cuvette Concentration c (M)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    // Dilution Factor & Optional MW (g/mol) for ppm
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = state.dilutionFactorText,
                            onValueChange = viewModel::onDilutionFactorChanged,
                            label = { Text("Dilution Factor (DF)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("beer_lambert_df_input"),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = state.molecularWeightText,
                            onValueChange = viewModel::onMolecularWeightChanged,
                            label = { Text("MW (g/mol, opt.)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("beer_lambert_mw_input"),
                            singleLine = true
                        )
                    }
                }
            }

            // Results & Dynamic Linear Range Assessment Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Bento1),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Spectrophotometric Analysis",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        Icon(Icons.Default.LightMode, contentDescription = null, tint = PrimaryPurple)
                    }

                    if (state.solvedValue != null) {
                        when (state.solveTarget) {
                            BeerLambertSolveTarget.ABSORBANCE -> {
                                ResultItemRow(
                                    label = "Calculated A_corrected",
                                    value = String.format(Locale.US, "%.4f", state.correctedAbsorbance ?: 0.0),
                                    onCopy = {
                                        val v = String.format(Locale.US, "%.4f", state.correctedAbsorbance ?: 0.0)
                                        copyToClipboard(context, v, "A_corrected")
                                        scope.launch { snackbarHostState.showSnackbar("Absorbance copied") }
                                    }
                                )
                                if (state.blankAbsorbance > 0.0) {
                                    ResultItemRow(
                                        label = "Total A_raw (incl. blank)",
                                        value = String.format(Locale.US, "%.4f", state.rawAbsorbance ?: 0.0),
                                        onCopy = {
                                            val v = String.format(Locale.US, "%.4f", state.rawAbsorbance ?: 0.0)
                                            copyToClipboard(context, v, "A_raw")
                                            scope.launch { snackbarHostState.showSnackbar("A_raw copied") }
                                        }
                                    )
                                }
                                ResultItemRow(
                                    label = "Transmittance (%T)",
                                    value = String.format(Locale.US, "%.2f%%", state.calculatedTransmittancePct ?: 0.0),
                                    onCopy = {
                                        val v = String.format(Locale.US, "%.2f%%", state.calculatedTransmittancePct ?: 0.0)
                                        copyToClipboard(context, v, "%T")
                                        scope.launch { snackbarHostState.showSnackbar("%T copied") }
                                    }
                                )
                            }

                            BeerLambertSolveTarget.CONCENTRATION -> {
                                Text(
                                    text = "Diluted Cuvette Reading",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark.copy(alpha = 0.65f)
                                )
                                ResultItemRow(
                                    label = "Concentration (M)",
                                    value = String.format(Locale.US, "%.4e M", state.concentrationMolar ?: 0.0),
                                    onCopy = {
                                        val v = String.format(Locale.US, "%.4e M", state.concentrationMolar ?: 0.0)
                                        copyToClipboard(context, v, "Concentration (M)")
                                        scope.launch { snackbarHostState.showSnackbar("Cuvette M copied") }
                                    }
                                )
                                ResultItemRow(
                                    label = "Concentration (mM / µM)",
                                    value = "${BeerLambertMath.formatCompact(state.concentrationMillimolar ?: 0.0, 4)} mM  •  ${BeerLambertMath.formatCompact(state.concentrationMicromolar ?: 0.0, 2)} µM",
                                    onCopy = {
                                        val v = "${BeerLambertMath.formatCompact(state.concentrationMicromolar ?: 0.0, 2)} µM"
                                        copyToClipboard(context, v, "Concentration (µM)")
                                        scope.launch { snackbarHostState.showSnackbar("µM copied") }
                                    }
                                )
                                state.concentrationPpm?.let { ppm ->
                                    ResultItemRow(
                                        label = "Mass Conc. (mg/L, ppm)",
                                        value = "${BeerLambertMath.formatCompact(ppm, 3)} mg/L (ppm)",
                                        onCopy = {
                                            val v = "${BeerLambertMath.formatCompact(ppm, 3)} mg/L"
                                            copyToClipboard(context, v, "mg/L (ppm)")
                                            scope.launch { snackbarHostState.showSnackbar("ppm copied") }
                                        }
                                    )
                                }

                                if (state.dilutionFactor != 1.0 && state.stockConcentrationMolar != null) {
                                    HorizontalDivider(color = TextDark.copy(alpha = 0.14f))
                                    Text(
                                        text = "Original Stock (× DF ${BeerLambertMath.formatCompact(state.dilutionFactor, 3)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryPurple
                                    )
                                    ResultItemRow(
                                        label = "Stock Conc. (M)",
                                        value = String.format(Locale.US, "%.4e M", state.stockConcentrationMolar),
                                        onCopy = {
                                            val v = String.format(Locale.US, "%.4e M", state.stockConcentrationMolar)
                                            copyToClipboard(context, v, "Stock Concentration (M)")
                                            scope.launch { snackbarHostState.showSnackbar("Stock M copied") }
                                        }
                                    )
                                    ResultItemRow(
                                        label = "Stock (mM / µM)",
                                        value = "${BeerLambertMath.formatCompact(state.stockConcentrationMillimolar ?: 0.0, 4)} mM  •  ${BeerLambertMath.formatCompact(state.stockConcentrationMicromolar ?: 0.0, 2)} µM",
                                        onCopy = {
                                            val v = "${BeerLambertMath.formatCompact(state.stockConcentrationMillimolar ?: 0.0, 4)} mM"
                                            copyToClipboard(context, v, "Stock mM")
                                            scope.launch { snackbarHostState.showSnackbar("Stock mM copied") }
                                        }
                                    )
                                    state.stockConcentrationPpm?.let { stockPpm ->
                                        ResultItemRow(
                                            label = "Stock Mass (mg/L, ppm)",
                                            value = "${BeerLambertMath.formatCompact(stockPpm, 3)} mg/L (ppm)",
                                            onCopy = {
                                                val v = "${BeerLambertMath.formatCompact(stockPpm, 3)} mg/L"
                                                copyToClipboard(context, v, "Stock ppm")
                                                scope.launch { snackbarHostState.showSnackbar("Stock ppm copied") }
                                            }
                                        )
                                    }
                                }
                            }

                            BeerLambertSolveTarget.EPSILON -> {
                                state.solvedValue?.let { epsVal ->
                                    ResultItemRow(
                                        label = "Molar Absorptivity (ε)",
                                        value = String.format(Locale.US, "%.1f M⁻¹·cm⁻¹", epsVal),
                                        onCopy = {
                                            val v = String.format(Locale.US, "%.1f", epsVal)
                                            copyToClipboard(context, v, "ε")
                                            scope.launch { snackbarHostState.showSnackbar("ε copied") }
                                        }
                                    )
                                }
                            }

                            BeerLambertSolveTarget.PATH_LENGTH -> {
                                state.solvedValue?.let { pathVal ->
                                    ResultItemRow(
                                        label = "Cuvette Path Length (b)",
                                        value = String.format(Locale.US, "%.4f cm (%.2f mm)", pathVal, pathVal * 10.0),
                                        onCopy = {
                                            val v = String.format(Locale.US, "%.4f cm", pathVal)
                                            copyToClipboard(context, v, "Path Length")
                                            scope.launch { snackbarHostState.showSnackbar("Path length copied") }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Upgraded linear range status banner
                    if (state.linearRangeStatus.isNotBlank()) {
                        Surface(
                            color = Color(state.linearRangeColorHex).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("beer_lambert_status_banner")
                        ) {
                            Text(
                                text = state.linearRangeStatus,
                                color = Color(state.linearRangeColorHex),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = TextDark.copy(alpha = 0.15f))

                    Text(
                        text = state.explanation,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TextDark.copy(alpha = 0.85f)
                    )
                }
            }

            // Collapsible Standard Curve (Linear Fit) Card
            CalibrationCurveCard(
                expanded = state.isCalibrationExpanded,
                xUnit = state.calibrationXUnit,
                points = state.calibrationPoints,
                fit = state.linearFitResult,
                currentAbsorbanceCorrected = state.correctedAbsorbance,
                onToggleExpanded = viewModel::toggleCalibrationExpanded,
                onSelectXUnit = viewModel::setCalibrationXUnit,
                onUpdatePoint = viewModel::updateCalibrationPoint,
                onAddPoint = viewModel::addCalibrationPoint,
                onRemovePoint = viewModel::removeCalibrationPoint,
                onClear = viewModel::clearCalibrationCurve
            )

            Spacer(modifier = Modifier.heightIn(min = 8.dp))
        }
    }

    if (showSavePresetDialog) {
        SaveCustomPresetDialog(
            initialWavelength = state.wavelengthText,
            initialEpsilon = state.epsilonText,
            initialPathLength = state.pathLengthCmText,
            initialMw = state.molecularWeightText,
            onDismiss = { showSavePresetDialog = false },
            onSave = { name, wl, eps, b, mw ->
                viewModel.saveCustomPreset(context, name, wl, eps, b, mw)
                showSavePresetDialog = false
                scope.launch { snackbarHostState.showSnackbar("Saved preset \"$name\"") }
            }
        )
    }
}

@Composable
private fun SaveCustomPresetDialog(
    initialWavelength: String,
    initialEpsilon: String,
    initialPathLength: String,
    initialMw: String,
    onDismiss: () -> Unit,
    onSave: (name: String, wavelength: String, epsilon: Double, pathLengthCm: Double, mw: Double?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var wavelength by remember { mutableStateOf(initialWavelength) }
    var epsilon by remember { mutableStateOf(initialEpsilon) }
    var pathLength by remember { mutableStateOf(initialPathLength) }
    var mw by remember { mutableStateOf(initialMw) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Custom Preset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wavelength,
                    onValueChange = { wavelength = it },
                    label = { Text("Wavelength λ (e.g. 520 nm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = epsilon,
                        onValueChange = { epsilon = it; errorMsg = null },
                        label = { Text("ε (M⁻¹·cm⁻¹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = pathLength,
                        onValueChange = { pathLength = it; errorMsg = null },
                        label = { Text("Default b (cm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = mw,
                    onValueChange = { mw = it },
                    label = { Text("MW (g/mol, optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val epsVal = BeerLambertMath.parseNumber(epsilon)
                    val bVal = BeerLambertMath.parseNumber(pathLength) ?: 1.0
                    val mwVal = BeerLambertMath.parseNumber(mw)
                    when {
                        name.isBlank() -> errorMsg = "Enter a preset name."
                        epsVal == null || epsVal <= 0.0 -> errorMsg = "Enter a positive molar absorptivity ε."
                        bVal <= 0.0 -> errorMsg = "Default path length b must be > 0."
                        else -> onSave(name, wavelength, epsVal, bVal, mwVal)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

private fun copyToClipboard(context: Context, text: String, label: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    clipboard.setPrimaryClip(clip)
}

private fun shareLabReport(context: Context, report: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "LabRAC — Beer-Lambert Report")
            putExtra(Intent.EXTRA_TEXT, report)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share Lab Summary").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
