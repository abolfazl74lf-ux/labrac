package com.example.ui.calculators.labtape

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch

/**
 * Model representing standalone lab tools available in the bottom sheet.
 */
data class StandaloneLabTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val testTag: String,
    val category: String = "Solutions"
)

val STANDALONE_LAB_TOOL_SECTIONS = listOf(
    "Solutions & pH",
    "Stoichiometry & Reactions",
    "Physical Chemistry & Optics",
    "Unit Conversion"
)

val STANDALONE_LAB_TOOLS = listOf(
    // 1. Solutions & pH (13 calculators)
    StandaloneLabTool(
        id = "molarity",
        title = "Molarity Calculator",
        subtitle = "Mass / (MW × Vol) → Molarity formula",
        route = "molarity_calculator?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_molarity",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "dilution",
        title = "Solution Dilution (C1V1 = C2V2)",
        subtitle = "Concentration & volume stock dilution",
        route = "solution_dilution?importMode=true",
        icon = Icons.Default.WaterDrop,
        testTag = "tool_item_dilution",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "species_conc",
        title = "Species Concentration",
        subtitle = "Liquid stock & solid salt preparation",
        route = "species_concentration?importMode=true",
        icon = Icons.Default.Biotech,
        testTag = "tool_item_species_conc",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "normality",
        title = "Normality Calculator",
        subtitle = "Equivalent weight & n-factor calculation",
        route = "normality?importMode=true",
        icon = Icons.Default.Scale,
        testTag = "tool_item_normality",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "concentration",
        title = "Concentration Converter",
        subtitle = "Convert M, mM, µM, g/L, mg/L, %, ppm",
        route = "concentration?importMode=true",
        icon = Icons.Default.Transform,
        testTag = "tool_item_concentration",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "ppm_molarity",
        title = "PPM to Molarity",
        subtitle = "Parts per million to molar concentration",
        route = "ppm_molarity?importMode=true",
        icon = Icons.Default.Transform,
        testTag = "tool_item_ppm_molarity",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "molality",
        title = "Molality Calculator",
        subtitle = "Moles of solute per kilogram solvent",
        route = "molality?importMode=true",
        icon = Icons.Default.Scale,
        testTag = "tool_item_molality",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "buffer_ph",
        title = "Buffer pH Calculator",
        subtitle = "Henderson-Hasselbalch buffer calculations",
        route = "buffer_ph?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_buffer_ph",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "target_ph_adjuster",
        title = "Target pH Adjuster",
        subtitle = "Calculate stock volume to reach target pH",
        route = "target_ph_adjuster?importMode=true",
        icon = Icons.Default.Colorize,
        testTag = "tool_item_target_ph_adjuster",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "ph_h_ion",
        title = "pH & H+ Ion Concentration",
        subtitle = "pH, pOH, [H+], and [OH-] calculations",
        route = "ph_h_ion?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_ph_h_ion",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "pka",
        title = "pKa Calculator",
        subtitle = "Acid dissociation constants Ka and pKa",
        route = "pka?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_pka",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "serial_dilution",
        title = "Serial Dilution Calculator",
        subtitle = "Geometric series & microplate dilution",
        route = "serial_dilution?importMode=true",
        icon = Icons.Default.Transform,
        testTag = "tool_item_serial_dilution",
        category = "Solutions & pH"
    ),
    StandaloneLabTool(
        id = "salt_dissolution",
        title = "Salt Formation & Dissolution",
        subtitle = "Stoichiometric neutralization & final salt concentration",
        route = "salt_dissolution?importMode=true",
        icon = com.example.ui.dashboard.SaltFormationDissolutionVectorIcon,
        testTag = "tool_item_salt_dissolution",
        category = "Solutions & pH"
    ),

    // 2. Stoichiometry & Reactions (8 calculators)
    StandaloneLabTool(
        id = "molar_mass",
        title = "Molar Mass Calculator",
        subtitle = "Formula weight & elemental breakdown",
        route = "molar_mass?importMode=true",
        icon = Icons.Default.Calculate,
        testTag = "tool_item_molar_mass",
        category = "Stoichiometry & Reactions"
    ),
    StandaloneLabTool(
        id = "universal_stoichiometry",
        title = "Universal Stoichiometry",
        subtitle = "Grams, moles, atoms stoichiometric conversion",
        route = "universal_stoichiometry?importMode=true",
        icon = Icons.Default.AutoMode,
        testTag = "tool_item_stoichiometry",
        category = "Stoichiometry & Reactions"
    ),
    StandaloneLabTool(
        id = "titration",
        title = "Titration Calculator",
        subtitle = "Equivalence point & neutralization volume",
        route = "titration?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_titration",
        category = "Stoichiometry & Reactions"
    ),
    StandaloneLabTool(
        id = "percent_yield",
        title = "Percent Yield Calculator",
        subtitle = "Theoretical yield & percent recovery",
        route = "percent_yield?importMode=true",
        icon = Icons.Default.Scale,
        testTag = "tool_item_percent_yield",
        category = "Stoichiometry & Reactions"
    ),
    StandaloneLabTool(
        id = "limiting_reactant",
        title = "Limiting Reactant Finder",
        subtitle = "Identify excess and limiting reagents",
        route = "percent_yield?importMode=true",
        icon = Icons.Default.Scale,
        testTag = "tool_item_limiting_reactant",
        category = "Stoichiometry & Reactions"
    ),
    StandaloneLabTool(
        id = "molar_mass_gas",
        title = "Molar Mass of Gas",
        subtitle = "Ideal gas law PV = nRT density and MW",
        route = "molar_mass_gas?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_molar_mass_gas",
        category = "Stoichiometry & Reactions"
    ),
    StandaloneLabTool(
        id = "atom_economy",
        title = "Atom Economy Calculator",
        subtitle = "Green chemistry atom utilization metric",
        route = "atom_economy?importMode=true",
        icon = Icons.Default.AutoMode,
        testTag = "tool_item_atom_economy",
        category = "Stoichiometry & Reactions"
    ),
    StandaloneLabTool(
        id = "ton_tof",
        title = "Catalyst TON & TOF",
        subtitle = "Turnover number and frequency",
        route = "ton_tof?importMode=true",
        icon = Icons.Default.AutoMode,
        testTag = "tool_item_ton_tof",
        category = "Stoichiometry & Reactions"
    ),

    // 3. Physical Chemistry & Optics (7 calculators)
    StandaloneLabTool(
        id = "beer_lambert",
        title = "Beer-Lambert Law",
        subtitle = "Absorbance, path length & molar extinction",
        route = "beer_lambert?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_beer_lambert",
        category = "Physical Chemistry & Optics"
    ),
    StandaloneLabTool(
        id = "thermodynamics",
        title = "Thermodynamics & Equilibrium",
        subtitle = "Gibbs free energy, enthalpy & entropy",
        route = "thermodynamics?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_thermodynamics",
        category = "Physical Chemistry & Optics"
    ),
    StandaloneLabTool(
        id = "colligative_properties",
        title = "Colligative Properties",
        subtitle = "Boiling elevation, freezing depression & osmosis",
        route = "colligative_properties?importMode=true",
        icon = Icons.Default.WaterDrop,
        testTag = "tool_item_colligative_properties",
        category = "Physical Chemistry & Optics"
    ),
    StandaloneLabTool(
        id = "electrochemistry",
        title = "Electrochemistry (Nernst)",
        subtitle = "Cell potential & redox equilibrium",
        route = "electrochemistry?importMode=true",
        icon = Icons.Default.AutoMode,
        testTag = "tool_item_electrochemistry",
        category = "Physical Chemistry & Optics"
    ),
    StandaloneLabTool(
        id = "real_gases",
        title = "Real Gases (Van der Waals)",
        subtitle = "Non-ideal gas compression factor",
        route = "real_gases?importMode=true",
        icon = Icons.Default.Science,
        testTag = "tool_item_real_gases",
        category = "Physical Chemistry & Optics"
    ),
    StandaloneLabTool(
        id = "kinetics_arrhenius",
        title = "Arrhenius Activation Energy",
        subtitle = "Temperature dependence of rate constant",
        route = "chemical_kinetics?importMode=true",
        icon = Icons.Default.AutoMode,
        testTag = "tool_item_kinetics_arrhenius",
        category = "Physical Chemistry & Optics"
    ),
    StandaloneLabTool(
        id = "chemical_kinetics",
        title = "Chemical Kinetics",
        subtitle = "Arrhenius equation, rate laws & half-life",
        route = "chemical_kinetics?importMode=true",
        icon = Icons.Default.AutoMode,
        testTag = "tool_item_chemical_kinetics",
        category = "Physical Chemistry & Optics"
    ),

    // 4. Unit Conversion (1 calculator)
    StandaloneLabTool(
        id = "unit_converter",
        title = "Scientific Unit Converter",
        subtitle = "Pressure, temperature, volume & energy units",
        route = "unit_converter?importMode=true",
        icon = Icons.Default.Transform,
        testTag = "tool_item_unit_converter",
        category = "Unit Conversion"
    )
)

