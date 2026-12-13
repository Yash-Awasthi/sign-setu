package app.signsetu.ui.start

import android.Manifest
import android.app.Activity
import android.widget.Toast
import app.signsetu.net.BrainClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import app.signsetu.ui.theme.LocalMotion
import app.signsetu.ui.theme.motion
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.signsetu.R
import app.signsetu.camera.hasCameraPermission
import app.signsetu.data.content.ContentBundle
import app.signsetu.data.session.Profile
import app.signsetu.data.session.Role as SessionRole
import app.signsetu.data.session.Session
import app.signsetu.data.session.SessionRepository
import app.signsetu.ui.avatar.Avatar
import app.signsetu.ui.avatar.FlatAvatar
import app.signsetu.ui.avatar.MiniFace
import app.signsetu.ui.components.BrandButton
import app.signsetu.ui.components.OfficerCard
import app.signsetu.ui.session.clockTime
import app.signsetu.ui.session.defaultTitle
import app.signsetu.ui.theme.Baloo
import app.signsetu.ui.theme.LocalInk
import app.signsetu.ui.theme.LocalStageColors
import app.signsetu.ui.theme.Space
import kotlinx.coroutines.launch
import app.signsetu.ui.theme.TypeSize

/** Once per process: coming back from a session the name is already in place. */
private var introPlayed = false

/** Home: the character greets on top; below, one quick choice of who is being helped and in which language. The
 * session itself opens on the stage, with the camera mirror. */
