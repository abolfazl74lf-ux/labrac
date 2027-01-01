package com.example.ui.prelab.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabCanvasDefaults
import com.example.ui.prelab.data.PreLabElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-resolution off-screen Canvas renderer and PNG / A4 PDF exporter for Pre-Lab sheets.
 * Uses `${context.packageName}.fileprovider` for Share intents and SAF URIs for Save As flows.
 */
object PreLabExporter {

    private const val EXPORTS_CACHE_DIR = "exports"
    const val DEFAULT_EXPORT_WIDTH_PX = 1654 // A4 @ 200 DPI (memory-safe, crisp print quality)
    const val DEFAULT_EXPORT_HEIGHT_PX = 2339
    const val A4_PDF_WIDTH_PT = 595
    const val A4_PDF_HEIGHT_PT = 842

    /**
     * Renders [elements] onto a white A4 portrait [Bitmap] using logical coordinates
     * from [PreLabCanvasDefaults.CANVAS_WIDTH] x [PreLabCanvasDefaults.CANVAS_HEIGHT].
     */
    fun renderToBitmap(
        context: Context,
        sheetTitle: String,
        elements: List<PreLabElement>,
        showGrid: Boolean = false,
        targetWidthPx: Int = DEFAULT_EXPORT_WIDTH_PX,
        targetHeightPx: Int = DEFAULT_EXPORT_HEIGHT_PX
    ): Bitmap {
        val safeW = targetWidthPx.coerceIn(400, 3000)
        val safeH = targetHeightPx.coerceIn(560, 4200)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val scaleX = safeW / PreLabCanvasDefaults.CANVAS_WIDTH
        val scaleY = safeH / PreLabCanvasDefaults.CANVAS_HEIGHT
        val scale = minOf(scaleX, scaleY)
        val offsetX = (safeW - PreLabCanvasDefaults.CANVAS_WIDTH * scale) / 2f
        val offsetY = (safeH - PreLabCanvasDefaults.CANVAS_HEIGHT * scale) / 2f

        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        if (showGrid) {
            drawGrid(canvas)
        }

        val sorted = elements.sortedBy { it.zIndex }
        for (element in sorted) {
            canvas.save()
            if (element.rotation != 0f && element !is PreLabElement.ArrowConnectorElement) {
                canvas.rotate(
                    element.rotation,
                    element.x + element.width / 2f,
                    element.y + element.height / 2f
                )
            }
            when (element) {
                is PreLabElement.TextBoxElement -> drawTextBox(canvas, element)
                is PreLabElement.StepCardElement -> drawStepCard(canvas, element)
                is PreLabElement.ArrowConnectorElement -> drawArrowConnector(canvas, element)
                is PreLabElement.ImageElement -> drawImageElement(context, canvas, element)
                is PreLabElement.ReagentTableElement -> drawReagentTable(canvas, element)
                is PreLabElement.SafetyBadgeElement -> drawSafetyBadge(canvas, element)
            }
            canvas.restore()
        }

        drawFooter(canvas, sheetTitle)
        canvas.restore()
        return bitmap
    }