/**
 * 100% Native Jetpack Compose implementation of the Smart Lab Tape Calculator.
 * Eliminates all WebView, HTML, JS, and CORS black screen issues.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartTapeCalculatorScreen(
    onBack: () -> Unit,
    tapeId: String? = null,
    stepLabel: String? = null,
    formula: String? = null,
    toolName: String? = null,
    paramsJson: String? = null,
    finalResult: String? = null,
    onNavigateToTool: ((String) -> Unit)? = null,
    navController: NavController? = null,
    savedStateHandle: SavedStateHandle? = null,
    viewModel: SmartTapeViewModel = viewModel(
        factory = SmartTapeViewModel.Factory(
            androidx.compose.ui.platform.LocalContext.current.applicationContext as Application,
            savedStateHandle ?: navController?.currentBackStackEntry?.savedStateHandle
        )
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedTapes by viewModel.savedTapes.collectAsStateWithLifecycle()
    val savedTapesSearchQuery by viewModel.savedTapesSearchQuery.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showToolsBottomSheet by remember { mutableStateOf(false) }

    // Initialize or load tape according to tapeId / formula import parameters
    LaunchedEffect(tapeId, stepLabel, formula) {
        if (!formula.isNullOrBlank()) {
            val label = stepLabel ?: toolName ?: "Calculation"
            viewModel.importFormulaStep(label, formula)
        } else if (!tapeId.isNullOrBlank() && tapeId != "new" && tapeId != "active") {
            viewModel.loadTapeById(tapeId)
        } else if (tapeId == "new") {
            if (viewModel.uiState.value.steps.isEmpty() && viewModel.uiState.value.currentInput.isEmpty()) {
                viewModel.newSession(notifyUser = false)
            }
        }
    }

    // Dialog states
    var showSavedTapesSheet by remember { mutableStateOf(false) }
    var showTitleEditDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showNewSessionConfirmDialog by remember { mutableStateOf(false) }
    var stepTitleEditingIndex by remember { mutableStateOf<Int?>(null) }

    // Intercept hardware back button
    BackHandler {
        if (uiState.activeStepId != null || uiState.activeStepIndex != null) {
            viewModel.cancelEditing()
        } else {
            onBack()
        }
    }

    val activeStep = uiState.steps.find { it.id == uiState.activeStepId }
    val activeExpressionLength = activeStep?.expression?.length ?: 0
    val activeStepIndex = remember(uiState.steps, uiState.activeStepId, uiState.activeStepIndex) {
        val found = uiState.steps.indexOfFirst { it.id == uiState.activeStepId }
        if (found >= 0) found else uiState.activeStepIndex
    }

    // Auto-scroll to ensure the active/editing card remains fully visible above the keypad
    LaunchedEffect(uiState.activeStepId, activeStepIndex, activeExpressionLength, uiState.steps.size) {
        val targetIndex = activeStepIndex ?: (uiState.steps.size - 1).takeIf { it >= 0 }
        if (targetIndex != null && targetIndex in uiState.steps.indices) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    // Show toast / snackbar messages
    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("smart_tape_calculator_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Smart Lab Tape",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = uiState.sessionTitle,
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
                        modifier = Modifier.testTag("smart_tape_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    var showOverflowMenu by remember { mutableStateOf(false) }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Audio Guide (?)
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Smart Lab Tape
                            },
                            modifier = Modifier.testTag("smart_tape_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }

                        // 2. Science Info (!)
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Smart Lab Tape
                            },
                            modifier = Modifier.testTag("smart_tape_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "About Smart Lab Tape"
                            )
                        }

                        // 3. Overflow 3-dot Menu (DropdownMenu)
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("smart_tape_overflow_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "More Options"
                                )
                            }

                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Save Session", color = MaterialTheme.colorScheme.onSurface) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Save,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.promptSaveTape()
                                    },
                                    modifier = Modifier.testTag("smart_tape_save_button")
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Saved Calculations Archive",
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showSavedTapesSheet = true
                                    },
                                    modifier = Modifier.testTag("smart_tape_archive_button")
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Share / Export Tape",
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.openExportDialog()
                                    },
                                    modifier = Modifier.testTag("smart_tape_export_button")
                                )

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                DropdownMenuItem(
                                    text = { Text("Edit Title", color = MaterialTheme.colorScheme.onSurface) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showTitleEditDialog = true
                                    },
                                    modifier = Modifier.testTag("smart_tape_edit_title_button")
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Load Stoichiometry Template",
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showNewSessionConfirmDialog = true
                                    },
                                    modifier = Modifier.testTag("smart_tape_new_session_button")
                                )

                                DropdownMenuItem(
                                    text = { Text("Clear All", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showClearConfirmDialog = true
                                    },
                                    modifier = Modifier.testTag("smart_tape_clear_all_button")
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Receipt Tape (Scrollable list of calculation steps)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (uiState.steps.isEmpty()) {
                    EmptyTapePlaceholder(
                        onStartSample = { viewModel.newSession() }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(
                            items = uiState.steps,
                            key = { _, step -> step.id }
                        ) { index, step ->
                            val isSelected = (step.id == uiState.activeStepId) || (uiState.activeStepIndex == index)
                            TapeStepCard(
                                step = step,
                                isSelected = isSelected,
                                onCardClick = { viewModel.selectStepForEditing(index) },
                                onVariableBadgeClick = { viewModel.appendToken(step.variableName) },
                                onDeleteClick = { viewModel.deleteStep(index) },
                                onUnitClick = { viewModel.openUnitPickerForStep(index) },
                                onEditTitleClick = { stepTitleEditingIndex = index }
                            )
                        }
                    }
                }
            }

            // Bottom Docked Panel: Active Formula Bar & Scientific Keypad
            BottomDockedKeypadPanel(
                uiState = uiState,
                onOpenTools = { showToolsBottomSheet = true },
                onTokenClick = { viewModel.appendToken(it) },
                onBackspaceClick = { viewModel.backspace() },
                onClearClick = { viewModel.clearInput() },
                onNegateClick = { viewModel.toggleNegate() },
                onCalculateClick = { viewModel.calculate() },
                onToggleKeypad = { viewModel.toggleKeypad() },
                onUnitPickerClick = { viewModel.openUnitPicker() },
                onConstantsPickerClick = { viewModel.openConstantsPicker() },
                onAnsClick = { viewModel.handleKeypadAns() },
                onCancelEdit = { viewModel.cancelEditing() }
            )
        }
    }

    // =========================================================================
    // Dialogs
    // =========================================================================

    // Standalone Chemistry Tools Modal Bottom Sheet
    if (showToolsBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showToolsBottomSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            dragHandle = {
                BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            }
        ) {
            LabToolsBottomSheetContent(
                onSelectTool = { route ->
                    showToolsBottomSheet = false
                    onNavigateToTool?.invoke(route)
                }
            )
        }
    }

    // Unit Picker Dialog
    if (uiState.showUnitPicker) {
        val editingStep = uiState.activeStepIndex?.takeIf { it in uiState.steps.indices }?.let { uiState.steps[it] }
            ?: uiState.activeStepId?.let { id -> uiState.steps.firstOrNull { it.id == id } }
        UnitPickerDialog(
            currentUnit = uiState.activeUnit,
            editingStepVariable = editingStep?.variableName,
            editingExistingUnit = editingStep?.unit?.takeIf { it.isNotBlank() && it != "none" },
            editingStepResult = editingStep?.result,
            onApplyUnit = { unit, convertValue -> viewModel.applyUnitChange(unit, convertValue) },
            onDismiss = { viewModel.closeUnitPicker() }
        )
    }

    // Constants Picker Dialog
    if (uiState.showConstantsPicker) {
        ConstantsPickerDialog(
            onConstantSelected = { constKey -> viewModel.insertConstant(constKey) },
            onDismiss = { viewModel.closeConstantsPicker() }
        )
    }

    // Export Dialog
    if (uiState.showExportDialog) {
        ExportTapeDialog(
            sessionTitle = uiState.sessionTitle,
            steps = uiState.steps,
            onDismiss = { viewModel.closeExportDialog() },
            onCopy = { text ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("Lab Tape Report", text)
                clipboard.setPrimaryClip(clip)
            }
        )
    }

    // 1. Save Calculation Tape Prompt Dialog
    if (uiState.showSaveTapeDialog) {
        var tapeTitleInput by remember(uiState.sessionTitle) { mutableStateOf(uiState.sessionTitle) }
        AlertDialog(
            onDismissRequest = { viewModel.dismissSavePrompt() },
            title = {
                Text(
                    "Save Calculation Tape",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Enter a title for this calculation session to save it to your lab archive:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = tapeTitleInput,
                        onValueChange = { tapeTitleInput = it },
                        singleLine = true,
                        label = { Text("Calculation Session Title") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_tape_title_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveCurrentTape(tapeTitleInput)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("save_tape_confirm_button")
                ) {
                    Text("Save to Archive", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissSavePrompt() }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    // Edit Session Title Dialog
    if (showTitleEditDialog) {
        var tempTitle by remember { mutableStateOf(uiState.sessionTitle) }
        AlertDialog(
            onDismissRequest = { showTitleEditDialog = false },
            title = { Text("Experiment Title", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                OutlinedTextField(
                    value = tempTitle,
                    onValueChange = { tempTitle = it },
                    singleLine = true,
                    label = { Text("Experiment title or note") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setSessionTitle(tempTitle)
                        showTitleEditDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTitleEditDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    // Edit Step Title Dialog
    stepTitleEditingIndex?.let { editIdx ->
        val step = uiState.steps.getOrNull(editIdx)
        if (step != null) {
            var stepTitleText by remember { mutableStateOf(step.title) }
            AlertDialog(
                onDismissRequest = { stepTitleEditingIndex = null },
                title = {
                    Text(
                        "Title for Step ${step.variableName}",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    OutlinedTextField(
                        value = stepTitleText,
                        onValueChange = { stepTitleText = it },
                        singleLine = true,
                        label = { Text("Step description (e.g. Molar Mass)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.updateStepTitle(editIdx, stepTitleText)
                            stepTitleEditingIndex = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Apply", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { stepTitleEditingIndex = null }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface
            )
        }
    }

    // Confirm Clear All Dialog
    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear Calculation Tape", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    "All current calculation steps will be cleared. Are you sure?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAll()
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Clear All", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    // Confirm New Session Dialog
    if (showNewSessionConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showNewSessionConfirmDialog = false },
            title = { Text("New Laboratory Session", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    "Start a fresh calculation session with the stoichiometry template?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.newSession()
                        showNewSessionConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Start New Session", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewSessionConfirmDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    // Saved Tapes Archive Panel
    if (showSavedTapesSheet) {
        SavedTapesPanel(
            savedTapes = savedTapes,
            searchQuery = savedTapesSearchQuery,
            onSearchQueryChange = { viewModel.setSavedTapesSearchQuery(it) },
            onLoadTape = { tape ->
                viewModel.loadSavedTape(tape)
                showSavedTapesSheet = false
            },
            onDeleteTape = { id -> viewModel.deleteSavedTape(id) },
            onDismiss = { showSavedTapesSheet = false }
        )
    }
}

/**
 * Calculation Step Card in the Tape.
 * Rendered as a standard, editable math formula row with variable badge, title,
 * expression, and evaluated result.
 */
