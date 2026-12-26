// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import java.util.concurrent.atomic.AtomicLong

internal object DuoPolicy {
  data class Screen(val id: Int, val name: String, val width: Int, val height: Int, val usable: Boolean, val dormant: Boolean = false)

  fun lower(device: String, screens: List<Screen>): Int? {
    if (!device.contains("thor", ignoreCase = true)) return null
    val top = screens.firstOrNull { it.id == 0 && it.usable } ?: return null
    return screens.distinctBy { it.id }.singleOrNull {
      val label = it.name.lowercase().replace(Regex("[ _-]"), "")
      it.usable && it.id != top.id && (
        label in setOf("screen2", "builtin2", "内置屏幕2") ||
          (it.name == top.name && it.width != top.width && it.height != top.height)
        )
    }?.id
  }

  fun hasDormantLower(device: String, screens: List<Screen>): Boolean =
    lower(device, screens) == null && lower(device, screens.map {
      it.copy(usable = it.id == 0 || it.dormant)
    }) != null

  fun usePanel(enabled: Boolean, projection: Boolean, current: Int, lower: Int?, allowed: Boolean) =
    enabled && !projection && current == 0 && lower != null && lower != current && allowed
}

internal fun isDuoSettingsFocusRoute(route: Any?): Boolean {
  val type = route?.javaClass ?: return false
  return type.simpleName != "WatchStatsScreen" &&
    (type.name.startsWith("app.gyrolet.mpvrx.ui.preferences.") ||
      type.simpleName in setOf("SecureFolderSettingsScreen", "RemoteControlScreen", "PlayerSettingsHome"))
}

internal class DuoWakeGuard {
  companion object {
    const val WAKE_GRACE_MS = 750L
    const val WAKE_SETTLE_MS = 120L
    const val WAKE_FAILSAFE_MS = 950L
  }
  private var since: Long? = null
  fun reset() { since = null }
  fun remaining(now: Long, dormant: Boolean): Long {
    if (!dormant) {
      reset()
      return 0
    }
    val start = since ?: now.also { since = it }
    return (WAKE_GRACE_MS - (now - start)).coerceAtLeast(0)
  }
}

enum class DuoBrowseLayout { PREVIEW, CLASSIC_SPAN }

fun parseDuoBrowseLayout(raw: String?): DuoBrowseLayout =
  if (raw == "CLASSIC_SPAN") DuoBrowseLayout.CLASSIC_SPAN else DuoBrowseLayout.PREVIEW

fun resolveDuoLowerDeckState(
  lowerDeckActive: Boolean,
  bottomHeightPx: Int,
  extended: Boolean,
  splitPx: Int,
): Triple<Boolean, Boolean, Boolean> {
  val isSpanned = extended && splitPx > 0
  val inDuoLowerDeck = lowerDeckActive && bottomHeightPx > 0
  val inDuoPreviewMode = inDuoLowerDeck && !isSpanned
  return Triple(inDuoLowerDeck, isSpanned, inDuoPreviewMode)
}

data class DuoStageLoadPlan(
  val showImmediateCached: Boolean,
  val fetchFullDelayMs: Long,
  val paletteDelayMs: Long,
)

fun planDuoStageLoad(
  hasCachedBitmap: Boolean,
  hasArtworkSource: Boolean,
  hasCachedPalette: Boolean = false,
): DuoStageLoadPlan =
  DuoStageLoadPlan(
    showImmediateCached = hasCachedBitmap,
    fetchFullDelayMs = if (hasArtworkSource) 150L else 0L,
    paletteDelayMs =
      when {
        hasCachedPalette -> 0L
        hasCachedBitmap || hasArtworkSource -> 80L
        else -> 0L
      },
  )

fun isDuoStageResultFresh(activeSeq: Long, resultSeq: Long, activeId: String?, resultId: String?): Boolean =
  activeSeq == resultSeq && activeId != null && activeId == resultId

fun shouldStartEmptyStageFallback(pendingEmpty: Boolean, pagerScrolling: Boolean): Boolean =
  pendingEmpty && !pagerScrolling

data class DuoRouteFallbackMeta(
  val sectionTitle: DuoLabel,
  val emptyHeadline: DuoLabel,
  val emptySubtitle: DuoLabel = DuoLabel.NAVIGATE,
)

