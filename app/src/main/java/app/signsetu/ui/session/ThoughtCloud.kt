package app.signsetu.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import app.signsetu.ui.theme.Radius
import app.signsetu.ui.theme.Space
import app.signsetu.ui.theme.TypeSize

/** Typed text split into its words and the emoji typed among them, each emoji sequence kept whole. */
internal data class EmojiSplit(val text: String, val emoji: List<String>)

private fun isEmojiPart(cp: Int) =
    cp == 0x200D || cp == 0xFE0F || cp == 0x20E3 || cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF ||
        cp in 0xE0020..0xE007F

internal fun splitEmoji(text: String): EmojiSplit {
    val words = StringBuilder()
    val emoji = mutableListOf<String>()
    val run = StringBuilder()
    fun endRun() {
        if (run.isNotEmpty()) { emoji += run.toString(); run.clear() }
    }
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        val n = Character.charCount(cp)
        // A joiner or variation selector belongs to the emoji before it, never starts one.
        val joins = cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F
        // A flag is two regional letters; the second joins the first.
        val flagHalf = cp in 0x1F1E6..0x1F1FF && run.length == 2 && run.codePointAt(0) in 0x1F1E6..0x1F1FF
        when {
            isEmojiPart(cp) && (joins || flagHalf || run.isEmpty() || run.endsWith("\u200D")) -> run.appendCodePoint(cp)
            isEmojiPart(cp) -> { endRun(); run.appendCodePoint(cp) }
            else -> { endRun(); words.append(text, i, i + n) }
        }
        i += n
    }
    endRun()
    if (emoji.isEmpty()) return EmojiSplit(text, emptyList())
    // Removing a glyph leaves its spaces: two become one, and none is left before punctuation or at the ends.
    val clean = words.toString().replace(Regex("\\s{2,}"), " ").replace(Regex(" ([,.!?।])"), "$1").trim()
    return EmojiSplit(clean, emoji.distinct())
}

/** What the character is thinking of: the typed emoji in a cloud, with two small puffs leading back to the head. */
@Composable
internal fun ThoughtCloud(emoji: List<String>, modifier: Modifier = Modifier) {
    Column(modifier.testTag("stage.thought"), horizontalAlignment = Alignment.Start) {
        Box(
            Modifier
                .shadow(Space.s6, RoundedCornerShape(Radius.r28))
                .background(Color.White, RoundedCornerShape(Radius.r28))
                .padding(horizontal = Space.s14, vertical = Space.sm),
        ) {
            Text(emoji.take(MAX_THOUGHT).joinToString(" "), fontSize = TypeSize.s38, maxLines = 1)
        }
        Box(Modifier.padding(start = Space.s10, top = Space.xs).size(Space.s14).background(Color.White, CircleShape))
        Box(Modifier.padding(top = Space.s3).size(Space.sm).background(Color.White, CircleShape))
    }
}

/** More than this crowds the cloud past the character's shoulder. */
private const val MAX_THOUGHT = 3
