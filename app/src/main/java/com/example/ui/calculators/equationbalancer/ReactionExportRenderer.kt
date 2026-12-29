package com.example.ui.calculators.equationbalancer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class ReactionExportStyle(val label: String) {
    PUBLICATION_WHITE("Publication White"),
    TRANSPARENT_PNG("Transparent PNG"),
    DARK_SLIDE("Dark Slide")
}

enum class ReactionExportScope(val label: String) {
    EQUATION_ONLY("Equation Only"),
    MOLECULAR_AND_IONIC("Molecular + Ionic"),
    FULL_DERIVATION("Full Derivation")
}

data class ReactionExportPayload(
    val title: String,
    val reactants: List<SpeciesTerm>,
    val products: List<SpeciesTerm>,
    val arrow: String = "→",
    val conditionText: String = "",
    val ionicResult: IonicEquationResult? = null,
    val algebraResult: AlgebraReactionResult? = null,
    val unicodeText: String,
    val latexText: String
)

/**
 * High-DPI native Android Canvas renderer producing crisp, anti-aliased chemical typesetting
 * at 2400 px width (300 DPI print-ready) with zero bitmap scaling blur.
 */
object ReactionExportRenderer {

    private data class ExportPalette(
        val background: Int,
        val cardSurface: Int,
        val border: Int,
        val primaryText: Int,
        val mutedText: Int,
        val reactantCoeff: Int,
        val productCoeff: Int,
        val conditionColor: Int,
        val accentBoxFill: Int,
        val accentBoxBorder: Int,
        val spectatorFill: Int,
        val spectatorText: Int,
        val divider: Int
    )

    private fun paletteFor(style: ReactionExportStyle): ExportPalette = when (style) {
        ReactionExportStyle.PUBLICATION_WHITE -> ExportPalette(
            background = AndroidColor.WHITE,
            cardSurface = AndroidColor.rgb(248, 247, 252),
            border = AndroidColor.rgb(226, 224, 236),
            primaryText = AndroidColor.rgb(24, 22, 34),
            mutedText = AndroidColor.rgb(98, 95, 115),
            reactantCoeff = AndroidColor.rgb(103, 80, 164),
            productCoeff = AndroidColor.rgb(0, 121, 107),
            conditionColor = AndroidColor.rgb(103, 80, 164),
            accentBoxFill = AndroidColor.rgb(240, 249, 246),
            accentBoxBorder = AndroidColor.rgb(0, 121, 107),
            spectatorFill = AndroidColor.rgb(254, 243, 199),
            spectatorText = AndroidColor.rgb(146, 64, 14),
            divider = AndroidColor.rgb(224, 222, 234)
        )
        ReactionExportStyle.TRANSPARENT_PNG -> ExportPalette(
            background = AndroidColor.TRANSPARENT,
            cardSurface = AndroidColor.argb(0, 0, 0, 0),
            border = AndroidColor.argb(0, 0, 0, 0),
            primaryText = AndroidColor.rgb(22, 20, 32),
            mutedText = AndroidColor.rgb(88, 86, 105),
            reactantCoeff = AndroidColor.rgb(103, 80, 164),
            productCoeff = AndroidColor.rgb(0, 121, 107),
            conditionColor = AndroidColor.rgb(103, 80, 164),
            accentBoxFill = AndroidColor.argb(28, 0, 121, 107),
            accentBoxBorder = AndroidColor.rgb(0, 121, 107),
            spectatorFill = AndroidColor.argb(90, 254, 243, 199),
            spectatorText = AndroidColor.rgb(146, 64, 14),
            divider = AndroidColor.argb(70, 100, 100, 120)
        )
        ReactionExportStyle.DARK_SLIDE -> ExportPalette(
            background = AndroidColor.rgb(18, 20, 29),
            cardSurface = AndroidColor.rgb(28, 31, 44),
            border = AndroidColor.rgb(55, 59, 78),
            primaryText = AndroidColor.rgb(242, 243, 248),
            mutedText = AndroidColor.rgb(168, 173, 194),
            reactantCoeff = AndroidColor.rgb(188, 164, 255),
            productCoeff = AndroidColor.rgb(93, 216, 168),
            conditionColor = AndroidColor.rgb(188, 164, 255),
            accentBoxFill = AndroidColor.rgb(20, 48, 42),
            accentBoxBorder = AndroidColor.rgb(93, 216, 168),
            spectatorFill = AndroidColor.rgb(66, 52, 24),
            spectatorText = AndroidColor.rgb(252, 211, 77),
            divider = AndroidColor.rgb(58, 62, 82)
        )
    }