fun resolveDuoRouteFallback(routeSimpleName: String?, isSettingsRoute: Boolean): DuoRouteFallbackMeta? {
  if (isSettingsRoute) {
    return DuoRouteFallbackMeta(
      sectionTitle = DuoLabel.SETTINGS,
      emptyHeadline = DuoLabel.APP_SETTINGS,
      emptySubtitle = DuoLabel.CHANGE,
    )
  }
  return when (routeSimpleName) {
    "RecentlyPlayedScreen" -> DuoRouteFallbackMeta(DuoLabel.RECENT, DuoLabel.RECENT, DuoLabel.RECENT_HINT)
    "WatchStatsScreen" -> DuoRouteFallbackMeta(DuoLabel.STATS, DuoLabel.STATS, DuoLabel.STATS_HINT)
    "SnapshotScreen", "SnapshotDetailScreen" -> DuoRouteFallbackMeta(DuoLabel.SNAP, DuoLabel.SNAPS, DuoLabel.SNAP_HINT)
    "FileSystemBrowserRootScreen", "FileSystemDirectoryScreen" ->
      DuoRouteFallbackMeta(DuoLabel.FILES, DuoLabel.LOCAL, DuoLabel.FILES_HINT)
    "AudiobookLibraryScreen" -> DuoRouteFallbackMeta(DuoLabel.BOOKS, DuoLabel.BOOKS_LIBRARY)
    "NetworkStreamingScreen", "NetworkBrowserScreen", "NetworkBookmarksScreen" ->
      DuoRouteFallbackMeta(DuoLabel.STREAMS, DuoLabel.NETWORK)
    "PlaylistAddVideosScreen" -> DuoRouteFallbackMeta(DuoLabel.ADD_MEDIA, DuoLabel.CHOOSE_MEDIA)
    else -> null
  }
}

fun resolveDuoStagePageActive(
  parentActive: Boolean,
  isScrollInProgress: Boolean,
  targetPage: Int,
  currentPage: Int,
  page: Int,
  pendingPage: Int? = null,
): Boolean {
  if (!parentActive) return false
  val effectivePage = pendingPage ?: if (isScrollInProgress) targetPage else currentPage
  return effectivePage == page
}

fun shouldAutoFocusFirstItem(hasMemoryAnchor: Boolean, preferAutoFocus: Boolean): Boolean =
  !hasMemoryAnchor && preferAutoFocus

/**
 * Shared scheduling rules for hot-return restoration and idle tab warmup. Visible content
 * restoration must never wait for these; they only gate optional extra composition work.
 */
fun shouldRunTabWarmup(
  entryActive: Boolean,
  transitionInProgress: Boolean,
  pagerScrolling: Boolean,
  tabNavigationBusy: Boolean,
  contentIdle: Boolean,
  overlayOpen: Boolean,
): Boolean =
  entryActive && !transitionInProgress && !pagerScrolling && !tabNavigationBusy && contentIdle && !overlayOpen

/** Returns at most one missing page, nearest the settled page first. Cold warmup may pick any. */
fun selectWarmupPage(
  currentPage: Int,
  pageCount: Int,
  retainedPages: Set<Int>,
  includeAll: Boolean,
): Int? {
  if (pageCount <= 0) return null
  val page = currentPage.coerceIn(0, pageCount - 1)
  if (includeAll) return (0 until pageCount).firstOrNull { it !in retainedPages }
  for (distance in 1 until pageCount) {
    val left = page - distance
    if (left >= 0 && left !in retainedPages) return left
    val right = page + distance
    if (right < pageCount && right !in retainedPages) return right
  }
  return if (page !in retainedPages) page else null
}

/** Newest-first shelf selection (videos only, tie-broken by path) with a bounded working set. */
fun <T> selectNewestShelf(
  items: List<T>,
  limit: Int,
  isAudio: (T) -> Boolean,
  addedAt: (T) -> Long,
  pathOf: (T) -> String,
): List<T> {
  if (limit <= 0) return emptyList()
  val newestFirst = compareByDescending<T> { addedAt(it) }.thenBy { pathOf(it) }
  val oldestOnTop = java.util.PriorityQueue<T>(limit + 1) { a, b -> newestFirst.compare(b, a) }
  for (item in items) {
    if (isAudio(item)) continue
    oldestOnTop.add(item)
    if (oldestOnTop.size > limit) oldestOnTop.poll()
  }
  return oldestOnTop.sortedWith(newestFirst)
}

fun <T> sortNewestCaptures(items: List<T>, capturedAt: (T) -> Long): List<T> =
  items.sortedWith(compareByDescending<T> { capturedAt(it) })

fun isDerivedResultFresh(
  activeSource: Any?,
  activeRevision: Long,
  resultSource: Any?,
  resultRevision: Long,
): Boolean = activeSource == resultSource && activeRevision == resultRevision

