package app.gyrolet.mpvrx.ui.player

import app.gyrolet.mpvrx.ui.browser.filesystem.DirectoryLoadSequence
import app.gyrolet.mpvrx.ui.browser.filesystem.DirectoryPlaybackIndex
import app.gyrolet.mpvrx.ui.browser.filesystem.DirectoryPlaybackIndex.Decision
import app.gyrolet.mpvrx.ui.browser.filesystem.collectDirectoryChanges
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import app.gyrolet.mpvrx.ui.player.DuoKey.*
import app.gyrolet.mpvrx.ui.player.DuoPolicy.Screen

private fun checkSpan() {
  val normal = DuoViewport(1240,1080,false)
  check(normal.split == 0 && normal.documentHeight == 1080 && normal.aperture(1920,1080) == null)
  val thor = DuoViewport(1240,1080,true)
  check(thor.split == 1240 && thor.documentHeight == 2320)
  val actual = requireNotNull(thor.aperture(1920,1080))
  check(actual.left == 420f && actual.edge == 1080 && actual.top == 0f)
  check(actual.contains(420f,0f) && !actual.contains(419f,400f) && !actual.contains(1500f,500f))
  check(!actual.contains(1000f,1080f))
  check(thor.aperture(0,0) == null && DuoViewport(0,100,true).aperture(1920,1080) == null)
  var checks = 0
  for ((topWidth,topHeight) in listOf(1920 to 1080,1280 to 720, 1271 to 715,1080 to 1920)) {
    for ((w,h) in listOf(1240 to 1080,826 to 720,722 to 629,1060 to 640)) {
      val page = DuoViewport(w,h,true)
      val region = requireNotNull(page.aperture(topWidth,topHeight))
      check(region.left * 2 + region.edge == topWidth.toFloat())
      check(region.top + region.edge == topHeight.toFloat())
      check(kotlin.math.abs(region.documentY(topHeight.toFloat()) - page.split) < .001f)
      check(page.documentHeight - page.split == h)
      repeat(101) {
        val offset = it * w / 101f
        val raw = offset * region.scale
        check(kotlin.math.abs(region.documentX(region.left + raw) - offset) < .001f)
        check(kotlin.math.abs(region.documentY(region.top + raw) - offset) < .001f)
        checks++
      }
    }
  }
  println("PASS: viewport continuity, centered aperture and gutters, local fallback, $checks coordinate round trips")
}

