package app.signsetu.ui.session

import androidx.compose.material3.TextButton
import app.signsetu.ui.components.GuardedAlertDialog
import app.signsetu.camera.SkeletonOverlay
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.stateDescription
import app.signsetu.camera.CameraView
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.saveable.rememberSaveable
import app.signsetu.ui.help.HelpScreen
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import app.signsetu.R
import app.signsetu.data.content.SignLanguage
import app.signsetu.ui.components.FilterObscuredTouches
import app.signsetu.ui.theme.Space
import app.signsetu.ui.theme.Radius

/** A menu row that toggles: TalkBack hears its state, as a Checkbox or Switch with its own handler would give. */
private fun Modifier.toggleState(on: Boolean, kind: Role) = semantics {
    role = kind
    toggleableState = ToggleableState(on)
}

/** The overflow menu: how the stage shows, the cloud report and the help screen. Finishing sits on the header. Who the person is: tap the header. */
@Composable
internal fun OfficerMenu(
    ui: SessionUi,
    vm: SessionViewModel,
    canChangeSignLanguage: Boolean,
) {
    var menu by remember { mutableStateOf(false) }
    var askSwitch by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    var languages by rememberSaveable { mutableStateOf(false) }
    val signLanguage = ui.signLanguage
    val langs = SignLanguage.entries.filter { it == SignLanguage.ISL || !vm.content.aslDisabled }
    val next = langs[(langs.indexOf(signLanguage) + 1) % langs.size]
    if (askSwitch) {
        GuardedAlertDialog(
            onDismissRequest = { askSwitch = false },
            title = { Text(stringResource(R.string.switch_sign_title, next.name)) },
            text = { Text(stringResource(R.string.switch_sign_body, next.name)) },
            confirmButton = { TextButton(onClick = { askSwitch = false; vm.setSignLanguage(next) }) { Text(stringResource(R.string.switch_sign_confirm)) } },
            dismissButton = { TextButton(onClick = { askSwitch = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (languages) {
        Dialog(onDismissRequest = { languages = false }) {
            Surface(shape = RoundedCornerShape(Radius.r20)) {
                Column(
                    Modifier.padding(Space.md).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Space.xxs),
                ) {
                    Text(stringResource(R.string.start_language), style = MaterialTheme.typography.titleMedium)
                    vm.content.languages.forEach { language ->
                        TextButton(onClick = { languages = false; vm.chooseLanguage(language.code) }, modifier = Modifier.fillMaxWidth()) {
                            Text("${language.name}  ·  ${language.english}")
                        }
                    }
                }
            }
        }
    }
    if (help) {
        Dialog(
            onDismissRequest = { help = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(Modifier.fillMaxSize()) { HelpScreen(onBack = { help = false }, startTopic = "call") }
        }
    }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.officer_more)) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            FilterObscuredTouches()
            // Fixed while something is on a second screen, like the profile and language.
            DropdownMenuItem(
                text = { Text(stringResource(R.string.officer_sign_language)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_hand), contentDescription = null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(signLanguage.name)
                        if (signLanguage == SignLanguage.ASL) {
                            Surface(
                                shape = RoundedCornerShape(Radius.r4),
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ) {
                                Text(
                                    stringResource(R.string.asl_experimental_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.hair),
                                )
                            }
                        }
                    }
                },
                enabled = canChangeSignLanguage,
                // The character signs in the new language from here on, so a stray tap must not switch it.
                onClick = { menu = false; askSwitch = true },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.officer_rotate)) },
                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                trailingIcon = { Checkbox(checked = ui.rotated, onCheckedChange = null) },
                onClick = { vm.toggleRotation() },
                modifier = Modifier.toggleState(ui.rotated, Role.Checkbox),
            )
            CameraViewMenuItem()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.start_language)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_translate), contentDescription = null) },
                trailingIcon = { Text(vm.content.language(ui.session.subjectLang)?.name.orEmpty()) },
                onClick = { menu = false; languages = true },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.show_pace, paceLabel(StagePace.speed.floatValue))) },
                leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                onClick = { StagePace.speed.floatValue = nextPace(StagePace.speed.floatValue) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.stage_help)) },
                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                onClick = { menu = false; help = true },
            )
        }
    }
}

/** The camera window's three states in a row; a tap steps right and wraps, a sideways swipe moves one step.
 * It leaves the menu open, so the officer sees the call change behind it. */
@Composable
private fun CameraViewMenuItem() {
    var view by SkeletonOverlay.view
    val names = listOf(R.string.camera_view_hidden, R.string.camera_view_selfie, R.string.camera_view_skeleton).map { stringResource(it) }
    val colors = MaterialTheme.colorScheme
    val swipe = with(LocalDensity.current) { Space.xl.toPx() }
    DropdownMenuItem(
        // The states sit under the label: beside it, the label broke mid-word on a phone-width menu.
        leadingIcon = { Icon(painterResource(R.drawable.ic_videocam), contentDescription = null) },
        text = {
            Column(Modifier.padding(vertical = Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(stringResource(R.string.officer_camera_view))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    CameraView.entries.forEach { v ->
                        val on = v == view
                        Surface(
                            shape = RoundedCornerShape(Radius.r8),
                            color = if (on) colors.primary else colors.surfaceVariant,
                            contentColor = if (on) colors.onPrimary else colors.onSurfaceVariant,
                        ) {
                            Text(names[v.ordinal], style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.padding(horizontal = Space.sm, vertical = Space.xs))
                        }
                    }
                }
            }
        },
        onClick = { view = view.next() },
        modifier = Modifier
            .testTag("menu.camera_view")
            .pointerInput(Unit) {
                var drag = 0f
                detectHorizontalDragGestures(onDragEnd = { drag = 0f }, onDragCancel = { drag = 0f }) { change, dx ->
                    change.consume()
                    drag += dx
                    if (abs(drag) >= swipe) {
                        view = view.step(if (drag > 0) 1 else -1)
                        drag = 0f
                    }
                }
            }
            .semantics { stateDescription = names[view.ordinal] },
    )
}
