// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player.controls

import app.gyrolet.mpvrx.R as DuoR

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import app.gyrolet.mpvrx.domain.archive.ZipArchiveMedia
import app.gyrolet.mpvrx.domain.thumbnail.ThumbnailRepository
import app.gyrolet.mpvrx.domain.thumbnail.getArtwork
import app.gyrolet.mpvrx.repository.MediaFileRepository
import app.gyrolet.mpvrx.ui.player.DeclaredPlaybackMediaKind
import app.gyrolet.mpvrx.ui.player.DuoPreviewItem
import app.gyrolet.mpvrx.ui.player.DuoPreviewKind
import app.gyrolet.mpvrx.ui.player.DuoProfileSummary
import app.gyrolet.mpvrx.ui.player.DuoUpperStageBridge
import app.gyrolet.mpvrx.ui.player.MediaPlaybackService
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.ui.player.declaredMediaKind
import app.gyrolet.mpvrx.ui.player.duoStageToneBounds
import app.gyrolet.mpvrx.ui.player.extractLowSatDuoColors
import app.gyrolet.mpvrx.ui.player.isDuoStageResultFresh
import app.gyrolet.mpvrx.ui.player.planDuoStageLoad
import app.gyrolet.mpvrx.ui.player.duoArtworkTarget
import app.gyrolet.mpvrx.ui.player.shouldShowDuoProfileDashboard
import app.gyrolet.mpvrx.ui.player.shouldStartEmptyStageFallback
import app.gyrolet.mpvrx.ui.theme.AppMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DuoStageLayoutMode { EMPTY, PROFILE_DASHBOARD, SQUARE, WIDE }

private data class DuoStageThemeTokens(
  val defaultBg1: Color,
  val defaultBg2: Color,
  val scrimTop: Color,
  val scrimBottom: Color,
  val titleColor: Color,
  val subtitleColor: Color,
  val metaColor: Color,
  val topBarTitleColor: Color,
  val topBarClockColor: Color,
  val accentDotColor: Color,
  val progressFillColor: Color,
  val progressTrackColor: Color,
  val accentBadgeBg: Color,
  val accentBadgeText: Color,
  val normalBadgeBg: Color,
  val normalBadgeText: Color,
  val musicPillBg: Color,
  val musicPillBorder: Color,
  val musicPillText: Color,
  val placeholderBg1: Color,
  val placeholderBg2: Color,
  val placeholderIconColor: Color,
  val cardBorderColor: Color,
  val surfaceCardBg: Color,
  val surfaceCardBorder: Color,
  val focusCardBg: Color,
  val focusCardBorder: Color,
  val modalScrimColor: Color,
)

@Composable
private fun duoStageThemeTokens(isDarkTheme: Boolean): DuoStageThemeTokens {
  val colors = MaterialTheme.colorScheme
  return if (isDarkTheme) {
    DuoStageThemeTokens(
      defaultBg1 = colors.background,
      defaultBg2 = colors.surfaceContainerHigh,
      scrimTop = colors.background.copy(alpha = 0.18f),
      scrimBottom = colors.background.copy(alpha = 0.42f),
      titleColor = colors.onSurface,
      subtitleColor = colors.onSurfaceVariant,
      metaColor = colors.onSurfaceVariant,
      topBarTitleColor = colors.onSurface.copy(alpha = 0.88f),
      topBarClockColor = colors.onSurfaceVariant,
      accentDotColor = colors.primary,
      progressFillColor = colors.primary,
      progressTrackColor = colors.onSurface.copy(alpha = 0.16f),
      accentBadgeBg = colors.primaryContainer,
      accentBadgeText = colors.onPrimaryContainer,
      normalBadgeBg = colors.onSurface.copy(alpha = 0.13f),
      normalBadgeText = colors.onSurface,
      musicPillBg = colors.surfaceContainerHigh.copy(alpha = 0.76f),
      musicPillBorder = colors.outlineVariant.copy(alpha = 0.55f),
      musicPillText = colors.onSurface,
      placeholderBg1 = colors.surfaceContainerHighest,
      placeholderBg2 = colors.surfaceContainerLow,
      placeholderIconColor = colors.onSurfaceVariant.copy(alpha = 0.65f),
      cardBorderColor = colors.outlineVariant.copy(alpha = 0.55f),
      surfaceCardBg = colors.surfaceContainerHigh.copy(alpha = 0.55f),
      surfaceCardBorder = colors.outlineVariant.copy(alpha = 0.45f),
      focusCardBg = colors.primaryContainer.copy(alpha = 0.55f),
      focusCardBorder = colors.primary.copy(alpha = 0.45f),
      modalScrimColor = Color.Black.copy(alpha = 0.60f),
    )
  } else {
    DuoStageThemeTokens(
      defaultBg1 = colors.surfaceContainerLow,
      defaultBg2 = colors.surfaceContainerHigh,
      scrimTop = colors.surface.copy(alpha = 0.12f),
      scrimBottom = colors.surfaceContainerLow.copy(alpha = 0.28f),
      titleColor = colors.onSurface,
      subtitleColor = colors.onSurfaceVariant,
      metaColor = colors.onSurfaceVariant,
      topBarTitleColor = colors.onSurface,
      topBarClockColor = colors.onSurfaceVariant,
      accentDotColor = colors.primary,
      progressFillColor = colors.primary,
      progressTrackColor = colors.onSurface.copy(alpha = 0.12f),
      accentBadgeBg = colors.primaryContainer,
      accentBadgeText = colors.onPrimaryContainer,
      normalBadgeBg = colors.onSurface.copy(alpha = 0.08f),
      normalBadgeText = colors.onSurface,
      musicPillBg = colors.surfaceContainerLowest.copy(alpha = 0.82f),
      musicPillBorder = colors.outlineVariant.copy(alpha = 0.65f),
      musicPillText = colors.onSurface,
      placeholderBg1 = colors.surfaceContainerHigh,
      placeholderBg2 = colors.surfaceContainerHighest,
      placeholderIconColor = colors.onSurfaceVariant.copy(alpha = 0.65f),
      cardBorderColor = colors.outlineVariant.copy(alpha = 0.65f),
      surfaceCardBg = colors.surfaceContainerLowest.copy(alpha = 0.78f),
      surfaceCardBorder = colors.outlineVariant.copy(alpha = 0.55f),
      focusCardBg = colors.primaryContainer.copy(alpha = 0.72f),
      focusCardBorder = colors.primary.copy(alpha = 0.34f),
      modalScrimColor = colors.scrim.copy(alpha = 0.24f),
    )
  }
}

