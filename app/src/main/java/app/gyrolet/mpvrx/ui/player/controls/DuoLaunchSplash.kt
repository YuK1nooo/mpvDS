// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player.controls

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.ui.theme.AppMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Shared process-level state for the synchronized pure-black dual-screen launch splash. */
internal object DuoLaunchSplashState {
  var visible by mutableStateOf(false)
  var overlayAlpha by mutableFloatStateOf(1f)
  var contentAlpha by mutableFloatStateOf(0f)
  var contentScale by mutableFloatStateOf(0.96f)
  var systemSplashExited by mutableStateOf(false)
  private var startedThisProcess = false

  fun startIfColdLaunch() {
    if (startedThisProcess) return
    startedThisProcess = true
    visible = true
    overlayAlpha = 1f
    contentAlpha = 0f
    contentScale = 0.96f
    systemSplashExited = false
  }

  fun markSystemSplashExited() {
    systemSplashExited = true
  }

  fun dismissImmediately() {
    visible = false
    overlayAlpha = 0f
  }
}

/** Drives both screens from one timeline so the reveal is frame-locked. */
@Composable
internal fun DuoLaunchSplashDriver(active: Boolean) {
  val reducedMotion = AppMotion.playerReducedMotion()
  LaunchedEffect(active, reducedMotion) {
    if (!active) {
      if (DuoLaunchSplashState.visible) DuoLaunchSplashState.dismissImmediately()
      return@LaunchedEffect
    }
    if (!DuoLaunchSplashState.visible) return@LaunchedEffect
    // Wait for the pure-black OS splash handoff (with a safety timeout) so the full brand
    // timeline starts only after the system window is gone.
    if (!DuoLaunchSplashState.systemSplashExited) {
      withTimeoutOrNull(260L) {
        snapshotFlow { DuoLaunchSplashState.systemSplashExited }.first { it }
      }
    }
    if (reducedMotion) {
      DuoLaunchSplashState.contentAlpha = 1f
      DuoLaunchSplashState.contentScale = 1f
      DuoLaunchSplashState.overlayAlpha = 1f
      delay(360L)
      animate(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
      ) { value, _ -> DuoLaunchSplashState.overlayAlpha = value }
      DuoLaunchSplashState.dismissImmediately()
      return@LaunchedEffect
    }
    DuoLaunchSplashState.overlayAlpha = 1f
    DuoLaunchSplashState.contentAlpha = 0f
    DuoLaunchSplashState.contentScale = 0.96f
    coroutineScope {
      launch {
        animate(
          initialValue = 0f,
          targetValue = 1f,
          animationSpec = tween(250, easing = FastOutSlowInEasing),
        ) { value, _ -> DuoLaunchSplashState.contentAlpha = value }
      }
      launch {
        animate(
          initialValue = 0.96f,
          targetValue = 1f,
          animationSpec = tween(250, easing = FastOutSlowInEasing),
        ) { value, _ -> DuoLaunchSplashState.contentScale = value }
      }
    }
    delay(600L)
    coroutineScope {
      launch {
        animate(
          initialValue = 1f,
          targetValue = 0f,
          animationSpec = tween(280, easing = FastOutSlowInEasing),
        ) { value, _ -> DuoLaunchSplashState.overlayAlpha = value }
      }
      launch {
        animate(
          initialValue = 1f,
          targetValue = 1.03f,
          animationSpec = tween(280, easing = FastOutSlowInEasing),
        ) { value, _ -> DuoLaunchSplashState.contentScale = value }
      }
    }
    DuoLaunchSplashState.dismissImmediately()
  }
}

@Composable
internal fun DuoUpperLaunchSplash(modifier: Modifier = Modifier) {
  if (!DuoLaunchSplashState.visible) return
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .graphicsLayer { alpha = DuoLaunchSplashState.overlayAlpha }
        .background(Color.Black),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier =
        Modifier.graphicsLayer {
          alpha = DuoLaunchSplashState.contentAlpha
          scaleX = DuoLaunchSplashState.contentScale
          scaleY = DuoLaunchSplashState.contentScale
        },
    ) {
      Image(
        painter = painterResource(R.drawable.mpvds_lockup),
        contentDescription = "mpvDS",
        modifier = Modifier.size(width = 404.dp, height = 96.dp),
      )
      Spacer(Modifier.height(16.dp))
      Text(
        text = "DUAL-SCREEN MEDIA PLAYER",
        color = Color.White.copy(alpha = 0.56f),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 4.5.sp,
      )
    }
  }
}

@Composable
internal fun DuoLowerLaunchSplash(modifier: Modifier = Modifier) {
  if (!DuoLaunchSplashState.visible) return
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .graphicsLayer { alpha = DuoLaunchSplashState.overlayAlpha }
        .background(Color.Black)
        .pointerInput(Unit) {
          awaitPointerEventScope {
            while (true) {
              awaitPointerEvent()
            }
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Image(
      painter = painterResource(R.drawable.mpvds_mark),
      contentDescription = "mpvDS",
      modifier =
        Modifier.size(96.dp).graphicsLayer {
          alpha = DuoLaunchSplashState.contentAlpha
          scaleX = DuoLaunchSplashState.contentScale
          scaleY = DuoLaunchSplashState.contentScale
        },
    )
  }
}
