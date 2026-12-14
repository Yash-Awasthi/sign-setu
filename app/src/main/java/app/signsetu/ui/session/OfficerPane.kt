package app.signsetu.ui.session

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.signsetu.assistant.Suggestion
import app.signsetu.assistant.Assistant
import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import app.signsetu.ui.components.OfficerAuth
import app.signsetu.ui.components.SubjectSpeech
import app.signsetu.ui.components.StopOnBackground
import app.signsetu.voice.WavPlayer
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.view.WindowCompat
import app.signsetu.R
import androidx.compose.runtime.mutableIntStateOf
import app.signsetu.ui.components.LocalOnlineAssistant
import app.signsetu.data.content.isDevanagari
import app.signsetu.data.content.Phrase
import app.signsetu.data.content.Question
import app.signsetu.data.content.SignLanguage
import app.signsetu.data.content.forSignLanguage
import app.signsetu.data.content.toHindi
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import app.signsetu.data.session.EventType
import app.signsetu.ui.avatar.MiniFace
import app.signsetu.ui.components.GuardedAlertDialog
import app.signsetu.ui.theme.LocalInk
import app.signsetu.ui.theme.Space
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import app.signsetu.ui.pair.PairedPane
import app.signsetu.ui.pair.PairedBar
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import app.signsetu.ui.theme.Radius
import app.signsetu.ui.theme.StageLight
import app.signsetu.ui.theme.TypeSize
import androidx.compose.foundation.text.TextAutoSize

private const val THANK_YOU = "e7"

private enum class Sheet { BOARD_SHOW, BOARD_ATTACH, GESTURE, NOTES, CHANGE, DICTIONARY }

/** The phrase bank sits beside the triage groups as one more group. */
private const val WORD_SEP = "\u0001"

/** The officer's side of the phone. The main page is quick two-way transcription, laid out like a messaging
 * app: the conversation, a few prepared questions, a composer that signs typed text. */