/**
 * Toggleable lightweight return-performance trace. Disabled by default: no per-frame logging and
 * no disk writes. Stages are recorded relative to the return's monotonic start timestamp.
 */
internal class DuoReturnTrace(private val clock: () -> Long = { System.nanoTime() }) {
  var enabled: Boolean = false
  private var nextId = 0L
  private var activeId = 0L
  private var startedAt = 0L
  private val marks = ArrayList<Pair<String, Long>>()
  private val counts = LinkedHashMap<String, Int>()

  @Synchronized
  fun begin(label: String): Long {
    if (!enabled) return 0L
    val id = ++nextId
    activeId = id
    startedAt = clock()
    marks.clear()
    marks.add(label to 0L)
    return id
  }

  @Synchronized
  fun mark(stage: String) {
    if (!enabled || activeId == 0L) return
    marks.add(stage to ((clock() - startedAt).coerceAtLeast(0L) / 1_000_000L))
  }

  @Synchronized
  fun count(key: String) {
    if (!enabled) return
    counts[key] = (counts[key] ?: 0) + 1
  }

  @Synchronized
  fun snapshot(): List<String> = marks.map { (stage, ms) -> "$stage@${ms}ms" }

  @Synchronized
  fun countOf(key: String): Int = counts[key] ?: 0

  @Synchronized
  fun reset() {
    nextId = 0L
    activeId = 0L
    startedAt = 0L
    marks.clear()
    counts.clear()
  }
}

internal val DuoReturnPerformance = DuoReturnTrace()

fun duoStageToneBounds(isDarkTheme: Boolean): Pair<Float, Float> =
  if (isDarkTheme) 0.12f to 0.26f else 0.86f to 0.94f

fun shouldShowDuoProfileDashboard(isProfileEntry: Boolean, hasSummary: Boolean): Boolean =
  isProfileEntry && hasSummary

/** Physical pixels, including headroom for the cover transition. */
internal data class DuoArtworkTarget(val width: Int, val height: Int) {
  fun fits(w: Int, h: Int): Boolean = w >= width && h >= height
}

internal fun duoArtworkTarget(width: Int, height: Int): DuoArtworkTarget? {
  if (width <= 0 || height <= 0) return null
  fun pixels(edge: Int) = edge + (edge + 3) / 4
  return DuoArtworkTarget(pixels(width), pixels(height))
}

internal fun resolveVideoThumbnailTier(widthPx: Int, heightPx: Int): Int =
  when (val edge = maxOf(widthPx, heightPx)) {
    in 0..512 -> 512
    in 513..768 -> 768
    in 769..1024 -> 1024
    in 1025..1280 -> 1280
    in 1281..1536 -> 1536
    in 1537..1920 -> 1920
    in 1921..2048 -> 2048
    else -> if (edge <= 0) 512 else 4096
  }

/** UI-independent labels shared by route policy and controller hints. */
enum class DuoLabel {
  ADD_MEDIA,
  APP_SETTINGS,
  AUDIO,
  BOOKS,
  BOOKS_LIBRARY,
  CHANGE,
  CHOOSE_MEDIA,
  EDIT,
  FILES,
  FILES_HINT,
  LIKE,
  LOCAL,
  MINUTE,
  MORE,
  MUSIC_KEYS,
  NAVIGATE,
  NETWORK,
  RECENT,
  RECENT_HINT,
  SEC,
  SEEK,
  SETTINGS,
  SHOW_QUEUE,
  SNAP,
  SNAP_HINT,
  SNAPS,
  STATS,
  STATS_HINT,
  STICK,
  STICK_VOL,
  STREAMS,
  SUB,
  VIDEO_KEYS,
}

/**
 * Inputs that decide whether a playback window may keep drawing UI / sampling visuals.
 * Playback state, track identity and playback ownership are deliberately absent: visibility
 * gating must never pause audio, drop the queue or stop cast output.
 */
internal data class LidAudioWindowState(
  val lifecycleStarted: Boolean,
  val windowVisible: Boolean,
  val displayOn: Boolean,
  val interactive: Boolean,
  val keyguardLocked: Boolean,
)

internal fun shouldRenderLidAudioUi(state: LidAudioWindowState): Boolean =
  state.lifecycleStarted &&
    state.windowVisible &&
    state.displayOn &&
    state.interactive &&
    !state.keyguardLocked

/**
 * Per-window visibility state machine. Repeated identical signals are no-ops, and the
 * generation only advances on hidden -> visible so renderers are not recreated by duplicate
 * callbacks, service takeover or track changes.
 */
internal class LidAudioVisibilityGate {
  var visible: Boolean = false
    private set
  var generation: Long = 0L
    private set
  var transitions: Int = 0
    private set

