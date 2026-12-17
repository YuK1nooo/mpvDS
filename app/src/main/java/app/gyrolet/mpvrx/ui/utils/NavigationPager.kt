/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.utils

import app.gyrolet.mpvrx.ui.player.DuoKey
import app.gyrolet.mpvrx.ui.player.DuoShortcut
import app.gyrolet.mpvrx.ui.player.adjacentPage
import app.gyrolet.mpvrx.ui.player.resolveDuoStagePageActive

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import app.gyrolet.mpvrx.ui.player.LocalDuoInput
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import app.gyrolet.mpvrx.preferences.GesturePreferences
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.player.BackAnimationStyle
import app.gyrolet.mpvrx.ui.player.LocalInAppMusicSheet
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.tv.isTelevision
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs

/** Page interaction is separate from the host lifecycle: swiping must not resume/rescan a library. */
internal val LocalNavigationPageActive = compositionLocalOf { true }

/**
 * Upper preview stage activity: flips to the target page as soon as a pager scroll starts so the
 * top screen follows the tab immediately, while [LocalNavigationPageActive] keeps waiting for the
 * settled page before resuming data observers.
 */
internal val LocalDuoStagePageActive = compositionLocalOf { true }

// A full-page horizontal gesture has one owner. Nested category tabs remain tappable.
private val LocalNavigationPagerPresent = staticCompositionLocalOf { false }
private val PassThroughPageScrollConnection = object : NestedScrollConnection {}

@Composable
internal fun NavigationBackHandler(
  enabled: Boolean = true,
  onBack: () -> Unit,
) {
  // The live music sheet shares this window. Covered browser pages must not consume its Back
  // gesture or change tabs, even if a lazy page registered its callback after the player.
  val musicSheet = LocalInAppMusicSheet.current
  BackHandler(
    enabled = enabled && LocalNavigationPageActive.current && musicSheet?.isVisible != true,
    onBack = {
      // Also cover a Back event arriving before the disabled state reaches the dispatcher.
      if (musicSheet?.isVisible == true) musicSheet.collapse() else onBack()
    },
  )
}

/**
 * [NavigationBackHandler] that also reports a back gesture's progress, for Back that changes the
 * page in place. [onCancel] runs when the gesture is abandoned or the music sheet takes it.
 */
@Composable
internal fun NavigationPredictiveBackHandler(
  enabled: Boolean = true,
  onProgress: suspend (BackEventCompat) -> Unit,
  onCancel: () -> Unit,
  onBack: () -> Unit,
) {
  val musicSheet = LocalInAppMusicSheet.current
  val currentOnProgress by rememberUpdatedState(onProgress)
  val currentOnCancel by rememberUpdatedState(onCancel)
  val currentOnBack by rememberUpdatedState(onBack)
  PredictiveBackHandler(
    enabled = enabled && LocalNavigationPageActive.current && musicSheet?.isVisible != true,
  ) { events ->
    try {
      events.collect { event -> currentOnProgress(event) }
    } catch (cancelled: CancellationException) {
      currentOnCancel()
      throw cancelled
    }
    if (musicSheet?.isVisible == true) {
      currentOnCancel()
      musicSheet.collapse()
    } else {
      currentOnBack()
    }
  }
}

/**
 * Keeps the pages of a main-navigation pager composed once they have been composed, so returning
 * to a tab reuses it instead of rebuilding its library screen. Pages are identified by the pager's
 * page key, or by their index when it has none.
 */
@Stable
internal class NavigationPageRetention {
  private val retainedPages = mutableStateSetOf<Any>()

  /** Whether the page is composed and kept composed. Snapshot-observable. */
  fun isRetained(pageKey: Any): Boolean = pageKey in retainedPages

  fun retain(pageKey: Any) {
    retainedPages += pageKey
  }

  fun release(pageKey: Any) {
    retainedPages -= pageKey
  }
}

/**
 * Native finger-following page scrolling. Visual treatment is applied in a graphics layer so
 * swipes do not trigger relayout/recomposition of expensive media-library screens.
 *
 * On TV pages change only through tabs or the side rail: there is nothing to swipe with, and
 * pages composed beside the visible one would only be offscreen focus targets.
 * [activePageFocusRequester] follows the settled page so a host can send D-pad focus into it.
 * [retention] keeps every composed page alive outside the viewport window; it is ignored for
 * nested pagers and on TV.
 */