@Composable
fun OfficerPane(
    ui: SessionUi,
    vm: SessionViewModel,
    officerLang: String,
    favourites: Set<String>,
    onFavourite: (String) -> Unit,
    assistant: Assistant?,
    onCallInterpreter: (() -> Unit)?,
    onShare: (File) -> Unit,
    /** Saves the session under the given name, or deletes it when null. */
    onEndSession: (String?) -> Unit,
    /** A rooted phone keeps no history: finishing deletes the session. */
    historyOff: Boolean = false,
    /** Leaves with the session still open; the second screen, if any, is released. */
    onLeave: () -> Unit = {},
    canReadSigns: Boolean = false,
    /** Set while a second screen shows the stage. */
    paired: PairedPane? = null,
    onSecondScreen: (() -> Unit)? = null,
    islReorder: Boolean = true,
) {
    val signLanguage = ui.signLanguage
    val content = remember(vm.content, signLanguage) { vm.content.forSignLanguage(signLanguage) }
    val ink = LocalInk.current
    // The header's one End control names itself; the same string is its content description.
    val endLabel = stringResource(R.string.wrap_end_now)
    val subjectLang = ui.session.subjectLang
    val subjectLanguage = content.language(subjectLang)
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var replaying by rememberSaveable { mutableStateOf<Long?>(null) }
    // The answer the officer last asked to hear; a fetch that resolves after a newer tap is stale.
    var latestAudio by remember { mutableStateOf<Long?>(null) }
    var askSensitive by rememberSaveable { mutableStateOf(false) }
    var askEnd by rememberSaveable { mutableStateOf(false) }
    var saveAs by rememberSaveable { mutableStateOf<String?>(null) }
    var askLeave by rememberSaveable { mutableStateOf(false) }
    // Sheets and dialogs take Back first; on the page it steps to the first tab, then leaves with the session still
    // open, to resume from the start screen. With a second screen it asks first. Finishing is always a deliberate tap.
    val backAction = backAction(page, paired != null)
    BackHandler(enabled = backAction != BackAction.LEAVE) { if (backAction == BackAction.FIRST_TAB) page = 0 else askLeave = true }
    var export by remember { mutableStateOf<ExportState?>(null) }
    val cloud = LocalOnlineAssistant.current
    val autoConv by vm.auto.conv.collectAsStateWithLifecycle()
    // The station's own model offers the same help as the gateway, without data leaving the department.
    val brain = app.signsetu.ui.components.LocalBrain.current
    // Read here so the offers follow the station's heartbeat; stationUp() alone is not observed by Compose.
    val station = brain?.state?.collectAsStateWithLifecycle()?.value
    val aiOffer by produceState(false, cloud, station) { value = cloud.stationUp() || cloud.sendsSessionData() }
    // The AI draft summary joins the export only when the officer ticks it in the finish dialog.
    var includeSummary by rememberSaveable { mutableStateOf(false) }
    // Session data leaves the phone only after the officer allows it once for this session.
    var cloudConsent by rememberSaveable { mutableStateOf(false) }
    SideEffect { vm.auto.cloudAllowed = cloudConsent }
    var awaitingConsent by remember { mutableStateOf<(() -> Unit)?>(null) }
    val activity = LocalActivity.current
    var stopSeen by rememberSaveable { mutableStateOf<Long?>(null) }
    var phrase by remember { mutableStateOf<Phrase?>(null) }
    val scope = rememberCoroutineScope()
    val withConsent: (() -> Unit) -> Unit = { action ->
        scope.launch { if (!cloudConsent && cloud.sendsSessionData()) awaitingConsent = action else action() }
    }
    val res = LocalResources.current
    val defaultName = ui.session.title ?: defaultTitle(res, ui.session.startedAt)
    val attached = rememberSaveable(saver = stateListSaver()) { mutableStateListOf<String>() }
    // Typed words held by event id ("say:", "sign:") and Show picks ("show"), so dismiss and rotation keep them.
    val drafts = vm.drafts
    // Held here so closing a sheet does not drop what was typed or picked.
    var logNote by rememberSaveable { mutableStateOf("") }
    var boardDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var ownText by rememberSaveable { mutableStateOf("") }
    // The brain's sign order for the text being typed, asked for once typing pauses; the phone's order stands without it.
    var glossed by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    LaunchedEffect(ownText, brain, islReorder) {
        val t = ownText.trim()
        // Asked only when the phone reorders typed text at all (Sign in ISL order); off, the order is as typed.
        if (!islReorder || brain == null || !brain.paired || t.length < 3 || glossed?.first == t) return@LaunchedEffect
        kotlinx.coroutines.delay(GLOSS_PAUSE_MS)
        brain.gloss(t, if (t.isDevanagari()) "hi" else "en", content.words.keys)?.let { glossed = t to it }
    }
    var voiceOpen by remember { mutableStateOf(false) }
    var suggestion by remember { mutableStateOf<Suggestion?>(null) }
    var thinking by remember { mutableStateOf(false) }
    var noHelp by remember { mutableStateOf(false) }
    // The instant Hindi caption: previewed while typing, made again from the final text on Send.
    var draft by remember { mutableStateOf<String?>(null) }
    var draftOff by remember { mutableStateOf(false) }
    fun hindi(text: String): String? {
        val t = text.trim()
        val english = subjectLang == "hi" && officerLang != "hi" && t.any { it in 'a'..'z' || it in 'A'..'Z' } && t.none { it in 'ऀ'..'ॿ' }
        return if (english) content.toHindi(t)?.hi else null
    }
    LaunchedEffect(ownText, subjectLang, officerLang, content) {
        delay(250)
        draft = withContext(Dispatchers.Default) { hindi(ownText) }
    }
    // Kept by the view model: this pane leaves the screen whenever the stage is shown.
    val modes = remember(ui.session.profile) { vm.modesFor(ui.session.profile, defaultModes(ui.session.profile)) }

    // A request to stop stays on screen until the officer acknowledges it or shows something new.
    val lastStop = ui.events.lastOrNull { it.type == EventType.QUESTION_SHOWN || it.cardId in PauseCards }?.takeIf { it.cardId in PauseCards }

    // The ink header needs light status-bar icons; the rest of the app uses dark ones.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { before?.let { controller.isAppearanceLightStatusBars = it } }
    }

    // Leaving the pane silences a recorded answer; without this the static AudioTrack plays on after the screen.
    DisposableEffect(Unit) { onDispose { WavPlayer.stop() } }
    // The pane stays composed while the screen is off, so onDispose alone would leave the take talking behind another app.
    StopOnBackground { WavPlayer.stop() }

    var run by rememberSaveable { mutableStateOf(listOf<String>()) }
    var sayingBackId by rememberSaveable { mutableStateOf<Long?>(null) }
    val sayingBack = ui.events.firstOrNull { it.id == sayingBackId }
    val context = LocalContext.current
    val runQuestions = remember(run, content) { run.mapNotNull { id -> content.questions.firstOrNull { it.id == id } } }
    val sensitiveGroups = remember(content) { content.groups.filter { it.sensitive }.map { it.id } }
    val addToRun = { q: Question ->
        when {
            q.group in sensitiveGroups -> Toast.makeText(context, R.string.run_no_sensitive, Toast.LENGTH_SHORT).show()
            q.id in run -> Unit
            run.size >= RUN_MAX -> Toast.makeText(context, R.string.run_full, Toast.LENGTH_SHORT).show()
            else -> run = run + q.id
        }
    }

    // The last thing the officer chose is what Send shows: an item picked after typing leaves the text in the box.
    val prepareTyped = {
        if (ownText.isNotBlank() && (ui.pending == null || ui.pending is Pending.FreeText)) {
            val caption = suggestion?.caption ?: if (draftOff) null else hindi(ownText)
            vm.prepare(Pending.FreeText(ownText.trim(), attached.toList(), typedModes(modes, islReorder), caption, order = glossed?.takeIf { it.first == ownText.trim() }?.second))
            ownText = ""
            attached.clear()
            suggestion = null
            draftOff = false
        }
    }
    val counsel by vm.counsellor.counsel.collectAsStateWithLifecycle()
    // The AI counsellor writes the officer's side: on a second screen the officer watches here; alone, it runs the stage (Counsellor.kt).
    val startCounsel: () -> Unit = {
        when {
            ui.session.role == app.signsetu.data.session.Role.ACCUSED -> Toast.makeText(context, R.string.ai_not_for_accused, Toast.LENGTH_LONG).show()
            ui.session.role != app.signsetu.data.session.Role.VICTIM -> Toast.makeText(context, R.string.ai_needs_victim, Toast.LENGTH_LONG).show()
            !cloud.stationUp() && (!cloud.available || !cloud.enrolled) -> Toast.makeText(context, R.string.ai_needs_online, Toast.LENGTH_LONG).show()
            else -> withConsent {
                page = 0
                vm.counsellor.start(
                    counselPrompt(subjectLanguage?.english ?: subjectLang, ui.child),
                    write = { system, transcript ->
                        val events = vm.ui.value?.events.orEmpty()
                        cloud.ask(system, transcript, subjectNames(events, content, officerLang), 300, subjectDetails(events, content, officerLang))
                    },
                    transcript = { counselHistory(it, content) },
                )
            }
        }
    }
    val send = {
        // Anything the officer sends themselves takes the conversation back from the counsellor.
        if (counsel != Counsel.Off) vm.counsellor.takeOver()
        if (run.isNotEmpty() && ownText.isBlank()) {
            vm.showRun(runQuestions.map { Pending.Ask(it) })
            run = emptyList()
        } else {
            prepareTyped(); if (paired?.allowShow?.invoke() != false) vm.show()
        }
    }
    val read = { if (counsel != Counsel.Off) vm.counsellor.takeOver(); prepareTyped(); vm.readSigns() }
    val onTool = { tool: Tool ->
        when (tool) {
            Tool.GESTURE -> sheet = Sheet.GESTURE
            Tool.BOARD -> sheet = Sheet.BOARD_SHOW
            Tool.ATTACH -> sheet = Sheet.BOARD_ATTACH
            Tool.LANGUAGE -> { vm.prepare(Pending.LanguageFinder); page = 0 }
            Tool.RULES -> { vm.prepare(Pending.GroundRules()); page = 0; if (paired?.allowShow?.invoke() != false) vm.show() }
            Tool.DICTIONARY -> sheet = Sheet.DICTIONARY
        }
    }

    Surface(color = MaterialTheme.colorScheme.background) { Column(Modifier.fillMaxSize().imePadding()) {
        Surface(color = Color.Transparent, contentColor = ink.onBand, shape = RoundedCornerShape(bottomStart = Space.xl, bottomEnd = Space.xl), shadowElevation = Space.xs) {
            Row(
                Modifier.background(ink.brush).statusBarsPadding().fillMaxWidth().padding(start = Space.lg, end = Space.xs, top = Space.sm, bottom = Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(Radius.r16))
                        .clickable(onClickLabel = stringResource(R.string.officer_change), role = Role.Button) { sheet = Sheet.CHANGE }
                        .padding(vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniFace(Space.s40, StageLight.skyTop)
                    // Only the language: who the person is goes in the officer's quick notes.
                    Column(Modifier.padding(start = Space.sm)) {
                        // Two lines, not "name · English" on one: beside End session a narrow phone cut the English off.
                        // A long name shrinks to fit before it is cut.
                        Text(
                            subjectLanguage?.name ?: subjectLang, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(minFontSize = TypeSize.s11, maxFontSize = TypeSize.s16),
                        )
                        subjectLanguage?.english?.takeIf { it != subjectLanguage.name }?.let {
                            Text(
                                it, style = MaterialTheme.typography.bodySmall, color = ink.onBandMuted, maxLines = 1,
                                autoSize = TextAutoSize.StepBased(minFontSize = TypeSize.s9, maxFontSize = TypeSize.s12),
                            )
                        }
                        if (signLanguage == SignLanguage.ASL) {
                            Text("ASL (${stringResource(R.string.asl_experimental_badge)})", style = MaterialTheme.typography.bodySmall, color = ink.onBandMuted, maxLines = 1)
                        }
                    }
                }
                onCallInterpreter?.let { call ->
                    IconButton(onClick = call) { Icon(Icons.Filled.Call, contentDescription = stringResource(R.string.officer_call)) }
                }
                // Muting the person's speech sits on the surface, never in the menu: the owner's rule, the officer must
                // find it without opening anything.
                val muted by SubjectSpeech.muted
                IconButton(onClick = { SubjectSpeech.set(!muted); WavPlayer.stop() }) {
                    Icon(
                        painterResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume),
                        contentDescription = stringResource(if (muted) R.string.speech_unmute else R.string.speech_mute),
                    )
                }
                IconButton(onClick = { sheet = Sheet.NOTES }) { Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.qn_title)) }
                OfficerMenu(
                    ui = ui,
                    vm = vm,
                    canChangeSignLanguage = paired == null || ui.onStage == null,
                )
                // The one obvious way to finish: on the surface, no menu to open, at the same level as the icons.
                Button(
                    onClick = { askEnd = true },
                    contentPadding = PaddingValues(horizontal = Space.sm),
                    modifier = Modifier
                        .heightIn(min = Space.s48)
                        .testTag("officer.end")
                        .semantics { contentDescription = endLabel },
                ) {
                    Text(endLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }

        paired?.let { PairedBar(it, ui, content, officerLang) }
        if (signLanguage == SignLanguage.ASL) AslExperimentalBanner()

        PrimaryTabRow(selectedTabIndex = page, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = page == 0, onClick = { page = 0 }, text = { Text(stringResource(R.string.officer_tab_transcribe), style = MaterialTheme.typography.titleSmall) })
            Tab(selected = page == 1, onClick = { page = 1 }, text = { Text(stringResource(R.string.officer_tab_more), style = MaterialTheme.typography.titleSmall) })
        }

        if (page == 1) {
            MorePage(
                ui = ui,
                content = content,
                officerLang = officerLang,
                onGroup = { g -> if (g.sensitive && !ui.sensitiveUnlocked) askSensitive = true else vm.selectGroup(g.id) },
                onQuestion = { q ->
                    val again = (ui.pending as? Pending.Ask)?.question?.id == q.id
                    vm.prepare(if (again) null else Pending.Ask(q))
                    if (!again) page = 0
                },
                onPhrase = { phrase = it },
                onAddToRun = addToRun,
                onTool = onTool,
                onSecondScreen = onSecondScreen,
                onCounsel = if ((station?.online == true && cloud.stationUp()) || (cloud.available && cloud.enrolled)) startCounsel else null,
                auto = vm.auto,
                modifier = Modifier.weight(1f),
            )
        } else {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Transcript(ui.events, ui.session.profile, ui.signed, onReplay = { replaying = it }, Modifier.fillMaxSize(), onSayBack = { sayingBackId = it.id }, drawing = vm::drawing,
                onPlayAudio = { id ->
                    latestAudio = id
                    scope.launch {
                        val wav = vm.audio(id) ?: return@launch
                        // A newer tap replaced this fetch while it was decrypting; its answer is no longer wanted.
                        if (isLatestTake(id, latestAudio)) WavPlayer.play(context, wav)
                    }
                }, onAskAgain = { if (counsel != Counsel.Off) vm.counsellor.takeOver(); vm.askAgain(it) })
            // The scope-free overload: inside this Box the Column's AnimatedVisibility does not apply.
            androidx.compose.animation.AnimatedVisibility(
                lastStop != null && lastStop.id != stopSeen && paired == null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = Space.lg),
            ) {
                StopBanner(onOk = { stopSeen = lastStop?.id })
            }
        }

        if (counsel != Counsel.Off) CounsellorPanel(counsel, vm.counsellor, onResume = startCounsel)
        else if (autoConv != Conv.Off && ownText.isEmpty()) AutoPanel(vm.auto, ui, content, officerLang)
        if (ui.reading != null) LiveReading(vm.live, ui.reading)
        pendingReading(ui.events)?.let { ev -> ui.signed[ev.id]?.let { segs ->
            val reading = rememberReading(ev.id, segs, ui.pending, content, subjectNames(ui.events, content, officerLang), subjectDetails(ui.events, content, officerLang), ui.speakerGender)
            SignPredictions(ev.id, segs, onPick = { words, sentence -> vm.acceptSigned(ev.id, words, sentence) }, reading = reading, cameraText = ev.text, onCorrect = { vm.correctSigned(ev.id, it) })
        } }
        Dock(
            ui = ui,
            content = content,
            officerLang = officerLang,
            text = ownText,
            onText = {
                if (ownText.isBlank() && it.isNotBlank() && ui.pending != null && ui.pending !is Pending.FreeText) vm.prepare(null)
                ownText = it; suggestion = null; noHelp = false; if (it.isBlank()) draftOff = false
            },
            assistant = assistant != null,
            canRead = canReadSigns,
            thinking = thinking,
            suggestion = suggestion,
            noHelp = noHelp,
            onAssist = {
                val language = content.language(subjectLang)
                if (assistant != null && language != null && !thinking) {
                    thinking = true
                    val asked = ownText.trim()
                    scope.launch {
                        // A caption for text since edited would go out with the new words on Send.
                        val got = try {
                            assistant.suggest(asked, language, subjectNames(ui.events, content, officerLang), subjectDetails(ui.events, content, officerLang))
                        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        } finally {
                            thinking = false
                        }
                        if (ownText.trim() == asked) {
                            suggestion = got
                            noHelp = got == null
                        }
                    }
                }
            },
            onDiscard = { suggestion = null },
            draft = draft.takeIf { !draftOff },
            onDraftOff = { draftOff = true },
            modes = modes,
            onMode = { if (!modes.remove(it)) modes.add(it) },
            attached = attached,
            onPictures = { onTool(if (ownText.isNotEmpty()) Tool.ATTACH else Tool.BOARD) },
            onQuestion = { q -> vm.prepare(if ((ui.pending as? Pending.Ask)?.question?.id == q.id) null else Pending.Ask(q)) },
            onClear = { vm.prepare(null) },
            onSend = send,
            onRead = read,
            onVoice = { voiceOpen = true },
            run = runQuestions,
            onRunRemove = { q -> run = run - q.id },
            onAskNow = { q -> vm.prepare(Pending.Ask(q)); send() },
            onRunAsk = { q ->
                if (counsel != Counsel.Off) vm.counsellor.takeOver()
                run = run - q.id
                vm.showRun(listOf(Pending.Ask(q)))
            },
            onAddToRun = addToRun,
            onRunBasics = {
                // The opening question has been shown already; the next three safety questions follow it.
                content.questions.filter { it.group == "safety" && it.id != "s1" }.take(3).forEach(addToRun)
            },
            onTemplate = { p, s -> vm.prepare(Pending.PhraseAsk(p, s)); ownText = "" },
        )
        }
    } }

    phrase?.let { p ->
        PhraseSheet(p, content, officerLang, onPick = { slot -> vm.prepare(Pending.PhraseAsk(p, slot)); phrase = null; page = 0 }, onDismiss = { phrase = null })
    }
    sayingBack?.let { e ->
        val key = "say:${e.id}"
        SayBackDialog(
            e, drafts[key] ?: e.text.orEmpty(), onDraft = { drafts[key] = it },
            onSend = { words -> vm.sayBack(e, words, typedModes(modes, islReorder)); drafts.remove(key); sayingBackId = null },
            onDismiss = { sayingBackId = null },
        )
    }
    replaying?.let { id ->
        ui.signed[id]?.let { segments ->
            SignedSheet(
                segments,
                onAccept = { vm.acceptSigned(id, it); drafts.remove("sign:$id"); replaying = null },
                onDismiss = { replaying = null },
                onAsk = { vm.askSubject(id, it); replaying = null },
                draft = drafts["sign:$id"]?.split(WORD_SEP), onDraft = { drafts["sign:$id"] = it.joinToString(WORD_SEP) },
                canAsk = { vm.canAskSubject(id, it) },
            )
        }
    }
    when (sheet) {
        Sheet.BOARD_SHOW -> BoardSheet(
            content, officerLang, drafts["show"]?.split(",")?.filter { it.isNotEmpty() }.orEmpty(), favourites, onFavourite,
            onUse = { vm.prepare(Pending.Cards(it)); drafts.remove("show"); sheet = null; page = 0 },
            onDismiss = { sheet = null }, onDraft = { drafts["show"] = it.joinToString(",") },
        )
        Sheet.BOARD_ATTACH -> BoardSheet(
            content, officerLang, boardDraft?.split(",")?.filter { it.isNotEmpty() } ?: attached.toList(), favourites, onFavourite,
            onUse = { attached.clear(); attached.addAll(it); boardDraft = null; sheet = null },
            onDismiss = { sheet = null }, onDraft = { boardDraft = it.joinToString(",") },
        )
        Sheet.GESTURE -> GestureSheet(content, officerLang, onPick = { entry, found -> vm.prepare(Pending.ShowBack(entry, checkChoices(entry.card, found.map { it.card }))); sheet = null; page = 0 }, onDismiss = { sheet = null })
        Sheet.NOTES -> QuickNotesSheet(ui, vm, locked = paired != null && ui.onStage != null, logNote, { logNote = it }, onDismiss = { sheet = null })
        Sheet.DICTIONARY -> IslDictionarySheet(content, officerLang, signLanguage, onShow = { vm.prepare(Pending.Ask(it)); sheet = null; page = 0 }, onDismiss = { sheet = null })
        // The language stays fixed while an item is on a second screen.
        Sheet.CHANGE -> if (paired == null || ui.onStage == null) ChangeSheet(content, subjectLang, onLanguage = vm::setSubjectLang, onDismiss = { sheet = null })
        null -> Unit
    }

    if (askLeave) {
        GuardedAlertDialog(
            onDismissRequest = { askLeave = false },
            title = { Text(stringResource(R.string.leave_title)) },
            text = { Text(stringResource(R.string.leave_body)) },
            confirmButton = { TextButton(onClick = { askLeave = false; onLeave() }) { Text(stringResource(R.string.leave_confirm)) } },
            dismissButton = { TextButton(onClick = { askLeave = false }) { Text(stringResource(R.string.leave_stay)) } },
        )
    }
    if (askSensitive) {
        GuardedAlertDialog(
            onDismissRequest = { askSensitive = false },
            icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
            title = { Text(stringResource(R.string.sensitive_title)) },
            text = { Text(stringResource(R.string.sensitive_body)) },
            confirmButton = {
                TextButton(onClick = { askSensitive = false; vm.unlockSensitive(); vm.selectGroup("sensitive") }) {
                    Text(stringResource(R.string.sensitive_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { askSensitive = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (voiceOpen) VoiceSheet(
        consented = ui.events.any { it.type == EventType.SYSTEM && it.text == SYSTEM_VOICE_CONSENT },
        brain = brain,
        lang = subjectLang,
        onConsent = vm::consentToVoice,
        onRecorded = { wav -> vm.recordSpeech(wav, brain) },
        onDismiss = { voiceOpen = false },
    )
    if (askEnd) {
        val startExport: () -> Unit = {
            askEnd = false
            OfficerAuth.confirm(activity, {
                export = ExportState.Working
                scope.launch {
                    val summary = if (includeSummary) {
                        runCatching { cloud.report(sessionLog(ui.events), ui.session.role.name, subjectLang, subjectNames(ui.events, content, officerLang), signLanguage, subjectDetails(ui.events, content, officerLang)) }.getOrNull()
                    } else null
                    val by = shownBy(ui.events)
                    val idle = notActedOn(ui.events)
                    val section = detailsSection(res, content, officerLang, ui.events)
                    export = runCatching { vm.exportReport(reportText(res, ui, content), recordDetail(res, content, officerLang, ui.events) { eventDetail(res, it, by, idle) }, section, summary) }
                        .fold({ ExportState.Ready(it) }, { ExportState.Failed })
                }
            })
        }
        // The everyday "Thank you." from the lesson sheet closes the conversation on the stage.
        val thanks = content.question(THANK_YOU)
        WrapUpDialog(
            historyOff = historyOff,
            summary = remember(ui.events) { wrapUp(ui.events, ui.session.startedAt, System.currentTimeMillis()) },
            title = saveAs ?: defaultName,
            onTitle = { saveAs = it },
            onThank = thanks?.takeIf { paired?.allowShow?.invoke() != false }?.let { q -> { askEnd = false; vm.prepare(Pending.Ask(q)); vm.show() } },
            aiOffer = aiOffer,
            includeSummary = includeSummary,
            onIncludeSummary = { includeSummary = it },
            onExport = startExport,
            onSave = { askEnd = false; onEndSession(saveAs ?: defaultName) },
            onDelete = { askEnd = false; onEndSession(null) },
            reopened = ui.session.savedThrough != null,
            onDismiss = { askEnd = false },
        )
    }
    val modal = askLeave || askEnd || export != null || awaitingConsent != null || sheet != null || askSensitive || phrase != null || sayingBack != null || replaying != null
    awaitingConsent?.let { action ->
        GuardedAlertDialog(
            onDismissRequest = { awaitingConsent = null },
            // A build without a gateway sends to a third party, so the question names that instead.
            title = { Text(stringResource(if (cloud.viaGateway) R.string.cloud_consent_title else R.string.cloud_consent_title_direct)) },
            text = { Text(stringResource(if (cloud.viaGateway) R.string.cloud_consent_body else R.string.cloud_consent_body_direct)) },
            confirmButton = { TextButton(onClick = { awaitingConsent = null; cloudConsent = true; action() }) { Text(stringResource(R.string.cloud_consent_allow)) } },
            dismissButton = { TextButton(onClick = { awaitingConsent = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    export?.let { state ->
        ExportDialog(
            state = state,
            onShare = { (state as? ExportState.Ready)?.let { onShare(it.file) } },
            onFinish = { (state as? ExportState.Ready)?.file?.delete(); export = null; onEndSession(saveAs ?: defaultName) },
            onDismiss = { export = null },
        )
    }
}

/** A fetched answer plays only while its id is still the one the officer last tapped; a slower earlier tap is dropped. */
internal fun isLatestTake(requested: Long, latest: Long?) = requested == latest

/** Typing pause after which the station brain is asked for the text's sign order. */
private const val GLOSS_PAUSE_MS = 700L
