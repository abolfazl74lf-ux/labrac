package com.example.ui.calculators.tontof

import android.content.Intent
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.ui.calculators.labtape.SendToTapeBottomSheet
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeImportResult
import com.example.ui.calculators.labtape.TapeOutputOption
import com.example.ui.calculators.labtape.formatTapePreviewValue
import com.example.ui.calculators.labtape.formatTapeUnitSuffix
import com.example.ui.calculators.labtape.returnTapeImportResult
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TonTofCalculatorScreen(
    viewModel: TonTofViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null
) {
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()

    // Simple mode states
    val simpleSubstrateAmount by viewModel.simpleSubstrateAmount.collectAsStateWithLifecycle()
    val simpleSubstrateUnit by viewModel.simpleSubstrateUnit.collectAsStateWithLifecycle()
    val simpleYieldPct by viewModel.simpleYieldPct.collectAsStateWithLifecycle()
    val simpleCatInputType by viewModel.simpleCatInputType.collectAsStateWithLifecycle()
    val simpleCatLoadingMolPct by viewModel.simpleCatLoadingMolPct.collectAsStateWithLifecycle()
    val simpleCatAmount by viewModel.simpleCatAmount.collectAsStateWithLifecycle()
    val simpleCatAmountUnit by viewModel.simpleCatAmountUnit.collectAsStateWithLifecycle()
    val simpleTimeValue by viewModel.simpleTimeValue.collectAsStateWithLifecycle()
    val simpleTimeUnit by viewModel.simpleTimeUnit.collectAsStateWithLifecycle()

    // Detailed mode states
    val detailedSubstrateMass by viewModel.detailedSubstrateMass.collectAsStateWithLifecycle()
    val detailedSubstrateMassUnit by viewModel.detailedSubstrateMassUnit.collectAsStateWithLifecycle()
    val detailedSubstrateMw by viewModel.detailedSubstrateMw.collectAsStateWithLifecycle()
    val detailedCatalystMass by viewModel.detailedCatalystMass.collectAsStateWithLifecycle()
    val detailedCatalystMassUnit by viewModel.detailedCatalystMassUnit.collectAsStateWithLifecycle()
    val detailedCatalystMw by viewModel.detailedCatalystMw.collectAsStateWithLifecycle()
    val detailedCatalystActivePct by viewModel.detailedCatalystActivePct.collectAsStateWithLifecycle()
    val detailedProductMode by viewModel.detailedProductMode.collectAsStateWithLifecycle()
    val detailedProductMass by viewModel.detailedProductMass.collectAsStateWithLifecycle()
    val detailedProductMassUnit by viewModel.detailedProductMassUnit.collectAsStateWithLifecycle()
    val detailedProductMw by viewModel.detailedProductMw.collectAsStateWithLifecycle()
    val detailedYieldPct by viewModel.detailedYieldPct.collectAsStateWithLifecycle()
    val detailedTimeValue by viewModel.detailedTimeValue.collectAsStateWithLifecycle()
    val detailedTimeUnit by viewModel.detailedTimeUnit.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Local UI states
    var selectedTofUnit by remember { mutableStateOf(TofUnit.PER_HOUR) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var showAudioGuide by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTapePickerSheet by remember { mutableStateOf(false) }
    var pendingTapeTransfer by remember { mutableStateOf<TapeImportResult?>(null) }

    val tapeOptions = remember(result, selectedTofUnit) {
        if (!result.isValid) emptyList()
        else buildList {
            if (result.ton.isFinite()) {
                add(TapeOutputOption("TON (Turnover Number)", "Total catalytic cycles", result.ton, "none"))
            }
            val activeTof = when (selectedTofUnit) {
                TofUnit.PER_HOUR -> result.tofPerHour
                TofUnit.PER_MIN -> result.tofPerMin
                TofUnit.PER_SEC -> result.tofPerSec
            }
            if (activeTof.isFinite()) {
                add(TapeOutputOption("TOF (${selectedTofUnit.label})", "TON / reaction time", activeTof, selectedTofUnit.label))
            }
            if (result.catLoadingMolPct.isFinite()) {
                add(TapeOutputOption("Catalyst Loading (mol%)", "Molar catalyst loading", result.catLoadingMolPct, "%"))
            }
            result.catLoadingWtPct?.takeIf { it.isFinite() }?.let { wtPct ->
                add(TapeOutputOption("Catalyst Loading (wt%)", "Mass-based catalyst loading", wtPct, "%"))
            }
            if (result.catalystMmol > 0.0 && result.substrateMmol.isFinite()) {
                val scRatio = result.substrateMmol / result.catalystMmol
                if (scRatio.isFinite()) {
                    add(TapeOutputOption("Substrate / Catalyst (S/C)", "Molar S/C ratio", scRatio, "none"))
                }
            }
            if (result.catalystMmol.isFinite() && result.catalystMmol > 0.0) {
                add(TapeOutputOption("Active Catalyst Moles", "Active catalyst amount", result.catalystMmol, "mmol"))
            }
        }
    }

    fun triggerSendToSmartLabTab() {
        when {
            tapeOptions.isEmpty() -> scope.launch {
                snackbarHostState.showSnackbar("Enter valid values before sending to Smart Lab Tab")
            }
            tapeOptions.size == 1 -> {
                val payload = tapeOptions.first().toImportResult()
                if (importMode) {
                    returnTapeImportResult(navController, onSendToTape, payload)
                } else {
                    pendingTapeTransfer = payload
                }
            }
            else -> showTapePickerSheet = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Catalyst TON & TOF",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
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
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("btn_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showAudioGuide = true },
                            modifier = Modifier.testTag("btn_audio_guide")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("btn_science_info")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Info",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("btn_overflow_menu")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Load Preset") },
                                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showPresetDialog = true
                                    },
                                    modifier = Modifier.testTag("menu_load_preset")
                                )
                                DropdownMenuItem(
                                    text = { Text("Reset Values") },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.reset()
                                    },
                                    modifier = Modifier.testTag("menu_reset")
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Report") },
                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            putExtra(Intent.EXTRA_TEXT, viewModel.generateShareSummary())
                                            type = "text/plain"
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share TON & TOF Report"))
                                    },
                                    modifier = Modifier.testTag("menu_share")
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (importMode || onSendToTape != null) {
                SmartLabTapeReturnBar(
                    options = tapeOptions,
                    selectionKey = mode to selectedTofUnit,
                    onReturn = { opt ->
                        returnTapeImportResult(navController, onSendToTape, opt.toImportResult())
                    },
                    emptyHint = "Enter valid substrate, catalyst, and time values"
                )
            }
        }
    ) { padding ->
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (importMode) {
                SmartLabTapeModeBanner(
                    hint = "Pick TON, TOF, loading, S/C ratio, or catalyst moles below to return directly into Smart Lab Tape."
                )
            }

            // Mode Selector: Simple vs Detailed Mass Mode
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mode_segmented_buttons")
            ) {
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    onClick = { viewModel.setMode(TonTofMode.SIMPLE) },
                    selected = mode == TonTofMode.SIMPLE,
                    icon = {
                        SegmentedButtonDefaults.Icon(active = mode == TonTofMode.SIMPLE) {
                            Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    },
                    modifier = Modifier.testTag("btn_mode_simple")
                ) {
                    Text(
                        text = "Simple Mode",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (mode == TonTofMode.SIMPLE) FontWeight.Bold else FontWeight.Medium
                    )
                }
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    onClick = { viewModel.setMode(TonTofMode.DETAILED) },
                    selected = mode == TonTofMode.DETAILED,
                    icon = {
                        SegmentedButtonDefaults.Icon(active = mode == TonTofMode.DETAILED) {
                            Icon(Icons.Default.Scale, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    },
                    modifier = Modifier.testTag("btn_mode_detailed")
                ) {
                    Text(
                        text = "Detailed Mass",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (mode == TonTofMode.DETAILED) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }

            // --- INPUT FIELDS SECTION ---
            if (mode == TonTofMode.SIMPLE) {
                SimpleModeInputSection(
                    substrateAmount = simpleSubstrateAmount,
                    substrateUnit = simpleSubstrateUnit,
                    yieldPct = simpleYieldPct,
                    catInputType = simpleCatInputType,
                    catLoadingMolPct = simpleCatLoadingMolPct,
                    catAmount = simpleCatAmount,
                    catAmountUnit = simpleCatAmountUnit,
                    timeValue = simpleTimeValue,
                    timeUnit = simpleTimeUnit,
                    onSubstrateAmountChange = { viewModel.setSimpleSubstrateAmount(it) },
                    onSubstrateUnitChange = { viewModel.setSimpleSubstrateUnit(it) },
                    onYieldChange = { viewModel.setSimpleYieldPct(it) },
                    onCatInputTypeChange = { viewModel.setSimpleCatInputType(it) },
                    onCatLoadingMolPctChange = { viewModel.setSimpleCatLoadingMolPct(it) },
                    onCatAmountChange = { viewModel.setSimpleCatAmount(it) },
                    onCatAmountUnitChange = { viewModel.setSimpleCatAmountUnit(it) },
                    onTimeValueChange = { viewModel.setSimpleTimeValue(it) },
                    onTimeUnitChange = { viewModel.setSimpleTimeUnit(it) }
                )
            } else {
                DetailedModeInputSection(
                    substrateMass = detailedSubstrateMass,
                    substrateMassUnit = detailedSubstrateMassUnit,
                    substrateMw = detailedSubstrateMw,
                    catalystMass = detailedCatalystMass,
                    catalystMassUnit = detailedCatalystMassUnit,
                    catalystMw = detailedCatalystMw,
                    catalystActivePct = detailedCatalystActivePct,
                    productMode = detailedProductMode,
                    productMass = detailedProductMass,
                    productMassUnit = detailedProductMassUnit,
                    productMw = detailedProductMw,
                    yieldPct = detailedYieldPct,
                    timeValue = detailedTimeValue,
                    timeUnit = detailedTimeUnit,
                    onSubstrateMassChange = { viewModel.setDetailedSubstrateMass(it) },
                    onSubstrateMassUnitChange = { viewModel.setDetailedSubstrateMassUnit(it) },
                    onSubstrateMwChange = { viewModel.setDetailedSubstrateMw(it) },
                    onCatalystMassChange = { viewModel.setDetailedCatalystMass(it) },
                    onCatalystMassUnitChange = { viewModel.setDetailedCatalystMassUnit(it) },
                    onCatalystMwChange = { viewModel.setDetailedCatalystMw(it) },
                    onCatalystActivePctChange = { viewModel.setDetailedCatalystActivePct(it) },
                    onProductModeChange = { viewModel.setDetailedProductMode(it) },
                    onProductMassChange = { viewModel.setDetailedProductMass(it) },
                    onProductMassUnitChange = { viewModel.setDetailedProductMassUnit(it) },
                    onProductMwChange = { viewModel.setDetailedProductMw(it) },
                    onYieldPctChange = { viewModel.setDetailedYieldPct(it) },
                    onTimeValueChange = { viewModel.setDetailedTimeValue(it) },
                    onTimeUnitChange = { viewModel.setDetailedTimeUnit(it) }
                )
            }

            // Quick Benchmark Presets
            PresetChipsRow(
                presets = viewModel.presets,
                onSelectPreset = { viewModel.applyPreset(it) }
            )

            // --- RESULT DISPLAY CARDS ---
            Text(
                text = "CATALYTIC ACTIVITY & TURNOVER RESULTS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.8.sp
            )

            if (result.isValid) {
                TonTofResultsDisplay(
                    result = result,
                    selectedTofUnit = selectedTofUnit,
                    onSelectTofUnit = { selectedTofUnit = it },
                    onSendToSmartLabTab = { triggerSendToSmartLabTab() }
                )
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = result.errorMessage ?: "Enter substrate amount, catalyst loading, reaction yield, and time to view live TON & TOF metrics.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Audio Guide Placeholder Sheet (?)
    if (showAudioGuide) {
        AudioGuidePlaceholderSheet(
            toolName = "Catalyst TON & TOF",
            title = "Audio Guide — Catalyst TON & TOF",
            subtitle = "Catalytic productivity, turnover rate & supported catalyst guide",
            onDismiss = { showAudioGuide = false }
        )
    }

    // Science Info Sheet (!)
    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Catalytic TON, TOF & Loading",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Turnover Number (TON — Dimensionless)" to
                    "Reflects the total catalytic productivity and stability: how many catalytic cycles each active center completes before deactivation.\n\n" +
                    "TON = (Yield% / 100) × [n(substrate) / n(catalyst)] = n(product) / n(catalyst)\n\n" +
                    "Industrial benchmarks often target TON from 10,000 up to 1,000,000 for cost-effective noble-metal processes.",
                "Turnover Frequency (TOF — h⁻¹, min⁻¹, s⁻¹)" to
                    "Measures catalytic velocity (kinetic activity per active center). High TOF indicates a fast catalytic cycle and shorter residence time in batch or continuous-flow reactors.\n\n" +
                    "TOF = TON / Reaction Time\n" +
                    "TOF (s⁻¹) = TOF (h⁻¹) / 3600 = TOF (min⁻¹) / 60\n\n" +
                    "Note: Reported TOF calculated from final yield represents an average turnover frequency over the full reaction time.",
                "Catalyst Loading (mol% and wt%)" to
                    "Specifies the fraction of catalyst introduced relative to the limiting substrate:\n\n" +
                    "• Loading (mol%) = [n(catalyst) / n(substrate)] × 100\n" +
                    "• Loading (wt%) = [m(cat) / (m(sub) + m(cat))] × 100\n" +
                    "• S/C Ratio = n(substrate) / n(catalyst)",
                "Supported & Heterogeneous Catalysts" to
                    "For supported catalysts such as 5 wt% Pd/C or 10 wt% Pt/TiO₂, only the active metal or catalytic site fraction participates in turnover:\n\n" +
                    "n(cat, active) = [m(cat) × (Active Content% / 100)] / MW(metal or site)\n\n" +
                    "Leave Active Metal / Site Content at 100% for pure homogeneous molecular catalysts (e.g., Pd(PPh₃)₄)."
            )
        )
    }

    // Presets Dialog
    if (showPresetDialog) {
        AlertDialog(
            onDismissRequest = { showPresetDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Catalyst Presets")
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    viewModel.presets.forEach { preset ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.applyPreset(preset)
                                    showPresetDialog = false
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = preset.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Send to Smart Lab Tab 1-tap picker sheet
    if (showTapePickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTapePickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Send to Smart Lab Tab",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Choose a calculated catalytic metric to transfer:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                tapeOptions.forEach { option ->
                    val valText = if (option.label.startsWith("TON") || option.label.startsWith("TOF") || option.label.startsWith("Substrate")) {
                        TonTofViewModel.formatSciOrDec(option.value)
                    } else {
                        formatTapePreviewValue(option.value)
                    }
                    val unitSuffix = formatTapeUnitSuffix(option.unit)
                    Surface(
                        onClick = {
                            showTapePickerSheet = false
                            val payload = option.toImportResult()
                            if (importMode) {
                                returnTapeImportResult(navController, onSendToTape, payload)
                            } else {
                                pendingTapeTransfer = payload
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tontof_tape_option_${option.label.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = option.expression,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$valText$unitSuffix",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    pendingTapeTransfer?.let { transfer ->
        SendToTapeBottomSheet(
            result = transfer,
            navController = navController,
            onDismiss = { pendingTapeTransfer = null },
            onSent = {
                scope.launch {
                    snackbarHostState.showSnackbar("Sent to Smart Lab Tab")
                }
            }
        )
    }
}

@Composable
private fun <T> UnitDropdownSelector(
    selectedLabel: String,
    entries: List<T>,
    entryLabel: (T) -> String,
    onSelect: (T) -> Unit,
    testTag: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedCard(
            onClick = { expanded = true },
            modifier = Modifier
                .heightIn(min = 56.dp)
                .widthIn(min = 92.dp)
                .let { if (testTag != null) it.testTag(testTag) else it },
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .height(56.dp)
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = selectedLabel,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Select unit",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            entries.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(entryLabel(entry)) },
                    onClick = {
                        onSelect(entry)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun SimpleModeInputSection(
    substrateAmount: String,
    substrateUnit: SubstrateAmountUnit,
    yieldPct: String,
    catInputType: CatalystInputType,
    catLoadingMolPct: String,
    catAmount: String,
    catAmountUnit: CatalystAmountUnit,
    timeValue: String,
    timeUnit: TimeUnit,
    onSubstrateAmountChange: (String) -> Unit,
    onSubstrateUnitChange: (SubstrateAmountUnit) -> Unit,
    onYieldChange: (String) -> Unit,
    onCatInputTypeChange: (CatalystInputType) -> Unit,
    onCatLoadingMolPctChange: (String) -> Unit,
    onCatAmountChange: (String) -> Unit,
    onCatAmountUnitChange: (CatalystAmountUnit) -> Unit,
    onTimeValueChange: (String) -> Unit,
    onTimeUnitChange: (TimeUnit) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "1. REACTION PARAMETERS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.8.sp
            )

            // Substrate Amount + Unit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = substrateAmount,
                    onValueChange = onSubstrateAmountChange,
                    label = { Text("Substrate Initial Amount") },
                    placeholder = { Text("e.g. 1.0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_simple_substrate_amount"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                UnitDropdownSelector(
                    selectedLabel = substrateUnit.label,
                    entries = SubstrateAmountUnit.entries,
                    entryLabel = { it.label },
                    onSelect = onSubstrateUnitChange,
                    testTag = "btn_substrate_unit"
                )
            }

            // Catalyst Input selector: Loading (mol%) vs Cat. Amount
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Catalyst Input Method",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = catInputType == CatalystInputType.MOL_PERCENT,
                        onClick = { onCatInputTypeChange(CatalystInputType.MOL_PERCENT) },
                        label = {
                            Text(
                                text = "Loading (mol%)",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        leadingIcon = if (catInputType == CatalystInputType.MOL_PERCENT) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.testTag("chip_cat_mol_pct")
                    )
                    FilterChip(
                        selected = catInputType == CatalystInputType.AMOUNT,
                        onClick = { onCatInputTypeChange(CatalystInputType.AMOUNT) },
                        label = {
                            Text(
                                text = "Cat. Amount",
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        leadingIcon = if (catInputType == CatalystInputType.AMOUNT) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.testTag("chip_cat_amount")
                    )
                }

                if (catInputType == CatalystInputType.MOL_PERCENT) {
                    OutlinedTextField(
                        value = catLoadingMolPct,
                        onValueChange = onCatLoadingMolPctChange,
                        label = { Text("Catalyst Loading") },
                        suffix = { Text("mol%") },
                        placeholder = { Text("e.g. 1.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_simple_cat_loading"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = catAmount,
                            onValueChange = onCatAmountChange,
                            label = { Text("Catalyst Amount") },
                            placeholder = { Text("e.g. 10.0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_simple_cat_amount"),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        UnitDropdownSelector(
                            selectedLabel = catAmountUnit.label,
                            entries = CatalystAmountUnit.entries,
                            entryLabel = { it.label },
                            onSelect = onCatAmountUnitChange,
                            testTag = "btn_cat_unit"
                        )
                    }
                }
            }

            // Reaction Yield (%)
            OutlinedTextField(
                value = yieldPct,
                onValueChange = onYieldChange,
                label = { Text("Reaction Yield") },
                suffix = { Text("%") },
                placeholder = { Text("e.g. 95.0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_simple_yield"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // Reaction Time + Unit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = timeValue,
                    onValueChange = onTimeValueChange,
                    label = { Text("Reaction Time") },
                    placeholder = { Text("e.g. 24") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_simple_time_value"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                UnitDropdownSelector(
                    selectedLabel = timeUnit.label,
                    entries = TimeUnit.entries,
                    entryLabel = { it.label },
                    onSelect = onTimeUnitChange,
                    testTag = "btn_time_unit"
                )
            }
        }
    }
}

@Composable
private fun DetailedModeInputSection(
    substrateMass: String,
    substrateMassUnit: MassUnit,
    substrateMw: String,
    catalystMass: String,
    catalystMassUnit: MassUnit,
    catalystMw: String,
    catalystActivePct: String,
    productMode: ProductInputMode,
    productMass: String,
    productMassUnit: MassUnit,
    productMw: String,
    yieldPct: String,
    timeValue: String,
    timeUnit: TimeUnit,
    onSubstrateMassChange: (String) -> Unit,
    onSubstrateMassUnitChange: (MassUnit) -> Unit,
    onSubstrateMwChange: (String) -> Unit,
    onCatalystMassChange: (String) -> Unit,
    onCatalystMassUnitChange: (MassUnit) -> Unit,
    onCatalystMwChange: (String) -> Unit,
    onCatalystActivePctChange: (String) -> Unit,
    onProductModeChange: (ProductInputMode) -> Unit,
    onProductMassChange: (String) -> Unit,
    onProductMassUnitChange: (MassUnit) -> Unit,
    onProductMwChange: (String) -> Unit,
    onYieldPctChange: (String) -> Unit,
    onTimeValueChange: (String) -> Unit,
    onTimeUnitChange: (TimeUnit) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Substrate Section
            Text(
                text = "1. SUBSTRATE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.8.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = substrateMass,
                    onValueChange = onSubstrateMassChange,
                    label = { Text("Substrate Mass") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_detailed_sub_mass"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                UnitDropdownSelector(
                    selectedLabel = substrateMassUnit.label,
                    entries = MassUnit.entries,
                    entryLabel = { it.label },
                    onSelect = onSubstrateMassUnitChange,
                    testTag = "btn_detailed_sub_mass_unit"
                )
            }

            OutlinedTextField(
                value = substrateMw,
                onValueChange = onSubstrateMwChange,
                label = { Text("Substrate Molecular Weight") },
                suffix = { Text("g/mol") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_detailed_sub_mw"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            HorizontalDivider()

            // Catalyst Section
            Text(
                text = "2. CATALYST",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.8.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = catalystMass,
                    onValueChange = onCatalystMassChange,
                    label = { Text("Catalyst Mass") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_detailed_cat_mass"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                UnitDropdownSelector(
                    selectedLabel = catalystMassUnit.label,
                    entries = MassUnit.entries,
                    entryLabel = { it.label },
                    onSelect = onCatalystMassUnitChange,
                    testTag = "btn_detailed_cat_mass_unit"
                )
            }

            OutlinedTextField(
                value = catalystMw,
                onValueChange = onCatalystMwChange,
                label = { Text("Catalyst Molecular Weight") },
                suffix = { Text("g/mol") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_detailed_cat_mw"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = catalystActivePct,
                onValueChange = onCatalystActivePctChange,
                label = { Text("Active Metal / Site Content") },
                suffix = { Text("%") },
                placeholder = { Text("100") },
                supportingText = {
                    Text(
                        text = "100% for pure molecular catalysts; enter wt% for supported catalysts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_detailed_cat_active_pct"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            HorizontalDivider()

            // Product & Yield Section
            Text(
                text = "3. PRODUCT & REACTION TIME",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.8.sp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = productMode == ProductInputMode.YIELD_PERCENT,
                    onClick = { onProductModeChange(ProductInputMode.YIELD_PERCENT) },
                    label = {
                        Text(
                            text = "Direct Yield (%)",
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    leadingIcon = if (productMode == ProductInputMode.YIELD_PERCENT) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null
                )
                FilterChip(
                    selected = productMode == ProductInputMode.ISOLATED_MASS,
                    onClick = { onProductModeChange(ProductInputMode.ISOLATED_MASS) },
                    label = {
                        Text(
                            text = "Isolated Mass",
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    leadingIcon = if (productMode == ProductInputMode.ISOLATED_MASS) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null
                )
            }

            if (productMode == ProductInputMode.YIELD_PERCENT) {
                OutlinedTextField(
                    value = yieldPct,
                    onValueChange = onYieldPctChange,
                    label = { Text("Reaction Yield") },
                    suffix = { Text("%") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_detailed_yield"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = productMass,
                        onValueChange = onProductMassChange,
                        label = { Text("Product Isolated Mass") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_detailed_prod_mass"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    UnitDropdownSelector(
                        selectedLabel = productMassUnit.label,
                        entries = MassUnit.entries,
                        entryLabel = { it.label },
                        onSelect = onProductMassUnitChange,
                        testTag = "btn_detailed_prod_mass_unit"
                    )
                }

                OutlinedTextField(
                    value = productMw,
                    onValueChange = onProductMwChange,
                    label = { Text("Product Molecular Weight") },
                    suffix = { Text("g/mol") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_detailed_prod_mw"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = timeValue,
                    onValueChange = onTimeValueChange,
                    label = { Text("Reaction Time") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_detailed_time_value"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                UnitDropdownSelector(
                    selectedLabel = timeUnit.label,
                    entries = TimeUnit.entries,
                    entryLabel = { it.label },
                    onSelect = onTimeUnitChange,
                    testTag = "btn_detailed_time_unit"
                )
            }
        }
    }
}

@Composable
private fun PresetChipsRow(
    presets: List<TonTofPreset>,
    onSelectPreset: (TonTofPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "QUICK BENCHMARK PRESETS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.5.sp
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                SuggestionChip(
                    onClick = { onSelectPreset(preset) },
                    label = {
                        Text(
                            text = preset.name.split(",").firstOrNull()?.removePrefix("Detailed: ") ?: preset.name,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    icon = {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TonTofResultsDisplay(
    result: TonTofResult,
    selectedTofUnit: TofUnit,
    onSelectTofUnit: (TofUnit) -> Unit,
    onSendToSmartLabTab: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hero TON Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_ton_result"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "TURNOVER NUMBER (TON)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "Yield: ${String.format(java.util.Locale.US, "%.1f", result.yieldPct)}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = TonTofViewModel.formatSciOrDec(result.ton),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Black,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )

                Text(
                    text = "Total product molecules produced per active catalyst center across reaction lifetime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.90f)
                )
            }
        }

        // Highlighted TOF Card with Compact Segmented Unit Pill (h⁻¹ | min⁻¹ | s⁻¹)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("card_tof_result"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(MaterialTheme.colorScheme.secondary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "TURNOVER FREQUENCY (TOF)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tof_unit_segmented_row")
                ) {
                    TofUnit.entries.forEachIndexed { index, unit ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = TofUnit.entries.size),
                            selected = selectedTofUnit == unit,
                            onClick = { onSelectTofUnit(unit) },
                            icon = {},
                            modifier = Modifier.testTag("btn_tof_unit_${unit.name.lowercase()}")
                        ) {
                            Text(
                                text = unit.label,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selectedTofUnit == unit) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        }
                    }
                }

                val currentTofValue = when (selectedTofUnit) {
                    TofUnit.PER_HOUR -> result.tofPerHour
                    TofUnit.PER_MIN -> result.tofPerMin
                    TofUnit.PER_SEC -> result.tofPerSec
                }

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = TonTofViewModel.formatSciOrDec(currentTofValue),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Black,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = selectedTofUnit.label,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                // All-unit comparison readout
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "• ${TonTofViewModel.formatSciOrDec(result.tofPerHour)} h⁻¹",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (selectedTofUnit == TofUnit.PER_HOUR) FontWeight.Bold else FontWeight.Normal,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "• ${TonTofViewModel.formatSciOrDec(result.tofPerMin)} min⁻¹",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (selectedTofUnit == TofUnit.PER_MIN) FontWeight.Bold else FontWeight.Normal,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "• ${TonTofViewModel.formatSciOrDec(result.tofPerSec)} s⁻¹",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (selectedTofUnit == TofUnit.PER_SEC) FontWeight.Bold else FontWeight.Normal,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // Catalyst Loading & Substrate/Cat Ratio Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("card_loading_result"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "CATALYST LOADING",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${TonTofViewModel.formatSciOrDec(result.catLoadingMolPct)} mol%",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (result.catLoadingWtPct != null) {
                            "${TonTofViewModel.formatSciOrDec(result.catLoadingWtPct)} wt% total"
                        } else {
                            TonTofViewModel.formatMolarSmart(result.catalystMmol)
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f)
                    )
                }
            }

            val subCatRatio = if (result.catalystMmol > 0.0) result.substrateMmol / result.catalystMmol else 0.0
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("card_sc_ratio_result"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "SUBSTRATE / CAT RATIO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${TonTofViewModel.formatSciOrDec(subCatRatio)} : 1",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${TonTofViewModel.formatMolarSmart(result.substrateMmol)} : ${TonTofViewModel.formatMolarSmart(result.catalystMmol)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f)
                    )
                }
            }
        }

        // Additional Detailed Mode Metrics (Active Catalyst Moles & Catalyst wt%)
        if (result.isDetailedMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("card_active_cat_moles"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "ACTIVE CATALYST MOLES",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = TonTofViewModel.formatMolarSmart(result.catalystMmol),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (result.activeContentPct < 100.0) {
                                "${TonTofViewModel.formatSciOrDec(result.activeContentPct)} wt% active content"
                            } else {
                                "100% pure catalyst"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f)
                        )
                    }
                }

                Card(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("card_cat_wt_pct"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "CATALYST LOADING (wt%)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${TonTofViewModel.formatSciOrDec(result.catLoadingWtPct ?: 0.0)} wt%",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Mass cat / (sub + cat)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f)
                        )
                    }
                }
            }
        }

        // Send to Smart Lab Tab CTA
        FilledTonalButton(
            onClick = onSendToSmartLabTab,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_send_to_smart_lab_tab"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Send to Smart Lab Tab",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
