package com.example.ui.calculators.phstrip

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.sqrt

/**
 * Summary statistics computed over a list of saved pH strip measurements.
 */
data class PhMeasurementStats(
    val count: Int,
    val meanPh: Double,
    val stdDevPh: Double,
    val minPh: Double,
    val maxPh: Double
)

/**
 * Self-contained OOXML Excel (`.xlsx`) and Plain Text (`.txt`) exporter for saved
 * 4-Row pH Strip Analyzer measurements.
 *
 * Uses Android's built-in [ZipOutputStream] to produce standards-compliant `.xlsx` workbooks
 * with true numeric cells (`t="n"`), bold styled headers, summary statistics, and full XML escaping
 * for Unicode / Persian / special characters.
 */
object PhExcelExporter {

    private val fileTimestampFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)

    private val fullTimestampFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    private val compactRowTimeFormat: SimpleDateFormat
        get() = SimpleDateFormat("HH:mm", Locale.US)

    private val dateDayFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyyMMdd", Locale.US)

    private val otherDayRowTimeFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMM d • HH:mm", Locale.US)

    fun defaultXlsxFilename(nowMillis: Long = System.currentTimeMillis()): String =
        "pH_Measurements_${fileTimestampFormat.format(Date(nowMillis))}.xlsx"

    fun defaultTextFilename(nowMillis: Long = System.currentTimeMillis()): String =
        "pH_Measurements_${fileTimestampFormat.format(Date(nowMillis))}.txt"

    fun formatFullTimestamp(timestampMillis: Long): String =
        fullTimestampFormat.format(Date(timestampMillis))

    fun formatCompactRowTimestamp(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val sameDay = dateDayFormat.format(Date(timestampMillis)) == dateDayFormat.format(Date(nowMillis))
        return if (sameDay) {
            compactRowTimeFormat.format(Date(timestampMillis))
        } else {
            otherDayRowTimeFormat.format(Date(timestampMillis))
        }
    }

    fun computeStats(measurements: List<SavedPhMeasurement>): PhMeasurementStats {
        if (measurements.isEmpty()) {
            return PhMeasurementStats(0, 0.0, 0.0, 0.0, 0.0)
        }
        val values = measurements.map { it.predictedPh }
        val mean = values.average()
        val variance = if (values.size > 1) {
            values.sumOf { (it - mean) * (it - mean) } / values.size
        } else {
            0.0
        }
        val stdDev = sqrt(variance)
        return PhMeasurementStats(
            count = values.size,
            meanPh = mean,
            stdDevPh = stdDev,
            minPh = values.minOrNull() ?: 0.0,
            maxPh = values.maxOrNull() ?: 0.0
        )
    }

    /**
     * Escapes text safely for XML 1.0 attributes/elements and strips invalid XML control characters.
     */
    fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            val code = ch.code
            val isValidXmlChar = code == 0x9 || code == 0xA || code == 0xD ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (!isValidXmlChar) continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Generates a formatted UTF-8 plain-text lab report containing metadata, summary stats,
     * and cleanly aligned measurement rows.
     */
    fun generatePlainTextReport(
        measurements: List<SavedPhMeasurement>,
        stripProfileName: String,
        calibrationPointsCount: Int,
        exportTimestampMillis: Long = System.currentTimeMillis()
    ): String {
        val stats = computeStats(measurements)
        val exportTime = formatFullTimestamp(exportTimestampMillis)
        val maxNameLen = (measurements.maxOfOrNull { it.sampleName.length } ?: 11).coerceIn(11, 28)

        return buildString {
            appendLine("LabRAC — 4-Row pH Strip Analyzer")
            appendLine("====================================================")
            appendLine("Strip Profile      : $stripProfileName")
            appendLine("Calibration Points : $calibrationPointsCount")
            appendLine("Exported           : $exportTime")
            appendLine()
            appendLine("Summary Statistics")
            appendLine("----------------------------------------------------")
            appendLine("Count (N) : ${stats.count}")
            if (stats.count > 0) {
                appendLine(
                    String.format(
                        Locale.US,
                        "Mean ± SD : %.2f ± %.2f",
                        stats.meanPh,
                        stats.stdDevPh
                    )
                )
                appendLine(
                    String.format(
                        Locale.US,
                        "Range     : %.2f – %.2f",
                        stats.minPh,
                        stats.maxPh
                    )
                )
            }
            appendLine()
            appendLine("Saved Measurements")
            appendLine("----------------------------------------------------")
            measurements.forEach { m ->
                val paddedName = m.sampleName.padEnd(maxNameLen, ' ')
                val phStr = String.format(Locale.US, "pH %.2f", m.predictedPh)
                val tsStr = formatFullTimestamp(m.timestampMillis)
                appendLine("#${m.index} | $paddedName | $phStr | $tsStr")
            }
        }
    }

    /**
     * Writes a standards-compliant OOXML `.xlsx` workbook to [outputStream].
     */
    fun writeXlsxWorkbook(
        outputStream: OutputStream,
        measurements: List<SavedPhMeasurement>,
        stripProfileName: String,
        calibrationPointsCount: Int,
        exportTimestampMillis: Long = System.currentTimeMillis()
    ) {
        val sheetXml = buildWorksheetXml(
            measurements = measurements,
            stripProfileName = stripProfileName,
            calibrationPointsCount = calibrationPointsCount,
            exportTimestampMillis = exportTimestampMillis
        )
        ZipOutputStream(outputStream).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", CONTENT_TYPES_XML)
            writeZipEntry(zos, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zos, "xl/workbook.xml", WORKBOOK_XML)
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            writeZipEntry(zos, "xl/styles.xml", STYLES_XML)
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    fun buildXlsxBytes(
        measurements: List<SavedPhMeasurement>,
        stripProfileName: String,
        calibrationPointsCount: Int,
        exportTimestampMillis: Long = System.currentTimeMillis()
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        writeXlsxWorkbook(
            outputStream = baos,
            measurements = measurements,
            stripProfileName = stripProfileName,
            calibrationPointsCount = calibrationPointsCount,
            exportTimestampMillis = exportTimestampMillis
        )
        return baos.toByteArray()
    }

    /**
     * Writes an `.xlsx` workbook into app cache and returns its [FileProvider] content [Uri]
     * for sharing via `Intent.ACTION_SEND`.
     */
    fun createShareableXlsxUri(
        context: Context,
        measurements: List<SavedPhMeasurement>,
        stripProfileName: String,
        calibrationPointsCount: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Uri {
        val dir = File(context.cacheDir, "ph_exports").apply { mkdirs() }
        val file = File(dir, defaultXlsxFilename(nowMillis))
        file.outputStream().use { out ->
            writeXlsxWorkbook(
                outputStream = out,
                measurements = measurements,
                stripProfileName = stripProfileName,
                calibrationPointsCount = calibrationPointsCount,
                exportTimestampMillis = nowMillis
            )
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * Writes a `.txt` report into app cache and returns its [FileProvider] content [Uri]
     * for sharing via `Intent.ACTION_SEND`.
     */
    fun createShareableTextUri(
        context: Context,
        measurements: List<SavedPhMeasurement>,
        stripProfileName: String,
        calibrationPointsCount: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Uri {
        val dir = File(context.cacheDir, "ph_exports").apply { mkdirs() }
        val file = File(dir, defaultTextFilename(nowMillis))
        val report = generatePlainTextReport(
            measurements = measurements,
            stripProfileName = stripProfileName,
            calibrationPointsCount = calibrationPointsCount,
            exportTimestampMillis = nowMillis
        )
        file.writeText(report, StandardCharsets.UTF_8)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private fun colLetter(colIndexZeroBased: Int): String {
        var idx = colIndexZeroBased
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A'.code + (idx % 26)).toChar())
            idx = (idx / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun inlineStrCell(row1Based: Int, col0Based: Int, value: String, styleId: Int = 0): String {
        val ref = "${colLetter(col0Based)}$row1Based"
        val escaped = escapeXml(value)
        return """<c r="$ref" s="$styleId" t="inlineStr"><is><t xml:space="preserve">$escaped</t></is></c>"""
    }

    private fun numericCell(row1Based: Int, col0Based: Int, value: Double, styleId: Int = 0): String {
        val ref = "${colLetter(col0Based)}$row1Based"
        val safeVal = if (value.isFinite()) value else 0.0
        return """<c r="$ref" s="$styleId" t="n"><v>$safeVal</v></c>"""
    }

    private fun intCell(row1Based: Int, col0Based: Int, value: Int, styleId: Int = 0): String {
        val ref = "${colLetter(col0Based)}$row1Based"
        return """<c r="$ref" s="$styleId" t="n"><v>$value</v></c>"""
    }

    internal fun buildWorksheetXml(
        measurements: List<SavedPhMeasurement>,
        stripProfileName: String,
        calibrationPointsCount: Int,
        exportTimestampMillis: Long
    ): String {
        val stats = computeStats(measurements)
        val exportTimeStr = formatFullTimestamp(exportTimestampMillis)

        val rows = StringBuilder()

        // Row 1: Title
        rows.append("""<row r="1" ht="24" customHeight="1">""")
        rows.append(inlineStrCell(1, 0, "LabRAC — 4-Row pH Strip Analyzer", styleId = 1))
        rows.append("</row>")

        // Row 2: Metadata Info Block
        rows.append("""<row r="2">""")
        rows.append(inlineStrCell(2, 0, "Strip Profile", styleId = 4))
        rows.append(inlineStrCell(2, 1, stripProfileName, styleId = 0))
        rows.append(inlineStrCell(2, 2, "Calibration Points", styleId = 4))
        rows.append(intCell(2, 3, calibrationPointsCount, styleId = 0))
        rows.append(inlineStrCell(2, 4, "Exported: $exportTimeStr", styleId = 0))
        rows.append("</row>")

        // Row 3: Blank spacer
        rows.append("""<row r="3"/>""")

        // Row 4: Summary Header Row
        rows.append("""<row r="4" ht="20" customHeight="1">""")
        rows.append(inlineStrCell(4, 0, "Count (N)", styleId = 2))
        rows.append(inlineStrCell(4, 1, "Mean pH", styleId = 2))
        rows.append(inlineStrCell(4, 2, "Std Dev", styleId = 2))
        rows.append(inlineStrCell(4, 3, "Min pH", styleId = 2))
        rows.append(inlineStrCell(4, 4, "Max pH", styleId = 2))
        rows.append("</row>")

        // Row 5: Summary Numeric Values Row (2-decimal numeric cells for Excel formulas/charts)
        rows.append("""<row r="5">""")
        rows.append(intCell(5, 0, stats.count, styleId = 5))
        rows.append(numericCell(5, 1, stats.meanPh, styleId = 3))
        rows.append(numericCell(5, 2, stats.stdDevPh, styleId = 3))
        rows.append(numericCell(5, 3, stats.minPh, styleId = 3))
        rows.append(numericCell(5, 4, stats.maxPh, styleId = 3))
        rows.append("</row>")

        // Row 6: Blank spacer
        rows.append("""<row r="6"/>""")

        // Row 7: Data Table Header Row (Bold Styled)
        rows.append("""<row r="7" ht="21" customHeight="1">""")
        rows.append(inlineStrCell(7, 0, "#", styleId = 2))
        rows.append(inlineStrCell(7, 1, "Sample Name", styleId = 2))
        rows.append(inlineStrCell(7, 2, "Predicted pH", styleId = 2))
        rows.append(inlineStrCell(7, 3, "Strip Profile", styleId = 2))
        rows.append(inlineStrCell(7, 4, "Timestamp", styleId = 2))
        rows.append("</row>")

        // Rows 8+: Data rows
        measurements.forEachIndexed { idx, m ->
            val r = 8 + idx
            val profileLabel = m.stripProfileName.ifBlank { stripProfileName }
            rows.append("""<row r="$r">""")
            rows.append(intCell(r, 0, m.index, styleId = 5))
            rows.append(inlineStrCell(r, 1, m.sampleName, styleId = 0))
            rows.append(numericCell(r, 2, m.predictedPh, styleId = 3))
            rows.append(inlineStrCell(r, 3, profileLabel, styleId = 0))
            rows.append(inlineStrCell(r, 4, formatFullTimestamp(m.timestampMillis), styleId = 0))
            rows.append("</row>")
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <cols>
    <col min="1" max="1" width="12" customWidth="1"/>
    <col min="2" max="2" width="28" customWidth="1"/>
    <col min="3" max="3" width="16" customWidth="1"/>
    <col min="4" max="4" width="24" customWidth="1"/>
    <col min="5" max="5" width="24" customWidth="1"/>
  </cols>
  <sheetData>$rows</sheetData>
</worksheet>"""
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="pH Measurements" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    // Style IDs:
    // 0 = Normal
    // 1 = Bold Title (13pt)
    // 2 = Bold Table Header (light purple tint fill)
    // 3 = Numeric 2-decimal (0.00)
    // 4 = Bold Label
    // 5 = Integer Centered
    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="1">
    <numFmt numFmtId="164" formatCode="0.00"/>
  </numFmts>
  <fonts count="3">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="13"/><color rgb="FF4A148C"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF1F1F1F"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFEDE7F6"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFD1C4E9"/></left>
      <right style="thin"><color rgb="FFD1C4E9"/></right>
      <top style="thin"><color rgb="FFD1C4E9"/></top>
      <bottom style="thin"><color rgb="FFD1C4E9"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="6">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="2" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="1" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="center"/></xf>
  </cellXfs>
</styleSheet>"""
}
