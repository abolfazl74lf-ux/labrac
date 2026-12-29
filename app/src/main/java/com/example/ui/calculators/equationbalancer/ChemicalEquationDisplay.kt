package com.example.ui.calculators.equationbalancer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared scientific color palette for chemical equation typesetting.
 * Keeps reactants vibrant purple and products emerald/teal across both light & dark themes.
 */
object ReactionTypographyColors {
    @Composable
    fun reactantCoefficient(): Color =
        if (isSystemInDarkTheme()) Color(0xFFB69DF8) else Color(0xFF6750A4)

    @Composable
    fun productCoefficient(): Color =
        if (isSystemInDarkTheme()) Color(0xFF5DD8A8) else Color(0xFF00796B)

    @Composable
    fun spectatorTint(): Color =
        if (isSystemInDarkTheme()) Color(0xFFFBBF24).copy(alpha = 0.22f) else Color(0xFFFEF3C7)

    @Composable
    fun spectatorText(): Color =
        if (isSystemInDarkTheme()) Color(0xFFFCD34D) else Color(0xFF92400E)

    @Composable
    fun exothermicContainer(): Color =
        if (isSystemInDarkTheme()) Color(0xFF14352B) else Color(0xFFE8F5E9)

    @Composable
    fun exothermicContent(): Color =
        if (isSystemInDarkTheme()) Color(0xFF6EE7B7) else Color(0xFF1B5E20)

    @Composable
    fun endothermicContainer(): Color =
        if (isSystemInDarkTheme()) Color(0xFF3E2723) else Color(0xFFFFF3E0)

    @Composable
    fun endothermicContent(): Color =
        if (isSystemInDarkTheme()) Color(0xFFFFB74D) else Color(0xFFE65100)
}

/**
 * Builds a publication-grade [AnnotatedString] for a single chemical species or formula with:
 * - true subscripts (~74% font size)
 * - true superscript ionic charges (~74% font size)
 * - optional bold color-coded stoichiometric coefficient (hiding redundant `1`)
 * - italicized muted physical state tags *(s)*, *(l)*, *(g)*, *(aq)*
 * - optional subtle precipitate `↓` or gas `↑` marker for products.
 */
