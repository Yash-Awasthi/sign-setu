package app.signsetu.ui.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import android.os.SystemClock
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import app.signsetu.camera.CameraView
import app.signsetu.camera.SkeletonOverlay
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import app.signsetu.R
import app.signsetu.ui.theme.LocalAnswerColors
import app.signsetu.ui.theme.LocalCall
import app.signsetu.camera.CameraMirror
import app.signsetu.camera.Everyday
import app.signsetu.camera.Head
import app.signsetu.camera.LandmarkFrame
import app.signsetu.camera.LandmarkTracker
import app.signsetu.camera.countOpenFingers
import app.signsetu.data.content.or
import app.signsetu.data.settings.SwitchAccess
import app.signsetu.data.content.AnswerType
import app.signsetu.data.content.ContentBundle
import app.signsetu.data.content.Language
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.imePadding
import app.signsetu.ui.theme.Baloo
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import app.signsetu.ui.theme.Space
import app.signsetu.ui.theme.TypeSize
import app.signsetu.ui.theme.Radius
import app.signsetu.ui.theme.StageTones

/** The transient reaction chip: plain text, or a counted noun that needs a plural form. */
private sealed interface Reaction {
    data class Text(@StringRes val id: Int, val arg: Any? = null) : Reaction
    data class Count(@PluralsRes val id: Int, val n: Int) : Reaction
}

