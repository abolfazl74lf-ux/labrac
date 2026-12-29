package com.example.ui.calculators.physical.thermo

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeOutputOption
import com.example.ui.calculators.labtape.returnTapeImportResult
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThermodynamicsScreen(
    viewModel: ThermodynamicsViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((String, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(context) {
        viewModel.initialize(context)
        viewModel.consumeIncomingIsothermPoint()
        viewModel.consumeIncomingCalorimetryPayload()
    }

    val incomingIsotherm by com.example.ui.calculators.physical.thermal.ThermalKineticsBridge.isothermToVanTHoffPayload.collectAsStateWithLifecycle()
    LaunchedEffect(incomingIsotherm) {
        if (incomingIsotherm != null) {
            viewModel.initialize(context)
            viewModel.consumeIncomingIsothermPoint()
        }
    }

    val incomingCalorimetry by com.example.ui.calculators.physical.thermal.ThermalKineticsBridge.calorimetryToGibbsPayload.collectAsStateWithLifecycle()
    LaunchedEffect(incomingCalorimetry) {
        if (incomingCalorimetry != null) {
            viewModel.initialize(context)
            viewModel.consumeIncomingCalorimetryPayload()
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    val tabs = listOf("Gibbs ΔG(T)", "Keq & Q", "Van 't Hoff")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Thermodynamics & Equilibrium",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Gibbs Free Energy, Keq & Van 't Hoff",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("thermo_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (importMode) {
                            SmartLabTapeTopBarBadge(modifier = Modifier.padding(end = 2.dp))
                        }
                        IconButton(
                            onClick = {
                                val (subject, report) = ThermodynamicsEngine.buildShareReport(state)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, subject)
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Report"))
                            },
                            modifier = Modifier.testTag("thermo_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share Report"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Thermodynamics & Equilibrium
                                showAudioGuideSheet = true
                            },
                            modifier = Modifier.testTag("thermo_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Thermodynamics & Equilibrium
                                showScienceSheet = true
                            },
                            modifier = Modifier.testTag("thermo_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Info"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (importMode) {
                val eu = state.energyUnit
                val tu = state.tempUnit
                val options = remember(state) {
                    buildList {
                        when (state.selectedTab) {
                            0 -> {
                                state.gibbsResult?.let { g ->
                                    val dg = eu.fromKj(g.deltaGKj)
                                    add(TapeOutputOption("ΔG", "ΔH − T·ΔS", dg, eu.enthalpyLabel))
                                    g.crossoverTempK?.let { teq ->
                                        add(TapeOutputOption("Tₑq", "ΔH / ΔS", tu.fromKelvin(teq), tu.label))
                                    }
                                }
                            }
                            1 -> {
                                state.keqResult?.let { k ->
                                    if (k.keq.isFinite()) {
                                        add(TapeOutputOption("Kₑq", "exp(−ΔG°/RT)", k.keq, "none"))
                                    }
                                    add(TapeOutputOption("ΔG°", "−RT·ln(Kₑq)", eu.fromKj(k.deltaG0Kj), eu.enthalpyLabel))
                                    add(TapeOutputOption("pK", "−log₁₀(Kₑq)", k.pK, "none"))
                                    k.actualDeltaGKj?.let { dgAct ->
                                        add(TapeOutputOption("Actual ΔG", "ΔG° + RT·ln(Q)", eu.fromKj(dgAct), eu.enthalpyLabel))
                                    }
                                }
                            }
                            else -> {
                                when (state.vanTHoffMode) {
                                    VanTHoffMode.MULTI_POINT -> state.vanTHoffResult?.let { r ->
                                        add(TapeOutputOption("ΔH°", "Van 't Hoff slope", eu.fromKj(r.deltaHKj), eu.enthalpyLabel))
                                        add(TapeOutputOption("ΔS°", "Van 't Hoff intercept", eu.entropyFromJ(r.deltaSJ), eu.entropyLabel))
                                        add(TapeOutputOption("ΔG°(Tref)", "ΔH° − Tref·ΔS°", eu.fromKj(r.deltaGRefKj), eu.enthalpyLabel))
                                        add(TapeOutputOption("R²", "Van 't Hoff fit R²", r.rSquared, "none"))
                                    }
                                    VanTHoffMode.TWO_POINT -> when (state.twoPointSubMode) {
                                        VanTHoffTwoPointSubMode.PREDICT_K2 -> state.predictK2Result?.let { r ->
                                            if (r.k2.isFinite()) {
                                                add(TapeOutputOption("K₂", "Van 't Hoff K₂", r.k2, "none"))
                                            }
                                            if (r.foldChange.isFinite()) {
                                                add(TapeOutputOption("Fold K₂/K₁", "exp(ln K₂/K₁)", r.foldChange, "none"))
                                            }
                                        }
                                        VanTHoffTwoPointSubMode.SOLVE_DELTA_H -> state.twoPointSolveResult?.let { r ->
                                            add(TapeOutputOption("ΔH°", "2-pt Van 't Hoff ΔH°", eu.fromKj(r.deltaHKj), eu.enthalpyLabel))
                                            add(TapeOutputOption("ΔS°", "2-pt Van 't Hoff ΔS°", eu.entropyFromJ(r.deltaSJ), eu.entropyLabel))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                SmartLabTapeReturnBar(
                    options = options,
                    selectionKey = "${state.selectedTab}_${state.vanTHoffMode}_${state.twoPointSubMode}",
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
        ) {
            if (importMode) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SmartLabTapeModeBanner(
                        hint = "Compute ΔG, Keq, ΔH°, or ΔS° on any tab, pick an output below, and return it to Tape."
                    )
                }
            }
            PrimaryTabRow(
                selectedTabIndex = state.selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = state.selectedTab == index,
                        onClick = { viewModel.setSelectedTab(index) },
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (state.selectedTab == index) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("thermo_tab_$index")
                    )
                }
            }

            // Global Unit Toggle Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("thermo_energy_unit_toggle")
                    ) {
                        ThermoEnergyUnit.entries.forEachIndexed { idx, unit ->
                            SegmentedButton(
                                selected = state.energyUnit == unit,
                                onClick = { viewModel.setEnergyUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = ThermoEnergyUnit.entries.size
                                ),
                                label = {
                                    Text(
                                        text = unit.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }

                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .weight(0.75f)
                            .testTag("thermo_temp_unit_toggle")
                    ) {
                        ThermoTempUnit.entries.forEachIndexed { idx, unit ->
                            SegmentedButton(
                                selected = state.tempUnit == unit,
                                onClick = { viewModel.setTempUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = ThermoTempUnit.entries.size
                                ),
                                label = {
                                    Text(
                                        text = unit.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }
            }

            when (state.selectedTab) {
                0 -> GibbsTabContent(
                    state = state,
                    viewModel = viewModel,
                    onSendToKeq = {
                        if (viewModel.sendGibbsToKeqTab()) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Sent ΔG° & T to Keq & Q tab")
                            }
                        }
                    }
                )
                1 -> KeqAndQTabContent(
                    state = state,
                    viewModel = viewModel
                )
                else -> VanTHoffTabContent(
                    state = state,
                    viewModel = viewModel,
                    onSendMultiPointToGibbs = {
                        if (viewModel.sendVanTHoffToGibbsTab()) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Sent fitted ΔH° & ΔS° to Gibbs ΔG(T) tab")
                            }
                        }
                    },
                    onSendTwoPointToGibbs = {
                        if (viewModel.sendTwoPointToGibbsTab()) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Sent 2-point ΔH° & ΔS° to Gibbs ΔG(T) tab")
                            }
                        }
                    }
                )
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Thermodynamics & Equilibrium",
            onDismiss = { showAudioGuideSheet = false },
            subtitle = "Voice walkthrough for Gibbs ΔG(T), Keq & Van 't Hoff coming soon"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Thermodynamics & Equilibrium",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = listOf(
                "Gibbs Free Energy" to
                    "ΔG = ΔH − T·ΔS determines spontaneity at constant T and P. Crossover temperature Tₑq = ΔH / ΔS marks where ΔG = 0 when ΔH and ΔS share the same sign.",
                "Standard Equilibrium Constant" to
                    "ΔG° = −R·T·ln(Kₑq) links standard free energy to thermodynamic favorability. pK = −log₁₀(Kₑq) matches pKa/pKsp conventions.",
                "Non-Standard Reaction Quotient (Q)" to
                    "Under non-standard concentrations or pressures, ΔG = ΔG° + R·T·ln(Q). If Q < Kₑq, ΔG < 0 and the reaction shifts forward toward products.",
                "Van 't Hoff Analysis" to
                    "Plotting ln(Kₑq) vs. 1/T yields a line with slope −ΔH°/R and intercept ΔS°/R, letting you extract standard enthalpy and entropy across multiple temperatures."
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GibbsTabContent(
    state: ThermodynamicsUiState,
    viewModel: ThermodynamicsViewModel,
    onSendToKeq: () -> Unit
) {
    var showStepMath by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            state.gibbsImportBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryPurple.copy(alpha = 0.09f),
                    border = BorderStroke(1.dp, PrimaryPurple.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gibbs_calorimetry_import_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = PrimaryPurple,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.dismissGibbsImportBanner() },
                            modifier = Modifier.testTag("gibbs_import_banner_dismiss")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss import notice",
                                tint = PrimaryPurple
                            )
                        }
                    }
                }
            }
            // Presets Row + Reset chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThermoPresets.all.forEach { preset ->
                    SuggestionChip(
                        onClick = { viewModel.loadPreset(preset) },
                        label = {
                            Text(
                                text = preset.label,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier.testTag("thermo_preset_${preset.id}")
                    )
                }
                SuggestionChip(
                    onClick = { viewModel.resetGibbsTab() },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Reset") },
                    modifier = Modifier.testTag("thermo_gibbs_reset_chip")
                )
            }

            // Inputs Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Enthalpy, Entropy & Temperature",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = state.deltaHText,
                            onValueChange = viewModel::onDeltaHChanged,
                            label = { Text("ΔH (${state.energyUnit.enthalpyLabel})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("thermo_delta_h_input")
                        )
                        OutlinedTextField(
                            value = state.deltaSText,
                            onValueChange = viewModel::onDeltaSChanged,
                            label = { Text("ΔS (${state.energyUnit.entropyLabel})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("thermo_delta_s_input")
                        )
                    }
                    OutlinedTextField(
                        value = state.tempText,
                        onValueChange = viewModel::onTempChanged,
                        label = { Text("Temperature T (${state.tempUnit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("thermo_temp_input")
                    )
                }
            }

            val gibbs = state.gibbsResult
            if (gibbs == null) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.gibbsError ?: "Enter valid ΔH, ΔS, and Temperature.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF991B1B),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                val (statusBg, statusFg) = when (gibbs.spontaneity) {
                    SpontaneityStatus.SPONTANEOUS -> Color(0xFFDCFCE7) to ScienceEmerald
                    SpontaneityStatus.NON_SPONTANEOUS -> Color(0xFFFFE4E6) to Color(0xFFBE123C)
                    SpontaneityStatus.EQUILIBRIUM -> Color(0xFFFEF3C7) to Color(0xFFB45309)
                }
                val dGDisplay = state.energyUnit.fromKj(gibbs.deltaGKj)

                // Decluttered Hero Result Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.2.dp, statusFg.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("thermo_gibbs_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Gibbs Free Energy (ΔG)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${ThermodynamicsEngine.formatFixed(dGDisplay, 2)} ${state.energyUnit.enthalpyLabel}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusFg
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = statusBg
                            ) {
                                Text(
                                    text = gibbs.spontaneity.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PrimaryPurple.copy(alpha = 0.1f)
                            ) {
                                Text(
                                    text = gibbs.drivingForceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryPurple,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = BackgroundLight
                            ) {
                                Text(
                                    text = "Tₑq: ${gibbs.crossoverSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextDark,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Button(
                            onClick = onSendToKeq,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("send_gibbs_to_keq_button")
                        ) {
                            Text("Send ΔG° & T to Keq", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Collapsible Step-by-Step Math
                        CollapsibleStepMath(
                            expanded = showStepMath,
                            onToggle = { showStepMath = !showStepMath },
                            mathText = gibbs.stepByStepMath,
                            testTag = "gibbs_step_math_toggle"
                        )
                    }
                }

                // Live Interactive ΔG(T) Chart + Bidirectional Slider Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ΔG(T) vs. Temperature",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextDark
                            )
                            Text(
                                text = "ΔG (${state.energyUnit.enthalpyLabel})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        GibbsPlotCanvas(
                            result = gibbs,
                            energyUnit = state.energyUnit,
                            tempUnit = state.tempUnit
                        )

                        Text(
                            text = "Temperature (${state.tempUnit.label})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        val minRange = gibbs.plotMinTempK.toFloat()
                        val maxRange = gibbs.plotMaxTempK.toFloat().coerceAtLeast(minRange + 50f)
                        val sliderVal = gibbs.tempK.toFloat().coerceIn(minRange, maxRange)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Explore Temperature",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextDark
                            )
                            Text(
                                text = "${ThermodynamicsEngine.formatFixed(state.tempUnit.fromKelvin(gibbs.tempK), 1)} ${state.tempUnit.label}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple
                            )
                        }
                        Slider(
                            value = sliderVal,
                            onValueChange = viewModel::onTempSliderChanged,
                            valueRange = minRange..maxRange,
                            colors = SliderDefaults.colors(
                                thumbColor = PrimaryPurple,
                                activeTrackColor = PrimaryPurple
                            ),
                            modifier = Modifier.testTag("gibbs_temp_slider")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${ThermodynamicsEngine.formatFixed(state.tempUnit.fromKelvin(minRange.toDouble()), 0)} ${state.tempUnit.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${ThermodynamicsEngine.formatFixed(state.tempUnit.fromKelvin(maxRange.toDouble()), 0)} ${state.tempUnit.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeqAndQTabContent(
    state: ThermodynamicsUiState,
    viewModel: ThermodynamicsViewModel
) {
    var showStepMath by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mode selector + Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeqDirectionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.keqMode == mode,
                            onClick = { viewModel.setKeqMode(mode) },
                            label = { Text(mode.label, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("keq_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                TextButton(
                    onClick = viewModel::resetKeqTab,
                    modifier = Modifier.testTag("keq_reset_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }
            }

            // Inputs Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (state.keqMode == KeqDirectionMode.DELTA_G_TO_KEQ) {
                            "Standard Free Energy → Equilibrium Constant"
                        } else {
                            "Equilibrium Constant → Standard Free Energy"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )

                    if (state.keqMode == KeqDirectionMode.DELTA_G_TO_KEQ) {
                        OutlinedTextField(
                            value = state.inputDeltaGForKeq,
                            onValueChange = viewModel::onInputDeltaGForKeqChanged,
                            label = { Text("ΔG° (${state.energyUnit.enthalpyLabel})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("keq_deltag_input")
                        )
                    } else {
                        OutlinedTextField(
                            value = state.inputKeqText,
                            onValueChange = viewModel::onInputKeqChanged,
                            label = { Text("Equilibrium Constant Kₑq") },
                            placeholder = { Text("e.g., 1.8e-5 or 4.2e12") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("keq_value_input")
                        )
                    }

                    OutlinedTextField(
                        value = state.keqTempText,
                        onValueChange = viewModel::onKeqTempChanged,
                        label = { Text("Temperature T (${state.tempUnit.label})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("keq_temp_input")
                    )
                }
            }

            val res = state.keqResult
            if (res == null) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.keqError ?: "Enter valid inputs to calculate equilibrium.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF991B1B),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                val (badgeBg, badgeFg) = when {
                    res.lnKeq > 0.25 -> Color(0xFFDCFCE7) to ScienceEmerald
                    res.lnKeq < -0.25 -> Color(0xFFFFE4E6) to Color(0xFFBE123C)
                    else -> Color(0xFFEDE9FE) to PrimaryPurple
                }
                val dG0Disp = state.energyUnit.fromKj(res.deltaG0Kj)

                // Bidirectional Result Card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.2.dp, badgeFg.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("keq_result_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.keqMode == KeqDirectionMode.DELTA_G_TO_KEQ) "Equilibrium Constant (Kₑq)" else "Standard ΔG°",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (state.keqMode == KeqDirectionMode.DELTA_G_TO_KEQ) {
                                        ThermodynamicsEngine.formatScientificCompact(res.keq)
                                    } else {
                                        "${ThermodynamicsEngine.formatFixed(dG0Disp, 2)} ${state.energyUnit.enthalpyLabel}"
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = res.positionBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactStatTile("ln(Kₑq)", ThermodynamicsEngine.formatFixed(res.lnKeq, 3), Modifier.weight(1f))
                            CompactStatTile("pK", ThermodynamicsEngine.formatFixed(res.pK, 2), Modifier.weight(1f))
                            CompactStatTile(
                                label = if (state.keqMode == KeqDirectionMode.DELTA_G_TO_KEQ) "ΔG°" else "Kₑq",
                                value = if (state.keqMode == KeqDirectionMode.DELTA_G_TO_KEQ) {
                                    "${ThermodynamicsEngine.formatFixed(dG0Disp, 2)}"
                                } else {
                                    ThermodynamicsEngine.formatScientificCompact(res.keq)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Non-Standard Conditions Card (ΔG = ΔG° + RT ln Q)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reaction_quotient_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Non-Standard Conditions (ΔG = ΔG° + RT ln Q)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )

                        OutlinedTextField(
                            value = state.reactionQuotientText,
                            onValueChange = viewModel::onReactionQuotientChanged,
                            label = { Text("Reaction Quotient (Q)") },
                            placeholder = { Text("e.g., 0.01, 1, 100") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reaction_quotient_input")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("0.01", "1", "100").forEach { qPreset ->
                                SuggestionChip(
                                    onClick = { viewModel.onReactionQuotientChanged(qPreset) },
                                    label = { Text("Q = $qPreset") },
                                    modifier = Modifier.testTag("q_preset_$qPreset")
                                )
                            }
                        }

                        val actualDGKj = res.actualDeltaGKj
                        val dir = res.direction
                        if (actualDGKj != null && dir != null) {
                            val (dirBg, dirFg) = when (dir) {
                                ReactionDirection.FORWARD -> Color(0xFFDCFCE7) to ScienceEmerald
                                ReactionDirection.REVERSE -> Color(0xFFFFEDD5) to Color(0xFFC2410C)
                                ReactionDirection.EQUILIBRIUM -> Color(0xFFEDE9FE) to PrimaryPurple
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = dirBg,
                                border = BorderStroke(1.dp, dirFg.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reaction_direction_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = dir.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = dirFg
                                    )
                                    Text(
                                        text = "Actual ΔG = ${ThermodynamicsEngine.formatFixed(state.energyUnit.fromKj(actualDGKj), 2)} ${state.energyUnit.enthalpyLabel}" +
                                            "  (Q = ${ThermodynamicsEngine.formatScientificCompact(res.qValue ?: 0.0)} vs Kₑq = ${ThermodynamicsEngine.formatScientificCompact(res.keq)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = dirFg.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Collapsible Step-by-Step Math for Tab 2
                val combinedMath = buildString {
                    append(res.stepByStepMath)
                    res.qStepByStepMath?.let { qm ->
                        appendLine()
                        appendLine()
                        append(qm)
                    }
                }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        CollapsibleStepMath(
                            expanded = showStepMath,
                            onToggle = { showStepMath = !showStepMath },
                            mathText = combinedMath,
                            testTag = "keq_step_math_toggle"
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun CompactStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = BackgroundLight,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun CollapsibleStepMath(
    expanded: Boolean,
    onToggle: () -> Unit,
    mathText: String,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(vertical = 8.dp)
                .testTag(testTag),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (expanded) "Hide Step-by-Step Math" else "Show Step-by-Step Math",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryPurple
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = PrimaryPurple
            )
        }
        AnimatedVisibility(visible = expanded) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BackgroundLight,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = mathText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextDark,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