  fun update(state: LidAudioWindowState): Boolean {
    val next = shouldRenderLidAudioUi(state)
    if (next != visible) {
      transitions++
      if (next) generation++
      visible = next
    }
    return visible
  }

  fun reset() {
    visible = false
    generation = 0L
    transitions = 0
  }
}

/** Duration after pausing during which a visible visualizer settles before it freezes. */
internal const val LID_AUDIO_DECAY_MS = 400L

/** Grace period at the start of an all-hidden interval that contains teardown work. */
internal const val LID_AUDIO_HIDDEN_SETTLE_MS = 2_000L

internal enum class LidAudioVisualizerPhase { STOPPED, PLAYING, DECAYING, FROZEN }

/**
 * Pure render-phase policy shared by the software and GL visualizers. Hidden/sheet-closed stops
 * immediately; pause keeps the layer visible and runs a short decay before freezing.
 */
internal fun lidAudioVisualizerPhase(
  renderVisible: Boolean,
  sheetOpen: Boolean,
  playing: Boolean,
  sincePausedMs: Long,
): LidAudioVisualizerPhase {
  if (!renderVisible || sheetOpen) return LidAudioVisualizerPhase.STOPPED
  if (playing) return LidAudioVisualizerPhase.PLAYING
  return if (sincePausedMs in 0 until LID_AUDIO_DECAY_MS) {
    LidAudioVisualizerPhase.DECAYING
  } else {
    LidAudioVisualizerPhase.FROZEN
  }
}

internal fun lidAudioVisualizerNeedsFrames(
  renderVisible: Boolean,
  sheetOpen: Boolean,
  playing: Boolean,
  sincePausedMs: Long,
): Boolean =
  when (lidAudioVisualizerPhase(renderVisible, sheetOpen, playing, sincePausedMs)) {
    LidAudioVisualizerPhase.PLAYING, LidAudioVisualizerPhase.DECAYING -> true
    LidAudioVisualizerPhase.STOPPED, LidAudioVisualizerPhase.FROZEN -> false
  }

/** Splits an all-hidden interval into teardown/settle time and the stable remainder. */
internal data class LidAudioHiddenPhase(val settlingMs: Long, val stableMs: Long)

internal fun lidAudioHiddenPhase(
  elapsedMs: Long,
  settleMs: Long = LID_AUDIO_HIDDEN_SETTLE_MS,
): LidAudioHiddenPhase {
  val elapsed = elapsedMs.coerceAtLeast(0L)
  val settle = settleMs.coerceAtLeast(0L)
  val settling = minOf(elapsed, settle)
  return LidAudioHiddenPhase(settling, elapsed - settling)
}

/**
 * The upper playback window captures only when it is the window that actually displays the
 * visualizer. Artwork takes precedence over the visualizer on the upper screen, so a consumer
 * whose display is covered by artwork must not keep audio capture alive.
 */
internal fun shouldRequestDuoUpperVisualizer(
  active: Boolean,
  renderVisible: Boolean,
  showVisualizer: Boolean,
  hasArtwork: Boolean,
  artworkPending: Boolean = false,
): Boolean = active && renderVisible && showVisualizer && !hasArtwork && !artworkPending

internal enum class LidAudioWindowKind { LOWER, UPPER }

/**
 * Optional, off-by-default counters for lid-audio verification. They are in-memory only:
 * nothing here logs per frame, touches disk, records paths or wakes the device.
 *
 * All mutating entry points take uptime millis so hidden-interval bookkeeping is exact and the
 * class stays free of Android imports (and directly testable). Counters keep counting while
 * every playback window is hidden; hiding never masks a leak. Enable, re-enable and reset all
 * rebase still-held wake locks and the hidden interval at that instant, discarding old samples
 * so disabled time is never reported.
 */
internal class LidAudioPowerCounters {
  @Volatile private var enabledFlag: Boolean = false
  val enabled: Boolean get() = enabledFlag

  private val windowVisibilityChanges = AtomicLong()
  private val globalVisibilityChanges = AtomicLong()
  private val frames = AtomicLong()
  private val glFrames = AtomicLong()
  private val syntheticFrames = AtomicLong()
  private val decayFrames = AtomicLong()
  private val realCaptureSamples = AtomicLong()
  private val progressUpdates = AtomicLong()
  private val progressLowerUpdates = AtomicLong()
  private val progressUpperUpdates = AtomicLong()
  private val volumePolls = AtomicLong()
  private val volumeEvents = AtomicLong()
  private val volumeInitialSyncs = AtomicLong()
  private val wakeLockMs = AtomicLong()
  private val externalDisplayWakeLockMs = AtomicLong()
  private val backgroundPlaybackWakeLockMs = AtomicLong()

