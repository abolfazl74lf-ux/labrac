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
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.ui.prelab.bridge.PreLabAssetBridge
import com.example.ui.prelab.data.ArrowStyle
import com.example.ui.prelab.data.PreLabCanvasDefaults
import com.example.ui.prelab.data.PreLabElement
import com.example.ui.prelab.data.PreLabRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * High-resolution smart-bbox off-screen Canvas renderer and PNG / A4 PDF exporter for Pre-Lab sheets.
 * Automatically frames all placed elements (+48 world units margin) regardless of canvas expansion,
 * renders full unclipped Persian/English text with proper bidi direction, offset arrow micro-labels,
 * and redesigned Safety Precaution Cards.
 */
object PreLabExporter {

    private const val EXPORTS_CACHE_DIR = "exports"
    private const val MAX_EXPORT_DIM_PX = 2400
    private const val EXPORT_MARGIN = 48f
    private const val FOOTER_SPACE = 36f
    const val A4_PDF_WIDTH_PT = 595
    const val A4_PDF_HEIGHT_PT = 842

    /**
     * Renders [elements] tightly framed around their actual content bounding box (+ margin).
     */
    fun renderToBitmap(
        context: Context,
        sheetTitle: String,
        elements: List<PreLabElement>,
        showGrid: Boolean = false
    ): Bitmap {
        val rawBounds = computeExpandedExportBounds(elements)
        val totalWorldW = rawBounds.width.coerceAtLeast(360f)
        val totalWorldH = (rawBounds.height + FOOTER_SPACE).coerceAtLeast(360f)

        val scale = minOf(
            MAX_EXPORT_DIM_PX.toFloat() / totalWorldW,
            MAX_EXPORT_DIM_PX.toFloat() / totalWorldH,
            2.4f
        ).coerceAtLeast(0.5f)

        val bitmapW = (totalWorldW * scale).toInt().coerceIn(480, MAX_EXPORT_DIM_PX)
        val bitmapH = (totalWorldH * scale).toInt().coerceIn(480, MAX_EXPORT_DIM_PX)
        val bitmap = Bitmap.createBitmap(bitmapW, bitmapH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        canvas.save()
        canvas.scale(scale, scale)
        canvas.translate(-rawBounds.left, -rawBounds.top)

        if (showGrid) {
            drawGrid(canvas, rawBounds.left, rawBounds.top, rawBounds.right, rawBounds.bottom + FOOTER_SPACE)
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
                is PreLabElement.SafetyBadgeElement -> drawSafetyCard(canvas, element)
            }
            canvas.restore()
        }

        drawFooter(canvas, sheetTitle, rawBounds.left + 16f, rawBounds.bottom + FOOTER_SPACE - 10f)
        canvas.restore()
        return bitmap
    }

    private fun computeExpandedExportBounds(elements: List<PreLabElement>): PreLabRect {
        val base = PreLabCanvasDefaults.computeContentBounds(elements, margin = EXPORT_MARGIN)
        if (elements.isEmpty()) return base
        var right = base.right
        var bottom = base.bottom
        for (el in elements) {
            when (el) {
                is PreLabElement.TextBoxElement -> {
                    val actualH = max(40f, measureTextBoxLayout(el).height + 28f)
                    bottom = max(bottom, el.y + actualH + EXPORT_MARGIN)
                }
                is PreLabElement.SafetyBadgeElement -> {
                    val note = el.resolvedNote
                    val actualH = if (note.isBlank()) 42f else (42f + measureSafetyNoteLayout(el, note).height + 20f)
                    bottom = max(bottom, el.y + actualH + EXPORT_MARGIN)
                }
                is PreLabElement.StepCardElement -> {
                    val actualH = computeStepCardHeight(el)
                    bottom = max(bottom, el.y + actualH + EXPORT_MARGIN)
                }
                is PreLabElement.ReagentTableElement -> {
                    val effW = el.effectiveWidth()
                    val rowH = 34f
                    val actualH = rowH * (el.normalizedRows().size + 1)
                    right = max(right, el.x + effW + EXPORT_MARGIN)
                    bottom = max(bottom, el.y + actualH + EXPORT_MARGIN)
                }
                else -> Unit
            }
        }
        return base.copy(right = right, bottom = bottom)
    }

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

