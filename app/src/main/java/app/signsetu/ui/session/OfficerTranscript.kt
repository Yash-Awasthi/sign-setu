package app.signsetu.ui.session

import app.signsetu.data.content.givenOf
import app.signsetu.data.content.Method
import androidx.compose.foundation.border
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.signsetu.R
import app.signsetu.data.session.EventSource
import app.signsetu.data.session.EventType
import app.signsetu.data.session.Profile
import app.signsetu.data.session.SYSTEM_OPENED
import app.signsetu.data.session.SYSTEM_RESUMED
import app.signsetu.data.session.SessionEvent
import app.signsetu.ui.avatar.MiniFace
import app.signsetu.ui.components.CardImage
import app.signsetu.ui.components.GuardedAlertDialog
import app.signsetu.ui.theme.LocalAnswerColors
import app.signsetu.ui.theme.LocalInk
import app.signsetu.ui.theme.PictureWell
import app.signsetu.ui.theme.Space
import androidx.compose.material.icons.filled.PlayArrow
import app.signsetu.sign.SignSegment
import app.signsetu.ui.pair.linkText
import app.signsetu.ui.theme.Radius
import app.signsetu.ui.theme.StageLight

/** The conversation so far: what was shown on the right, the subject's answers on the left, newest at the bottom. */
@Composable
internal fun Transcript(events: List<SessionEvent>, profile: Profile, signed: Map<Long, List<SignSegment>>, onReplay: (Long) -> Unit, modifier: Modifier, onSayBack: (SessionEvent) -> Unit = {}, drawing: suspend (Long) -> ByteArray? = { null }, onAskAgain: ((SessionEvent) -> Unit)? = null, onPlayAudio: (Long) -> Unit = {}) {
    if (events.isEmpty()) {
        Column(modifier.padding(Space.xxl), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            MiniFace(Space.s72, StageLight.skyTop)
            Text(
                stringResource(R.string.chat_empty_title),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Space.lg),
            )
            Text(
                stringResource(R.string.chat_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Space.xs),
            )
        }
        return
    }
    // Suggestions, their outcomes and the Read signs step belong in the log, not the conversation; the app's reading
    // of a signed answer is shown inside that answer instead of as a row of its own. The build and key line that opens
    // or resumes a session is for the report, not the officer mid-conversation.
    val readings = remember(events) { readingNotes(events) }
    val newestFirst = remember(events) {
        events.filter { it.type != EventType.PROMPT && it.type !in AutoRows && it.id !in readings.values && !(it.type == EventType.SYSTEM && it.text.isLogOnly()) }.asReversed()
    }
    val notes = remember(events) { readings.mapValues { (_, id) -> events.first { it.id == id }.text } }
    val by = remember(events) { shownBy(events) }
    val grades = remember(events) { grades(events) }
    val trails = remember(events) { answerTrails(events) }
    val positions = remember(events) { choicePositions(events) }
    LazyColumn(
        modifier,
        reverseLayout = true,
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        items(newestFirst, key = { it.id }) { e ->
            Box(Modifier.animateItem()) {
                when (e.type) {
                    EventType.QUESTION_SHOWN -> Shown(e, by[e.id], onAskAgain?.takeIf { e.itemId != null }?.let { ask -> { ask(e) } })
                    EventType.NOTE -> Aside(noteText(LocalResources.current, e.text).orEmpty(), note = true)
                    EventType.SYSTEM -> Aside(systemText(e.text), note = false)
                    EventType.LINK -> Aside(linkText(e).orEmpty(), note = false)
                    else -> Answered(
                        e, profile, onReplay = if (e.id in signed) ({ onReplay(e.id) }) else e.audioId?.let { a -> { onPlayAudio(a) } },
                        grade = grades[e.id], trail = trails[e.id], position = positions[e.id],
                        onSayBack = if (canSayBack(e, grades[e.id])) ({ onSayBack(e) }) else null,
                        drawing = drawing,
                        reading = notes[e.id],
                    )
                }
            }
        }
    }
}