  private data class WindowSubscriber(val windowId: String, val visible: Boolean)

  private val windowVisibility = java.util.IdentityHashMap<Any, WindowSubscriber>()
  private var anyWindowVisible = false
  private val wakeLockHeldAt = mutableMapOf<LidAudioWakeLockKind, Long>()
  private var unionWakeLockHeldAt: Long? = null

  private var hiddenStartedAt: Long? = null
  private var hiddenBaseline: Map<String, Long> = emptyMap()
  private var hiddenIntervals = 0L
  private var lastHiddenDurationMs = 0L
  private var lastHiddenDeltas: Map<String, Long> = emptyMap()

  private val incrementKeys =
    listOf(
      "windowVisibilityChanges",
      "globalVisibilityChanges",
      "frames",
      "glFrames",
      "syntheticFrames",
      "decayFrames",
      "realCaptureSamples",
      "progressUpdates",
      "progressLowerUpdates",
      "progressUpperUpdates",
      "volumePolls",
      "volumeEvents",
      "volumeInitialSyncs",
      "wakeLockMs",
      "externalDisplayWakeLockMs",
      "backgroundPlaybackWakeLockMs",
    )

  private fun incrementValuesLocked(): Map<String, Long> =
    linkedMapOf(
      "windowVisibilityChanges" to windowVisibilityChanges.get(),
      "globalVisibilityChanges" to globalVisibilityChanges.get(),
      "frames" to frames.get(),
      "glFrames" to glFrames.get(),
      "syntheticFrames" to syntheticFrames.get(),
      "decayFrames" to decayFrames.get(),
      "realCaptureSamples" to realCaptureSamples.get(),
      "progressUpdates" to progressUpdates.get(),
      "progressLowerUpdates" to progressLowerUpdates.get(),
      "progressUpperUpdates" to progressUpperUpdates.get(),
      "volumePolls" to volumePolls.get(),
      "volumeEvents" to volumeEvents.get(),
      "volumeInitialSyncs" to volumeInitialSyncs.get(),
      "wakeLockMs" to wakeLockMs.get(),
      "externalDisplayWakeLockMs" to externalDisplayWakeLockMs.get(),
      "backgroundPlaybackWakeLockMs" to backgroundPlaybackWakeLockMs.get(),
    )

  private fun zeroIncrementValues(): Map<String, Long> =
    incrementKeys.associateWithTo(linkedMapOf()) { 0L }

  private fun distinctWindowsLocked(): Set<String> = windowVisibility.values.mapTo(mutableSetOf()) { it.windowId }

  private fun visibleWindowsLocked(): Set<String> =
    windowVisibility.values.filter { it.visible }.mapTo(mutableSetOf()) { it.windowId }

  private fun allKnownWindowsHiddenLocked(): Boolean =
    windowVisibility.isNotEmpty() && windowVisibility.values.none { it.visible }

  private fun startHiddenLocked(nowMs: Long) {
    if (hiddenStartedAt != null) return
    hiddenStartedAt = nowMs
    hiddenBaseline = incrementValuesLocked()
  }

  private fun closeHiddenLocked(nowMs: Long) {
    val startedAt = hiddenStartedAt ?: return
    hiddenStartedAt = null
    val duration = (nowMs - startedAt).coerceAtLeast(0L)
    hiddenIntervals++
    lastHiddenDurationMs = duration
    val current = incrementValuesLocked()
    lastHiddenDeltas =
      incrementKeys.associateWithTo(linkedMapOf()) { key ->
        (current[key].orZero() - hiddenBaseline[key].orZero()).coerceAtLeast(0L)
      }
    hiddenBaseline = emptyMap()
  }

  private fun Long?.orZero(): Long = this ?: 0L

  private fun resetHiddenLocked(startAt: Long?) {
    hiddenStartedAt = null
    hiddenBaseline = emptyMap()
    hiddenIntervals = 0L
    lastHiddenDurationMs = 0L
    lastHiddenDeltas = emptyMap()
    if (startAt != null) startHiddenLocked(startAt)
  }

  private fun zeroCompletedCountersLocked() {
    windowVisibilityChanges.set(0L)
    globalVisibilityChanges.set(0L)
    frames.set(0L)
    glFrames.set(0L)
    syntheticFrames.set(0L)
    decayFrames.set(0L)
    realCaptureSamples.set(0L)
    progressUpdates.set(0L)
    progressLowerUpdates.set(0L)
    progressUpperUpdates.set(0L)
    volumePolls.set(0L)
    volumeEvents.set(0L)
    volumeInitialSyncs.set(0L)
    wakeLockMs.set(0L)
    externalDisplayWakeLockMs.set(0L)
    backgroundPlaybackWakeLockMs.set(0L)
  }

