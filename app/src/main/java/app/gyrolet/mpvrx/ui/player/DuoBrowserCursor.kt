// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalDensity
import app.gyrolet.mpvrx.ui.browser.LocalNavigationBarHeight
import app.gyrolet.mpvrx.ui.browser.videolist.VideoListScreen
import app.gyrolet.mpvrx.ui.browser.filesystem.FileSystemDirectoryScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.browser.MainScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.LocalNavigationPageActive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val DuoFocusColor = Color(0xFFD0BCFF)

internal val LocalDuoFocusScope = androidx.compose.runtime.compositionLocalOf<Any?> { null }
internal val LocalDuoItemKey = androidx.compose.runtime.compositionLocalOf<Any?> { null }

internal class DuoItem(
  val shelf: Boolean, val route: Any?, val scope: Any, val key: Any?,
  val cursor: DuoBrowserCursor, val activate: () -> Unit,
) {
  var preview: DuoPreviewItem? = null
  var coordinates: LayoutCoordinates? = null
    private set
  var visibleBounds by mutableStateOf(Rect.Zero)
    private set

  fun positioned(node: LayoutCoordinates) {
    coordinates = node
    // Coordinates are reused during lazy scrolling. Publish the actual rectangle for redraw.
    visibleBounds = node.boundsInRoot()
  }

  fun onLayout(node: LayoutCoordinates) {
    positioned(node)
    if (cursor.selected == null) cursor.restorePositioned(this)
    if (cursor.selected === this) {
      if (bounds() != null) cursor.record(this) else cursor.clear(forget = true)
    }
  }

  fun bounds(): DuoBounds? {
    val node = coordinates?.takeIf { it.isAttached } ?: return null
    val visible = node.boundsInRoot()
    if (visible.width < 1f || visible.height < 1f) return null
    val origin = node.positionInRoot()
    return DuoBounds(origin.x, origin.y, node.size.width.toFloat(), node.size.height.toFloat())
  }
}

internal class DuoRefreshTarget(
  val isEnabled: () -> Boolean,
  val isRefreshing: () -> Boolean,
  val trigger: () -> Unit,
) {
  var pullFraction by mutableFloatStateOf(0f)
}

/** Content owns its cursor independently of window focus and Material press animations. */
internal class DuoBrowserCursor {
  val items = androidx.compose.runtime.mutableStateListOf<DuoItem>()
  private val memory = LinkedHashMap<Any, DuoFocusAnchor>()
  var suspended by mutableStateOf(false)
  var preferAutoFocus: Boolean = true
  private var lastScope: Any? = null
  var activePagerScrolls by mutableIntStateOf(0)
  val isPagerScrolling: Boolean get() = activePagerScrolls > 0

  fun record(item: DuoItem) {
    val bounds = item.bounds() ?: return
    lastScope = item.scope
    memory.remove(item.scope)
    memory[item.scope] = DuoFocusAnchor(item.key, bounds)
    if (memory.size > 64) memory.remove(memory.keys.first())
  }

  private var restoring: Any? = null

  fun restorePositioned(item: DuoItem) {
    if (suspended || isPagerScrolling || restoring != item.scope || selected != null) return
    val anchor = memory[item.scope] ?: return
    val bounds = item.bounds() ?: return
    if (resolveRememberedDuoItem(listOf(DuoItemSnapshot(item.key, bounds)), anchor) == 0) select(item)
  }

  suspend fun restore(scope: Any) {
    restoring = scope
    try {
      restoreVisible(scope)
    } finally {
      restoring = null
    }
  }

  private suspend fun restoreVisible(scope: Any) {
    lastScope = scope
    if (shouldAutoFocusFirstItem(hasMemoryAnchor = memory[scope] != null, preferAutoFocus = preferAutoFocus)) {
      repeat(17) { attempt ->
        if (attempt > 0) androidx.compose.runtime.withFrameNanos { }
        if (suspended || isPagerScrolling || selected != null) return
        val visible = items.filter { it.scope == scope && it.bounds() != null }
        if (visible.isEmpty()) return@repeat
        val index = nextDuoItem(visible.map { requireNotNull(it.bounds()) }, -1, DuoKey.DOWN)
        if (index in visible.indices) {
          select(visible[index])
          return
        }
      }
      return
    }
    val anchor = memory[scope] ?: return
    repeat(17) { attempt ->
      if (attempt > 0) androidx.compose.runtime.withFrameNanos { }
      if (suspended || isPagerScrolling || selected != null || memory[scope] !== anchor) return
      val visible = items.filter { it.scope == scope && it.bounds() != null }
      val snapshots = visible.map { DuoItemSnapshot(it.key, requireNotNull(it.bounds())) }
      val match = resolveRememberedDuoItem(snapshots, anchor)
      if (match >= 0) {
        select(visible[match])
        return
      }
    }
    memory.remove(scope)
  }
  val refreshTargets = mutableListOf<DuoRefreshTarget>()
  var selected by mutableStateOf<DuoItem?>(null)
    private set
  private var scroll: Job? = null
  var navigating by mutableStateOf(false)
    private set

