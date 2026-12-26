package com.example.ui.calculators.calorimetry

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

val CalorimetryScienceInfoSections: List<Pair<String, String>> = listOf(
    "Constant-Pressure (Coffee-Cup) Calorimetry" to
        "At constant atmospheric pressure, reaction heat equals enthalpy change: q_rxn = −(m·cp + C_cal)·ΔT and ΔH_rxn = q_rxn / n. Negative ΔH indicates an exothermic (heat-releasing) reaction.",
    "Constant-Volume (Bomb) Calorimetry" to
        "In a sealed bomb calorimeter, q_v = −(C_bomb·ΔT − q_wire) gives ΔU_rxn = q_v / n. Converting to enthalpy uses ΔH_rxn = ΔU_rxn + Δn_gas·R·T where Δn_gas is gaseous products minus reactants.",
    "NIST Calibration & Heat-Loss Extrapolation" to
        "Benzoic acid (−26.434 kJ/g) calibrates C_bomb accurately. Regressing pre-mixing and post-mixing temperature traces back to mixing time t₀ corrects ΔT for ambient heat loss or gain."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalorimetryScreen(
    viewModel: CalorimetryViewModel,
    onBack: () -> Unit,
    onOpenGibbs: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val activeTab = uiState.session.activeTabEnum()
    var showAudioGuideSheet by remember { mutableStateOf(false) }
    var showScienceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Calorimetry & Reaction Heat",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Solution, Bomb, Hess Law & Adiabatic ΔTad",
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
                        modifier = Modifier.testTag("calorimetry_back_button")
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
                            onClick = {
                                val report = viewModel.buildShareReport()
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Calorimetry & Reaction Heat — ${activeTab.title}")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export Calorimetry Report"))
                            },
                            modifier = Modifier.testTag("calorimetry_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share report")
                        }
                        // TODO: Connect audio guide for Calorimetry & Reaction Heat
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("calorimetry_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        // TODO: Connect science info dialog/sheet for Calorimetry & Reaction Heat
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("calorimetry_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind Calorimetry & Reaction Heat"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = BackgroundLight
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = activeTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = PrimaryPurple
            ) {
                CalorimetryTab.entries.forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("calorimetry_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (activeTab) {
                CalorimetryTab.LAB_CALORIMETRY -> LabCalorimetryTab(uiState, viewModel)

                CalorimetryTab.HESS_BONDS -> HessAndBondsTab(
                    uiState = uiState,
                    viewModel = viewModel,
                    onSendToGibbs = {
                        if (viewModel.sendHessToGibbsBridge()) {
                            onOpenGibbs()
                        }
                    }
                )

                CalorimetryTab.SAFETY_DTAD -> SafetyDeltaTadTab(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Calorimetry & Reaction Heat",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — Calorimetry",
            subtitle = "Voice walkthrough covering Coffee-Cup, Bomb, calibration, Hess Law & ΔTad safety"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Calorimetry & Reaction Heat",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = CalorimetryScienceInfoSections
        )
    }
}
