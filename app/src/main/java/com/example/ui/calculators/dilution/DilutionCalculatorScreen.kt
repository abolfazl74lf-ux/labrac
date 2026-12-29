package com.example.ui.calculators.dilution

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeImportResult
import com.example.ui.calculators.labtape.formatTapePreviewValue
import com.example.ui.calculators.labtape.returnTapeImportResult
import com.example.ui.components.ShareAction
import com.example.ui.components.SolutionDilutionTheoryContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DilutionCalculatorScreen(
    viewModel: DilutionViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null
) {
    val c1Input by viewModel.c1Input.collectAsStateWithLifecycle()
    val v1Input by viewModel.v1Input.collectAsStateWithLifecycle()
    val c2Input by viewModel.c2Input.collectAsStateWithLifecycle()
    val v2Input by viewModel.v2Input.collectAsStateWithLifecycle()
    val mwInput by viewModel.molecularWeightInput.collectAsStateWithLifecycle()

    val c1Unit by viewModel.c1Unit.collectAsStateWithLifecycle()
    val c2Unit by viewModel.c2Unit.collectAsStateWithLifecycle()
    val v1Unit by viewModel.v1Unit.collectAsStateWithLifecycle()
    val v2Unit by viewModel.v2Unit.collectAsStateWithLifecycle()

    val isCrossUnit by viewModel.isCrossUnit.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()

    var showTheorySheet by remember { mutableStateOf(false) }

    val c1Trim = c1Input.trim()
    val v1Trim = v1Input.trim()
    val c2Trim = c2Input.trim()
    val v2Trim = v2Input.trim()

    val numericResult = remember(result) {
        Regex("""-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?""").find(result)?.value?.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    val (solvedName, exportFormula, solvedUnit) = when {
        c1Trim.isEmpty() && v1Trim.isNotEmpty() && c2Trim.isNotEmpty() && v2Trim.isNotEmpty() ->
            Triple("C₁", "($c2Trim * $v2Trim) / $v1Trim", c1Unit.label)
        v1Trim.isEmpty() && c1Trim.isNotEmpty() && c2Trim.isNotEmpty() && v2Trim.isNotEmpty() ->
            Triple("V₁", "($c2Trim * $v2Trim) / $c1Trim", v1Unit.label)
        c2Trim.isEmpty() && c1Trim.isNotEmpty() && v1Trim.isNotEmpty() && v2Trim.isNotEmpty() ->
            Triple("C₂", "($c1Trim * $v1Trim) / $v2Trim", c2Unit.label)
        v2Trim.isEmpty() && c1Trim.isNotEmpty() && v1Trim.isNotEmpty() && c2Trim.isNotEmpty() ->
            Triple("V₂", "($c1Trim * $v1Trim) / $c2Trim", v2Unit.label)
        else -> Triple("", "", v2Unit.label)
    }
    val hasValidSolve = solvedName.isNotEmpty() && numericResult != null

    val tapeImportResult = remember(solvedName, exportFormula, numericResult, solvedUnit) {
        val label = if (solvedName.isNotEmpty()) "Dilution $solvedName" else "Dilution"
        TapeImportResult(
            label = label,
            expression = exportFormula,
            value = numericResult,
            unit = solvedUnit
        )
    }

    val returnToTapeAction = {
        returnTapeImportResult(
            navController = navController,
            onSendToTape = onSendToTape,
            result = tapeImportResult
        )
    }

    if (showTheorySheet) {
        ModalBottomSheet(onDismissRequest = { showTheorySheet = false }) {
            SolutionDilutionTheoryContent()
        }
    }

    val concentrationUnits = remember {
        ConcentrationUnit.values().map { it.label }
    }
    val volumeUnits = remember {
        VolumeUnit.values().map { it.label }
    }

    val shareText = buildString {
        appendLine("Dilution (C₁V₁ = C₂V₂)")
        appendLine()
        if (isCrossUnit && mwInput.isNotBlank()) {
            appendLine("Molecular Weight: $mwInput g/mol")
        }
        appendLine("Initial Concentration (C1): $c1Input ${c1Unit.label}")
        appendLine("Initial Volume (V1): $v1Input ${v1Unit.label}")
        appendLine("Final Concentration (C2): $c2Input ${c2Unit.label}")
        appendLine("Final Volume (V2): $v2Input ${v2Unit.label}")
        appendLine()
        appendLine("Result: $result")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Dilution Calculator",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (importMode) {
                            SmartLabTapeTopBarBadge()
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.clearAll() },
                        modifier = Modifier.testTag("action_clear")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset Fields")
                    }
                    ShareAction(text = shareText)
                    IconButton(onClick = { showTheorySheet = true }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Theory")
                    }
                }
            )
        },
        bottomBar = {
            if (importMode || onSendToTape != null || navController != null) {
                val preview = if (hasValidSolve && numericResult != null) {
                    "$solvedName = ${formatTapePreviewValue(numericResult)} $solvedUnit"
                } else {
                    "Leave exactly one field empty"
                }
                val btnText = if (hasValidSolve && numericResult != null) {
                    "Return $solvedName (${formatTapePreviewValue(numericResult)} $solvedUnit) to Tape"
                } else {
                    "Calculate & Return to Tape"
                }
                SmartLabTapeReturnBar(
                    enabled = hasValidSolve,
                    previewText = preview,
                    onReturn = returnToTapeAction,
                    buttonText = btnText,
                    isTapeMode = importMode,
                    importResult = tapeImportResult.takeIf { hasValidSolve },
                    navController = navController
                )
            }
        }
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
                    hint = "Leave C₁, V₁, C₂, or V₂ empty to solve and return the calculated value with its exact unit."
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Leave exactly one field empty to calculate its value. Standard formula: C₁V₁ = C₂V₂",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            AnimatedVisibility(
                visible = isCrossUnit,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Cross-unit dilution requires solute Molecular Weight:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        OutlinedTextField(
                            value = mwInput,
                            onValueChange = { viewModel.molecularWeightInput.value = it },
                            label = { Text("Molecular Weight (g/mol)") },
                            placeholder = { Text("e.g. 58.44") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("molecular_weight_input")
                        )
                    }
                }
            }

            Text(
                text = "Initial / Stock Solution",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            InputRow(
                label = "Initial Concentration (C1)",
                value = c1Input,
                onValueChange = { viewModel.c1Input.value = it },
                selectedUnit = c1Unit.label,
                units = concentrationUnits,
                onUnitSelected = { label ->
                    viewModel.c1Unit.value = ConcentrationUnit.fromLabel(label)
                },
                testTag = "c1_input"
            )

            InputRow(
                label = "Initial Volume (V1)",
                value = v1Input,
                onValueChange = { viewModel.v1Input.value = it },
                selectedUnit = v1Unit.label,
                units = volumeUnits,
                onUnitSelected = { label ->
                    viewModel.v1Unit.value = VolumeUnit.fromLabel(label)
                },
                testTag = "v1_input"
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = "Final / Target Solution",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            InputRow(
                label = "Final Concentration (C2)",
                value = c2Input,
                onValueChange = { viewModel.c2Input.value = it },
                selectedUnit = c2Unit.label,
                units = concentrationUnits,
                onUnitSelected = { label ->
                    viewModel.c2Unit.value = ConcentrationUnit.fromLabel(label)
                },
                testTag = "c2_input"
            )

            InputRow(
                label = "Final Volume (V2)",
                value = v2Input,
                onValueChange = { viewModel.v2Input.value = it },
                selectedUnit = v2Unit.label,
                units = volumeUnits,
                onUnitSelected = { label ->
                    viewModel.v2Unit.value = VolumeUnit.fromLabel(label)
                },
                testTag = "v2_input"
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("result_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "CALCULATION RESULT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = result.ifEmpty { "Leave exactly one field empty" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("result_text")
                    )
                }
            }



            OutlinedButton(
                onClick = { viewModel.clearAll() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear All Fields")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    selectedUnit: String,
    units: List<String>,
    onUnitSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            modifier = Modifier
                .weight(1f)
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
        )

        var expanded by remember { mutableStateOf(false) }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(0.48f)
        ) {
            OutlinedTextField(
                value = selectedUnit,
                onValueChange = {},
                readOnly = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                units.forEach { unit ->
                    DropdownMenuItem(
                        text = { Text(unit) },
                        onClick = {
                            onUnitSelected(unit)
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                    )
                }
            }
        }
    }
}
