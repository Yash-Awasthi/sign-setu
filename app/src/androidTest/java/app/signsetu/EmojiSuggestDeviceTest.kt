package app.signsetu

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
}
