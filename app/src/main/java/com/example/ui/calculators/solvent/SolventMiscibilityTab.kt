package com.example.ui.calculators.solvent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

private val MiscibleGreen = Color(0xFF2E7D32)
private val PartiallyMiscibleAmber = Color(0xFFC97A00)
private val TopLayerTint = Color(0xFFE8B84B)
private val BottomLayerTint = Color(0xFF4A90D9)

@Composable
fun MiscibilityTab(viewModel: SolventViewModel) {
    val solventA by viewModel.solventA.collectAsStateWithLifecycle()
    val solventB by viewModel.solventB.collectAsStateWithLifecycle()

    var pickingSlot by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Select two solvents to check miscibility, extraction layers, and key properties.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        )

        // Solvent A Selector + Swap + Solvent B Selector
        SolventSelectorField(
            label = "Solvent A",
            selected = solventA,
            onClick = { pickingSlot = "A" },
            testTag = "solvent_a_selector"
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
            ) {
                IconButton(
                    onClick = viewModel::swapSolvents,
                    modifier = Modifier.testTag("swap_solvents_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = "Swap Solvent A and Solvent B",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        SolventSelectorField(
            label = "Solvent B",
            selected = solventB,
            onClick = { pickingSlot = "B" },
            testTag = "solvent_b_selector"
        )

        Spacer(modifier = Modifier.height(16.dp))

        val status = viewModel.getMiscibilityStatus(solventA, solventB)
        val a = solventA
        val b = solventB

        if (status != null && a != null && b != null) {
            MiscibilityStatusBanner(status = status)

            if (status == MiscibilityStatus.IMMISCIBLE || status == MiscibilityStatus.PARTIALLY_MISCIBLE) {
                Spacer(modifier = Modifier.height(12.dp))
                ExtractionLayerCard(
                    layers = computeExtractionLayers(a, b),
                    isPartial = status == MiscibilityStatus.PARTIALLY_MISCIBLE
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            SideBySideComparisonCard(
                solventA = a,
                solventB = b,
                azeotropeInfo = viewModel.getAzeotropeInfo(a, b)
            )
        }
    }

    pickingSlot?.let { slot ->
        SearchableSolventPickerSheet(
            title = if (slot == "A") "Select Solvent A" else "Select Solvent B",
            solvents = viewModel.solvents,
            selectedName = if (slot == "A") solventA?.name else solventB?.name,
            onDismiss = { pickingSlot = null },
            onSelect = { chosen ->
                if (slot == "A") viewModel.setSolventA(chosen) else viewModel.setSolventB(chosen)
                pickingSlot = null
            }
        )
    }
}

@Composable
private fun SolventSelectorField(
    label: String,
    selected: Solvent?,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(2.dp))
                if (selected != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = selected.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        selected.primaryAlias?.let { alias ->
                            Text(
                                text = "($alias)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "${String.format(Locale.US, "%.3f", selected.density)} g/mL · ${selected.solventClass.shortLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Choose a solvent",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Choose $label",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MiscibilityStatusBanner(status: MiscibilityStatus) {
    val (bgColor, title, subtitle) = when (status) {
        MiscibilityStatus.MISCIBLE -> Triple(
            MiscibleGreen,
            "MISCIBLE",
            "Forms a single homogeneous phase"
        )
        MiscibilityStatus.PARTIALLY_MISCIBLE -> Triple(
            PartiallyMiscibleAmber,
            "PARTIALLY MISCIBLE",
            "Limited mutual solubility — may separate into two phases"
        )
        MiscibilityStatus.IMMISCIBLE -> Triple(
            MaterialTheme.colorScheme.error,
            "IMMISCIBLE",
            "Forms two separate liquid phases"
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("miscibility_status_banner"),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.94f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ExtractionLayerCard(
    layers: ExtractionLayers,
    isPartial: Boolean
) {
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extraction_layer_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, outlineColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isPartial) "Expected Layers (If Separated)" else "Extraction Layer Order",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "Δρ = ${String.format(Locale.US, "%.3f", layers.densityDiff)} g/mL",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SeparatoryFunnelIllustration(
                    topColor = TopLayerTint.copy(alpha = 0.85f),
                    bottomColor = BottomLayerTint.copy(alpha = 0.85f),
                    strokeColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(width = 68.dp, height = 104.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LayerDetailRow(
                        layerLabel = "Top Layer (Lower Density)",
                        solvent = layers.topLayer,
                        dotColor = TopLayerTint
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    LayerDetailRow(
                        layerLabel = "Bottom Layer (Higher Density)",
                        solvent = layers.bottomLayer,
                        dotColor = BottomLayerTint
                    )
                }
            }

            if (layers.isEmulsionRisk) {
                Surface(
                    color = Color(0xFFFEF7E0),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("emulsion_risk_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = Color(0xFFB06000),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Very close densities (Δρ < 0.05 g/mL): slow separation or emulsion risk. Salting out (e.g., brine) can improve layer contrast.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF7A4100)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerDetailRow(
    layerLabel: String,
    solvent: Solvent,
    dotColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = dotColor,
            modifier = Modifier.size(12.dp)
        ) {}
        Column {
            Text(
                text = layerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val aliasSuffix = solvent.primaryAlias?.let { " ($it)" } ?: ""
            Text(
                text = "${solvent.name}$aliasSuffix · ${String.format(Locale.US, "%.3f", solvent.density)} g/mL",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SeparatoryFunnelIllustration(
    topColor: Color,
    bottomColor: Color,
    strokeColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        val neckLeft = cx - w * 0.14f
        val neckRight = cx + w * 0.14f
        val stemLeft = cx - w * 0.06f
        val stemRight = cx + w * 0.06f

        val funnelBody = Path().apply {
            moveTo(neckLeft, h * 0.08f)
            lineTo(neckRight, h * 0.08f)
            lineTo(neckRight, h * 0.15f)
            cubicTo(w * 0.94f, h * 0.24f, w * 0.96f, h * 0.48f, stemRight, h * 0.72f)
            lineTo(stemRight, h * 0.95f)
            lineTo(stemLeft, h * 0.95f)
            lineTo(stemLeft, h * 0.72f)
            cubicTo(w * 0.04f, h * 0.48f, w * 0.06f, h * 0.24f, neckLeft, h * 0.15f)
            close()
        }

        clipPath(funnelBody) {
            // Top liquid phase
            drawRect(
                color = topColor,
                topLeft = Offset(0f, h * 0.29f),
                size = Size(w, h * 0.20f)
            )
            // Bottom liquid phase
            drawRect(
                color = bottomColor,
                topLeft = Offset(0f, h * 0.49f),
                size = Size(w, h * 0.28f)
            )
            // Crisp meniscus line
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(0f, h * 0.49f),
                end = Offset(w, h * 0.49f),
                strokeWidth = 2.dp.toPx()
            )
        }

        // Funnel glass outline
        drawPath(
            path = funnelBody,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )

        // Stopper rim at top
        drawRoundRect(
            color = strokeColor.copy(alpha = 0.7f),
            topLeft = Offset(neckLeft - 3.dp.toPx(), h * 0.03f),
            size = Size((neckRight - neckLeft) + 6.dp.toPx(), h * 0.05f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )

        // Stopcock valve bar
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(cx - w * 0.22f, h * 0.76f),
            size = Size(w * 0.44f, h * 0.055f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        )
    }
}

@Composable
private fun SideBySideComparisonCard(
    solventA: Solvent,
    solventB: Solvent,
    azeotropeInfo: AzeotropeInfo?
) {
    val labelA = solventA.primaryAlias ?: solventA.name.take(10)
    val labelB = solventB.primaryAlias ?: solventB.name.take(10)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("solvent_comparison_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Side-by-Side Comparison",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Column headers
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Property",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.3f)
                )
                Text(
                    text = labelA,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = labelB,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )

            ComparisonRow(
                label = "Boiling Point",
                valueA = solventA.boilingPoint?.let { "$it °C" } ?: "N/A",
                valueB = solventB.boilingPoint?.let { "$it °C" } ?: "N/A"
            )
            ComparisonRow(
                label = "Density",
                valueA = "${String.format(Locale.US, "%.3f", solventA.density)} g/mL",
                valueB = "${String.format(Locale.US, "%.3f", solventB.density)} g/mL"
            )
            ComparisonRow(
                label = "Polarity Index",
                valueA = solventA.polarityIndex?.let { String.format(Locale.US, "%.1f", it) } ?: "N/A",
                valueB = solventB.polarityIndex?.let { String.format(Locale.US, "%.1f", it) } ?: "N/A"
            )
            ComparisonRow(
                label = "Dielectric (ε)",
                valueA = String.format(Locale.US, "%.2f", solventA.dielectricConstant),
                valueB = String.format(Locale.US, "%.2f", solventB.dielectricConstant)
            )
            ComparisonRow(
                label = "UV Cutoff",
                valueA = solventA.uvCutoff?.let { "$it nm" } ?: "N/A",
                valueB = solventB.uvCutoff?.let { "$it nm" } ?: "N/A"
            )
            ComparisonRow(
                label = "Class",
                valueA = solventA.solventClass.shortLabel,
                valueB = solventB.solventClass.shortLabel
            )

            if (azeotropeInfo != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("azeotrope_note_card")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Science,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val typeLabel = when {
                                azeotropeInfo.isMaxBoiling -> "Maximum-Boiling Azeotrope"
                                azeotropeInfo.isHeteroazeotrope -> "Heteroazeotrope (Dean–Stark / Two-Phase)"
                                else -> "Binary Azeotrope (Minimum-Boiling)"
                            }
                            Text(
                                text = typeLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${azeotropeInfo.composition} · BP ${String.format(Locale.US, "%.1f", azeotropeInfo.boilingPointC)} °C (1 atm)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    valueA: String,
    valueB: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1.3f)
        )
        Text(
            text = valueA,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = valueB,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchableSolventPickerSheet(
    title: String,
    solvents: List<Solvent>,
    selectedName: String?,
    onDismiss: () -> Unit,
    onSelect: (Solvent) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val filtered = remember(query, solvents) {
        solvents.filter { it.matchesQuery(query) }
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
                .heightIn(max = 540.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(bottom = 10.dp)
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filter by name, alias, or class...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("solvent_picker_search_input")
            )

            LazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(filtered, key = { it.name }) { solvent ->
                    val isSelected = solvent.name == selectedName
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            Color.Transparent
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(solvent) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = solvent.name,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    solvent.primaryAlias?.let { alias ->
                                        Text(
                                            text = alias,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "${solvent.solventClass.displayName} · BP ${solvent.boilingPoint ?: "N/A"}°C · ${String.format(Locale.US, "%.3f", solvent.density)} g/mL",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SafetyBadge(safetyTag = solvent.safetyTag)
                        }
                    }
                }
            }
        }
    }
}