private fun checkLidAudioPowerPolicy() {
  val hidden =
    LidAudioWindowState(
      lifecycleStarted = true,
      windowVisible = false,
      displayOn = false,
      interactive = false,
      keyguardLocked = true,
    )
  val visible =
    hidden.copy(
      windowVisible = true,
      displayOn = true,
      interactive = true,
      keyguardLocked = false,
    )

  // Both screens invisible: neither window may render or sample.
  val upper = LidAudioVisibilityGate()
  val lower = LidAudioVisibilityGate()
  check(!upper.update(hidden))
  check(!lower.update(hidden))
  check(upper.transitions == 0 && lower.transitions == 0 && upper.generation == 0L)

  // Single screen: only the visible window renders; the other stays stopped.
  check(upper.update(visible))
  check(!lower.update(hidden))
  check(upper.generation == 1L && lower.generation == 0L)

  // Lifecycle/display/interactive/keyguard each independently block rendering.
  check(!shouldRenderLidAudioUi(visible.copy(lifecycleStarted = false)))
  check(!shouldRenderLidAudioUi(visible.copy(displayOn = false)))
  check(!shouldRenderLidAudioUi(visible.copy(interactive = false)))
  check(!shouldRenderLidAudioUi(visible.copy(keyguardLocked = true)))

  // Rapid lid open/close: every signal transition is applied once, not twice.
  val rapid = LidAudioVisibilityGate()
  repeat(4) {
    check(rapid.update(visible))
    check(!rapid.update(hidden))
  }
  check(rapid.transitions == 8 && rapid.generation == 4L && !rapid.visible)

  // Service takeover / duplicate callbacks / track changes only repeat visibility state:
  // no new renderer generation and no extra transitions.
  check(rapid.update(visible))
  val generation = rapid.generation
  val transitions = rapid.transitions
  repeat(5) {
    check(rapid.update(visible))
    check(rapid.generation == generation && rapid.transitions == transitions)
  }

  // Screen-off track change and pause do not depend on playback or track identity:
  // the gate stays hidden while the window is invisible and unchanged on duplicate signals.
  val screenOff = hidden.copy(lifecycleStarted = true, windowVisible = false, displayOn = false)
  check(!rapid.update(screenOff))
  val pausedGeneration = rapid.generation
  check(!rapid.update(screenOff))
  check(rapid.generation == pausedGeneration && rapid.transitions == transitions + 1)
  check(rapid.update(visible))
  check(rapid.generation == pausedGeneration + 1)

  // Projection exception: the external display disables the Duo lower panel in DuoPolicy and
  // local UI gating never touches mpv audio/video output. A cast session does not force a
  // hidden local window to render.
  check(!DuoPolicy.usePanel(enabled = true, projection = true, current = 0, lower = 2, allowed = true))
  check(DuoPolicy.usePanel(enabled = true, projection = false, current = 0, lower = 2, allowed = true))
  check(!rapid.update(screenOff))

  // Pure visualizer phase policy: hidden/covered stops immediately, pause keeps the layer visible
  // for a finite decay window and then freezes; resuming goes straight back to PLAYING.
  check(lidAudioVisualizerPhase(renderVisible = false, sheetOpen = false, playing = true, sincePausedMs = 0) ==
    LidAudioVisualizerPhase.STOPPED)
  check(lidAudioVisualizerPhase(renderVisible = true, sheetOpen = true, playing = true, sincePausedMs = 0) ==
    LidAudioVisualizerPhase.STOPPED)
  check(lidAudioVisualizerPhase(renderVisible = true, sheetOpen = false, playing = true, sincePausedMs = 999) ==
    LidAudioVisualizerPhase.PLAYING)
  check(lidAudioVisualizerPhase(renderVisible = true, sheetOpen = false, playing = false, sincePausedMs = 0) ==
    LidAudioVisualizerPhase.DECAYING)
  check(lidAudioVisualizerPhase(renderVisible = true, sheetOpen = false, playing = false,
    sincePausedMs = LID_AUDIO_DECAY_MS - 1) == LidAudioVisualizerPhase.DECAYING)
  check(lidAudioVisualizerPhase(renderVisible = true, sheetOpen = false, playing = false,
    sincePausedMs = LID_AUDIO_DECAY_MS) == LidAudioVisualizerPhase.FROZEN)
  check(lidAudioVisualizerNeedsFrames(true, false, true, 0))
  check(lidAudioVisualizerNeedsFrames(true, false, false, 0))
  check(!lidAudioVisualizerNeedsFrames(true, false, false, LID_AUDIO_DECAY_MS))
  check(!lidAudioVisualizerNeedsFrames(false, false, true, 0))
  check(!lidAudioVisualizerNeedsFrames(true, true, true, 0))
  check(shouldRequestDuoUpperVisualizer(active = true, renderVisible = true, showVisualizer = true,
    hasArtwork = false))
  check(!shouldRequestDuoUpperVisualizer(active = true, renderVisible = true, showVisualizer = true,
    hasArtwork = true))
  check(!shouldRequestDuoUpperVisualizer(active = true, renderVisible = false, showVisualizer = true,
    hasArtwork = false))
  check(!shouldRequestDuoUpperVisualizer(active = true, renderVisible = true, showVisualizer = false,
    hasArtwork = false))
  check(!shouldRequestDuoUpperVisualizer(active = false, renderVisible = true, showVisualizer = true,
    hasArtwork = false))
  check(lidAudioHiddenPhase(0) == LidAudioHiddenPhase(0, 0))
  check(lidAudioHiddenPhase(500) == LidAudioHiddenPhase(500, 0))
  check(lidAudioHiddenPhase(2_000) == LidAudioHiddenPhase(2_000, 0))
  check(lidAudioHiddenPhase(2_500) == LidAudioHiddenPhase(2_000, 500))

  // Optional counters: silent while disabled, in-memory only, resettable.
  val counters = LidAudioPowerCounters()
  counters.onWindowVisibility("upper-a", true, windowId = "upper-window", nowMs = 100L)
  counters.onWindowVisibility("upper-b", true, windowId = "upper-window", nowMs = 100L)
  counters.onFrame()
  counters.onRealCaptureSample()
  counters.onWakeLockAcquired(LidAudioWakeLockKind.EXTERNAL_DISPLAY, 1_000L)
  check(counters.snapshot(1_500L).values.all { it == 0L })

  // Enabling always starts a fresh measurement at that instant. It reports live windows and
  // subscribers (two subscribers in one window count as one window) without replaying history.
  counters.setEnabled(true, 1_500L)
  val enabledAtStart = counters.snapshot(1_500L)
  check(enabledAtStart.getValue("windows") == 1L)
  check(enabledAtStart.getValue("visibleWindows") == 1L)
  check(enabledAtStart.getValue("windowSubscribers") == 2L)
  check(enabledAtStart.getValue("visibleSubscribers") == 2L)
  check(enabledAtStart.getValue("windowVisibilityChanges") == 0L)
  check(enabledAtStart.getValue("frames") == 0L)
  check(enabledAtStart.getValue("realCaptureSamples") == 0L)
  check(enabledAtStart.getValue("externalDisplayWakeLockMs") == 0L)
  // A lock acquired while sampling was off is rebased to the enable instant.
  val enabledMidLock = counters.snapshot(1_700L)
  check(enabledMidLock.getValue("externalDisplayWakeLockMs") == 200L)
  check(enabledMidLock.getValue("wakeLockMs") == 200L)

  // Opening the second window makes two visible windows; hiding one subscriber of the upper
  // window does not hide that window while another subscriber is still visible.
  counters.onWindowVisibility("lower", true, windowId = "lower-window", nowMs = 1_800L)
  counters.onWindowVisibility("upper-a", false, windowId = "upper-window", nowMs = 1_900L)
  val oneSubscriberHidden = counters.snapshot(1_900L)
  check(oneSubscriberHidden.getValue("windows") == 2L)
  check(oneSubscriberHidden.getValue("visibleWindows") == 2L)
  check(oneSubscriberHidden.getValue("windowSubscribers") == 3L)
  check(oneSubscriberHidden.getValue("visibleSubscribers") == 2L)
  counters.onWindowVisibility("upper-b", false, windowId = "upper-window", nowMs = 2_000L)
  val oneWindowVisible = counters.snapshot(2_000L)
  check(oneWindowVisible.getValue("visibleWindows") == 1L)
  check(oneWindowVisible.getValue("visibleSubscribers") == 1L)
  counters.onWindowVisibility("lower", false, windowId = "lower-window", nowMs = 2_000L)
  val noneVisible = counters.snapshot(2_000L)
  check(noneVisible.getValue("visibleWindows") == 0L)
  check(noneVisible.getValue("anyWindowVisible") == 0L)
  check(noneVisible.getValue("windowVisibilityChanges") == 4L)
  check(noneVisible.getValue("globalVisibilityChanges") == 1L)
  check(noneVisible.getValue("hiddenActive") == 1L)
  check(noneVisible.getValue("hiddenCurrentDurationMs") == 0L)

  // Hidden work keeps counting. The first hidden interval is still in its teardown/settle phase
  // at 2.6s, and the live deltas are visible before any resume happens.
  counters.onFrame()
  counters.onFrame()
  counters.onGlFrame()
  counters.onProgressUpdate(LidAudioWindowKind.LOWER)
  counters.onProgressUpdate(LidAudioWindowKind.UPPER)
  counters.onVolumePoll()
  counters.onVolumeEvent()
  counters.onVolumeInitialSync()
  val duringHidden = counters.snapshot(2_600L)
  check(duringHidden.getValue("hiddenActive") == 1L)
  check(duringHidden.getValue("hiddenCurrentDurationMs") == 600L)
  check(duringHidden.getValue("hiddenCurrentSettleMs") == 600L)
  check(duringHidden.getValue("hiddenCurrentStableMs") == 0L)
  check(duringHidden.getValue("hiddenNow.frames") == 2L)
  check(duringHidden.getValue("hiddenNow.glFrames") == 1L)
  check(duringHidden.getValue("hiddenNow.progressLowerUpdates") == 1L)
  check(duringHidden.getValue("hiddenNow.progressUpperUpdates") == 1L)
  check(duringHidden.getValue("hiddenNow.volumePolls") == 1L)
  check(duringHidden.getValue("hiddenNow.volumeEvents") == 1L)
  check(duringHidden.getValue("hiddenNow.volumeInitialSyncs") == 1L)

  // Resuming one window closes the interval and saves its duration and increments.
  counters.onWindowVisibility("lower", true, windowId = "lower-window", nowMs = 3_000L)
  val afterFirstHidden = counters.snapshot(3_000L)
  check(afterFirstHidden.getValue("hiddenActive") == 0L)
  check(afterFirstHidden.getValue("hiddenIntervals") == 1L)
  check(afterFirstHidden.getValue("lastHiddenDurationMs") == 1_000L)
  check(afterFirstHidden.getValue("lastHiddenSettleMs") == 1_000L)
  check(afterFirstHidden.getValue("lastHiddenStableMs") == 0L)
  check(afterFirstHidden.getValue("lastHidden.frames") == 2L)
  check(afterFirstHidden.getValue("lastHidden.glFrames") == 1L)
  check(afterFirstHidden.getValue("lastHidden.progressLowerUpdates") == 1L)
  check(afterFirstHidden.getValue("lastHidden.progressUpperUpdates") == 1L)
  check(afterFirstHidden.getValue("lastHidden.volumePolls") == 1L)
  check(afterFirstHidden.getValue("lastHidden.volumeEvents") == 1L)
  check(afterFirstHidden.getValue("lastHidden.volumeInitialSyncs") == 1L)

  // A second hidden interval crosses the 2s settle boundary: 2.5s = 2.0s settling + 0.5s stable.
  counters.onWindowVisibility("lower", false, windowId = "lower-window", nowMs = 3_500L)
  counters.onWindowVisibility("lower", true, windowId = "lower-window", nowMs = 6_000L)
  val afterSecondHidden = counters.snapshot(6_000L)
  check(afterSecondHidden.getValue("hiddenIntervals") == 2L)
  check(afterSecondHidden.getValue("lastHiddenDurationMs") == 2_500L)
  check(afterSecondHidden.getValue("lastHiddenSettleMs") == 2_000L)
  check(afterSecondHidden.getValue("lastHiddenStableMs") == 500L)
  check(afterSecondHidden.getValue("lastHidden.frames") == 0L)

  // Capture/synthesis/decay and UI updates stay separate totals.
  counters.onFrame()
  counters.onSyntheticFrame()
  counters.onSyntheticFrame()
  counters.onDecayFrame()
  counters.onRealCaptureSample()
  counters.onRealCaptureSample()
  counters.onProgressUpdate()
  counters.onVolumePoll()
  val counted = counters.snapshot(6_000L)
  check(counted.getValue("frames") == 3L)
  check(counted.getValue("glFrames") == 1L)
  check(counted.getValue("syntheticFrames") == 2L)
  check(counted.getValue("decayFrames") == 1L)
  check(counted.getValue("realCaptureSamples") == 2L)
  check(counted.getValue("progressUpdates") == 3L)
  check(counted.getValue("progressLowerUpdates") == 1L)
  check(counted.getValue("progressUpperUpdates") == 1L)
  check(counted.getValue("volumePolls") == 2L)
  check(counted.getValue("volumeEvents") == 1L)
  check(counted.getValue("volumeInitialSyncs") == 1L)

  // Overlapping wake-lock kinds are kept per kind while wakeLockMs is the union of held time.
  counters.onWakeLockAcquired(LidAudioWakeLockKind.BACKGROUND_PLAYBACK, 2_500L)
  val bothHeld = counters.snapshot(3_000L)
  check(bothHeld.getValue("externalDisplayWakeLockMs") == 1_500L)
  check(bothHeld.getValue("backgroundPlaybackWakeLockMs") == 500L)
  check(bothHeld.getValue("wakeLockMs") == 1_500L)
  counters.onWakeLockReleased(LidAudioWakeLockKind.EXTERNAL_DISPLAY, 3_200L)
  val oneHeld = counters.snapshot(3_200L)
  check(oneHeld.getValue("externalDisplayWakeLockMs") == 1_700L)
  check(oneHeld.getValue("backgroundPlaybackWakeLockMs") == 700L)
  check(oneHeld.getValue("wakeLockMs") == 1_700L)
  counters.onWakeLockReleased(LidAudioWakeLockKind.BACKGROUND_PLAYBACK, 3_400L)
  counters.onWakeLockReleased(LidAudioWakeLockKind.BACKGROUND_PLAYBACK, 3_500L)
  val released = counters.snapshot(3_500L)
  check(released.getValue("externalDisplayWakeLockMs") == 1_700L)
  check(released.getValue("backgroundPlaybackWakeLockMs") == 900L)
  check(released.getValue("wakeLockMs") == 1_900L)

  // Duplicate acquires do not start a second interval, and active time is added on read.
  counters.onWakeLockAcquired(LidAudioWakeLockKind.EXTERNAL_DISPLAY, 3_600L)
  counters.onWakeLockAcquired(LidAudioWakeLockKind.EXTERNAL_DISPLAY, 3_700L)
  counters.onWakeLockAcquired(LidAudioWakeLockKind.BACKGROUND_PLAYBACK, 3_700L)
  val heldAgain = counters.snapshot(4_000L)
  check(heldAgain.getValue("externalDisplayWakeLockMs") == 2_100L)
  check(heldAgain.getValue("backgroundPlaybackWakeLockMs") == 1_200L)
  check(heldAgain.getValue("wakeLockMs") == 2_300L)

  // Reset at t=200 keeps both still-held locks and the union: from 200 to 350 A contributes
  // 100ms (200..300), B contributes 100ms (250..350), and their union is 150ms (200..350).
  val held = LidAudioPowerCounters()
  held.setEnabled(true, 0L)
  held.onWindowVisibility("main", true, windowId = "main-window", nowMs = 0L)
  held.onWakeLockAcquired(LidAudioWakeLockKind.EXTERNAL_DISPLAY, 100L)
  held.onFrame()
  held.reset(200L)
  held.onWakeLockAcquired(LidAudioWakeLockKind.BACKGROUND_PLAYBACK, 250L)
  held.onWakeLockReleased(LidAudioWakeLockKind.EXTERNAL_DISPLAY, 300L)
  val resetHeld = held.snapshot(350L)
  check(resetHeld.getValue("externalDisplayWakeLockMs") == 100L)
  check(resetHeld.getValue("backgroundPlaybackWakeLockMs") == 100L)
  check(resetHeld.getValue("wakeLockMs") == 150L)
  check(resetHeld.getValue("frames") == 0L)

  // Disabling discards samples and ignores work while off; re-enabling starts clean at that
  // instant but keeps the real still-held lock, rebased to the re-enable time.
  val toggled = LidAudioPowerCounters()
  toggled.setEnabled(true, 0L)
  toggled.onWindowVisibility("main", true, windowId = "main-window", nowMs = 0L)
  toggled.onWakeLockAcquired(LidAudioWakeLockKind.BACKGROUND_PLAYBACK, 100L)
  toggled.onFrame()
  toggled.setEnabled(false, 200L)
  toggled.onFrame()
  toggled.onRealCaptureSample()
  check(toggled.snapshot(300L).values.all { it == 0L })
  toggled.setEnabled(true, 500L)
  val reenabled = toggled.snapshot(600L)
  check(reenabled.getValue("frames") == 0L)
  check(reenabled.getValue("realCaptureSamples") == 0L)
  check(reenabled.getValue("backgroundPlaybackWakeLockMs") == 100L)
  check(reenabled.getValue("wakeLockMs") == 100L)
  check(reenabled.getValue("windows") == 1L)
  check(reenabled.getValue("visibleWindows") == 1L)

  // Enabling while already hidden starts a new hidden interval at the enable instant, not at the
  // earlier callbacks that happened while sampling was off.
  val hiddenOnEnable = LidAudioPowerCounters()
  hiddenOnEnable.onWindowVisibility("main", false, windowId = "main-window", nowMs = 0L)
  hiddenOnEnable.setEnabled(true, 1_000L)
  val hiddenLive = hiddenOnEnable.snapshot(1_500L)
  check(hiddenLive.getValue("hiddenActive") == 1L)
  check(hiddenLive.getValue("hiddenCurrentDurationMs") == 500L)
  check(hiddenLive.getValue("hiddenCurrentSettleMs") == 500L)
  check(hiddenLive.getValue("hiddenCurrentStableMs") == 0L)
  hiddenOnEnable.onFrame()
  hiddenOnEnable.onWindowVisibility("main", true, windowId = "main-window", nowMs = 3_500L)
  val hiddenClosed = hiddenOnEnable.snapshot(3_500L)
  check(hiddenClosed.getValue("lastHiddenDurationMs") == 2_500L)
  check(hiddenClosed.getValue("lastHiddenSettleMs") == 2_000L)
  check(hiddenClosed.getValue("lastHiddenStableMs") == 500L)
  check(hiddenClosed.getValue("lastHidden.frames") == 1L)
  hiddenOnEnable.reset()
  check(hiddenOnEnable.snapshot(4_000L).getValue("frames") == 0L)

  println("v0.2.17 lid audio power policy PASS")
}

