package app.signsetu.ui.session

import android.content.Context
import android.graphics.Paint
import app.signsetu.data.content.ContentBundle

/** Glyphs a person reads as water that are not the glass: never on the keyboard and never suggested. */
internal val WATER_LOOKALIKES = setOf("💧", "💦", "🚰", "🚱", "🌊")

/** An emoji offered for the word being typed: tapping it completes [word] and adds [glyph] after it. */
class EmojiPick(val word: String, val glyph: String)

/** Emoji for the word being typed, from the Unicode names in assets/emoji.txt. A word in the subject's or officer's
 * language that names a picture card is looked up by that card's English id, so पानी finds what water finds. */
object EmojiSuggest {
    /** Water is always a glass: a drop, a tap or a wave reads as something else to a child. */
    private val FIRST = mapOf("water" to listOf("🥛"))
    private val NEVER = mapOf("water" to setOf("💧", "🚰", "🌊", "💦", "🔫", "🚾", "🐃", "🤽", "🤽‍♂️", "🤽‍♀️"))
    private const val MAX = 8
    /** The few plainest emoji of a word; the long tail of names that merely contain it is noise. */
    private const val PER_WORD = 3

    /** Each lower-case word of an emoji name, to the emoji whose names hold it, shortest name first. */
    @Volatile private var index: Map<String, List<String>>? = null
    val ready get() = index != null

    /** Reads the names once, off the main thread; until then nothing is suggested. */
    fun warm(context: Context) {
        if (index != null) return
        synchronized(this) {
            if (index != null) return
            index = runCatching { read(context) }.getOrElse { emptyMap() }
        }
    }

    fun suggest(token: String, content: ContentBundle?, langs: List<String>): List<EmojiPick> {
        val words = index ?: return emptyList()
        val typed = token.trim().lowercase()
        if (typed.length < 2) return emptyList()
        // A card label starting with what was typed stands for the card's English id.
        // The word stays in the language it was typed in: पानी completes to पानी, never to the officer's "Water".
        val match = content?.cards?.values?.firstNotNullOfOrNull { c ->
            langs.firstNotNullOfOrNull { l -> c.label.get(l)?.takeIf { it.lowercase().startsWith(typed) } }?.let { c to it }
        }
        val (query, shown) = if (match != null && typed.none { it in 'a'..'z' }) {
            match.first.id.substringAfterLast('.').replace('_', ' ') to match.second
        } else typed to null
        return pick(words, query).map { (word, glyph) -> EmojiPick(shown ?: word, glyph) }
    }

    /** Whole-word matches first, then words the query begins, shorter words before longer. */
    internal fun pick(words: Map<String, List<String>>, query: String): List<Pair<String, String>> {
        val out = LinkedHashMap<String, String>()
        val exact = words[query]
        fun add(w: String, glyphs: List<String>?) {
            val never = NEVER[w].orEmpty()
            ((FIRST[w].orEmpty()) + glyphs.orEmpty()).filter { it !in never }.distinct().take(PER_WORD).forEach { out.putIfAbsent(it, w) }
        }
        add(query, exact)
        words.keys.asSequence().filter { it != query && it.startsWith(query) }.sortedWith(compareBy({ it.length }, { it }))
            .forEach { w -> if (out.size < MAX) add(w, words.getValue(w)) }
        return out.entries.take(MAX).map { (glyph, word) -> word to glyph }
    }

    private fun read(context: Context): Map<String, List<String>> {
        // A glyph the phone's fonts cannot draw shows as a box, so it is never offered.
        val paint = Paint()
        val byWord = HashMap<String, MutableList<Pair<String, String>>>()
        context.assets.open("emoji.txt").bufferedReader().useLines { lines ->
            lines.filter { it.startsWith("E|") }.forEach { line ->
                val (_, glyph, name) = line.split('|', limit = 3)
                if (glyph in WATER_LOOKALIKES || !paint.hasGlyph(glyph)) return@forEach
                name.lowercase().split(' ', '-', ':').filter { it.length >= 2 }.toSet().forEach { w ->
                    byWord.getOrPut(w) { mutableListOf() } += glyph to name
                }
            }
        }
        return byWord.mapValues { (_, v) -> v.sortedBy { it.second.length }.map { it.first }.distinct() }
    }
}
