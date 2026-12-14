package app.signsetu.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.signsetu.data.session.EventType
import app.signsetu.data.session.SessionEvent
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Officer-language text for the report, resolved by the caller from string resources. */
class ReportText(
    val title: String,
    val disclaimer: String,
    val header: List<Pair<String, String>>,
    val time: String,
    val event: String,
    val detail: String,
    val inReplyTo: String,
    val page: (Int, Int) -> String,
    val eventLabel: (EventType) -> String,
    val formatTime: (Long) -> String,
    /** Printed at the top and bottom of every page. */
    val notStatement: String = "",
    /** Heads the section of readings by the app or the officer, kept apart from the subject's own answers. */
    val readings: String = "",
)

class ReportRow(val event: SessionEvent, val question: String?, val detail: String, val reading: Boolean = false)

/** The verification page: [qr] is the payload of the printed QR code (EvidenceIntegrity.qrPayload), [lines] the same
 * values written out for a reader without a scanner. */
class ReportSeal(val qr: String, val lines: List<String>)

/** A titled table printed before the conversation, such as the personal details the subject gave. */
class ReportSection(val title: String, val header: List<String>, val rows: List<List<String>>)

/** Writes the report beside its name and gives it the name only once every byte is on the disk: a full disk, a
 * write that fails or the app being killed mid-export leaves no half PDF for the share sheet to send, and a part left by
 * a dead write is cleared once it is past its grace period (and every one at a restart, which empties the folder). */
internal fun writeReport(
    dir: File,
    name: String,
    bytes: ByteArray,
    write: (File, ByteArray) -> Unit = { file, data -> file.writeBytes(data) },
): File {
    val part = File(dir, name + PART)
    val file = File(dir, name)
    try {
        write(part, bytes)
        if (part.length() != bytes.size.toLong()) throw IOException("short write: ${part.length()} of ${bytes.size} bytes")
        if (!part.renameTo(file)) throw IOException("the finished report could not be named")
    } catch (e: IOException) {
        // Only the half-written part goes: a report already under this name was never touched.
        part.delete()
        throw e
    }
    return file
}

/** The suffix of a report still being written. */
private const val PART = ".part"

/** Builds the session report as an A4 PDF that opens in any reader: one file, no password to pass on. Its seal page
 * carries the signature and the hash-chain head, so a reader can see whether it was altered. */
class SessionReport(private val context: Context) {

    suspend fun export(
        rows: List<ReportRow>,
        text: ReportText,
        drawing: suspend (Long) -> ByteArray?,
        section: ReportSection? = null,
        aiSummary: String? = null,
        certificateText: String? = null,
        chainDigest: String? = null,
        seal: ReportSeal? = null,
        /** Files carried inside the PDF, by name: the person's recorded speech, so the export holds the record whole. */
        attachments: List<Pair<String, ByteArray>> = emptyList(),
    ): File =
        withContext(Dispatchers.IO) {
            purgeStaleExports()
            // Closed here, not inside render(): a throw while laying out a page would otherwise leave the native
            // document open until the collector ran.
            val doc = PdfDocument()
            val pdf = try {
                render(doc, rows, text, drawing, section, aiSummary, certificateText, chainDigest, seal, attachments)
            } finally {
                doc.close()
            }
            val dir = exportsDir(context).apply { mkdirs() }
            try {
                writeReport(dir, "sign-setu-report-${System.currentTimeMillis()}.pdf", pdf)
            } finally {
                pdf.fill(0)
            }
        }

