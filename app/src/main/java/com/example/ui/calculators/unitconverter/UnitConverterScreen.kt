package com.example.ui.calculators.unitconverter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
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
import com.example.ui.components.ShareAction
import com.example.ui.components.UnitConverterTheoryContent
import com.example.ui.dashboard.DashboardViewModel
import com.example.ui.dashboard.LocalDashboardViewModel
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitConverterScreen(
    viewModel: UnitConverterViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((String, String) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") dashboardViewModel: DashboardViewModel = LocalDashboardViewModel.current
) {
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val converterMode by viewModel.converterMode.collectAsStateWithLifecycle()
    val fromUnit by viewModel.fromUnit.collectAsStateWithLifecycle()
    val toUnit by viewModel.toUnit.collectAsStateWithLifecycle()
    val inputValue by viewModel.inputValue.collectAsStateWithLifecycle()
    val convertedResult by viewModel.convertedResult.collectAsStateWithLifecycle()
    val baseUnitFormula by viewModel.baseUnitFormula.collectAsStateWithLifecycle()

    val multiUnitSetsByCategory by viewModel.multiUnitSetsByCategory.collectAsStateWithLifecycle()
    val selectedSetId by viewModel.selectedSetId.collectAsStateWithLifecycle()
    val activeUnitSymbol by viewModel.activeUnitSymbol.collectAsStateWithLifecycle()
    val multiUnitDisplayValues by viewModel.multiUnitDisplayValues.collectAsStateWithLifecycle()
    val multiUnitBaseReference by viewModel.multiUnitBaseReference.collectAsStateWithLifecycle()

    val categorySets = multiUnitSetsByCategory[selectedCategory.categoryName].orEmpty()
    val activeSet = categorySets.firstOrNull { it.id == selectedSetId } ?: categorySets.firstOrNull()

    var showTheorySheet by remember { mutableStateOf(false) }
    var showSetEditorSheet by remember { mutableStateOf(false) }
    var editingSet by remember { mutableStateOf<MultiUnitSet?>(null) }

    if (showTheorySheet) {
        ModalBottomSheet(onDismissRequest = { showTheorySheet = false }) {
            UnitConverterTheoryContent()
        }
    }

    if (showSetEditorSheet) {
        MultiUnitSetEditorSheet(
            category = selectedCategory,
            existingSet = editingSet,
            onDismiss = {
                showSetEditorSheet = false
                editingSet = null
            },
            onSave = { name, symbols ->
                val target = editingSet
                if (target == null) {
                    viewModel.createMultiUnitSet(name, symbols)
                } else {
                    viewModel.updateMultiUnitSet(target.id, name, symbols)
                }
                showSetEditorSheet = false
                editingSet = null
            },
            onDelete = if (editingSet != null) {
                { setId ->
                    viewModel.deleteMultiUnitSet(setId)
                    showSetEditorSheet = false
                    editingSet = null
                }
            } else null
        )
    }

    val shareText = remember(
        converterMode,
        selectedCategory,
        fromUnit,
        toUnit,
        inputValue,
        convertedResult,
        baseUnitFormula,
        activeSet,
        activeUnitSymbol,
        multiUnitDisplayValues,
        multiUnitBaseReference
    ) {
        viewModel.buildShareText()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Scientific Unit Converter",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("unit_converter_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (importMode) {
                            SmartLabTapeTopBarBadge()
                        }
                        ShareAction(text = shareText)

                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Scientific Unit Converter
                            },
                            modifier = Modifier.testTag("unit_converter_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }

                        IconButton(
                            onClick = { showTheorySheet = true },
                            modifier = Modifier.testTag("unit_converter_theory_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Theory"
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
                val options = remember(
                    converterMode,
                    inputValue,
                    fromUnit,
                    toUnit,
                    activeSet,
                    multiUnitDisplayValues,
                    selectedCategory
                ) {
                    buildList {
                        if (converterMode == UnitConverterMode.STANDARD) {
                            val parsed = inputValue.trim().toDoubleOrNull()
                            if (parsed != null && parsed.isFinite()) {
                                val converted = UnitConversionEngine.convert(parsed, fromUnit, toUnit)
                                if (converted.isFinite()) {
                                    add(
                                        TapeOutputOption(
                                            label = toUnit.symbol,
                                            expression = "$inputValue ${fromUnit.symbol} → ${toUnit.symbol}",
                                            value = converted,
                                            unit = toUnit.symbol
                                        )
                                    )
                                }
                            }
                        } else {
                            activeSet?.unitSymbols?.forEach { sym ->
                                val raw = multiUnitDisplayValues[sym]?.replace(",", "")?.trim()
                                val num = raw?.toDoubleOrNull()
                                if (num != null && num.isFinite()) {
                                    add(
                                        TapeOutputOption(
                                            label = sym,
                                            expression = "Converted to $sym (${selectedCategory.categoryName})",
                                            value = num,
                                            unit = sym
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                SmartLabTapeReturnBar(
                    options = options,
                    selectionKey = "${converterMode}_${selectedCategory.categoryName}_${toUnit.symbol}",
                    onReturn = { opt ->
                        returnTapeImportResult(navController, onSendToTape, opt.toImportResult())
                    }
                )
            }
        },
        containerColor = BackgroundLight
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (importMode) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SmartLabTapeModeBanner(
                            hint = "Convert any lab value and return the converted result with its exact target unit to Tape."
                        )
                    }
                }
            }
            // Category Selector: Horizontally scrollable tab row
            ScrollableTabRow(
                selectedTabIndex = viewModel.categories.indexOf(selectedCategory).coerceAtLeast(0),
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = PrimaryPurple,
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)) }
            ) {
                viewModel.categories.forEach { category ->
                    val isSelected = selectedCategory == category
                    Tab(
                        selected = isSelected,
                        onClick = { viewModel.selectCategory(category) },
                        text = {
                            Text(
                                text = category.categoryName,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp
                            )
                        },
                        modifier = Modifier.testTag("category_tab_${category.categoryName.lowercase().replace(" ", "_")}")
                    )
                }
            }

            // Mode Switcher: Standard | Multi-Unit
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unit_converter_mode_switcher")
                ) {
                    UnitConverterMode.entries.forEachIndexed { index, mode ->
                        val isSelected = converterMode == mode
                        SegmentedButton(
                            selected = isSelected,
                            onClick = { viewModel.setMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = UnitConverterMode.entries.size
                            ),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                activeContentColor = PrimaryPurple
                            ),
                            label = {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("converter_mode_tab_${mode.name.lowercase()}")
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Main Content Area
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (converterMode == UnitConverterMode.STANDARD) {
                    // Block 1: "From" (Input Value + Unit Dropdown)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("from_unit_card"),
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
                            Text(
                                text = "From",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = inputValue,
                                    onValueChange = { viewModel.setInputValue(it) },
                                    label = { Text("Value") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("input_value_field"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )

                                UnitDropdownSelector(
                                    selectedUnit = fromUnit,
                                    availableUnits = selectedCategory.units,
                                    onUnitSelected = { viewModel.setFromUnit(it) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "from_unit_dropdown"
                                )
                            }
                        }
                    }

                    // Swap IconButton (Circular, centered between the two blocks)
                    IconButton(
                        onClick = { viewModel.swapUnits() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(PrimaryPurple)
                            .testTag("swap_units_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = "Swap From and To units",
                            tint = Color.White
                        )
                    }

                    // Block 2: "To" (Read-only / Result + Unit Dropdown)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("to_unit_card"),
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
                            Text(
                                text = "To (Result)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryPurple
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(BackgroundLight)
                                        .testTag("converted_result_surface"),
                                    color = BackgroundLight,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = convertedResult.ifEmpty { "0" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = TextDark,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1
                                        )
                                    }
                                }

                                UnitDropdownSelector(
                                    selectedUnit = toUnit,
                                    availableUnits = selectedCategory.units,
                                    onUnitSelected = { viewModel.setToUnit(it) },
                                    modifier = Modifier.weight(1f),
                                    testTag = "to_unit_dropdown"
                                )
                            }
                        }
                    }

                    // Summary / Base unit conversion indicator card
                    if (baseUnitFormula.isNotEmpty() && convertedResult.isNotEmpty() && convertedResult != "Invalid input") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Base Unit Reference",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryPurple
                                )
                                Text(
                                    text = "$inputValue ${fromUnit.symbol} = $convertedResult ${toUnit.symbol}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextDark
                                )
                                Text(
                                    text = baseUnitFormula,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    MultiUnitConverterSection(
                        category = selectedCategory,
                        sets = categorySets,
                        activeSet = activeSet,
                        activeUnitSymbol = activeUnitSymbol,
                        displayValues = multiUnitDisplayValues,
                        baseReference = multiUnitBaseReference,
                        onSelectSet = { viewModel.selectMultiUnitSet(it) },
                        onInputChanged = { symbol, value -> viewModel.onMultiUnitInputChanged(symbol, value) },
                        onCreateSetClick = {
                            editingSet = null
                            showSetEditorSheet = true
                        },
                        onEditSetClick = { set ->
                            editingSet = set
                            showSetEditorSheet = true
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnitDropdownSelector(
    selectedUnit: ConversionUnit,
    availableUnits: List<ConversionUnit>,
    onUnitSelected: (ConversionUnit) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "unit_dropdown"
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedCard(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag(testTag),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = selectedUnit.symbol,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )
                    Text(
                        text = selectedUnit.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Select unit",
                    tint = PrimaryPurple
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .widthIn(min = 200.dp, max = 280.dp)
                .testTag("${testTag}_menu")
        ) {
            availableUnits.forEach { unit ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = "${unit.name} (${unit.symbol})",
                                fontWeight = if (unit == selectedUnit) FontWeight.Bold else FontWeight.Normal,
                                color = if (unit == selectedUnit) PrimaryPurple else TextDark
                            )
                        }
                    },
                    onClick = {
                        onUnitSelected(unit)
                        expanded = false
                    },
                    modifier = Modifier.testTag("${testTag}_item_${unit.symbol}")
                )
            }
        }
    }
}
