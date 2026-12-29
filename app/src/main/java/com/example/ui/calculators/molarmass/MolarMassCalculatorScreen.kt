package com.example.ui.calculators.molarmass

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MolarMassCalculatorScreen(
    viewModel: MolarMassViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null,
    onOpenMolSketch: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingMolSketchResult by MolSketchBridge.pendingResult.collectAsStateWithLifecycle()
    var showElementBreakdownSheet by rememberSaveable { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val context = LocalContext.current

    // Consume any molecule sent back from MolSketch (picker mode or standalone MW chip)
    LaunchedEffect(pendingMolSketchResult) {
        if (pendingMolSketchResult != null) {
            MolSketchBridge.consumeResult()?.let { transfer ->
                viewModel.applyMolSketchTransfer(transfer)
            }
        }
    }

    // Debounced IUPAC lookup for typed formulas (skipped if already fetched via exact SMILES)
    LaunchedEffect(state.formula, state.isError) {
        if (state.formula.isBlank() || state.isError) {
            viewModel.lookupIupacIfNeeded("")
        } else {
            delay(400)
            viewModel.lookupIupacIfNeeded(state.formula)
        }
    }

    val hasValidMass = state.totalMass.isFinite() && state.totalMass > 0.0 && !state.isError
    val tapeImportResult = remember(state.formula, state.totalMass, hasValidMass) {
        val mwVal = if (hasValidMass) {
            String.format(Locale.US, "%.6f", state.totalMass).trimEnd('0').trimEnd('.')
        } else {
            "0"
        }
        val cleanFormula = state.formula.trim()
        val label = if (cleanFormula.isNotBlank()) "MW($cleanFormula)" else "Molar Mass"
        TapeImportResult(label, mwVal, state.totalMass.takeIf { hasValidMass }, "g/mol")
    }
    val sendToTapeAction = {
        returnTapeImportResult(
            navController = navController,
            onSendToTape = onSendToTape,
            result = tapeImportResult
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = "Molar Mass Calculator",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Formula, MW & Composition",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (importMode) {
                            SmartLabTapeTopBarBadge()
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("molar_mass_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (hasValidMass) {
                        val shareText = buildString {
                            append("Molar Mass Calculator\n\n")
                            append("Formula: ${state.formula}\n")
                            append("Molar Mass: ${String.format(Locale.US, "%.4f", state.totalMass)} g/mol\n")
                            if (state.iupacName.isNotBlank()) {
                                append("IUPAC Name: ${state.iupacName}\n")
                            }
                            append("\nComposition:\n")
                            state.elements.forEach { elem ->
                                append(
                                    "- ${elem.symbol}: ${elem.count} x ${elem.atomicWeight} = " +
                                        "${String.format(Locale.US, "%.4f", elem.mass)} " +
                                        "(${String.format(Locale.US, "%.2f", elem.percentage)}%)\n"
                                )
                            }
                        }
                        ShareAction(text = shareText)
                    } else {
                        IconButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.testTag("molar_mass_share_disabled_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share"
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            // TODO: Connect audio guide for Molar Mass Calculator
                        },
                        modifier = Modifier.testTag("molar_mass_audio_guide_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HelpOutline,
                            contentDescription = "Audio Guide"
                        )
                    }
                    IconButton(
                        onClick = {
                            // TODO: Connect science info dialog/sheet for Molar Mass Calculator
                        },
                        modifier = Modifier.testTag("molar_mass_science_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = "Science Behind Molar Mass Calculator"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (importMode || onSendToTape != null || navController != null) {
                val preview = if (hasValidMass) {
                    "MW = ${formatTapePreviewValue(state.totalMass)} g/mol"
                } else {
                    "Enter a chemical formula"
                }
                val returnBtnText = if (hasValidMass) {
                    "Return MW (${formatTapePreviewValue(state.totalMass)} g/mol) to Tape"
                } else {
                    "Return MW to Tape"
                }
                val standaloneBtnText = if (hasValidMass) {
                    "Send MW (${formatTapePreviewValue(state.totalMass)} g/mol) to Tape"
                } else {
                    "Send MW to Tape"
                }
                SmartLabTapeReturnBar(
                    enabled = hasValidMass,
                    previewText = preview,
                    buttonText = returnBtnText,
                    standaloneButtonText = standaloneBtnText,
                    onReturn = sendToTapeAction,
                    isTapeMode = importMode,
                    importResult = tapeImportResult.takeIf { hasValidMass },
                    navController = navController
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (importMode) {
                item(key = "tape_banner") {
                    SmartLabTapeModeBanner(
                        hint = "Enter a chemical formula (e.g. NaCl or CuSO4*5H2O) or sketch a molecule in MolSketch to return its molar mass (g/mol)."
                    )
                }
            }

            item(key = "formula_input") {
                OutlinedTextField(
                    value = state.formula,
                    onValueChange = { viewModel.updateFormula(it) },
                    label = { Text("Chemical Formula (e.g. CuSO4*5H2O, C6H12O6)") },
                    singleLine = true,
                    isError = state.isError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("molar_mass_formula_input"),
                    supportingText = {
                        if (state.isError) {
                            Text(text = state.errorMessage, color = MaterialTheme.colorScheme.error)
                        } else {
                            Text(text = "Supports nested brackets (), [] and hydrates . or *")
                        }
                    },
                    trailingIcon = {
                        when {
                            state.isError -> {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Invalid formula",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                            state.formula.isNotEmpty() -> {
                                IconButton(
                                    onClick = { viewModel.updateFormula("") },
                                    modifier = Modifier.testTag("molar_mass_clear_formula_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear formula"
                                    )
                                }
                            }
                        }
                    }
                )
            }

            item(key = "total_mass_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.isError) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (state.isError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    )
                ) {
                    val onCardColor = if (state.isError) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Total Molar Mass",
                            style = MaterialTheme.typography.labelMedium,
                            color = onCardColor.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val displayMass = if (hasValidMass) {
                            String.format(Locale.US, "%.4f", state.totalMass)
                        } else {
                            "0.0000"
                        }
                        Text(
                            text = "$displayMass g/mol",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = onCardColor
                        )

                        if (hasValidMass && (state.isFetchingIupac || state.hasAttemptedIupacLookup || state.iupacName.isNotEmpty())) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "IUPAC Name",
                                style = MaterialTheme.typography.labelMedium,
                                color = onCardColor.copy(alpha = 0.8f)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val iupacDisplay = when {
                                state.isFetchingIupac -> "Fetching..."
                                state.iupacName.isNotBlank() -> state.iupacName
                                else -> "—"
                            }
                            Text(
                                text = iupacDisplay,
                                style = MaterialTheme.typography.titleMedium,
                                color = onCardColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("molar_mass_iupac_text")
                            )
                        }

                        if (state.elements.isNotEmpty() && !state.isError) {
                            Spacer(modifier = Modifier.height(16.dp))
                            AssistChip(
                                onClick = { showElementBreakdownSheet = true },
                                label = { Text("View Element Composition") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.PieChart,
                                        contentDescription = "Element Composition",
                                        modifier = Modifier.size(AssistChipDefaults.IconSize)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    leadingIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("view_element_composition_chip")
                            )
                        }
                    }
                }
            }

            if (state.importedFromMolSketch && !state.importedFormula.isNullOrBlank()) {
                item(key = "molsketch_import_badge") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("molsketch_imported_badge")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Science,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Imported from MolSketch · ${state.importedFormula}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = {
                                    MolSketchBridge.setEditSeed(state.importedGraphJson)
                                    onOpenMolSketch()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_in_molsketch_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Edit in MolSketch",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            item(key = "draw_in_molsketch_card") {
                Surface(
                    onClick = {
                        MolSketchBridge.setEditSeed(null)
                        onOpenMolSketch()
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .testTag("draw_in_molsketch_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Draw,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Draw Structure in MolSketch",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Sketch any 2D molecule to auto-fill formula & MW",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open MolSketch",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showElementBreakdownSheet) {
        ModalBottomSheet(
            onDismissRequest = { showElementBreakdownSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Elemental Composition",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${state.formula} — ${String.format(Locale.US, "%.4f", state.totalMass)} g/mol",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { showElementBreakdownSheet = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    items(state.elements) { elem ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = elem.symbol,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = elem.name,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyLarge
                                            )
                                            Text(
                                                text = "× ${elem.count}  •  ${String.format(Locale.US, "%.4f", elem.mass)} g/mol",
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = String.format(Locale.US, "%.2f%%", elem.percentage),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { (elem.percentage / 100f).toFloat() },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val reportText = buildString {
                            append("Elemental Breakdown: ${state.formula}\n")
                            append("Total Mass: ${String.format(Locale.US, "%.4f", state.totalMass)} g/mol\n\n")
                            state.elements.forEach { elem ->
                                append("${elem.symbol}: ${elem.count} atoms, ${String.format(Locale.US, "%.2f%%", elem.percentage)}\n")
                            }
                        }
                        clipboard.setPrimaryClip(ClipData.newPlainText("Molar Mass Breakdown", reportText))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Copy Summary")
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