private fun checkModalBack() {
  val visibility = mutableListOf<Boolean>()
  val modals = DuoModals { visibility.add(it) }
  check(!modals.back())
  var result = ""
  val sheet = modals.push { result += "sheet" }
  val menu = modals.push { result += "menu" }
  check(modals.back() && result == "menu")
  menu()
  check(visibility.last() && modals.back() && result == "menusheet")
  val locked = modals.push {}
  check(modals.back() && result == "menusheet")
  sheet()
  sheet()
  check(modals.active && visibility.last())
  locked()
  check(!visibility.last() && !modals.active && !modals.back())
  println("PASS: modal priority, blocked back, out-of-order disposal and scrim lifetime")
}

private fun checkModalKeyRouting() {
  val visibility = mutableListOf<Boolean>()
  val modals = DuoModals { visibility.add(it) }
  val events = mutableListOf<String>()
  val base =
    modals.push(
      onKey = { key, _, _ ->
        events += "base:$key"
        false
      },
      dismiss = { events += "baseBack" },
    )
  val top =
    modals.push(
      onKey = { key, down, repeat ->
        events += "top:$key:$down:$repeat"
        when {
          key == DuoKey.BACK -> false
          key == DuoKey.OK && down && !repeat -> {
            events += "confirm"
            true
          }
          key == DuoKey.DOWN && down && !repeat -> true
          else -> true
        }
      },
      dismiss = { events += "topBack" },
    )
  check(modals.key(DuoKey.DOWN, true, false))
  check(events == listOf("top:DOWN:true:false"))
  check(modals.key(DuoKey.OK, true, true))
  check(events.last() == "top:OK:true:true" && "confirm" !in events)
  check(modals.key(DuoKey.OK, true, false))
  check(events.last() == "confirm")
  // Back is offered to the top handler first; when it declines, the generic single close runs
  // and the lower layer's handler is still never called.
  check(!modals.key(DuoKey.BACK, true, false))
  check(modals.back())
  check(events.last() == "topBack")
  check(events.none { it.startsWith("base:") })
  top()
  check(!modals.key(DuoKey.OK, true, false))
  check(events.last() == "base:OK")
  check(modals.back())
  check(events.last() == "baseBack")
  base()
  check(!modals.active && !visibility.last())
  println("PASS: top modal key routing, repeats, B fallthrough and out-of-order disposal")
}

private fun checkDirectoryLoading() = runBlocking {
  val sequence = DirectoryLoadSequence()
  val old = sequence.begin()
  val current = sequence.begin()
  check(current > old && sequence.get() == current)
  check(!sequence.shouldShowLoading("/music", "/music"))
  check(sequence.shouldShowLoading("/music", null))
  var loading = true
  val ready = CompletableDeferred<Unit>()
  sequence.finish(old) { error("stale load closed the current spinner") }
  var refreshes = 0
  val waiting = CompletableDeferred<Unit>()
  val started = System.nanoTime()
  val job = launch {
    flow { repeat(100) { emit(it) } }.collectDirectoryChanges {
      waiting.complete(Unit)
      ready.await()
      check(!loading)
      refreshes++
    }
  }
  withTimeout(5000L) {
    waiting.await()
    check(System.nanoTime() - started >= 700_000_000L && refreshes == 0)
    check(loading)
    val failed = runCatching {
      try {
        throw IllegalStateException("simulated scan failure")
      } finally {
        sequence.finish(current) {
          loading = false
          ready.complete(Unit)
        }
      }
    }
    check(failed.isFailure)
    job.join()
  }
  check(!loading && refreshes in 1..2)
  check(shouldRequestDuoUpperVisualizer(true, true, true, false))
  check(!shouldRequestDuoUpperVisualizer(true, true, true, false, artworkPending = true))
  check(!shouldRequestDuoUpperVisualizer(true, false, true, false, artworkPending = false))
  println("PASS v0.2.18 listing ownership, conflation, readiness and artwork grace")
}