@Composable
internal fun systemText(text: String?) = systemText(LocalResources.current, text)

private val AutoRows = setOf(EventType.SUGGESTED, EventType.APPROVED, EventType.SKIPPED, EventType.AUTO_ADVANCED)

/** Signed answer id to the id of the app's reading note logged right after it (finishReading). */
internal fun readingNotes(events: List<SessionEvent>): Map<Long, Long> {
    val out = mutableMapOf<Long, Long>()
    var answer: SessionEvent? = null
    for (e in events) {
        if (e.type in AutoRows || e.type == EventType.PROMPT) continue
        // Speech is heard after a delay, so its text names the answer it reads.
        if (e.type == EventType.NOTE && e.source == EventSource.MACHINE && e.shownId != null && events.any { it.id == e.shownId && it.type == EventType.ANSWER_SPOKEN }) { out[e.shownId] = e.id; continue }
        if (e.type == EventType.NOTE && e.source == EventSource.MACHINE && answer != null) out[answer.id] = e.id
        answer = e.takeIf { it.type == EventType.ANSWER_SIGNED }
    }
    return out
}

private fun timeOf(e: SessionEvent) = clockTime(e.ts)

@Composable
internal fun Shown(e: SessionEvent, by: ShownBy? = null, onAskAgain: (() -> Unit)? = null) {
    val ink = LocalInk.current
    Column(Modifier.fillMaxWidth().padding(start = Space.s48), horizontalAlignment = Alignment.End) {
        Box(
            Modifier
                .widthIn(max = Space.s300)
                .clip(RoundedCornerShape(topStart = Space.s20, topEnd = Space.s20, bottomStart = Space.s20, bottomEnd = Space.s6))
                .background(ink.brush)
                .padding(horizontal = Space.s14, vertical = Space.s10),
        ) {
            Text(e.text ?: "—", style = MaterialTheme.typography.bodyLarge, color = Color.White)
        }
        val tags = listOfNotNull(
            by?.tag?.let { stringResource(it) },
            if (e.reason == SHOWN_RIGHTS) stringResource(R.string.rights_shown_mark) else null,
            if (e.reason == SHOWN_AI) stringResource(R.string.ai_tag) else null,
        ).joinToString("") { " · $it" }
        Text(
            "${stringResource(e.type.label())} · ${timeOf(e)}$tags",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Space.xxs, end = Space.xs),
        )
        onAskAgain?.let { TextButton(onClick = it, contentPadding = PaddingValues(horizontal = Space.sm)) { Text(stringResource(R.string.ask_again), style = MaterialTheme.typography.labelMedium) } }
    }
}