  private fun rebaseHeldLocksLocked(nowMs: Long) {
    val heldKinds = wakeLockHeldAt.keys.toList()
    wakeLockHeldAt.clear()
    heldKinds.forEach { kind -> wakeLockHeldAt[kind] = nowMs }
    unionWakeLockHeldAt = if (heldKinds.isEmpty()) null else nowMs
  }

  /** Enables or disables sampling. Enabling always starts a new measurement at [nowMs]. */
  fun setEnabled(
    enabled: Boolean,
    nowMs: Long,
  ) {
    synchronized(this) {
      if (enabled == enabledFlag) return
      if (enabled) {
        zeroCompletedCountersLocked()
        rebaseHeldLocksLocked(nowMs)
        resetHiddenLocked(if (allKnownWindowsHiddenLocked()) nowMs else null)
        enabledFlag = true
      } else {
        closeHiddenLocked(nowMs)
        enabledFlag = false
        resetHiddenLocked(null)
        zeroCompletedCountersLocked()
      }
    }
  }

  /**
   * Tracks visibility per subscriber token, grouped by a stable window id. The subscriber and
   * window maps are kept current even while disabled, so enabling reports live windows without
   * adding history for events that happened while sampling was off. [nowMs] is uptime millis.
   */
  fun onWindowVisibility(
    token: Any,
    visible: Boolean,
    windowId: String = token.toString(),
    nowMs: Long = 0L,
  ) {
    synchronized(this) {
      val previous = windowVisibility[token]
      if (previous?.visible == visible && previous.windowId == windowId) return
      windowVisibility[token] = WindowSubscriber(windowId, visible)
      val nextAny = windowVisibility.values.any { it.visible }
      if (enabledFlag) {
        if (previous != null || visible) windowVisibilityChanges.incrementAndGet()
        if (nextAny != anyWindowVisible) {
          globalVisibilityChanges.incrementAndGet()
          if (nextAny) closeHiddenLocked(nowMs) else startHiddenLocked(nowMs)
        }
      }
      anyWindowVisible = nextAny
    }
  }

  fun onWindowRemoved(
    token: Any,
    nowMs: Long = 0L,
  ) {
    synchronized(this) {
      val previous = windowVisibility.remove(token) ?: return
      val nextAny = windowVisibility.values.any { it.visible }
      if (enabledFlag && previous.visible && nextAny != anyWindowVisible) {
        globalVisibilityChanges.incrementAndGet()
        if (nextAny) closeHiddenLocked(nowMs) else startHiddenLocked(nowMs)
      }
      anyWindowVisible = nextAny
    }
  }

  private inline fun count(block: () -> Unit) {
    if (enabledFlag) block()
  }

  fun onFrame() = count {
        MusicTrace.hit("UI")
        frames.incrementAndGet()
    }

  fun onGlFrame() = count {
        MusicTrace.hit("GL")
        glFrames.incrementAndGet()
    }

  fun onSyntheticFrame() = count {
        MusicTrace.hit("synth")
        syntheticFrames.incrementAndGet()
    }

  fun onDecayFrame() = count {
        MusicTrace.hit("decay")
        decayFrames.incrementAndGet()
    }

  fun onRealCaptureSample() = count {
        MusicTrace.hit("samples")
        realCaptureSamples.incrementAndGet()
    }

  fun onProgressUpdate(kind: LidAudioWindowKind? = null) {
    if (!enabledFlag) return
    MusicTrace.hit(kind?.name ?: "progress")
        progressUpdates.incrementAndGet()
    when (kind) {
      LidAudioWindowKind.LOWER -> progressLowerUpdates.incrementAndGet()
      LidAudioWindowKind.UPPER -> progressUpperUpdates.incrementAndGet()
      null -> Unit
    }
  }

  fun onVolumePoll() = count { volumePolls.incrementAndGet() }

  fun onVolumeEvent() = count { volumeEvents.incrementAndGet() }

  fun onVolumeInitialSync() = count { volumeInitialSyncs.incrementAndGet() }

