/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.player.visualizer

import android.opengl.GLSurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.gyrolet.mpvrx.ui.player.LID_AUDIO_DECAY_MS
import app.gyrolet.mpvrx.ui.player.LidAudioVisualizerPhase
import app.gyrolet.mpvrx.ui.player.LidAudioPowerPerf
import app.gyrolet.mpvrx.ui.player.lidAudioVisualizerPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sin

/**
 * Compose-facing phase for the shared visualizer policy. Pausing a visible layer runs one
 * [LID_AUDIO_DECAY_MS] window and then freezes; hiding/sheet-covering stops immediately without
 * waiting for the decay. Leaving hidden cancels any old decay.
 */
@Composable
internal fun rememberLidAudioVisualizerPhase(
  isPlaying: Boolean,
  isSheetOpen: Boolean,
): LidAudioVisualizerPhase {
  var sawPlaying by remember { mutableStateOf(isPlaying) }
  var sincePausedMs by remember {
    mutableLongStateOf(if (isPlaying) 0L else LID_AUDIO_DECAY_MS)
  }
  LaunchedEffect(isPlaying, isSheetOpen) {
    if (isSheetOpen) {
      sawPlaying = false
      sincePausedMs = LID_AUDIO_DECAY_MS
    } else if (isPlaying) {
      sawPlaying = true
      sincePausedMs = 0L
    } else if (sawPlaying) {
      sincePausedMs = 0L
      delay(LID_AUDIO_DECAY_MS)
      sincePausedMs = LID_AUDIO_DECAY_MS
    } else {
      sincePausedMs = LID_AUDIO_DECAY_MS
    }
  }
  return lidAudioVisualizerPhase(
    renderVisible = !isSheetOpen,
    sheetOpen = false,
    playing = isPlaying,
    sincePausedMs = sincePausedMs,
  )
}

@Composable
internal fun BlobOverlay(
  modifier: Modifier = Modifier,
  palette: VisualizerPalette,
  isPlaying: Boolean,
  isSheetOpen: Boolean = false,
  features: AudioFeatures,
) = VisualizerOverlay(
  modifier = modifier,
  palette = palette,
  isPlaying = isPlaying,
  isSheetOpen = isSheetOpen,
  features = features,
  factory = { ctx, features, p -> BlobVisualizerView(ctx, features, p) },
)

@Composable
internal fun GalaxyOverlay(
  modifier: Modifier = Modifier,
  palette: VisualizerPalette,
  isPlaying: Boolean,
  isSheetOpen: Boolean = false,
  features: AudioFeatures,
) = VisualizerOverlay(
  modifier = modifier,
  palette = palette,
  isPlaying = isPlaying,
  isSheetOpen = isSheetOpen,
  features = features,
  factory = { ctx, features, p -> GalaxyVisualizerView(ctx, features, p) },
)

@Composable
internal fun ParticleOverlay(
  modifier: Modifier = Modifier,
  palette: VisualizerPalette,
  isPlaying: Boolean,
  isSheetOpen: Boolean = false,
  features: AudioFeatures,
) = VisualizerOverlay(
  modifier = modifier,
  palette = palette,
  isPlaying = isPlaying,
  isSheetOpen = isSheetOpen,
  features = features,
  factory = { ctx, features, p -> ParticleVisualizerView(ctx, features, p) },
)

internal interface PaletteConsumer {
  fun updatePalette(value: VisualizerPalette)
}

@Composable
private fun <T> VisualizerOverlay(
  modifier: Modifier = Modifier,
  palette: VisualizerPalette,
  isPlaying: Boolean,
  isSheetOpen: Boolean = false,
  features: AudioFeatures,
  factory: (android.content.Context, AudioFeatures, VisualizerPalette) -> T,
) where T : VisualizerTextureView, T : PaletteConsumer {
  val phase = rememberLidAudioVisualizerPhase(isPlaying, isSheetOpen)
  val continuous = phase == LidAudioVisualizerPhase.PLAYING || phase == LidAudioVisualizerPhase.DECAYING
  AndroidView(
    factory = { ctx ->
      factory(ctx, features, palette).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
      }
    },
    modifier = modifier,
    update = { view ->
      view.updatePalette(palette)
      if (isSheetOpen) {
        // Hide and pause the GL surface while a sheet covers the visualizer.
        view.visibility = View.INVISIBLE
        view.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
      } else {
        // A paused surface stays visible for its short decay, then freezes on the last frame
        // instead of being hidden or keeping a continuous frame callback alive.
        view.visibility = View.VISIBLE
        view.renderMode =
          if (continuous) {
            GLSurfaceView.RENDERMODE_CONTINUOUSLY
          } else {
            GLSurfaceView.RENDERMODE_WHEN_DIRTY
          }
      }
    },
  )
}

/** Lightweight feature state shared by every renderer and the audio-reactive seekbar. */
@Composable
internal fun rememberAudioVisualizerFeatures(
  isPlaying: Boolean,
  volumeScale: Float,
  visible: Boolean = true,
): AudioFeatures {
  val features = remember { AudioFeatures() }
  val lifecycleOwner = LocalLifecycleOwner.current

  LaunchedEffect(volumeScale) {
    features.volumeScale = volumeScale.coerceIn(0f, 1f)
  }

  LaunchedEffect(isPlaying, lifecycleOwner, visible) {
    if (!visible) return@LaunchedEffect
    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
      withContext(Dispatchers.Default) {
        // After playback stops, let the bars fall for a short moment and then freeze entirely.
        var decayFramesLeft = 12
        while (isActive) {
          if (!visible) break
          val captureEpoch = features.lastCaptureNanos
          val realCapture = features.active && features.hasRecentCapture(1_500_000_000L)
          if (!realCapture && isPlaying) {
            val time = System.nanoTime() / 1_000_000_000f
            // A real capture can land while the idle frame is being synthesized. Re-check the
            // capture epoch right before writing so fresh analyzer data is never clobbered.
            if (features.lastCaptureNanos == captureEpoch) {
              features.energy = 0.025f + sin(time * 0.72f) * 0.006f
              features.bass = 0.018f + sin(time * 0.55f) * 0.004f
              features.mid = 0.014f + sin(time * 0.83f) * 0.003f
              features.treble = 0.010f + sin(time * 1.05f) * 0.002f
              features.beat = 0f
              features.centroid = 0.35f
              features.voice = 0f
              features.vocal = 0f
              features.syllable = 0f
              features.active = false
              LidAudioPowerPerf.onSyntheticFrame()
            }
          } else if (!isPlaying) {
            if (decayFramesLeft > 0) {
              features.decay(0.90f, beatFactor = 0.75f)
              decayFramesLeft--
              LidAudioPowerPerf.onDecayFrame()
            } else {
              break
            }
          }
          if (isPlaying) decayFramesLeft = 12
          delay(33)
        }
      }
    }
  }
  return features
}