fun main() {
    check(videoCoverTimeUs(90_000L, 33f) == 29_700_000L)
    check(videoCoverTimeUs(90_000L, 100f) == 89_900_000L)
    check(videoCoverTimeUs(60_000L, 12.5f) == 7_500_000L)
    check(videoCoverTimeUs(50L, 90f) == 0L)
    check(videoCoverTimeUs(0L, 33f) == 0L)
    check(videoCoverTimeUs(10_000L, Float.NaN) == 0L)
    check(stageResumeSeconds(1_200_000L, 0.63f) == 756L)
    check(stageResumeSeconds(7_200_000L, 0.75f) == 5400L)
    check(stageResumeSeconds(0L, 0.5f) == null)
    check(stageResumeSeconds(5_000L, 1f) == null)
    check(stageResumeSeconds(5_000L, Float.NaN) == null)
    val listing = listOf("video")
    val index = DirectoryPlaybackIndex(listing, setOf("path", "uri", "zip"))
    check(DirectoryPlaybackIndex.classify(listing, index, "music") == Decision.SKIP)
    check(DirectoryPlaybackIndex.classify(listing, null, "music") == Decision.STALE)
    check(DirectoryPlaybackIndex.classify(listing.toMutableList(), index, "music") == Decision.STALE)
    check(DirectoryPlaybackIndex.classify(listing, index, " ") == Decision.BULK)
    check(DirectoryPlaybackIndex.classify(emptyList<String>(), index, "music") == Decision.EMPTY)
    for (key in listOf("path", "uri", "zip")) {
        check(DirectoryPlaybackIndex.classify(listing, index, key) == Decision.MATCH)
    }
    check(!lowerNeedsAudioFeatures(true, true, false))
    check(lowerNeedsAudioFeatures(true, false, true))
    check(lowerNeedsAudioFeatures(false, true, false))
    check(!lowerNeedsAudioFeatures(false, false, false))
    fun idle(uri: String, active: Long = 1L, work: Boolean = false, plain: Boolean = true) =
        canIdleMusicTimeline(uri, uri, true, plain, 1L, active, work)
    check(idle("/storage/song") && idle("content://media/audio/42") && idle("file:///local"))
    check(!idle("https://example.org/song") && !idle("content://cloud/audio/42"))
    check(!idle("/a", active = 2L) && !idle("/a", work = true) && !idle("/a", plain = false))
    check(!canIdleMusicTimeline("/a", "/a", false, true, 1L, 1L, false))
    check(!canIdleMusicTimeline("/a", "https://example.org", true, true, 1L, 1L, false))
    val top = Any()
    val bottom = Any()
    val owner = Any()
    var timestamp = 100L
    MusicTrace.reset({ timestamp }) { MusicStamp(timestamp, timestamp, timestamp, 0) }
    MusicLid.window(top, owner, LidAudioWindowKind.UPPER, false)
    check(!MusicLid.hidden.value)
    MusicLid.window(bottom, Any(), LidAudioWindowKind.LOWER, false)
    check(!MusicLid.hidden.value)
    MusicLid.window(bottom, owner, LidAudioWindowKind.LOWER, false)
    check(MusicLid.hidden.value)
    MusicTrace.hit("poll")
    timestamp += 2000
    MusicTrace.hit("FFT")
    timestamp++
    MusicLid.window(top, owner, LidAudioWindowKind.UPPER, true)
    check(!MusicLid.hidden.value)
    check("poll=1/0" in MusicTrace.summary() && "FFT=0/1" in MusicTrace.summary())
    MusicLid.window(top, owner, LidAudioWindowKind.UPPER, false)
    MusicLid.window(bottom, owner, LidAudioWindowKind.LOWER, null)
    check(!MusicLid.hidden.value && "Insufficient" in MusicTrace.summary())
    MusicLid.window(top, owner, LidAudioWindowKind.UPPER, null)
    MusicTrace.reset()

  checkDirectoryLoading()
  checkLidAudioPowerPolicy()
  checkDuoPreviewPolicy()
  checkDuoStageScopePolicy()
  checkDuoStageThemePolicy()
  checkDuoSeekInputPolicy()
  checkMusicAndWake()
  check(duoHandoffFadeTarget(2L, 1L) == DuoFadeTarget.FADE_OUT_EXITING)
  check(duoHandoffFadeTarget(1L, 2L) == DuoFadeTarget.FADE_IN_INCOMING)
  check(duoHandoffFadeTarget(2L, 2L) == DuoFadeTarget.FADE_IN_INCOMING)
  check(duoLowerOverlayTopInsetPx(2320, 1240, 1080) == 1240)
  check(duoLowerOverlayTopInsetPx(1080, 1240, 1080) == 0)
  check(duoLowerOverlayTopInsetPx(1096, 1240, 1080) == 0)
  check(duoLowerOverlayTopInsetPx(2200, 1240, 1080) == 1120)
  check(duoLowerOverlayTopInsetPx(2500, 1240, 1080) == 1240)
  check(duoLowerOverlayTopInsetPx(2320, 0, 0) == 0)
  println("v0.1.10 window order and lower overlay limits PASS")
  run {
    val a = DuoBounds(10f, 20f, 100f, 90f)
    val b = a.copy(y = 300f)
    val items = listOf(DuoItemSnapshot("b", a), DuoItemSnapshot("a", b))
    check(resolveRememberedDuoItem(items, DuoFocusAnchor("a", a)) == 1)
    check(resolveRememberedDuoItem(items, DuoFocusAnchor("gone", a)) == -1)
    check(resolveRememberedDuoItem(items, null) == -1)
    val geometric = DuoFocusAnchor(null, a)
    check(resolveRememberedDuoItem(items, geometric) == -1)
    check(resolveRememberedDuoItem(listOf(DuoItemSnapshot(null, a.copy(x = 12f))), geometric) == 0)
    check(resolveRememberedDuoItem(listOf(DuoItemSnapshot(null, b)), geometric) == -1)
    check(resolveRememberedDuoItem(listOf(DuoItemSnapshot(null, a.copy(width = 200f))), geometric) == -1)
    check(duoUpperCenterBottomPaddingPx(0f, 2020f, 1080) == 940)
    check(duoUpperCenterBottomPaddingPx(120f, 1800f, 1080) == 720)
    check(duoUpperCenterBottomPaddingPx(0f, 1080f, 1080) == 0)
    check(duoUpperCenterBottomPaddingPx(1080f, 2020f, 1080) == 0)
    check(duoUpperCenterBottomPaddingPx(1020f, 2020f, 1080, 120) == 0)
    check(app.gyrolet.mpvrx.utils.permission.allFilesAccessIntents("test") == listOf(
      "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION" to "package:test",
      "android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION" to null,
      "android.settings.APPLICATION_DETAILS_SETTINGS" to "package:test",
    ))
    println("v0.1.9 focus memory, upper center and settings fallback PASS")
  }
  check(segmentTarget(DuoKey.PREV, 0, 2) == 0)
  check(segmentTarget(DuoKey.NEXT, 0, 2) == 1)
  check(segmentTarget(DuoKey.NEXT, 1, 2) == 1)
  check(segmentTarget(DuoKey.PREV, 1, 2) == 0)
  check(segmentTarget(DuoKey.NEXT, 0, 0) == 0)
  for (key in listOf(DuoKey.PREV, DuoKey.NEXT, DuoKey.TAB_LEFT, DuoKey.TAB_RIGHT)) {
    check(!key.allowDefaultFocus())
  }
  check(DuoKey.UP.allowDefaultFocus() && DuoKey.OK.allowDefaultFocus())
  println("PASS: secondary segment bounds and shoulder focus guard")
  checkModalBack()
  checkModalKeyRouting()
  checkSpan()
  val default = Screen(0, "Built-in", 1920, 1080, true)
  val lower = Screen(4, "Screen-2", 1080, 1240, true)
  val hdmi = Screen(8, "HDMI", 1920, 1080, true)
  val all = listOf(default, hdmi, lower, lower)
  check(DuoPolicy.lower("AYN Thor", all) == 4)
  check(DuoPolicy.lower("AYN Thor", all.reversed()) == 4)
  check(DuoPolicy.lower("Phone", all) == null)
  check(DuoPolicy.lower("Thor", listOf(default, hdmi)) == null)
  check(DuoPolicy.lower("Thor", listOf(default, default.copy(id = 1))) == null)
  check(DuoPolicy.lower("THOR", listOf(default, lower.copy(name = default.name))) == 4)
  check(DuoPolicy.lower("Thor", listOf(default, lower.copy(usable = false))) == null)
  check(DuoPolicy.lower("Thor", all + lower.copy(id = 9)) == null)
  check(DuoPolicy.lower("Thor", listOf(lower)) == null)
  for (mask in 0..31) {
    val use = DuoPolicy.usePanel(mask and 1 != 0, mask and 2 != 0, if (mask and 4 == 0) 0 else 4,
      if (mask and 8 == 0) 4 else null, mask and 16 != 0)
    check(use == (mask == 17))
  }
  check(!DuoPolicy.usePanel(true, false, 0, 0, true))
  val directions = listOf(UP, DOWN, LEFT, RIGHT)
  for (direction in directions) {
    check(nextDuoItem(emptyList(), -1, direction) == -1)
    for (columns in 1..6) for (size in 1..24) {
      val cells = List(size) { i -> DuoBounds((i % columns) * 100f, (i / columns) * 80f, 96f, 75f) }
      check(nextDuoItem(cells.reversed(), -1, direction) == size - 1)
      check(nextDuoItem(cells, size, direction) == 0)
      for (i in cells.indices) {
        val expected = when (direction) {
          LEFT -> if (i % columns == 0) i else i - 1
          RIGHT -> if (i % columns == columns - 1 || i == size - 1) i else i + 1
          UP -> if (i < columns) i else i - columns
          else -> if (i / columns == (size - 1) / columns) i else minOf(i + columns, size - 1)
        }
        check(nextDuoItem(cells, i, direction) == expected)
      }
    }
  }
  val profile = listOf(DuoBounds(140f, 0f, 45f, 45f), DuoBounds(0f, 60f, 150f, 72f),
    DuoBounds(160f, 60f, 150f, 72f), DuoBounds(245f, 175f, 65f, 44f))
  check(nextDuoItem(profile, -1, DOWN) == 0)
  check(nextDuoItem(profile, 0, DOWN) == 2)
  check(nextDuoItem(profile, 2, LEFT) == 1)
  check(nextDuoItem(profile, 1, DOWN) == 3)
  println("PASS: top-left recovery, 7200 directional moves, incomplete rows and profile shortcuts")
  for (key in listOf(PREV, NEXT, TAB_LEFT, TAB_RIGHT)) {
    check(key.shoulder && !key.directional)
    val keys = DuoDirections()
    keys.button(key, true)
    val step = if (key == PREV || key == TAB_LEFT) -1 else 1
    var page = 2
    repeat(100) {
      check(keys.current == key)
      page = adjacentPage(page, step, 5)
    }
    check(page == if (step == 1) 4 else 0)
    keys.button(key, false)
    check(keys.current == null)
  }
  repeat(1000) {
    check(duoScrollDistance(-1f, 80f, 500f, false, true, true, false) == 0f)
    check(duoScrollDistance(460f, 550f, 500f, true, true, false, true) == 0f)
  }
  check(duoScrollDistance(100f, 180f, 500f, true, false, true, true) == 0f)
  check(duoScrollDistance(430f, 570f, 500f, true, false, true, true) == 70f)
  check(duoScrollDistance(-40f, 80f, 500f, false, false, true, true) == -40f)
  check(duoScrollDistance(125f, 160f, 500f, true, true, true, true) > 0f)
  check(duoScrollDistance(125f, 160f, 500f, false, true, true, true) < 0f)
  println("PASS: four held shoulders, bounded pages, 2000 blocked edge requests, scroll through empty gaps")
  val stick = DuoStick()
  check(stick.move(.58f, 0f, 0f, 0f) == null)
  check(stick.move(Float.NaN, 0f, 0f, 0f) == null)
  check(stick.move(0f, Float.POSITIVE_INFINITY, 0f, 0f) == null)
  check(stick.move(-.8f, -.62f, 0f, 0f) == LEFT)
  repeat(10000) { check(stick.move(.34f, .85f, 0f, 0f) == DOWN) }
  check(stick.move(.72f, .7f, 0f, 0f) == DOWN)
  check(stick.move(.9f, .2f, 0f, 0f) == RIGHT)
  val held = DuoDirections()
  held.motion(DOWN)
  held.button(DOWN, true)
  held.motion(null)
  check(held.current == DOWN)
  held.button(LEFT, true)
  check(held.current == LEFT)
  held.button(LEFT, false)
  check(held.current == DOWN)
  held.button(DOWN, false)
  check(held.current == null)
  held.motion(UP)
  held.reset()
  check(held.current == null)
  for (key in listOf(TAB_LEFT, TAB_RIGHT)) {
    val trigger = DuoTrigger(key)
    check(trigger.update(value = .7f) == key)
    check(trigger.update(pressed = true) == null)
    repeat(1000) { check(trigger.update(value = .4f) == null) }
    check(trigger.update(pressed = false) == null && trigger.held)
    check(trigger.update(value = 0f) == null && !trigger.held)
    check(trigger.update(pressed = true) == key)
    check(trigger.update(value = 1f) == null)
    trigger.reset()
    check(trigger.update(value = .8f) == key)
  }
  for (size in 1..12) {
    check(adjacentPage(0, -1, size) == 0)
    check(adjacentPage(size - 1, 1, size) == size - 1)
    for (page in 1 until size) {
      check(adjacentPage(page, -1, size) == page - 1)
      check(adjacentPage(page - 1, 1, size) == page)
    }
  }
  check(wrapPage(0, -1, 3) == 2)
  check(wrapPage(2, 1, 3) == 0)
  check(wrapPage(1, -1, 3) == 0)
  check(wrapPage(0, 1, 1) == 0)
  check(wrapPage(0, 1, 0) == 0)
  println("PASS: held directions, release, diagonals, trigger edge deduplication and tab boundaries")
  check(stick.move(.2f, 0f, 0f, 0f) == null)
  check(stick.move(0f, .9f, 0f, 0f) == DOWN)
  stick.reset()
  check(stick.move(-1f, .5f, 1f, 0f) == RIGHT)
  check(stick.accept(RIGHT, 500))
  check(!stick.accept(RIGHT, 539))
  check(stick.accept(RIGHT, 540))
  check(stick.accept(UP, 541))
  stick.reset()
  check(stick.move(0f, -.8f, 0f, 0f) == UP)
  val start = DuoCursor()
  check(start.slot == DuoCursor.PLAY)
  check(start.move(UP, 2).move(LEFT, 2).slot == DuoCursor.SEEK)
  check(start.move(RIGHT, 4).move(RIGHT, 4).slot == DuoCursor.LIST)
  check(start.move(NEXT, 3) == start)
  check(start.move(PREV, 3) == start)
  check(start.move(TAB_RIGHT, 3) == DuoCursor(DuoCursor.LIST, 1, 0))
  check(start.move(TAB_LEFT, 3) == DuoCursor(DuoCursor.LIST, 2, 0))
  val lastTab = DuoCursor(DuoCursor.LIST, 2, 1)
  check(lastTab.move(NEXT, 3) == lastTab)
  check(lastTab.move(PREV, 3) == lastTab)
  check(lastTab.move(TAB_RIGHT, 3) == DuoCursor(DuoCursor.LIST, 0, 0))
  check(lastTab.move(TAB_LEFT, 3) == DuoCursor(DuoCursor.LIST, 1, 0))
  check(DuoCursor(DuoCursor.LIST, 0, 2).move(TAB_LEFT, 3) == DuoCursor(DuoCursor.LIST, 2, 0))
  check(DuoCursor(DuoCursor.LIST, 0, 200).clamp(4).row == 3)
  var transitions = 0
  for (slot in 0..10) for (tab in 0..2) for (count in listOf(0,1,2,8,999)) {
    for (key in DuoKey.entries) {
      val next = DuoCursor(slot, tab, 22).move(key, count)
      check(next.slot in 0..10 && next.tab in 0..2 && next.row in 0 until count.coerceAtLeast(1))
      transitions++
    }
  }
  check(DuoCursor(DuoCursor.SPEED).move(DOWN, 3).slot == DuoCursor.VOLUME)
  check(DuoCursor(DuoCursor.VOLUME).move(DOWN, 3).slot == DuoCursor.BRIGHTNESS)
  check(DuoCursor(DuoCursor.BRIGHTNESS).move(UP, 3).slot == DuoCursor.VOLUME)
  check(DuoCursor(DuoCursor.VOLUME).move(RIGHT, 3).slot == DuoCursor.LIST)
  check(DuoCursor(DuoCursor.BRIGHTNESS).move(RIGHT, 3).slot == DuoCursor.LIST)
  println("PASS: display identification, 33 panel routes, joystick hysteresis, 10000 held samples, duplicate gate, $transitions cursor transitions")
  checkRightStick()
  checkReturnPerformancePolicy()
}

