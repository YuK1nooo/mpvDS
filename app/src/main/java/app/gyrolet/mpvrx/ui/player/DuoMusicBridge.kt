// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import app.gyrolet.mpvrx.preferences.AudioVisualizerStyle
import app.gyrolet.mpvrx.preferences.LyricsTranslationDisplayMode
import app.gyrolet.mpvrx.ui.player.visualizer.AudioFeatures
import app.gyrolet.mpvrx.ui.player.visualizer.VisualizerPalette

/**
 * Shared state between the lower-screen AudioPlayerScreen and the full-width upper-screen
 * DuoMusicUpperScreen. Keeps a single playback session, lyrics timer, and visualizer capture.
 */
internal object DuoMusicBridge {
  var active by mutableStateOf(false)
  /** True only while the upper playback window can actually present UI. */
  var upperRenderVisible by mutableStateOf(false)
  var expansion by mutableFloatStateOf(1f)
  var modalActive by mutableStateOf(false)
  var trackId by mutableStateOf<String?>(null)
  var requestSeq by mutableLongStateOf(0L)
  var title by mutableStateOf("")
  var artist by mutableStateOf("")
  var isPlaying by mutableStateOf(false)
  var isLoading by mutableStateOf(false)
  var artwork by mutableStateOf<Bitmap?>(null)
  var transitionArtwork by mutableStateOf<Bitmap?>(null)
    private set
  val artworkTransitionPending: Boolean get() = transitionArtwork != null
  var transitionStartedMs = 0L
    private set
  val backgroundCache = android.util.LruCache<String, Pair<Color, Color>>(32)
  var artworkTrackId by mutableStateOf<String?>(null)
  var artworkSeq by mutableLongStateOf(0L)
  var bgPrimary by mutableStateOf<Color?>(null)
  var bgSecondary by mutableStateOf<Color?>(null)
  var showVisualizer by mutableStateOf(false)
  var visualizerStyle by mutableStateOf(AudioVisualizerStyle.Blob)
  var visualizerFeatures by mutableStateOf<AudioFeatures?>(null)
  var visualizerPalette by mutableStateOf<VisualizerPalette?>(null)
  var lyricsState by mutableStateOf<PlayerViewModel.LyricsUiState?>(null)
  var playbackPositionMs by mutableLongStateOf(0L)
  var translationMode by mutableStateOf(LyricsTranslationDisplayMode.DualLine)
  var hudText by mutableStateOf<String?>(null)
  var onCollapse: (() -> Unit)? = null
  var onOpenInfo: (() -> Unit)? = null

  /**
   * Single source of truth for whether the upper screen's visualizer is the visible consumer.
   * The upper screen shows artwork instead of the visualizer whenever current artwork exists, so
   * capture/high-rate UI must follow this predicate rather than looking only at the setting.
   */
  val upperVisualizerRequested: Boolean
    get() =
      shouldRequestDuoUpperVisualizer(
        active = active,
        renderVisible = upperRenderVisible,
        showVisualizer = showVisualizer,
        hasArtwork = artwork != null,
        artworkPending = artworkTransitionPending,
      )

  fun nextSequence(nextTrackId: String?): Long {
    val next = requestSeq + 1L
    requestSeq = next
    trackId = nextTrackId
    // Keep a display-only fallback separate from the verified current artwork.
    transitionArtwork = if (active) artwork ?: transitionArtwork else null
    transitionStartedMs = SystemClock.elapsedRealtime()
    artwork = null
    artworkTrackId = null
    artworkSeq = next
    visualizerFeatures = null
    visualizerPalette = null
    lyricsState = null
    return next
  }

  fun matches(expectedTrackId: String?, expectedSeq: Long): Boolean =
    trackId == expectedTrackId && requestSeq == expectedSeq

  /** Accepts artwork only for the current request; late results for an older track are dropped. */
  fun publishArtwork(
    bitmap: Bitmap?,
    expectedTrackId: String?,
    expectedSeq: Long,
  ) {
    if (!matches(expectedTrackId, expectedSeq)) return
    artwork = bitmap
    artworkTrackId = expectedTrackId
    artworkSeq = expectedSeq
    if (bitmap != null) transitionArtwork = null
  }

  fun finishArtworkTransition(trackId: String?, seq: Long) {
    if (!matches(trackId, seq) || artwork != null) return
    transitionArtwork = null
    bgPrimary = null
    bgSecondary = null
  }

  fun clear() {
    active = false
    upperRenderVisible = false
    hudText = null
    title = ""
    artist = ""
    isPlaying = false
    isLoading = false
    showVisualizer = false
    visualizerStyle = AudioVisualizerStyle.Blob
    playbackPositionMs = 0L
    translationMode = LyricsTranslationDisplayMode.DualLine
    onCollapse = null
    onOpenInfo = null
    visualizerFeatures = null
    visualizerPalette = null
    lyricsState = null
    bgPrimary = null
    bgSecondary = null
    transitionArtwork = null
    transitionStartedMs = 0L
    artwork = null
    artworkTrackId = null
    artworkSeq = 0L
    trackId = null
    requestSeq++
  }
}

/**
 * Shared transient seek-preview state between lower-screen DuoConsole and upper-screen video view.
 * Inactive during normal playback so the upper video surface has zero persistent overlays.
 */
internal object DuoVideoPreviewBridge {
  var active by mutableStateOf(false)
  var mediaSource by mutableStateOf<String?>(null)
  var liveSec by mutableLongStateOf(0L)
  var targetSec by mutableLongStateOf(0L)
  var deltaSec by mutableLongStateOf(0L)
  var durationSec by mutableLongStateOf(0L)
  var showDelta by mutableStateOf(true)