@Composable
internal fun NavigationPager(
  state: PagerState,
  modifier: Modifier = Modifier,
  beyondViewportPageCount: Int = 1,
  userScrollEnabled: Boolean = true,
  key: ((Int) -> Any)? = null,
  allowNestedSwipes: Boolean = false,
  isMainNavigation: Boolean = false,
  activePageFocusRequester: FocusRequester? = null,
  retention: NavigationPageRetention? = null,
  pendingPage: Int? = null,
  /**
   * When set, only this page may be composed by the pager's idle warmup window; other offscreen
   * page slots stay empty so expanding in both directions never builds two libraries at once.
   * Cold-start all-tab warmup leaves this null.
   */
  warmupTargetPage: Int? = null,
  content: @Composable PagerScope.(Int) -> Unit,
) {
  val gesturePreferences = koinInject<GesturePreferences>()
  val playerPreferences = koinInject<PlayerPreferences>()
  val nestedTabSwipesEnabled by gesturePreferences.nestedTabSwipesEnabled.collectAsState()
  val mainPageSwipesEnabled by gesturePreferences.mainPageSwipesEnabled.collectAsState()
  val style by playerPreferences.appBackStyle.collectAsState()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val isTelevision = isTelevision()
  val isNestedPager = LocalNavigationPagerPresent.current
  val duoPanel = LocalDuoInput.current
  val pagerScrolling = state.isScrollInProgress || (pendingPage != null && state.settledPage != pendingPage)
  DisposableEffect(duoPanel, pagerScrolling) {
    val cursor = duoPanel?.cursor
    if (cursor != null && pagerScrolling) {
      cursor.activePagerScrolls += 1
      app.gyrolet.mpvrx.ui.player.DuoUpperStageBridge.pagerScrolling = cursor.isPagerScrolling
      onDispose {
        cursor.activePagerScrolls = (cursor.activePagerScrolls - 1).coerceAtLeast(0)
        app.gyrolet.mpvrx.ui.player.DuoUpperStageBridge.pagerScrolling = cursor.isPagerScrolling
      }
    } else {
      onDispose {}
    }
  }
  if (isNestedPager && !isMainNavigation && duoPanel != null && state.pageCount > 1) {
    val navigate = rememberTabNavigation(state)
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun step(delta: Int) {
      val target = adjacentPage(state.settledPage, delta, state.pageCount)
      if (!state.isScrollInProgress && target != state.settledPage) {
        duoPanel.cursor.preferAutoFocus = true
        duoPanel.cursor.clear()
        focus.clearFocus(force = true)
        navigate(target)
      }
    }
    DuoShortcut(DuoKey.TAB_LEFT) { step(-1) }
    DuoShortcut(DuoKey.TAB_RIGHT) { step(1) }
  }
  val ownsHorizontalSwipes =
    !isTelevision &&
      userScrollEnabled &&
      (!isMainNavigation || mainPageSwipesEnabled) &&
      (!isNestedPager || (allowNestedSwipes && nestedTabSwipesEnabled))
  val nestedScrollConnection =
    if (ownsHorizontalSwipes) {
      PagerDefaults.pageNestedScrollConnection(state, Orientation.Horizontal)
    } else {
      // Disabling drag alone does not disable a pager's nested-scroll/fling consumption.
      PassThroughPageScrollConnection
    }
  val pageRetention = retention.takeUnless { isNestedPager || isTelevision }

  CompositionLocalProvider(LocalNavigationPagerPresent provides true) {
    HorizontalPager(
      state = state,
      modifier = modifier.clipToBounds(),
      // Do not multiply offscreen library composition across outer and inner pagers.
      beyondViewportPageCount = if (isNestedPager || isTelevision) 0 else beyondViewportPageCount,
      userScrollEnabled = ownsHorizontalSwipes,
      pageNestedScrollConnection = nestedScrollConnection,
      overscrollEffect = null,
      key = key,
      // Keep HorizontalPager's velocity-aware fling and settling defaults in both directions.
    ) { page ->
      BrowserTabPage(
        pagerState = state,
        page = page,
        style = style,
        reduceMotion = reduceMotion,
        activePageFocusRequester = activePageFocusRequester,
        retention = pageRetention,
        pageKey = key?.invoke(page) ?: page,
        pendingPage = pendingPage,
        warmupTargetPage = warmupTargetPage,
      ) {
        content(page)
      }
    }
  }
}

/** A new tab request cancels the previous one instead of launching competing scrolls. */
@Composable
internal fun rememberTabNavigation(state: PagerState): (Int) -> Unit {
  val preferences = koinInject<PlayerPreferences>()
  val style by preferences.appBackStyle.collectAsState()
  val speed by preferences.animationSpeed.collectAsState()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val scope = rememberCoroutineScope()
  var job by remember(state) { mutableStateOf<Job?>(null) }

  return { page ->
    if (page in 0 until state.pageCount) {
      val isAlreadySettled =
        state.currentPage == page &&
          state.currentPageOffsetFraction == 0f &&
          !state.isScrollInProgress
      job?.cancel()
      if (!isAlreadySettled) {
        job =
          scope.launch {
            if (reduceMotion) {
              state.scrollToPage(page)
            } else {
              state.animateScrollToPage(
                page = page,
                animationSpec = navigationTabAnimationSpec(style, speed),
              )
            }
          }
      }
    }
  }
}