    /**
     * Tokenized segment for exact vector drawing of subscripts, superscripts, coefficients, and states.
     */
    private sealed class EqToken {
        data class TextRun(
            val text: String,
            val sizeRatio: Float = 1f,
            val yOffsetRatio: Float = 0f,
            val bold: Boolean = false,
            val italic: Boolean = false,
            val color: Int,
            val highlightBg: Int = AndroidColor.TRANSPARENT,
            val strikethrough: Boolean = false
        ) : EqToken()

        data class Arrow(
            val isEquilibrium: Boolean,
            val condition: String,
            val arrowColor: Int,
            val conditionColor: Int
        ) : EqToken()

        data class Spacer(val widthRatio: Float) : EqToken()
    }

    /**
     * Renders a crisp high-DPI PNG [Bitmap]. Defaults to `2400 px` wide (300 DPI ready).
     */
    fun renderBitmap(
        payload: ReactionExportPayload,
        style: ReactionExportStyle,
        scope: ReactionExportScope,
        showWatermark: Boolean = true,
        targetWidthPx: Int = 2400
    ): Bitmap {
        val scale = targetWidthPx / 2400f
        val p = paletteFor(style)
        val padX = 128f * scale
        val padTop = 108f * scale
        val padBottom = (if (showWatermark) 118f else 92f) * scale
        val usableWidth = targetWidthPx - 2f * padX

        // Measure dynamic content height first, then draw onto exact-sized ARGB_8888 Bitmap
        val effectiveScope = when {
            scope == ReactionExportScope.MOLECULAR_AND_IONIC && payload.ionicResult?.isApplicable == true -> scope
            scope == ReactionExportScope.FULL_DERIVATION && payload.algebraResult?.isSuccess == true -> scope
            else -> ReactionExportScope.EQUATION_ONLY
        }

        val measurePass = drawContent(
            canvas = null,
            payload = payload,
            p = p,
            style = style,
            scope = effectiveScope,
            width = targetWidthPx.toFloat(),
            padX = padX,
            padTop = padTop,
            padBottom = padBottom,
            usableWidth = usableWidth,
            scale = scale,
            showWatermark = showWatermark
        )
        val finalHeight = measurePass.coerceAtLeast((520f * scale).toInt())

        val bitmap = Bitmap.createBitmap(targetWidthPx, finalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (style != ReactionExportStyle.TRANSPARENT_PNG) {
            canvas.drawColor(p.background)
            // Subtle rounded publication frame
            val frameInset = 24f * scale
            val frameRect = RectF(frameInset, frameInset, targetWidthPx - frameInset, finalHeight - frameInset)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = p.border
                this.style = Paint.Style.STROKE
                strokeWidth = 3f * scale
            }
            canvas.drawRoundRect(frameRect, 40f * scale, 40f * scale, borderPaint)
        } else {
            canvas.drawColor(AndroidColor.TRANSPARENT)
        }

        drawContent(
            canvas = canvas,
            payload = payload,
            p = p,
            style = style,
            scope = effectiveScope,
            width = targetWidthPx.toFloat(),
            padX = padX,
            padTop = padTop,
            padBottom = padBottom,
            usableWidth = usableWidth,
            scale = scale,
            showWatermark = showWatermark
        )

        return bitmap
    }

