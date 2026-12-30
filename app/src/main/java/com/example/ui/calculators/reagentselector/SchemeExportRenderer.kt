package com.example.ui.calculators.reagentselector

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * High-DPI native Android Canvas renderer producing crisp publication-grade (2000 px wide)
 * ChemDraw-style reaction scheme PNGs ready for Word, PowerPoint, and theses.
 * Reuses [buildMotifGraph] from OrganicSchemeCanvas.kt as the single source of truth.
 */
object SchemeExportRenderer {

    private data class ExportPalette(
        val carbon: Int,
        val oxygen: Int,
        val nitrogen: Int,
        val halogen: Int,
        val sulfur: Int,
        val metal: Int,
        val primary: Int,
        val muted: Int,
        val pillBg: Int,
        val border: Int
    )

    private val publicationPalette = ExportPalette(
        carbon = Color.parseColor("#1A1F24"),
        oxygen = Color.parseColor("#C62828"),
        nitrogen = Color.parseColor("#1565C0"),
        halogen = Color.parseColor("#00695C"),
        sulfur = Color.parseColor("#B45309"),
        metal = Color.parseColor("#6D28D9"),
        primary = Color.parseColor("#0E4DA4"),
        muted = Color.parseColor("#475569"),
        pillBg = Color.parseColor("#F1F5F9"),
        border = Color.parseColor("#CBD5E1")
    )