fun buildSpeciesAnnotatedString(
    formula: String,
    coefficient: Double = 1.0,
    state: String? = null,
    charge: Int = 0,
    isElectron: Boolean = false,
    omitUnitCoefficient: Boolean = true,
    showCoefficient: Boolean = true,
    coefficientColor: Color = Color.Unspecified,
    formulaColor: Color = Color.Unspecified,
    stateColor: Color = Color.Unspecified,
    baseFontSize: TextUnit = 18.sp,
    showPhaseIndicator: Boolean = false,
    isProductSide: Boolean = false,
    strikethrough: Boolean = false
): AnnotatedString {
    val scriptSize = (baseFontSize.value * 0.74f).sp
    val stateSize = (baseFontSize.value * 0.80f).sp
    val decoration = if (strikethrough) TextDecoration.LineThrough else TextDecoration.None

    return buildAnnotatedString {
        if (showCoefficient) {
            val coeffText = ChemicalFormatter.formatCoefficientUnicode(coefficient, omitOne = omitUnitCoefficient)
            if (coeffText.isNotEmpty()) {
                pushStyle(
                    SpanStyle(
                        color = coefficientColor,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = baseFontSize,
                        fontFeatureSettings = "tnum",
                        textDecoration = decoration
                    )
                )
                append(coeffText)
                append(" ")
                pop()
            }
        }

        // Formula body with true subscripts (preserving normal digits for hydrate water multipliers after `·`)
        if (isElectron || (formula == "e" && charge == -1)) {
            pushStyle(
                SpanStyle(
                    color = formulaColor,
                    fontWeight = FontWeight.Medium,
                    fontStyle = FontStyle.Italic,
                    fontSize = baseFontSize,
                    textDecoration = decoration
                )
            )
            append("e")
            pop()
            pushStyle(
                SpanStyle(
                    color = formulaColor,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = scriptSize,
                    baselineShift = BaselineShift.Superscript,
                    textDecoration = decoration
                )
            )
            append("−")
            pop()
        } else {
            var afterHydrateDot = false
            for (c in formula) {
                when {
                    c == '.' || c == '*' || c == '·' -> {
                        pushStyle(SpanStyle(color = formulaColor, fontSize = baseFontSize, textDecoration = decoration))
                        append('·')
                        pop()
                        afterHydrateDot = true
                    }
                    c.isDigit() && !afterHydrateDot -> {
                        pushStyle(
                            SpanStyle(
                                color = formulaColor,
                                fontSize = scriptSize,
                                baselineShift = BaselineShift.Subscript,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                textDecoration = decoration
                            )
                        )
                        append(c)
                        pop()
                    }
                    else -> {
                        afterHydrateDot = false
                        pushStyle(
                            SpanStyle(
                                color = formulaColor,
                                fontSize = baseFontSize,
                                fontWeight = FontWeight.Medium,
                                textDecoration = decoration
                            )
                        )
                        append(c)
                        pop()
                    }
                }
            }

            if (charge != 0) {
                val chargeStr = when {
                    charge == 1 -> "+"
                    charge == -1 -> "−"
                    charge > 1 -> "$charge+"
                    else -> "${kotlin.math.abs(charge)}−"
                }
                pushStyle(
                    SpanStyle(
                        color = formulaColor,
                        fontSize = scriptSize,
                        baselineShift = BaselineShift.Superscript,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        textDecoration = decoration
                    )
                )
                append(chargeStr)
                pop()
            }
        }

        if (!isElectron && !state.isNullOrBlank()) {
            pushStyle(
                SpanStyle(
                    color = stateColor,
                    fontSize = stateSize,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Normal,
                    textDecoration = decoration
                )
            )
            append("($state)")
            pop()

            if (showPhaseIndicator && isProductSide) {
                val indicator = when (state.lowercase()) {
                    "s" -> "↓"
                    "g" -> "↑"
                    else -> ""
                }
                if (indicator.isNotEmpty()) {
                    pushStyle(
                        SpanStyle(
                            color = stateColor,
                            fontSize = (baseFontSize.value * 0.85f).sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    append(indicator)
                    pop()
                }
            }
        }
    }
}

fun buildSpeciesAnnotatedString(
    term: SpeciesTerm,
    omitUnitCoefficient: Boolean = true,
    showCoefficient: Boolean = true,
    coefficientColor: Color = Color.Unspecified,
    formulaColor: Color = Color.Unspecified,
    stateColor: Color = Color.Unspecified,
    baseFontSize: TextUnit = 18.sp,
    showPhaseIndicator: Boolean = false,
    isProductSide: Boolean = false,
    strikethrough: Boolean = false
): AnnotatedString = buildSpeciesAnnotatedString(
    formula = term.formula,
    coefficient = term.coefficient,
    state = term.state,
    charge = term.charge,
    isElectron = term.isElectron,
    omitUnitCoefficient = omitUnitCoefficient,
    showCoefficient = showCoefficient,
    coefficientColor = coefficientColor,
    formulaColor = formulaColor,
    stateColor = stateColor,
    baseFontSize = baseFontSize,
    showPhaseIndicator = showPhaseIndicator,
    isProductSide = isProductSide,
    strikethrough = strikethrough
)

fun buildBalancedSpeciesAnnotatedString(
    species: BalancedSpecies,
    omitUnitCoefficient: Boolean = true,
    showCoefficient: Boolean = true,
    coefficientColor: Color = Color.Unspecified,
    formulaColor: Color = Color.Unspecified,
    stateColor: Color = Color.Unspecified,
    baseFontSize: TextUnit = 18.sp,
    showPhaseIndicator: Boolean = false,
    isProductSide: Boolean = false
): AnnotatedString = buildSpeciesAnnotatedString(
    formula = species.formula,
    coefficient = species.coefficient.toDouble(),
    state = species.state,
    charge = species.charge,
    isElectron = species.formula == "e" && species.charge == -1,
    omitUnitCoefficient = omitUnitCoefficient,
    showCoefficient = showCoefficient,
    coefficientColor = coefficientColor,
    formulaColor = formulaColor,
    stateColor = stateColor,
    baseFontSize = baseFontSize,
    showPhaseIndicator = showPhaseIndicator,
    isProductSide = isProductSide
)

/**
 * Reusable textbook / ChemDraw-quality chemical equation display with wrapping FlowRow,
 * true subscript/superscript typesetting, bold color-coded coefficients, italicized states,
 * subtle spectator highlighting, and a custom-drawn reaction arrow with condition label.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChemicalEquationDisplay(
    reactants: List<SpeciesTerm>,
    products: List<SpeciesTerm>,
    modifier: Modifier = Modifier,
    arrow: String = "→",
    conditionText: String = "",
    fontSize: TextUnit = 19.sp,
    spectatorIonKeys: Set<String> = emptySet(),
    showPhaseIndicators: Boolean = true,
    reactantColor: Color = ReactionTypographyColors.reactantCoefficient(),
    productColor: Color = ReactionTypographyColors.productCoefficient(),
    formulaColor: Color = MaterialTheme.colorScheme.onSurface,
    stateColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    operatorColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val spectatorBg = ReactionTypographyColors.spectatorTint()
    val spectatorFg = ReactionTypographyColors.spectatorText()

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        reactants.forEachIndexed { idx, term ->
            val isSpectator = spectatorIonKeys.isNotEmpty() && term.ionKey in spectatorIonKeys
            SpeciesChipOrText(
                term = term,
                fontSize = fontSize,
                coeffColor = if (isSpectator) spectatorFg else reactantColor,
                formulaColor = if (isSpectator) spectatorFg else formulaColor,
                stateColor = if (isSpectator) spectatorFg.copy(alpha = 0.85f) else stateColor,
                highlightBackground = if (isSpectator) spectatorBg else Color.Transparent,
                showPhaseIndicator = false,
                isProductSide = false,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            if (idx < reactants.lastIndex) {
                Text(
                    text = "+",
                    fontSize = (fontSize.value * 0.92f).sp,
                    fontWeight = FontWeight.Medium,
                    color = operatorColor,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(horizontal = 1.dp)
                )
            }
        }

        ReactionArrowWithCondition(
            isEquilibrium = arrow == "⇌",
            conditionText = conditionText,
            arrowColor = formulaColor,
            conditionColor = MaterialTheme.colorScheme.primary,
            baseFontSize = fontSize,
            modifier = Modifier.align(Alignment.CenterVertically)
        )

        products.forEachIndexed { idx, term ->
            val isSpectator = spectatorIonKeys.isNotEmpty() && term.ionKey in spectatorIonKeys
            SpeciesChipOrText(
                term = term,
                fontSize = fontSize,
                coeffColor = if (isSpectator) spectatorFg else productColor,
                formulaColor = if (isSpectator) spectatorFg else formulaColor,
                stateColor = if (isSpectator) spectatorFg.copy(alpha = 0.85f) else stateColor,
                highlightBackground = if (isSpectator) spectatorBg else Color.Transparent,
                showPhaseIndicator = showPhaseIndicators && term.state in setOf("s", "g"),
                isProductSide = true,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            if (idx < products.lastIndex) {
                Text(
                    text = "+",
                    fontSize = (fontSize.value * 0.92f).sp,
                    fontWeight = FontWeight.Medium,
                    color = operatorColor,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(horizontal = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun SpeciesChipOrText(
    term: SpeciesTerm,
    fontSize: TextUnit,
    coeffColor: Color,
    formulaColor: Color,
    stateColor: Color,
    highlightBackground: Color,
    showPhaseIndicator: Boolean,
    isProductSide: Boolean,
    modifier: Modifier = Modifier
) {
    val text = buildSpeciesAnnotatedString(
        term = term,
        coefficientColor = coeffColor,
        formulaColor = formulaColor,
        stateColor = stateColor,
        baseFontSize = fontSize,
        showPhaseIndicator = showPhaseIndicator,
        isProductSide = isProductSide
    )
    if (highlightBackground != Color.Transparent) {
        androidx.compose.material3.Surface(
            color = highlightBackground,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
            modifier = modifier
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
    } else {
        Text(text = text, modifier = modifier)
    }
}

/**
 * Custom vector-drawn reaction arrow (`→` or equilibrium `⇌`) with optional centered condition text.
 */
@Composable
fun ReactionArrowWithCondition(
    isEquilibrium: Boolean,
    conditionText: String,
    arrowColor: Color,
    conditionColor: Color,
    baseFontSize: TextUnit = 19.sp,
    modifier: Modifier = Modifier
) {
    val trimmedCond = conditionText.trim()
    val arrowWidthDp = when {
        trimmedCond.isEmpty() -> (baseFontSize.value * 1.8f).coerceIn(28f, 44f).dp
        trimmedCond.length <= 4 -> (baseFontSize.value * 2.4f).coerceIn(40f, 58f).dp
        else -> (trimmedCond.length * 7.5f + 22f).coerceIn(48f, 92f).dp
    }
    val arrowHeightDp = (baseFontSize.value * 0.9f).coerceIn(14f, 22f).dp

    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (trimmedCond.isNotEmpty()) {
            Text(
                text = trimmedCond,
                fontSize = (baseFontSize.value * 0.58f).coerceIn(9.5f, 12.sp.value).sp,
                fontWeight = FontWeight.SemiBold,
                color = conditionColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Canvas(
            modifier = Modifier.size(width = arrowWidthDp, height = arrowHeightDp)
        ) {
            val strokePx = (size.height * 0.11f).coerceAtLeast(1.8f)
            val headX = size.height * 0.34f
            val headY = size.height * 0.28f
            val startX = 2f
            val endX = size.width - 2f

            if (!isEquilibrium) {
                val midY = size.height / 2f
                drawLine(
                    color = arrowColor,
                    start = Offset(startX, midY),
                    end = Offset(endX - strokePx * 0.5f, midY),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
                val headPath = Path().apply {
                    moveTo(endX - headX, midY - headY)
                    lineTo(endX, midY)
                    lineTo(endX - headX, midY + headY)
                }
                drawPath(
                    path = headPath,
                    color = arrowColor,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            } else {
                val topY = size.height * 0.36f
                val botY = size.height * 0.64f
                val barbY = size.height * 0.20f
                val barbX = size.height * 0.30f

                // Top right-pointing half-harpoon
                val topPath = Path().apply {
                    moveTo(startX, topY)
                    lineTo(endX, topY)
                    lineTo(endX - barbX, topY - barbY)
                }
                drawPath(
                    path = topPath,
                    color = arrowColor,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Bottom left-pointing half-harpoon
                val botPath = Path().apply {
                    moveTo(endX, botY)
                    lineTo(startX, botY)
                    lineTo(startX + barbX, botY + barbY)
                }
                drawPath(
                    path = botPath,
                    color = arrowColor,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}
