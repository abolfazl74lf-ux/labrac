package com.example.ui.calculators.pka

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.calculators.labtape.TapeOutputOption
import com.example.ui.calculators.labtape.returnTapeImportResult
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ShareAction
import com.example.ui.components.ToolScienceSheet
import java.util.Locale

// Dark slate results palette with vibrant cyan & emerald accents
private val SlateDark = Color(0xFF0F172A)
private val SlateCard = Color(0xFF1E293B)
private val SlateSurface = Color(0xFF334155)
private val AccentCyan = Color(0xFF06B6D4)
private val AccentEmerald = Color(0xFF10B981)
private val AccentBlue = Color(0xFF38BDF8)
private val AccentAmber = Color(0xFFFBBF24)
private val AccentRose = Color(0xFFF43F5E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PKaCalculatorScreen(
    viewModel: PKaViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val selectedMethod by viewModel.selectedMethod.collectAsStateWithLifecycle()
    val temperatureC by viewModel.temperatureC.collectAsStateWithLifecycle()
    val activeError by viewModel.activeError.collectAsStateWithLifecycle()
    val subMode by viewModel.potentiometricSubMode.collectAsStateWithLifecycle()
    val electrolyteType by viewModel.electrolyteType.collectAsStateWithLifecycle()
    val conductInputMode by viewModel.conductInputMode.collectAsStateWithLifecycle()
    val thermoInputMode by viewModel.thermoInputMode.collectAsStateWithLifecycle()
    val thermoEnergyUnit by viewModel.thermoEnergyUnit.collectAsStateWithLifecycle()

    // Collapsed by default so the workspace stays tight and scannable
    var isExplanationExpanded by remember { mutableStateOf(false) }
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    // Collect results
    val directPHResult by viewModel.directPHResult.collectAsStateWithLifecycle()
    val titrationResult by viewModel.titrationResult.collectAsStateWithLifecycle()
    val uvvisResult by viewModel.uvvisResult.collectAsStateWithLifecycle()
    val conductResult by viewModel.conductResult.collectAsStateWithLifecycle()
    val thermoResult by viewModel.thermoResult.collectAsStateWithLifecycle()

    val currentPkaKa: Pair<Double?, Double?> = when (selectedMethod) {
        PKaMethod.POTENTIOMETRIC -> {
            if (subMode == PotentiometricSubMode.DIRECT_EQUILIBRIUM) {
                Pair(directPHResult?.pKa, directPHResult?.Ka)
            } else {
                Pair(titrationResult?.pKa, titrationResult?.Ka)
            }
        }
        PKaMethod.SPECTROPHOTOMETRIC -> Pair(uvvisResult?.pKa, uvvisResult?.Ka)
        PKaMethod.CONDUCTOMETRIC -> Pair(conductResult?.pKa, conductResult?.Ka)
        PKaMethod.THERMODYNAMIC -> Pair(thermoResult?.pKa, thermoResult?.Ka)
    }

    val tapeOptions = remember(currentPkaKa, selectedMethod, subMode) {
        buildList {
            currentPkaKa.first?.takeIf { it.isFinite() }?.let { pkaVal ->
                add(TapeOutputOption("pKₐ", "${selectedMethod.title}: pKₐ", pkaVal, "pKa"))
            }
            currentPkaKa.second?.takeIf { it.isFinite() && it > 0.0 }?.let { kaVal ->
                add(TapeOutputOption("Kₐ", "10^(-pKₐ)", kaVal, "M"))
            }
        }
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
                                text = "pKa Calculator",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Potentiometric, UV-Vis, Conductometric & ΔG°",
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
                        modifier = Modifier.testTag("pka_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val shareSummary = buildString {
                            appendLine("LabRAC: pKa Calculator")
                            appendLine("Method: ${selectedMethod.title}")
                            appendLine("Temperature: $temperatureC °C")
                            currentPkaKa.first?.let { pKa ->
                                appendLine("Calculated pKₐ: ${String.format(Locale.US, "%.3f", pKa)}")
                            }
                            currentPkaKa.second?.let { Ka ->
                                appendLine("Calculated Kₐ: ${PKaDeterminationEngine.formatScientific(Ka)}")
                            }
                        }
                        ShareAction(text = shareSummary)

                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("pka_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("pka_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind pKa Determination"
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
            if (importMode || onSendToTape != null) {
                SmartLabTapeReturnBar(
                    options = tapeOptions,
                    selectionKey = selectedMethod to subMode,
                    onReturn = { opt ->
                        returnTapeImportResult(navController, onSendToTape, opt.toImportResult())
                    },
                    emptyHint = "Enter valid experimental data to determine pKₐ"
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (importMode) {
                    item {
                        SmartLabTapeModeBanner(
                            hint = "Determine pKₐ using any method below, then return pKₐ or Kₐ directly to Smart Lab Tape."
                        )
                    }
                }
                // Method Tab Selector (Material vector icons + crisp single-line labels)
                item {
                    MethodSegmentedTabs(
                        selectedMethod = selectedMethod,
                        onMethodSelected = { viewModel.selectMethod(it) }
                    )
                }

                // Temperature Controller Bar
                item {
                    TemperatureBar(
                        temperatureC = temperatureC,
                        onTempChanged = { viewModel.onTemperatureChanged(it) }
                    )
                }

                // Active Error Banner if any
                if (activeError != null) {
                    item {
                        ErrorBanner(message = activeError ?: "")
                    }
                }

                // Method-Specific Input Cards & Quick Presets
                item {
                    when (selectedMethod) {
                        PKaMethod.POTENTIOMETRIC -> PotentiometricSection(viewModel = viewModel)
                        PKaMethod.SPECTROPHOTOMETRIC -> UVVisSection(viewModel = viewModel)
                        PKaMethod.CONDUCTOMETRIC -> ConductometricSection(viewModel = viewModel)
                        PKaMethod.THERMODYNAMIC -> ThermodynamicSection(viewModel = viewModel)
                    }
                }

                // Primary Output Banner + Closest Literature Match + Live Speciation Curve
                item {
                    when (selectedMethod) {
                        PKaMethod.POTENTIOMETRIC -> {
                            if (subMode == PotentiometricSubMode.DIRECT_EQUILIBRIUM) {
                                directPHResult?.let { res ->
                                    val isBase = res.electrolyteType == ElectrolyteType.WEAK_BASE
                                    val metrics = buildList {
                                        if (isBase) {
                                            add("Dissociation Kb" to PKaDeterminationEngine.formatScientific(res.Kb))
                                            add("[OH⁻] Equilibrium" to "${PKaDeterminationEngine.formatScientific(res.ohConc)} M")
                                            add("Protonation Degree (α)" to "${String.format(Locale.US, "%.2f", res.ionizationDegreePct)} %")
                                        } else {
                                            add("Ionization Degree (α)" to "${String.format(Locale.US, "%.2f", res.ionizationDegreePct)} %")
                                            add("[H⁺] Equilibrium" to "${PKaDeterminationEngine.formatScientific(res.hConc)} M")
                                        }
                                        add("pKw (at T)" to String.format(Locale.US, "%.2f", res.pKw))
                                    }
                                    MethodResultCard(
                                        title = if (isBase) {
                                            "Equilibrium Results (Weak Base B)"
                                        } else {
                                            "Equilibrium Results (Weak Acid HA)"
                                        },
                                        pKa = res.pKa,
                                        Ka = res.Ka,
                                        pKb = res.pKb,
                                        primaryLabel = if (isBase) "Conjugate pKₐ (BH⁺)" else "Calculated pKₐ",
                                        secondaryLabel = if (isBase) "Conjugate Kₐ" else "Equilibrium Kₐ",
                                        conjugateRowLabel = if (isBase) {
                                            "Base pKb (−log₁₀ Kb):"
                                        } else {
                                            "Conjugate Base pKb (pKw − pKₐ):"
                                        },
                                        protonatedLabel = if (isBase) "BH⁺" else "HA",
                                        deprotonatedLabel = if (isBase) "B" else "A⁻",
                                        autoIonNotice = if (res.waterAutoionizationSignificant) {
                                            "Exact water autoionization charge balance applied"
                                        } else null,
                                        extraMetrics = metrics
                                    )
                                }
                            } else {
                                titrationResult?.let { res ->
                                    MethodResultCard(
                                        title = "Titration Half-Point Results",
                                        pKa = res.pKa,
                                        Ka = res.Ka,
                                        pKb = res.pKb,
                                        extraMetrics = listOf(
                                            "V (half-neutralization)" to "${String.format(Locale.US, "%.2f", res.halfVolume)} mL",
                                            "Equilibrium Condition" to "[HA] = [A⁻]",
                                            "pKw (at T)" to String.format(Locale.US, "%.2f", res.pKw)
                                        )
                                    )
                                }
                            }
                        }

                        PKaMethod.SPECTROPHOTOMETRIC -> {
                            uvvisResult?.let { res ->
                                MethodResultCard(
                                    title = "UV-Vis Spectrophotometric Results",
                                    pKa = res.pKa,
                                    Ka = res.Ka,
                                    pKb = res.pKb,
                                    extraMetrics = listOf(
                                        "Deprotonated Fraction (α)" to "${String.format(Locale.US, "%.2f", res.alphaPct)} %",
                                        "log₁₀([A⁻] / [HA])" to String.format(Locale.US, "%.3f", res.logRatio),
                                        "pKw (at T)" to String.format(Locale.US, "%.2f", res.pKw)
                                    )
                                )
                            }
                        }

                        PKaMethod.CONDUCTOMETRIC -> {
                            conductResult?.let { res ->
                                MethodResultCard(
                                    title = "Conductometric (Ostwald Law) Results",
                                    pKa = res.pKa,
                                    Ka = res.Ka,
                                    pKb = res.pKb,
                                    extraMetrics = listOf(
                                        "Degree of Dissociation (α)" to "${String.format(Locale.US, "%.4f", res.alpha)} (${String.format(Locale.US, "%.2f", res.dissociationPercent)}%)",
                                        "Molar Conductivity (Λₘ)" to "${String.format(Locale.US, "%.2f", res.molarConductivity)} S·cm²/mol",
                                        "pKw (at T)" to String.format(Locale.US, "%.2f", res.pKw)
                                    )
                                )
                            }
                        }

                        PKaMethod.THERMODYNAMIC -> {
                            thermoResult?.let { res ->
                                val displayDg = res.deltaGKj / thermoEnergyUnit.toKjPerMol
                                MethodResultCard(
                                    title = "Thermodynamic Equilibrium Results",
                                    pKa = res.pKa,
                                    Ka = res.Ka,
                                    pKb = res.pKb,
                                    extraMetrics = listOf(
                                        "Active ΔG°" to "${String.format(Locale.US, "%.2f", displayDg)} ${thermoEnergyUnit.label}",
                                        "Temperature (Kelvin)" to "${String.format(Locale.US, "%.2f", res.tKelvin)} K",
                                        "pKw (at T)" to String.format(Locale.US, "%.2f", res.pKw)
                                    )
                                )
                            }
                        }
                    }
                }

                // Collapsible Explanation & Formula Breakdown (collapsed by default)
                item {
                    CollapsibleExplanationCard(
                        isExpanded = isExplanationExpanded,
                        onToggle = { isExplanationExpanded = !isExplanationExpanded },
                        method = selectedMethod,
                        subMode = subMode,
                        electrolyteType = electrolyteType,
                        conductInputMode = conductInputMode,
                        thermoInputMode = thermoInputMode
                    )
                }

                // Reference Literature Benchmarks
                item {
                    ReferencePresetsCard(
                        onSelectPreset = { preset ->
                            Toast.makeText(
                                context,
                                "${preset.name} (${preset.formula}) — Lit. pKₐ ${preset.expectedPka}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "pKa Calculator",
            title = "Audio Guide — pKa Calculator",
            accentColor = AccentCyan,
            onDismiss = { showAudioGuideSheet = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind pKa Determination",
            accentColor = AccentCyan,
            placeholderText = "Detailed method derivations & literature citations",
            sections = PKA_SCIENCE_SECTIONS,
            onDismiss = { showScienceSheet = false }
        )
    }
}

// -------------------------------------------------------------
// Component: Method Tab Bar (Vector Icons + Clear Single-Line Labels)
// -------------------------------------------------------------
private fun PKaMethod.vectorIcon(): ImageVector = when (this) {
    PKaMethod.POTENTIOMETRIC -> Icons.Outlined.Science
    PKaMethod.SPECTROPHOTOMETRIC -> Icons.Outlined.ShowChart
    PKaMethod.CONDUCTOMETRIC -> Icons.Outlined.Bolt
    PKaMethod.THERMODYNAMIC -> Icons.Outlined.Thermostat
}

@Composable
private fun MethodSegmentedTabs(
    selectedMethod: PKaMethod,
    onMethodSelected: (PKaMethod) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pka_method_tabs")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PKaMethod.entries.forEach { method ->
                val isSelected = selectedMethod == method
                Surface(
                    onClick = { onMethodSelected(method) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) SlateDark else Color.Transparent,
                    contentColor = if (isSelected) AccentCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 54.dp)
                        .testTag("pka_tab_${method.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = method.vectorIcon(),
                            contentDescription = null,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = method.tabLabel,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// Component: Temperature Bar
// -------------------------------------------------------------
@Composable
private fun TemperatureBar(
    temperatureC: String,
    onTempChanged: (String) -> Unit
) {
    val tempNum = temperatureC.trim().replace(',', '.').toDoubleOrNull() ?: 25.0
    val (_, pKw) = PKaDeterminationEngine.getKwAtTemperature(tempNum)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SlateCard,
        border = BorderStroke(1.dp, SlateSurface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Thermostat,
                    contentDescription = null,
                    tint = AccentCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Cell Temperature:",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = temperatureC,
                    onValueChange = onTempChanged,
                    modifier = Modifier
                        .width(72.dp)
                        .testTag("pka_temperature_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Spacer(Modifier.width(4.dp))
                Text("°C", color = Color(0xFF94A3B8), fontSize = 12.sp)
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SlateSurface
                ) {
                    Text(
                        text = String.format(Locale.US, "pKw=%.2f", pKw),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentEmerald,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                            .testTag("pka_temperature_pkw_badge")
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// Error Banner
// -------------------------------------------------------------
@Composable
private fun ErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = AccentRose.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, AccentRose.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pka_error_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = AccentRose,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = message,
                color = AccentRose,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
            )
        }
    }
}

// -------------------------------------------------------------
// Compact Segmented Toggle Helper
// -------------------------------------------------------------
@Composable
private fun <T> CompactSegmentedToggle(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Surface(
                    onClick = { onSelect(option) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) SlateCard else Color.Transparent,
                    contentColor = if (isSelected) AccentCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = labelOf(option),
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// Tab 1: Potentiometric / pH Section
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PotentiometricSection(viewModel: PKaViewModel) {
    val subMode by viewModel.potentiometricSubMode.collectAsStateWithLifecycle()
    val electrolyteType by viewModel.electrolyteType.collectAsStateWithLifecycle()
    val directConc by viewModel.directConc.collectAsStateWithLifecycle()
    val directConcUnit by viewModel.directConcUnit.collectAsStateWithLifecycle()
    val directPH by viewModel.directPH.collectAsStateWithLifecycle()
    val vEquiv by viewModel.vEquiv.collectAsStateWithLifecycle()
    val halfVPH by viewModel.halfVPH.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Sub-mode pills: Direct vs Titration Half-Point
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subMode == PotentiometricSubMode.DIRECT_EQUILIBRIUM,
                onClick = {
                    viewModel.potentiometricSubMode.value = PotentiometricSubMode.DIRECT_EQUILIBRIUM
                    viewModel.recalculate()
                },
                label = {
                    Text(
                        text = "Direct pH & C₀",
                        maxLines = 1,
                        softWrap = false
                    )
                },
                leadingIcon = { Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            )
            FilterChip(
                selected = subMode == PotentiometricSubMode.TITRATION_HALF_POINT,
                onClick = {
                    viewModel.potentiometricSubMode.value = PotentiometricSubMode.TITRATION_HALF_POINT
                    viewModel.recalculate()
                },
                label = {
                    Text(
                        text = "Titration Half-Point",
                        maxLines = 1,
                        softWrap = false
                    )
                },
                leadingIcon = { Icon(Icons.Default.Timeline, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            )
        }

        if (subMode == PotentiometricSubMode.DIRECT_EQUILIBRIUM) {
            // Weak Acid (HA) vs Weak Base (B) toggle
            CompactSegmentedToggle(
                options = ElectrolyteType.entries,
                selected = electrolyteType,
                labelOf = { it.label },
                onSelect = { viewModel.selectElectrolyteType(it) },
                modifier = Modifier.testTag("pka_electrolyte_toggle")
            )

            // Quick Presets matching selected electrolyte
            Text(
                text = if (electrolyteType == ElectrolyteType.WEAK_ACID) {
                    "Standard Weak Acid Presets:"
                } else {
                    "Standard Weak Base Presets:"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (electrolyteType == ElectrolyteType.WEAK_ACID) {
                    item {
                        PresetChip(label = "Acetic Acid (0.1 M, pH 2.88)") {
                            viewModel.applyDirectPreset(0.1, 2.88, ElectrolyteType.WEAK_ACID)
                        }
                    }
                    item {
                        PresetChip(label = "Formic Acid (0.1 M, pH 2.38)") {
                            viewModel.applyDirectPreset(0.1, 2.38, ElectrolyteType.WEAK_ACID)
                        }
                    }
                    item {
                        PresetChip(label = "Benzoic Acid (0.01 M, pH 3.10)") {
                            viewModel.applyDirectPreset(0.01, 3.10, ElectrolyteType.WEAK_ACID)
                        }
                    }
                } else {
                    item {
                        PresetChip(label = "Ammonia NH₃ (0.1 M, pH 11.13)") {
                            viewModel.applyDirectPreset(0.1, 11.13, ElectrolyteType.WEAK_BASE)
                        }
                    }
                    item {
                        PresetChip(label = "Methylamine (0.01 M, pH 11.27)") {
                            viewModel.applyDirectPreset(0.01, 11.27, ElectrolyteType.WEAK_BASE)
                        }
                    }
                }
            }

            // Concentration input + Unit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = directConc,
                    onValueChange = {
                        viewModel.directConc.value = it
                        viewModel.recalculate()
                    },
                    label = { Text("Initial Concentration (C₀)") },
                    placeholder = { Text("0.1") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )

                var unitExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = unitExpanded,
                    onExpandedChange = { unitExpanded = it },
                    modifier = Modifier.width(96.dp)
                ) {
                    OutlinedTextField(
                        value = directConcUnit.label,
                        onValueChange = {},
                        readOnly = true,
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) },
                        modifier = Modifier.menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = unitExpanded,
                        onDismissRequest = { unitExpanded = false }
                    ) {
                        PKaConcUnit.entries.forEach { unit ->
                            DropdownMenuItem(
                                text = { Text(unit.label) },
                                onClick = {
                                    viewModel.directConcUnit.value = unit
                                    viewModel.recalculate()
                                    unitExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Measured pH
            OutlinedTextField(
                value = directPH,
                onValueChange = {
                    viewModel.directPH.value = it
                    viewModel.recalculate()
                },
                label = { Text("Measured Solution pH") },
                placeholder = { Text(if (electrolyteType == ElectrolyteType.WEAK_ACID) "e.g. 2.88" else "e.g. 11.13") },
                supportingText = {
                    Text(
                        text = if (electrolyteType == ElectrolyteType.WEAK_ACID) {
                            "Exact charge balance: Kₐ = [H⁺][A⁻] / (C₀ − [A⁻]), [A⁻] = [H⁺] − Kw/[H⁺]"
                        } else {
                            "Exact charge balance: Kb = [OH⁻][BH⁺] / (C₀ − [BH⁺]), pKₐ = pKw − pKb"
                        }
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            // Titration Half-Point mode
            Text(
                text = "Titration Benchmark Presets:",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    PresetChip(label = "Acetic Acid (Veq = 20 mL, pH 4.76)") {
                        viewModel.vEquiv.value = "20.0"
                        viewModel.halfVPH.value = "4.76"
                        viewModel.recalculate()
                    }
                }
                item {
                    PresetChip(label = "Aspirin (Veq = 15 mL, pH 3.49)") {
                        viewModel.vEquiv.value = "15.0"
                        viewModel.halfVPH.value = "3.49"
                        viewModel.recalculate()
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = vEquiv,
                    onValueChange = {
                        viewModel.vEquiv.value = it
                        viewModel.recalculate()
                    },
                    label = { Text("Equivalence Vol. (Veq)") },
                    placeholder = { Text("20.0") },
                    supportingText = { Text("in mL") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = halfVPH,
                    onValueChange = {
                        viewModel.halfVPH.value = it
                        viewModel.recalculate()
                    },
                    label = { Text("pH at Veq / 2") },
                    placeholder = { Text("4.76") },
                    supportingText = { Text("pKₐ = pH(Veq/2)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// -------------------------------------------------------------
// Tab 2: UV-Vis Spectrophotometric Section
// -------------------------------------------------------------
@Composable
private fun UVVisSection(viewModel: PKaViewModel) {
    val uvvisPH by viewModel.uvvisPH.collectAsStateWithLifecycle()
    val aHA by viewModel.uvvisAbsHA.collectAsStateWithLifecycle()
    val aAminus by viewModel.uvvisAbsAminus.collectAsStateWithLifecycle()
    val aInter by viewModel.uvvisAbsIntermediate.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "UV-Vis Experimental Presets:",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                PresetChip(label = "4-Nitrophenol (pH 7.00, A = 0.420)") {
                    viewModel.applyUVVisPreset(7.00, 0.020, 0.850, 0.420)
                }
            }
            item {
                PresetChip(label = "Phenol Red (pH 7.80, A = 0.650)") {
                    viewModel.applyUVVisPreset(7.80, 0.050, 1.200, 0.650)
                }
            }
            item {
                PresetChip(label = "Bromothymol Blue (pH 7.00, A = 0.615)") {
                    viewModel.applyUVVisPreset(7.00, 0.080, 1.150, 0.615)
                }
            }
            item {
                PresetChip(label = "Acidic λmax (A(HA) > A(A⁻))") {
                    viewModel.applyUVVisPreset(3.50, 0.920, 0.120, 0.520)
                }
            }
        }

        OutlinedTextField(
            value = uvvisPH,
            onValueChange = {
                viewModel.uvvisPH.value = it
                viewModel.recalculate()
            },
            label = { Text("Intermediate Buffer pH") },
            placeholder = { Text("7.00") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = aHA,
                onValueChange = {
                    viewModel.uvvisAbsHA.value = it
                    viewModel.recalculate()
                },
                label = { Text("A(HA) (Pure acid)") },
                placeholder = { Text("0.020") },
                supportingText = { Text("Low pH") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )

            OutlinedTextField(
                value = aAminus,
                onValueChange = {
                    viewModel.uvvisAbsAminus.value = it
                    viewModel.recalculate()
                },
                label = { Text("A(A⁻) (Pure base)") },
                placeholder = { Text("0.850") },
                supportingText = { Text("High pH") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = aInter,
            onValueChange = {
                viewModel.uvvisAbsIntermediate.value = it
                viewModel.recalculate()
            },
            label = { Text("A (Intermediate Absorbance)") },
            placeholder = { Text("0.420") },
            supportingText = { Text("Must lie strictly between A(HA) and A(A⁻) in either direction") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// -------------------------------------------------------------
// Tab 3: Conductometric Section
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConductometricSection(viewModel: PKaViewModel) {
    val conc by viewModel.conductConc.collectAsStateWithLifecycle()
    val concUnit by viewModel.conductConcUnit.collectAsStateWithLifecycle()
    val inputMode by viewModel.conductInputMode.collectAsStateWithLifecycle()
    val lm by viewModel.conductLambdaM.collectAsStateWithLifecycle()
    val kappa by viewModel.conductKappa.collectAsStateWithLifecycle()
    val kappaUnit by viewModel.conductKappaUnit.collectAsStateWithLifecycle()
    val l0 by viewModel.conductLambda0.collectAsStateWithLifecycle()
    val computedLambdaM by viewModel.computedLambdaM.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Conductometry Presets (Ostwald Dilution Law):",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                PresetChip(label = "Acetic Acid 0.01 M (Λₘ = 16.3, Λ₀ = 390.6)") {
                    viewModel.applyConductivityPreset(0.01, 16.3, 390.6)
                }
            }
            item {
                PresetChip(label = "Acetic Meter Reading (κ = 163 µS/cm)") {
                    viewModel.applyConductivityKappaPreset(0.01, 163.0, ConductivityMeterUnit.MICRO_S_CM, 390.6)
                }
            }
            item {
                PresetChip(label = "Chloroacetic Acid 0.01 M (Λₘ = 120.5)") {
                    viewModel.applyConductivityPreset(0.01, 120.5, 388.5)
                }
            }
        }

        // Input Mode Toggle: Enter Λₘ vs Enter κ (Meter Reading)
        CompactSegmentedToggle(
            options = ConductivityInputMode.entries,
            selected = inputMode,
            labelOf = { it.label },
            onSelect = { viewModel.selectConductInputMode(it) },
            modifier = Modifier.testTag("pka_conduct_mode_toggle")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = conc,
                onValueChange = {
                    viewModel.conductConc.value = it
                    viewModel.recalculate()
                },
                label = { Text("Molar Concentration (C)") },
                placeholder = { Text("0.01") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )

            var unitExpanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(
                expanded = unitExpanded,
                onExpandedChange = { unitExpanded = it },
                modifier = Modifier.width(96.dp)
            ) {
                OutlinedTextField(
                    value = concUnit.label,
                    onValueChange = {},
                    readOnly = true,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) },
                    modifier = Modifier.menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = unitExpanded,
                    onDismissRequest = { unitExpanded = false }
                ) {
                    PKaConcUnit.entries.forEach { unit ->
                        DropdownMenuItem(
                            text = { Text(unit.label) },
                            onClick = {
                                viewModel.conductConcUnit.value = unit
                                viewModel.recalculate()
                                unitExpanded = false
                            }
                        )
                    }
                }
            }
        }

        if (inputMode == ConductivityInputMode.MOLAR) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = lm,
                    onValueChange = {
                        viewModel.conductLambdaM.value = it
                        viewModel.recalculate()
                    },
                    label = { Text("Molar Cond. (Λₘ)") },
                    placeholder = { Text("16.3") },
                    supportingText = { Text("S·cm²/mol") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = l0,
                    onValueChange = {
                        viewModel.conductLambda0.value = it
                        viewModel.recalculate()
                    },
                    label = { Text("Limiting Cond. (Λ₀)") },
                    placeholder = { Text("390.6") },
                    supportingText = { Text("S·cm²/mol") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            // Raw conductivity meter reading κ + unit selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = kappa,
                    onValueChange = {
                        viewModel.conductKappa.value = it
                        viewModel.recalculate()
                    },
                    label = { Text("Conductivity (κ)") },
                    placeholder = { Text("163.0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pka_conduct_kappa_input")
                )

                var kappaUnitExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = kappaUnitExpanded,
                    onExpandedChange = { kappaUnitExpanded = it },
                    modifier = Modifier.width(114.dp)
                ) {
                    OutlinedTextField(
                        value = kappaUnit.label,
                        onValueChange = {},
                        readOnly = true,
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = kappaUnitExpanded) },
                        modifier = Modifier.menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = kappaUnitExpanded,
                        onDismissRequest = { kappaUnitExpanded = false }
                    ) {
                        ConductivityMeterUnit.entries.forEach { unit ->
                            DropdownMenuItem(
                                text = { Text(unit.label) },
                                onClick = {
                                    viewModel.selectConductKappaUnit(unit)
                                    kappaUnitExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Live computed Λₘ readout pill
            computedLambdaM?.let { lmVal ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AccentCyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pka_computed_lambda_m_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Computed Λₘ = 1000·κ / C",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format(Locale.US, "%.2f S·cm²/mol", lmVal),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF0E7490)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = l0,
                onValueChange = {
                    viewModel.conductLambda0.value = it
                    viewModel.recalculate()
                },
                label = { Text("Limiting Molar Conductivity (Λ₀)") },
                placeholder = { Text("390.6") },
                supportingText = { Text("in S·cm²/mol (e.g., 390.6 for acetic acid at 25 °C)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// -------------------------------------------------------------
// Tab 4: Thermodynamic Section
// -------------------------------------------------------------
@Composable
private fun ThermodynamicSection(viewModel: PKaViewModel) {
    val inputMode by viewModel.thermoInputMode.collectAsStateWithLifecycle()
    val energyUnit by viewModel.thermoEnergyUnit.collectAsStateWithLifecycle()
    val deltaG by viewModel.thermoDeltaG.collectAsStateWithLifecycle()
    val deltaH by viewModel.thermoDeltaH.collectAsStateWithLifecycle()
    val deltaS by viewModel.thermoDeltaS.collectAsStateWithLifecycle()
    val computedDgKj by viewModel.computedDeltaGKj.collectAsStateWithLifecycle()
    val tempC by viewModel.temperatureC.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Standard Gibbs Free Energy Presets (25°C):",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                PresetChip(label = "Acetic Acid (ΔG° = 27.15 kJ/mol)") {
                    viewModel.applyThermodynamicPreset(27.15, 25.0)
                }
            }
            item {
                PresetChip(label = "Acetic Acid (ΔH° & ΔS°)") {
                    viewModel.applyThermoEnthalpyPreset(-0.41, -92.4, 25.0)
                }
            }
            item {
                PresetChip(label = "Formic Acid (ΔG° = 21.41 kJ/mol)") {
                    viewModel.applyThermodynamicPreset(21.41, 25.0)
                }
            }
            item {
                PresetChip(label = "Benzoic Acid (ΔG° = 23.97 kJ/mol)") {
                    viewModel.applyThermodynamicPreset(23.97, 25.0)
                }
            }
            item {
                PresetChip(label = "Phenol (ΔG° = 56.80 kJ/mol)") {
                    viewModel.applyThermodynamicPreset(56.80, 25.0)
                }
            }
        }

        // Input Mode Toggle: Direct ΔG° vs From ΔH° & ΔS°
        CompactSegmentedToggle(
            options = ThermoInputMode.entries,
            selected = inputMode,
            labelOf = { it.label },
            onSelect = { viewModel.selectThermoInputMode(it) },
            modifier = Modifier.testTag("pka_thermo_mode_toggle")
        )

        // Energy Unit Selector: kJ/mol | kcal/mol
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Display unit:",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            EnergyUnit.entries.forEach { unit ->
                FilterChip(
                    selected = energyUnit == unit,
                    onClick = { viewModel.selectThermoEnergyUnit(unit) },
                    label = {
                        Text(
                            text = unit.label,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pka_thermo_unit_${unit.name.lowercase()}")
                )
            }
        }

        if (inputMode == ThermoInputMode.DIRECT_DG) {
            OutlinedTextField(
                value = deltaG,
                onValueChange = {
                    viewModel.thermoDeltaG.value = it
                    viewModel.recalculate()
                },
                label = { Text("Standard Gibbs Free Energy (ΔG°)") },
                placeholder = { Text(if (energyUnit == EnergyUnit.KJ_MOL) "27.15" else "6.49") },
                supportingText = {
                    Text("in ${energyUnit.label} (pKₐ = ΔG° / (2.303·R·T), 1 kcal = 4.184 kJ)")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = deltaH,
                    onValueChange = {
                        viewModel.thermoDeltaH.value = it
                        viewModel.recalculate()
                    },
                    label = { Text("Enthalpy (ΔH°)") },
                    placeholder = { Text("-0.41") },
                    supportingText = { Text("kJ/mol") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pka_thermo_dh_input")
                )

                OutlinedTextField(
                    value = deltaS,
                    onValueChange = {
                        viewModel.thermoDeltaS.value = it
                        viewModel.recalculate()
                    },
                    label = { Text("Entropy (ΔS°)") },
                    placeholder = { Text("-92.4") },
                    supportingText = { Text("J/(mol·K)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pka_thermo_ds_input")
                )
            }

            computedDgKj?.let { dgKj ->
                val displayed = dgKj / energyUnit.toKjPerMol
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AccentCyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pka_computed_dg_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ΔG° = ΔH° − T·ΔS° at $tempC °C",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format(Locale.US, "%.2f %s", displayed, energyUnit.label),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF0E7490)
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// Master Output Card: Dark Slate + Closest Ref Match + Live Speciation Chart
// -------------------------------------------------------------
@Composable
private fun MethodResultCard(
    title: String,
    pKa: Double,
    Ka: Double,
    pKb: Double,
    primaryLabel: String = "Calculated pKₐ",
    secondaryLabel: String = "Equilibrium Kₐ",
    conjugateRowLabel: String = "Conjugate Base pKb (pKw − pKₐ):",
    protonatedLabel: String = "HA",
    deprotonatedLabel: String = "A⁻",
    autoIonNotice: String? = null,
    extraMetrics: List<Pair<String, String>>
) {
    val context = LocalContext.current
    val closestRef = remember(pKa) { PKaDeterminationEngine.findClosestReference(pKa, maxDelta = 0.5) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SlateCard,
        border = BorderStroke(1.5.dp, AccentCyan.copy(alpha = 0.4f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pka_result_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.uppercase(Locale.US),
                    color = AccentCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val text = "pKa = ${String.format(Locale.US, "%.3f", pKa)}, Ka = ${PKaDeterminationEngine.formatScientific(Ka)}, pKb = ${String.format(Locale.US, "%.3f", pKb)}"
                        val clip = ClipData.newPlainText("pKa Output", text)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied pKₐ results to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("pka_copy_results_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy results",
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Primary pKₐ & Kₐ Highlights
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateDark,
                    border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = primaryLabel,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = String.format(Locale.US, "%.3f", pKa),
                            color = AccentEmerald,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("pka_value_readout")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateDark,
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = secondaryLabel,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = PKaDeterminationEngine.formatScientific(Ka),
                            color = AccentCyan,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Smart Closest Literature Match Chip
            closestRef?.let { ref ->
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AccentAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pka_closest_ref_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = AccentAmber,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Closest Ref: ${ref.name} (pKₐ ${ref.expectedPka})",
                            color = AccentAmber,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            autoIonNotice?.let { notice ->
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AccentEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = notice,
                        color = AccentEmerald,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Conjugate pKb Box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlateSurface.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conjugateRowLabel,
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = String.format(Locale.US, "%.3f", pKb),
                        color = AccentBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Extra metrics grid
            if (extraMetrics.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    extraMetrics.forEach { (lbl, valStr) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(lbl, color = Color(0xFF94A3B8), fontSize = 11.sp)
                            Text(valStr, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Live Speciation Distribution Curve (α₀ / α₁ vs pH)
            Spacer(Modifier.height(12.dp))
            PKaSpeciationChart(
                pKa = pKa,
                protonatedLabel = protonatedLabel,
                deprotonatedLabel = deprotonatedLabel
            )
        }
    }
}

// -------------------------------------------------------------
// Utility Chip
// -------------------------------------------------------------
@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
