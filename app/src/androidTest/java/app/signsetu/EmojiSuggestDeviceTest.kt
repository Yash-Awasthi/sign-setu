package app.signsetu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.signsetu.ui.session.EmojiCatalog
import app.signsetu.ui.session.EmojiSuggest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Emoji for a word typed in Hindi, from the phone's own emoji list and fonts: a card label finds its card's emoji. */
@RunWith(AndroidJUnit4::class)
class EmojiSuggestDeviceTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SignSetuApp

    @Test
    fun hindiTypedByAnEnglishOfficerFindsTheCardsEmojiAndKeepsTheHindiWord() {
        val content = runBlocking { app.container.content.load() }
        EmojiSuggest.warm(app)
        val water = EmojiSuggest.suggest("पान", content, listOf("en", "hi"))
        assertTrue("water is offered first as a glass: $water", water.firstOrNull()?.glyph == "🥛")
        assertTrue("no drop for water: $water", water.none { it.glyph == "💧" })
        assertEquals("the word stays in Hindi", "पानी", water.first().word)

        val food = EmojiSuggest.suggest("खाना", content, listOf("en", "hi"))
        assertTrue("food finds an emoji: $food", food.isNotEmpty())
        assertTrue("an English-only officer list finds nothing for Hindi", EmojiSuggest.suggest("पान", content, listOf("en")).isEmpty())
    }

    @Test
    fun noDropTapOrWaveOnTheKeyboardOrInSuggestions() {
        val lookalikes = setOf("💧", "💦", "🚰", "🚱", "🌊")
        val keyboard = EmojiCatalog.load(app).flatMap { it.emoji }.map { it.glyph }
        assertTrue("the keyboard loaded", keyboard.size > 1000)
        assertTrue("the glass is on the keyboard", "🥛" in keyboard)
        assertTrue("no drop, tap or wave on the keyboard", keyboard.none { it in lookalikes })
        EmojiSuggest.warm(app)
        for (word in listOf("water", "drop", "droplet", "wave", "potable", "non", "sweat", "splash")) {
            val picks = EmojiSuggest.suggest(word, null, listOf("en"))
            assertTrue("no drop, tap or wave for \"$word\": ${picks.map { it.glyph }}", picks.none { it.glyph in lookalikes })
        }
    }
}