    /**
     * Writes the rendered PNG directly to a Storage Access Framework [Uri].
     */
    suspend fun exportPngToUri(
        context: Context,
        uri: Uri,
        sheetTitle: String,
        elements: List<PreLabElement>,
        showGrid: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderToBitmap(context, sheetTitle, elements, showGrid)
            try {
                val out = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Unable to open output destination.")
                out.use { stream ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        "Failed to write PNG."
                    }
                    stream.flush()
                }
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    /**
     * Writes a single-page A4 PDF directly to a Storage Access Framework [Uri].
     */
    suspend fun exportPdfToUri(
        context: Context,
        uri: Uri,
        sheetTitle: String,
        elements: List<PreLabElement>,
        showGrid: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderToBitmap(context, sheetTitle, elements, showGrid)
            val pdf = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    A4_PDF_WIDTH_PT,
                    A4_PDF_HEIGHT_PT,
                    1
                ).create()
                val page = pdf.startPage(pageInfo)
                val destRect = Rect(0, 0, A4_PDF_WIDTH_PT, A4_PDF_HEIGHT_PT)
                page.canvas.drawBitmap(bitmap, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)

                val out = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Unable to open PDF destination.")
                out.use { stream ->
                    pdf.writeTo(stream)
                    stream.flush()
                }
            } finally {
                pdf.close()
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    /**
     * Exports a PNG to `cacheDir/exports/` and returns a ready-to-launch Share [Intent].
     */
    suspend fun createSharePngIntent(
        context: Context,
        sheetTitle: String,
        elements: List<PreLabElement>,
        showGrid: Boolean = false
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(exportsCacheDir(context), "${safeFileName(sheetTitle)}.png")
            val bitmap = renderToBitmap(context, sheetTitle, elements, showGrid)
            try {
                FileOutputStream(file).use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        "Failed to export PNG."
                    }
                    out.flush()
                }
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            buildShareIntent(context, file, "image/png", sheetTitle)
        }
    }

    /**
     * Exports an A4 PDF to `cacheDir/exports/` and returns a ready-to-launch Share [Intent].
     */
    suspend fun createSharePdfIntent(
        context: Context,
        sheetTitle: String,
        elements: List<PreLabElement>,
        showGrid: Boolean = false
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(exportsCacheDir(context), "${safeFileName(sheetTitle)}.pdf")
            val bitmap = renderToBitmap(context, sheetTitle, elements, showGrid)
            val pdf = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    A4_PDF_WIDTH_PT,
                    A4_PDF_HEIGHT_PT,
                    1
                ).create()
                val page = pdf.startPage(pageInfo)
                page.canvas.drawBitmap(
                    bitmap,
                    null,
                    Rect(0, 0, A4_PDF_WIDTH_PT, A4_PDF_HEIGHT_PT),
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )
                pdf.finishPage(page)
                FileOutputStream(file).use { out ->
                    pdf.writeTo(out)
                    out.flush()
                }
            } finally {
                pdf.close()
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            buildShareIntent(context, file, "application/pdf", sheetTitle)
        }
    }

    fun suggestedFileName(sheetTitle: String, extension: String): String =
        "${safeFileName(sheetTitle)}.$extension"

    private fun exportsCacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, EXPORTS_CACHE_DIR).apply { mkdirs() }

    private fun buildShareIntent(
        context: Context,
        file: File,
        mimeType: String,
        title: String
    ): Intent {
        val contentUri = FileProvider.getUriForFile(
            context.applicationContext,
            "${context.applicationContext.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Pre-Lab Sheet" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun safeFileName(title: String): String {
        return title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "prelab_sheet" }
    }

    private fun drawGrid(canvas: Canvas) {
        val paint = Paint().apply {
            color = 0xFFE2E8F0.toInt()
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val step = PreLabCanvasDefaults.GRID_SIZE
        var x = step
        while (x < PreLabCanvasDefaults.CANVAS_WIDTH) {
            canvas.drawLine(x, 0f, x, PreLabCanvasDefaults.CANVAS_HEIGHT, paint)
            x += step
        }
        var y = step
        while (y < PreLabCanvasDefaults.CANVAS_HEIGHT) {
            canvas.drawLine(0f, y, PreLabCanvasDefaults.CANVAS_WIDTH, y, paint)
            y += step
        }
    }

    private fun drawTextBox(canvas: Canvas, element: PreLabElement.TextBoxElement) {
        val rect = RectF(element.x, element.y, element.x + element.width, element.y + element.height)
        val bgColor = element.backgroundColor.toInt()
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColor
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = element.borderColor.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(rect, 12f, 12f, fillPaint)
        canvas.drawRoundRect(rect, 12f, 12f, borderPaint)

        val luminance = (Color.red(bgColor) * 0.299 + Color.green(bgColor) * 0.587 + Color.blue(bgColor) * 0.114)
        val textColor = if (Color.alpha(bgColor) > 128 && luminance < 110) Color.WHITE else 0xFF0F172A.toInt()
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = if (element.isBold && element.width >= 600f) 28f else 20f
            typeface = if (element.isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val innerWidth = (element.width - 28f).toInt().coerceAtLeast(24)
        val layout = StaticLayout.Builder.obtain(
            element.text,
            0,
            element.text.length,
            textPaint,
            innerWidth
        ).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()

        canvas.save()
        canvas.translate(element.x + 14f, element.y + 14f)
        canvas.clipRect(0f, 0f, innerWidth.toFloat(), (element.height - 20f).coerceAtLeast(16f))
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawStepCard(canvas: Canvas, element: PreLabElement.StepCardElement) {
        val rect = RectF(element.x, element.y, element.x + element.width, element.y + element.height)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (element.isChecked) 0xFFECFDF5.toInt() else 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (element.isChecked) 0xFF10B981.toInt() else 0xFFCBD5E1.toInt()
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
        }
        canvas.drawRoundRect(rect, 16f, 16f, bgPaint)
        canvas.drawRoundRect(rect, 16f, 16f, borderPaint)

        // Step badge circle
        val cx = element.x + 28f
        val cy = element.y + 28f
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (element.isChecked) 0xFF10B981.toInt() else 0xFF6D28D9.toInt()
        }
        canvas.drawCircle(cx, cy, 16f, badgePaint)
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val badgeLabel = if (element.isChecked) "✓" else element.stepNumber.toString()
        canvas.drawText(badgeLabel, cx, cy + 5.5f, badgeTextPaint)

        // Title
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText(
            element.title.take(40),
            element.x + 54f,
            element.y + 34f,
            titlePaint
        )

        // Duration pill
        val hint = element.durationHint?.trim()
        if (!hint.isNullOrEmpty()) {
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF1F5F9.toInt() }
            val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF475569.toInt()
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
            }
            val tw = hintPaint.measureText(hint)
            val pillRect = RectF(
                element.x + element.width - tw - 30f,
                element.y + 14f,
                element.x + element.width - 12f,
                element.y + 38f
            )
            canvas.drawRoundRect(pillRect, 12f, 12f, pillPaint)
            canvas.drawText(hint, pillRect.left + 9f, pillRect.bottom - 7f, hintPaint)
        }

        // Details
        if (element.details.isNotBlank()) {
            val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF334155.toInt()
                textSize = 15.5f
            }
            val innerW = (element.width - 32f).toInt().coerceAtLeast(24)
            val layout = StaticLayout.Builder.obtain(
                element.details,
                0,
                element.details.length,
                detailPaint,
                innerW
            ).build()
            canvas.save()
            canvas.translate(element.x + 16f, element.y + 52f)
            canvas.clipRect(0f, 0f, innerW.toFloat(), (element.height - 62f).coerceAtLeast(16f))
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun drawArrowConnector(canvas: Canvas, element: PreLabElement.ArrowConnectorElement) {
        val sx = element.startX
        val sy = element.startY
        val ex = element.endX
        val ey = element.endY

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF334155.toInt()
            strokeWidth = 3f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        val endAngle: Double
        val labelX: Float
        val labelY: Float

        if (element.arrowStyle == ArrowStyle.CURVED) {
            val mx = (sx + ex) / 2f
            val my = (sy + ey) / 2f
            val dx = ex - sx
            val dy = ey - sy
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val ctrlX = mx + nx * 42f
            val ctrlY = my + ny * 42f
            val path = Path().apply {
                moveTo(sx, sy)
                quadTo(ctrlX, ctrlY, ex, ey)
            }
            canvas.drawPath(path, strokePaint)
            endAngle = atan2((ey - ctrlY).toDouble(), (ex - ctrlX).toDouble())
            labelX = 0.25f * sx + 0.5f * ctrlX + 0.25f * ex
            labelY = 0.25f * sy + 0.5f * ctrlY + 0.25f * ey
        } else {
            canvas.drawLine(sx, sy, ex, ey, strokePaint)
            endAngle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
            labelX = (sx + ex) / 2f
            labelY = (sy + ey) / 2f
        }

        // Arrowhead
        val headLen = 14f
        val headAngle = Math.PI / 6.0
        val arrowPath = Path().apply {
            moveTo(ex, ey)
            lineTo(
                (ex - headLen * cos(endAngle - headAngle)).toFloat(),
                (ey - headLen * sin(endAngle - headAngle)).toFloat()
            )
            lineTo(
                (ex - headLen * cos(endAngle + headAngle)).toFloat(),
                (ey - headLen * sin(endAngle + headAngle)).toFloat()
            )
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF334155.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawPath(arrowPath, fillPaint)

        // Optional pill label
        if (element.label.isNotBlank()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF0F172A.toInt()
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val tw = textPaint.measureText(element.label)
            val pillRect = RectF(labelX - tw / 2f - 10f, labelY - 14f, labelX + tw / 2f + 10f, labelY + 12f)
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFCBD5E1.toInt()
                strokeWidth = 1.5f
                style = Paint.Style.STROKE
            }
            canvas.drawRoundRect(pillRect, 10f, 10f, bgPaint)
            canvas.drawRoundRect(pillRect, 10f, 10f, borderPaint)
            canvas.drawText(element.label, labelX, labelY + 4f, textPaint)
        }
    }

    private fun drawImageElement(context: Context, canvas: Canvas, element: PreLabElement.ImageElement) {
        val captionH = if (element.caption.isNullOrBlank()) 0f else 28f
        val frameRect = RectF(element.x, element.y, element.x + element.width, element.y + element.height - captionH)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2E8F0.toInt()
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF8FAFC.toInt() }
        canvas.drawRoundRect(frameRect, 10f, 10f, bgPaint)

        val decoded = if (PreLabAssetBridge.isSafePreLabAssetPath(context, element.localFilePath)) {
            decodeSampledBitmap(element.localFilePath, frameRect.width().toInt(), frameRect.height().toInt())
        } else {
            null
        }
        if (decoded != null) {
            try {
                val fitRect = computeAspectFitRect(decoded.width, decoded.height, frameRect, padding = 6f)
                canvas.drawBitmap(decoded, null, fitRect, Paint(Paint.FILTER_BITMAP_FLAG))
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }
        } else {
            val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF94A3B8.toInt()
                strokeWidth = 1.5f
                style = Paint.Style.STROKE
                pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
            }
            canvas.drawRoundRect(frameRect, 10f, 10f, dashed)
            val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF64748B.toInt()
                textSize = 15f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "${element.sourceType.name} image unavailable",
                frameRect.centerX(),
                frameRect.centerY() + 5f,
                placeholderPaint
            )
        }
        canvas.drawRoundRect(frameRect, 10f, 10f, borderPaint)

        val caption = element.caption?.trim()
        if (!caption.isNullOrEmpty()) {
            val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF475569.toInt()
                textSize = 14f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(caption.take(60), frameRect.centerX(), element.y + element.height - 6f, captionPaint)
        }
    }

    private fun drawReagentTable(canvas: Canvas, element: PreLabElement.ReagentTableElement) {
        val headers = listOf("Reagent", "MW (g/mol)", "Amount", "Equiv.")
        val weights = floatArrayOf(0.42f, 0.20f, 0.22f, 0.16f)
        val rowCount = (element.rows.size + 1).coerceAtLeast(2)
        val rowH = (element.height / rowCount).coerceIn(28f, 48f)
        val tableBottom = element.y + rowH * (element.rows.size + 1)

        val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0F172A.toInt() }
        val zebraBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF8FAFC.toInt() }
        val whiteBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            strokeWidth = 1.5f
        }
        val headerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
        }
        val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            textSize = 14.5f
        }

        // Header row
        canvas.drawRect(element.x, element.y, element.x + element.width, element.y + rowH, headerBg)
        var colX = element.x
        for (i in headers.indices) {
            val colW = element.width * weights[i]
            canvas.drawText(headers[i], colX + 10f, element.y + rowH * 0.65f, headerText)
            colX += colW
        }

        // Data rows
        element.rows.forEachIndexed { idx, row ->
            val top = element.y + rowH * (idx + 1)
            canvas.drawRect(
                element.x,
                top,
                element.x + element.width,
                top + rowH,
                if (idx % 2 == 0) whiteBg else zebraBg
            )
            val values = listOf(row.name, row.mw, row.amount, row.equiv)
            var x = element.x
            for (i in values.indices) {
                val colW = element.width * weights[i]
                canvas.drawText(values[i].take(30), x + 10f, top + rowH * 0.65f, cellText)
                x += colW
            }
            canvas.drawLine(element.x, top + rowH, element.x + element.width, top + rowH, linePaint)
        }

        // Column dividers + outer border
        var divX = element.x
        for (i in 0 until weights.size - 1) {
            divX += element.width * weights[i]
            canvas.drawLine(divX, element.y, divX, tableBottom, linePaint)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF64748B.toInt()
            strokeWidth = 2f
            style = Paint.Style.STROKE
        }
        canvas.drawRect(element.x, element.y, element.x + element.width, tableBottom, borderPaint)
    }

    private fun drawSafetyBadge(canvas: Canvas, element: PreLabElement.SafetyBadgeElement) {
        val rect = RectF(element.x, element.y, element.x + element.width, element.y + element.height)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = element.badgeType.colorHex.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, 24f, 24f, fillPaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = element.badgeType.textColorHex.toInt()
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "⚠ ${element.badgeType.displayLabel}",
            rect.centerX(),
            rect.centerY() + 5.5f,
            textPaint
        )
    }

    private fun drawFooter(canvas: Canvas, sheetTitle: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = 13f
        }
        val label = "LabRAC Pre-Lab Sheet • ${sheetTitle.ifBlank { "Untitled" }}"
        canvas.drawText(label, 48f, PreLabCanvasDefaults.CANVAS_HEIGHT - 24f, paint)
    }

    private fun decodeSampledBitmap(path: String, reqW: Int, reqH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val safeW = reqW.coerceAtLeast(64)
        val safeH = reqH.coerceAtLeast(64)
        var sample = 1
        while (bounds.outWidth / sample > safeW * 2 && bounds.outHeight / sample > safeH * 2) {
            sample *= 2
        }
        return runCatching {
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    private fun computeAspectFitRect(srcW: Int, srcH: Int, target: RectF, padding: Float): RectF {
        val availW = (target.width() - padding * 2f).coerceAtLeast(1f)
        val availH = (target.height() - padding * 2f).coerceAtLeast(1f)
        val scale = minOf(availW / srcW.toFloat(), availH / srcH.toFloat())
        val drawW = srcW * scale
        val drawH = srcH * scale
        val left = target.left + (target.width() - drawW) / 2f
        val top = target.top + (target.height() - drawH) / 2f
        return RectF(left, top, left + drawW, top + drawH)
    }
}