@Composable
private fun Answered(
    e: SessionEvent,
    profile: Profile,
    onReplay: (() -> Unit)? = null,
    grade: Grade? = null,
    trail: Trail? = null,
    position: Pair<Int, Int>? = null,
    onSayBack: (() -> Unit)? = null,
    drawing: suspend (Long) -> ByteArray? = { null },
    reading: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val answer = LocalAnswerColors.current
    // A phrase-board pick or a pad entry is not typed, so it is named by how it was given.
    val given = givenOf(e.reason)
    val well = when {
        e.cardId == "yes" -> answer.yesContainer
        e.cardId == "no" -> answer.noContainer
        e.type == EventType.ANSWER_UNCLEAR -> colors.tertiaryContainer
        else -> PictureWell
    }
    Row(Modifier.fillMaxWidth().padding(end = Space.s48), verticalAlignment = Alignment.Bottom) {
        MiniFace(Space.s28, StageLight.skyTop)
        Column(Modifier.padding(start = Space.sm)) {
            Surface(
                shape = RoundedCornerShape(topStart = Space.s20, topEnd = Space.s20, bottomStart = Space.s6, bottomEnd = Space.s20),
                color = colors.surfaceContainerLowest,
                border = trailBorder(trail) ?: BorderStroke(Space.hair, colors.outlineVariant),
            ) {
                Row(Modifier.padding(start = Space.sm, end = Space.s14, top = Space.sm, bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(Radius.r12), color = well, modifier = Modifier.size(Space.s40)) {
                        when {
                            e.cardId != null -> CardImage(e.cardId, Modifier.padding(Space.s5))
                            e.drawingId != null -> Icon(Icons.Filled.Create, contentDescription = null, modifier = Modifier.padding(Space.s10))
                            given?.first == Method.BOARD -> Icon(painterResource(R.drawable.ic_grid), contentDescription = null, modifier = Modifier.padding(Space.s10))
                            e.type == EventType.ANSWER_TEXT -> Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.padding(Space.s10))
                            else -> Icon(painterResource(R.drawable.ic_hand), contentDescription = null, modifier = Modifier.padding(Space.s10))
                        }
                    }
                    val signed = e.type == EventType.ANSWER_SIGNED
                    Column(Modifier.padding(start = Space.s10).weight(1f, fill = false)) {
                        Text(
                            if (signed) signedDisplay(LocalResources.current, e.text) else if (e.type == EventType.ANSWER_SPOKEN) stringResource(R.string.spoken_bubble, e.text.orEmpty()) else e.text ?: stringResource(e.type.label()),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (signed && signedWords(e.text) == null) colors.onSurfaceVariant else colors.onSurface,
                        )
                        reading?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                    }
                    onReplay?.let { play ->
                        IconButton(onClick = play, modifier = Modifier.padding(start = Space.xs)) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(if (e.type == EventType.ANSWER_SPOKEN) R.string.spoken_play else R.string.signed_replay), tint = colors.primary)
                        }
                    }
                }
            }
            e.drawingId?.let { DrawingThumb(it, drawing) }
            // A graded answer's chip already says whose reading it is; one line carries the time and actions.
            val kind = given?.let { stringResource(it.first.label()).replaceFirstChar(Char::uppercase) } ?: stringResource(e.type.label())
            val mark = if (e.type == EventType.ANSWER_SIGNED) " · ${stringResource(signedMark(e))}" else ""
            val stamp = if (grade != null) timeOf(e) else "$kind$mark · ${timeOf(e)}"
            AnswerMeta(grade, trail, position, onSayBack, listOfNotNull(stamp, cueText(LocalResources.current, e)).joinToString(" · "))
        }
    }
}

/** Notes and system steps sit between the two sides, like dates in a chat. */
@Composable
private fun Aside(text: String, note: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = Radius.pill,
            color = if (note) colors.tertiaryContainer else colors.surfaceContainerHigh,
            contentColor = if (note) colors.onTertiaryContainer else colors.onSurfaceVariant,
        ) {
            Text(text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = Space.md, vertical = Space.s6))
        }
    }
}

/** The subject's drawing itself, not just a label; a tap opens it full size. */
@Composable
private fun DrawingThumb(id: Long, load: suspend (Long) -> ByteArray?) {
    val image by produceState<ImageBitmap?>(null, id) {
        // Half size is plenty for the bubble and its dialog, and a quarter of the memory.
        value = withContext(Dispatchers.Default) { load(id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() } }
    }
    var open by rememberSaveable { mutableStateOf(false) }
    val name = stringResource(R.string.report_drawing)
    image?.let { img ->
        Image(
            img, contentDescription = name,
            modifier = Modifier.padding(top = Space.xs).widthIn(max = Space.s220).heightIn(max = Space.s220)
                .clip(RoundedCornerShape(Radius.r14)).border(Space.hair, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(Radius.r14))
                .clickable(role = Role.Button) { open = true },
        )
        if (open) GuardedAlertDialog(
            onDismissRequest = { open = false },
            text = { Image(img, contentDescription = name, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.close)) } },
        )
    }
}

/** System rows kept in the record and the report but not drawn in the conversation. */
internal fun String?.isLogOnly() = this == SYSTEM_READ_SIGNS || this?.startsWith(SYSTEM_OPENED) == true || this?.startsWith(SYSTEM_RESUMED) == true
