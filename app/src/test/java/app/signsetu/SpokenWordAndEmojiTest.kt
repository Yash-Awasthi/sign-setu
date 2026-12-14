package app.signsetu

import app.signsetu.ui.components.wordAt
import app.signsetu.ui.session.EmojiSuggest
import app.signsetu.ui.session.spokenInCaption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpokenWordAndEmojiTest {
    @Test
    fun theSpokenWordIsTheWholeWordWithoutPunctuation() {
        val text = "Do you want water?"
        assertEquals("water", text.substring(wordAt(text, 13)!!))
        // On a space or a mark, the next word is the one about to be said.
        assertEquals("want", text.substring(wordAt(text, 6)!!))
        assertEquals("water", text.substring(wordAt(text, text.lastIndex)!!))
        assertEquals("Do", text.substring(wordAt(text, -5)!!))
    }

    @Test
    fun aHindiWordKeepsItsVowelSigns() {
        val text = "आपको पानी चाहिए।"
        assertEquals("पानी", text.substring(wordAt(text, 6)!!))
        assertEquals("चाहिए", text.substring(wordAt(text, text.lastIndex)!!))
    }

    @Test
    fun noWordInBlankOrPunctuation() {
        assertNull(wordAt("", 0))
        assertNull(wordAt(" ?! ", 2))
    }

    @Test
    fun theVoiceReadingEnglishLightsTheTranslatedCaptionsWord() {
        val english = "Your family is coming here"
        val caption = "आपका परिवार यहाँ आ रहा है।"
        fun lit(at: Int) = spokenInCaption(shipped, english to (at until at + 1), english, caption)?.let { caption.substring(it) }
        assertEquals("परिवार", lit(english.indexOf("family")))
        assertEquals("यहाँ", lit(english.indexOf("here")))
        // A word with no caption form lights nothing, and so does any other line the voice is saying.
        assertNull(lit(english.indexOf("is ")))
        assertNull(spokenInCaption(shipped, "Something else" to (0 until 4), english, caption))
        assertNull(spokenInCaption(shipped, null, english, caption))
    }

    private val names = mapOf(
        "water" to listOf("🌊", "💧", "🚾", "🔫"),
        "watch" to listOf("⌚"),
        "watermelon" to listOf("🍉"),
        "glass" to listOf("🥛"),
    )

    @Test
    fun waterIsAlwaysAGlassAndNeverADrop() {
        val picks = EmojiSuggest.pick(names, "water")
        assertEquals("🥛" to "water", picks.first().let { it.second to it.first })
        assertFalse(picks.any { it.second in setOf("💧", "🌊", "🚾", "🔫") })
    }

    @Test
    fun aPrefixOffersShortWordsFirstAndNamesTheWordItCompletes() {
        val picks = EmojiSuggest.pick(names, "wat")
        assertEquals(listOf("watch", "water", "watermelon"), picks.map { it.first }.distinct())
        assertTrue(picks.any { it == "water" to "🥛" })
    }

    @Test
    fun oneLetterOffersNothing() {
        assertTrue(EmojiSuggest.suggest("w", null, listOf("en")).isEmpty())
    }
}