/** The stage as a one-to-one video call: the character is the caller, the subject's camera a small window. */
@Composable
internal fun VideoCallStage(
    ui: SessionUi,
    content: ContentBundle,
    tracker: LandmarkTracker?,
    /** The character as the stage builds it, given the subject line the call has lit while it waits, if any. */
    avatar: @Composable (String?) -> Unit,
    caption: String?,
    /** The word being signed, with the text it belongs to: it lights only where that text is the one on screen. */
    captionLight: CaptionLight?,
    /** The word of the waiting line under the caption being signed now. */
    idleHighlight: CaptionLight?,
    /** Tapping the caption replays it, or one word of typed text. */
    onWordTap: ((Int) -> Unit)?,
    onCard: (String) -> Unit,
    onYesNo: (Boolean) -> Unit,
    onSignFrame: (LandmarkFrame) -> Unit,
    onStartSigning: () -> Unit,
    onOpenExpressBoard: () -> Unit,
    onCue: (String) -> Unit,
    /** Water, food, toilet or help asked for by the subject: a request, not an answer to what is on screen. */
    onNeed: (String) -> Unit,
    modifier: Modifier = Modifier,
    cameraOn: Boolean = true,
    /** Set on the opening and ground rules, which move on only when the subject is ready. */
    onNext: (() -> Unit)? = null,
    /** The item only tells, so a nod or shake must not be offered as an answer nobody asked for. */
    statement: Boolean = false,
    /** A right is only shown: it gets a way to say it was not understood, never a Yes. */
    rightsNotice: String? = null,
    onDoneSigning: () -> Unit = {},
    onDraw: (() -> Unit)? = null,
    onWrite: (() -> Unit)? = null,
    /** Opens the language grid; offered beside Next while the introduction plays. */
    onChooseLanguage: (() -> Unit)? = null,
    /** The item's picture cards, which decide whether the panel opens on its tiles. */
    pictureCards: List<String> = emptyList(),
    /** Drawing, writing, pictures and the other answer panels take the lower part of the call. */
    panel: (@Composable (Modifier) -> Unit)? = null,
    /** The share of the height the panel takes; the character gets the rest. */
    panelShare: Float = 0.6f,
    /** While the character signs, the panel waits as a strip below the caption; a tap on it opens it early. */
    panelCollapsed: Boolean = false,
    onExpandPanel: () -> Unit = {},
    /** A nod, shake, thumb, point, held fingers, palm, shrug or courtesy the camera read, sent to the officer to accept. */
    onCameraRead: (card: String, cue: String?) -> Unit = { _, _ -> },
    /** How the subject steps through the answers with one switch; off means the keyboard only. */
    switchAccess: SwitchAccess = SwitchAccess.OFF,
    /** Escape out of the answer flow, for a panel this stage does not own. */
    onEscape: () -> Unit = {},
    /** A full-stage overlay from the caller (a break, the express board) covers this bar: the dwell clock must not move. */
    covered: Boolean = false,
    /** The officer's under-18 mark; defaults to the event-derived value for callers on this phone. */
    child: Boolean = ui.child,
) {
    val lang = ui.session.subjectLang
    val pending = ui.pending
    val signing = ui.reading != null
    val haptic = LocalHapticFeedback.current

    var pipOffsetX by remember { mutableFloatStateOf(0f) }
    var pipOffsetY by remember { mutableFloatStateOf(0f) }
    var swapped by rememberSaveable { mutableStateOf(false) }
    var avatarAreaPx by remember { mutableIntStateOf(0) }

    // A string resource and its optional argument, resolved where it is drawn so a language change is followed.
    var recentReaction by remember { mutableStateOf<Reaction?>(null) }
    LaunchedEffect(recentReaction) {
        if (recentReaction != null) {
            delay(4000L)
            recentReaction = null
        }
    }
    /** [feel] null is for a caller that has already ticked, so one tap buzzes once. */
    fun react(@StringRes reaction: Int, arg: Any? = null, feel: HapticFeedbackType? = HapticFeedbackType.LongPress) {
        feel?.let { haptic.performHapticFeedback(it) }
        recentReaction = Reaction.Text(reaction, arg)
    }
    fun reactCount(@PluralsRes reaction: Int, n: Int) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        recentReaction = Reaction.Count(reaction, n)
    }

    // One switch with the officer's menu, kept for every item of the session.
    val cameraShown by SkeletonOverlay.view
    val showVictimSkeleton = cameraShown == CameraView.SKELETON
    val selfieHidden = cameraShown == CameraView.HIDDEN
    // A hidden picture cannot fill the call; the character takes the screen back.
    LaunchedEffect(selfieHidden) { if (selfieHidden) swapped = false }

    // Left alone, the hint under the caption lights up, then a reassurance takes its place, each spoken and signed once;
    // once per quiet spell, and a touch or a signed answer starts the wait again. No yes or no signs: they read as answers.
    var guideStep by remember { mutableIntStateOf(-1) }
    var touches by remember { mutableIntStateOf(0) }
    // The footer is always on screen: no touch or idle wait decides whether the person's controls exist.
    // A key on the stage itself (not inside a panel) lands on the footer's first answer.
    var reveal by remember(pending) { mutableStateOf(false) }
    // The stage itself is the first Tab stop; a key there opens the controls before any of them can be reached.
    val gate = remember { FocusRequester() }
    var atGate by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { gate.requestFocus() } }
    val barIds = answerBarIds(signing, statement, onNext != null, rightsNotice != null, onChooseLanguage != null)
    val bar = rememberAnswerFlow(
        ids = barIds,
        columns = 4,
        switch = switchAccess,
        onKeyboard = {},
        // A break layer or the express board covers the answers: the dwell scan must not move or choose behind it.
        paused = covered,
        onLeave = onEscape,
    )
    // A picture question opens on its tiles, so a key there must not jump to the bar's Yes instead.
    val pictureOpen = panel != null && !panelCollapsed && pictureCards.isNotEmpty()
    // A key on the stage opens the footer and lands on its first answer, so Enter answers without another Tab.
    LaunchedEffect(reveal) {
        if (!reveal) return@LaunchedEffect
        reveal = false
        if (pictureOpen || barIds.isEmpty()) return@LaunchedEffect
        bar.focus(barIds.first())
    }
    // An answered item needs no hint to answer it.
    val answered = ui.answeredCard != null || ui.answeredYes != null
    LaunchedEffect(touches, signing, pending, answered) {
        guideStep = -1
        if (signing || pending == null || answered) return@LaunchedEffect
        delay(HINT_IDLE_MS)
        for (i in IdleSteps.indices) {
            if (i == HintSteps) delay(REASSURE_IDLE_MS)
            guideStep = i
            delay(IdleSteps[i].ms)
        }
        guideStep = -1
    }
    val idleStep = IdleSteps.getOrNull(guideStep)
    val idleLine = idleStep?.line?.takeIf { it != "hint_answer" }?.let { content.subjectText(it, lang) }
    val hintLit = idleStep?.line == "hint_answer"

    // What the camera reads goes to the officer, never to the person: they may not read, so nothing is asked of them.
    var lastRead by remember { mutableStateOf("" to 0L) }
    fun propose(card: String, cue: String?) {
        if (statement && card != "stop") return
        // One nod fires several head events; the same read within a few seconds is the same answer.
        val now = SystemClock.elapsedRealtime()
        if (card == lastRead.first && now - lastRead.second < SAME_READ_MS) return
        lastRead = card to now
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onCameraRead(card, cue)
    }
    fun answer(card: String, cue: String? = null) {
        cue?.let(onCue)
        when {
            card == "yes" || card == "no" -> onYesNo(card == "yes")
            card in NeedCards && !pending.offers(card) -> onNeed(card)
            else -> onCard(card)
        }
        when {
            card == "yes" -> react(R.string.call_r_yes)
            card == "no" -> react(R.string.call_r_no)
            card == "stop" -> react(R.string.call_r_stop)
            card == "dont_know" || card == DONT_UNDERSTAND || card == "wrong" -> react(R.string.call_r_unsure, feel = HapticFeedbackType.TextHandleMove)
            card == "water" -> react(R.string.call_r_water)
            card == "food" -> react(R.string.call_r_food)
            card.matches(FINGERS) -> reactCount(R.plurals.call_r_fingers, card.drop(1).toInt())
            else -> react(R.string.call_r_point, cardLabel(content, card, lang), HapticFeedbackType.TextHandleMove)
        }
    }

    fun courtesyRead(seen: Everyday) = if (seen == Everyday.THANKS) propose("thank_you", "thanks") else propose("namaste", seen.name.lowercase())

    /** A need tapped on the pinned row: it becomes the subject's own message, never an answer to the item. */
    fun askNeed(id: String) {
        if (id == "stop") {
            answer("stop")
            return
        }
        onNeed(id)
        when (id) {
            "water" -> react(R.string.call_r_water)
            "food" -> react(R.string.call_r_food)
        }
    }

    val hint = content.subjectText("hint_answer", lang)
    // Their language is not known yet, so the prompt greets them in every script the bundle writes.
    val languages = content.languages
    val finderLine = remember(languages) { finderPrompt(languages) }
    val promptText = if (pending == Pending.LanguageFinder) finderLine ?: LANGUAGE_PROMPT else caption ?: hint ?: stringResource(R.string.call_with_you)
    // The preset chips follow the words on the call: what was asked, and what the camera has read so far.
    val heard = remember(promptText, ui.reading) {
        (listOf(promptText) + ui.reading.orEmpty().mapNotNull { it.word }).joinToString(" ")
    }
    val related = remember(heard, content) { relatedCards(heard, content.cards.keys) }

    // Held-up fingers answer an age or count question without opening a keypad.
    val isNumberOrAgeQuestion = remember(pending) {
        val q = (pending as? Pending.Ask)?.question
        q?.answer == AnswerType.AGE || q?.answer == AnswerType.COUNT || q?.id in setOf("w_age", "p_siblings", "a_age")
    }
    var heldFingerCount by remember { mutableIntStateOf(-1) }
    var heldFingerSince by remember { mutableLongStateOf(0L) }

    // Hands raised when a window closes on its own must come down once before they open the next one, or the answer
    // just ingested would be read again straight away.
    val handsDown = remember { mutableStateOf(true) }
    // A stray detection must not open a window: hands stay in view for HANDS_HOLD_MS, and after a window closes the
    // answer row holds still for REOPEN_MS, so the tiles never flip back and forth while the subject decides.
    val handsSince = remember { mutableLongStateOf(0L) }
    val closedAt = remember { mutableLongStateOf(0L) }
    var wasSigning by remember { mutableStateOf(signing) }
    LaunchedEffect(signing) {
        if (wasSigning && !signing) { handsDown.value = false; closedAt.longValue = SystemClock.elapsedRealtime() }
        wasSigning = signing
    }

    val analyzeFrame: (LandmarkFrame) -> Unit = { frame ->
        onSignFrame(frame)
        val now = frame.timestampMs
        val handsVisible = frame.leftHand != null || frame.rightHand != null
        val clock = SystemClock.elapsedRealtime()
        if (!handsVisible) { handsDown.value = true; handsSince.longValue = 0L } else if (handsSince.longValue == 0L) handsSince.longValue = clock
        // The camera analyses every frame here, so its own proposal callbacks never fire: outside a sign window each
        // reading is taken from the frame itself. Inside one, head movement is part of the answer (SessionViewModel).
        if (!signing) {
            when (frame.head) {
                Head.Nod -> propose("yes", "nod")
                Head.Shake -> propose("no", "shake")
                null -> Unit
            }
            frame.pointsAt?.let { propose(it, "point") }
            if (frame.stopPalm) propose("stop", "palm")
            if (frame.shrug) propose("dont_know", "shrug")
            frame.everyday?.let(::courtesyRead)
        }
        val held = handsVisible && clock - handsSince.longValue >= HANDS_HOLD_MS
        // Picture tiles are the answer while they are up: a hand seen then must not cover them with a reading window.
        if (held && panel == null && !signing && !statement && handsDown.value && clock - closedAt.longValue >= REOPEN_MS) onStartSigning()
        if (isNumberOrAgeQuestion && handsVisible) {
            val fingers = countOpenFingers(frame)
            if (fingers != null) {
                if (fingers == heldFingerCount) {
                    if (now - heldFingerSince > 450L && heldFingerSince > 0L) {
                        propose("n$fingers", null)
                        // Far in the future, so the same held count is sent once.
                        heldFingerSince = Long.MAX_VALUE / 2
                    }
                } else {
                    heldFingerCount = fingers
                    heldFingerSince = now
                }
            } else {
                heldFingerCount = -1
                heldFingerSince = 0L
            }
        }
    }
    // The camera calls this on its analysis thread; the body reads Compose state and may open a sign window, so it runs
    // on the main thread, where a wipe cannot slip in between the check and the write.
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val onFrameAnalyzed: (LandmarkFrame) -> Unit = { frame ->
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) analyzeFrame(frame)
        else main.post { analyzeFrame(frame) }
    }

    // The footer's own height, so the caption and a panel stop just above it instead of guessing.
    var footerPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val footerInset = with(density) {
        (if (footerPx > 0) footerPx else (NEED_ROW_HEIGHT + Space.sm + Space.xs).roundToPx()).toDp()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LocalCall.current.bg)
            // The first Tab lands here and reveals the controls; a key inside a panel is not the stage's own.
            .focusRequester(gate)
            .onFocusChanged { atGate = it.isFocused }
            .focusable()
            .onKeyEvent {
                if (atGate) reveal = true
                false
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        if (awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }) touches++
                    }
                }
            },
    ) {
        val avatarView: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.radialGradient(listOf(LocalCall.current.surface, LocalCall.current.bg))),
                )
                avatar(idleStep?.line)

        }

        val cameraView: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                CameraMirror(
                    tracker = tracker,
                    modifier = Modifier.fillMaxSize(),
                    showSkeleton = showVictimSkeleton,
                showFace = true,
                fill = swapped,
                    onFrame = onFrameAnalyzed,
                    onHead = { head ->
                        when (head) {
                            Head.Nod -> propose("yes", "nod")
                            Head.Shake -> propose("no", "shake")
                        }
                    },
                    onPoint = { pointId -> propose(pointId, "point") },
                    onStopPalm = { propose("stop", "palm") },
                    onShrug = { propose("dont_know", "shrug") },
                    onEveryday = ::courtesyRead,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(LocalCall.current.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_videocam), contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(Space.xl))
                    }
                }

                Surface(
                    shape = RoundedCornerShape(Radius.r8),
                    color = if (signing) StageTones.signing else StageTones.veil,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(Space.s6),
                ) {
                    Text(
                        text = stringResource(if (signing) R.string.call_signing else R.string.call_you),
                        color = Color.White,
                        fontSize = TypeSize.s10,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = Space.s6, vertical = Space.xxs),
                    )
                }
            }
        }

        if (panel != null) {
            // Lifted clear of the footer below it, so no panel button is covered.
            Column(Modifier.fillMaxSize().imePadding().padding(bottom = footerInset)) {
                Box(Modifier.weight(if (panelCollapsed) 1f else 1f - panelShare).fillMaxWidth().onSizeChanged { avatarAreaPx = it.height }) { avatarView() }
                Text(
                    litWord(promptText, captionLight?.inText(promptText)), fontFamily = Baloo, fontWeight = FontWeight.Bold, fontSize = TypeSize.s17, color = Color.White,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.s6),
                    style = LocalTextStyle.current.copy(textDirection = captionDirection(lang)),
                )
                if (panelCollapsed) PanelStrip(onExpandPanel, Modifier.fillMaxWidth().navigationBarsPadding().padding(start = Space.lg, end = Space.lg, bottom = Space.lg))
                else panel(Modifier.weight(panelShare).fillMaxWidth().navigationBarsPadding().padding(start = Space.lg, end = Space.lg, bottom = Space.lg).popIn(rememberPopIn(0)))
            }
        } else Box(
            modifier = Modifier.fillMaxSize().padding(bottom = if (swapped && cameraOn) Space.none else Space.s90),
            contentAlignment = Alignment.Center,
        ) { if (swapped && cameraOn) cameraView() else avatarView() }

        if (cameraOn) {
            // With a panel open the character's area is short: the window stays inside it, never over the panel.
            val roomForPip = with(LocalDensity.current) { avatarAreaPx.toDp() } - Space.s13 - Space.s6
            val pipHeight = if (panel != null && avatarAreaPx > 0) minOf(Space.s130 * (16f / 9f), maxOf(roomForPip, Space.s72)) else Space.s130 * (16f / 9f)
            val pipWidth = pipHeight * (9f / 16f)
            val pipShape = RoundedCornerShape(Radius.r20)

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = if (swapped) Space.s44 else Space.s13, end = Space.s13)
                    .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                    // Hidden, the window stays composed but unseen and untouchable, so the camera keeps reading.
                    .then(if (selfieHidden) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier)
                    .size(pipWidth, pipHeight)
                    .clip(pipShape)
                    .border(
                        BorderStroke(
                            if (signing) Space.s3 else Space.xxs,
                            if (signing) StageTones.signing else StageTones.veilSoft,
                        ),
                        pipShape,
                    )
                    .shadow(Space.sm, pipShape)
                    // No pointer handling while hidden: taps reach whatever is drawn under the window.
                    .then(if (selfieHidden) Modifier else Modifier
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                pipOffsetX += dragAmount.x
                                pipOffsetY += dragAmount.y
                            }
                        }
                        .clickable(onClickLabel = stringResource(R.string.stage_swap_views)) { swapped = !swapped }),
            ) {
                if (swapped && panel == null) avatarView() else cameraView()
            }
        }

        // The call's own chrome is the footer; who is on the line is the picture itself.

        // Pinned for every state, a grid of four to a row: content, not a fadeable control, never buried by a panel.
        StageFooter(
            content = content,
            lang = lang,
            signing = signing,
            statement = statement,
            rights = rightsNotice != null,
            next = onNext != null,
            answered = ui.answeredCard,
            canDraw = onDraw != null,
            canWrite = onWrite != null,
            flow = if (barIds.isEmpty()) null else bar,
            onYes = { answer("yes") },
            onNo = { answer("no") },
            onNext = { onNext?.invoke() },
            onDone = onDoneSigning,
            onUnsure = { answer(DONT_UNDERSTAND) },
            onEmoji = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onOpenExpressBoard()
            },
            onDraw = { onDraw?.invoke() },
            onWrite = { onWrite?.invoke() },
            onLanguage = onChooseLanguage,
            // The footer is the subject's own half of the conversation: a tap sends the need as their message.
            onNeed = { id -> askNeed(id) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .onSizeChanged { footerPx = it.height }
                .padding(start = Space.md, end = Space.md, bottom = Space.sm),
        )
        if (panel != null) return@Box

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = footerInset + Space.xs, start = Space.lg, end = Space.lg)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            // One dot per sign seen, never the reader's words: those are proposals the subject has not confirmed.
            SeenSigns(ui.reading.orEmpty(), Modifier)
            SignSlowerCue(ui.reading?.lastOrNull()?.takeIf { it.slower }, content, lang, Modifier)

            AnimatedVisibility(visible = recentReaction != null) {
                Surface(
                    shape = RoundedCornerShape(Radius.r20),
                    color = LocalCall.current.surface.copy(alpha = 0.93f),
                    border = BorderStroke(Space.hair, LocalCall.current.accent),
                ) {
                    Text(
                        text = when (val reaction = recentReaction) {
                            null -> ""
                            is Reaction.Text -> if (reaction.arg == null) stringResource(reaction.id) else stringResource(reaction.id, reaction.arg)
                            is Reaction.Count -> pluralStringResource(reaction.id, reaction.n, reaction.n)
                        },
                        fontFamily = Baloo,
                        fontWeight = FontWeight.Bold,
                        fontSize = TypeSize.s13,
                        color = LocalCall.current.accent,
                        modifier = Modifier.padding(horizontal = Space.lg, vertical = Space.s6),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(Radius.r24),
                color = LocalCall.current.bg.copy(alpha = 0.87f),
                border = BorderStroke(Space.s1_5, StageTones.hairline),
                shadowElevation = Space.s10,
                modifier = Modifier.fillMaxWidth().testTag("call.caption"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = Space.s18, vertical = Space.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CallCaption(promptText, captionLight?.inText(promptText), onWordTap, direction = captionDirection(lang))
                    // Preset chips for the related words on this call; content, so they stay after the controls fade.
                    if (related.isNotEmpty()) RelatedChipRow(related, content, lang, { answer(it) }, Modifier.padding(top = Space.sm))
                    rightsNotice?.let {
                        Text(it, fontSize = TypeSize.s13, color = LocalCall.current.accentSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Space.xs))
                    }
                    // A young child is not made to read instructions; the character and the guide show them.
                    if (!child && !statement && caption != null) (idleLine ?: hint)?.let {
                        // Lit and larger while the character acts it out, and the reassurance takes its place when idle.
                        val lit = hintLit || idleLine != null
                        Text(litWord(it, idleHighlight?.inText(it).takeIf { lit }), fontSize = if (lit) TypeSize.s15 else TypeSize.s11, color = if (lit) Color.White else LocalCall.current.muted, fontWeight = if (lit) FontWeight.Bold else null, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Space.xxs))
                    }
                }
            }
        }
    }
}