  /**
   * Records the start of one still-held wake-lock interval. Held locks are real OS state and
   * are tracked even while sampling is off so enabling can rebase them correctly.
   */
  fun onWakeLockAcquired(
    kind: LidAudioWakeLockKind,
    nowMs: Long,
  ) {
    synchronized(this) {
      if (!wakeLockHeldAt.containsKey(kind)) {
        if (wakeLockHeldAt.isEmpty()) unionWakeLockHeldAt = nowMs
        wakeLockHeldAt[kind] = nowMs
      }
    }
  }

  /**
   * Ends one lock-held interval. Intervals are tracked per lock kind, so overlapping external
   * display and background playback locks are both reported without double-counting either one.
   */
  fun onWakeLockReleased(
    kind: LidAudioWakeLockKind,
    nowMs: Long,
  ) {
    synchronized(this) {
      val startedAt = wakeLockHeldAt.remove(kind) ?: return
      val heldMs = (nowMs - startedAt).coerceAtLeast(0L)
      if (enabledFlag && heldMs > 0L) addWakeLock(kind, heldMs)
      if (wakeLockHeldAt.isEmpty()) {
        val unionStartedAt = unionWakeLockHeldAt
        unionWakeLockHeldAt = null
        if (enabledFlag && unionStartedAt != null) {
          val unionHeldMs = (nowMs - unionStartedAt).coerceAtLeast(0L)
          if (unionHeldMs > 0L) wakeLockMs.addAndGet(unionHeldMs)
        }
      }
    }
  }

  private fun addWakeLock(
    kind: LidAudioWakeLockKind,
    heldMs: Long,
  ) {
    when (kind) {
      LidAudioWakeLockKind.EXTERNAL_DISPLAY -> externalDisplayWakeLockMs.addAndGet(heldMs)
      LidAudioWakeLockKind.BACKGROUND_PLAYBACK -> backgroundPlaybackWakeLockMs.addAndGet(heldMs)
    }
  }

  /**
   * Returns a diagnostic snapshot. Pass uptime millis as [nowMs] to include locks and a hidden
   * interval that are still active at that instant. When sampling is off every value is zero.
   */
  fun snapshot(nowMs: Long = 0L): Map<String, Long> {
    synchronized(this) {
      if (!enabledFlag) return zeroSnapshot()
      val visibleWindowIds = visibleWindowsLocked()
      val allWindowIds = distinctWindowsLocked()
      val externalStart = wakeLockHeldAt[LidAudioWakeLockKind.EXTERNAL_DISPLAY]
      val backgroundStart = wakeLockHeldAt[LidAudioWakeLockKind.BACKGROUND_PLAYBACK]
      val externalActive = if (externalStart != null && nowMs > externalStart) nowMs - externalStart else 0L
      val backgroundActive = if (backgroundStart != null && nowMs > backgroundStart) nowMs - backgroundStart else 0L
      val unionStart = unionWakeLockHeldAt
      val unionActive = if (unionStart != null && nowMs > unionStart) nowMs - unionStart else 0L
      val result = linkedMapOf<String, Long>()
      result["visibleWindows"] = visibleWindowIds.size.toLong()
      result["anyWindowVisible"] = if (anyWindowVisible) 1L else 0L
      result["windows"] = allWindowIds.size.toLong()
      result["windowSubscribers"] = windowVisibility.size.toLong()
      result["visibleSubscribers"] = windowVisibility.values.count { it.visible }.toLong()
      result["windowIds"] = allWindowIds.size.toLong()
      result["windowVisibilityChanges"] = windowVisibilityChanges.get()
      result["globalVisibilityChanges"] = globalVisibilityChanges.get()
      result["frames"] = frames.get()
      result["glFrames"] = glFrames.get()
      result["syntheticFrames"] = syntheticFrames.get()
      result["decayFrames"] = decayFrames.get()
      result["realCaptureSamples"] = realCaptureSamples.get()
      result["progressUpdates"] = progressUpdates.get()
      result["progressLowerUpdates"] = progressLowerUpdates.get()
      result["progressUpperUpdates"] = progressUpperUpdates.get()
      result["volumePolls"] = volumePolls.get()
      result["volumeEvents"] = volumeEvents.get()
      result["volumeInitialSyncs"] = volumeInitialSyncs.get()
      result["externalDisplayWakeLockMs"] = externalDisplayWakeLockMs.get() + externalActive
      result["backgroundPlaybackWakeLockMs"] = backgroundPlaybackWakeLockMs.get() + backgroundActive
      // Sum of intervals where at least one playback wake lock was held (union, not double-counted).
      result["wakeLockMs"] = wakeLockMs.get() + unionActive

      result["hiddenIntervals"] = hiddenIntervals
      val hiddenStarted = hiddenStartedAt
      if (hiddenStarted != null) {
        val elapsed = (nowMs - hiddenStarted).coerceAtLeast(0L)
        val phase = lidAudioHiddenPhase(elapsed)
        val current = incrementValuesLocked()
        result["hiddenActive"] = 1L
        result["hiddenCurrentDurationMs"] = elapsed
        result["hiddenCurrentSettleMs"] = phase.settlingMs
        result["hiddenCurrentStableMs"] = phase.stableMs
        incrementKeys.forEach { key ->
          result["hiddenNow.$key"] = (current[key].orZero() - hiddenBaseline[key].orZero()).coerceAtLeast(0L)
        }
      } else {
        result["hiddenActive"] = 0L
        result["hiddenCurrentDurationMs"] = 0L
        result["hiddenCurrentSettleMs"] = 0L
        result["hiddenCurrentStableMs"] = 0L
      }
      val lastPhase = lidAudioHiddenPhase(lastHiddenDurationMs)
      result["lastHiddenDurationMs"] = lastHiddenDurationMs
      result["lastHiddenSettleMs"] = lastPhase.settlingMs
      result["lastHiddenStableMs"] = lastPhase.stableMs
      incrementKeys.forEach { key ->
        result["lastHidden.$key"] = lastHiddenDeltas[key] ?: 0L
      }
      return result
    }
  }

