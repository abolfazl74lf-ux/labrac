package com.example.ui.calculators.adsorption

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.TextDark

private enum class NewProfileFamily {
    ADSORPTION_DEGRADATION,
    DRUG_LOADING,
    DRUG_RELEASE
}

/**
 * Clean Material 3 ModalBottomSheet for creating a new single-purpose experiment profile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewExperimentProfileSheet(
    existingProfiles: List<AdsorptionProfileRecord>,
    onDismiss: () -> Unit,
    onCreateAndOpen: (title: String, type: ExperimentProfileType) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var titleInput by remember { mutableStateOf("") }
    var selectedFamily by remember { mutableStateOf(NewProfileFamily.ADSORPTION_DEGRADATION) }
    var adsorptionSubMode by remember { mutableStateOf(AdsorptionSubMode.KINETICS_DEGRADATION) }

    val resolvedType = when (selectedFamily) {
        NewProfileFamily.ADSORPTION_DEGRADATION -> when (adsorptionSubMode) {
            AdsorptionSubMode.KINETICS_DEGRADATION -> ExperimentProfileType.ADSORPTION_KINETICS
            AdsorptionSubMode.ISOTHERM -> ExperimentProfileType.ADSORPTION_ISOTHERM
        }
        NewProfileFamily.DRUG_LOADING -> ExperimentProfileType.DRUG_LOADING
        NewProfileFamily.DRUG_RELEASE -> ExperimentProfileType.DRUG_RELEASE
    }

    val defaultTitlePlaceholder = remember(resolvedType, existingProfiles) {
        AdsorptionProfileStorage.generateDefaultTitle(resolvedType, existingProfiles)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "New Experiment Profile",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextDark
                )
                Text(
                    text = "Choose one focused workflow to open a clean workspace.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text("Profile Title") },
                placeholder = { Text(defaultTitlePlaceholder) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_profile_title_input")
            )

            Text(
                text = "Experiment Type",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = TextDark
            )

            // Card 1: Adsorption & Degradation with inline sub-selector
            ProfileTypeOptionCard(
                title = "Adsorption & Degradation",
                subtitle = "Time-course kinetics, photocatalysis, or equilibrium isotherms",
                icon = Icons.Default.Science,
                accent = PrimaryPurple,
                selected = selectedFamily == NewProfileFamily.ADSORPTION_DEGRADATION,
                onClick = { selectedFamily = NewProfileFamily.ADSORPTION_DEGRADATION },
                tag = "option_adsorption_degradation",
                expandedContent = {
                    AnimatedVisibility(
                        visible = selectedFamily == NewProfileFamily.ADSORPTION_DEGRADATION,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HorizontalDivider(color = PrimaryPurple.copy(alpha = 0.16f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = adsorptionSubMode == AdsorptionSubMode.KINETICS_DEGRADATION,
                                    onClick = { adsorptionSubMode = AdsorptionSubMode.KINETICS_DEGRADATION },
                                    label = {
                                        Text(
                                            text = "Kinetics / Photocatalysis",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.16f),
                                        selectedLabelColor = PrimaryPurple
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("subchip_kinetics")
                                )
                                FilterChip(
                                    selected = adsorptionSubMode == AdsorptionSubMode.ISOTHERM,
                                    onClick = { adsorptionSubMode = AdsorptionSubMode.ISOTHERM },
                                    label = {
                                        Text(
                                            text = "Isotherm",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryPurple.copy(alpha = 0.16f),
                                        selectedLabelColor = PrimaryPurple
                                    ),
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .testTag("subchip_isotherm")
                                )
                            }
                        }
                    }
                }
            )

            // Card 2: Drug Loading (EE% & DL%)
            ProfileTypeOptionCard(
                title = "Drug Loading (EE% & DL%)",
                subtitle = "Encapsulation efficiency & carrier loading capacity",
                icon = Icons.Default.Medication,
                accent = Color(0xFFD97706),
                selected = selectedFamily == NewProfileFamily.DRUG_LOADING,
                onClick = { selectedFamily = NewProfileFamily.DRUG_LOADING },
                tag = "option_drug_loading"
            )

            // Card 3: Drug Release Kinetics
            ProfileTypeOptionCard(
                title = "Drug Release Kinetics",
                subtitle = "Cumulative release profile with Zero/First-Order, Higuchi & Peppas",
                icon = Icons.Default.AutoGraph,
                accent = Color(0xFF2E7D32),
                selected = selectedFamily == NewProfileFamily.DRUG_RELEASE,
                onClick = { selectedFamily = NewProfileFamily.DRUG_RELEASE },
                tag = "option_drug_release"
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = { onCreateAndOpen(titleInput, resolvedType) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryPurple,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("btn_create_and_open_profile")
            ) {
                Text(
                    text = "Create & Open",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ProfileTypeOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    expandedContent: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accent.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = if (selected) 0.16f else 0.10f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) accent else TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected",
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            expandedContent?.invoke()
        }
    }
}
