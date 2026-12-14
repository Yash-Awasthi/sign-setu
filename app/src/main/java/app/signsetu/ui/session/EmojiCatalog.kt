package app.signsetu.ui.session

import android.content.Context
import androidx.compose.runtime.mutableStateListOf

/** One emoji the picture board can say: its glyph and its Unicode English name, which is also its spoken label. */
internal class Emoji(val glyph: String, val name: String)

/** A Gboard-style category: its Unicode group name, the glyph on its tab, and its emoji in Unicode order. */
internal class EmojiGroup(val name: String, val icon: String, val emoji: List<Emoji>)

/**
 * The emoji keyboard, read once from assets/emoji.txt: every fully-qualified Unicode sequence, grouped as Gboard
 * groups it. About two thousand glyphs cost little more than the text file; the grid only composes what is visible.
 */
internal object EmojiCatalog {
    private var groups: List<EmojiGroup>? = null

    /** The groups when already read, so a board that opens after the call warmed them draws its first frame at once. */
    fun cached(): List<EmojiGroup>? = groups

    @Synchronized
    fun load(context: Context): List<EmojiGroup> {
        groups?.let { return it }
        val built = runCatching { read(context) }.getOrElse { emptyList() }
        groups = built
        return built
    }

    private fun read(context: Context): List<EmojiGroup> {
        val byGroup = LinkedHashMap<String, MutableList<Emoji>>()
        var current: MutableList<Emoji>? = null
        // A glyph the phone's own fonts cannot draw would show as a box; the keyboard shows only what it can say.
        val paint = android.graphics.Paint()
        context.assets.open("emoji.txt").bufferedReader().useLines { lines ->
            lines.forEach { line ->
                when {
                    line.startsWith("G|") -> current = byGroup.getOrPut(line.substring(2)) { mutableListOf() }
                    line.startsWith("E|") -> {
                        val parts = line.split('|', limit = 3)
                        if (parts.size == 3 && parts[1] !in WATER_LOOKALIKES && paint.hasGlyph(parts[1])) current?.add(Emoji(parts[1], parts[2]))
                    }
                }
            }
        }
        return byGroup.filterValues { it.isNotEmpty() }.map { (name, emoji) ->
            EmojiGroup(name, TabGlyph[name] ?: emoji.first().glyph, emoji)
        }
    }

    // The tab each group wears, as Gboard shows it; a group without one borrows its first emoji.
    private val TabGlyph = mapOf(
        "Smileys & Emotion" to "\uD83D\uDE00",
        "People & Body" to "\uD83E\uDDD1",
        "Animals & Nature" to "\uD83D\uDC3B",
        "Food & Drink" to "\uD83C\uDF54",
        "Travel & Places" to "\u2708\uFE0F",
        "Activities" to "\u26BD",
        "Objects" to "\uD83D\uDCA1",
        "Symbols" to "\uD83D\uDD23",
        "Flags" to "\uD83C\uDFF3\uFE0F",
    )
}

/** The emoji picked most recently, newest first: the keyboard's first tab, kept for the life of the process. */
internal object EmojiRecent {
    private const val KEEP = 24
    val glyphs = mutableStateListOf<String>()

    fun add(glyph: String) {
        glyphs.remove(glyph)
        glyphs.add(0, glyph)
        while (glyphs.size > KEEP) glyphs.removeAt(glyphs.lastIndex)
    }
}