    private fun drawContent(
        canvas: Canvas?,
        payload: ReactionExportPayload,
        p: ExportPalette,
        style: ReactionExportStyle,
        scope: ReactionExportScope,
        width: Float,
        padX: Float,
        padTop: Float,
        padBottom: Float,
        usableWidth: Float,
        scale: Float,
        showWatermark: Boolean
    ): Int {
        var y = padTop

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.mutedText
            textSize = 36f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = p.mutedText
            textSize = 38f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        // Section draw helpers
        fun drawLabel(text: String, color: Int = p.mutedText, sizePx: Float = 34f * scale) {
            labelPaint.color = color
            labelPaint.textSize = sizePx
            canvas?.drawText(text.uppercase(Locale.US), padX, y + sizePx, labelPaint)
            y += sizePx + 24f * scale
        }

        fun drawDivider() {
            y += 16f * scale
            if (canvas != null) {
                val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = p.divider
                    strokeWidth = 2.5f * scale
                }
                canvas.drawLine(padX, y, width - padX, y, divPaint)
            }
            y += 38f * scale
        }

        when (scope) {
            ReactionExportScope.EQUATION_ONLY -> {
                drawLabel(payload.title, color = p.mutedText)
                y += 14f * scale
                val tokens = buildEquationTokens(
                    reactants = payload.reactants,
                    products = payload.products,
                    arrow = payload.arrow,
                    condition = payload.conditionText,
                    p = p
                )
                val eqSize = pickOptimalFontSize(tokens, usableWidth, startPx = 112f * scale, minPx = 56f * scale, scale = scale)
                y = drawTokenLineCentered(canvas, tokens, width / 2f, y, usableWidth, eqSize, scale)
                y += 22f * scale
            }

            ReactionExportScope.MOLECULAR_AND_IONIC -> {
                val ionic = payload.ionicResult!!
                // 1. Balanced Molecular Equation
                drawLabel("Molecular Equation", color = p.reactantCoeff)
                val molTokens = buildEquationTokens(
                    reactants = ionic.molecularWithStatesReactants,
                    products = ionic.molecularWithStatesProducts,
                    arrow = ionic.arrow,
                    condition = payload.conditionText,
                    p = p
                )
                val molSize = pickOptimalFontSize(molTokens, usableWidth, 88f * scale, 48f * scale, scale)
                y = drawTokenLineLeft(canvas, molTokens, padX, y, usableWidth, molSize, scale)
                drawDivider()

                // 2. Complete Ionic Equation (with spectator highlighting)
                drawLabel("Complete Ionic Equation", color = p.mutedText)
                val specKeys = ionic.spectatorIons.map { it.ionKey }.toSet()
                val completeTokens = buildEquationTokens(
                    reactants = ionic.completeIonicReactants,
                    products = ionic.completeIonicProducts,
                    arrow = ionic.arrow,
                    condition = "",
                    p = p,
                    spectatorIonKeys = specKeys
                )
                val compSize = pickOptimalFontSize(completeTokens, usableWidth, 68f * scale, 42f * scale, scale)
                y = drawTokenLineLeft(canvas, completeTokens, padX, y, usableWidth, compSize, scale)

                if (ionic.spectatorIons.isNotEmpty()) {
                    y += 18f * scale
                    val specText = "Spectator ions canceled: " + ionic.spectatorIonsUnicode.joinToString(", ")
                    subPaint.textSize = 36f * scale
                    subPaint.color = p.spectatorText
                    canvas?.drawText(specText, padX, y + 36f * scale, subPaint)
                    y += 58f * scale
                }

                y += 18f * scale

                // 3. Highlighted Net Ionic Box
                val boxPadX = 48f * scale
                val boxPadY = 40f * scale
                val netTokens = buildEquationTokens(
                    reactants = ionic.netIonicReactants,
                    products = ionic.netIonicProducts,
                    arrow = ionic.arrow,
                    condition = "",
                    p = p
                )
                val netSize = pickOptimalFontSize(netTokens, usableWidth - 2f * boxPadX, 86f * scale, 46f * scale, scale)
                val netMeasureHeight = drawTokenLineLeft(null, netTokens, padX + boxPadX, 0f, usableWidth - 2f * boxPadX, netSize, scale)
                val boxTop = y
                val boxHeight = boxPadY * 2f + 46f * scale + netMeasureHeight
                if (canvas != null) {
                    val rect = RectF(padX - 10f * scale, boxTop, width - padX + 10f * scale, boxTop + boxHeight)
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.accentBoxFill }
                    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = p.accentBoxBorder
                        this.style = Paint.Style.STROKE
                        strokeWidth = 4f * scale
                    }
                    canvas.drawRoundRect(rect, 28f * scale, 28f * scale, bgPaint)
                    canvas.drawRoundRect(rect, 28f * scale, 28f * scale, strokePaint)
                }
                y = boxTop + boxPadY
                labelPaint.color = p.productCoeff
                labelPaint.textSize = 32f * scale
                canvas?.drawText("NET IONIC EQUATION", padX + boxPadX, y + 32f * scale, labelPaint)
                y += 50f * scale
                drawTokenLineLeft(canvas, netTokens, padX + boxPadX, y, usableWidth - 2f * boxPadX, netSize, scale)
                y = boxTop + boxHeight + 18f * scale