    suspend fun exportPdfToUri(
        context: Context,
        uri: Uri,
        sheetTitle: String,
        elements: List<PreLabElement>,
        showGrid: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderToBitmap(context, sheetTitle, elements, showGrid)
            val pdf = createFittedA4Pdf(bitmap)
            try {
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

    suspend fun createSharePdfIntent(
        context: Context,
        sheetTitle: String,
        elements: List<PreLabElement>,
        showGrid: Boolean = false
    ): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(exportsCacheDir(context), "${safeFileName(sheetTitle)}.pdf")
            val bitmap = renderToBitmap(context, sheetTitle, elements, showGrid)
            val pdf = createFittedA4Pdf(bitmap)
            try {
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

    suspend fun saveBitmapAsPngToUri(
        context: Context,
        uri: Uri,
        bitmap: Bitmap
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeBitmap = ensureSoftwareBitmap(bitmap)
        runCatching {
            try {
                val out = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Unable to open output destination.")
                out.use { stream ->
                    check(safeBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        "Failed to write high-res PNG."
                    }
                    stream.flush()
                }
            } finally {
                if (safeBitmap !== bitmap && !safeBitmap.isRecycled) safeBitmap.recycle()
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    suspend fun saveBitmapAsPdfToUri(
        context: Context,
        uri: Uri,
        bitmap: Bitmap
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeBitmap = ensureSoftwareBitmap(bitmap)
        runCatching {
            val pdf = createFittedA4Pdf(safeBitmap)
            try {
                val out = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Unable to open PDF destination.")
                out.use { stream ->
                    pdf.writeTo(stream)
                    stream.flush()
                }
            } finally {
                pdf.close()
                if (safeBitmap !== bitmap && !safeBitmap.isRecycled) safeBitmap.recycle()
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    suspend fun createShareBitmapPngIntent(
        context: Context,
        sheetTitle: String,
        bitmap: Bitmap
    ): Result<Intent> = withContext(Dispatchers.IO) {
        val safeBitmap = ensureSoftwareBitmap(bitmap)
        runCatching {
            val file = File(exportsCacheDir(context), "${safeFileName(sheetTitle)}.png")
            try {
                FileOutputStream(file).use { out ->
                    check(safeBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        "Failed to export high-res PNG."
                    }
                    out.flush()
                }
            } finally {
                if (safeBitmap !== bitmap && !safeBitmap.isRecycled) safeBitmap.recycle()
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            buildShareIntent(context, file, "image/png", sheetTitle)
        }
    }

    suspend fun createShareBitmapPdfIntent(
        context: Context,
        sheetTitle: String,
        bitmap: Bitmap
    ): Result<Intent> = withContext(Dispatchers.IO) {
        val safeBitmap = ensureSoftwareBitmap(bitmap)
        runCatching {
            val file = File(exportsCacheDir(context), "${safeFileName(sheetTitle)}.pdf")
            val pdf = createFittedA4Pdf(safeBitmap)
            try {
                FileOutputStream(file).use { out ->
                    pdf.writeTo(out)
                    out.flush()
                }
            } finally {
                pdf.close()
                if (safeBitmap !== bitmap && !safeBitmap.isRecycled) safeBitmap.recycle()
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            buildShareIntent(context, file, "application/pdf", sheetTitle)
        }
    }

    /** Copies hardware-backed Compose GraphicsLayer bitmaps into ARGB_8888 software memory for PNG/PDF encoding. */
    private fun ensureSoftwareBitmap(bitmap: Bitmap): Bitmap {
        return if (bitmap.config == Bitmap.Config.HARDWARE || bitmap.config != Bitmap.Config.ARGB_8888) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
                ?: throw IllegalStateException("Unable to convert captured image to software bitmap.")
        } else {
            bitmap
        }
    }

    /** Auto-picks A4 portrait vs landscape and preserves exact bitmap aspect ratio. */
    private fun createFittedA4Pdf(bitmap: Bitmap): PdfDocument {
        val isLandscape = bitmap.width > bitmap.height
        val pageW = if (isLandscape) A4_PDF_HEIGHT_PT else A4_PDF_WIDTH_PT
        val pageH = if (isLandscape) A4_PDF_WIDTH_PT else A4_PDF_HEIGHT_PT
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
        val page = pdf.startPage(pageInfo)
        page.canvas.drawColor(Color.WHITE)

        val pad = 18f
        val fit = computeAspectFitRect(
            srcW = bitmap.width,
            srcH = bitmap.height,
            target = RectF(pad, pad, pageW - pad, pageH - pad),
            padding = 0f
        )
        page.canvas.drawBitmap(bitmap, null, fit, Paint(Paint.FILTER_BITMAP_FLAG))
        pdf.finishPage(page)
        return pdf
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

    private fun drawGrid(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float) {
        val paint = Paint().apply {
            color = 0xFFE2E8F0.toInt()
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val step = PreLabCanvasDefaults.GRID_SIZE
        var x = kotlin.math.floor(left / step) * step
        while (x <= right) {
            canvas.drawLine(x, top, x, bottom, paint)
            x += step
        }
        var y = kotlin.math.floor(top / step) * step
        while (y <= bottom) {
            canvas.drawLine(left, y, right, y, paint)
            y += step
        }
    }

    private fun measureTextBoxLayout(element: PreLabElement.TextBoxElement): StaticLayout {
        val bgColor = element.backgroundColor.toInt()
        val isTransparent = element.isTransparent || Color.alpha(bgColor) == 0
        val luminance = (Color.red(bgColor) * 0.299 + Color.green(bgColor) * 0.587 + Color.blue(bgColor) * 0.114)
        val textColor = if (!isTransparent && Color.alpha(bgColor) > 128 && luminance < 110) Color.WHITE else 0xFF0F172A.toInt()
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = (element.fontSizeSp * 1.25f).coerceIn(14f, 38f)
            typeface = if (element.isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val innerWidth = (element.width - 28f).toInt().coerceAtLeast(32)
        return StaticLayout.Builder.obtain(
            element.text,
            0,
            element.text.length,
            textPaint,
            innerWidth
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .build()
    }

    private fun drawTextBox(canvas: Canvas, element: PreLabElement.TextBoxElement) {
        val layout = measureTextBoxLayout(element)
        val actualHeight = max(40f, layout.height + 24f)
        val rect = RectF(element.x, element.y, element.x + element.width, element.y + actualHeight)
        val bgColor = element.backgroundColor.toInt()
        val isTransparent = element.isTransparent || Color.alpha(bgColor) == 0
        if (!isTransparent) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bgColor
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, 12f, 12f, fillPaint)
        }
        if (element.showBorder) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = element.borderColor.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            canvas.drawRoundRect(rect, 12f, 12f, borderPaint)
        }

        canvas.save()
        canvas.translate(element.x + 14f, element.y + 12f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun buildStepTitleLayout(element: PreLabElement.StepCardElement): StaticLayout {
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
        }
        val titleWidth = (element.width - 130f).toInt().coerceAtLeast(48)
        return StaticLayout.Builder.obtain(
            element.title,
            0,
            element.title.length,
            titlePaint,
            titleWidth
        ).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR).build()
    }

    private fun buildStepDetailLayout(element: PreLabElement.StepCardElement): StaticLayout? {
        if (element.details.isBlank()) return null
        val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF334155.toInt()
            textSize = 15.5f
        }
        val innerW = (element.width - 32f).toInt().coerceAtLeast(24)
        return StaticLayout.Builder.obtain(
            element.details,
            0,
            element.details.length,
            detailPaint,
            innerW
        ).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR).build()
    }

    private fun computeStepCardHeight(element: PreLabElement.StepCardElement): Float {
        val titleH = max(32f, buildStepTitleLayout(element).height.toFloat())
        val detailLayout = buildStepDetailLayout(element)
        return if (detailLayout != null) {
            16f + titleH + 10f + detailLayout.height + 16f
        } else {
            16f + titleH + 16f
        }
    }

    private fun drawStepCard(canvas: Canvas, element: PreLabElement.StepCardElement) {
        val titleLayout = buildStepTitleLayout(element)
        val detailLayout = buildStepDetailLayout(element)
        val titleH = max(32f, titleLayout.height.toFloat())
        val cardH = if (detailLayout != null) {
            16f + titleH + 10f + detailLayout.height + 16f
        } else {
            16f + titleH + 16f
        }
        val rect = RectF(element.x, element.y, element.x + element.width, element.y + cardH)
        val isTransparent = element.isTransparent || Color.alpha(element.backgroundColor.toInt()) == 0
        if (!isTransparent) {
            val fillColor = if (element.isChecked && element.backgroundColor == 0xFFFFFFFFL) {
                0xFFECFDF5.toInt()
            } else {
                element.backgroundColor.toInt()
            }
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fillColor
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, 16f, 16f, bgPaint)
        }
        if (element.showBorder) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (element.isChecked) 0xFF10B981.toInt() else element.borderColor.toInt()
                strokeWidth = 2.5f
                style = Paint.Style.STROKE
            }
            canvas.drawRoundRect(rect, 16f, 16f, borderPaint)
        }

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
        canvas.drawText(if (element.isChecked) "✓" else element.stepNumber.toString(), cx, cy + 5.5f, badgeTextPaint)

        canvas.save()
        canvas.translate(element.x + 54f, element.y + 15f)
        titleLayout.draw(canvas)
        canvas.restore()

        val hint = element.durationHint?.trim()
        if (!hint.isNullOrEmpty()) {
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isTransparent) 0xB8FFFFFF.toInt() else 0xFFF1F5F9.toInt()
            }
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

        if (detailLayout != null) {
            canvas.save()
            canvas.translate(element.x + 16f, element.y + 16f + titleH + 10f)
            detailLayout.draw(canvas)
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
        if (element.arrowStyle == ArrowStyle.CURVED) {
            val (ctrlX, ctrlY) = element.resolvedControlPoint()
            val path = Path().apply {
                moveTo(sx, sy)
                quadTo(ctrlX, ctrlY, ex, ey)
            }
            canvas.drawPath(path, strokePaint)
            endAngle = atan2((ey - ctrlY).toDouble(), (ex - ctrlX).toDouble())
        } else {
            canvas.drawLine(sx, sy, ex, ey, strokePaint)
            endAngle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
        }

        val headLen = 15f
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

        // Subtle offset micro-label ONLY when user explicitly typed one
        if (element.label.isNotBlank()) {
            val (midX, midY) = element.shaftMidpoint()
            val (nx, ny) = element.labelNormal()
            val labelX = midX + nx * 22f
            val labelY = midY + ny * 22f

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF0F172A.toInt()
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val tw = textPaint.measureText(element.label)
            val pillRect = RectF(
                labelX - tw / 2f - 8f,
                labelY - 11f,
                labelX + tw / 2f + 8f,
                labelY + 10f
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFFFFF.toInt() }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFCBD5E1.toInt()
                strokeWidth = 1f
                style = Paint.Style.STROKE
            }
            canvas.drawRoundRect(pillRect, 8f, 8f, bgPaint)
            canvas.drawRoundRect(pillRect, 8f, 8f, borderPaint)
            canvas.drawText(element.label, labelX, labelY + 4f, textPaint)
        }
    }

    private fun drawImageElement(context: Context, canvas: Canvas, element: PreLabElement.ImageElement) {
        val captionH = if (element.caption.isNullOrBlank()) 0f else 28f
        val outerRect = RectF(element.x, element.y, element.x + element.width, element.y + element.height)
        val frameRect = RectF(element.x, element.y, element.x + element.width, element.y + element.height - captionH)
        val isTransparent = element.isTransparent || Color.alpha(element.backgroundColor.toInt()) == 0
        if (!isTransparent) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = element.backgroundColor.toInt() }
            canvas.drawRoundRect(outerRect, 10f, 10f, bgPaint)
        }

        val decoded = if (PreLabAssetBridge.isSafePreLabAssetPath(context, element.localFilePath)) {
            decodeSampledBitmap(element.localFilePath, frameRect.width().toInt(), frameRect.height().toInt())
        } else {
            null
        }
        if (decoded != null) {
            try {
                val pad = if (isTransparent && !element.showBorder) 2f else 6f
                val fitRect = computeAspectFitRect(decoded.width, decoded.height, frameRect, padding = pad)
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
        if (element.showBorder) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = element.borderColor.toInt()
                strokeWidth = 1.5f
                style = Paint.Style.STROKE
            }
            canvas.drawRoundRect(outerRect, 10f, 10f, borderPaint)
        }

        val caption = element.caption?.trim()
        if (!caption.isNullOrEmpty()) {
            val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF475569.toInt()
                textSize = 14f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(caption, frameRect.centerX(), element.y + element.height - 6f, captionPaint)
        }
    }

    private fun drawReagentTable(canvas: Canvas, element: PreLabElement.ReagentTableElement) {
        val cols = element.safeColumns
        val rows = element.normalizedRows()
        val effW = element.effectiveWidth()
        val weights = FloatArray(cols.size) { idx -> if (idx == 0) 1.35f else 1f }
        val totalWeight = weights.sum().coerceAtLeast(1f)
        val rowH = 34f
        val tableBottom = element.y + rowH * (rows.size + 1)
        val tableRect = RectF(element.x, element.y, element.x + effW, tableBottom)

        val isTransparent = element.isTransparent || Color.alpha(element.backgroundColor.toInt()) == 0
        val isHeaderTransparent = element.isHeaderTransparent || Color.alpha(element.headerColorHex.toInt()) == 0
        val headerColorInt = element.headerColorHex.toInt()
        val headerLum = Color.red(headerColorInt) * 0.299 + Color.green(headerColorInt) * 0.587 + Color.blue(headerColorInt) * 0.114
        val headerTextColor = if (!isHeaderTransparent && headerLum < 125) Color.WHITE else 0xFF0F172A.toInt()

        if (!isTransparent) {
            val bodyBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = element.backgroundColor.toInt() }
            canvas.drawRoundRect(tableRect, 8f, 8f, bodyBg)
        }

        val zebraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x09000000 }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isTransparent) 0xB3CBD5E1.toInt() else 0x1A000000
            strokeWidth = 1.25f
        }
        val headerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = headerTextColor
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            textSize = 14f
        }

        canvas.save()
        val clipPath = Path().apply { addRoundRect(tableRect, 8f, 8f, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        if (!isHeaderTransparent) {
            val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = headerColorInt }
            canvas.drawRect(element.x, element.y, element.x + effW, element.y + rowH, headerBg)
        }
        var colX = element.x
        for (i in cols.indices) {
            val colW = effW * (weights[i] / totalWeight)
            canvas.drawText(cols[i], colX + 10f, element.y + rowH * 0.65f, headerText)
            colX += colW
        }
        if (isHeaderTransparent) {
            val headerLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x730F172A
                strokeWidth = 1.6f
            }
            canvas.drawLine(element.x, element.y + rowH, element.x + effW, element.y + rowH, headerLine)
        }

        rows.forEachIndexed { idx, row ->
            val top = element.y + rowH * (idx + 1)
            if (!isTransparent && idx % 2 == 1) {
                canvas.drawRect(element.x, top, element.x + effW, top + rowH, zebraPaint)
            }
            if (idx > 0) {
                canvas.drawLine(element.x, top, element.x + effW, top, linePaint)
            }
            var x = element.x
            for (i in row.indices) {
                val colW = effW * (weights[i] / totalWeight)
                canvas.drawText(row[i], x + 10f, top + rowH * 0.65f, cellText)
                x += colW
            }
        }
        canvas.restore()

        if (element.showBorder) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = element.borderColor.toInt()
                strokeWidth = 1.8f
                style = Paint.Style.STROKE
            }
            canvas.drawRoundRect(tableRect, 8f, 8f, borderPaint)
        }
    }

    private fun measureSafetyNoteLayout(
        element: PreLabElement.SafetyBadgeElement,
        note: String
    ): StaticLayout {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            textSize = 14.5f
        }
        val innerW = (element.width - 24f).toInt().coerceAtLeast(48)
        return StaticLayout.Builder.obtain(
            note,
            0,
            note.length,
            textPaint,
            innerW
        ).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR).build()
    }

    private fun drawSafetyCard(canvas: Canvas, element: PreLabElement.SafetyBadgeElement) {
        val note = element.resolvedNote
        val headerH = 42f
        val noteLayout = if (note.isNotBlank()) measureSafetyNoteLayout(element, note) else null
        val cardH = if (noteLayout != null) {
            headerH + noteLayout.height + 20f
        } else {
            headerH
        }

        val cardRect = RectF(element.x, element.y, element.x + element.width, element.y + cardH)
        val hazardColor = element.badgeType.colorHex.toInt()
        val isTransparent = element.isTransparent || Color.alpha(element.backgroundColor.toInt()) == 0

        if (!isTransparent) {
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = element.backgroundColor.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(cardRect, 14f, 14f, bodyPaint)
        }

        // Colored top header strip clipped cleanly to rounded top corners
        canvas.save()
        val clipPath = Path().apply {
            addRoundRect(cardRect, 14f, 14f, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hazardColor }
        canvas.drawRect(element.x, element.y, element.x + element.width, element.y + headerH, headerPaint)
        canvas.restore()

        if (element.showBorder) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = element.borderColor.toInt()
                strokeWidth = 2f
                style = Paint.Style.STROKE
            }
            canvas.drawRoundRect(cardRect, 14f, 14f, borderPaint)
        }

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = element.badgeType.textColorHex.toInt()
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText(
            "⚠ ${element.badgeType.displayLabel}",
            element.x + 12f,
            element.y + 27f,
            headerTextPaint
        )

        if (noteLayout != null) {
            canvas.save()
            canvas.translate(element.x + 12f, element.y + headerH + 10f)
            noteLayout.draw(canvas)
            canvas.restore()
        }
    }

    private fun drawFooter(canvas: Canvas, sheetTitle: String, x: Float, y: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = 13f
        }
        val label = "LabRAC Pre-Lab Sheet • ${sheetTitle.ifBlank { "Untitled" }}"
        canvas.drawText(label, x, y, paint)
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
