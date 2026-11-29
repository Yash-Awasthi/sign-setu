package app.signsetu.ui.session

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import app.signsetu.data.content.WordBeat
import app.signsetu.data.session.Profile

/** Signing speeds the subject can pick on the stage. */
internal val Paces = listOf(0.5f, 0.75f, 1f)

internal fun nextPace(pace: Float): Float = Paces.firstOrNull { it > pace + 0.01f } ?: Paces.first()

/** How a speed reads on a button or a menu row: ½×, ¾× or 1×. */
internal fun paceLabel(pace: Float): String = when { pace < 0.6f -> "½×"; pace < 0.9f -> "¾×"; else -> "1×" }

/** A young child starts slow; everyone else starts at the officer's setting. */
internal fun initialPace(profile: Profile, setting: Float, child: Boolean = profile == Profile.YOUNG_CHILD): Float =
    if (child) minOf(setting, 0.75f) else setting

internal fun beatAt(beats: List<WordBeat>, offset: Int): WordBeat? = beats.firstOrNull { offset in it.range }

/** Stage choices that last for one session, in memory only: the subject's signing speed. */
internal object StagePace {
    private var session: String? = null
    val speed = mutableFloatStateOf(1f)

    fun forSession(id: String, initial: Float) {
        if (session != id) {
            session = id
            speed.floatValue = initial
        } else if (initial < speed.floatValue) {
            speed.floatValue = initial
        }
    }
}