private fun checkReturnPerformancePolicy() {
  // Hot-return warmup only runs once the restored entry is active, the host transition is over,
  // the pager/content is idle and no overlay or tab-navigation job is active.
  check(shouldRunTabWarmup(true, false, false, false, true, false))
  check(!shouldRunTabWarmup(false, false, false, false, true, false))
  check(!shouldRunTabWarmup(true, true, false, false, true, false))
  check(!shouldRunTabWarmup(true, false, true, false, true, false))
  check(!shouldRunTabWarmup(true, false, false, true, true, false))
  check(!shouldRunTabWarmup(true, false, false, false, false, false))
  check(!shouldRunTabWarmup(true, false, false, false, true, true))

  // Hot fill-in requests one nearest missing page at a time; never a whole burst.
  check(selectWarmupPage(1, 3, setOf(1), includeAll = false) == 0)
  check(selectWarmupPage(1, 3, setOf(1, 0), includeAll = false) == 2)
  check(selectWarmupPage(1, 3, setOf(0, 1, 2), includeAll = false) == null)
  check(selectWarmupPage(0, 4, setOf(0, 2), includeAll = false) == 1)
  check(selectWarmupPage(0, 4, emptySet(), includeAll = true) == 0)
  check(selectWarmupPage(2, 4, setOf(0, 1), includeAll = true) == 2)
  check(selectWarmupPage(0, 0, emptySet(), includeAll = false) == null)
  // A single selected target is committed per batch, so the pager only builds one new page.
  val retainedPages = mutableSetOf(0)
  val batches = mutableListOf<Int>()
  while (true) {
    val next = selectWarmupPage(0, 4, retainedPages, includeAll = false) ?: break
    batches += next
    retainedPages += next
  }
  check(batches == listOf(1, 2, 3))
  check(retainedPages.size == 4)
  // Scrolling cancels the pending warmup; the same missing page resumes after the pager is idle again.
  check(!shouldRunTabWarmup(true, false, pagerScrolling = true, tabNavigationBusy = false, contentIdle = true, overlayOpen = false))
  check(selectWarmupPage(0, 4, setOf(0), includeAll = false) == 1)
  check(shouldRunTabWarmup(true, false, pagerScrolling = false, tabNavigationBusy = false, contentIdle = true, overlayOpen = false))
  check(selectWarmupPage(0, 4, setOf(0), includeAll = false) == 1)
  // A new input before the pending page commits cancels that batch and retries with the current page.
  check(selectWarmupPage(1, 4, setOf(0, 1), includeAll = false) == 2)
  check(selectWarmupPage(2, 4, setOf(0, 1, 2), includeAll = false) == 3)

  // Shelf: newest dateAdded first, path tie-break, audio excluded, bounded to 15.
  data class Item(val path: String, val added: Long, val audio: Boolean)
  val items = buildList {
    for (i in 0 until 40) add(Item("video/$i", i.toLong(), audio = i % 3 == 0))
    add(Item("video/z", 39L, audio = false))
    add(Item("video/a", 39L, audio = false))
  }
  val shelf = selectNewestShelf(items, limit = 15, isAudio = { it.audio }, addedAt = { it.added }, pathOf = { it.path })
  check(shelf.size == 15)
  check(shelf.none { it.audio })
  check(shelf.first().path == "video/a" && shelf[1].path == "video/z")
  check(shelf.zipWithNext().all { (a, b) -> a.added > b.added || (a.added == b.added && a.path < b.path) })
  val replaced = selectNewestShelf(
    items.map { if (it.path == "video/1") it.copy(added = 100L) else it },
    limit = 15, isAudio = { it.audio }, addedAt = { it.added }, pathOf = { it.path },
  )
  check(replaced.first().path == "video/1")
  check(selectNewestShelf(emptyList<Item>(), 15, { it.audio }, { it.added }, { it.path }).isEmpty())

  // Snapshots sorted newest-first even when the source order changes; empty stays empty.
  data class Snap(val id: Int, val at: Long)
  val snaps = listOf(Snap(1, 300L), Snap(2, 900L), Snap(3, 300L), Snap(4, 50L))
  val sorted = sortNewestCaptures(snaps) { it.at }
  check(sorted.map { it.id } == listOf(2, 1, 3, 4))
  check(sortNewestCaptures(emptyList<Snap>()) { it.at }.isEmpty())

  // Late derived results from an old source/revision must not overwrite the current source.
  check(isDerivedResultFresh("lib", 3L, "lib", 3L))
  check(!isDerivedResultFresh("lib", 4L, "lib", 3L))
  check(!isDerivedResultFresh("other-library", 3L, "lib", 3L))
  check(!isDerivedResultFresh("lib", 3L, null, 3L))
  // Resubscribing the same source/revision stays valid; a cancelled refresh keeps the old revision,
  // so retrying with the new revision is required before the result can commit.
  check(isDerivedResultFresh("lib", 3L, "lib", 3L))
  check(!isDerivedResultFresh("lib", 5L, "lib", 4L))
  check(isDerivedResultFresh("lib", 5L, "lib", 5L))

  // Trace is opt-in, monotonic and records stage/counters without touching disk.
  var now = 0L
  val trace = DuoReturnTrace { now }
  check(!trace.enabled)
  check(trace.begin("main") == 0L)
  trace.count("ignored")
  trace.enabled = true
  val id = trace.begin("main")
  check(id == 1L)
  now += 5_000_000L
  trace.mark("entry-active")
  now += 2_500_000L
  trace.mark("warmup-start")
  trace.count("warmupPageStart")
  trace.count("warmupPageStart")
  check(trace.snapshot() == listOf("main@0ms", "entry-active@5ms", "warmup-start@7ms"))
  check(trace.countOf("warmupPageStart") == 2)
  check(trace.begin("again") == 2L)
  check(trace.snapshot().first() == "again@0ms")
  trace.reset()
  check(trace.countOf("warmupPageStart") == 0)
  check(trace.snapshot().isEmpty())
  println("PASS: v0.2.15 warmup gating, single-page batches, shelf/snapshot ordering, stale result rejection and opt-in trace")
}

