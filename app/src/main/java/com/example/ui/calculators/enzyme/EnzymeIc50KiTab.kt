package com.example.ui.calculators.enzyme

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.ScienceEmerald
import com.example.ui.theme.ScienceTeal
import com.example.ui.theme.TextDark
import java.util.Locale
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EnzymeIc50KiTab(
    direction: Ic50Direction,
    mechanism: InhibitionMechanism,
    inputText: String,
    primaryUnit: SubstrateUnit,
    substrateText: String,
    substrateUnit: SubstrateUnit,
    kmText: String,
    kmUnit: SubstrateUnit,
    mixedAlphaText: String,
    tightBindingEnabled: Boolean,
    enzymeText: String,
    enzymeUnit: EnzymeConcUnit,
    result: Ic50ConversionResult?,
    onSetDirection: (Ic50Direction) -> Unit,
    onSetMechanism: (InhibitionMechanism) -> Unit,
    onUpdateInput: (String) -> Unit,
    onSetPrimaryUnit: (SubstrateUnit) -> Unit,
    onUpdateSubstrate: (String) -> Unit,
    onSetSubstrateUnit: (SubstrateUnit) -> Unit,
    onUpdateKm: (String) -> Unit,
    onSetKmUnit: (SubstrateUnit) -> Unit,
    onUpdateMixedAlpha: (String) -> Unit,
    onSetTightBinding: (Boolean) -> Unit,
    onUpdateEnzymeConc: (String) -> Unit,
    onSetEnzymeUnit: (EnzymeConcUnit) -> Unit
) {
    val context = LocalContext.current
    var showEquations by remember { mutableStateOf(false) }

    val inputLabel = when (direction) {
        Ic50Direction.IC50_TO_KI -> "IC50"
        Ic50Direction.KI_TO_IC50 -> if (mechanism == InhibitionMechanism.UNCOMPETITIVE) "Ki′" else "Ki"
    }
    val outputLabel = when (direction) {
        Ic50Direction.IC50_TO_KI -> if (mechanism == InhibitionMechanism.UNCOMPETITIVE) "Ki′" else "Ki"
        Ic50Direction.KI_TO_IC50 -> "IC50"
    }
    val secUnit = EnzymeInhibitionEngine.secondaryUnitFor(primaryUnit)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundLight),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Direction Toggle & Mechanism Chips Card
        item(key = "ic50_controls") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Cheng–Prusoff Converter",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextDark
                    )

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        Ic50Direction.entries.forEachIndexed { idx, dir ->
                            SegmentedButton(
                                selected = direction == dir,
                                onClick = { onSetDirection(dir) },
                                shape = SegmentedButtonDefaults.itemShape(idx, Ic50Direction.entries.size),
                                modifier = Modifier.testTag("ic50_dir_${dir.name.lowercase()}")
                            ) {
                                Text(dir.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                        }
                    }

                    Text(
                        text = "Inhibition Mechanism",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InhibitionMechanism.entries.forEach { mode ->
                            val accent = mode.badgeColor()
                            FilterChip(
                                selected = mechanism == mode,
                                onClick = { onSetMechanism(mode) },
                                label = { Text(mode.shortLabel, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.14f),
                                    selectedLabelColor = accent
                                ),
                                modifier = Modifier.testTag("ic50_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // 2. Inputs Card
        item(key = "ic50_inputs") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Assay Parameters", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextDark)

                    // IC50 or Ki input + unit
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = onUpdateInput,
                            label = { Text("$inputLabel (${primaryUnit.label})", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ic50_primary_input")
                        )
                        SubstrateUnit.entries.forEach { u ->
                            FilterChip(
                                selected = primaryUnit == u,
                                onClick = { onSetPrimaryUnit(u) },
                                label = { Text(u.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    // [S] and Km (hidden only when not needed? Keep visible for NON_COMP with subtle note or hide cleanly)
                    if (mechanism != InhibitionMechanism.NON_COMPETITIVE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = substrateText,
                                onValueChange = onUpdateSubstrate,
                                label = { Text("Substrate [S] (${substrateUnit.label})", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ic50_substrate_input")
                            )
                            SubstrateUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = substrateUnit == u,
                                    onClick = { onSetSubstrateUnit(u) },
                                    label = { Text(u.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = kmText,
                                onValueChange = onUpdateKm,
                                label = { Text("Km (${kmUnit.label})", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ic50_km_input")
                            )
                            SubstrateUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = kmUnit == u,
                                    onClick = { onSetKmUnit(u) },
                                    label = { Text(u.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    if (mechanism == InhibitionMechanism.MIXED) {
                        OutlinedTextField(
                            value = mixedAlphaText,
                            onValueChange = onUpdateMixedAlpha,
                            label = { Text("Mixed Factor α = Ki′ / Ki", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ic50_mixed_alpha_input")
                        )
                    }

                    HorizontalDivider(color = Color(0xFFE5E7EB))

                    // Tight-Binding Morrison Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tight-Binding Correction ([E]t)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextDark
                            )
                            Text(
                                text = "Copeland/Morrison −[E]t / 2 term",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = tightBindingEnabled,
                            onCheckedChange = onSetTightBinding,
                            modifier = Modifier.testTag("ic50_tight_binding_switch")
                        )
                    }

                    AnimatedVisibility(visible = tightBindingEnabled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = enzymeText,
                                onValueChange = onUpdateEnzymeConc,
                                label = { Text("Active [E]t (${enzymeUnit.label})", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ic50_et_input")
                            )
                            EnzymeConcUnit.entries.forEach { u ->
                                FilterChip(
                                    selected = enzymeUnit == u,
                                    onClick = { onSetEnzymeUnit(u) },
                                    label = { Text(u.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Hero Output Card
        item(key = "ic50_hero") {
            val res = result
            if (res != null && res.errorMessage == null) {
                val primaryVal = EnzymeInhibitionEngine.formatValueInUnit(res.outputMolar, primaryUnit)
                val secondaryVal = EnzymeInhibitionEngine.formatValueInUnit(res.outputMolar, secUnit)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(PrimaryPurple, ScienceTeal)
                                )
                            )
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$outputLabel (${mechanism.shortLabel})",
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = primaryVal,
                                        fontSize = 28.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "($secondaryVal)",
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("IC50/Ki", "$outputLabel = $primaryVal ($secondaryVal)"))
                                        Toast.makeText(context, "Copied $outputLabel = $primaryVal", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("ic50_copy_button")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy result", tint = Color.White)
                                }
                            }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (mechanism != InhibitionMechanism.NON_COMPETITIVE) {
                                    HeroPill("[S]/Km = ${String.format(Locale.US, "%.2f", res.sOverKm)}")
                                }
                                HeroPill("Factor = ${String.format(Locale.US, "%.2f", res.chengPrusoffFactor)}×")
                                if (res.tightBindingApplied) HeroPill("Tight-Binding ON")
                            }

                            Text(
                                text = res.note,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.92f),
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                // Amber Tight-Binding Warning Banner
                if (res.isTightBindingRegime) {
                    Spacer(Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tight_binding_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFB45309))
                            Column {
                                Text(
                                    text = "Tight-Binding Regime ([E]t ≥ 0.2·IC50)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E)
                                )
                                Text(
                                    text = if (res.tightBindingApplied) {
                                        "Corrected by subtracting [E]t / 2 before dividing by the Cheng–Prusoff factor."
                                    } else {
                                        "Toggle Tight-Binding Correction above to subtract [E]t / 2."
                                    },
                                    fontSize = 11.sp,
                                    color = Color(0xFF92400E)
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE5E7EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = res?.errorMessage ?: "Enter valid parameters to compute IC50 ⇌ Ki.",
                        fontSize = 13.sp,
                        color = Color(0xFFB45309),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        // 4. Live Ratio Curve Chart Card: IC50 / Ki vs [S] / Km
        if (result != null && result.ratioCurve.isNotEmpty()) {
            item(key = "ic50_chart") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "IC50 / Ki Sensitivity vs. [S] / Km",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark
                        )
                        RatioCurveChart(
                            curve = result.ratioCurve,
                            operatingSOverKm = if (mechanism == InhibitionMechanism.NON_COMPETITIVE) 1.0 else result.sOverKm,
                            operatingRatio = result.chengPrusoffFactor,
                            accentColor = mechanism.badgeColor(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                        )
                        Text(
                            text = "Shows how substrate saturation ([S]/Km from 0.1 to 10) shifts the apparent IC50 / Ki ratio for ${mechanism.displayName} inhibition.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 5. Collapsible Equations Accordion
        item(key = "ic50_equations") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showEquations = !showEquations }
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("ic50_equations_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showEquations) "Hide Equations" else "Show Equations",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryPurple
                        )
                        Icon(
                            imageVector = if (showEquations) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle equations",
                            tint = PrimaryPurple
                        )
                    }
                    AnimatedVisibility(visible = showEquations) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (result != null && result.formulaDisplay.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = PrimaryPurple.copy(alpha = 0.08f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Active: ${result.formulaDisplay}",
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryPurple,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                            EquationLine("Competitive", "Ki = IC50 / (1 + [S]/Km)")
                            EquationLine("Tight-Binding Comp.", "Ki = (IC50 − [E]t/2) / (1 + [S]/Km)")
                            EquationLine("Uncompetitive", "Ki′ = IC50 / (1 + Km/[S])")
                            EquationLine("Non-Competitive", "Ki = IC50")
                            EquationLine("Mixed (α = Ki′/Ki)", "Ki = IC50 · (1 + [S]/(α·Km)) / (1 + [S]/Km)")
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HeroPill(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.2f)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EquationLine(title: String, formula: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextDark)
        Text(formula, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RatioCurveChart(
    curve: List<RatioCurvePoint>,
    operatingSOverKm: Double,
    operatingRatio: Double,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val textPx = with(density) { 10.sp.toPx() }

    Canvas(modifier = modifier) {
        val padL = 44.dp.toPx()
        val padR = 14.dp.toPx()
        val padT = 14.dp.toPx()
        val padB = 32.dp.toPx()
        val w = (size.width - padL - padR).coerceAtLeast(1f)
        val h = (size.height - padT - padB).coerceAtLeast(1f)

        val xMin = 0.1
        val xMax = 10.0
        val yMaxCurve = curve.maxOfOrNull { it.ratio } ?: 2.0
        val yMax = max(yMaxCurve, operatingRatio.coerceAtMost(20.0)) * 1.15
        val yMin = 0.0

        fun mapX(x: Double) = padL + (((x - xMin) / (xMax - xMin)).toFloat() * w)
        fun mapY(y: Double) = padT + h - (((y - yMin) / (yMax - yMin)).toFloat() * h)

        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.rgb(100, 116, 139)
            textSize = textPx
        }
        val labelPaint = android.graphics.Paint(paint).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            color = android.graphics.Color.rgb(51, 65, 85)
        }

        // Grid + ticks
        for (i in 0..4) {
            val frac = i / 4f
            val gy = padT + frac * h
            drawLine(Color(0xFFE2E8F0), Offset(padL, gy), Offset(padL + w, gy), 1f)
            val yVal = yMax * (1.0 - frac)
            paint.textAlign = android.graphics.Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText(String.format(Locale.US, "%.1f", yVal), padL - 6.dp.toPx(), gy + textPx * 0.35f, paint)
        }
        listOf(0.1, 2.0, 4.0, 6.0, 8.0, 10.0).forEach { xv ->
            val gx = mapX(xv)
            drawLine(Color(0xFFE2E8F0), Offset(gx, padT), Offset(gx, padT + h), 1f)
            paint.textAlign = android.graphics.Paint.Align.CENTER
            val label = if (xv < 1.0) "0.1" else "${xv.toInt()}"
            drawContext.canvas.nativeCanvas.drawText(label, gx, padT + h + 15.dp.toPx(), paint)
        }
        drawLine(Color(0xFF64748B), Offset(padL, padT + h), Offset(padL + w, padT + h), 2f)
        drawLine(Color(0xFF64748B), Offset(padL, padT), Offset(padL, padT + h), 2f)

        // Curve path
        val path = Path()
        curve.forEachIndexed { i, pt ->
            val px = mapX(pt.sOverKm.coerceIn(xMin, xMax))
            val py = mapY(pt.ratio.coerceIn(yMin, yMax))
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(path, accentColor, style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Current operating point marker (if inside or clamped cleanly to edges)
        val clampedX = operatingSOverKm.coerceIn(xMin, xMax)
        val clampedY = operatingRatio.coerceIn(yMin, yMax)
        val mx = mapX(clampedX)
        val my = mapY(clampedY)
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
        drawLine(ScienceEmerald, Offset(mx, my), Offset(mx, padT + h), strokeWidth = 1.6.dp.toPx(), pathEffect = dash)
        drawLine(ScienceEmerald, Offset(padL, my), Offset(mx, my), strokeWidth = 1.6.dp.toPx(), pathEffect = dash)
        drawCircle(Color.White, 7.dp.toPx(), Offset(mx, my))
        drawCircle(ScienceEmerald, 5.dp.toPx(), Offset(mx, my))

        drawContext.canvas.nativeCanvas.drawText("[S] / Km", padL + w * 0.5f, size.height - 4.dp.toPx(), labelPaint)
        drawContext.canvas.nativeCanvas.save()
        drawContext.canvas.nativeCanvas.rotate(-90f, 12.dp.toPx(), padT + h * 0.5f)
        drawContext.canvas.nativeCanvas.drawText("IC50 / Ki", 12.dp.toPx(), padT + h * 0.5f, labelPaint)
        drawContext.canvas.nativeCanvas.restore()
    }
}
