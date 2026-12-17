// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import app.gyrolet.mpvrx.R as DuoR

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import app.gyrolet.mpvrx.ui.browser.NavigationBarState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gyrolet.mpvrx.ui.browser.MainScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.LocalDuoStagePageActive

@Composable
internal fun Modifier.skipDuoFocus(enabled: Boolean = true): Modifier =
  if (enabled && LocalDuoInput.current != null) {
    focusProperties { onEnter = { cancelFocusChange() } }.focusGroup()
  } else this

// Also block the tooltip anchor, which Material can expose as a separate focus target.
@Composable
internal fun Modifier.duoTouchOnly(): Modifier =
  if (LocalDuoInput.current == null) this
  else skipDuoFocus().focusProperties { canFocus = false }

internal val LocalDuoEntryActive = androidx.compose.runtime.staticCompositionLocalOf { true }

private val excludedRoutes = setOf(
  "ConfigEditorScreen", "LuaScriptEditorScreen", "ControlLayoutEditorScreen", "CustomThemeEditorScreen",
  "WallpaperEditorScreen", "ImageViewerScreen", "SnapshotDetailScreen", "SecureFolderGateScreen", "SettingsSearchScreen",
)

internal fun Any.supportsDuoBrowser() = javaClass.simpleName !in excludedRoutes

@Composable
internal fun <T> DuoSegmentedTabs(entries: List<T>, selected: T, select: (T) -> Unit) {
  val input = LocalDuoInput.current ?: return
  if (LocalBackStack.current.lastOrNull() == MainScreen) return
  fun step(key: DuoKey) {
    val index = entries.indexOf(selected)
    val target = segmentTarget(key, index, entries.size)
    if (target != index) {
      input.cursor.preferAutoFocus = true
      input.cursor.clear()
      select(entries[target])
    }
  }
  DuoShortcut(DuoKey.PREV) { step(DuoKey.PREV) }
  DuoShortcut(DuoKey.NEXT) { step(DuoKey.NEXT) }
}

// Register only the visible page. Preloaded pages must never handle another tab's shortcuts.
@Composable
internal fun DuoShortcut(key: DuoKey, action: (() -> Unit)?) {
  val input = LocalDuoInput.current ?: return
  val stack = LocalBackStack.current
  val route = stack.lastOrNull() ?: return
  if (action == null || !route.supportsDuoBrowser() || !LocalDuoEntryActive.current ||
    !LocalDuoStagePageActive.current ||
    LocalInAppMusicSheet.current?.isEngaged == true
  ) return
  val current by rememberUpdatedState(action)
  DisposableEffect(input, key, route) {
    val handler: () -> Unit = { if (stack.lastOrNull() == route) current() }
    input.shortcuts[key] = handler
    onDispose {
      if (input.shortcuts[key] === handler) input.shortcuts.remove(key)
    }
  }
}

// The navigator, mini player and its transition surface share the space above the hint bar.
@Composable
internal fun DuoBrowserLayout(main: Boolean, content: @Composable (Modifier) -> Unit) {
  val input = LocalDuoInput.current
  if (input == null) {
    content(Modifier.fillMaxSize())
    return
  }
  val route = LocalBackStack.current.lastOrNull()
  val browser = route != null && route.supportsDuoBrowser() &&
    (main || route is app.gyrolet.mpvrx.ui.utils.BottomOverlayAwareScreen ||
      route.javaClass.simpleName in setOf("RecentlyPlayedScreen", "VideoListScreen", "FileSystemDirectoryScreen",
        "FileSystemBrowserRootScreen", "AudiobookLibraryScreen", "NetworkBrowserScreen", "MediaLibraryScreen"))
  val music = LocalInAppMusicSheet.current?.isEngaged == true
  androidx.compose.runtime.SideEffect { input.contentOnly = browser && !music }
  val showHints = browser && (!main || NavigationBarState.isNavBarVisible) &&
    WindowInsets.ime.getBottom(LocalDensity.current) == 0
  Column(Modifier.fillMaxSize().pointerInput(input) {
    awaitPointerEventScope {
      while (true) {
        if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) {
          input.cursor.preferAutoFocus = false
          input.cursor.clear(forget = true)
        }
      }
    }
  }) {
    content(Modifier.fillMaxWidth().weight(1f))
    if (showHints) DuoHints(input, Modifier)
  }
}