@Composable
private fun BrowserTabPage(
  pagerState: PagerState,
  page: Int,
  style: BackAnimationStyle,
  reduceMotion: Boolean,
  activePageFocusRequester: FocusRequester?,
  retention: NavigationPageRetention?,
  pageKey: Any,
  pendingPage: Int?,
  warmupTargetPage: Int?,
  content: @Composable () -> Unit,
) {
  val parentActive = LocalNavigationPageActive.current
  val isActive by remember(pagerState, page, parentActive) {
    derivedStateOf { parentActive && pagerState.settledPage == page }
  }
  val parentStageActive = LocalDuoStagePageActive.current
  val stageActive by remember(pagerState, page, parentStageActive, pendingPage) {
    derivedStateOf {
      resolveDuoStagePageActive(
        parentActive = parentStageActive,
        isScrollInProgress = pagerState.isScrollInProgress,
        targetPage = pagerState.targetPage,
        currentPage = pagerState.currentPage,
        page = page,
        pendingPage = pendingPage,
      )
    }
  }
  // During a single-page idle warmup the pager window may cover both neighbours. Only the chosen
  // target (or an already retained/active page) composes real content; the other slot stays empty.
  val suppressWarmupContent = warmupTargetPage != null && page != warmupTargetPage && !isActive

  if (retention != null && !suppressWarmupContent) {
    val pinnableContainer = LocalPinnableContainer.current
    DisposableEffect(retention, pinnableContainer, pageKey) {
      // A pinned page stays composed, measured and placed offscreen while outside the viewport
      // window, until it leaves the pager.
      val handle = pinnableContainer?.pin()
      if (handle != null) retention.retain(pageKey)
      onDispose {
        if (handle != null) {
          retention.release(pageKey)
          handle.release()
        }
      }
    }
  }

  // State is read from the layer block so a drag invalidates only the render layer, not the
  // media-library composition. All effects are alpha/scale transforms and remain GPU-friendly.
  val motionModifier =
    if (reduceMotion) {
      Modifier
    } else {
      Modifier.graphicsLayer {
        val signedOffset =
          ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            .coerceIn(-1f, 1f)
        applyTabPageMotion(style, abs(signedOffset))
      }
    }

  // Keep data collection and resume observers on the real screen lifecycle. A synthetic
  // CREATED -> RESUMED transition here used to restart them at the end of every swipe.
  val pageFocusRequester = remember { FocusRequester() }
  val television = isTelevision()
  val duo = LocalDuoInput.current != null
  val focusModifier =
    if (duo) {
      // Keep pinned and preloaded tabs outside the active page's focus tree.
      // Explicit tab clicks, shoulder keys and touch swipes still drive PagerState.
      Modifier
        .focusProperties {
          onEnter = {
            if (!isActive || pagerState.isScrollInProgress) cancelFocusChange()
          }
          onExit = {
            if (isActive && requestedFocusDirection in listOf(
                FocusDirection.Left, FocusDirection.Right, FocusDirection.Up, FocusDirection.Down,
              )) cancelFocusChange()
          }
        }
        .focusGroup()
        // Keep restoration on its own group so it cannot override the page's enter/exit guards.
        .focusRequester(if (isActive) activePageFocusRequester ?: pageFocusRequester else pageFocusRequester)
        .focusRestorer()
        .focusGroup()
    } else if (television) {
      // A boundary for the whole TV page: a plain Box cannot keep D-pad focus out of its children.
      Modifier
        .focusRequester(if (isActive) activePageFocusRequester ?: pageFocusRequester else pageFocusRequester)
        .focusProperties { onEnter = { if (!isActive) cancelFocusChange() } }
        .focusGroup()
    } else {
      Modifier.focusProperties { canFocus = isActive }
    }
  CompositionLocalProvider(
    LocalNavigationPageActive provides isActive,
    LocalDuoStagePageActive provides stageActive,
    app.gyrolet.mpvrx.ui.player.LocalDuoFocusScope provides
      (app.gyrolet.mpvrx.ui.player.LocalDuoFocusScope.current to pageKey),
  ) {
    Box(
      Modifier
        .fillMaxSize()
        .then(motionModifier)
        .then(focusModifier)
        .semantics { if (!isActive) hideFromAccessibility() },
    ) {
      if (suppressWarmupContent) {
        Box(Modifier.fillMaxSize())
      } else {
        content()
      }
    }
  }
}