  fun releaseRightStickPull() {
    for (target in refreshTargets) {
      if (target.pullFraction != 0f) target.pullFraction = 0f
    }
  }

  fun clear(forget: Boolean = false, clearStage: Boolean = false) {
    if (forget) (selected?.scope ?: items.firstOrNull()?.scope ?: lastScope)?.let(memory::remove)
    else selected?.let(::record)
    scroll?.cancel()
    stickScroll?.cancel()
    releaseRightStickPull()
    navigating = false
    selected = null
    if (clearStage) DuoUpperStageBridge.clearFocus()
  }

  // Keep registration order independent of layout order, including recycled lazy items.
  val panes = mutableSetOf<DuoPane>()

  private var stickScroll: Job? = null

  fun scrollVertical(deltaPx: Float): Boolean {
    if (deltaPx == 0f) return false
    val pane = paneFor(selected, horizontal = false)
      ?: panes.firstOrNull { !it.horizontal && it.bounds() != null }
      ?: return false
    if (deltaPx < 0f && !pane.state.canScrollBackward) {
      val refresh = refreshTargets.lastOrNull { it.isEnabled() } ?: return false
      if (refresh.isRefreshing()) return false
      val next = (refresh.pullFraction + (-deltaPx / 260f)).coerceIn(0f, 1.15f)
      if (next >= 1.0f) {
        refresh.pullFraction = 0f
        refresh.trigger()
      } else {
        refresh.pullFraction = next
      }
      return true
    }
    if (deltaPx > 0f) releaseRightStickPull()
    val canMove = if (deltaPx > 0f) pane.state.canScrollForward else pane.state.canScrollBackward
    if (!canMove) return false
    navigating = true
    if (stickScroll?.isActive == true) return true
    stickScroll = pane.scope.launch {
      val previous = selected
      val moved = pane.state.scrollBy(deltaPx)
      if (previous != null && previous.bounds() == null && (selected == null || selected === previous)) {
        memory.remove(previous.scope)
        clear(forget = true)
      }
      if (moved != 0f) {
        selected?.coordinates?.takeIf { it.isAttached }?.let { selected?.onLayout(it) }
      }
    }
    return true
  }

  private fun paneFor(item: DuoItem?, horizontal: Boolean): DuoPane? {
    val rect = item?.coordinates?.takeIf { it.isAttached }?.boundsInRoot()
    return panes.firstOrNull { pane ->
      val area = pane.bounds()
      pane.horizontal == horizontal && area != null && (rect == null || area.overlaps(rect))
    }
  }

  private fun select(item: DuoItem?) {
    // A reused lazy row can move between its last layout callback and the next key event.
    item?.coordinates?.takeIf { it.isAttached }?.let(item::positioned)
    selected = item
    DuoUpperStageBridge.publishFocus(item?.scope, item?.preview)
    if (item != null) record(item)
  }

  private fun target(key: DuoKey): DuoItem? {
    val visible = items.mapNotNull { item -> item.bounds()?.let { item to it } }
    val index = nextDuoItem(visible.map { it.second }, visible.indexOfFirst { it.first === selected }, key)
    return visible.getOrNull(index)?.first
  }

  fun handle(key: DuoKey): Boolean {
    if (key == DuoKey.OK || key.directional) preferAutoFocus = true
    if (items.isEmpty()) return false
    if (key == DuoKey.OK) {
      val item = selected ?: return true
      if (item.bounds() != null) item.activate() else clear()
      return true
    }
    if (!key.directional) return false
    releaseRightStickPull()
    navigating = true
    if (scroll?.isActive == true) return true
    val horizontal = key == DuoKey.LEFT || key == DuoKey.RIGHT
    val forward = key == DuoKey.DOWN || key == DuoKey.RIGHT
    val next = target(key)
    val atEdge = next === selected
    select(next)
    val pane = paneFor(next, horizontal) ?: return true
    if (horizontal && next?.shelf != true) return true
    val area = pane.bounds() ?: return true
    val bounds = next?.bounds()
    val start = if (bounds == null) 0f else if (horizontal) bounds.x - area.left else bounds.y - area.top
    val extent = if (bounds == null) 0f else if (horizontal) bounds.width else bounds.height
    val viewport = if (horizontal) area.width else area.height - pane.bottomInset
    val delta = duoScrollDistance(start, start + extent, viewport, forward, atEdge,
      pane.state.canScrollForward, pane.state.canScrollBackward)
    if (delta == 0f) return true
    scroll = pane.scope.launch {
      // ScrollableState consumes only the available pixels, bypassing pull-to-refresh and pagers.
      if (pane.state.scrollBy(delta) == 0f) return@launch
      androidx.compose.runtime.withFrameNanos { }
      if (atEdge && selected === next) {
        val adjacent = target(key)
        if (adjacent != null && adjacent !== next) {
          select(adjacent)
          val rect = adjacent.bounds() ?: return@launch
          val offset = if (horizontal) rect.x - area.left else rect.y - area.top
          val end = offset + if (horizontal) rect.width else rect.height
          val reveal = duoScrollDistance(offset, end, viewport, forward, false,
            pane.state.canScrollForward, pane.state.canScrollBackward)
          if (reveal != 0f) pane.state.scrollBy(reveal)
        }
      }
    }
    return true
  }
}

