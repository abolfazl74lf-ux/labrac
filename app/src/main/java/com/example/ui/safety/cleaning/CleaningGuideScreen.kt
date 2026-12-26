package com.example.ui.safety.cleaning

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

private val PpePurpleBg = Color(0xFFF3EEFF)
private val PpePurpleBorder = Color(0xFFD8CCFF)
private val PpePurpleAccent = Color(0xFF6D28D9)
private val PpePurpleDark = Color(0xFF3B1A78)

private val RecipeTealBg = Color(0xFFEDF7F5)
private val RecipeTealBorder = Color(0xFFBCE0D9)
private val RecipeTealAccent = Color(0xFF1E6B5E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleaningGuideScreen(
    onBack: () -> Unit,
    viewModel: CleaningGuideViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Labware Cleaning Guide",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("cleaning_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.reset() },
                            modifier = Modifier.testTag("cleaning_reset_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reset")
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect audio guide for Labware Cleaning Guide
                            },
                            modifier = Modifier.testTag("cleaning_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        IconButton(
                            onClick = {
                                // TODO: Connect science info dialog/sheet for Labware Cleaning Guide
                            },
                            modifier = Modifier.testTag("cleaning_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind Labware Cleaning Guide"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .animateContentSize()
            ) {
                SelectionSection(
                    selectedResidue = uiState.selectedResidue,
                    selectedMaterial = uiState.selectedMaterial,
                    onResidueSelect = viewModel::selectResidue,
                    onMaterialSelect = viewModel::selectMaterial
                )

                uiState.currentProtocol?.let { protocol ->
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    key(protocol.residueType, protocol.labwareType) {
                        ProtocolSection(protocol = protocol)
                    }
                } ?: run {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "Select both Residue Type and Labware Material to generate a protocol.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        QuickReferenceCard()
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickReferenceCard() {
    var expanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cleaning_quick_reference_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expanded = !expanded },
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cleaning_quick_reference_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = "General Rules & Bath Recipes",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "General Rules & Bath Recipes",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (expanded) "Tap to collapse quick reference" else "Standard dilutions, drying temps & sheeting check",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    QuickReferenceSubSection(
                        title = "Standard Bath Dilutions",
                        items = listOf(
                            "2% Detergent: 20 mL/L phosphate-free detergent (~50°C)",
                            "10% HCl: 100 mL 12M HCl + 1 L DI water",
                            "7% ICP HNO₃: 2.5 L conc. HNO₃ + 31.5 L DI water",
                            "1% ICP-MS HNO₃: ~486 mL conc. HNO₃ + 33.5 L DI water",
                            "Base Bath: KOH in isopropanol / H₂O (borosilicate glass only)",
                            "Bleach Bath: 1 L detergent + 1.5 L bleach diluted to 30 L water",
                            "1:7 NH₄OH: 0.4 L conc. NH₄OH + 2.8 L RO water"
                        )
                    )

                    QuickReferenceSubSection(
                        title = "Drying Temperatures",
                        items = listOf(
                            "Borosilicate Glass: 110°C (105–120°C; remove plastics/seals)",
                            "Plasticware & Rubber Seals: ≤75°C max (or air dry)",
                            "Volumetric & LC-MS Glassware: Air dry only (never 110°C oven)"
                        )
                    )

                    QuickReferenceSubSection(
                        title = "Cleanliness Test",
                        items = listOf(
                            "Uniform water sheeting (zero beading/droplets) and final DI water rinse resistivity ≥17 MΩ·cm"
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickReferenceSubSection(
    title: String,
    items: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        items.forEach { item ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "•",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionSection(
    selectedResidue: ResidueType?,
    selectedMaterial: LabwareType?,
    onResidueSelect: (ResidueType) -> Unit,
    onMaterialSelect: (LabwareType) -> Unit
) {
    var residueDropdownExpanded by remember { mutableStateOf(false) }
    var materialDropdownExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ExposedDropdownMenuBox(
            expanded = residueDropdownExpanded,
            onExpandedChange = { residueDropdownExpanded = !residueDropdownExpanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = selectedResidue?.displayName ?: "Select Residue Type",
                onValueChange = {},
                readOnly = true,
                maxLines = 2,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = residueDropdownExpanded)
                },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                    .testTag("cleaning_residue_dropdown"),
                label = { Text("Residue / Contaminant") }
            )
            ExposedDropdownMenu(
                expanded = residueDropdownExpanded,
                onDismissRequest = { residueDropdownExpanded = false },
                modifier = Modifier.heightIn(max = 320.dp)
            ) {
                ResidueType.entries.forEach { residue ->
                    val isSelected = residue == selectedResidue
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = residue.displayName,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            residueDropdownExpanded = false
                            onResidueSelect(residue)
                        },
                        modifier = Modifier.testTag("cleaning_residue_option_${residue.name.lowercase()}")
                    )
                }
            }
        }

        ExposedDropdownMenuBox(
            expanded = materialDropdownExpanded,
            onExpandedChange = { materialDropdownExpanded = !materialDropdownExpanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = selectedMaterial?.displayName ?: "Select Labware Material",
                onValueChange = {},
                readOnly = true,
                maxLines = 2,
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = materialDropdownExpanded)
                },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
                    .testTag("cleaning_material_dropdown"),
                label = { Text("Labware Material") }
            )
            ExposedDropdownMenu(
                expanded = materialDropdownExpanded,
                onDismissRequest = { materialDropdownExpanded = false },
                modifier = Modifier.heightIn(max = 320.dp)
            ) {
                LabwareType.entries.forEach { material ->
                    val isSelected = material == selectedMaterial
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = material.displayName,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            materialDropdownExpanded = false
                            onMaterialSelect(material)
                        },
                        modifier = Modifier.testTag("cleaning_material_option_${material.name.lowercase()}")
                    )
                }
            }
        }
    }
}