                if (ionic.statesAutoInferred) {
                    subPaint.textSize = 30f * scale
                    subPaint.color = p.mutedText
                    subPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
                    canvas?.drawText("States auto-inferred using aqueous solubility rules.", padX, y + 30f * scale, subPaint)
                    subPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                    y += 42f * scale
                }
            }

            ReactionExportScope.FULL_DERIVATION -> {
                val alg = payload.algebraResult!!
                drawLabel("Reaction Algebra & Hess's Law Derivation", color = p.reactantCoeff)
                y += 10f * scale

                alg.scaledSteps.forEachIndexed { idx, step ->
                    val tag = "Eq. ${idx + 1}" + when {
                        step.signedMultiplier < 0 -> " (×${ChemicalFormatter.formatCoefficientUnicode(abs(step.signedMultiplier), omitOne = false)}, reversed)"
                        abs(step.signedMultiplier - 1.0) > 1e-4 -> " (×${ChemicalFormatter.formatCoefficientUnicode(step.signedMultiplier, omitOne = false)})"
                        else -> ""
                    }
                    subPaint.textSize = 32f * scale
                    subPaint.color = p.mutedText
                    canvas?.drawText(tag, padX, y + 32f * scale, subPaint)

                    if (step.scaledDeltaHKj != null) {
                        val dhStr = String.format(Locale.US, "ΔH = %+.1f kJ/mol", step.scaledDeltaHKj)
                        subPaint.textAlign = Paint.Align.RIGHT
                        canvas?.drawText(dhStr, width - padX, y + 32f * scale, subPaint)
                        subPaint.textAlign = Paint.Align.LEFT
                    } else if (step.scaledEquilibriumK != null) {
                        val kStr = "K = ${formatScientificPlain(step.scaledEquilibriumK)}"
                        subPaint.textAlign = Paint.Align.RIGHT
                        canvas?.drawText(kStr, width - padX, y + 32f * scale, subPaint)
                        subPaint.textAlign = Paint.Align.LEFT
                    }

                    y += 44f * scale
                    val stepTokens = buildEquationTokens(
                        reactants = step.reactants,
                        products = step.products,
                        arrow = step.arrow,
                        condition = "",
                        p = p
                    )
                    val stepSize = pickOptimalFontSize(stepTokens, usableWidth, 62f * scale, 40f * scale, scale)
                    y = drawTokenLineLeft(canvas, stepTokens, padX, y, usableWidth, stepSize, scale)
                    y += 28f * scale
                }

                // Divider bar like textbook addition line
                if (canvas != null) {
                    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = p.primaryText
                        strokeWidth = 4.5f * scale
                        strokeCap = Paint.Cap.ROUND
                    }
                    canvas.drawLine(padX, y, width - padX, y, barPaint)
                }
                y += 38f * scale

                if (alg.canceledIntermediates.isNotEmpty()) {
                    val canceledText = "Canceled intermediates: " + alg.canceledIntermediates.joinToString(", ") {
                        ChemicalFormatter.formatFormulaUnicode(it.term.formula, it.term.charge, it.term.isElectron) +
                            if (!it.term.state.isNullOrBlank()) "(${it.term.state})" else ""
                    }
                    subPaint.textSize = 32f * scale
                    subPaint.color = p.mutedText
                    subPaint.isStrikeThruText = false
                    canvas?.drawText(canceledText, padX, y + 32f * scale, subPaint)
                    y += 50f * scale
                }

                drawLabel("Net Combined Reaction", color = p.productCoeff)
                val netTokens = buildEquationTokens(
                    reactants = alg.netReactants,
                    products = alg.netProducts,
                    arrow = alg.arrow,
                    condition = "",
                    p = p
                )
                val netSize = pickOptimalFontSize(netTokens, usableWidth, 88f * scale, 48f * scale, scale)
                y = drawTokenLineLeft(canvas, netTokens, padX, y, usableWidth, netSize, scale)

                if (alg.netDeltaHKj != null || alg.netEquilibriumK != null) {
                    y += 30f * scale
                    val boxTop = y
                    val boxH = 96f * scale
                    if (canvas != null) {
                        val rect = RectF(padX, boxTop, width - padX, boxTop + boxH)
                        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.accentBoxFill }
                        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = p.accentBoxBorder
                            this.style = Paint.Style.STROKE
                            strokeWidth = 3.5f * scale
                        }
                        canvas.drawRoundRect(rect, 22f * scale, 22f * scale, fillPaint)
                        canvas.drawRoundRect(rect, 22f * scale, 22f * scale, strokePaint)
                    }
                    val metricParts = buildList {
                        if (alg.netDeltaHKj != null) {
                            val type = if (alg.netDeltaHKj < 0) "Exothermic" else if (alg.netDeltaHKj > 0) "Endothermic" else "Athermal"
                            add(String.format(Locale.US, "ΔH_net = %+.1f kJ/mol  •  %s", alg.netDeltaHKj, type))
                        }
                        if (alg.netEquilibriumK != null) {
                            add("K_net = ${formatScientificPlain(alg.netEquilibriumK)}")
                        }
                    }.joinToString("     |     ")

                    val metricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = p.productCoeff
                        textSize = 44f * scale
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                    canvas?.drawText(metricParts, padX + 36f * scale, boxTop + 62f * scale, metricPaint)
                    y += boxH + 14f * scale
                }
            }
        }

        val totalHeight = (y + padBottom).toInt()

        if (showWatermark && canvas != null) {
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (style == ReactionExportStyle.DARK_SLIDE) {
                    AndroidColor.argb(145, 190, 195, 215)
                } else {
                    AndroidColor.argb(130, 100, 96, 120)
                }
                textSize = 30f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
                letterSpacing = 0.05f
            }
            canvas.drawText("LabRAC", width - 64f * scale, totalHeight - 46f * scale, wmPaint)
        }

        return totalHeight
    }

    private fun buildEquationTokens(
        reactants: List<SpeciesTerm>,
        products: List<SpeciesTerm>,
        arrow: String,
        condition: String,
        p: ExportPalette,
        spectatorIonKeys: Set<String> = emptySet()
    ): List<EqToken> {
        val tokens = mutableListOf<EqToken>()

        fun appendSide(terms: List<SpeciesTerm>, coeffColor: Int, isProduct: Boolean) {
            terms.forEachIndexed { idx, term ->
                val isSpec = spectatorIonKeys.isNotEmpty() && term.ionKey in spectatorIonKeys
                val bg = if (isSpec) p.spectatorFill else AndroidColor.TRANSPARENT
                val cColor = if (isSpec) p.spectatorText else coeffColor
                val fColor = if (isSpec) p.spectatorText else p.primaryText
                val sColor = if (isSpec) p.spectatorText else p.mutedText

                val coeffStr = ChemicalFormatter.formatCoefficientUnicode(term.coefficient, omitOne = true)
                if (coeffStr.isNotEmpty()) {
                    tokens.add(EqToken.TextRun("$coeffStr ", bold = true, color = cColor, highlightBg = bg))
                }

                if (term.isElectron || (term.formula == "e" && term.charge == -1)) {
                    tokens.add(EqToken.TextRun("e", italic = true, color = fColor, highlightBg = bg))
                    tokens.add(EqToken.TextRun("−", sizeRatio = 0.72f, yOffsetRatio = -0.38f, bold = true, color = fColor, highlightBg = bg))
                } else {
                    var afterDot = false
                    for (c in term.formula) {
                        when {
                            c == '.' || c == '*' || c == '·' -> {
                                tokens.add(EqToken.TextRun("·", color = fColor, highlightBg = bg))
                                afterDot = true
                            }
                            c.isDigit() && !afterDot -> {
                                tokens.add(EqToken.TextRun(c.toString(), sizeRatio = 0.72f, yOffsetRatio = 0.24f, color = fColor, highlightBg = bg))
                            }
                            else -> {
                                afterDot = false
                                tokens.add(EqToken.TextRun(c.toString(), color = fColor, highlightBg = bg))
                            }
                        }
                    }
                    if (term.charge != 0) {
                        val chargeStr = when {
                            term.charge == 1 -> "+"
                            term.charge == -1 -> "−"
                            term.charge > 1 -> "${term.charge}+"
                            else -> "${abs(term.charge)}−"
                        }
                        tokens.add(EqToken.TextRun(chargeStr, sizeRatio = 0.72f, yOffsetRatio = -0.38f, bold = true, color = fColor, highlightBg = bg))
                    }
                }

                if (!term.isElectron && !term.state.isNullOrBlank()) {
                    tokens.add(EqToken.TextRun("(${term.state})", sizeRatio = 0.78f, italic = true, color = sColor, highlightBg = bg))
                    if (isProduct && term.state in setOf("s", "g")) {
                        val ind = if (term.state == "s") "↓" else "↑"
                        tokens.add(EqToken.TextRun(ind, sizeRatio = 0.80f, bold = true, color = sColor, highlightBg = bg))
                    }
                }

                if (idx < terms.lastIndex) {
                    tokens.add(EqToken.Spacer(0.32f))
                    tokens.add(EqToken.TextRun("+", color = p.mutedText))
                    tokens.add(EqToken.Spacer(0.32f))
                }
            }
        }

        appendSide(reactants, p.reactantCoeff, isProduct = false)
        tokens.add(EqToken.Spacer(0.38f))
        tokens.add(
            EqToken.Arrow(
                isEquilibrium = arrow == "⇌",
                condition = condition.trim(),
                arrowColor = p.primaryText,
                conditionColor = p.conditionColor
            )
        )
        tokens.add(EqToken.Spacer(0.38f))
        appendSide(products, p.productCoeff, isProduct = true)
        return tokens
    }

    private fun measureToken(token: EqToken, baseSize: Float, scale: Float): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        return when (token) {
            is EqToken.Spacer -> baseSize * token.widthRatio
            is EqToken.TextRun -> {
                paint.textSize = baseSize * token.sizeRatio
                val styleInt = when {
                    token.bold && token.italic -> Typeface.BOLD_ITALIC
                    token.bold -> Typeface.BOLD
                    token.italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                }
                paint.typeface = Typeface.create(Typeface.SANS_SERIF, styleInt)
                paint.measureText(token.text)
            }
            is EqToken.Arrow -> {
                val baseArrow = baseSize * 1.9f
                if (token.condition.isEmpty()) baseArrow
                else {
                    paint.textSize = baseSize * 0.56f
                    paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    max(baseArrow, paint.measureText(token.condition) + 28f * scale)
                }
            }
        }
    }

    private fun pickOptimalFontSize(
        tokens: List<EqToken>,
        maxWidth: Float,
        startPx: Float,
        minPx: Float,
        scale: Float
    ): Float {
        var size = startPx
        while (size > minPx) {
            val total = tokens.sumOf { measureToken(it, size, scale).toDouble() }.toFloat()
            if (total <= maxWidth) return size
            size -= 4f * scale
        }
        return minPx
    }

    /**
     * Groups tokens into indivisible species chunks separated by spaces/operators so lines
     * never split a chemical formula in half.
     */
    private fun wrapTokensIntoLines(
        tokens: List<EqToken>,
        maxWidth: Float,
        baseSize: Float,
        scale: Float
    ): List<List<EqToken>> {
        val total = tokens.sumOf { measureToken(it, baseSize, scale).toDouble() }.toFloat()
        if (total <= maxWidth) return listOf(tokens)

        val lines = mutableListOf<MutableList<EqToken>>()
        var currentLine = mutableListOf<EqToken>()
        var currentW = 0f

        var i = 0
        while (i < tokens.size) {
            val isBreakPoint = tokens[i] is EqToken.Spacer
            if (isBreakPoint && currentLine.isNotEmpty() && i + 1 < tokens.size) {
                // Measure next non-spacer chunk
                var j = i + 1
                var chunkW = measureToken(tokens[i], baseSize, scale)
                while (j < tokens.size && tokens[j] !is EqToken.Spacer) {
                    chunkW += measureToken(tokens[j], baseSize, scale)
                    j++
                }
                if (currentW + chunkW > maxWidth && currentLine.isNotEmpty()) {
                    lines.add(currentLine)
                    currentLine = mutableListOf()
                    currentW = 0f
                    i++ // skip leading spacer on wrapped line
                    continue
                }
            }
            val w = measureToken(tokens[i], baseSize, scale)
            currentLine.add(tokens[i])
            currentW += w
            i++
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)
        return lines
    }

    private fun drawTokenLineCentered(
        canvas: Canvas?,
        tokens: List<EqToken>,
        centerX: Float,
        startY: Float,
        maxWidth: Float,
        baseSize: Float,
        scale: Float
    ): Float {
        val lines = wrapTokensIntoLines(tokens, maxWidth, baseSize, scale)
        val lineHeight = baseSize * 1.48f
        val baselineOffset = baseSize * 1.02f
        var y = startY
        for (line in lines) {
            val lineW = line.sumOf { measureToken(it, baseSize, scale).toDouble() }.toFloat()
            val x = centerX - lineW / 2f
            drawLineAt(canvas, line, x, y + baselineOffset, baseSize, scale)
            y += lineHeight
        }
        return y
    }

    private fun drawTokenLineLeft(
        canvas: Canvas?,
        tokens: List<EqToken>,
        startX: Float,
        startY: Float,
        maxWidth: Float,
        baseSize: Float,
        scale: Float
    ): Float {
        val lines = wrapTokensIntoLines(tokens, maxWidth, baseSize, scale)
        val lineHeight = baseSize * 1.48f
        val baselineOffset = baseSize * 1.02f
        var y = startY
        for (line in lines) {
            drawLineAt(canvas, line, startX, y + baselineOffset, baseSize, scale)
            y += lineHeight
        }
        return y
    }

    private fun drawLineAt(
        canvas: Canvas?,
        tokens: List<EqToken>,
        startX: Float,
        baselineY: Float,
        baseSize: Float,
        scale: Float
    ) {
        if (canvas == null) return
        var x = startX
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        // First pass: draw contiguous spectator highlight rectangles cleanly behind text
        var runStartX = -1f
        var runColor = AndroidColor.TRANSPARENT
        var scanX = startX
        tokens.forEachIndexed { idx, token ->
            val w = measureToken(token, baseSize, scale)
            val bg = if (token is EqToken.TextRun) token.highlightBg else AndroidColor.TRANSPARENT
            if (bg != AndroidColor.TRANSPARENT && runStartX < 0f) {
                runStartX = scanX
                runColor = bg
            }
            val nextBg = if (idx + 1 < tokens.size && tokens[idx + 1] is EqToken.TextRun) {
                (tokens[idx + 1] as EqToken.TextRun).highlightBg
            } else AndroidColor.TRANSPARENT
            if (runStartX >= 0f && nextBg != runColor) {
                bgPaint.color = runColor
                val padH = 10f * scale
                val rect = RectF(
                    runStartX - padH,
                    baselineY - baseSize * 0.92f,
                    scanX + w + padH,
                    baselineY + baseSize * 0.34f
                )
                canvas.drawRoundRect(rect, 12f * scale, 12f * scale, bgPaint)
                runStartX = -1f
            }
            scanX += w
        }

        // Second pass: crisp foreground glyphs & vector arrows
        for (token in tokens) {
            val w = measureToken(token, baseSize, scale)
            when (token) {
                is EqToken.Spacer -> {}
                is EqToken.TextRun -> {
                    textPaint.color = token.color
                    textPaint.textSize = baseSize * token.sizeRatio
                    val styleInt = when {
                        token.bold && token.italic -> Typeface.BOLD_ITALIC
                        token.bold -> Typeface.BOLD
                        token.italic -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                    textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, styleInt)
                    textPaint.isStrikeThruText = token.strikethrough
                    canvas.drawText(token.text, x, baselineY + baseSize * token.yOffsetRatio, textPaint)
                }
                is EqToken.Arrow -> {
                    val strokeW = max(3f * scale, baseSize * 0.068f)
                    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = token.arrowColor
                        strokeWidth = strokeW
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    }
                    val left = x + 6f * scale
                    val right = x + w - 6f * scale
                    val midY = baselineY - baseSize * 0.30f

                    if (!token.isEquilibrium) {
                        canvas.drawLine(left, midY, right - strokeW * 0.5f, midY, arrowPaint)
                        val headX = baseSize * 0.28f
                        val headY = baseSize * 0.22f
                        val path = Path().apply {
                            moveTo(right - headX, midY - headY)
                            lineTo(right, midY)
                            lineTo(right - headX, midY + headY)
                        }
                        canvas.drawPath(path, arrowPaint)
                    } else {
                        val topY = midY - baseSize * 0.12f
                        val botY = midY + baseSize * 0.12f
                        val barbX = baseSize * 0.24f
                        val barbY = baseSize * 0.15f
                        val topPath = Path().apply {
                            moveTo(left, topY)
                            lineTo(right, topY)
                            lineTo(right - barbX, topY - barbY)
                        }
                        val botPath = Path().apply {
                            moveTo(right, botY)
                            lineTo(left, botY)
                            lineTo(left + barbX, botY + barbY)
                        }
                        canvas.drawPath(topPath, arrowPaint)
                        canvas.drawPath(botPath, arrowPaint)
                    }

                    if (token.condition.isNotEmpty()) {
                        textPaint.color = token.conditionColor
                        textPaint.textSize = baseSize * 0.54f
                        textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        textPaint.textAlign = Paint.Align.CENTER
                        canvas.drawText(token.condition, (left + right) / 2f, midY - baseSize * 0.26f, textPaint)
                        textPaint.textAlign = Paint.Align.LEFT
                    }
                }
            }
            x += w
        }
    }

    private fun formatScientificPlain(value: Double): String {
        if (!value.isFinite() || value == 0.0) return value.toString()
        val a = abs(value)
        return if (a >= 0.01 && a < 10000.0) {
            String.format(Locale.US, "%.4g", value)
        } else {
            String.format(Locale.US, "%.3e", value)
        }
    }

    fun savePngToUri(context: Context, uri: Uri, bitmap: Bitmap): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                throw IllegalStateException("PNG compression failed")
            }
        } ?: throw IllegalStateException("Could not open output stream")
    }

    fun sharePngViaFileProvider(context: Context, bitmap: Bitmap, fileNamePrefix: String = "labrac_reaction"): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "reaction_exports").apply { mkdirs() }
        val file = File(dir, "${fileNamePrefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw IllegalStateException("PNG compression failed")
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share High-DPI Reaction PNG").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
