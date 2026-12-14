package app.signsetu.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer

/** Plays recorded speech from the content bundle. One player per subject screen; never plays unless asked. */
class SpeechPlayer(private val context: Context, private val intact: (String) -> Boolean = { true }) {    private val player = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            true,
        )
    }

    /** [path] is relative to the content bundle, e.g. `audio/hi/n1.ogg`. */
    fun play(path: String, speed: Float = 1f) {
        // Muted, or a recording that fails its manifest check: nothing is played.
        if (SubjectSpeech.muted.value || !intact(path)) return
        // A typed line talking through the phone's voice must not run under the recording.
        voice.peek()?.stop()
        player.setPlaybackSpeed(speed)
        player.setMediaItem(MediaItem.fromUri("asset:///content/$path"))
        player.prepare()
        player.play()
    }

    /** Speech made on the fly for typed text; held in one cache file that release() deletes. */
    fun playBytes(audio: ByteArray, speed: Float = 1f) {
        if (SubjectSpeech.muted.value) return
        voice.peek()?.stop()
        val file = java.io.File(context.cacheDir, SPOKEN).apply { writeBytes(audio) }
        player.setPlaybackSpeed(speed)
        player.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
        player.prepare()
        player.play()
    }

    private val voice = LazyResource { OfflineVoice(context) }

    /** Typed text with no recording and no online voice: the phone's own Hindi or English voice, if it has one.
     * True when it is said now or kept until the voice starts; the next recorded clip stops it. */
    fun speakOffline(text: String, lang: String?, speed: Float = 1f): Boolean {
        player.stop()
        if (SubjectSpeech.muted.value) return false
        return voice.get().speak(text, lang, speed)
    }

    fun stop() { player.stop(); voice.peek()?.stop() }

    /** The word of [text] being said now, or null when nothing is said. The phone's voice names its word; a recording
     * has no word times, so its word is placed by how far through the clip it is. */
    fun spokenRange(text: String): IntRange? {
        if (text.isEmpty()) return null
        voice.peek()?.saying?.let { (line, range) -> return if (line == text) wordAt(text, range.first) else null }
        if (!player.isPlaying) return null
        val duration = player.duration.takeIf { it > 0 } ?: return null
        return wordAt(text, (player.currentPosition.toFloat() / duration * text.length).toInt())
    }

    /** The line the phone's voice is saying and the characters of it said now; null between lines. */
    val voiceSaying: Pair<String, IntRange>? get() = voice.peek()?.saying

    fun release() {
        player.release()
        voice.take()?.shutdown()
        java.io.File(context.cacheDir, SPOKEN).delete()
    }
}

@Composable
fun rememberSpeechPlayer(): SpeechPlayer {
    val context = LocalContext.current.applicationContext
    val repo = LocalContentRepository.current
    val player = remember { SpeechPlayer(context, repo::intact) }
    DisposableEffect(player) { onDispose { player.release() } }
    // Backgrounding does not dispose the stage; speech would otherwise keep playing behind another app.
    StopOnBackground { player.stop() }
    return player
}

private const val SPOKEN = "spoken.mp3"

/** The word holding character [at] of [text], without its punctuation; between words, the next word. */
internal fun wordAt(text: String, at: Int): IntRange? {
    if (text.isEmpty()) return null
    fun inWord(c: Char) = c.isLetterOrDigit() || Character.getType(c) == Character.NON_SPACING_MARK.toInt() ||
        Character.getType(c) == Character.COMBINING_SPACING_MARK.toInt()
    var i = at.coerceIn(0, text.lastIndex)
    while (i < text.length && !inWord(text[i])) i++
    if (i == text.length) {
        i = at.coerceIn(0, text.lastIndex)
        while (i >= 0 && !inWord(text[i])) i--
        if (i < 0) return null
    }
    var start = i
    while (start > 0 && inWord(text[start - 1])) start--
    var end = i
    while (end < text.lastIndex && inWord(text[end + 1])) end++
    return start..end
}