@Composable
private fun TapeStepCard(
    step: TapeStep,
    isSelected: Boolean,
    onCardClick: () -> Unit,
    onVariableBadgeClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onUnitClick: () -> Unit,
    onEditTitleClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onCardClick() }
            .testTag("tape_step_card_${step.variableName}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.surfaceContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 8.dp, bottom = 14.dp, end = 6.dp)
        ) {
            // Header Row: Variable badge, Title, Unit badge, Active indicator, Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Variable badge (Click to insert token)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        )
                        .clickable { onVariableBadgeClick() }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = step.variableName,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        fontSize = 12.sp
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Active "LIVE EDITING" Pill if selected
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.tertiaryContainer)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.tertiary,
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "LIVE EDITING",
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                // Step Title (left badge already displays R{N}; strip legacy prefixes & hardcoded unit suffixes)
                val cleanedTitle = remember(step.title) {
                    if (step.title.isNotBlank()) TapeUnitConverter.cleanImportedStepTitle(step.title) else ""
                }
                val titleText = cleanedTitle.ifBlank { "Step" }
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (cleanedTitle.isNotEmpty()) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onEditTitleClick() }
                )

                // Unit Chip
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { onUnitClick() }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (step.unit != "none") step.unit else "No unit",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Delete button (full 48.dp touch target)
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("delete_step_${step.variableName}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Delete Step",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Expression line: LIVE in-place editing display with no line limits and natural wrapping
            val expressionDisplay = if (step.expression.isNotEmpty()) {
                step.expression
            } else if (isSelected) {
                "Type formula with keypad..."
            } else {
                "—"
            }

            Text(
                text = expressionDisplay,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontFeatureSettings = "tnum",
                    color = when {
                        step.expression.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
                        isSelected -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                ),
                maxLines = Int.MAX_VALUE,
                softWrap = true,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .testTag("tape_step_expression_${step.variableName}")
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Result line: Real-time evaluated result displayed dynamically inside the active card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "=",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Light,
                    modifier = Modifier.padding(end = 6.dp)
                )

                if (step.isValid) {
                    val formatted = step.resultFormatted
                    val displayResult = if (formatted.isNotEmpty() && formatted != "—") {
                        formatted
                    } else if (isSelected && step.expression.isNotEmpty()) {
                        "..."
                    } else {
                        "—"
                    }

                    Text(
                        text = displayResult,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            color = if (displayResult == "...") {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        ),
                        modifier = Modifier.testTag("tape_step_result_${step.variableName}")
                    )
                    if (step.unit != "none" && displayResult != "..." && displayResult != "—") {
                        Text(
                            text = " ${step.unit}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                        )
                    }
                } else {
                    Text(
                        text = if (isSelected) "..." else (step.errorMessage ?: "Calculation Error"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("tape_step_error_${step.variableName}")
                    )
                }
            }
        }
    }
}