@Composable
fun ProtocolSection(protocol: CleaningProtocol) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Purple-accented Required PPE & Safety Card
        val ppeItems = protocol.ppeAndSafety.ifEmpty { protocol.ppeRequirements }
        if (ppeItems.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = PpePurpleBg),
                border = BorderStroke(1.dp, PpePurpleBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cleaning_ppe_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.HealthAndSafety,
                            contentDescription = "Required PPE & Safety",
                            tint = PpePurpleAccent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Required PPE & Safety",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PpePurpleDark
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    ppeItems.forEach { ppe ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp),
                                tint = PpePurpleAccent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = ppe,
                                style = MaterialTheme.typography.bodyMedium,
                                color = PpePurpleDark
                            )
                        }
                    }
                }
            }
        }

        // 2. High-visibility Amber/Red Critical Warnings & Incompatibilities (right below PPE)
        val warningItems = protocol.criticalWarnings.ifEmpty {
            protocol.compatibilityWarning
                ?.split("\n\n")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
        }
        if (warningItems.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                ),
                border = BorderStroke(
                    width = 1.2.dp,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cleaning_critical_warnings_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Critical Warnings",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Critical Warnings & Incompatibilities",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    warningItems.forEach { warning ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 3.dp)
                        ) {
                            Text(
                                text = "•",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        // 3. Crucial Pre-Treatment (if applicable)
        protocol.preTreatment?.takeIf { it.isNotBlank() }?.let { preTreatment ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                border = BorderStroke(1.dp, Color(0xFFFFCC80)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cleaning_pretreatment_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = "Pre-treatment",
                            tint = Color(0xFFE65100)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Crucial Pre-Treatment",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE65100)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = preTreatment,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF424242)
                    )
                }
            }
        }

        // 4. Numbered Cleaning Procedure
        if (protocol.steps.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Cleaning Procedure",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                protocol.steps.forEachIndexed { index, step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${index + 1}",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                }
            }
        }

        // 5. Optional Compact Solution Preparation / Bath Recipe Card
        if (protocol.reagentRecipes.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = RecipeTealBg),
                border = BorderStroke(1.dp, RecipeTealBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cleaning_reagent_recipes_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Biotech,
                            contentDescription = "Solution Preparation",
                            tint = RecipeTealAccent
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Solution Preparation / Bath Recipe",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = RecipeTealAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    protocol.reagentRecipes.forEach { recipe ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 3.dp)
                        ) {
                            Text(
                                text = "•",
                                fontWeight = FontWeight.Bold,
                                color = RecipeTealAccent,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = recipe,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF1A3A35)
                            )
                        }
                    }
                }
            }
        }

        // 6. Drying & Cleanliness Check Card
        val dryingItems = protocol.dryingAndVerification.ifEmpty {
            protocol.rinseAndDry.takeIf { it.isNotBlank() }?.let(::listOf) ?: emptyList()
        }
        if (dryingItems.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cleaning_drying_verification_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.WaterDrop,
                            contentDescription = "Drying & Cleanliness Check",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Drying & Cleanliness Check",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    dryingItems.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 3.dp)
                        ) {
                            Text(
                                text = "•",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // 7. Waste Disposal Card
        if (protocol.wasteDisposal.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cleaning_waste_disposal_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Waste Disposal",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Waste Disposal",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    protocol.wasteDisposal.forEach { waste ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 3.dp)
                        ) {
                            Text(
                                text = "•",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = waste,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.navigationBarsPadding())
        Spacer(modifier = Modifier.height(16.dp))
    }
}
