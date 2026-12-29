package com.example.ui.calculators.atomeconomy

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
fun AtomEconomyCalculatorScreen(
    viewModel: AtomEconomyViewModel,
    onBack: () -> Unit,
    importMode: Boolean = false,
    navController: NavController? = null,
    onSendToTape: ((stepLabel: String, formula: String) -> Unit)? = null
) {
    val desiredProductMass by viewModel.desiredProductMass.collectAsStateWithLifecycle()
    val totalReactantsMass by viewModel.totalReactantsMass.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()

    val numericPct = remember(result) {
        Regex("""-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?""").find(result)?.value?.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
    val formulaExpr = remember(desiredProductMass, totalReactantsMass) {
        if (desiredProductMass.isNotBlank() && totalReactantsMass.isNotBlank()) {
            "($desiredProductMass / $totalReactantsMass) * 100"
        } else "Atom Economy"
    }

    val dashboardViewModel = LocalDashboardViewModel.current
    val favorites by dashboardViewModel.favorites.collectAsStateWithLifecycle()
    val isFavorite = favorites.contains("atom_economy")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Atom Economy",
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
                    val shareText = "Atom Economy\n\nDesired Product Mass: ${desiredProductMass} g\nTotal Reactants Mass: ${totalReactantsMass} g\n\nResult: ${result}"
                    ShareAction(text = shareText)
                    IconButton(onClick = { dashboardViewModel.toggleFavorite("atom_economy") }) {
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
                val preview = numericPct?.let { "Atom Economy = ${formatTapePreviewValue(it)} %" } ?: "Enter product and reactant molar masses"
                val btnText = numericPct?.let { "Return Atom Economy (${formatTapePreviewValue(it)} %) to Tape" } ?: "Calculate & Return to Tape"
                val resultPayload = numericPct?.let { pct ->
                    TapeImportResult("Atom Economy", formulaExpr, pct, "%")
                }
                SmartLabTapeReturnBar(
                    enabled = numericPct != null,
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
                    hint = "Enter desired product and total reactant molar masses to return Atom Economy (%) to Smart Lab Tape."
                )
            }
            OutlinedTextField(
                value = desiredProductMass,
                onValueChange = { viewModel.desiredProductMass.value = it },
                label = { Text("Molar Mass of Desired Product") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = totalReactantsMass,
                onValueChange = { viewModel.totalReactantsMass.value = it },
                label = { Text("Total Molar Mass of All Reactants") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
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
                    Text("Atom Economy", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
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