/**
 * Bottom Docked Input Bar and Scientific Keypad.
 */
@Composable
private fun BottomDockedKeypadPanel(
    uiState: SmartTapeUiState,
    onOpenTools: () -> Unit,
    onTokenClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onClearClick: () -> Unit,
    onNegateClick: () -> Unit,
    onCalculateClick: () -> Unit,
    onToggleKeypad: () -> Unit,
    onUnitPickerClick: () -> Unit,
    onConstantsPickerClick: () -> Unit,
    onAnsClick: () -> Unit,
    onCancelEdit: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val colorScheme = MaterialTheme.colorScheme
    val keyNumBg = if (isDark) colorScheme.surfaceContainerHigh else colorScheme.surface
    val keyNumBorder = BorderStroke(0.75.dp, colorScheme.outlineVariant)
    val keyOpBg = colorScheme.secondaryContainer
    val keyFnBg = colorScheme.surfaceContainerHighest
    val keyAccentText = colorScheme.primary
    val keySecondaryText = colorScheme.onSecondaryContainer

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colorScheme.outlineVariant, thickness = 1.dp)

            // Simplified Indicator & Action Bar (Formula text display removed; handled in-place in active card)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isEditing = uiState.activeStepId != null || uiState.activeStepIndex != null
                val activeStep = uiState.steps.find { it.id == uiState.activeStepId }
                    ?: uiState.activeStepIndex?.let { uiState.steps.getOrNull(it) }

                // Simplified Indicator: Tag saying "Editing R1" (or "Editing R{n}" / "New Step R{n}")
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isEditing) colorScheme.tertiaryContainer else colorScheme.primaryContainer,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isEditing) colorScheme.tertiary else colorScheme.primary.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.testTag("tape_editing_indicator_tag")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isEditing) colorScheme.tertiary else colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val indicatorLabel = if (activeStep != null) {
                            "Editing ${activeStep.variableName}"
                        } else {
                            "New Step R${uiState.steps.size + 1}"
                        }
                        Text(
                            text = indicatorLabel,
                            color = if (isEditing) colorScheme.onTertiaryContainer else colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }

                if (isEditing) {
                    IconButton(
                        onClick = onCancelEdit,
                        modifier = Modifier.testTag("cancel_edit_indicator_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel Editing",
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Dedicated Tools Button (Flask icon)
                IconButton(
                    onClick = onOpenTools,
                    modifier = Modifier.testTag("smart_tape_tools_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = "Open Standalone Tools",
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Toggle keypad button
                IconButton(
                    onClick = onToggleKeypad,
                    modifier = Modifier.testTag("toggle_keypad_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isKeypadExpanded) {
                            Icons.Default.KeyboardArrowDown
                        } else {
                            Icons.Default.KeyboardArrowUp
                        },
                        contentDescription = "Toggle Keypad",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Scientific Keypad
            AnimatedVisibility(
                visible = uiState.isKeypadExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Row 1: Function Controls (Unit, Const, C, ⌫)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeypadButton(
                            text = "Unit",
                            subText = uiState.activeUnit.take(4),
                            bg = keyFnBg,
                            textColor = colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            onClick = onUnitPickerClick
                        )
                        KeypadButton(
                            text = "Const",
                            subText = "Values",
                            bg = keyFnBg,
                            textColor = colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            onClick = onConstantsPickerClick
                        )
                        KeypadButton(
                            text = "C",
                            subText = "Clear",
                            bg = colorScheme.errorContainer,
                            textColor = colorScheme.onErrorContainer,
                            subTextColor = colorScheme.onErrorContainer.copy(alpha = 0.8f),
                            modifier = Modifier.weight(1f),
                            onClick = onClearClick
                        )
                        KeypadButton(
                            text = "⌫",
                            bg = keyOpBg,
                            textColor = keyAccentText,
                            modifier = Modifier.weight(1f),
                            onClick = onBackspaceClick
                        )
                    }

                    // Row 2: Parentheses, Power, Sqrt, Division
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeypadButton(text = "(", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("(") })
                        KeypadButton(text = ")", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick(")") })
                        KeypadButton(text = "^", bg = keyOpBg, textColor = keySecondaryText, modifier = Modifier.weight(1f), onClick = { onTokenClick("^") })
                        KeypadButton(text = "√", bg = keyOpBg, textColor = keySecondaryText, modifier = Modifier.weight(1f), onClick = { onTokenClick("sqrt(") })
                        KeypadButton(text = "÷", bg = keyOpBg, textColor = keyAccentText, modifier = Modifier.weight(1f), onClick = { onTokenClick(" / ") })
                    }

                    // Row 3: 7, 8, 9, Multiply, Log
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeypadButton(text = "7", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("7") })
                        KeypadButton(text = "8", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("8") })
                        KeypadButton(text = "9", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("9") })
                        KeypadButton(text = "×", bg = keyOpBg, textColor = keyAccentText, modifier = Modifier.weight(1f), onClick = { onTokenClick(" * ") })
                        KeypadButton(text = "log", subText = "log10", bg = keyFnBg, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("log(") })
                    }

                    // Row 4: 4, 5, 6, Subtract, Ln
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeypadButton(text = "4", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("4") })
                        KeypadButton(text = "5", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("5") })
                        KeypadButton(text = "6", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("6") })
                        KeypadButton(text = "−", bg = keyOpBg, textColor = keyAccentText, modifier = Modifier.weight(1f), onClick = { onTokenClick(" - ") })
                        KeypadButton(text = "ln", subText = "loge", bg = keyFnBg, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("ln(") })
                    }

                    // Row 5: 1, 2, 3, Add, Previous Result (ANS)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeypadButton(text = "1", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("1") })
                        KeypadButton(text = "2", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("2") })
                        KeypadButton(text = "3", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("3") })
                        KeypadButton(text = "+", bg = keyOpBg, textColor = keyAccentText, modifier = Modifier.weight(1f), onClick = { onTokenClick(" + ") })
                        KeypadButton(text = "ANS", subText = "R_prev", bg = keyFnBg, textColor = keyAccentText, modifier = Modifier.weight(1f), onClick = onAnsClick)
                    }

                    // Row 6: 0, Dot, Negate, Equal (Calculate)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeypadButton(text = "0", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick("0") })
                        KeypadButton(text = ".", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = { onTokenClick(".") })
                        KeypadButton(text = "±", bg = keyNumBg, border = keyNumBorder, textColor = colorScheme.onSurface, modifier = Modifier.weight(1f), onClick = onNegateClick)
                        KeypadButton(
                            text = "= Calculate",
                            bg = colorScheme.primary,
                            textColor = colorScheme.onPrimary,
                            isPrimary = true,
                            modifier = Modifier.weight(2f),
                            onClick = onCalculateClick
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

/**
 * Reusable Keypad Button with standard 48dp minimum touch target.
 */
@Composable
private fun KeypadButton(
    text: String,
    modifier: Modifier = Modifier,
    subText: String? = null,
    bg: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    subTextColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    border: BorderStroke? = null,
    isPrimary: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = border,
        modifier = modifier.height(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = text,
                    fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.Medium,
                    fontSize = if (isPrimary) 15.sp else 16.sp,
                    color = textColor,
                    maxLines = 1
                )
                if (subText != null) {
                    Text(
                        text = subText,
                        fontSize = 9.sp,
                        color = if (isPrimary) textColor.copy(alpha = 0.8f) else subTextColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Placeholder when no calculations are present.
 */
@Composable
private fun EmptyTapePlaceholder(
    onStartSample: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Science,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "The calculation tape is empty",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Use the keypad below to write formulas and steps. Sequential results are accessible via R1, R2... in subsequent steps.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onStartSample,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text("Load Stoichiometry Template", fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Unit Selection ModalBottomSheet with wrapping FlowRow chips.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun UnitPickerDialog(
    currentUnit: String,
    editingStepVariable: String? = null,
    editingExistingUnit: String? = null,
    editingStepResult: Double? = null,
    onApplyUnit: (unit: String, convertValue: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingUnit by remember(currentUnit) { mutableStateOf(currentUnit) }
    var convertValue by remember(editingStepVariable, editingExistingUnit) { mutableStateOf(true) }

    val existingFamily = remember(editingExistingUnit) {
        TapeUnitConverter.findUnitFamily(editingExistingUnit)
    }
    val canConvertSelected = editingExistingUnit != null &&
        TapeUnitConverter.areUnitsCompatible(editingExistingUnit, pendingUnit)
    val convertedPreview = remember(editingStepResult, editingExistingUnit, pendingUnit, canConvertSelected) {
        if (canConvertSelected && editingStepResult != null) {
            TapeUnitConverter.convertValue(editingStepResult, editingExistingUnit, pendingUnit)
        } else {
            null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("unit_picker_bottom_sheet")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Select Laboratory Unit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (editingStepVariable != null) {
                            "Update unit for $editingStepVariable"
                        } else {
                            "Assign a unit badge to the active calculation step"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = {
                        if (editingExistingUnit != null && pendingUnit != editingExistingUnit) {
                            onApplyUnit(pendingUnit, convertValue)
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (editingExistingUnit != null && pendingUnit != editingExistingUnit) {
                            "Apply"
                        } else {
                            "Done"
                        },
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (existingFamily != null && editingExistingUnit != null) {
                val toggleLabel = if (canConvertSelected) {
                    "Convert value ($editingExistingUnit → $pendingUnit)"
                } else {
                    "Convert value when changing ${existingFamily.name.lowercase()} unit"
                }
                Surface(
                    onClick = { convertValue = !convertValue },
                    shape = RoundedCornerShape(12.dp),
                    color = if (convertValue) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (convertValue) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(bottom = 12.dp)
                        .testTag("unit_convert_toggle_chip")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (convertValue) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (convertValue) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Value conversion enabled",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = toggleLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (convertValue) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            val helperText = when {
                                canConvertSelected && convertValue && editingStepResult != null && convertedPreview != null ->
                                    "${formatTapePreviewValue(editingStepResult)} $editingExistingUnit → ${formatTapePreviewValue(convertedPreview)} $pendingUnit"
                                canConvertSelected && !convertValue ->
                                    "Unit label only — formula and number stay unchanged"
                                else ->
                                    if (convertValue) "ON · Automatically rescales formula & dependent steps" else "OFF · Changes unit badge only"
                            }
                            Text(
                                text = helperText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (convertValue) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(SmartTapeViewModel.UNIT_CATEGORIES) { (catName, units) ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = catName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            units.forEach { unit ->
                                val isSelected = pendingUnit == unit
                                Surface(
                                    onClick = {
                                        if (existingFamily != null && editingExistingUnit != null) {
                                            pendingUnit = unit
                                        } else {
                                            onApplyUnit(unit, false)
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = if (isSelected) {
                                        null
                                    } else {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = if (unit == "none") "No unit" else unit,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Constants Picker Dialog.
 */
@Composable
private fun ConstantsPickerDialog(
    onConstantSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val constantsList = listOf(
        Triple("NA", "Avogadro's Number", "6.022 × 10²³ mol⁻¹"),
        Triple("R_gas", "Gas Constant (L·atm)", "0.082057 L·atm/(mol·K)"),
        Triple("R_si", "Gas Constant (SI)", "8.31446 J/(mol·K)"),
        Triple("F_const", "Faraday Constant", "96485.33 C/mol"),
        Triple("h_const", "Planck Constant", "6.626 × 10⁻³⁴ J·s"),
        Triple("c_light", "Speed of Light", "2.998 × 10⁸ m/s"),
        Triple("pi", "Pi (π)", "3.14159265..."),
        Triple("e", "Euler's Number (e)", "2.71828182...")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Scientific Constants",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(constantsList.size) { idx ->
                    val (key, name, value) = constantsList[idx]
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onConstantSelected(key) },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = key,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.primary)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

/**
 * Export Tape Report Dialog.
 */
@Composable
private fun ExportTapeDialog(
    sessionTitle: String,
    steps: List<TapeStep>,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit
) {
    val reportText = remember(sessionTitle, steps) {
        buildString {
            appendLine("# Lab Calculation Tape Report: $sessionTitle")
            appendLine("--------------------------------------------")
            steps.forEachIndexed { idx, s ->
                appendLine("Step ${s.variableName}: ${s.title.ifEmpty { "Step " + (idx + 1) }}")
                appendLine("Formula: ${s.expression}")
                appendLine("Result: ${s.resultFormatted} ${if (s.unit != "none") s.unit else ""}")
                appendLine()
            }
            appendLine("Generated: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date())}")
        }
    }

    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Export Calculation Tape",
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = reportText,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCopy(reportText)
                    copied = true
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (copied) "Copied! ✓" else "Copy to Clipboard",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

/**
 * Clean ModalBottomSheet content displaying curated quantitative chemistry calculators
 * organized into 4 sections with a live search bar.
 */
@Composable
private fun LabToolsBottomSheetContent(
    onSelectTool: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val groupedTools = remember(searchQuery) {
        val q = searchQuery.trim()
        val filtered = if (q.isEmpty()) {
            STANDALONE_LAB_TOOLS
        } else {
            STANDALONE_LAB_TOOLS.filter { tool ->
                tool.title.contains(q, ignoreCase = true) ||
                    tool.subtitle.contains(q, ignoreCase = true) ||
                    tool.category.contains(q, ignoreCase = true)
            }
        }
        STANDALONE_LAB_TOOL_SECTIONS.mapNotNull { section ->
            val sectionTools = filtered.filter { it.category == section }
            if (sectionTools.isEmpty()) null else section to sectionTools
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 16.dp)
            .testTag("lab_tools_bottom_sheet")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Science,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Chemistry Tools & Calculators",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Calculate in standalone tool and import formula directly to Tape",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = "Search calculators...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search calculators",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .testTag("lab_tools_search_input")
        )

        if (groupedTools.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No matching calculators",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Try a different keyword like \"molarity\", \"pH\", or \"gas\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                groupedTools.forEach { (sectionTitle, tools) ->
                    item(key = "section_header_$sectionTitle") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${tools.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    items(items = tools, key = { it.id }) { tool ->
                        Surface(
                            onClick = { onSelectTool(tool.route) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(tool.testTag)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tool.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tool.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = tool.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