    fun renderSchemeBitmap(
        title: String,
        spec: ReactionSchemeSpec,
        transparentBackground: Boolean = false,
        showWatermark: Boolean = true,
        targetWidthPx: Int = 2000
    ): Bitmap {
        val width = targetWidthPx.coerceAtLeast(800)
        val scale = width / 2000f
        val height = (980f * scale).toInt().coerceAtLeast(400)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (transparentBackground) {
            canvas.drawColor(Color.TRANSPARENT)
        } else {
            canvas.drawColor(Color.WHITE)
        }

        val pal = publicationPalette
        val padX = 96f * scale

        // Optional subtle publication frame on white background
        if (!transparentBackground) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                style = Paint.Style.STROKE
                strokeWidth = 3f * scale
            }
            val frameInset = 24f * scale
            canvas.drawRoundRect(
                RectF(frameInset, frameInset, width - frameInset, height - frameInset),
                28f * scale,
                28f * scale,
                borderPaint
            )
        }

        // Header Title
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.carbon
            textSize = 54f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val formattedTitle = formatChemicalText(title)
        val titleWidth = (width - padX * 2f).toInt().coerceAtLeast(100)
        val titleLayout = StaticLayout.Builder
            .obtain(formattedTitle, 0, formattedTitle.length, titlePaint, titleWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(width / 2f, 76f * scale)
        // StaticLayout with ALIGN_CENTER draws centered inside [0, width]; shift left by half width
        canvas.translate(-titleWidth / 2f, 0f)
        titleLayout.draw(canvas)
        canvas.restore()

        var contentTop = 76f * scale + titleLayout.height + 24f * scale

        // Optional Stereo / Regio badge pill
        if (!spec.stereoBadge.isNullOrBlank()) {
            val badgeText = formatChemicalText(spec.stereoBadge)
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 30f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val tw = badgePaint.measureText(badgeText)
            val bh = 52f * scale
            val bw = tw + 48f * scale
            val bx = (width - bw) / 2f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E0F2FE")
                style = Paint.Style.FILL
            }
            val brdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#7DD3FC")
                style = Paint.Style.STROKE
                strokeWidth = 2f * scale
            }
            val rect = RectF(bx, contentTop, bx + bw, contentTop + bh)
            canvas.drawRoundRect(rect, 14f * scale, 14f * scale, bgPaint)
            canvas.drawRoundRect(rect, 14f * scale, 14f * scale, brdPaint)
            val fm = badgePaint.fontMetrics
            canvas.drawText(
                badgeText,
                bx + 24f * scale,
                rect.centerY() - (fm.ascent + fm.descent) / 2f,
                badgePaint
            )
            contentTop += bh + 20f * scale
        }

        val schemeBottom = height - (if (showWatermark) 92f else 64f) * scale
        val schemeHeight = (schemeBottom - contentTop).coerceAtLeast(200f * scale)

        // 3 balanced columns: Reactant | Arrow + Conditions | Product
        val usableW = width - padX * 2f
        val reactantW = usableW * 0.31f
        val arrowW = usableW * 0.38f
        val productW = usableW * 0.31f

        val reactantRect = RectF(padX, contentTop, padX + reactantW, contentTop + schemeHeight)
        val arrowRect = RectF(reactantRect.right, contentTop, reactantRect.right + arrowW, contentTop + schemeHeight)
        val productRect = RectF(arrowRect.right, contentTop, arrowRect.right + productW, contentTop + schemeHeight)

        drawMotifOnCanvas(canvas, spec.reactantMotif, reactantRect, scale, pal)
        drawReactionArrowOnCanvas(canvas, spec, arrowRect, scale, pal)
        drawMotifOnCanvas(canvas, spec.productMotif, productRect, scale, pal)

        // Optional subtle LabRAC corner mark
        if (showWatermark) {
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 26f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("LabRAC", width - 52f * scale, height - 42f * scale, wmPaint)
        }

        return bitmap
    }

    private fun drawReactionArrowOnCanvas(
        canvas: Canvas,
        spec: ReactionSchemeSpec,
        rect: RectF,
        scale: Float,
        pal: ExportPalette
    ) {
        val cy = rect.centerY()
        val arrowLeft = rect.left + 26f * scale
        val arrowRight = rect.right - 26f * scale
        val arrowW = (arrowRight - arrowLeft).coerceAtLeast(100f * scale)
        val strokeW = 7f * scale
        val headLen = 30f * scale
        val headHalf = 16f * scale

        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.carbon
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val arrowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.carbon
            style = Paint.Style.FILL
        }

        if (spec.isEquilibrium) {
            val sep = 12f * scale
            canvas.drawLine(arrowLeft, cy - sep, arrowRight, cy - sep, arrowPaint)
            canvas.drawLine(arrowRight, cy - sep, arrowRight - headLen, cy - sep - headHalf, arrowPaint)
            canvas.drawLine(arrowLeft, cy + sep, arrowRight, cy + sep, arrowPaint)
            canvas.drawLine(arrowLeft, cy + sep, arrowLeft + headLen, cy + sep + headHalf, arrowPaint)
        } else {
            canvas.drawLine(arrowLeft, cy, arrowRight - 4f * scale, cy, arrowPaint)
            val path = Path().apply {
                moveTo(arrowRight, cy)
                lineTo(arrowRight - headLen, cy - headHalf)
                lineTo(arrowRight - headLen * 0.72f, cy)
                lineTo(arrowRight - headLen, cy + headHalf)
                close()
            }
            canvas.drawPath(path, arrowFill)
        }

        // Reagent above arrow
        val aboveText = formatChemicalText(spec.reagentAboveArrow)
        if (aboveText.isNotBlank()) {
            val abovePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.primary
                textSize = 40f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val layoutW = arrowW.toInt().coerceAtLeast(80)
            val layout = StaticLayout.Builder
                .obtain(aboveText, 0, aboveText.length, abovePaint, layoutW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate(arrowLeft, cy - 28f * scale - layout.height)
            layout.draw(canvas)
            canvas.restore()
        }

        // Conditions below arrow
        val belowText = formatChemicalText(spec.conditionsBelowArrow)
        if (belowText.isNotBlank()) {
            val belowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.muted
                textSize = 33f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val layoutW = (arrowW + 24f * scale).toInt().coerceAtLeast(80)
            val layout = StaticLayout.Builder
                .obtain(belowText, 0, belowText.length, belowPaint, layoutW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3)
                .build()
            canvas.save()
            canvas.translate(rect.centerX() - layoutW / 2f, cy + 32f * scale)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun drawMotifOnCanvas(
        canvas: Canvas,
        motif: FunctionalGroupMotif,
        bounds: RectF,
        scale: Float,
        pal: ExportPalette
    ) {
        if (motif is FunctionalGroupMotif.GENERIC_SUBSTRATE) {
            drawGenericBoxOnCanvas(canvas, motif.label, bounds, scale, pal)
            return
        }
        val graph = buildMotifGraph(motif) ?: return
        if (graph.atoms.isEmpty() && graph.hexagons.isEmpty()) return

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (a in graph.atoms) {
            val padX = if (a.label != null) 0.36f + a.label.length * 0.08f else 0.1f
            val padY = if (a.label != null) 0.36f else 0.1f
            minX = min(minX, a.x - padX)
            maxX = maxOf(maxX, a.x + padX)
            minY = min(minY, a.y - padY)
            maxY = maxOf(maxY, a.y + padY)
        }
        for (h in graph.hexagons) {
            minX = min(minX, h.centerX - h.radius - 0.1f)
            maxX = maxOf(maxX, h.centerX + h.radius + 0.1f)
            minY = min(minY, h.centerY - h.radius - 0.1f)
            maxY = maxOf(maxY, h.centerY + h.radius + 0.1f)
        }

        val spanX = (maxX - minX).coerceAtLeast(1.2f)
        val spanY = (maxY - minY).coerceAtLeast(1.2f)
        val innerPad = 34f * scale
        val availW = (bounds.width() - innerPad * 2f).coerceAtLeast(1f)
        val availH = (bounds.height() - innerPad * 2f).coerceAtLeast(1f)
        val unitScale = min(availW / spanX, availH / spanY)

        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f

        fun toPtXY(x: Float, y: Float): Pair<Float, Float> =
            (bounds.centerX() + (x - cx) * unitScale) to (bounds.centerY() + (y - cy) * unitScale)

        fun toPt(n: AtomNode): Pair<Float, Float> = toPtXY(n.x, n.y)

        val atomMap = graph.atoms.associateBy { it.id }
        val strokeW = 7.5f * scale
        val doubleGap = 16f * scale

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 48f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        // Measure all atom labels once for clean ray-box bond trimming
        data class MeasuredAtom(val text: String, val x: Float, val y: Float, val halfW: Float, val halfH: Float, val color: Int)
        val measured = mutableMapOf<String, MeasuredAtom>()
        val textBounds = Rect()
        for (node in graph.atoms) {
            val raw = node.label ?: continue
            val text = formatChemicalText(raw)
            labelPaint.getTextBounds(text, 0, text.length, textBounds)
            val tw = labelPaint.measureText(text)
            val (px, py) = toPt(node)
            measured[node.id] = MeasuredAtom(
                text = text,
                x = px,
                y = py,
                halfW = tw / 2f + 10f * scale,
                halfH = textBounds.height() / 2f + 9f * scale,
                color = palColor(node.role, pal)
            )
        }

        // Draw aromatic/alicyclic hexagons with inward-interpolated double bonds
        for (hex in graph.hexagons) {
            val (hx, hy) = toPtXY(hex.centerX, hex.centerY)
            drawHexagonOnCanvas(
                canvas = canvas,
                cx = hx,
                cy = hy,
                radius = hex.radius * unitScale,
                startAngleDeg = hex.startAngleDeg,
                doubleEdgeIndices = hex.doubleEdgeIndices,
                color = pal.carbon,
                strokeW = strokeW
            )
        }

        // Draw bonds
        for (bond in graph.bonds) {
            val a1 = atomMap[bond.from] ?: continue
            val a2 = atomMap[bond.to] ?: continue
            val (x1Raw, y1Raw) = toPt(a1)
            val (x2Raw, y2Raw) = toPt(a2)
            val (x1, y1) = trimPoint(x1Raw, y1Raw, x2Raw, y2Raw, measured[a1.id]?.halfW, measured[a1.id]?.halfH)
            val (x2, y2) = trimPoint(x2Raw, y2Raw, x1Raw, y1Raw, measured[a2.id]?.halfW, measured[a2.id]?.halfH)
            val color = if (bond.role != AtomRole.CARBON) palColor(bond.role, pal) else pal.carbon
            drawBondOnCanvas(canvas, x1, y1, x2, y2, bond.order, color, strokeW, doubleGap)
        }

        // Draw heteroatom & group labels centered on node coordinates
        val fm = labelPaint.fontMetrics
        val baselineOffset = -(fm.ascent + fm.descent) / 2f
        for (atom in measured.values) {
            labelPaint.color = atom.color
            canvas.drawText(atom.text, atom.x, atom.y + baselineOffset, labelPaint)
        }
    }

    private fun drawGenericBoxOnCanvas(
        canvas: Canvas,
        label: String,
        bounds: RectF,
        scale: Float,
        pal: ExportPalette
    ) {
        val text = formatChemicalText(label)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pal.carbon
            textSize = 44f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val tw = textPaint.measureText(text)
        val bw = (tw + 64f * scale).coerceAtMost(bounds.width() - 24f * scale)
        val bh = 96f * scale
        val rect = RectF(
            bounds.centerX() - bw / 2f,
            bounds.centerY() - bh / 2f,
            bounds.centerX() + bw / 2f,
            bounds.centerY() + bh / 2f
        )
        canvas.drawRoundRect(rect, 20f * scale, 20f * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.pillBg })
        canvas.drawRoundRect(
            rect, 20f * scale, 20f * scale,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal.border
                style = Paint.Style.STROKE
                strokeWidth = 3f * scale
            }
        )
        val fm = textPaint.fontMetrics
        canvas.drawText(text, bounds.centerX(), bounds.centerY() - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawHexagonOnCanvas(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        startAngleDeg: Float,
        doubleEdgeIndices: Set<Int>,
        color: Int,
        strokeW: Float
    ) {
        val outerX = FloatArray(6)
        val outerY = FloatArray(6)
        val innerX = FloatArray(6)
        val innerY = FloatArray(6)
        val innerR = radius * 0.78f
        for (i in 0 until 6) {
            val rad = (startAngleDeg + i * 60.0) * PI / 180.0
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            outerX[i] = cx + radius * c
            outerY[i] = cy + radius * s
            innerX[i] = cx + innerR * c
            innerY[i] = cy + innerR * s
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 6) {
            val next = (i + 1) % 6
            paint.strokeWidth = strokeW
            canvas.drawLine(outerX[i], outerY[i], outerX[next], outerY[next], paint)
            if (i in doubleEdgeIndices) {
                val dx = innerX[next] - innerX[i]
                val dy = innerY[next] - innerY[i]
                val inset = 0.08f
                paint.strokeWidth = strokeW * 0.90f
                canvas.drawLine(
                    innerX[i] + dx * inset,
                    innerY[i] + dy * inset,
                    innerX[next] - dx * inset,
                    innerY[next] - dy * inset,
                    paint
                )
            }
        }
    }

    private fun palColor(role: AtomRole, pal: ExportPalette): Int = when (role) {
        AtomRole.CARBON -> pal.carbon
        AtomRole.OXYGEN -> pal.oxygen
        AtomRole.NITROGEN -> pal.nitrogen
        AtomRole.HALOGEN -> pal.halogen
        AtomRole.SULFUR -> pal.sulfur
        AtomRole.METAL -> pal.metal
        AtomRole.ACCENT -> pal.primary
        AtomRole.NEUTRAL_LABEL -> pal.carbon
    }

    private fun trimPoint(
        ox: Float, oy: Float, tx: Float, ty: Float,
        halfW: Float?, halfH: Float?
    ): Pair<Float, Float> {
        if (halfW == null || halfH == null) return ox to oy
        val dx = tx - ox
        val dy = ty - oy
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 1f) return ox to oy
        val ux = dx / len
        val uy = dy / len
        val tX = if (abs(ux) > 0.001f) halfW / abs(ux) else Float.POSITIVE_INFINITY
        val tY = if (abs(uy) > 0.001f) halfH / abs(uy) else Float.POSITIVE_INFINITY
        val d = min(min(tX, tY), len * 0.48f)
        return (ox + ux * d) to (oy + uy * d)
    }

    private fun drawBondOnCanvas(
        canvas: Canvas,
        x1: Float, y1: Float, x2: Float, y2: Float,
        order: BondOrder, color: Int, strokeW: Float, gap: Float
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 1f) return
        val ux = dx / len
        val uy = dy / len
        val nx = -uy
        val ny = ux

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            this.strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
        }

        when (order) {
            BondOrder.SINGLE -> canvas.drawLine(x1, y1, x2, y2, paint)
            BondOrder.DOUBLE_CENTER -> {
                val h = gap / 2f
                canvas.drawLine(x1 + nx * h, y1 + ny * h, x2 + nx * h, y2 + ny * h, paint)
                canvas.drawLine(x1 - nx * h, y1 - ny * h, x2 - nx * h, y2 - ny * h, paint)
            }
            BondOrder.DOUBLE_LEFT -> {
                canvas.drawLine(x1, y1, x2, y2, paint)
                val inset = len * 0.14f
                paint.strokeWidth = strokeW * 0.9f
                canvas.drawLine(
                    x1 + ux * inset + nx * gap, y1 + uy * inset + ny * gap,
                    x2 - ux * inset + nx * gap, y2 - uy * inset + ny * gap,
                    paint
                )
            }
            BondOrder.DOUBLE_RIGHT -> {
                canvas.drawLine(x1, y1, x2, y2, paint)
                val inset = len * 0.14f
                paint.strokeWidth = strokeW * 0.9f
                canvas.drawLine(
                    x1 + ux * inset - nx * gap, y1 + uy * inset - ny * gap,
                    x2 - ux * inset - nx * gap, y2 - uy * inset - ny * gap,
                    paint
                )
            }
            BondOrder.TRIPLE -> {
                canvas.drawLine(x1, y1, x2, y2, paint)
                paint.strokeWidth = strokeW * 0.9f
                canvas.drawLine(x1 + nx * gap, y1 + ny * gap, x2 + nx * gap, y2 + ny * gap, paint)
                canvas.drawLine(x1 - nx * gap, y1 - ny * gap, x2 - nx * gap, y2 - ny * gap, paint)
            }
            BondOrder.WEDGE -> {
                val baseHalf = gap * 0.72f
                val path = Path().apply {
                    moveTo(x1, y1)
                    lineTo(x2 + nx * baseHalf, y2 + ny * baseHalf)
                    lineTo(x2 - nx * baseHalf, y2 - ny * baseHalf)
                    close()
                }
                canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    style = Paint.Style.FILL
                })
            }
            BondOrder.DASH -> {
                val baseHalf = gap * 0.68f
                val steps = 5
                paint.strokeWidth = strokeW * 0.72f
                for (i in 1..steps) {
                    val t = i.toFloat() / steps.toFloat()
                    val mx = x1 + dx * t
                    val my = y1 + dy * t
                    val hw = baseHalf * t
                    canvas.drawLine(mx + nx * hw, my + ny * hw, mx - nx * hw, my - ny * hw, paint)
                }
            }
        }
    }

    fun savePngToUri(context: Context, uri: Uri, bitmap: Bitmap): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                throw IllegalStateException("PNG compression failed")
            }
        } ?: throw IllegalStateException("Could not open output stream")
    }

    fun sharePngViaFileProvider(
        context: Context,
        bitmap: Bitmap,
        fileNamePrefix: String = "labrac_scheme"
    ): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "scheme_exports").apply { mkdirs() }
        val safePrefix = fileNamePrefix.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "labrac_scheme" }
        val file = File(dir, "${safePrefix}_${System.currentTimeMillis()}.png")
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
        val chooser = Intent.createChooser(shareIntent, "Share Reaction Scheme PNG").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