    private suspend fun render(
        pdf: PdfDocument,
        rows: List<ReportRow>,
        text: ReportText,
        drawing: suspend (Long) -> ByteArray?,
        section: ReportSection?,
        aiSummary: String?,
        certificateText: String?,
        chainDigest: String?,
        seal: ReportSeal?,
        attachments: List<Pair<String, ByteArray>>,
    ): ByteArray {
        val pages = mutableListOf<PdfDocument.Page>()
        val titlePaint = pdfText().apply { textSize = 17f; typeface = Typeface.DEFAULT_BOLD }
        val bodyPaint = pdfText().apply { textSize = 10f }
        val smallPaint = pdfText().apply { textSize = 8.5f; color = 0xFF555555.toInt() }
        val headPaint = pdfText().apply { textSize = 9f; typeface = Typeface.DEFAULT_BOLD }
        val rule = Paint().apply { color = 0xFFCCCCCC.toInt(); strokeWidth = 0.6f }
        val noticePaint = pdfText().apply { textSize = 8f; typeface = Typeface.DEFAULT_BOLD }

        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f
        // Lines drawn as outlines, written back as invisible text once the PDF is laid out.
        val hidden = mutableListOf<HiddenLine>()

        fun block(s: String, paint: TextPaint, width: Int): StaticLayout {
            val text = plainLatin(s)
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        }

        fun draw(layout: StaticLayout, x: Float, top: Float) {
            drawLines(canvas!!, layout, 0, layout.lineCount, x, top, pages.size - 1, hidden)
        }

        fun newPage() {
            page?.let { pdf.finishPage(it) }
            val p = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pages.size + 1).create())
            pages += p
            page = p
            canvas = p.canvas
            y = MARGIN
            if (text.notStatement.isNotEmpty()) {
                val notice = block(text.notStatement, noticePaint, PAGE_W - 2 * MARGIN.toInt())
                draw(notice, MARGIN, MARGIN - notice.height - 4)
                draw(notice, MARGIN, PAGE_H - MARGIN - FOOTER + 2)
            }
        }

        fun ensure(height: Float) {
            if (canvas == null || y + height > PAGE_H - MARGIN - FOOTER) newPage()
        }

        // Draws [layout] line by line onto as many pages as it needs, so no text runs off a page's bottom.
        fun flow(layout: StaticLayout, x: Float, onNewPage: () -> Unit = {}) {
            var line = 0
            while (line < layout.lineCount) {
                val room = PAGE_H - MARGIN - FOOTER - y
                var end = line
                while (end < layout.lineCount && layout.getLineBottom(end) - layout.getLineTop(line) <= room) end++
                if (end == line) {
                    newPage(); onNewPage()
                    if (layout.getLineBottom(line) - layout.getLineTop(line) > PAGE_H - MARGIN - FOOTER - y) end = line + 1 else continue
                }
                val top = layout.getLineTop(line).toFloat()
                val height = layout.getLineBottom(end - 1) - top
                drawLines(canvas!!, layout, line, end, x, y - top, pages.size - 1, hidden)
                y += height
                line = end
            }
        }

        newPage()
        val full = PAGE_W - 2 * MARGIN.toInt()
        listOf(block(text.title, titlePaint, full), block(text.disclaimer, smallPaint, full)).forEach { l ->
            draw(l, MARGIN, y); y += l.height + 8
        }
        text.header.forEach { (k, v) ->
            val l = block("$k: $v", bodyPaint, full)
            draw(l, MARGIN, y); y += l.height + 2
        }
        y += 10

        section?.let { s ->
            val widths = listOf(110, full - 110 - 120 - 60, 120, 60)
            fun tableRow(cells: List<String>, paint: TextPaint) {
                val layouts = cells.mapIndexed { i, c -> block(c, paint, widths[i] - 6) }
                val height = layouts.maxOf { it.height }.toFloat() + 6
                ensure(height)
                var x = MARGIN
                layouts.forEachIndexed { i, l -> draw(l, x, y); x += widths[i] }
                y += height
            }
            val title = block(s.title, headPaint, full)
            ensure(title.height + 40f)
            draw(title, MARGIN, y)
            y += title.height + 6
            tableRow(s.header, headPaint)
            canvas!!.drawLine(MARGIN, y - 2, PAGE_W - MARGIN, y - 2, rule)
            s.rows.forEach { tableRow(it, bodyPaint) }
            y += 12
        }

        aiSummary?.takeIf { it.isNotBlank() }?.let { summary ->
            val title = block("MACHINE DRAFT SUMMARY: NOT PART OF THE RECORD", headPaint, full)
            ensure(title.height + 30f)
            draw(title, MARGIN, y)
            y += title.height + 4
            flow(block(summary, smallPaint, full), MARGIN)
            y += 8
            canvas!!.drawLine(MARGIN, y - 2, PAGE_W - MARGIN, y - 2, rule)
            y += 8
        }

        val colTime = MARGIN
        val colEvent = MARGIN + 52
        val colDetail = MARGIN + 160
        val detailWidth = PAGE_W - MARGIN.toInt() - colDetail.toInt()

        fun headerRow() {
            draw(block(text.time, headPaint, 50), colTime, y)
            draw(block(text.event, headPaint, 104), colEvent, y)
            draw(block(text.detail, headPaint, detailWidth), colDetail, y)
            y += 14
            canvas!!.drawLine(MARGIN, y, PAGE_W - MARGIN, y, rule)
            y += 6
        }
        headerRow()

        suspend fun drawRow(row: ReportRow) {
            val detail = block(row.detail, bodyPaint, detailWidth)
            val reply = row.question?.takeIf { it != row.detail }?.let { block("${text.inReplyTo}: $it", smallPaint, detailWidth) }
            val eventLayout = block(text.eventLabel(row.event.type), bodyPaint, 104)
            val image = row.event.drawingId?.let { id -> drawing(id)?.let { decodeForPage(it, detailWidth) } }
            val imageHeight = image?.let { (detailWidth.toFloat() / it.width * it.height).coerceAtMost(260f) } ?: 0f
            val rowHeight = maxOf(detail.height + (reply?.height?.plus(2) ?: 0), eventLayout.height) + imageHeight + 10
            if (rowHeight > PAGE_H - 2 * MARGIN - FOOTER - 40) {
                // Taller than a page: time and event first, then the text flows on, then the picture.
                ensure(eventLayout.height + 20f)
                draw(block(text.formatTime(row.event.ts), bodyPaint, 50), colTime, y)
                draw(eventLayout, colEvent, y)
                flow(detail, colDetail) { headerRow() }
                reply?.let { y += 2; flow(it, colDetail) { headerRow() } }
                image?.let { bmp ->
                    val pageBefore = pages.size
                    ensure(imageHeight + 8)
                    if (pages.size != pageBefore) headerRow()
                    val w = (imageHeight / bmp.height * bmp.width)
                    canvas!!.drawBitmap(bmp, null, Rect(colDetail.toInt(), (y + 4).toInt(), (colDetail + w).toInt(), (y + 4 + imageHeight).toInt()), null)
                    bmp.recycle()
                    y += imageHeight + 4
                }
                y += 10
                canvas!!.drawLine(MARGIN, y - 5, PAGE_W - MARGIN, y - 5, rule)
                return
            }
            val pageBefore = pages.size
            ensure(rowHeight)
            if (pages.size != pageBefore) headerRow()
            draw(block(text.formatTime(row.event.ts), bodyPaint, 50), colTime, y)
            draw(eventLayout, colEvent, y)
            draw(detail, colDetail, y)
            var inner = y + detail.height
            reply?.let { draw(it, colDetail, inner + 2); inner += it.height + 2 }
            image?.let { bmp ->
                val w = (imageHeight / bmp.height * bmp.width)
                canvas!!.drawBitmap(bmp, null, Rect(colDetail.toInt(), (inner + 4).toInt(), (colDetail + w).toInt(), (inner + 4 + imageHeight).toInt()), null)
                bmp.recycle()
            }
            y += rowHeight
            canvas!!.drawLine(MARGIN, y - 5, PAGE_W - MARGIN, y - 5, rule)
        }
        val (readings, conversation) = rows.partition { it.reading }
        conversation.forEach { drawRow(it) }
        if (readings.isNotEmpty()) {
            val title = block(text.readings, headPaint, full)
            ensure(title.height + 40f)
            y += 8
            draw(title, MARGIN, y)
            y += title.height + 6
            headerRow()
            readings.forEach { drawRow(it) }
        }

        certificateText?.takeIf { it.isNotBlank() }?.let { cert ->
            newPage()
            val certTitle = block("STATUTORY ELECTRONIC EVIDENCE CERTIFICATE (SEC. 63 BSA 2023 / SEC. 65B IEA)", headPaint, full)
            draw(certTitle, MARGIN, y)
            y += certTitle.height + 8
            flow(block(cert, smallPaint, full), MARGIN)
            y += 12
        }

        seal?.let { s ->
            newPage()
            val title = block("VERIFICATION SEAL", headPaint, full)
            draw(title, MARGIN, y)
            y += title.height + 8
            val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
                s.qr, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0,
                mapOf(com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M, com.google.zxing.EncodeHintType.MARGIN to 0),
            )
            // Drawn as vector squares, so it scans from print at any zoom.
            val side = 220f
            val cell = side / matrix.width
            val ink = Paint().apply { color = 0xFF000000.toInt(); style = Paint.Style.FILL }
            for (r in 0 until matrix.height) for (c in 0 until matrix.width) if (matrix[c, r]) {
                canvas!!.drawRect(MARGIN + c * cell, y + r * cell, MARGIN + (c + 1) * cell, y + (r + 1) * cell, ink)
            }
            y += side + 12
            val mono = pdfText().apply { textSize = 7.5f; typeface = Typeface.MONOSPACE }
            flow(block(s.lines.joinToString("\n"), mono, full), MARGIN)
        }

        page?.let { pdf.finishPage(it) }

        // Page numbers need the final count, so they are written after the PDF is laid out, by PdfBox.
        val bytes = ByteArrayOutputStream().use { out -> pdf.writeTo(out); out.toByteArray() }
        return numberPages(bytes, text, recordDigest(rows), chainDigest, seal?.qr, attachments, hidden)
    }

    private fun numberPages(bytes: ByteArray, text: ReportText, digest: String, chainDigest: String?, seal: String?, attachments: List<Pair<String, ByteArray>>, hidden: List<HiddenLine>): ByteArray {
        PDFBoxResourceLoader.init(context)
        val chainSuffix = if (!chainDigest.isNullOrBlank()) "   chain $chainDigest" else ""
        return PDDocument.load(bytes).use { doc ->
            val total = doc.numberOfPages
            addTextLayer(doc, hidden, PAGE_H.toFloat())
            for (i in 0 until total) {
                val label = text.page(i + 1, total).filter { it.code < 128 }.ifBlank { "${i + 1} / $total" } + "   record $digest$chainSuffix"
                PDPageContentStream(doc, doc.getPage(i), PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 8f)
                    cs.newLineAtOffset(MARGIN, MARGIN / 2)
                    cs.showText(label)
                    cs.endText()
                }
            }
            // The seal travels in the file's own metadata too, so the app can check a report without a scanner.
            seal?.let { doc.documentInformation.setCustomMetadataValue(SEAL_KEY, it) }
            // Embedded inside the encrypted PDF: each file opens only with the passphrase, and its SHA-256 is the one sealed.
            if (attachments.isNotEmpty()) {
                val files = attachments.associate { (name, data) ->
                    val embedded = com.tom_roush.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile(doc, data.inputStream()).apply {
                        subtype = if (name.endsWith(".wav")) "audio/wav" else "application/octet-stream"
                        size = data.size
                    }
                    name to com.tom_roush.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification().apply { file = name; embeddedFile = embedded }
                }
                val tree = com.tom_roush.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode().apply { names = files }
                doc.documentCatalog.names = (doc.documentCatalog.names ?: com.tom_roush.pdfbox.pdmodel.PDDocumentNameDictionary(doc.documentCatalog)).apply { embeddedFiles = tree }
            }
            ByteArrayOutputStream().use { out -> doc.save(out); out.toByteArray() }
        }
    }

    /** a report left behind by an earlier export is deleted after 15 minutes. */
    private fun purgeStaleExports() {
        val now = System.currentTimeMillis()
        val cutoff = now - 15 * 60 * 1000L
        // A part file can be this export's own write, or another one still running, so only a part older than the grace
        // period is a write that died.
        val partCutoff = now - ExportSweeper.PART_GRACE_MS
        exportsDir(context).listFiles()?.forEach {
            if (!it.isFile) return@forEach
            val dead = if (it.name.endsWith(PART)) it.lastModified() < partCutoff else it.lastModified() < cutoff
            if (dead) it.delete()
        }
    }

    companion object {
        private const val PAGE_W = 595
        private const val PAGE_H = 842
        private const val MARGIN = 40f
        // Room for the page number and the not-a-statement notice under the last row.
        private const val FOOTER = 30f

        const val SEAL_KEY = "SignSetuSeal"

        /** Where exports wait for the share sheet; only needed while it hands them over. */
        fun exportsDir(context: Context) = File(context.cacheDir, "exports")
    }
}

