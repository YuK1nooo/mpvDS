package app.gyrolet.mpvrx.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.player.AudioFormatInfo
import app.gyrolet.mpvrx.ui.player.controls.components.tvFocusHighlight
import org.koin.compose.koinInject

@Composable
internal fun AudioFormatArtworkBadge(
  format: AudioFormatInfo?,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  onClickLabel: String? = null,
  isLoading: Boolean = false,
) {
  if (format == null) return
  val quality = stringResource(format.quality.labelRes)
  val label = format.codecLabel.ifBlank { quality }
  val details = format.details(quality)
  val colorize by koinInject<AppearancePreferences>().colorizeMediaFormatBadges.collectAsState()
  val actionModifier =
    if (onClick != null) {
      Modifier
        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .tvFocusHighlight(MaterialTheme.shapes.small, enabled = !isLoading)
        .clickable(enabled = !isLoading, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    } else {
      Modifier
    }
  Box(modifier.then(actionModifier), contentAlignment = Alignment.BottomEnd) {
    val colors = MaterialTheme.colorScheme
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      color = if (colorize) colors.onPrimaryContainer else colors.onSurface,
      modifier =
        Modifier.padding(12.dp)
          .alpha(if (isLoading) 0.35f else 1f)
          .background(
            if (colorize) colors.primaryContainer else colors.surfaceContainerHigh,
            MaterialTheme.shapes.small,
          )
          .padding(horizontal = 8.dp, vertical = 4.dp)
          .clearAndSetSemantics { contentDescription = details },
    )
  }
}