@Composable
fun StartScreen(
    repo: SessionRepository,
    content: ContentBundle,
    expired: Boolean,
    rooted: Boolean,
    cameraWanted: Boolean,
    onOpenSession: (String) -> Unit,
    onSettings: () -> Unit,
    onSecondScreen: (() -> Unit)? = null,
    onCallInterpreter: (() -> Unit)? = null,
    interpreterSummary: String = "",
    /** The station link's state (switched in Settings), for sending saved sessions there. */
    station: BrainClient.Station = BrainClient.Station(),
    savedActions: SavedActions = SavedActions({ null }, { _, _ -> null }),
    onTour: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val res = LocalResources.current
    val ink = LocalInk.current
    val motionOn = LocalMotion.current
    // The ink header needs light status-bar icons in both themes.
    val barView = LocalView.current
    DisposableEffect(barView) {
        val controller = (barView.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, barView) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { before?.let { controller.isAppearanceLightStatusBars = it } }
    }
    var refresh by remember { mutableIntStateOf(0) }
    val open by produceState<Session?>(null, refresh) { value = repo.openSession() }
    // Kept from the fast load so the greeting does not replay when the full content replaces it.
    val greeting = remember { content.gestures["namaste"] }
    var lang by rememberSaveable { mutableStateOf("hi") }
    // The officer does not know the language: the session opens on the language finder.
    var langUnknown by rememberSaveable { mutableStateOf(false) }

    // One session per Start: a second tap while the first is being created does nothing.
    var starting by remember { mutableStateOf(false) }
    val begin = begin@{ p: Profile ->
        if (starting) return@begin
        starting = true
        scope.launch {
            // An unfinished session joins the saved ones first; left open it would be hidden behind the new one.
            repo.openSession()?.let { repo.end(it.id, defaultTitle(res, it.startedAt)) }
            // Role, age, signing and gender are the officer's quick notes inside the session.
            onOpenSession(repo.start(p, lang, SessionRole.NOT_KNOWN))
        }
        Unit
    }
    // Asked here first, so the officer answers it; a camera view still without it asks again.
    val profile = if (langUnknown) Profile.OTHER_LANGUAGE else Profile.NOT_SURE
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { begin(profile) }
    val onStart = {
        if (cameraWanted && !hasCameraPermission(context)) askCamera.launch(Manifest.permission.CAMERA) else begin(profile)
    }

    val header = RoundedCornerShape(bottomStart = Space.xl, bottomEnd = Space.xl)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
        Surface(color = Color.Transparent, contentColor = ink.onBand, shape = header, shadowElevation = Space.xs, modifier = Modifier.fillMaxWidth()) {
            // On launch the name sits in the middle and settles into place while the character loads, then fades in.
            val intro = remember { Animatable(if (introPlayed || !motionOn) 1f else 0f) }
            LaunchedEffect(Unit) { introPlayed = true; intro.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
            var centre by remember { mutableStateOf<Offset?>(null) }
            var resting by remember { mutableStateOf<Offset?>(null) }
            val threeD = app.signsetu.ui.avatar.AvatarRenderer.style.value == app.signsetu.ui.avatar.AvatarStyle.AUTO &&
                !app.signsetu.ui.avatar.AvatarRenderer.vrmFailed.value
            // A kept picture of the 3D character stands in from the first frame; only without one does it fade in.
            val cached = remember { threeD && app.signsetu.ui.avatar.AvatarSnapshots.has(app.signsetu.ui.avatar.AvatarView.Body) }
            var avatarReady by remember { mutableStateOf(cached) }
            val avatarIn by animateFloatAsState(if (avatarReady) 1f else 0f, motion(tween(500)), label = "avatar")
            Box(Modifier.background(ink.brush).statusBarsPadding().height(Space.s230).fillMaxWidth().clip(RectangleShape).onGloballyPositioned { centre = it.boundsInRoot().center }) {
                // The drawn character paints on the first frame, so the band is never empty while the model loads.
                if (threeD && !cached && avatarIn < 0.999f) {
                    FlatAvatar(
                        gesture = greeting,
                        playKey = Unit,
                        idle = motionOn,
                        modifier = Modifier.align(Alignment.BottomCenter).requiredSize(Space.s243, Space.s277).offset(y = Space.s27)
                            .graphicsLayer { alpha = 1f - avatarIn },
                    )
                }
                // Shown head and shoulders only: the officer's screen, where the character just says hello.
                Avatar(
                    gesture = greeting,
                    playKey = Unit,
                    onReady = { avatarReady = true },
                    modifier = Modifier.align(Alignment.BottomCenter).requiredSize(Space.s243, Space.s277).offset(y = Space.s27)
                        .graphicsLayer { alpha = avatarIn; translationY = (1f - avatarIn) * Space.xl.toPx() },
                )
                Column {
                    Row(Modifier.fillMaxWidth().offset(y = (-Space.s10)).height(Space.s56).padding(start = Space.lg, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.app_name), fontFamily = Baloo, fontWeight = FontWeight.ExtraBold, fontSize = TypeSize.s22,
                                modifier = Modifier.semantics { heading() }
                                    .onGloballyPositioned { resting = it.boundsInRoot().center }
                                    .graphicsLayer {
                                        val from = centre; val to = resting
                                        val t = 1f - intro.value
                                        alpha = if (t > 0f && (from == null || to == null)) 0f else 1f
                                        if (from != null && to != null) { translationX = (from.x - to.x) * t; translationY = (from.y - to.y) * t }
                                        scaleX = 1f + 0.6f * t; scaleY = scaleX
                                    },
                            )
                        }
                        onSecondScreen?.let { IconButton(onClick = it) { Icon(Icons.Filled.Phone, contentDescription = stringResource(R.string.second_screen)) } }
                        IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title)) }
                    }
                }
            }
        }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.lg, bottom = Space.sm),
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    if (expired) Notice(stringResource(R.string.start_expired_title), stringResource(R.string.start_expired_body), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    if (content.damaged) {
                        Notice(stringResource(R.string.start_damaged_title), stringResource(R.string.start_damaged_body), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    } else if (content.rejected.isNotEmpty()) {
                        Notice(null, stringResource(R.string.start_media_rejected), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                    if (content.aslDisabled) Notice(null, stringResource(R.string.start_asl_off), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                    if (rooted) Notice(null, stringResource(R.string.start_rooted), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                    onCallInterpreter?.let { call ->
                        OfficerCard {
                            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = call), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                                Icon(Icons.Filled.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.officer_call), style = MaterialTheme.typography.titleMedium)
                                    Text(interpreterSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    onTour?.let { tour ->
                        OfficerCard {
                            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = tour), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                                Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.shell_take_tour), style = MaterialTheme.typography.titleMedium)
                                    Text(stringResource(R.string.shell_take_tour_summary), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    open?.let { session ->
                        ResumeCard(
                            session = session,
                            languageName = content.language(session.subjectLang)?.name ?: session.subjectLang,
                            onResume = { onOpenSession(session.id) },
                            // Nothing is lost: it joins the saved sessions under its start time.
                            onEnd = { scope.launch { repo.end(session.id, defaultTitle(res, session.startedAt)); refresh++ } },
                        )
                    }
                    OfficerCard {
                        LanguagePicker(
                            content, lang,
                            onPick = { lang = it; langUnknown = false },
                            label = stringResource(R.string.start_language),
                            unknown = langUnknown,
                            onUnknown = { langUnknown = true },
                        )
                        if (langUnknown) {
                            Text(stringResource(R.string.start_language_finder), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        } else content.language(lang)?.takeIf { content.subjectText("yes", lang) == null }?.let {
                            Notice(null, stringResource(R.string.start_pictures_only, it.name), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    // Below the start card: starting a session is the main job of this screen. A rooted phone lists no history.
                    if (!rooted) SavedSessions(repo, station, onOpen = { id ->
                        if (open != null) Toast.makeText(context, R.string.saved_finish_open_first, Toast.LENGTH_SHORT).show()
                        else scope.launch { repo.reopen(id); onOpenSession(id) }
                    }, actions = savedActions)
                }
                BrandButton(
                    onClick = onStart,
                    enabled = !expired && !content.damaged && !starting,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.md).height(Space.s56),
                ) {
                    Text(stringResource(R.string.start_button), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.padding(start = Space.sm))
                }
    }
}

@Composable
private fun Notice(title: String?, body: String, container: Color, content: Color) {
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = Space.md, vertical = Space.s10), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(Space.s20))
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                title?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ResumeCard(session: Session, languageName: String, onResume: () -> Unit, onEnd: () -> Unit) {
    OfficerCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniFace(Space.s40, LocalStageColors.current.skyTop)
            Column(Modifier.weight(1f).padding(start = Space.md)) {
                Text(stringResource(R.string.start_resume_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        R.string.start_resume_body,
                        stringResource(profileTitle(session.profile)),
                        languageName,
                        clockTime(session.startedAt),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End)) {
            TextButton(onClick = onEnd, modifier = Modifier.heightIn(min = Space.s48)) { Text(stringResource(R.string.start_end), color = MaterialTheme.colorScheme.error) }
            FilledTonalButton(onClick = onResume, shape = MaterialTheme.shapes.medium, modifier = Modifier.heightIn(min = Space.s48)) {
                Text(stringResource(R.string.start_resume))
            }
        }
    }
}

/** Shown for every accused person: the Juvenile Justice rules if they may be under 18, and the officer's mark
 * that they may be, which leaves out adult arrest rights. */
fun roleTitle(r: SessionRole) = when (r) {
    SessionRole.NOT_KNOWN -> R.string.role_not_known
    SessionRole.VICTIM -> R.string.role_victim
    SessionRole.ACCUSED -> R.string.role_accused
}

fun profileTitle(p: Profile) = when (p) {
    Profile.YOUNG_CHILD -> R.string.profile_child
    Profile.ISL_USER -> R.string.profile_isl
    Profile.OTHER_LANGUAGE -> R.string.profile_other
    Profile.NOT_SURE -> R.string.profile_unsure
}
