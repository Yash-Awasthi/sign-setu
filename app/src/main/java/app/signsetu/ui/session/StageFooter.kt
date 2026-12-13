package app.signsetu.ui.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Face
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.signsetu.R
import app.signsetu.data.content.ContentBundle
import app.signsetu.ui.theme.LocalAnswerColors
import app.signsetu.ui.theme.LocalCall
import app.signsetu.ui.theme.Radius
import app.signsetu.ui.theme.Space
import app.signsetu.ui.theme.StageTones
import app.signsetu.ui.theme.TypeSize

/** The space the two-row footer takes at the bottom of the call, four tiles to a row. */
internal val NEED_ROW_HEIGHT = Space.s104

/** The glyph each need wears; Water and Food are requests, Stop ends the call. */
internal val NeedGlyphs = mapOf(
    "water" to "\uD83E\uDD5B",
    "food" to "\uD83C\uDF5A",
    "stop" to "\u23F9",
)

/** The item's name in the subject's language: its card's, else the bundle's own word for it. */
internal fun needWord(id: String, content: ContentBundle, lang: String): String? =
    content.cards[id]?.label?.get(lang) ?: content.subjectText(id, lang)

/** The card's own name where the item has that card; otherwise the bundle's word, then the row's own label, never a bare id. */
@Composable
internal fun needLabel(id: String, content: ContentBundle, lang: String): String =
    needWord(id, content, lang) ?: when (id) {
        "stop" -> stringResource(R.string.stage_stop)
        else -> id
    }

/** One footer tile: a glyph or icon with its word, short enough that two rows fit the bottom of the call. */
@Composable
private fun FooterTile(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    glyph: String? = null,
    icon: Painter? = null,
    container: Color = LocalCall.current.surface,
    contentColor: Color = LocalCall.current.text,
    enabled: Boolean = true,
    selected: Boolean = false,
    focused: Boolean = false,
) {
    val call = LocalCall.current
    val answer = LocalAnswerColors.current
    val ink = if (enabled) contentColor else contentColor.copy(alpha = 0.45f)
    val shape = RoundedCornerShape(Radius.r14)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = container,
        border = BorderStroke(if (selected) Space.xxs else Space.hair, if (selected) answer.selection else call.line),
        modifier = modifier
            .height(Space.s48)
            .focusRing(focused, shape)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = Space.s6),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                icon != null -> Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(Space.s20))
                glyph != null -> Text(glyph, fontSize = TypeSize.s17)
            }
            Text(
                label,
                fontSize = TypeSize.s11,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Space.s6),
            )
        }
    }
}

/** One control of the footer, with the id a key or a switch reaches it by. */
private class FooterControl(
    val id: String?,
    val tag: String,
    val label: String,
    val onClick: () -> Unit,
    val glyph: String? = null,
    val icon: Painter? = null,
    val primary: Boolean = false,
    val danger: Boolean = false,
    val enabled: Boolean = true,
)

/**
 * The stage's whole control surface: four tiles to a row, two rows, always on screen.
 * The first row is how to say something and the way out; the second is the answers and the needs.
 */
@Composable
internal fun StageFooter(
    content: ContentBundle,
    lang: String,
    signing: Boolean,
    statement: Boolean,
    rights: Boolean,
    next: Boolean,
    answered: String?,
    canDraw: Boolean,
    canWrite: Boolean,
    flow: AnswerFlow?,
    onYes: () -> Unit,
    onNo: () -> Unit,
    onNext: () -> Unit,
    onDone: () -> Unit,
    onUnsure: () -> Unit,
    onEmoji: () -> Unit,
    onDraw: () -> Unit,
    onWrite: () -> Unit,
    onNeed: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** The language grid; shown beside Next only, since the introduction is when a wrong language is noticed. */
    onLanguage: (() -> Unit)? = null,
) {
    val call = LocalCall.current
    val controls = buildList {
        // Row 1: emoji, type, draw, stop. Row 2: the answers, then water and food.
        add(
            FooterControl(
                "emoji", "stage.tool." + StageTool.EMOJI.key, stringResource(R.string.stage_tool_emoji), onEmoji,
                icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Filled.Face),
            ),
        )
        add(
            FooterControl(
                "typing", "stage.tool." + StageTool.TYPING.key, stringResource(R.string.stage_tool_typing), onWrite,
                icon = painterResource(R.drawable.ic_keyboard), enabled = canWrite,
            ),
        )
        add(
            FooterControl(
                "drawing", "stage.tool." + StageTool.DRAWING.key, stringResource(R.string.stage_tool_drawing), onDraw,
                icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Filled.Create), enabled = canDraw,
            ),
        )
        add(
            FooterControl(
                STOP_ID, StagePaths.EXIT, needLabel(STOP_ID, content, lang), { onNeed(STOP_ID) },
                glyph = NeedGlyphs[STOP_ID],
            ),
        )
        if (signing) {
            add(FooterControl("done", "stage.primary", stringResource(R.string.stage_primary_done), onDone, primary = true))
        } else {
            when {
                next -> {
                    add(FooterControl("next", "stage.primary", stringResource(R.string.stage_next), onNext, primary = true))
                    onLanguage?.let {
                        add(FooterControl(LANGUAGE_ID, "stage.tool.language", stringResource(R.string.action_language), it, icon = painterResource(R.drawable.ic_translate)))
                    }
                }
                !statement -> add(
                    FooterControl(
                        "yes", "stage.primary",
                        content.subjectText("yes", lang) ?: stringResource(R.string.stage_primary_yes), onYes,
                        primary = true,
                    ),
                )
                else -> Unit
            }
            if (!statement && !next) {
                add(FooterControl("no", "stage.answer.no", cardLabel(content, "no", lang), onNo, danger = true))
            }
            if (rights) {
                add(
                    FooterControl(
                        DONT_UNDERSTAND, "stage.answer.unsure",
                        content.subjectText(DONT_UNDERSTAND, lang) ?: stringResource(R.string.stage_dont_understand), onUnsure,
                    ),
                )
            }
        }
        NEED_IDS.forEach { id ->
            add(
                FooterControl(
                    id, "stage.need.$id", needLabel(id, content, lang), { onNeed(id) },
                    glyph = NeedGlyphs[id],
                ),
            )
        }
    }
    Column(
        modifier = modifier.heightIn(min = NEED_ROW_HEIGHT).testTag("stage.footer"),
        verticalArrangement = Arrangement.spacedBy(Space.xs, Alignment.Bottom),
    ) {
        controls.chunked(4).forEachIndexed { index, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Space.s48)
                    .testTag(if (index == 0) StagePaths.ANSWERS else "stage.needs"),
                horizontalArrangement = Arrangement.spacedBy(Space.s6),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { control ->
                    val tap = control.onClick
                    FooterTile(
                        label = control.label,
                        onClick = tap,
                        glyph = control.glyph,
                        icon = control.icon,
                        container = when {
                            control.primary -> call.accent
                            control.danger -> StageTones.answerNo
                            else -> call.surface
                        },
                        contentColor = when {
                            control.primary -> call.bg
                            control.danger -> Color.White
                            else -> call.text
                        },
                        enabled = control.enabled,
                        selected = control.id != null && answered == control.id,
                        focused = control.id != null && flow?.focused == control.id,
                        modifier = Modifier
                            .weight(1f)
                            .then(if (control.id == null || flow == null) Modifier else Modifier.answerTarget(flow, control.id, tap))
                            .testTag(control.tag),
                    )
                }
                if (row.size < 4) repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
