package app.signsetu.export

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.fonts.SystemFonts
import android.text.Layout
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import java.io.File
import java.text.Bidi

/** A line drawn as outlines, kept as text so the PDF can carry its letters: page index, left edge and baseline in
 * page points from the top, the drawn width, the type size and the words. */
internal class HiddenLine(val page: Int, val x: Float, val baseline: Float, val width: Float, val size: Float, val text: String)

/** Indic and Arabic letters: Android gives the PDF their shaped glyphs without the text, so conjuncts, reordered
 * vowel signs and joined Arabic forms would copy out as nothing. */
internal fun isShapedScript(c: Char): Boolean = c.code in 0x0900..0x0DFF || c.code in 0x0600..0x06FF ||
    c.code in 0x0750..0x077F || c.code in 0xFB50..0xFDFF || c.code in 0xFE70..0xFEFF

/** Draws lines [from] until [to] of [layout] with its top-left at ([x], [top]) on the page: a line in a shaped script
 * as outlines, recorded in [hidden] for the text layer; any other line as text. */
internal fun drawLines(canvas: Canvas, layout: Layout, from: Int, to: Int, x: Float, top: Float, page: Int, hidden: MutableList<HiddenLine>) {
    for (line in from until to) {
        val start = layout.getLineStart(line)
        val end = layout.getLineVisibleEnd(line)
        val words = layout.text.subSequence(start, end).toString()
        val lineTop = layout.getLineTop(line).toFloat()
        if (words.none(::isShapedScript)) {
            // Layout draws only the lines the clip reaches.
            canvas.withTranslation(x, top) {
                withClip(0f, lineTop, layout.width.toFloat(), layout.getLineBottom(line).toFloat()) { layout.draw(this) }
            }
            continue
        }
        val left = x + layout.getLineLeft(line)
        val baseline = top + layout.getLineBaseline(line)
        val path = Path()
        layout.paint.getTextPath(words, 0, words.length, left, baseline, path)
        canvas.drawPath(path, Paint(layout.paint).apply { style = Paint.Style.FILL })
        hidden += HiddenLine(page, left, baseline, layout.getLineWidth(line), layout.paint.textSize, words)
    }
}

/** Writes [lines] as invisible text (render mode 3) over their outlines, in visual order as drawn glyphs are, each
 * stretched to its line's width so selecting the line covers it. Characters no font here can encode are left out. */
internal fun addTextLayer(doc: PDDocument, lines: List<HiddenLine>, pageHeight: Float) {
    if (lines.isEmpty()) return
    val fonts = HashMap<String, PDFont?>()
    fun fontFor(c: Char): PDFont? {
        val script = scriptFont(c) ?: return PDType1Font.HELVETICA.takeIf { encodes(it, c.toString()) }
        return fonts.getOrPut(script) { systemFontFile(script)?.let { runCatching { PDType0Font.load(doc, it) }.getOrNull() } }
    }
    for ((page, onPage) in lines.groupBy { it.page }) {
        PDPageContentStream(doc, doc.getPage(page), PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            for (line in onPage) {
                val runs = fontRuns(visualOrder(line.text), ::fontFor)
                if (runs.isEmpty()) continue
                val natural = runs.sumOf { (font, s) -> (font.getStringWidth(s) / 1000f * line.size).toDouble() }.toFloat()
                cs.beginText()
                cs.setRenderingMode(RenderingMode.NEITHER)
                if (natural > 0f) cs.setHorizontalScaling(line.width / natural * 100f)
                cs.newLineAtOffset(line.x, pageHeight - line.baseline)
                for ((font, s) in runs) { cs.setFont(font, line.size); cs.showText(s) }
                cs.endText()
            }
        }
    }
}

/** [text] as it reads on the page left to right: each right-to-left run reversed, the runs in display order. */
internal fun visualOrder(text: String): String {
    val bidi = Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
    if (bidi.isLeftToRight) return text
    val levels = ByteArray(bidi.runCount) { bidi.getRunLevel(it).toByte() }
    val runs = Array<Any>(bidi.runCount) { it }
    Bidi.reorderVisually(levels, 0, runs, 0, runs.size)
    return runs.joinToString("") { r ->
        val i = r as Int
        val s = text.substring(bidi.getRunStart(i), bidi.getRunLimit(i))
        if (bidi.getRunLevel(i) % 2 == 1) s.reversed() else s
    }
}

/** [text] cut into runs that one font draws; a character no font encodes is dropped. */
private fun fontRuns(text: String, fontFor: (Char) -> PDFont?): List<Pair<PDFont, String>> {
    val out = mutableListOf<Pair<PDFont, StringBuilder>>()
    for (c in text) {
        // A space or joiner takes the font of the run it sits in.
        val font = (if (c.isWhitespace() || c.code in 0x200B..0x200D) out.lastOrNull()?.first else null) ?: fontFor(c) ?: continue
        if (!encodes(font, c.toString())) continue
        if (out.lastOrNull()?.first === font) out.last().second.append(c) else out += font to StringBuilder().append(c)
    }
    return out.map { it.first to it.second.toString() }
}

private fun encodes(font: PDFont, s: String) = runCatching { font.encode(s) }.isSuccess

private fun scriptFont(c: Char): String? = when (c.code) {
    in 0x0900..0x097F -> "Devanagari"
    in 0x0980..0x09FF -> "Bengali"
    in 0x0A00..0x0A7F -> "Gurmukhi"
    in 0x0A80..0x0AFF -> "Gujarati"
    in 0x0B00..0x0B7F -> "Oriya"
    in 0x0B80..0x0BFF -> "Tamil"
    in 0x0C00..0x0C7F -> "Telugu"
    in 0x0C80..0x0CFF -> "Kannada"
    in 0x0D00..0x0D7F -> "Malayalam"
    in 0x0600..0x06FF, in 0x0750..0x077F, in 0xFB50..0xFDFF, in 0xFE70..0xFEFF -> "Arabic"
    in 0x0000..0x00FF -> null
    else -> "Sans"
}

/** The phone's own Noto font for [script]: the plain sans face, not the UI cut or a serif. */
private fun systemFontFile(script: String): File? {
    val files = SystemFonts.getAvailableFonts().mapNotNull { it.file }.distinctBy { it.path }
    val name = if (script == "Sans") "Roboto" else if (script == "Arabic") "NotoNaskhArabic" else "NotoSans$script"
    return files.filter { it.name.startsWith(name) && "UI" !in it.name && "Bold" !in it.name }.minByOrNull { it.name.length }
}
