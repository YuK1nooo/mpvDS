// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player.controls

import app.gyrolet.mpvrx.R as DuoR

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.gyrolet.mpvrx.domain.lyrics.SyncedLine
import app.gyrolet.mpvrx.preferences.AudioVisualizerStyle
import app.gyrolet.mpvrx.preferences.LyricsTranslationDisplayMode
import app.gyrolet.mpvrx.ui.player.DuoMusicBridge
import app.gyrolet.mpvrx.ui.player.rememberWindowRenderVisible
import app.gyrolet.mpvrx.ui.player.visualizer.BlobOverlay
import app.gyrolet.mpvrx.ui.player.visualizer.CuboidOverlay
import app.gyrolet.mpvrx.ui.player.visualizer.GalaxyOverlay
import app.gyrolet.mpvrx.ui.player.visualizer.ParticleOverlay
import app.gyrolet.mpvrx.ui.theme.AppMotion
import kotlinx.coroutines.delay

/**
 * Full-width upper-screen music presentation for AYN Thor dual-screen mode.
 * Reads directly from DuoMusicBridge (single playback session, single lyrics timer,
 * single visualizer capture).
 */
@Composable
internal fun DuoMusicUpperScreen(
  modifier: Modifier = Modifier,
  opaqueSlide: Boolean = false,
) {
  val colors = MaterialTheme.colorScheme
  val reducedMotion = AppMotion.playerReducedMotion()
  val transition = if (reducedMotion) snap<Color>() else tween<Color>(240, easing = FastOutSlowInEasing)
  val target1 = DuoMusicBridge.bgPrimary ?: colors.surfaceContainerHigh
  val target2 = DuoMusicBridge.bgSecondary ?: colors.surfaceContainer
  val bg1 by animateColorAsState(target1, transition, label = "upperPrimary")
  val bg2 by animateColorAsState(target2, transition, label = "upperSecondary")
  val duoRes = androidx.compose.ui.platform.LocalResources.current
  val windowRenderVisible = rememberWindowRenderVisible()
  SideEffect { DuoMusicBridge.upperRenderVisible = windowRenderVisible }
  DisposableEffect(Unit) { onDispose { DuoMusicBridge.upperRenderVisible = false } }
  val isLightBg = (target1.luminance() + target2.luminance()) * 0.5f > 0.45f
  val fgColor by animateColorAsState(
    if (isLightBg) Color(0xFF1F1B2C) else Color(0xFFF3EEFA), transition, label = "upperText",
  )
  val subFgColor = fgColor.copy(alpha = 0.68f)

  val syncedLines = DuoMusicBridge.lyricsState?.lyrics?.synced.orEmpty()
  val hasSyncedLyrics = syncedLines.isNotEmpty()
  val transitionMs = if (reducedMotion) 0 else 180

  Box(
    modifier = modifier
      .fillMaxSize()
      .graphicsLayer {
        val f = DuoMusicBridge.expansion.coerceIn(0f, 1f)
        translationY = size.height * (1f - f)
        alpha =
          if (opaqueSlide) {
            if (f > 0.005f) 1f else 0f
          } else {
            ((f - 0.05f) / 0.95f).coerceIn(0f, 1f)
          }
      }
      .background(Brush.linearGradient(colors = listOf(bg1, bg2))),
  ) {
    if (opaqueSlide) {
      Box(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .height(1.dp)
          .background(Color.White.copy(alpha = 0.16f)),
      )
    }
    Column(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .padding(top = 6.dp),
    ) {
      val rawTrackId = DuoMusicBridge.trackId
      val rawLoading = DuoMusicBridge.isLoading
      val rawPlaying = DuoMusicBridge.isPlaying
      var displayedStatusText by remember {
        mutableStateOf(
          when {
            rawLoading -> DuoR.string.duo_preparing
            rawPlaying -> DuoR.string.duo_playing
            else -> DuoR.string.duo_paused
          },
        )
      }
      var lastSettledTrackId by remember { mutableStateOf(rawTrackId) }
      LaunchedEffect(rawTrackId, rawLoading, rawPlaying) {
        val trackChanged = rawTrackId != lastSettledTrackId
        when {
          rawPlaying && !rawLoading -> {
            lastSettledTrackId = rawTrackId
            displayedStatusText = DuoR.string.duo_playing
          }
          rawLoading -> {
            if (displayedStatusText == DuoR.string.duo_playing) {
              delay(350L)
            }
            lastSettledTrackId = rawTrackId
            displayedStatusText = DuoR.string.duo_preparing
          }
          else -> {
            if (trackChanged && displayedStatusText == DuoR.string.duo_playing) {
              delay(350L)
            }
            lastSettledTrackId = rawTrackId
            displayedStatusText = DuoR.string.duo_paused
          }
        }
      }
      // Top bar inside safe area: 56 dp height, 16 dp horizontal padding, >= 48x48 dp corner targets.
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp)
          .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable { DuoMusicBridge.onCollapse?.invoke() },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "⌄",
            color = fgColor,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Text(
          text = duoRes.getString(displayedStatusText),
          color = fgColor,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable { DuoMusicBridge.onOpenInfo?.invoke() },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "ⓘ",
            color = fgColor,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
          )
        }
      }

      // Main content area: 44:56 split when synced lyrics fit (>= 480 dp), otherwise full-width centered.
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
      ) {
        val canSplit = hasSyncedLyrics && maxWidth >= 480.dp
        val availHeight = maxHeight
        if (canSplit) {
          val leftWidth = maxWidth * 0.44f
          val mediaSize = min(leftWidth * 0.82f, availHeight * 0.88f)
          Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier
                .weight(0.44f)
                .fillMaxHeight(),
              contentAlignment = Alignment.Center,
            ) {
              DuoUpperMediaBody(
                size = mediaSize,
                fgColor = fgColor,
                subFgColor = subFgColor,
                renderVisible = windowRenderVisible,
              )
            }
            AnimatedVisibility(
              visible = true,
              modifier = Modifier
                .weight(0.56f)
                .fillMaxHeight(),
              enter = slideInHorizontally(tween(transitionMs)) { it / 8 } + fadeIn(tween(transitionMs)),
              exit = fadeOut(tween(transitionMs)),
            ) {
              DuoUpperLyricsPane(
                lines = syncedLines,
                positionMs = DuoMusicBridge.playbackPositionMs,
                translationMode = DuoMusicBridge.translationMode,
                fgColor = fgColor,
                subFgColor = subFgColor,
                isLightBg = isLightBg,
              )
            }
          }
        } else {
          val mediaSize = min(maxWidth * 0.72f, availHeight * 0.88f)
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
          ) {
            DuoUpperMediaBody(
              size = mediaSize,
              fgColor = fgColor,
              subFgColor = subFgColor,
              renderVisible = windowRenderVisible,
            )
          }
        }
      }
    }

    // Floating right-stick seek preview / volume HUD anchored cleanly at upper screen bottom.
    DuoMusicBridge.hudText?.let { hudText ->
      androidx.compose.material3.Surface(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 18.dp),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xCC1B1824),
        shadowElevation = 8.dp,
      ) {
        Text(
          text = hudText,
          modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
          color = Color.White,
          style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
          fontWeight = FontWeight.SemiBold,
        )
      }
    }

    // Full-width modal scrim blocking upper-screen touches while any lower-screen modal is open.
    if (DuoMusicBridge.modalActive) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color(0x99000000))
          .pointerInput(Unit) {
            awaitPointerEventScope {
              while (true) {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
              }
            }
          },
      )
    }
  }
}