internal class DuoPane(
  val state: ScrollableState,
  val horizontal: Boolean,
  val scope: CoroutineScope,
) {
  var coordinates: LayoutCoordinates? = null
  var bottomInset = 0f
  fun bounds() = coordinates?.takeIf { it.isAttached }?.boundsInRoot()
}

@Composable
private fun activeCursor(): DuoBrowserCursor? {
  val input = LocalDuoInput.current ?: return null
  if (!LocalNavigationPageActive.current || LocalInAppMusicSheet.current?.isEngaged == true) return null
  val route = LocalBackStack.current.lastOrNull() ?: return null
  return if (LocalDuoEntryActive.current && route.supportsDuoBrowser()) input.cursor else null
}

@Composable
internal fun Modifier.duoScroll(state: ScrollableState, horizontal: Boolean = false): Modifier {
  val cursor = activeCursor() ?: return this
  val scope = rememberCoroutineScope()
  val pane = remember(state, horizontal) { DuoPane(state, horizontal, scope) }
  val clearance = LocalNavigationBarHeight.current
  pane.bottomInset = with(LocalDensity.current) { clearance.toPx() }
  DisposableEffect(cursor, pane) {
    cursor.panes.add(pane)
    onDispose { cursor.panes.remove(pane) }
  }
  return onGloballyPositioned { pane.coordinates = it }
}


@Composable
internal fun Modifier.duoItem(
  onClick: () -> Unit,
  shelf: Boolean = false,
  key: Any? = null,
  preview: DuoPreviewItem? = null,
): Modifier {
  val cursor = activeCursor() ?: return this
  val route = LocalBackStack.current.lastOrNull()
  val stageActive = app.gyrolet.mpvrx.ui.utils.LocalDuoStagePageActive.current
  val click by rememberUpdatedState(onClick)
  val scope = route to LocalDuoFocusScope.current
  val identity = key ?: LocalDuoItemKey.current
  val item = remember(cursor, shelf, scope, identity) { DuoItem(shelf, route, scope, identity, cursor) { click() } }
  androidx.compose.runtime.SideEffect {
    item.preview = preview
    if (stageActive && !cursor.isPagerScrolling && cursor.selected === item) {
      DuoUpperStageBridge.publishFocus(item.scope, preview)
    }
  }
  DisposableEffect(cursor, item) {
    cursor.items.add(item)
    onDispose {
      cursor.items.remove(item)
      if (cursor.selected === item) cursor.clear()
    }
  }
  return onGloballyPositioned(item::onLayout)
}

/** One non-interactive layer shared by both display slices, above card clips and artwork. */
@Composable
internal fun DuoCursorOverlay(span: DuoBrowserSpan, modifier: Modifier) {
  val cursor = LocalDuoInput.current?.cursor ?: return
  val topRoute = LocalBackStack.current.lastOrNull()
  val item = cursor.selected
  val restoreScope = cursor.items.firstOrNull { it.route == topRoute }?.scope
  val blocked =
    cursor.suspended ||
      cursor.isPagerScrolling ||
      LocalInAppMusicSheet.current?.isEngaged == true
  LaunchedEffect(restoreScope, blocked, item) {
    if (!blocked && item == null && restoreScope != null) cursor.restore(restoreScope)
  }
  val rect = item?.visibleBounds ?: Rect.Zero
  var origin by remember { mutableStateOf(Offset.Zero) }
  androidx.compose.runtime.SideEffect {
    if (item != null && item.route != topRoute) {
      cursor.clear()
      span.invalidateCursor()
    }
  }
  LaunchedEffect(span, topRoute) {
    if (cursor.selected != null && cursor.selected?.route != topRoute) {
      cursor.clear()
      span.invalidateCursor()
    }
  }
  LaunchedEffect(span, item, rect, origin) { span.invalidateCursor() }
  if (item == null || item.route != topRoute) return
  Canvas(modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
    val stroke = 3.dp.toPx()
    if (rect.width <= stroke || rect.height <= stroke) return@Canvas
    val start = rect.topLeft - origin + Offset(stroke / 2, stroke / 2)
    val extent = Size(rect.width - stroke, rect.height - stroke)
    val radius = CornerRadius(minOf(12.dp.toPx(), extent.minDimension / 2))
    drawRoundRect(DuoFocusColor.copy(alpha = .10f), start, extent, radius)
    drawRoundRect(DuoFocusColor, start, extent, radius, style = Stroke(stroke))
  }
}