/** One idle beat: the subject line shown ("hint_answer" lights the hint) and for how long. */
private class IdleStep(val line: String, val ms: Long)
// Long enough for each line to be spoken and signed in full.
private val IdleSteps = listOf(IdleStep("hint_answer", 10_000), IdleStep("watching", 7_000), IdleStep("rule_dont_know", 7_000))
/** The first step lights the hint; the rest reassure after a longer wait. */
private const val HintSteps = 1
private const val HINT_IDLE_MS = 8_000L
private const val REASSURE_IDLE_MS = 15_000L
/** A repeat of the same camera read within this is not sent again. */
private const val SAME_READ_MS = 3_000L


private val FINGERS = Regex("n\\d+")

internal fun cardLabel(content: ContentBundle, card: String, lang: String): String =
    content.cards[card]?.label?.or(lang) ?: card.removePrefix("n").takeIf { card.matches(FINGERS) } ?: card

private const val HANDS_HOLD_MS = 800L
private const val REOPEN_MS = 10_000L

private const val LANGUAGE_PROMPT = "भाषा चुनें · ভাষা বাছুন · மொழி · Choose your language"

/** The script a salutation is written in: greetings sharing one script take one place on the line, not a repeat. */
internal fun scriptOf(hello: String): Character.UnicodeBlock? =
    hello.firstOrNull()?.let { Character.UnicodeBlock.of(it) }

/** The finder's one line: a greeting in every script the bundle writes, each language's own word for its script.
 * Null when no language carries a greeting, so the caller keeps [LANGUAGE_PROMPT]. */
internal fun finderPrompt(languages: List<Language>): String? =
    languages.mapNotNull { language -> language.hello.takeIf { it.isNotBlank() }?.let { scriptOf(it) to it } }
        .distinctBy { it.first }
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" / ") { it.second }