  /** Discards all samples and restarts the measurement window at [nowMs]. */
  fun reset(nowMs: Long = 0L) {
    synchronized(this) {
      zeroCompletedCountersLocked()
      rebaseHeldLocksLocked(nowMs)
      resetHiddenLocked(if (enabledFlag && allKnownWindowsHiddenLocked()) nowMs else null)
    }
  }

  private fun zeroSnapshot(): Map<String, Long> {
    val result = linkedMapOf<String, Long>()
    result["visibleWindows"] = 0L
    result["anyWindowVisible"] = 0L
    result["windows"] = 0L
    result["windowSubscribers"] = 0L
    result["visibleSubscribers"] = 0L
    result["windowIds"] = 0L
    result["windowVisibilityChanges"] = 0L
    result["globalVisibilityChanges"] = 0L
    result["frames"] = 0L
    result["glFrames"] = 0L
    result["syntheticFrames"] = 0L
    result["decayFrames"] = 0L
    result["realCaptureSamples"] = 0L
    result["progressUpdates"] = 0L
    result["progressLowerUpdates"] = 0L
    result["progressUpperUpdates"] = 0L
    result["volumePolls"] = 0L
    result["volumeEvents"] = 0L
    result["volumeInitialSyncs"] = 0L
    result["externalDisplayWakeLockMs"] = 0L
    result["backgroundPlaybackWakeLockMs"] = 0L
    result["wakeLockMs"] = 0L
    result["hiddenIntervals"] = 0L
    result["hiddenActive"] = 0L
    result["hiddenCurrentDurationMs"] = 0L
    result["hiddenCurrentSettleMs"] = 0L
    result["hiddenCurrentStableMs"] = 0L
    result["lastHiddenDurationMs"] = 0L
    result["lastHiddenSettleMs"] = 0L
    result["lastHiddenStableMs"] = 0L
    incrementKeys.forEach { key -> result["hiddenNow.$key"] = 0L }
    incrementKeys.forEach { key -> result["lastHidden.$key"] = 0L }
    return result
  }
}

internal enum class LidAudioWakeLockKind {
  EXTERNAL_DISPLAY,
  BACKGROUND_PLAYBACK,
}

internal val LidAudioPowerPerf = LidAudioPowerCounters()

internal fun lowerNeedsAudioFeatures(
    duoDeck: Boolean,
    panelVisible: Boolean,
    waveVisible: Boolean,
): Boolean = waveVisible || (!duoDeck && panelVisible)

/** Local cover timestamp is independent of requested pixels and playback history. */
internal fun videoCoverTimeUs(durationMs: Long, percent: Float): Long {
  if (durationMs <= 0L) return 0L
  val safeEndMs = (durationMs - 100L).coerceAtLeast(0L)
  val fraction = if (percent.isFinite()) percent.coerceIn(0f, 100f) / 100.0 else 0.0
  return (minOf(durationMs * fraction, safeEndMs.toDouble()) * 1000.0).toLong()
}

internal fun stageResumeSeconds(durationMs: Long, fraction: Float): Long? {
  if (durationMs <= 0L || !fraction.isFinite() || fraction <= 0f || fraction >= 1f) return null
  val seconds = durationMs / 1000L
  return kotlin.math.round(seconds * fraction.toDouble()).toLong().takeIf { it in 1 until seconds }
}
