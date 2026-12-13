package app.signsetu

import app.signsetu.ui.session.splitEmoji
import org.junit.Assert.assertEquals
import org.junit.Test

/** Emoji typed with a line go to the character's thought cloud; the caption and the signs keep only the words. */
class EmojiSplitTest {

    @Test
    fun anEmojiAfterAWordLeavesTheWordsAndGoesToTheCloud() {
        val s = splitEmoji("do you want water 🥛 ")
        assertEquals("do you want water", s.text)
        assertEquals(listOf("🥛"), s.emoji)
    }

    @Test
    fun textWithoutEmojiIsUntouched() {
        val s = splitEmoji("are you hurt?  ")
        assertEquals("are you hurt?  ", s.text)
        assertEquals(emptyList<String>(), s.emoji)
    }

    @Test
    fun noSpaceIsLeftBeforePunctuationOrDoubled() {
        assertEquals("water and food?", splitEmoji("water 🥛 and  food 🍚?").text)
        assertEquals("क्या आपको पानी चाहिए।", splitEmoji("क्या आपको पानी 🥛 चाहिए 🥛।").text)
    }

    @Test
    fun joinedSkinToneAndFlagSequencesStayWhole() {
        val family = "👨‍👩‍👧"
        val wave = "👋🏽"
        val india = "🇮🇳"
        assertEquals(listOf(family, wave, india), splitEmoji("hi $family$wave $india").emoji)
    }

    @Test
    fun aRepeatedEmojiIsThoughtOnce() {
        assertEquals(listOf("🥛"), splitEmoji("water 🥛 🥛").emoji)
    }
}