private fun mapDuoStageColor(color: Color, isDarkTheme: Boolean): Color {
  val hsl = FloatArray(3)
  ColorUtils.colorToHSL(color.toArgb(), hsl)
  val (minLight, maxLight) = duoStageToneBounds(isDarkTheme)
  hsl[1] = hsl[1].coerceAtMost(if (isDarkTheme) 0.26f else 0.22f)
  hsl[2] = hsl[2].coerceIn(minLight, maxLight)
  return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * Upper-screen 16:9 immersive preview stage for AYN Thor dual-screen mode.
 *
 * Three-stage debounced loading keyed by the focused item id keeps rapid focus movement cheap:
 * Stage 0 shows the cached bitmap or a placeholder immediately, Stage 1 loads the full artwork
 * after 150 ms of dwell, and Stage 2 extracts the palette after ~80 ms (or 0 ms when cached).
 * Palette colors are cached raw and mapped to the current light/dark theme at render time.
 */
@Composable
internal fun DuoUpperStageScreen(
  modalActive: Boolean,
  modifier: Modifier = Modifier,
) {
  val duoRes = androidx.compose.ui.platform.LocalResources.current
  val thumbnailRepository = koinInject<ThumbnailRepository>()
  val context = LocalContext.current
  val reducedMotion = AppMotion.playerReducedMotion()
  val focusedItem = DuoUpperStageBridge.focusedItem
  val stageContext = DuoUpperStageBridge.context
  val profileSummary = DuoUpperStageBridge.profileSummary
  val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val tokens = duoStageThemeTokens(isDarkTheme)
  val sessionState by PlaybackSession.state.collectAsState()
  val playingAudioItem =
    sessionState.currentItem?.takeIf { item ->
      item.declaredMediaKind() != DeclaredPlaybackMediaKind.VIDEO ||
        MediaPlaybackService.playsAsAudio(item)
    }

  var requestSeq by remember { mutableLongStateOf(0L) }
  var targetBg1 by remember { mutableStateOf(tokens.defaultBg1) }
  var targetBg2 by remember { mutableStateOf(tokens.defaultBg2) }
  var lastRawPalette by remember { mutableStateOf<Pair<Color, Color>?>(null) }
  var themeRemapReady by remember { mutableStateOf(false) }
  var squarePixels by remember { mutableStateOf(IntSize.Zero) }
  var widePixels by remember { mutableStateOf(IntSize.Zero) }
  val pixels = if (focusedItem?.squareArtwork == true) squarePixels else widePixels
  val target = remember(pixels) { duoArtworkTarget(pixels.width, pixels.height) }
  val revision by thumbnailRepository.cacheRevision.collectAsState()
  val stageKey = "$revision|${focusedItem?.id}"
  var asyncLoadedBitmap by remember(focusedItem?.id, target, revision) { mutableStateOf<Bitmap?>(null) }
  var settledArtworkItemId by remember { mutableStateOf<String?>(null) }
  var heldCoverItemId by remember { mutableStateOf<String?>(null) }
  var heldCoverSquare by remember { mutableStateOf<Boolean?>(null) }

  val syncBitmapResult =
    remember(focusedItem?.id, focusedItem?.cachedBitmap, target, revision) {
      val item = focusedItem
      if (item == null) {
        null to false
      } else {
        val exact = if (target == null) null else item.videoForThumb?.let {
          thumbnailRepository.peekThumbnailFromMemory(it, target.width, target.height)
        }
        val bridge = DuoUpperStageBridge.cachedBitmap(stageKey)
        val card = item.cachedBitmap
        val hit = listOfNotNull(exact, bridge, card.takeIf { revision == 0L }).firstOrNull {
          target?.fits(it.width, it.height) == true
        }
        val preview = hit ?: exact ?: bridge ?: card
          ?: item.videoForThumb?.let { thumbnailRepository.peekAnyThumbnailFromMemory(it) }
        preview to (hit != null)
      }
    }
  val syncImmediateBitmap = syncBitmapResult.first
  val exactMemoryHit = syncBitmapResult.second
  val effectiveBitmap = asyncLoadedBitmap ?: syncImmediateBitmap
  val effectiveImageBitmap = remember(effectiveBitmap) { effectiveBitmap?.asImageBitmap() }
  val currentHasArtworkSource =
    focusedItem != null &&
      (
        focusedItem.videoForThumb != null ||
          !focusedItem.artworkUrl.isNullOrBlank() ||
          !focusedItem.folderBucketId.isNullOrBlank()
        )
  val waitingForArtwork =
    focusedItem != null &&
      effectiveImageBitmap == null &&
      currentHasArtworkSource &&
      settledArtworkItemId != focusedItem.id

  LaunchedEffect(DuoUpperStageBridge.pendingEmptyScope, DuoUpperStageBridge.pagerScrolling) {
    val expectedScope = DuoUpperStageBridge.pendingEmptyScope ?: return@LaunchedEffect
    if (!shouldStartEmptyStageFallback(pendingEmpty = true, pagerScrolling = DuoUpperStageBridge.pagerScrolling)) {
      return@LaunchedEffect
    }
    delay(180L)
    if (
      DuoUpperStageBridge.pendingEmptyScope == expectedScope &&
        shouldStartEmptyStageFallback(
          pendingEmpty = true,
          pagerScrolling = DuoUpperStageBridge.pagerScrolling,
        )
    ) {
      DuoUpperStageBridge.clearFocus()
      DuoUpperStageBridge.pendingEmptyScope = null
    }
  }

  LaunchedEffect(focusedItem?.id, target, revision) {
    val item = focusedItem
    requestSeq += 1L
    val mySeq = requestSeq
    if (item == null) {
      lastRawPalette = null
      asyncLoadedBitmap = null
      settledArtworkItemId = null
      targetBg1 = tokens.defaultBg1
      targetBg2 = tokens.defaultBg2
      DuoUpperStageBridge.lastDisplayedBitmap = null
      DuoUpperStageBridge.lastDisplayedItemId = null
      DuoUpperStageBridge.lastBgPrimary = null
      DuoUpperStageBridge.lastBgSecondary = null
      return@LaunchedEffect
    }
    lastRawPalette = null
    val startMs = SystemClock.elapsedRealtime()
    val immediate = syncImmediateBitmap
    val hasArtworkSource =
      item.videoForThumb != null ||
        !item.artworkUrl.isNullOrBlank() ||
        !item.folderBucketId.isNullOrBlank()
    val cachedPalette = DuoUpperStageBridge.cachedPalette(stageKey)
    val plan =
      planDuoStageLoad(
        hasCachedBitmap = immediate != null,
        hasArtworkSource = hasArtworkSource,
        hasCachedPalette = cachedPalette != null,
      )
    var paletteApplied = false
    // Stage 0: switch text and cover immediately; a miss shows the placeholder without flashing black.
    DuoUpperStageBridge.lastDisplayedBitmap = immediate
    DuoUpperStageBridge.lastDisplayedItemId = if (immediate != null) item.id else null
    if (immediate == null) {
      DuoUpperStageBridge.lastBgPrimary = null
      DuoUpperStageBridge.lastBgSecondary = null
    }
    if (cachedPalette != null) {
      lastRawPalette = cachedPalette
      targetBg1 = mapDuoStageColor(cachedPalette.first, isDarkTheme)
      targetBg2 = mapDuoStageColor(cachedPalette.second, isDarkTheme)
      DuoUpperStageBridge.lastBgPrimary = targetBg1
      DuoUpperStageBridge.lastBgSecondary = targetBg2
      paletteApplied = true
    }
    var stageBitmap = immediate
    if (!hasArtworkSource || exactMemoryHit || immediate != null) {
      settledArtworkItemId = item.id
    }

    // Stage 1: 150 ms dwell then load the high-resolution artwork off the main thread.
    if (hasArtworkSource && !exactMemoryHit && target != null) {
      val thumbWidthPx = target.width
      val thumbHeightPx = target.height
      delay(plan.fetchFullDelayMs)
      val video = item.videoForThumb
      val loaded =
        withContext(Dispatchers.IO) {
          when {
            video != null ->
              thumbnailRepository.getThumbnail(video, thumbWidthPx, thumbHeightPx)
            !item.artworkUrl.isNullOrBlank() ->
              thumbnailRepository.getArtwork(
                source = item.artworkUrl,
                artworkUri = item.artworkUrl,
                isAudio = item.squareArtwork,
                widthPx = thumbWidthPx,
                heightPx = thumbHeightPx,
              )
            !item.folderBucketId.isNullOrBlank() -> {
              val bucketId = item.folderBucketId
              val representative =
                if (ZipArchiveMedia.isBrowserPath(bucketId)) {
                  ZipArchiveMedia.allMedia(context, bucketId, item.folderIncludeAudio)
                    .getOrDefault(emptyList())
                    .firstOrNull()
                } else {
                  MediaFileRepository.getVideosInFolder(context, bucketId).firstOrNull()
                }
              representative?.let { representativeVideo ->
                thumbnailRepository.getThumbnail(representativeVideo, thumbWidthPx, thumbHeightPx)
              }
            }
            else -> null
          }
        }
      if (loaded != null) {
        DuoUpperStageBridge.rememberBitmap(stageKey, loaded)
      }
      if (
        isDuoStageResultFresh(requestSeq, mySeq, DuoUpperStageBridge.focusedItem?.id, item.id)
      ) {
        settledArtworkItemId = item.id
        if (loaded != null) {
          stageBitmap = loaded
          asyncLoadedBitmap = loaded
          DuoUpperStageBridge.lastDisplayedBitmap = loaded
          DuoUpperStageBridge.lastDisplayedItemId = item.id
        }
      }
    }

    // Stage 2: after a short dwell extract the low-saturation palette (cached raw, mapped per theme).
    if (!paletteApplied && stageBitmap != null && plan.paletteDelayMs > 0L) {
      val elapsed = SystemClock.elapsedRealtime() - startMs
      val remaining = (plan.paletteDelayMs - elapsed).coerceAtLeast(0L)
      if (remaining > 0L) delay(remaining)
      val colors =
        withContext(Dispatchers.Default) {
          extractLowSatDuoColors(stageBitmap)
        }
      if (
        colors != null &&
          isDuoStageResultFresh(requestSeq, mySeq, DuoUpperStageBridge.focusedItem?.id, item.id)
      ) {
        lastRawPalette = colors
        targetBg1 = mapDuoStageColor(colors.first, isDarkTheme)
        targetBg2 = mapDuoStageColor(colors.second, isDarkTheme)
        DuoUpperStageBridge.lastBgPrimary = targetBg1
        DuoUpperStageBridge.lastBgSecondary = targetBg2
        DuoUpperStageBridge.rememberPalette(stageKey, colors)
        paletteApplied = true
      }
    }
    if (
      !paletteApplied &&
        isDuoStageResultFresh(requestSeq, mySeq, DuoUpperStageBridge.focusedItem?.id, item.id)
    ) {
      targetBg1 = tokens.defaultBg1
      targetBg2 = tokens.defaultBg2
      DuoUpperStageBridge.lastBgPrimary = null
      DuoUpperStageBridge.lastBgSecondary = null
    }
  }

  val latestFocusedForTheme by rememberUpdatedState(focusedItem)
  val latestRawPaletteForTheme by rememberUpdatedState(lastRawPalette)
  LaunchedEffect(isDarkTheme, tokens.defaultBg1, tokens.defaultBg2) {
    if (!themeRemapReady) {
      themeRemapReady = true
      return@LaunchedEffect
    }
    val raw = latestRawPaletteForTheme
    if (raw != null && latestFocusedForTheme != null) {
      targetBg1 = mapDuoStageColor(raw.first, isDarkTheme)
      targetBg2 = mapDuoStageColor(raw.second, isDarkTheme)
      DuoUpperStageBridge.lastBgPrimary = targetBg1
      DuoUpperStageBridge.lastBgSecondary = targetBg2
    } else {
      targetBg1 = tokens.defaultBg1
      targetBg2 = tokens.defaultBg2
    }
  }

  val bgAnimSpec =
    tween<Color>(
      durationMillis = if (reducedMotion) 0 else 240,
      easing = FastOutSlowInEasing,
    )
  val bg1 by animateColorAsState(targetValue = targetBg1, animationSpec = bgAnimSpec, label = "duoStageBg1")
  val bg2 by animateColorAsState(targetValue = targetBg2, animationSpec = bgAnimSpec, label = "duoStageBg2")
  val clockLabel = rememberDuoStageClockLabel()
  val stageItemsById = remember { mutableStateMapOf<String, DuoPreviewItem>() }
  val stageBitmapsById = remember(revision) { mutableStateMapOf<String, ImageBitmap>() }
  var lastSquareItem by remember { mutableStateOf<DuoPreviewItem?>(null) }
  var lastWideItem by remember { mutableStateOf<DuoPreviewItem?>(null) }
  SideEffect {
    focusedItem?.let { item ->
      stageItemsById.remove(item.id)
      stageItemsById[item.id] = item
      if (stageItemsById.size > 32) stageItemsById.remove(stageItemsById.keys.first())
      if (item.squareArtwork) {
        lastSquareItem = item
      } else if (item.kind != DuoPreviewKind.PROFILE_ENTRY) {
        lastWideItem = item
      }
      if (effectiveImageBitmap != null) {
        stageBitmapsById.remove(item.id)
        stageBitmapsById[item.id] = effectiveImageBitmap
        if (stageBitmapsById.size > 3) stageBitmapsById.remove(stageBitmapsById.keys.first())
      }
      if (!waitingForArtwork) {
        heldCoverItemId = item.id
        heldCoverSquare = item.squareArtwork
      }
    }
  }
  val layoutMode =
    when {
      focusedItem == null -> DuoStageLayoutMode.EMPTY
      shouldShowDuoProfileDashboard(
        isProfileEntry = focusedItem.kind == DuoPreviewKind.PROFILE_ENTRY,
        hasSummary = profileSummary != null,
      ) -> DuoStageLayoutMode.PROFILE_DASHBOARD
      focusedItem.squareArtwork -> DuoStageLayoutMode.SQUARE
      else -> DuoStageLayoutMode.WIDE
    }

  val primaryGlowColor =
    if (isDarkTheme) {
      lerp(bg1, tokens.accentDotColor, 0.22f).copy(alpha = 0.34f)
    } else {
      lerp(bg1, tokens.accentDotColor, 0.16f).copy(alpha = 0.16f)
    }
  val secondaryGlowColor =
    if (isDarkTheme) {
      bg2.copy(alpha = 0.26f)
    } else {
      bg2.copy(alpha = 0.14f)
    }
  Box(
    modifier = modifier.fillMaxSize().background(Brush.linearGradient(listOf(bg1, bg2))),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize().drawBehind {
          if (size.width <= 0f || size.height <= 0f) return@drawBehind
          drawRect(
            brush =
              Brush.radialGradient(
                colors = listOf(primaryGlowColor, Color.Transparent),
                center = Offset(size.width * 0.28f, size.height * 0.48f),
                radius = size.width * 0.62f,
              ),
          )
          drawRect(
            brush =
              Brush.radialGradient(
                colors = listOf(secondaryGlowColor, Color.Transparent),
                center = Offset(size.width * 0.86f, size.height * 0.18f),
                radius = size.width * 0.50f,
              ),
          )
        },
    )
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Brush.verticalGradient(listOf(tokens.scrimTop, tokens.scrimBottom))),
    )

    Column(modifier = Modifier.fillMaxSize()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp)
            .height(44.dp)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(modifier = Modifier.size(7.dp).background(tokens.accentDotColor, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(
          text = stageContext.sectionTitle,
          modifier = Modifier.weight(1f),
          color = tokens.topBarTitleColor,
          fontSize = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (playingAudioItem != null) {
          Surface(
            shape = RoundedCornerShape(50),
            color = tokens.musicPillBg,
            border = BorderStroke(1.dp, tokens.musicPillBorder),
            modifier = Modifier.padding(start = 12.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (!sessionState.paused) "♪" else "❚❚",
                color = tokens.musicPillText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = playingAudioItem.title.orEmpty().ifBlank { duoRes.getString(DuoR.string.duo_playing) },
                modifier = Modifier.widthIn(max = 190.dp),
                color = tokens.musicPillText.copy(alpha = 0.9f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        Text(
          text = clockLabel,
          modifier = Modifier.padding(start = 12.dp),
          color = tokens.topBarClockColor,
          fontSize = 12.sp,
          maxLines = 1,
        )
      }

      BoxWithConstraints(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 14.dp),
      ) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        AnimatedContent(
          targetState = layoutMode,
          transitionSpec = {
            if (reducedMotion) {
              EnterTransition.None togetherWith ExitTransition.None
            } else {
              fadeIn(tween(durationMillis = 110)) togetherWith
                fadeOut(tween(durationMillis = 90))
            }
          },
          modifier = Modifier.fillMaxSize(),
          label = "duoStageLayout",
        ) { mode ->
          when (mode) {
            DuoStageLayoutMode.EMPTY -> DuoStageEmptyState(stageContext, tokens)
            DuoStageLayoutMode.PROFILE_DASHBOARD -> {
              DuoStageProfileDashboard(
                profile = profileSummary,
                focusedItem = focusedItem,
                stageItemsById = stageItemsById,
                tokens = tokens,
                reducedMotion = reducedMotion,
              )
            }
            DuoStageLayoutMode.SQUARE -> {
              val item =
                focusedItem?.takeIf { it.squareArtwork }
                  ?: lastSquareItem
                  ?: stageItemsById.values.lastOrNull { it.squareArtwork }
              if (item == null) {
                DuoStageEmptyState(stageContext, tokens)
              } else {
                val squareMediaSize =
                  min((availableWidth - 24.dp) * 0.42f * 0.82f, availableHeight * 0.84f)
                val heldId = heldCoverItemId
                val displayCoverId =
                  if (waitingForArtwork && heldCoverSquare == item.squareArtwork && heldId != null) {
                    heldId
                  } else {
                    item.id
                  }
                Row(
                  modifier = Modifier.fillMaxSize(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                  Box(
                    modifier = Modifier.weight(0.42f).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                  ) {
                    StageMediaCard(
                      itemId = displayCoverId,
                      currentItemId = focusedItem?.id,
                      currentBitmap = effectiveImageBitmap,
                      bitmaps = stageBitmapsById,
                      revision = revision,
                      square = true,
                      reducedMotion = reducedMotion,
                      tokens = tokens,
                      modifier = Modifier.size(squareMediaSize).aspectRatio(1f).onSizeChanged { squarePixels = it },
                    )
                  }
                  Column(
                    modifier = Modifier.weight(0.58f),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                  ) {
                    StageItemTextTransition(
                      item = item,
                      focusedItem = focusedItem,
                      stageItemsById = stageItemsById,
                      reducedMotion = reducedMotion,
                      tokens = tokens,
                    )
                  }
                }
              }
            }
            DuoStageLayoutMode.WIDE -> {
              val item =
                focusedItem?.takeIf { !it.squareArtwork }
                  ?: lastWideItem
                  ?: stageItemsById.values.lastOrNull { !it.squareArtwork }
              if (item == null) {
                DuoStageEmptyState(stageContext, tokens)
              } else {
                val heldId = heldCoverItemId
                val displayCoverId =
                  if (waitingForArtwork && heldCoverSquare == item.squareArtwork && heldId != null) {
                    heldId
                  } else {
                    item.id
                  }
                Row(
                  modifier = Modifier.fillMaxSize(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                  Box(
                    modifier = Modifier.weight(0.54f),
                    contentAlignment = Alignment.Center,
                  ) {
                    StageMediaCard(
                      itemId = displayCoverId,
                      currentItemId = focusedItem?.id,
                      currentBitmap = effectiveImageBitmap,
                      bitmaps = stageBitmapsById,
                      revision = revision,
                      square = false,
                      reducedMotion = reducedMotion,
                      tokens = tokens,
                      modifier =
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).heightIn(max = availableHeight)
                          .onSizeChanged { widePixels = it },
                    )
                  }
                  Column(
                    modifier = Modifier.weight(0.46f),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                  ) {
                    StageItemTextTransition(
                      item = item,
                      focusedItem = focusedItem,
                      stageItemsById = stageItemsById,
                      reducedMotion = reducedMotion,
                      tokens = tokens,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    if (modalActive) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(tokens.modalScrimColor)
            .pointerInput(Unit) {
              awaitPointerEventScope {
                while (true) {
                  awaitPointerEvent().changes.forEach { it.consume() }
                }
              }
            },
      )
    }
  }
}

@Composable
private fun DuoStageProfileDashboard(
  profile: DuoProfileSummary?,
  focusedItem: DuoPreviewItem?,
  stageItemsById: Map<String, DuoPreviewItem>,
  tokens: DuoStageThemeTokens,
  reducedMotion: Boolean,
) {
  val duoRes = androidx.compose.ui.platform.LocalResources.current
  val summary = profile ?: DuoProfileSummary(duoRes.getString(DuoR.string.duo_profile), "", 0, 0, 0)
  var avatarPixels by remember { mutableStateOf(IntSize.Zero) }
  val avatarTarget = duoArtworkTarget(avatarPixels.width, avatarPixels.height)
  val avatarKey = "profile:avatar:${summary.avatarPath}:$avatarTarget"
  var avatarBitmap by remember(avatarKey) { mutableStateOf(DuoUpperStageBridge.cachedBitmap(avatarKey)) }
  LaunchedEffect(avatarKey, summary.avatarPath) {
    if (summary.avatarPath.isBlank() || avatarTarget == null) {
      avatarBitmap = null
      return@LaunchedEffect
    }
    val cached = DuoUpperStageBridge.cachedBitmap(avatarKey)
    if (cached != null) {
      avatarBitmap = cached
      return@LaunchedEffect
    }
    val decoded =
      withContext(Dispatchers.IO) {
        runCatching {
          val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          BitmapFactory.decodeFile(summary.avatarPath, bounds)
          var sample = 1
          while (avatarTarget.fits(bounds.outWidth / (2 * sample), bounds.outHeight / (2 * sample))) {
            sample *= 2
          }
          BitmapFactory.decodeFile(
            summary.avatarPath,
            BitmapFactory.Options().apply { inSampleSize = sample },
          )
        }.getOrNull()
      }
    if (decoded != null) {
      DuoUpperStageBridge.rememberBitmap(avatarKey, decoded)
      avatarBitmap = decoded
    }
  }
  val avatarImage = remember(avatarBitmap) { avatarBitmap?.asImageBitmap() }
  Row(
    modifier = Modifier.fillMaxSize(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(28.dp),
  ) {
    Column(
      modifier = Modifier.weight(0.38f),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(88.dp).onSizeChanged { avatarPixels = it }
            .clip(CircleShape)
            .background(tokens.placeholderBg1)
            .border(1.5.dp, tokens.cardBorderColor, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        if (avatarImage != null) {
          Image(
            bitmap = avatarImage,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Text(
            text = summary.displayName.trim().take(1).ifBlank { duoRes.getString(DuoR.string.duo_me) },
            color = tokens.subtitleColor,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
      Text(
        text = summary.displayName,
        color = tokens.titleColor,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = duoRes.getString(DuoR.string.duo_overview),
        color = tokens.subtitleColor,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Column(
      modifier = Modifier.weight(0.62f),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        DuoStageStatCard(duoRes.getString(DuoR.string.duo_watched), summary.recentCount, tokens, Modifier.weight(1f))
        DuoStageStatCard(duoRes.getString(DuoR.string.duo_playlists), summary.playlistCount, tokens, Modifier.weight(1f))
        DuoStageStatCard(duoRes.getString(DuoR.string.duo_snaps), summary.snapshotCount, tokens, Modifier.weight(1f))
      }
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.focusCardBg,
        border = BorderStroke(1.dp, tokens.focusCardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            AnimatedContent(
              targetState = focusedItem?.id,
              transitionSpec = {
                if (reducedMotion) {
                  EnterTransition.None togetherWith ExitTransition.None
                } else {
                  fadeIn(tween(durationMillis = 75)) togetherWith
                    fadeOut(tween(durationMillis = 40))
                }
              },
              label = "duoStageProfileFocus",
            ) { key ->
              val textItem = if (focusedItem?.id == key) focusedItem else stageItemsById[key]
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (textItem != null) {
                  Text(
                    text = textItem.title,
                    color = tokens.titleColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (textItem.subtitle.isNotBlank()) {
                    Text(
                      text = textItem.subtitle,
                      color = tokens.subtitleColor,
                      fontSize = 12.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
          Spacer(Modifier.width(12.dp))
          Surface(shape = RoundedCornerShape(50), color = tokens.accentBadgeBg) {
            Text(
              text = duoRes.getString(DuoR.string.duo_enter),
              color = tokens.accentBadgeText,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DuoStageStatCard(
  label: String,
  count: Int,
  tokens: DuoStageThemeTokens,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = tokens.surfaceCardBg,
    border = BorderStroke(1.dp, tokens.surfaceCardBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = label,
        color = tokens.subtitleColor,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = count.toString(),
        color = tokens.titleColor,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun rememberDuoStageClockLabel(): String {
  val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
  var label by remember { mutableStateOf(formatter.format(Date())) }
  LaunchedEffect(formatter) {
    while (true) {
      val now = System.currentTimeMillis()
      val delayMs = (60_000L - now % 60_000L).coerceAtLeast(1_000L)
      delay(delayMs)
      label = formatter.format(Date())
    }
  }
  return label
}

@Composable
private fun DuoStageEmptyState(
  stageContext: app.gyrolet.mpvrx.ui.player.DuoStageContext,
  tokens: DuoStageThemeTokens,
) {
  val duoRes = androidx.compose.ui.platform.LocalResources.current
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      modifier = Modifier.padding(horizontal = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(56.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.accentBadgeBg),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "▶",
          color = tokens.accentBadgeText,
          fontSize = 22.sp,
          fontWeight = FontWeight.Medium,
        )
      }
      Text(
        text = stageContext.emptyHeadline.ifBlank { stageContext.sectionTitle },
        color = tokens.titleColor,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stageContext.emptySubtitle.ifBlank { duoRes.getString(DuoR.string.duo_navigate) },
        color = tokens.subtitleColor,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
    }
  }
}

private data class StageCoverFrame(
  val itemId: String,
  val image: ImageBitmap?,
)

@Composable
private fun StageMediaCard(
  itemId: String,
  currentItemId: String?,
  currentBitmap: ImageBitmap?,
  bitmaps: Map<String, ImageBitmap>,
  revision: Long,
  square: Boolean,
  reducedMotion: Boolean,
  tokens: DuoStageThemeTokens,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(if (square) 16.dp else 14.dp)
  Box(
    modifier =
      modifier
        .clip(shape)
        .background(Brush.linearGradient(listOf(tokens.placeholderBg1, tokens.placeholderBg2)))
        .border(1.dp, tokens.cardBorderColor, shape),
    contentAlignment = Alignment.Center,
  ) {
    var zIndex by remember { mutableFloatStateOf(0f) }
    val resolvedImage =
      when {
        itemId == currentItemId -> currentBitmap
        bitmaps[itemId] != null -> bitmaps[itemId]
        else -> remember(itemId, revision) { DuoUpperStageBridge.cachedBitmap("$revision|$itemId")?.asImageBitmap() }
      }
    val targetFrame = StageCoverFrame(itemId = itemId, image = resolvedImage)
    AnimatedContent(
      targetState = targetFrame,
      transitionSpec = {
        if (reducedMotion) {
          EnterTransition.None togetherWith ExitTransition.None
        } else {
          val sameItemUpgrade = initialState.itemId == targetState.itemId
          val duration = if (sameItemUpgrade) 150 else 100
          val enterSpec =
            if (sameItemUpgrade) {
              tween<Float>(durationMillis = duration, easing = FastOutSlowInEasing)
            } else {
              tween<Float>(durationMillis = duration)
            }
          // 旧图底层保持 100% 不透明托底，新图顶层叠入，彻底消除硬切与中点发灰
          (fadeIn(enterSpec) togetherWith
            fadeOut(tween(durationMillis = 1, delayMillis = duration))).apply {
            zIndex += 1f
            targetContentZIndex = zIndex
          }
        }
      },
      modifier = Modifier.fillMaxSize(),
      label = "duoStageCover",
    ) { frame ->
      val image = frame.image
      if (image != null) {
        Image(
          bitmap = image,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = if (square) "♪" else "▶",
            color = tokens.placeholderIconColor,
            fontSize = 40.sp,
            fontWeight = FontWeight.Medium,
          )
        }
      }
    }
  }
}

@Composable
private fun StageItemTextTransition(
  item: DuoPreviewItem,
  focusedItem: DuoPreviewItem?,
  stageItemsById: Map<String, DuoPreviewItem>,
  reducedMotion: Boolean,
  tokens: DuoStageThemeTokens,
) {
  AnimatedContent(
    targetState = item.id,
    transitionSpec = {
      if (reducedMotion) {
        EnterTransition.None togetherWith ExitTransition.None
      } else {
        fadeIn(tween(durationMillis = 75)) togetherWith
          fadeOut(tween(durationMillis = 40))
      }
    },
    label = "duoStageText",
  ) { key ->
    val textItem = if (focusedItem?.id == key) focusedItem else stageItemsById[key]
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      if (textItem != null) {
        StageItemText(textItem, tokens)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StageItemText(item: DuoPreviewItem, tokens: DuoStageThemeTokens) {
  val duoRes = androidx.compose.ui.platform.LocalResources.current
  Text(
    text = item.title,
    color = tokens.titleColor,
    fontSize = 22.sp,
    lineHeight = 28.sp,
    fontWeight = FontWeight.Bold,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
  )
  if (item.subtitle.isNotBlank()) {
    Text(
      text = item.subtitle,
      color = tokens.subtitleColor,
      fontSize = 13.sp,
      lineHeight = 18.sp,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
  if (item.metaLine.isNotBlank()) {
    Text(
      text = item.metaLine,
      color = tokens.metaColor,
      fontSize = 13.sp,
      lineHeight = 18.sp,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
  if (item.badges.isNotEmpty()) {
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      item.badges.take(5).forEachIndexed { index, badge ->
        val highlighted = index < 2
        Text(
          text = badge,
          color = if (highlighted) tokens.accentBadgeText else tokens.normalBadgeText,
          fontSize = 11.sp,
          lineHeight = 14.sp,
          fontWeight = if (highlighted) FontWeight.Medium else FontWeight.Normal,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier =
            Modifier.background(
                color = if (highlighted) tokens.accentBadgeBg else tokens.normalBadgeBg,
                shape = RoundedCornerShape(6.dp),
              )
              .padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
  }
  val fraction = item.progressFraction
  if (fraction != null && fraction > 0.01f) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      val label =
        item.progressLabel.ifBlank {
          duoRes.getString(DuoR.string.duo_progress, (fraction.coerceIn(0f, 1f) * 100f).toInt())
        }
      Text(
        text = label,
        color = tokens.subtitleColor,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(tokens.progressTrackColor),
      ) {
        Box(
          modifier =
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f))
              .fillMaxHeight()
              .background(tokens.progressFillColor),
        )
      }
    }
  }
}
