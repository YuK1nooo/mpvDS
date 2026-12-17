/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.presentation.components.pullrefresh

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.tv.TvRefreshContainer
import app.gyrolet.mpvrx.ui.tv.isTelevision
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A reusable Box that wraps content with pull-to-refresh functionality.
 *
 * On TV there is no pull gesture: the content gets a D-pad reachable Refresh button and the
 * remote's Refresh key instead (see [TvRefreshContainer]).
 *
 * @param isRefreshing Tracks refresh state.
 * @param onRefresh Invoked when refresh is triggered.
 * @param modifier Box modifier.
 * @param enabled Toggles pull-to-refresh.
 * @param listState Unused. Reserved for top-scroll checks.
 * @param refreshingOffset Unused. Reserved for offset customization.
 * @param refreshThreshold Pull distance required to trigger refresh.
 * @param delayAfterRefresh Delay (ms) to keep indicator visible after completion.
 * @param content Content displayed inside the Box.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PullRefreshBox(
  isRefreshing: MutableState<Boolean>,
  onRefresh: suspend () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  @Suppress("UNUSED_PARAMETER") listState: LazyListState? = null,
  @Suppress("UNUSED_PARAMETER") refreshingOffset: Dp = 80.dp,
  refreshThreshold: Dp = 80.dp,
  delayAfterRefresh: Long = 800L,
  content: @Composable BoxScope.() -> Unit,
) {
  if (isTelevision()) {
    TvPullRefreshBox(isRefreshing, onRefresh, modifier, enabled, delayAfterRefresh, content)
    return
  }
  val coroutineScope = rememberCoroutineScope()
  val state = rememberPullToRefreshState()
  val density = LocalDensity.current

  val maxTranslationPx = with(density) { refreshThreshold.toPx() }

  val activeJob = remember { mutableStateOf<Job?>(null) }

  val triggerRefresh: () -> Unit = {
    activeJob.value?.cancel()
    isRefreshing.value = true
    activeJob.value =
      coroutineScope.launch {
        try {
          onRefresh()
          delay(delayAfterRefresh)
        } finally {
          isRefreshing.value = false
        }
      }
  }

  val duoCursor = app.gyrolet.mpvrx.ui.player.LocalDuoInput.current?.cursor
  val duoPageActive = app.gyrolet.mpvrx.ui.utils.LocalNavigationPageActive.current &&
    app.gyrolet.mpvrx.ui.player.LocalDuoEntryActive.current &&
    app.gyrolet.mpvrx.ui.player.LocalInAppMusicSheet.current?.isVisible != true
  val currentEnabled by androidx.compose.runtime.rememberUpdatedState(enabled)
  val currentTrigger by androidx.compose.runtime.rememberUpdatedState(triggerRefresh)
  val rightStickRefreshTarget =
    remember(duoCursor) {
      if (duoCursor == null) {
        null
      } else {
        app.gyrolet.mpvrx.ui.player.DuoRefreshTarget(
          isEnabled = { currentEnabled },
          isRefreshing = { isRefreshing.value },
          trigger = { currentTrigger() },
        )
      }
    }
  androidx.compose.runtime.DisposableEffect(duoCursor, rightStickRefreshTarget, duoPageActive) {
    if (duoCursor != null && rightStickRefreshTarget != null && duoPageActive) {
      duoCursor.refreshTargets.add(rightStickRefreshTarget)
    }
    onDispose {
      if (duoCursor != null && rightStickRefreshTarget != null) {
        rightStickRefreshTarget.pullFraction = 0f
        duoCursor.refreshTargets.remove(rightStickRefreshTarget)
      }
    }
  }

  val effectivePullFraction = maxOf(state.distanceFraction, rightStickRefreshTarget?.pullFraction ?: 0f)

  val targetTranslationY =
    if (isRefreshing.value) {
      maxTranslationPx
    } else {
      (effectivePullFraction * maxTranslationPx).coerceAtLeast(0f)
    }

  val animatedTranslationY by animateFloatAsState(
    targetValue = targetTranslationY,
    animationSpec =
      spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
      ),
    label = "content_translationY",
  )

  val indicatorScale by animateFloatAsState(
    targetValue = if (isRefreshing.value) 1f else effectivePullFraction.coerceIn(0f, 1f),
    animationSpec =
      spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMedium,
      ),
    label = "indicator_scale",
  )

  val expressivePolygons =
    remember {
      listOf(
        MaterialShapes.Cookie4Sided,
        MaterialShapes.SoftBurst,
        MaterialShapes.Oval,
      )
    }

  val indicatorSize = 56.dp
  val indicatorSizePx = remember(density) { with(density) { indicatorSize.toPx() } }

  Box(
    modifier =
      modifier.pullToRefresh(
        isRefreshing = isRefreshing.value,
        state = state,
        enabled = enabled && app.gyrolet.mpvrx.ui.player.LocalDuoInput.current?.cursor?.navigating != true,
        onRefresh = triggerRefresh,
      ),
  ) {
    Box(
      modifier =
        Modifier
          .matchParentSize()
          .graphicsLayer { translationY = animatedTranslationY },
    ) {
      content()
    }

    Box(
      modifier =
        Modifier
          .align(Alignment.TopCenter)
          .graphicsLayer {
            translationY = (animatedTranslationY / 2f) - (indicatorSizePx / 2f)
            scaleX = indicatorScale
            scaleY = indicatorScale
            alpha = indicatorScale
          }.shadow(elevation = 4.dp, shape = CircleShape, clip = false)
          .size(indicatorSize)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh)
          .padding(6.dp),
      contentAlignment = Alignment.Center,
    ) {
      if (isRefreshing.value) {
        LoadingIndicator(
          polygons = expressivePolygons,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        LoadingIndicator(
          progress = { effectivePullFraction.coerceIn(0f, 1f) },
          polygons = expressivePolygons,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

/** Same refresh bookkeeping as the pull gesture, triggered by a focusable button on TV. */
@Composable
private fun TvPullRefreshBox(
  isRefreshing: MutableState<Boolean>,
  onRefresh: suspend () -> Unit,
  modifier: Modifier,
  enabled: Boolean,
  delayAfterRefresh: Long,
  content: @Composable BoxScope.() -> Unit,
) {
  val coroutineScope = rememberCoroutineScope()
  val activeJob = remember { mutableStateOf<Job?>(null) }
  TvRefreshContainer(
    isRefreshing = isRefreshing.value,
    onRefresh = {
      activeJob.value?.cancel()
      isRefreshing.value = true
      activeJob.value =
        coroutineScope.launch {
          try {
            onRefresh()
            delay(delayAfterRefresh)
          } finally {
            isRefreshing.value = false
          }
        }
    },
    modifier = modifier,
    enabled = enabled,
    content = content,
  )
}
