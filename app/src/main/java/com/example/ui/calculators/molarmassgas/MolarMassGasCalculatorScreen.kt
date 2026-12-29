package com.example.ui.calculators.molarmassgas

import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.dashboard.LocalDashboardViewModel
import com.example.ui.theme.OutlineColor
import androidx.compose.ui.graphics.Color

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import com.example.ui.components.ShareAction

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.ui.calculators.labtape.SmartLabTapeModeBanner
import com.example.ui.calculators.labtape.SmartLabTapeReturnBar
import com.example.ui.calculators.labtape.SmartLabTapeTopBarBadge
import com.example.ui.calculators.labtape.TapeImportResult
import com.example.ui.calculators.labtape.formatTapePreviewValue
import com.example.ui.calculators.labtape.returnTapeImportResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MolarMassGasCalculatorScreen(
    viewModel: MolarMassGasViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null
) {
    val massInput by viewModel.massInput.collectAsStateWithLifecycle()
    val tempInput by viewModel.tempInput.collectAsStateWithLifecycle()
    val tempUnit by viewModel.tempUnit.collectAsStateWithLifecycle()
    val pressureInput by viewModel.pressureInput.collectAsStateWithLifecycle()
    val volInput by viewModel.volInput.collectAsStateWithLifecycle()
    val volUnit by viewModel.volUnit.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()

    val numericMw = remember(result) {
        Regex("""-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?""").find(result)?.value?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    }

    val dashboardViewModel = LocalDashboardViewModel.current
    val favorites by dashboardViewModel.favorites.collectAsStateWithLifecycle()
    val isFavorite = favorites.contains("molar_mass_gas")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Molar Mass of Gas",
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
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
                    val shareText = "Molar Mass of Gas Calculator\n\nMass: ${massInput} g\nTemperature: ${tempInput} ${tempUnit.name}\nPressure: ${pressureInput} atm\nVolume: ${volInput} ${volUnit.name}\n\nResult: ${result}"
                    ShareAction(text = shareText)
                    IconButton(onClick = { dashboardViewModel.toggleFavorite("molar_mass_gas") }) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) Color(0xFFFFC107) else OutlineColor
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (importMode || onSendToTape != null) {
                val preview = numericMw?.let { "Gas MW = ${formatTapePreviewValue(it)} g/mol" } ?: "Enter gas mass, T, P, and V"
                val btnText = numericMw?.let { "Return MW (${formatTapePreviewValue(it)} g/mol) to Tape" } ?: "Calculate & Return to Tape"
                val resultPayload = numericMw?.let { mw ->
                    TapeImportResult("Gas Molar Mass", "mRT / (PV)", mw, "g/mol")
                }
                SmartLabTapeReturnBar(
                    enabled = numericMw != null,
                    previewText = preview,
                    buttonText = btnText,
                    isTapeMode = importMode,
                    importResult = resultPayload,
                    navController = navController,
                    onReturn = {
                        resultPayload?.let { payload ->
                            returnTapeImportResult(
                                navController = navController,
                                onSendToTape = onSendToTape,
                                result = payload
                            )
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (importMode) {
                SmartLabTapeModeBanner(
                    hint = "Enter mass, temperature, pressure, and volume to return the ideal gas molar mass (g/mol) to Smart Lab Tape."
                )
            }
            OutlinedTextField(
                value = massInput,
                onValueChange = { viewModel.massInput.value = it },
                label = { Text("Mass of Gas (g)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            InputRow(
                label = "Temperature",
                value = tempInput,
                onValueChange = { viewModel.tempInput.value = it },
                selectedUnit = tempUnit.label,
                units = TempUnit.values().map { it.label },
                onUnitSelected = { label ->
                    viewModel.tempUnit.value = TempUnit.values().first { it.label == label }
                }
            )

            OutlinedTextField(
                value = pressureInput,
                onValueChange = { viewModel.pressureInput.value = it },
                label = { Text("Pressure (atm)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            InputRow(
                label = "Volume",
                value = volInput,
                onValueChange = { viewModel.volInput.value = it },
                selectedUnit = volUnit.label,
                units = VolUnit.values().map { it.label },
                onUnitSelected = { label ->
                    viewModel.volUnit.value = VolUnit.values().first { it.label == label }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            ) {
                Column(
                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Molar Mass (M)", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = result.ifEmpty { "Enter values" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }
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
    onUnitSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        )
        
        var expanded by remember { mutableStateOf(false) }
        
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(0.5f)
        ) {
            OutlinedTextField(
                value = selectedUnit,
                onValueChange = {},
                readOnly = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                modifier = Modifier.menuAnchor()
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
                        }
                    )
                }
            }
        }
    }
}