/** Decodes a drawing at no more than twice the printed width: a full-size phone drawing can exceed the heap. */
private fun pdfText() = TextPaint(Paint.ANTI_ALIAS_FLAG)

/** Latin runs drawn without glyph substitution: the PDF keeps no letters behind a substituted glyph, so "fi" in
 * "qualified" and the raised "-" and ":" in "SHA-256" or "05:39" would copy and search as nothing. Other scripts
 * keep their shaping, which Devanagari and Urdu need. */
internal fun plainLatin(s: String): CharSequence {
    val out = android.text.SpannableString(s)
    var i = 0
    while (i < s.length) {
        if (s[i].code >= LATIN_END) { i++; continue }
        val start = i
        while (i < s.length && s[i].code < LATIN_END) i++
        // One span object marks one range: set again, it would move.
        out.setSpan(PlainGlyphs(), start, i, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return out
}

private const val LATIN_END = 0x0250

private class PlainGlyphs : android.text.style.MetricAffectingSpan() {
    override fun updateMeasureState(paint: TextPaint) { paint.fontFeatureSettings = GLYPHS_OFF }
    override fun updateDrawState(paint: TextPaint) { paint.fontFeatureSettings = GLYPHS_OFF }
}

private const val GLYPHS_OFF = "'liga' 0, 'clig' 0, 'calt' 0, 'ccmp' 0"

private fun decodeForPage(bytes: ByteArray, width: Int): android.graphics.Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= width * 2) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** Re-exporting the same session on the device gives the same digest, so an edited copy of the PDF shows. */
fun recordDigest(rows: List<ReportRow>): String {
    val md = MessageDigest.getInstance("SHA-256")
    for (r in rows) with(r.event) {
        // Each field carries its length, so ab+c and a+bc cannot hash the same: the boundary is in the bytes.
        md.update(listOf(id, ts, type, source, lang, text, cardId, lexiconId, drawingId, itemId, reason, shownId, via, r.detail)
            .joinToString("") { field -> field?.let { "${it.toString().length}:$it" } ?: "-1:" }.toByteArray())
        md.update(byteArrayOf(0x1e))
    }
    return md.digest().copyOf(8).toHexString().chunked(4).joinToString("-")
}
