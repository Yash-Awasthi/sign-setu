package app.signsetu.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import app.signsetu.ui.theme.Radius
import app.signsetu.ui.theme.Space

/** A decorative icon on a tinted disc; the text beside it carries the meaning. */
@Composable
fun TonalIcon(icon: Painter, modifier: Modifier = Modifier, size: Dp = Space.s40) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer, modifier = modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, modifier = Modifier.size(size / 2)) }
    }
}

/** Two or three pages of one screen as a single pill, the open one filled. */
@Composable
fun SegmentedTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = Radius.pill, color = colors.surfaceContainer, border = BorderStroke(Space.hair, colors.outlineVariant), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(Space.xs).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                Surface(
                    shape = Radius.pill,
                    color = if (on) colors.primary else Color.Transparent,
                    contentColor = if (on) colors.onPrimary else colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f).heightIn(min = Space.s48).clip(Radius.pill).selectable(on, role = Role.Tab) { onSelect(i) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = Space.sm))
                    }
                }
            }
        }
    }
}

/** A secondary way in from a home screen: icon over a short label. */
@Composable
fun ActionTile(icon: Painter, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, summary: String? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainerLowest,
        border = BorderStroke(Space.hair, colors.outlineVariant),
        modifier = modifier.heightIn(min = Space.s112),
    ) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            TonalIcon(icon)
            Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            summary?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
