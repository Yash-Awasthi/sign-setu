package app.signsetu.ui.start

import androidx.compose.ui.graphics.vector.rememberVectorPainter
import app.signsetu.ui.components.TonalIcon
import app.signsetu.ui.components.OfficerCard
import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.signsetu.R
import app.signsetu.data.content.Gesture
import app.signsetu.data.settings.OfficerLocale
import app.signsetu.ui.avatar.Avatar
import app.signsetu.ui.components.BrandButton
import app.signsetu.ui.session.Backdrop
import app.signsetu.ui.settings.languageName
import app.signsetu.ui.theme.Radius
import app.signsetu.ui.theme.Space

/** Shown once, before the first unlock: the app's language, what it is and is not, and how records are kept, on one
 * page with one button. */
@Composable
fun FirstRunScreen(gestures: Map<String, Gesture>, onDone: () -> Unit, onTour: (() -> Unit)? = null) {
    val context = LocalContext.current
    Scaffold(
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Space.lg, vertical = Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                onTour?.let { TextButton(onClick = it) { Text(stringResource(R.string.shell_take_tour)) } }
                BrandButton(onClick = onDone, modifier = Modifier.weight(1f).padding(start = Space.sm).height(Space.s48)) {
                    Text(stringResource(R.string.intro_done))
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Spacer(Modifier.size(Space.sm))
            // Capped so the words, not the character, lead on the officer's screen.
            val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
            Box(Modifier.fillMaxWidth().height(minOf(windowHeight * 0.26f, Space.s240)).clip(MaterialTheme.shapes.large)) {
                Backdrop(Modifier.fillMaxSize())
                Avatar(
                    gesture = gestures["namaste"],
                    playKey = Unit,
                    modifier = Modifier.fillMaxHeight(0.94f).aspectRatio(1f).align(Alignment.BottomCenter),
                )
            }
            // The officer picks the language of the app before reading anything else.
            val current = OfficerLocale.get(context)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                OfficerLocale.CHOICES.forEach { tag ->
                    FilterChip(
                        selected = current == tag,
                        onClick = { OfficerLocale.set(context, tag); (context as? Activity)?.recreate() },
                        label = { Text(stringResource(languageName(tag)), style = MaterialTheme.typography.labelLarge) },
                        shape = Radius.pill,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            OfficerCard {
                Point(Icons.Filled.Info, stringResource(R.string.intro_aid_title), stringResource(R.string.intro_aid_body))
                Point(Icons.Filled.Lock, stringResource(R.string.intro_private_title))
                Point(Icons.Filled.Delete, stringResource(R.string.intro_delete_title))
            }
        }
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, body: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = if (body == null) Alignment.CenterVertically else Alignment.Top) {
        TonalIcon(rememberVectorPainter(icon))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            body?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