@Composable
private fun DuoUpperMediaBody(
  size: Dp,
  fgColor: Color,
  subFgColor: Color,
  renderVisible: Boolean,
) {
  val bridgeArtwork = DuoMusicBridge.artwork
  val artwork =
    bridgeArtwork?.takeIf {
      DuoMusicBridge.artworkTrackId == DuoMusicBridge.trackId &&
        DuoMusicBridge.artworkSeq == DuoMusicBridge.requestSeq
    } ?: DuoMusicBridge.transitionArtwork
  val isPlaying = DuoMusicBridge.isPlaying
  val features = DuoMusicBridge.visualizerFeatures
  val visPalette = DuoMusicBridge.visualizerPalette
  val showVis =
    DuoMusicBridge.upperVisualizerRequested &&
      features != null &&
      visPalette != null
  val cardShape = RoundedCornerShape(24.dp)

  if (artwork != null) {
    val imageBitmap = remember(artwork) { artwork.asImageBitmap() }
    Image(
      bitmap = imageBitmap,
      contentDescription = DuoMusicBridge.title,
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .size(size)
        .aspectRatio(1f)
        .shadow(16.dp, cardShape, clip = true),
    )
  } else if (showVis && features != null && visPalette != null) {
    Box(
      modifier = Modifier
        .size(size)
        .aspectRatio(1f)
        .shadow(12.dp, cardShape, clip = true),
      contentAlignment = Alignment.Center,
    ) {
      when (DuoMusicBridge.visualizerStyle) {
        AudioVisualizerStyle.Blob -> BlobOverlay(isPlaying = isPlaying, features = features, palette = visPalette, modifier = Modifier.fillMaxSize(), isSheetOpen = !renderVisible)
        AudioVisualizerStyle.Galaxy -> GalaxyOverlay(isPlaying = isPlaying, features = features, palette = visPalette, modifier = Modifier.fillMaxSize(), isSheetOpen = !renderVisible)
        AudioVisualizerStyle.Cuboid -> CuboidOverlay(isPlaying = isPlaying, features = features, palette = visPalette, modifier = Modifier.fillMaxSize(), isSheetOpen = !renderVisible)
        AudioVisualizerStyle.Particle -> ParticleOverlay(isPlaying = isPlaying, features = features, palette = visPalette, modifier = Modifier.fillMaxSize(), isSheetOpen = !renderVisible)
      }
    }
  } else {
    // Themed vinyl disc placeholder with track title when no artwork and visualizer is off.
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier = Modifier
          .size(size * 0.82f)
          .shadow(14.dp, CircleShape)
          .clip(CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val radius = this.size.minDimension / 2f
          val center = Offset(this.size.width / 2f, this.size.height / 2f)
          drawCircle(color = surface, radius = radius, center = center)
          for (i in 1..6) {
            drawCircle(
              color = fgColor.copy(alpha = 0.08f),
              radius = radius * (0.38f + i * 0.09f),
              center = center,
              style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
            )
          }
          drawCircle(color = primary, radius = radius * 0.28f, center = center)
          drawCircle(color = surface, radius = radius * 0.09f, center = center)
        }
      }
      if (DuoMusicBridge.title.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Text(
          text = DuoMusicBridge.title,
          color = fgColor,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun DuoUpperLyricsPane(
  lines: List<SyncedLine>,
  positionMs: Long,
  translationMode: LyricsTranslationDisplayMode,
  fgColor: Color,
  subFgColor: Color,
  isLightBg: Boolean,
) {
  val activeIndex = remember(lines, positionMs) {
    var found = -1
    for (i in lines.indices) {
      if (lines[i].time <= positionMs) found = i else break
    }
    found.coerceAtLeast(0)
  }

  val activeLine = lines.getOrNull(activeIndex)
  val isLongActive = (activeLine?.line?.length ?: 0) > 26
  val neighborCount = if (isLongActive) 1 else 2

  val scrimBrush = Brush.horizontalGradient(
    colors = listOf(
      Color.Transparent,
      (if (isLightBg) Color.White else Color.Black).copy(alpha = 0.14f),
    ),
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .clip(RoundedCornerShape(20.dp))
      .background(scrimBrush)
      .padding(horizontal = 20.dp, vertical = 12.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
      horizontalAlignment = Alignment.Start,
    ) {
      val start = (activeIndex - neighborCount).coerceAtLeast(0)
      val end = (activeIndex + neighborCount).coerceAtMost(lines.lastIndex)
      for (i in start..end) {
        val item = lines[i]
        val isCurrent = i == activeIndex
        val primaryText = when {
          translationMode == LyricsTranslationDisplayMode.Replace && !item.translation.isNullOrBlank() ->
            item.translation
          else -> item.line
        }
        val secondaryText =
          if (translationMode == LyricsTranslationDisplayMode.DualLine && !item.translation.isNullOrBlank()) {
            item.translation
          } else {
            null
          }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = primaryText,
            color = if (isCurrent) fgColor else subFgColor,
            fontSize = if (isCurrent) 24.sp else 17.sp,
            lineHeight = if (isCurrent) 31.sp else 23.sp,
            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = if (isCurrent) 3 else 2,
            overflow = TextOverflow.Ellipsis,
          )
          if (secondaryText != null) {
            Text(
              text = secondaryText,
              color = if (isCurrent) fgColor.copy(alpha = 0.80f) else subFgColor.copy(alpha = 0.72f),
              fontSize = if (isCurrent) 16.sp else 13.sp,
              lineHeight = if (isCurrent) 21.sp else 18.sp,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