private fun checkRightStick() {
  val rs = DuoRightStick()
  // Arming: neutral for 80ms
  rs.arm(0L)
  check(rs.update(0.15f, -0.15f, 40L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  check(rs.update(0.15f, -0.15f, 80L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())

  // 1. Idle drift ±0.15 and diagonal (0.8, 0.75) for 2s -> no action
  var t = 100L
  repeat(20) {
    t += 100L
    check(rs.update(0.8f, 0.75f, t, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  }

  // 2. Vertical (0.2, -0.8) held 120ms -> +1 vol; then (0.9, -0.1) -> no seek; recenter -> idle
  check(rs.update(0.2f, -0.8f, 2200L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  val volLock = rs.tick(2270L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120)
  check(volLock == listOf(DuoRightStickEvent.VolumeStep(1)))
  check(rs.update(0.2f, -0.8f, 2320L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  // Switch to horizontal without recenter -> wait center, no seek
  check(rs.update(0.9f, -0.1f, 2350L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  check(rs.tick(2500L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  // Recenter for 80ms
  check(rs.update(0f, 0f, 2550L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  check(rs.tick(2630L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())

  // 3. Video 00:33 right 120ms then recenter -> preview 00:43 (+10), single commit 43
  check(rs.update(0.9f, 0f, 3000L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  val seekLock = rs.tick(3070L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120)
  check(seekLock == listOf(DuoRightStickEvent.SeekPreview(33, 43, 10)))
  check(rs.update(0f, 0f, 3120L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  // Brief zero crossing (40ms) does not commit yet
  check(rs.tick(3160L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  val commit = rs.tick(3200L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120)
  check(commit == listOf(DuoRightStickEvent.SeekCommit(43)))

  // 4. B cancels seek preview before recenter and consumes press
  check(rs.update(0.9f, 0f, 4000L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  check(rs.tick(4070L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isNotEmpty())
  val (consumed, cancelEvents) = rs.onBack()
  check(consumed && cancelEvents == listOf(DuoRightStickEvent.SeekCancel) && !rs.isPreviewing)
  // Must recenter after B cancel
  check(rs.update(0f, 0f, 4100L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())
  check(rs.tick(4180L, DuoRightStickMode.VOLUME_AND_SEEK, false, 33, 120).isEmpty())

  // 5. Volume repeat cap at 5 steps & music seek 5s step with A-B loop clamp
  check(rs.update(0f, 0.9f, 5000L, DuoRightStickMode.VOLUME_ONLY, true, 30, 200).isEmpty())
  var volSteps = 0
  var now = 5070L
  repeat(12) {
    volSteps += rs.tick(now, DuoRightStickMode.VOLUME_ONLY, true, 30, 200).count { it is DuoRightStickEvent.VolumeStep }
    now += 200L
  }
  check(volSteps == 5)
  rs.update(0f, 0f, now, DuoRightStickMode.VOLUME_AND_SEEK, true, 30, 200)
  rs.tick(now + 80L, DuoRightStickMode.VOLUME_AND_SEEK, true, 30, 200)
  // Horizontal ignored in VOLUME_ONLY
  check(rs.update(0.9f, 0f, now + 100L, DuoRightStickMode.VOLUME_ONLY, true, 30, 200).isEmpty())
  check(rs.tick(now + 300L, DuoRightStickMode.VOLUME_ONLY, true, 30, 200).isEmpty())
  // Music 5s step clamped to A-B loop [28, 34]
  check(rs.update(0.9f, 0f, now + 400L, DuoRightStickMode.VOLUME_AND_SEEK, true, 30, 200, abLoopStartSec = 28, abLoopEndSec = 34).isEmpty())
  val abPreview = rs.tick(now + 470L, DuoRightStickMode.VOLUME_AND_SEEK, true, 30, 200, abLoopStartSec = 28, abLoopEndSec = 34)
  check(abPreview == listOf(DuoRightStickEvent.SeekPreview(30, 34, 4)))
  println("PASS: right-stick arming, diagonal rejection, single-axis lock, seek preview/commit, B cancel, repeat caps and A-B clamp")
  checkBrowserScrollStick()
}

private fun checkBrowserScrollStick() {
  val scroll = DuoBrowserScrollStick()
  // Inside deadzone: inactive, 0 speed
  check(!scroll.update(0.20f, 0L) && !scroll.isActive && scroll.stepPx(16L, 2f) == 0f)
  // Push up (y < 0): negative delta (scroll upward), speed increases over time up to fixed cap
  check(scroll.update(-1.0f, 100L) && scroll.isActive)
  val s0 = scroll.speedDpPerSec(100L)
  val sMid = scroll.speedDpPerSec(700L)
  val sCap = scroll.speedDpPerSec(1300L)
  val sAfterCap = scroll.speedDpPerSec(5000L)
  check(s0 > 0f && sMid > s0 && sCap > sMid && sCap == sAfterCap)
  val dUp = scroll.stepPx(116L, 2f)
  check(dUp < 0f)
  // Push down (y > 0): positive delta (scroll downward) and hold timer resets to initial speed
  check(scroll.update(1.0f, 1400L) && scroll.speedDpPerSec(1400L) == s0)
  val dDown = scroll.stepPx(1416L, 2f)
  check(dDown > 0f)
  // Release to neutral: stops immediately
  check(!scroll.update(0f, 1450L) && !scroll.isActive && scroll.stepPx(1466L, 2f) == 0f)
  println("PASS: browser right-stick deadzone, upward/downward direction, progressive acceleration to fixed cap and immediate stop")
}

private fun checkMusicAndWake() {
  val shortcuts = mapOf(
    DuoKey.PREV to DuoMusicAction.PREV_TRACK, DuoKey.NEXT to DuoMusicAction.NEXT_TRACK,
    DuoKey.TAB_LEFT to DuoMusicAction.CONSUME, DuoKey.TAB_RIGHT to DuoMusicAction.CONSUME,
    DuoKey.MENU to DuoMusicAction.TOGGLE_PLAY_PAUSE, DuoKey.SUB to DuoMusicAction.TOGGLE_FAVORITE,
    DuoKey.AUDIO to DuoMusicAction.TOGGLE_QUEUE, DuoKey.SELECT to DuoMusicAction.TOGGLE_MORE,
  )
  for (key in DuoKey.entries) {
    val expected = shortcuts[key] ?: if (key == DuoKey.BACK) DuoMusicAction.CANCEL_OR_BACK else DuoMusicAction.PASS_THROUGH
    check(resolveDuoMusicKey(key, false, false, false) == expected)
    for (overlay in 0..2) {
      val active = when {
        key !in shortcuts -> DuoMusicAction.PASS_THROUGH
        key == DuoKey.AUDIO && overlay == 1 || key == DuoKey.SELECT && overlay == 2 -> DuoMusicAction.DISMISS_SHEET
        else -> DuoMusicAction.CONSUME
      }
      check(resolveDuoMusicKey(key, true, overlay == 1, overlay == 2) == active)
    }
  }
  val stick = DuoRightStick()
  val mode = DuoRightStickMode.VOLUME_AND_SEEK
  stick.cancel(false, 1000L)
  check(stick.nextWakeDelayMs(1000L) != null)
  stick.tick(1200L, mode, true, 10, 100)
  stick.update(0f, -0.9f, 1300L, mode, true, 10, 100)
  check(stick.tick(1370L, mode, true, 10, 100) == listOf(DuoRightStickEvent.VolumeStep(1)))
  stick.cancel(true, 1400L)
  check(stick.tick(1800L, mode, true, 10, 100).isEmpty())
  class SecureFolderSettingsScreen
  class RemoteControlScreen
  class WatchStatsScreen
  class PlayerSettingsHome
  check(isDuoSettingsFocusRoute(SecureFolderSettingsScreen()))
  check(isDuoSettingsFocusRoute(RemoteControlScreen()))
  check(isDuoSettingsFocusRoute(PlayerSettingsHome()))
  check(!isDuoSettingsFocusRoute(WatchStatsScreen()))
  check(duoRightStickHintText(DuoRightStickMode.VOLUME_AND_SEEK, ::testLabel) == "右摇杆 ↑↓音量 ←→进度")
  check(duoRightStickHintText(DuoRightStickMode.VOLUME_ONLY, ::testLabel) == "右摇杆 ↑↓音量")
  check(duoRightStickHintText(DuoRightStickMode.OFF, ::testLabel) == null)
  check(duoVideoHintLines(true, false, DuoRightStickMode.VOLUME_AND_SEEK, ::testLabel) ==
    ("右摇杆 ←→ 预览进度   回中跳转   B 取消" to null))
  check(duoVideoHintLines(false, true, DuoRightStickMode.OFF, ::testLabel) ==
    ("←→ 调节数值   A/B 完成并保留" to null))
  check(duoVideoHintLines(false, false, DuoRightStickMode.VOLUME_AND_SEEK, ::testLabel) ==
    ("LB/RB 切集   LT/RT 切栏   START 播放/暂停   B 返回" to
      "X 字幕   Y 音轨   SELECT 更多   右摇杆 ↑↓音量 ←→进度"))
  check(duoVideoHintLines(false, false, DuoRightStickMode.VOLUME_ONLY, ::testLabel) ==
    ("LB/RB 切集   LT/RT 切栏   START 播放/暂停   B 返回" to
      "X 字幕   Y 音轨   SELECT 更多   右摇杆 ↑↓音量"))
  check(duoVideoHintLines(false, false, DuoRightStickMode.OFF, ::testLabel) ==
    ("LB/RB 切集   LT/RT 切栏   START 播放/暂停   B 返回" to "X 字幕   Y 音轨   SELECT 更多"))
  check(duoMusicHintLines(true, DuoRightStickMode.VOLUME_ONLY, ::testLabel) ==
    ("右摇杆 ←→ 预览进度   回中跳转   B 取消" to null))
  check(duoMusicHintLines(false, DuoRightStickMode.VOLUME_AND_SEEK, ::testLabel) ==
    ("LB/RB 切歌   START 播放/暂停   B 返回" to
      "X 喜欢   Y 队列   SELECT 更多   右摇杆 ↑↓音量 ←→进度"))
  check(duoMusicHintLines(false, DuoRightStickMode.VOLUME_ONLY, ::testLabel) ==
    ("LB/RB 切歌   START 播放/暂停   B 返回" to
      "X 喜欢   Y 队列   SELECT 更多   右摇杆 ↑↓音量"))
  check(duoMusicHintLines(false, DuoRightStickMode.OFF, ::testLabel) ==
    ("LB/RB 切歌   START 播放/暂停   B 返回" to
      "X 喜欢   Y 队列   SELECT 更多"))
  check(!isDuoSettingsFocusRoute(null) && !isDuoSettingsFocusRoute("MainScreen"))
  val top = DuoPolicy.Screen(0, "Main", 1920, 1080, true)
  val bottom = DuoPolicy.Screen(4, "Screen 2", 1080, 940, false, dormant = true)
  check(DuoPolicy.hasDormantLower("Thor", listOf(top, bottom)))
  check(!DuoPolicy.hasDormantLower("phone", listOf(top, bottom)))
  check(!DuoPolicy.hasDormantLower("Thor", listOf(top, bottom.copy(name = "HDMI"))))
  check(!DuoPolicy.hasDormantLower("Thor", listOf(top, bottom.copy(usable = true, dormant = false))))
  check(!DuoPolicy.hasDormantLower("Thor", listOf(top)))
  val guard = DuoWakeGuard()
  check(guard.remaining(0, true) == 750L)
  check(guard.remaining(350, true) == 400L)
  check(guard.remaining(750, true) == 0L && guard.remaining(900, true) == 0L)
  check(guard.remaining(920, false) == 0L && guard.remaining(950, true) == 750L)
  println("v0.1.11 music key routing, stick rearming, settings routes and wake grace PASS")
}

private fun checkDuoPreviewPolicy() {
  for (raw in listOf(null, "", "unknown", "PREVIEW", "classic_span")) {
    check(parseDuoBrowseLayout(raw) == DuoBrowseLayout.PREVIEW)
  }
  check(parseDuoBrowseLayout("CLASSIC_SPAN") == DuoBrowseLayout.CLASSIC_SPAN)
  check(resolveDuoLowerDeckState(true, 1080, true, 1240) == Triple(true, true, false))
  check(resolveDuoLowerDeckState(true, 1080, false, 0) == Triple(true, false, true))
  check(resolveDuoLowerDeckState(false, 1080, false, 0) == Triple(false, false, false))
  check(resolveDuoLowerDeckState(true, 0, false, 0) == Triple(false, false, false))
  check(resolveDuoLowerDeckState(true, 1080, true, 0) == Triple(true, false, true))
  check(resolveDuoLowerDeckState(true, 1080, false, 1240) == Triple(true, false, true))
  check(planDuoStageLoad(false, false) == DuoStageLoadPlan(false, 0L, 0L))
  check(planDuoStageLoad(true, false) == DuoStageLoadPlan(true, 0L, 80L))
  check(planDuoStageLoad(false, true) == DuoStageLoadPlan(false, 150L, 80L))
  check(planDuoStageLoad(true, true) == DuoStageLoadPlan(true, 150L, 80L))
  check(planDuoStageLoad(true, true, hasCachedPalette = true) == DuoStageLoadPlan(true, 150L, 0L))
  check(isDuoStageResultFresh(2L, 2L, "a", "a"))
  check(!isDuoStageResultFresh(2L, 1L, "a", "a"))
  check(!isDuoStageResultFresh(2L, 2L, "a", "b"))
  check(!isDuoStageResultFresh(2L, 2L, null, null))
  check(shouldStartEmptyStageFallback(pendingEmpty = true, pagerScrolling = false))
  check(!shouldStartEmptyStageFallback(pendingEmpty = true, pagerScrolling = true))
  check(!shouldStartEmptyStageFallback(pendingEmpty = false, pagerScrolling = false))
  println("PASS: preview and classic layout, lower deck, loading delays and stale result rejection")
}

private fun checkDuoStageScopePolicy() {
  val settings = DuoRouteFallbackMeta(DuoLabel.SETTINGS, DuoLabel.APP_SETTINGS, DuoLabel.CHANGE)
  check(resolveDuoRouteFallback("AnySettingsScreen", true) == settings)
  check(resolveDuoRouteFallback(null, true) == settings)
  check(resolveDuoRouteFallback("MainScreen", false) == null)
  check(resolveDuoRouteFallback(null, false) == null)
  check(resolveDuoRouteFallback("RecentlyPlayedScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.RECENT, DuoLabel.RECENT, DuoLabel.RECENT_HINT))
  check(resolveDuoRouteFallback("WatchStatsScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.STATS, DuoLabel.STATS, DuoLabel.STATS_HINT))
  check(resolveDuoRouteFallback("SnapshotScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.SNAP, DuoLabel.SNAPS, DuoLabel.SNAP_HINT))
  check(resolveDuoRouteFallback("SnapshotDetailScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.SNAP, DuoLabel.SNAPS, DuoLabel.SNAP_HINT))
  check(resolveDuoRouteFallback("FileSystemBrowserRootScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.FILES, DuoLabel.LOCAL, DuoLabel.FILES_HINT))
  check(resolveDuoRouteFallback("FileSystemDirectoryScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.FILES, DuoLabel.LOCAL, DuoLabel.FILES_HINT))
  check(resolveDuoRouteFallback("AudiobookLibraryScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.BOOKS, DuoLabel.BOOKS_LIBRARY))
  check(resolveDuoRouteFallback("NetworkStreamingScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.STREAMS, DuoLabel.NETWORK))
  check(resolveDuoRouteFallback("NetworkBrowserScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.STREAMS, DuoLabel.NETWORK))
  check(resolveDuoRouteFallback("NetworkBookmarksScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.STREAMS, DuoLabel.NETWORK))
  check(resolveDuoRouteFallback("PlaylistAddVideosScreen", false) ==
    DuoRouteFallbackMeta(DuoLabel.ADD_MEDIA, DuoLabel.CHOOSE_MEDIA))
  for (name in listOf("MainScreen", "FolderListScreen", "VideoListScreen", "PlaylistScreen", "PlaylistDetailScreen")) {
    check(resolveDuoRouteFallback(name, false) == null)
  }
  check(DuoRouteFallbackMeta(DuoLabel.FILES, DuoLabel.LOCAL).emptySubtitle == DuoLabel.NAVIGATE)

  check(resolveDuoStagePageActive(true, false, 1, 1, 1))
  check(!resolveDuoStagePageActive(true, false, 1, 1, 0))
  check(!resolveDuoStagePageActive(true, false, 2, 1, 2))
  check(resolveDuoStagePageActive(true, true, 2, 1, 2))
  check(!resolveDuoStagePageActive(true, true, 2, 1, 1))
  check(!resolveDuoStagePageActive(false, false, 1, 1, 1))
  check(!resolveDuoStagePageActive(false, true, 2, 1, 2))
  check(resolveDuoStagePageActive(true, true, 0, 0, 0))
  check(resolveDuoStagePageActive(true, false, 2, 2, 0, pendingPage = 0))
  check(!resolveDuoStagePageActive(true, false, 2, 2, 2, pendingPage = 0))
  check(!resolveDuoStagePageActive(false, false, 2, 2, 0, pendingPage = 0))
  check(resolveDuoStagePageActive(true, false, 2, 2, 2, pendingPage = 2))

  check(shouldAutoFocusFirstItem(hasMemoryAnchor = false, preferAutoFocus = true))
  check(!shouldAutoFocusFirstItem(hasMemoryAnchor = true, preferAutoFocus = true))
  check(!shouldAutoFocusFirstItem(hasMemoryAnchor = false, preferAutoFocus = false))
  check(!shouldAutoFocusFirstItem(hasMemoryAnchor = true, preferAutoFocus = false))
  println("PASS: v0.2.1 route fallback, stage page activity and first-item auto focus policy")
}

private fun checkDuoStageThemePolicy() {
  check(duoStageToneBounds(isDarkTheme = true) == (0.12f to 0.26f))
  check(duoStageToneBounds(isDarkTheme = false) == (0.86f to 0.94f))
  check(shouldShowDuoProfileDashboard(isProfileEntry = true, hasSummary = true))
  check(!shouldShowDuoProfileDashboard(isProfileEntry = true, hasSummary = false))
  check(!shouldShowDuoProfileDashboard(isProfileEntry = false, hasSummary = true))
  check(!shouldShowDuoProfileDashboard(isProfileEntry = false, hasSummary = false))
  println("PASS: v0.2.5 stage light/dark tone bounds and profile dashboard gating")
}

private fun checkDuoSeekInputPolicy() {
  check(duoArtworkTarget(0, 720) == null)
  check(duoArtworkTarget(600, 600) == DuoArtworkTarget(750, 750))
  val target = checkNotNull(duoArtworkTarget(960, 540))
  check(target == DuoArtworkTarget(1200, 675))
  check(target.fits(1200, 675) && !target.fits(1600, 674) && !target.fits(1199, 900))
  check(duoArtworkTarget(601, 601) == DuoArtworkTarget(752, 752))
  for (edge in listOf(750, 752, 760)) check(resolveVideoThumbnailTier(edge, 420) == 768)
  check(resolveVideoThumbnailTier(1281, 720) == 1536)
  check(resolveVideoThumbnailTier(1920, 1080) == 1920)
  println("PASS measured artwork sizing, crop coverage and tier reuse")
  check(resolveVideoThumbnailTier(260, 146) == 512)
  check(resolveVideoThumbnailTier(512, 288) == 512)
  check(resolveVideoThumbnailTier(1280, 720) == 1280)
  check(resolveVideoThumbnailTier(720, 1280) == 1280)

  check(duoRightStickSeekStep(isMusic = false, stepIndex = 1) == 10)
  check(duoRightStickSeekStep(isMusic = false, stepIndex = 3) == 10)
  check(duoRightStickSeekStep(isMusic = false, stepIndex = 4) == 30)
  check(duoRightStickSeekStep(isMusic = false, stepIndex = 7) == 30)
  check(duoRightStickSeekStep(isMusic = false, stepIndex = 8) == 60)
  check(duoRightStickSeekStep(isMusic = false, stepIndex = 12) == 60)
  check(duoRightStickSeekStep(isMusic = false, stepIndex = 13) == 120)
  check(duoRightStickSeekStep(isMusic = true, stepIndex = 1) == 5)
  check(duoRightStickSeekStep(isMusic = true, stepIndex = 4) == 5)
  check(duoRightStickSeekStep(isMusic = true, stepIndex = 5) == 15)
  check(duoRightStickSeekStep(isMusic = true, stepIndex = 8) == 15)
  check(duoRightStickSeekStep(isMusic = true, stepIndex = 9) == 30)

  check(formatDuoSeekStamp(0, 0) == "—:—")
  check(formatDuoSeekStamp(3665, 7200) == "1:01:05")
  check(formatDuoSeekStamp(125, 300) == "02:05")
  check(formatDuoSeekStamp(-5, 300) == "00:00")
  check(formatDuoSeekDelta(10, ::testLabel) == "+10 秒")
  check(formatDuoSeekDelta(90, ::testLabel) == "+1分30秒")
  check(formatDuoSeekDelta(-120, ::testLabel) == "-2分")
  check(formatDuoSeekDelta(0, ::testLabel) == "+0 秒")
  check(formatDuoSeekDelta(-5, ::testLabel) == "-5 秒")

  // Continuous right-stick seek on a long video is no longer capped at 300s:
  // steps escalate and clamp at the end of the media, then recenter commits the boundary.
  val forward = DuoRightStick()
  forward.arm(0L)
  forward.update(0f, 0f, 40L, DuoRightStickMode.VOLUME_AND_SEEK, false, 0, 3600)
  forward.tick(80L, DuoRightStickMode.VOLUME_AND_SEEK, false, 0, 3600)
  forward.update(0.9f, 0f, 1000L, DuoRightStickMode.VOLUME_AND_SEEK, false, 0, 3600)
  var now = 1070L
  var maxPreview = -1
  var previewCount = 0
  repeat(200) {
    for (event in forward.tick(now, DuoRightStickMode.VOLUME_AND_SEEK, false, 0, 3600)) {
      if (event is DuoRightStickEvent.SeekPreview) {
        maxPreview = maxOf(maxPreview, event.targetSec)
        previewCount++
      }
      check(event !is DuoRightStickEvent.SeekCommit)
    }
    now += 250L
  }
  check(maxPreview == 3600)
  check(previewCount > 10)
  check(forward.isPreviewing)
  forward.update(0f, 0f, now, DuoRightStickMode.VOLUME_AND_SEEK, false, 0, 3600)
  check(forward.tick(now + 40L, DuoRightStickMode.VOLUME_AND_SEEK, false, 0, 3600).isEmpty())
  check(forward.tick(now + 80L, DuoRightStickMode.VOLUME_AND_SEEK, false, 0, 3600) ==
    listOf(DuoRightStickEvent.SeekCommit(3600)))

  // Reverse seek from the end clamps at 00:00 and commits 0 on recenter.
  val backward = DuoRightStick()
  backward.arm(0L)
  backward.update(0f, 0f, 40L, DuoRightStickMode.VOLUME_AND_SEEK, true, 3600, 3600)
  backward.tick(80L, DuoRightStickMode.VOLUME_AND_SEEK, true, 3600, 3600)
  backward.update(-0.9f, 0f, 1000L, DuoRightStickMode.VOLUME_AND_SEEK, true, 3600, 3600)
  var backNow = 1070L
  var minPreview = Int.MAX_VALUE
  repeat(300) {
    for (event in backward.tick(backNow, DuoRightStickMode.VOLUME_AND_SEEK, true, 3600, 3600)) {
      if (event is DuoRightStickEvent.SeekPreview) {
        minPreview = minOf(minPreview, event.targetSec)
      }
      check(event !is DuoRightStickEvent.SeekCommit)
    }
    backNow += 250L
  }
  check(minPreview == 0)
  backward.update(0f, 0f, backNow, DuoRightStickMode.VOLUME_AND_SEEK, true, 3600, 3600)
  check(backward.tick(backNow + 80L, DuoRightStickMode.VOLUME_AND_SEEK, true, 3600, 3600) ==
    listOf(DuoRightStickEvent.SeekCommit(0)))
  println("PASS: v0.2.6 uncapped right-stick seek tiers, seek stamp/delta format and thumbnail tier selection")
}

private fun testLabel(label: DuoLabel): String = when (label) {
  DuoLabel.STICK -> "右摇杆 ↑↓音量 ←→进度"
  DuoLabel.STICK_VOL -> "右摇杆 ↑↓音量"
  DuoLabel.SEEK -> "右摇杆 ←→ 预览进度   回中跳转   B 取消"
  DuoLabel.EDIT -> "←→ 调节数值   A/B 完成并保留"
  DuoLabel.VIDEO_KEYS -> "LB/RB 切集   LT/RT 切栏   START 播放/暂停   B 返回"
  DuoLabel.SUB -> "X 字幕"
  DuoLabel.AUDIO -> "Y 音轨"
  DuoLabel.MORE -> "SELECT 更多"
  DuoLabel.MUSIC_KEYS -> "LB/RB 切歌   START 播放/暂停   B 返回"
  DuoLabel.LIKE -> "X 喜欢"
  DuoLabel.SHOW_QUEUE -> "Y 队列"
  DuoLabel.SEC -> "秒"
  DuoLabel.MINUTE -> "分"
  else -> error("Unexpected label $label")
}
