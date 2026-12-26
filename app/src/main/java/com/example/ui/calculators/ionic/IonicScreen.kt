package com.example.ui.calculators.ionic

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.AudioGuidePlaceholderSheet
import com.example.ui.components.ToolScienceSheet
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple

val IonicScienceInfoSections: List<Pair<String, String>> = listOf(
    "Ionic Strength (I) & Debye–Hückel" to
        "Total ionic strength weights every ion by zᵢ²: I = ½ Σ cᵢzᵢ². Electrostatic shielding lowers effective activity (aᵢ = γᵢcᵢ); the Limiting Law applies up to 0.005 M, Extended Debye–Hückel with Kielland diameters a₀ up to 0.1 M, and Davies up to ~0.5 M.",
    "Activity-Corrected Solubility & Ksp" to
        "Diverse background ions lower γ+ and γ−, shifting thermodynamic equilibrium (γ+[M])ᵃ(γ−[X])ᵇ = Ksp toward higher real solubility ('salting-in'). Precipitation occurs when Saturation Index SI = log₁₀(IAP/Ksp) > 0.",
    "Conductivity, Kohlrausch & Ostwald" to
        "Molar conductivity Λm = 1000·κ_net/c increases on dilution. Strong electrolytes obey Kohlrausch's linear law Λm = Λm° − K√c, while weak electrolytes obey Ostwald's dilution law 1/Λm = 1/Λm° + c·Λm / (Ka·(Λm°)²)."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IonicStrengthScreen(
    viewModel: IonicViewModel,
    onBack: () -> Unit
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
                            text = "Ionic Strength & Conductivity",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Activity Coefficients, Ksp & Kohlrausch",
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
                        modifier = Modifier.testTag("ionic_back_button")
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
                                    putExtra(Intent.EXTRA_SUBJECT, "Ionic Strength & Conductivity — ${activeTab.title}")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export Ionic & Conductivity Report"))
                            },
                            modifier = Modifier.testTag("ionic_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share report")
                        }
                        // TODO: Connect audio guide for Ionic Strength & Conductivity
                        IconButton(
                            onClick = { showAudioGuideSheet = true },
                            modifier = Modifier.testTag("ionic_audio_guide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.HelpOutline,
                                contentDescription = "Audio Guide"
                            )
                        }
                        // TODO: Connect science info dialog/sheet for Ionic Strength & Conductivity
                        IconButton(
                            onClick = { showScienceSheet = true },
                            modifier = Modifier.testTag("ionic_science_info_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = "Science Behind Ionic Strength & Conductivity"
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
                IonicTab.entries.forEach { tab ->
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
                        modifier = Modifier.testTag("ionic_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (activeTab) {
                IonicTab.IONIC_STRENGTH -> IonicStrengthTab(uiState = uiState, viewModel = viewModel)
                IonicTab.SOLUBILITY_KSP -> SolubilityKspTab(uiState = uiState, viewModel = viewModel)
                IonicTab.CONDUCTIVITY -> ConductivityTab(uiState = uiState, viewModel = viewModel)
            }
        }
    }

    if (showAudioGuideSheet) {
        AudioGuidePlaceholderSheet(
            toolName = "Ionic Strength & Conductivity",
            onDismiss = { showAudioGuideSheet = false },
            accentColor = PrimaryPurple,
            title = "Audio Guide — Ionic Strength",
            subtitle = "Voice walkthrough covering Debye–Hückel, Davies, Ksp activity corrections & Kohlrausch"
        )
    }

    if (showScienceSheet) {
        ToolScienceSheet(
            title = "Science Behind Ionic Strength & Conductivity",
            onDismiss = { showScienceSheet = false },
            accentColor = PrimaryPurple,
            sections = IonicScienceInfoSections
        )
    }
}