@Composable
private fun DuoHints(input: DuoPresentation, modifier: Modifier) {
  val duoRes = androidx.compose.ui.platform.LocalResources.current
  val page = LocalBackStack.current.lastOrNull()
  val switch = when {
    page == MainScreen -> "   " + duoRes.getString(DuoR.string.duo_pages)
    DuoKey.PREV in input.shortcuts -> "   " + duoRes.getString(DuoR.string.duo_switch)
    else -> ""
  }
  val extra = buildList {
    if (DuoKey.TAB_LEFT in input.shortcuts) add(duoRes.getString(DuoR.string.duo_categories))
    if (DuoKey.SUB in input.shortcuts) add(duoRes.getString(DuoR.string.duo_search))
    if (DuoKey.AUDIO in input.shortcuts) add(duoRes.getString(DuoR.string.duo_sort))
    if (DuoKey.SELECT in input.shortcuts) add(when (page?.javaClass?.simpleName) {
      "SnapshotScreen" -> duoRes.getString(DuoR.string.duo_folder_new)
      "PlaylistScreen" -> duoRes.getString(DuoR.string.duo_playlist_new)
      "PlaylistDetailScreen", "NetworkStreamingScreen" -> duoRes.getString(DuoR.string.duo_add)
      else -> duoRes.getString(DuoR.string.duo_source)
    })
    if (DuoKey.MENU in input.shortcuts) add(duoRes.getString(DuoR.string.duo_start))
  }
  val sheet = LocalInAppMusicSheet.current
  val compactDuo = LocalDuoBrowserSpan.current?.inDuoPreviewMode == true
  val hidden = androidx.compose.runtime.remember(sheet) {
    androidx.compose.runtime.derivedStateOf { (sheet?.expansion ?: 0f) >= 0.99f }
  }
  Surface(modifier.fillMaxWidth().height(if (compactDuo) 38.dp else 42.dp)
    .then(if (hidden.value) Modifier.clearAndSetSemantics {} else Modifier)
    .graphicsLayer {
      val reveal = (1f - (sheet?.expansion ?: 0f)).coerceIn(0f, 1f)
      alpha = ((reveal - 0.15f) / 0.85f).coerceIn(0f, 1f)
      translationY = (1f - reveal) * 12.dp.toPx()
    }) {
    DuoControlHintBar(
      line1 = duoRes.getString(DuoR.string.duo_move) + switch,
      line2 = if (extra.isNotEmpty()) extra.joinToString("   ") else null,
    )
  }
}

@Composable
internal fun DuoControlHintBar(
  line1: String,
  line2: String? = null,
  highlight: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val compactDuo = LocalDuoBrowserSpan.current?.inDuoPreviewMode == true
  val color =
    if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
  val weight = if (highlight) FontWeight.Medium else FontWeight.Normal
  Column(
    modifier = modifier.fillMaxWidth()
      .height(if (compactDuo) 36.dp else 38.dp)
      .padding(vertical = if (compactDuo) 2.dp else 0.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      text = line1,
      color = color,
      fontSize = 11.sp,
      lineHeight = 16.sp,
      fontWeight = weight,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
    if (!line2.isNullOrBlank()) {
      Text(
        text = line2,
        color = color,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = weight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
internal fun Modifier.duoFocusLayer(active: Boolean): Modifier {
  if (LocalDuoInput.current == null) return this
  return focusProperties {
    if (active) onExit = { cancelFocusChange() }
    else {
      canFocus = false
      onEnter = { cancelFocusChange() }
    }
  }.focusGroup()
}
