package com.example.ui.calculators.equationbalancer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import kotlinx.coroutines.launch

private val QUICK_INSERT_SYMBOLS = listOf(
    "→" to " -> ",
    "+" to " + ",
    "(s)" to "(s)",
    "(l)" to "(l)",
    "(g)" to "(g)",
    "(aq)" to "(aq)",
    "⁺" to "⁺",
    "²⁺" to "²⁺",
    "⁻" to "⁻",
    "²⁻" to "²⁻",
    "(" to "(",
    ")" to ")"
)

private val ARROW_CONDITION_CHIPS = listOf(
    "" to "None",
    "Δ" to "Δ",
    "hν" to "hν",
    "cat." to "cat.",
    "H⁺" to "H⁺",
    "OH⁻" to "OH⁻",
    "aq" to "aq"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChemicalEquationBalancerScreen(
    viewModel: ChemicalEquationBalancerViewModel,
    onBack: () -> Unit,
    onSendToPercentYield: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showAudioGuide by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }
    var exportSheetState by remember { mutableStateOf<Pair<ReactionExportPayload, ReactionExportScope>?>(null) }

    fun copyToClipboard(text: String, label: String) {
        clipboardManager.setText(AnnotatedString(text))
        scope.launch {
            snackbarHostState.showSnackbar("Copied $label to clipboard", duration = SnackbarDuration.Short)
        }
    }

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    fun buildCurrentBalancedPayload(): ReactionExportPayload? {
        if (!state.isBalanced || state.reactants.isEmpty()) return null
        return ReactionExportPayload(
            title = "Balanced Chemical Equation",
            reactants = state.reactants.map {
                SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
            },
            products = state.products.map {
                SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
            },
            arrow = state.arrow,
            conditionText = state.arrowCondition,
            ionicResult = state.ionicResult,
            unicodeText = state.balancedUnicode,
            latexText = state.balancedLatex
        )
    }

    fun openTopBarExport() {
        if (selectedTabIndex == 1) {
            val alg = state.algebraState.result
            if (alg != null && alg.isSuccess) {
                exportSheetState = ReactionExportPayload(
                    title = "Net Combined Reaction",
                    reactants = alg.netReactants,
                    products = alg.netProducts,
                    arrow = alg.arrow,
                    algebraResult = alg,
                    unicodeText = alg.netEquationUnicode,
                    latexText = alg.netEquationLatex
                ) to ReactionExportScope.FULL_DERIVATION
            } else {
                showMessage("Enter a valid reaction derivation to export.")
            }
        } else {
            val payload = buildCurrentBalancedPayload()
            if (payload != null) {
                val defaultScope = if (state.ionicResult?.isApplicable == true) {
                    ReactionExportScope.MOLECULAR_AND_IONIC
                } else {
                    ReactionExportScope.EQUATION_ONLY
                }
                exportSheetState = payload to defaultScope
            } else {
                showMessage("Balance a valid equation first to export.")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Equation Balancer",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Balance, Ionic Forms & Reaction Algebra",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { openTopBarExport() },
                            modifier = Modifier.testTag("export_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Export or Share Equation",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showAudioGuide = true },
                            modifier = Modifier.testTag("audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Info",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Clean 2-Tab Bar
            PrimaryTabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = { Text("Balance & Ionic", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.testTag("tab_balance_ionic")
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = { Text("Reaction Algebra", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.testTag("tab_reaction_algebra")
                )
            }

            if (selectedTabIndex == 0) {
                BalanceAndIonicTabContent(
                    state = state,
                    viewModel = viewModel,
                    onHideKeyboard = { keyboardController?.hide() },
                    onCopyText = ::copyToClipboard,
                    onOpenExport = { payload, defaultScope ->
                        exportSheetState = payload to defaultScope
                    },
                    onSendToPercentYield = onSendToPercentYield
                )
            } else {
                ReactionAlgebraTab(
                    algebraState = state.algebraState,
                    viewModel = viewModel,
                    onCopyText = ::copyToClipboard,
                    onExportDerivation = { payload ->
                        exportSheetState = payload to ReactionExportScope.FULL_DERIVATION
                    }
                )
            }
        }
    }

    if (showAudioGuide) {
        AudioGuidePlaceholderSheet(
            toolName = "Chemical Equation Balancer",
            title = "Audio Guide — Chemical Equation Balancer",
            onDismiss = { showAudioGuide = false }
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Balancing, Ionic Equations & Hess's Law",
            onDismiss = { showScienceSheet = false },
            sections = listOf(
                "Mass & Charge Conservation" to
                    "Balanced equations enforce a homogeneous linear system A·x = 0 using exact BigInteger rational Gaussian elimination. Whenever ions or electrons are present, a dedicated net charge row ensures total reactant charge equals total product charge.",
                "Complete & Net Ionic Equations" to
                    "Strong acids, strong bases, and soluble ionic salts (evaluated via standard aqueous solubility rules) dissociate completely in (aq). Unchanged spectator ions are canceled and remaining coefficients are reduced by their GCD.",
                "Hess's Law & Equilibrium Coupling" to
                    "Because enthalpy (ΔH) is a state function, adding scaled or reversed steps yields ΔH_net = Σ(cᵢ·ΔHᵢ) after canceling intermediates. Similarly, equilibrium constants combine multiplicatively as K_net = Π(Kᵢ^cᵢ)."
            )
        )
    }

    exportSheetState?.let { (payload, initialScope) ->
        ReactionExportSheet(
            payload = payload,
            initialScope = initialScope,
            onCopyText = ::copyToClipboard,
            onShowMessage = ::showMessage,
            onDismiss = { exportSheetState = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BalanceAndIonicTabContent(
    state: BalancerUiState,
    viewModel: ChemicalEquationBalancerViewModel,
    onHideKeyboard: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onOpenExport: (ReactionExportPayload, ReactionExportScope) -> Unit,
    onSendToPercentYield: (() -> Unit)?
) {
    var isCustomCondition by remember { mutableStateOf(false) }

    val rTerms = remember(state.reactants) {
        state.reactants.map {
            SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
        }
    }
    val pTerms = remember(state.products) {
        state.products.map {
            SpeciesTerm(it.formula, it.coefficient.toDouble(), it.state, it.charge, it.formula == "e" && it.charge == -1)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 36.dp)
    ) {
        // Sample Reactions Carousel
        item {
            Text(
                text = "SAMPLE REACTIONS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(viewModel.presets) { preset ->
                    FilterChip(
                        selected = state.inputEquation == preset.rawEquation,
                        onClick = { viewModel.selectPreset(preset) },
                        label = { Text(preset.name, maxLines = 1, softWrap = false, fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        modifier = Modifier.testTag("preset_${preset.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")}")
                    )
                }
            }
        }

        // Equation Input Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "UNBALANCED EQUATION",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.8.sp
                    )

                    OutlinedTextField(
                        value = state.inputEquation,
                        onValueChange = { viewModel.onEquationChanged(it) },
                        label = { Text("Reactants → Products") },
                        placeholder = { Text("e.g. MnO4- + Fe2+ + H+ -> Mn2+ + Fe3+ + H2O") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("equation_input_field"),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onHideKeyboard() }),
                        trailingIcon = {
                            if (state.inputEquation.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onEquationChanged("") }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear equation")
                                }
                            }
                        }
                    )

                    // Fixed horizontally scrollable non-wrapping Insert: toolbar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Insert:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("insert_symbols_row")
                        ) {
                            items(QUICK_INSERT_SYMBOLS) { (display, insertValue) ->
                                SuggestionChip(
                                    onClick = { viewModel.onEquationChanged(state.inputEquation + insertValue) },
                                    label = {
                                        Text(
                                            text = display,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    modifier = Modifier.testTag("insert_chip_$display")
                                )
                            }
                        }
                    }

                    // Optional compact Arrow Condition selector
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Arrow:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(ARROW_CONDITION_CHIPS) { (value, label) ->
                                val selected = !isCustomCondition && state.arrowCondition == value
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        isCustomCondition = false
                                        viewModel.onArrowConditionChanged(value)
                                    },
                                    label = { Text(label, maxLines = 1, softWrap = false, fontSize = 12.sp) }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = isCustomCondition,
                                    onClick = { isCustomCondition = true },
                                    label = { Text("Custom", maxLines = 1, softWrap = false, fontSize = 12.sp) }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = isCustomCondition) {
                        OutlinedTextField(
                            value = state.arrowCondition,
                            onValueChange = { viewModel.onArrowConditionChanged(it) },
                            label = { Text("Custom arrow condition (e.g. 250 °C, Pt)") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Error or Balanced Results
        if (state.errorMessage != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = state.errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else if (state.isBalanced && state.balancedEquation.isNotBlank()) {
            // Hero Publication-Style Balanced Equation Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("balanced_equation_card"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "BALANCED EQUATION",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            if (state.hasIonicSpecies) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = ReactionTypographyColors.productCoefficient().copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "Mass + Charge",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ReactionTypographyColors.productCoefficient(),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ChemicalEquationDisplay(
                                reactants = rTerms,
                                products = pTerms,
                                arrow = state.arrow,
                                conditionText = state.arrowCondition,
                                fontSize = 20.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)
                            )
                        }

                        // Quick actions
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TextButton(
                                onClick = { onCopyText(state.balancedUnicode, "Unicode Equation") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Copy Unicode", maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                            TextButton(
                                onClick = { onCopyText(state.balancedLatex, "LaTeX (\\ce{...})") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Copy LaTeX", maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                            TextButton(
                                onClick = {
                                    onOpenExport(
                                        ReactionExportPayload(
                                            title = "Balanced Chemical Equation",
                                            reactants = rTerms,
                                            products = pTerms,
                                            arrow = state.arrow,
                                            conditionText = state.arrowCondition,
                                            ionicResult = state.ionicResult,
                                            unicodeText = state.balancedUnicode,
                                            latexText = state.balancedLatex
                                        ),
                                        ReactionExportScope.EQUATION_ONLY
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Export HD PNG", maxLines = 1, softWrap = false, fontSize = 12.sp)
                            }
                            if (onSendToPercentYield != null) {
                                TextButton(
                                    onClick = onSendToPercentYield,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Percent Yield", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Ionic Equation Forms Card
            state.ionicResult?.let { ionic ->
                item {
                    IonicFormsCard(
                        ionic = ionic,
                        conditionText = state.arrowCondition,
                        onCopyText = onCopyText,
                        onExportIonicPng = {
                            onOpenExport(
                                ReactionExportPayload(
                                    title = "Molecular & Ionic Equations",
                                    reactants = ionic.molecularWithStatesReactants,
                                    products = ionic.molecularWithStatesProducts,
                                    arrow = ionic.arrow,
                                    conditionText = state.arrowCondition,
                                    ionicResult = ionic,
                                    unicodeText = ionic.netIonicUnicode,
                                    latexText = ionic.netIonicLatex
                                ),
                                ReactionExportScope.MOLECULAR_AND_IONIC
                            )
                        }
                    )
                }
            }

            // Stoichiometric Coefficients Breakdown
            item {
                val reactantColor = ReactionTypographyColors.reactantCoefficient()
                val productColor = ReactionTypographyColors.productCoefficient()

                Text(
                    text = "STOICHIOMETRIC COEFFICIENTS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Reactants",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = reactantColor
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            state.reactants.forEach { r ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = buildBalancedSpeciesAnnotatedString(
                                            species = r,
                                            showCoefficient = false,
                                            formulaColor = MaterialTheme.colorScheme.onSurface,
                                            stateColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            baseFontSize = 14.sp
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${r.coefficient} mol",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = reactantColor
                                    )
                                }
                            }
                        }
                    }

                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Products",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = productColor
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            state.products.forEach { p ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = buildBalancedSpeciesAnnotatedString(
                                            species = p,
                                            showCoefficient = false,
                                            formulaColor = MaterialTheme.colorScheme.onSurface,
                                            stateColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            baseFontSize = 14.sp
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${p.coefficient} mol",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = productColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Atom & Charge Conservation Audit Table
            item {
                val auditEntries = state.conservationAudit.ifEmpty {
                    state.elementChecks.map {
                        ConservationAuditEntry(it.element, it.reactantAtoms, it.productAtoms, it.isBalanced, false)
                    }
                }
                val balBg = ReactionTypographyColors.exothermicContainer()
                val balFg = ReactionTypographyColors.exothermicContent()

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (state.hasIonicSpecies) "ATOM & CHARGE CONSERVATION AUDIT" else "ELEMENT ATOM CONSERVATION AUDIT",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 0.7.sp
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Species", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            Text("Reactants", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            Text("Products", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            Text("Status", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.width(74.dp))
                        }

                        auditEntries.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (entry.isCharge) {
                                            Modifier.background(
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                                RoundedCornerShape(8.dp)
                                            )
                                        } else Modifier
                                    )
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = entry.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.isCharge) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (entry.isCharge) entry.reactantDisplay else "${entry.reactantDisplay} atoms",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = if (entry.isCharge) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (entry.isCharge) entry.productDisplay else "${entry.productDisplay} atoms",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = if (entry.isCharge) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (entry.isBalanced) balBg else MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.width(74.dp)
                                ) {
                                    Text(
                                        text = if (entry.isBalanced) "Balanced" else "Mismatch",
                                        color = if (entry.isBalanced) balFg else MaterialTheme.colorScheme.onErrorContainer,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 3.dp, horizontal = 4.dp)
                                    )
                                }
                            }
                            if (idx < auditEntries.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IonicFormsCard(
    ionic: IonicEquationResult,
    conditionText: String,
    onCopyText: (String, String) -> Unit,
    onExportIonicPng: () -> Unit
) {
    if (!ionic.isApplicable) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = ionic.reasonIfNotApplicable ?: "Non-ionic / molecular reaction — no aqueous electrolyte dissociation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val spectatorIonKeys = remember(ionic.spectatorIons) {
        ionic.spectatorIons.map { it.ionKey }.toSet()
    }
    val productAccent = ReactionTypographyColors.productCoefficient()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ionic_forms_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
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
                Text(
                    text = "IONIC EQUATION FORMS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    letterSpacing = 0.8.sp
                )
                OutlinedButton(
                    onClick = onExportIonicPng,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ionic_export_png_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Export PNG", maxLines = 1, softWrap = false, fontSize = 12.sp)
                }
            }

            // 1. Complete Ionic Equation with tinted spectator ions
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "Complete Ionic Equation",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                ChemicalEquationDisplay(
                    reactants = ionic.completeIonicReactants,
                    products = ionic.completeIonicProducts,
                    arrow = ionic.arrow,
                    conditionText = conditionText,
                    fontSize = 16.sp,
                    spectatorIonKeys = spectatorIonKeys,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            // 2. Spectator Ions chip row
            if (ionic.spectatorIons.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Spectator Ions:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    ionic.spectatorIons.forEach { sp ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ReactionTypographyColors.spectatorTint()
                        ) {
                            Text(
                                text = buildSpeciesAnnotatedString(
                                    term = sp,
                                    showCoefficient = false,
                                    formulaColor = ReactionTypographyColors.spectatorText(),
                                    stateColor = ReactionTypographyColors.spectatorText(),
                                    baseFontSize = 14.sp
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 3. Highlighted Net Ionic Box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = productAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.5.dp, productAccent.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "NET IONIC EQUATION",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = productAccent,
                            letterSpacing = 0.8.sp
                        )
                        Row {
                            IconButton(
                                onClick = { onCopyText(ionic.netIonicUnicode, "Net Ionic Equation") },
                                modifier = Modifier.testTag("net_ionic_copy_button")
                            ) {
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy Net Ionic Equation",
                                    tint = productAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onExportIonicPng,
                                modifier = Modifier.testTag("net_ionic_export_button")
                            ) {
                                Icon(
                                    Icons.Default.Image,
                                    contentDescription = "Export Ionic PNG",
                                    tint = productAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    ChemicalEquationDisplay(
                        reactants = ionic.netIonicReactants,
                        products = ionic.netIonicProducts,
                        arrow = ionic.arrow,
                        conditionText = "",
                        fontSize = 18.sp
                    )
                }
            }

            if (ionic.statesAutoInferred) {
                Text(
                    text = "States auto-inferred using aqueous solubility rules",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