  fun show(
    source: String?,
    live: Int,
    target: Int,
    delta: Int,
    duration: Int,
    includeDelta: Boolean,
  ) {
    mediaSource = source
    liveSec = live.coerceAtLeast(0).toLong()
    targetSec = target.coerceAtLeast(0).toLong()
    deltaSec = delta.toLong()
    durationSec = duration.coerceAtLeast(0).toLong()
    showDelta = includeDelta
    active = true
  }

  fun clear() {
    active = false
  }
}

/**
 * Extracts two low-saturation background colors from a downscaled thumbnail so full-width upper
 * screen backgrounds stay legible and fast to compute on high-resolution FLAC artwork.
 */
internal fun extractLowSatDuoColors(bitmap: Bitmap): Pair<Color, Color>? {
  val palette = Palette.from(bitmap).resizeBitmapArea(64 * 64).maximumColorCount(12).generate()
  val primaryRgb =
    palette.getMutedColor(
      palette.getDominantColor(
        palette.getVibrantColor(0),
      ),
    )
  val secondaryRgb =
    palette.getDarkMutedColor(
      palette.getLightMutedColor(
        palette.getDarkVibrantColor(primaryRgb),
      ),
    )
  if (primaryRgb == 0 && secondaryRgb == 0) return null
  fun soften(rgb: Int, targetLightness: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(rgb, hsl)
    hsl[1] = hsl[1].coerceAtMost(0.28f)
    hsl[2] = (hsl[2] * 0.65f + targetLightness * 0.35f).coerceIn(0.22f, 0.78f)
    return Color(ColorUtils.HSLToColor(hsl))
  }
  val c1 = soften(if (primaryRgb != 0) primaryRgb else secondaryRgb, 0.56f)
  val c2 = soften(if (secondaryRgb != 0) secondaryRgb else primaryRgb, 0.68f)
  return c1 to c2
}

/**
 * Measures first-song and warm-expand latency and frame budget adherence for 2 seconds after launch.
 * Logs structured metrics under tag `mpvRx-Duo-Perf`.
 */
internal object DuoMusicPerfMonitor {
  private const val TAG = "mpvRx-Duo-Perf"
  private const val WINDOW_MS = 2_000L

  private var sessionId = 0L
  private var active = false
  private var warm = false
  private var trackLabel = ""
  private var startedAtMs = 0L
  private var firstFeedbackMs = -1L
  private var controlsReadyMs = -1L
  private var audioStartMs = -1L
  private var audioProxy = true
  private var artworkReadyMs = -1L
  private var refreshHz = 60f
  private var budgetMs = 16.67f
  private var lastFrameNanos = 0L
  private var totalFrames = 0
  private var overBudgetFrames = 0
  private var maxFrameMs = 0f

  private val frameCallback =
    object : Choreographer.FrameCallback {
      override fun doFrame(frameTimeNanos: Long) {
        if (!active) return
        val elapsed = SystemClock.elapsedRealtime() - startedAtMs
        if (lastFrameNanos > 0L) {
          val deltaMs = (frameTimeNanos - lastFrameNanos) / 1_000_000f
          totalFrames++
          if (deltaMs > maxFrameMs) maxFrameMs = deltaMs
          if (deltaMs > budgetMs * 1.25f) overBudgetFrames++
        }
        lastFrameNanos = frameTimeNanos
        if (elapsed >= WINDOW_MS) {
          finish("window_complete")
        } else {
          runCatching { Choreographer.getInstance().postFrameCallback(this) }
        }
      }
    }

  fun begin(track: String?, isWarm: Boolean, displayRefreshHz: Float = 60f) {
    if (active) finish("preempted")
    sessionId++
    active = true
    warm = isWarm
    trackLabel = track.orEmpty()
    startedAtMs = SystemClock.elapsedRealtime()
    firstFeedbackMs = 0L
    controlsReadyMs = -1L
    audioStartMs = -1L
    audioProxy = true
    artworkReadyMs = -1L
    refreshHz = displayRefreshHz.takeIf { it.isFinite() && it >= 30f } ?: 60f
    budgetMs = 1000f / refreshHz
    lastFrameNanos = 0L
    totalFrames = 0
    overBudgetFrames = 0
    maxFrameMs = 0f
    runCatching { Choreographer.getInstance().postFrameCallback(frameCallback) }
  }

  fun markControlsReady() {
    if (!active || controlsReadyMs >= 0L) return
    controlsReadyMs = SystemClock.elapsedRealtime() - startedAtMs
  }

  fun markAudioStarted(isClockProxy: Boolean = true) {
    if (!active || audioStartMs >= 0L) return
    audioStartMs = SystemClock.elapsedRealtime() - startedAtMs
    audioProxy = isClockProxy
  }

  fun markArtworkReady() {
    if (!active || artworkReadyMs >= 0L) return
    artworkReadyMs = SystemClock.elapsedRealtime() - startedAtMs
  }

  fun finish(reason: String) {
    if (!active) return
    active = false
    runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
    val overRatio = if (totalFrames > 0) (overBudgetFrames * 100f / totalFrames) else 0f
    Log.i(
      TAG,
      "session=$sessionId mode=${if (warm) "warm" else "cold"} reason=$reason " +
        "feedbackMs=$firstFeedbackMs controlsMs=$controlsReadyMs " +
        "audioMs=$audioStartMs(proxy=$audioProxy) artworkMs=$artworkReadyMs " +
        "refreshHz=${"%.1f".format(refreshHz)} maxFrameMs=${"%.1f".format(maxFrameMs)} " +
        "overBudget=${"%.1f".format(overRatio)}%($overBudgetFrames/$totalFrames) track=$trackLabel",
    )
  }
}
