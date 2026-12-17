// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import kotlin.math.abs

internal enum class DuoKey { UP, DOWN, LEFT, RIGHT, OK, BACK, PREV, NEXT, MENU, SUB, AUDIO, SELECT, TAB_LEFT, TAB_RIGHT }


// A direction without a current selection always anchors at the visible top-left.
internal data class DuoBounds(val x: Float, val y: Float, val width: Float, val height: Float)

internal fun nextDuoItem(items: List<DuoBounds>, current: Int, key: DuoKey): Int {
  val source = items.getOrNull(current) ?: return items.indices.minWithOrNull(
    compareBy<Int> { items[it].y }.thenBy { items[it].x },
  ) ?: -1
  val horizontal = key == DuoKey.LEFT || key == DuoKey.RIGHT
  val positive = key == DuoKey.DOWN || key == DuoKey.RIGHT
  var best = current
  var bestDistance = Float.MAX_VALUE
  var bestOffset = Float.MAX_VALUE
  for ((index, item) in items.withIndex()) {
    val dx = item.x - source.x
    val dy = item.y - source.y
    val distance = (if (horizontal) dx else dy) * (if (positive) 1 else -1)
    if (distance <= 1f) continue
    if (horizontal && (item.y >= source.y + source.height || source.y >= item.y + item.height)) continue
    if (!horizontal && item.y < source.y + source.height - 1 && source.y < item.y + item.height - 1) continue
    val offset = kotlin.math.abs(if (horizontal) dy else dx)
    if (distance < bestDistance - 1 || (kotlin.math.abs(distance - bestDistance) <= 1f && offset < bestOffset)) {
      best = index
      bestDistance = distance
      bestOffset = offset
    }
  }
  return best
}



// Signed distances are limited to the active scroll container. Never pull past an edge.
internal fun duoScrollDistance(
  start: Float, end: Float, viewport: Float, forward: Boolean, atEdge: Boolean,
  canForward: Boolean, canBackward: Boolean,
): Float {
  if (viewport <= 0 || (if (forward) !canForward else !canBackward)) return 0f
  val step = viewport * .22f
  val delta = if (forward) (end - viewport).coerceAtLeast(0f) else start.coerceAtMost(0f)
  return when {
    !atEdge -> delta
    forward -> maxOf(step, delta)
    else -> minOf(-step, delta)
  }
}

internal val DuoKey.shoulder get() = this == DuoKey.PREV || this == DuoKey.NEXT ||
  this == DuoKey.TAB_LEFT || this == DuoKey.TAB_RIGHT


internal val DuoKey.directional get() = this == DuoKey.UP || this == DuoKey.DOWN ||
  this == DuoKey.LEFT || this == DuoKey.RIGHT

/** Merge physical buttons and analog reports before starting a repeat or switching tabs. */
internal class DuoTrigger(private val key: DuoKey) {
  private var button = false
  private var axis = false
  val held get() = button || axis

  fun update(pressed: Boolean = button, value: Float = if (axis) 1f else 0f): DuoKey? {
    val wasDown = button || axis
    button = pressed
    axis = value >= .6f || (axis && value > .3f)
    return key.takeIf { !wasDown && (button || axis) }
  }

  fun reset() {
    button = false
    axis = false
  }
}

internal class DuoDirections {
  private val buttons = linkedSetOf<DuoKey>()
  private var axis: DuoKey? = null
  val current get() = buttons.lastOrNull() ?: axis

  fun button(key: DuoKey, down: Boolean) {
    if (down) buttons.add(key) else buttons.remove(key)
  }

  fun motion(key: DuoKey?) { axis = key }

  fun reset() {
    buttons.clear()
    axis = null
  }
}

internal fun segmentTarget(key: DuoKey, index: Int, count: Int): Int =
  when {
    count <= 0 || index !in 0 until count -> index
    key == DuoKey.PREV -> adjacentPage(index, -1, count)
    key == DuoKey.NEXT -> adjacentPage(index, 1, count)
    else -> index
  }

internal fun DuoKey.allowDefaultFocus() = !shoulder

internal fun adjacentPage(current: Int, step: Int, count: Int): Int =
  (current + step).takeIf { it in 0 until count } ?: current

internal fun wrapPage(current: Int, step: Int, count: Int): Int =
  if (count <= 0) 0 else ((current + step) % count + count) % count

/** Hysteresis filters noise. The presentation owns repeat timing. */
internal class DuoStick {
  private var held: DuoKey? = null
  private var last: DuoKey? = null
  private var lastAt = 0L

  fun reset() {
    held = null
    last = null
  }

  fun accept(key: DuoKey, now: Long): Boolean {
    if (key == last && now - lastAt in 0L..39L) return false
    last = key
    lastAt = now
    return true
  }

  fun move(x: Float, y: Float, hatX: Float, hatY: Float): DuoKey? {
    if (!x.isFinite() || !y.isFinite() || !hatX.isFinite() || !hatY.isFinite()) return null
    val hat = maxOf(abs(hatX), abs(hatY)) >= .6f
    val dx = if (hat) hatX else x
    val dy = if (hat) hatY else y
    val length = maxOf(abs(dx), abs(dy))
    if (length <= .32f) held = null
    if (length < .6f) return held
    val horizontal = abs(dx) > abs(dy)
    val direction = if (horizontal) {
      if (dx > 0) DuoKey.RIGHT else DuoKey.LEFT
    } else if (dy > 0) DuoKey.DOWN else DuoKey.UP
    // Avoid alternating rows and columns near a diagonal.
    if (held != null && abs(abs(dx) - abs(dy)) < .12f && !hat &&
      (held == (if (dx > 0) DuoKey.RIGHT else DuoKey.LEFT) ||
        held == (if (dy > 0) DuoKey.DOWN else DuoKey.UP))) return held
    held = direction
    return direction
  }
}

/** Left transport & adjustments, then a variable-length list. A dialog temporarily takes over the input. */
internal data class DuoCursor(val slot: Int = PLAY, val tab: Int = 0, val row: Int = 0) {
  fun clamp(count: Int) = copy(row = row.coerceIn(0, (count - 1).coerceAtLeast(0)))
  fun move(key: DuoKey, count: Int): DuoCursor {
    val here = clamp(count)
    if (key == DuoKey.TAB_LEFT || key == DuoKey.TAB_RIGHT) {
      val target = wrapPage(tab, if (key == DuoKey.TAB_RIGHT) 1 else -1, 3)
      return here.copy(slot = LIST, tab = target, row = 0)
    }
    if (slot == LIST) return when (key) {
      DuoKey.UP -> here.copy(row = (here.row - 1).coerceAtLeast(0))
      DuoKey.DOWN -> here.copy(row = here.row + 1).clamp(count)
      DuoKey.LEFT, DuoKey.BACK -> here.copy(slot = PLAY)
      else -> here
    }
    val to = when (key) {
      DuoKey.UP -> when (slot) {
        EXIT -> EXIT
        SEEK -> EXIT
        in REW..FWD -> SEEK
        in SPEED..MORE -> PLAY
        VOLUME -> PLAY
        BRIGHTNESS -> VOLUME
        else -> PLAY
      }
      DuoKey.DOWN -> when (slot) {
        EXIT -> SEEK
        SEEK -> PLAY
        in REW..FWD -> slot + 3
        in SPEED..MORE -> VOLUME
        VOLUME -> BRIGHTNESS
        BRIGHTNESS -> BRIGHTNESS
        else -> slot
      }
      DuoKey.LEFT -> when (slot) {
        PLAY, FWD, TRACKS, MORE -> slot - 1
        else -> slot
      }
      DuoKey.RIGHT -> when (slot) {
        SEEK -> SEEK
        REW, PLAY, SPEED, TRACKS -> slot + 1
        VOLUME, BRIGHTNESS -> LIST
        else -> LIST
      }
      else -> slot
    }
    return here.copy(slot = to)
  }
  companion object {
    const val EXIT = 0
    const val SEEK = 1
    const val REW = 2
    const val PLAY = 3
    const val FWD = 4
    const val SPEED = 5
    const val TRACKS = 6
    const val MORE = 7
    const val LIST = 8
    const val VOLUME = 9
    const val BRIGHTNESS = 10
  }
}


/** Each popup owns its registration, even if a parent is disposed before a child. */
internal class DuoModals(private val changed: (Boolean) -> Unit) {
  private class Layer(
    val dismiss: () -> Unit,
    val onKey: ((DuoKey, Boolean, Boolean) -> Boolean)?,
  )
  private val layers = mutableListOf<Layer>()
  val active get() = layers.isNotEmpty()

  fun push(
    onKey: ((DuoKey, Boolean, Boolean) -> Boolean)? = null,
    dismiss: () -> Unit,
  ): () -> Unit {
    val layer = Layer(dismiss, onKey)
    layers.add(layer)
    changed(true)
    return { if (layers.remove(layer)) changed(active) }
  }

  /** Offers a key to the topmost popup before the generic Back handling. */
  fun key(key: DuoKey, down: Boolean, repeat: Boolean): Boolean =
    layers.lastOrNull()?.onKey?.invoke(key, down, repeat) == true

  fun back(): Boolean {
    val top = layers.lastOrNull() ?: return false
    top.dismiss()
    return true
  }
}

/** Right-stick shortcut mode for dual-screen playback. */
internal enum class DuoRightStickMode { VOLUME_AND_SEEK, VOLUME_ONLY, OFF }

internal fun duoRightStickHintText(mode: DuoRightStickMode, text: (DuoLabel) -> String): String? =
  when (mode) {
    DuoRightStickMode.VOLUME_AND_SEEK -> text(DuoLabel.STICK)
    DuoRightStickMode.VOLUME_ONLY -> text(DuoLabel.STICK_VOL)
    DuoRightStickMode.OFF -> null
  }

internal fun duoVideoHintLines(
  seekPreview: Boolean,
  editingSlider: Boolean,
  rightStickMode: DuoRightStickMode,
  text: (DuoLabel) -> String,
): Pair<String, String?> =
  when {
    seekPreview -> text(DuoLabel.SEEK) to null
    editingSlider -> text(DuoLabel.EDIT) to null
  else ->
      text(DuoLabel.VIDEO_KEYS) to
        listOfNotNull(text(DuoLabel.SUB), text(DuoLabel.AUDIO), text(DuoLabel.MORE), duoRightStickHintText(rightStickMode, text))
          .joinToString("   ")
  }

internal fun duoMusicHintLines(
  seekPreview: Boolean,
  rightStickMode: DuoRightStickMode,
  text: (DuoLabel) -> String,
): Pair<String, String?> =
  if (seekPreview) {
    text(DuoLabel.SEEK) to null
  } else {
    text(DuoLabel.MUSIC_KEYS) to
      listOfNotNull(text(DuoLabel.LIKE), text(DuoLabel.SHOW_QUEUE), text(DuoLabel.MORE), duoRightStickHintText(rightStickMode, text))
        .joinToString("   ")
  }

/**
 * 右摇杆连续快进/快退分档步长（无 60 秒硬上限，仅受媒体总时长/A-B 区间限制）。
 * stepIndex 从 1 开始：前几步保持精细微调，持续推住逐步提档方便长片大跨度跳转。
 */
internal fun duoRightStickSeekStep(isMusic: Boolean, stepIndex: Int): Int =
  if (isMusic) {
    when {
      stepIndex <= 4 -> 5
      stepIndex <= 8 -> 15
      else -> 30
    }
  } else {
    when {
      stepIndex <= 3 -> 10
      stepIndex <= 7 -> 30
      stepIndex <= 12 -> 60
      else -> 120
    }
  }

internal fun formatDuoSeekStamp(sec: Int, durationSec: Int): String {
  if (durationSec <= 0) return "—:—"
  val s = sec.coerceAtLeast(0)
  return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
  else "%02d:%02d".format(s / 60, s % 60)
}

internal fun formatDuoSeekDelta(deltaSec: Int, text: (DuoLabel) -> String): String {
  val seconds = text(DuoLabel.SEC)
  val minutes = text(DuoLabel.MINUTE)
  val sign = if (deltaSec >= 0) "+" else "-"
  val absSec = abs(deltaSec)
  return if (absSec < 60) {
    "$sign$absSec $seconds"
  } else {
    val m = absSec / 60
    val s = absSec % 60
    if (s == 0) "$sign$m$minutes" else "$sign$m$minutes" + "%02d".format(s) + seconds
  }
}

/** Output events emitted by [DuoRightStick] state transitions. */
internal sealed interface DuoRightStickEvent {
  data class VolumeStep(val delta: Int) : DuoRightStickEvent
  data class SeekPreview(val baseSec: Int, val targetSec: Int, val deltaSec: Int) : DuoRightStickEvent
  data class SeekCommit(val targetSec: Int) : DuoRightStickEvent
  data object SeekCancel : DuoRightStickEvent
}

/**
 * Pure monotonic-clock state machine for right-stick shortcuts in dual-screen playback.
 * Guarantees at most one axis per deflection, diagonal rejection, recenter gating,
 * timer-driven completion while held still, and B/interrupt cancellation.
 */
internal class DuoRightStick {
  private enum class Phase { ARMING, IDLE, CANDIDATE, LOCKED_VOLUME, LOCKED_SEEK, WAIT_CENTER }

  private var phase = Phase.ARMING
  private var armNeutralSince = -1L
  private var candidateVertical = false
  private var candidateSign = 0
  private var candidateSince = -1L
  private var lockedSign = 0
  private var stepCount = 0
  private var nextRepeatAt = Long.MAX_VALUE
  private var pausedBelow = false
  private var recenterSince = -1L
  private var lastX = 0f
  private var lastY = 0f

  private var seekBaseSec = 0
  private var seekDurationSec = 0
  private var seekMinSec = 0
  private var seekMaxSec = 0
  private var seekStepSec = 10
  private var seekDeltaSec = 0
  private var seekCanCommit = false

  val isPreviewing: Boolean get() = phase == Phase.LOCKED_SEEK

  fun arm(nowMs: Long) {
    phase = Phase.ARMING
    armNeutralSince = -1L
    candidateSince = -1L
    recenterSince = -1L
    nextRepeatAt = Long.MAX_VALUE
    pausedBelow = false
    stepCount = 0
    seekDeltaSec = 0
    seekCanCommit = false
    lastX = 0f
    lastY = 0f
    if (isNeutral(0f, 0f)) armNeutralSince = nowMs
  }

  fun cancel(requireRecenter: Boolean = false, nowMs: Long = -1L): List<DuoRightStickEvent> {
    val events = mutableListOf<DuoRightStickEvent>()
    if (phase == Phase.LOCKED_SEEK) {
      events += DuoRightStickEvent.SeekCancel
    }
    phase = if (requireRecenter) Phase.WAIT_CENTER else Phase.ARMING
    armNeutralSince = if (requireRecenter) -1L else nowMs
    if (!requireRecenter) {
      lastX = 0f
      lastY = 0f
    }
    candidateSince = -1L
    recenterSince = -1L
    nextRepeatAt = Long.MAX_VALUE
    pausedBelow = false
    stepCount = 0
    seekDeltaSec = 0
    seekCanCommit = false
    return events
  }

  fun onBack(): Pair<Boolean, List<DuoRightStickEvent>> {
    if (phase != Phase.LOCKED_SEEK) return false to emptyList()
    return true to cancel(requireRecenter = true)
  }

  fun nextWakeDelayMs(nowMs: Long): Long? = when (phase) {
    Phase.ARMING -> if (armNeutralSince >= 0L) (armNeutralSince + ARM_HOLD_MS - nowMs).coerceAtLeast(1L) else null
    Phase.CANDIDATE -> if (candidateSince >= 0L) (candidateSince + TRIGGER_HOLD_MS - nowMs).coerceAtLeast(1L) else null
    Phase.LOCKED_VOLUME, Phase.LOCKED_SEEK -> {
      val recenterRem = if (recenterSince >= 0L) (recenterSince + RECENTER_HOLD_MS - nowMs).coerceAtLeast(1L) else Long.MAX_VALUE
      val repeatRem = if (!pausedBelow && nextRepeatAt < Long.MAX_VALUE) (nextRepeatAt - nowMs).coerceAtLeast(1L) else Long.MAX_VALUE
      minOf(recenterRem, repeatRem).takeIf { it < Long.MAX_VALUE }
    }
    Phase.WAIT_CENTER -> if (recenterSince >= 0L) (recenterSince + RECENTER_HOLD_MS - nowMs).coerceAtLeast(1L) else null
    Phase.IDLE -> null
  }

  fun update(
    x: Float,
    y: Float,
    nowMs: Long,
    mode: DuoRightStickMode,
    isMusic: Boolean,
    positionSec: Int,
    durationSec: Int,
    abLoopStartSec: Int? = null,
    abLoopEndSec: Int? = null,
    seekable: Boolean = durationSec > 0,
  ): List<DuoRightStickEvent> {
    if (!x.isFinite() || !y.isFinite() || mode == DuoRightStickMode.OFF) {
      return if (phase == Phase.LOCKED_SEEK) cancel(requireRecenter = false) else emptyList()
    }
    lastX = x.coerceIn(-1f, 1f)
    lastY = y.coerceIn(-1f, 1f)
    return step(nowMs, mode, isMusic, positionSec, durationSec, abLoopStartSec, abLoopEndSec, seekable)
  }

  fun tick(
    nowMs: Long,
    mode: DuoRightStickMode,
    isMusic: Boolean,
    positionSec: Int,
    durationSec: Int,
    abLoopStartSec: Int? = null,
    abLoopEndSec: Int? = null,
    seekable: Boolean = durationSec > 0,
  ): List<DuoRightStickEvent> {
    if (mode == DuoRightStickMode.OFF) {
      return if (phase == Phase.LOCKED_SEEK) cancel(requireRecenter = false) else emptyList()
    }
    return step(nowMs, mode, isMusic, positionSec, durationSec, abLoopStartSec, abLoopEndSec, seekable)
  }

  private fun step(
    nowMs: Long,
    mode: DuoRightStickMode,
    isMusic: Boolean,
    positionSec: Int,
    durationSec: Int,
    abLoopStartSec: Int?,
    abLoopEndSec: Int?,
    seekable: Boolean,
  ): List<DuoRightStickEvent> {
    val events = mutableListOf<DuoRightStickEvent>()
    val x = lastX
    val y = lastY
    val neutral = isNeutral(x, y)

    when (phase) {
      Phase.ARMING -> {
        if (neutral) {
          if (armNeutralSince < 0L) armNeutralSince = nowMs
          if (nowMs - armNeutralSince >= ARM_HOLD_MS) {
            phase = Phase.IDLE
            armNeutralSince = -1L
          }
        } else {
          armNeutralSince = -1L
        }
      }

      Phase.WAIT_CENTER -> {
        if (neutral) {
          if (recenterSince < 0L) recenterSince = nowMs
          if (nowMs - recenterSince >= RECENTER_HOLD_MS) {
            phase = Phase.IDLE
            recenterSince = -1L
          }
        } else {
          recenterSince = -1L
        }
      }

      Phase.IDLE -> {
        val cand = detectCandidate(x, y, mode)
        if (cand != null) {
          candidateVertical = cand.first
          candidateSign = cand.second
          candidateSince = nowMs
          phase = Phase.CANDIDATE
        }
      }

      Phase.CANDIDATE -> {
        val cand = detectCandidate(x, y, mode)
        if (cand == null || cand.first != candidateVertical || cand.second != candidateSign) {
          if (cand != null) {
            candidateVertical = cand.first
            candidateSign = cand.second
            candidateSince = nowMs
          } else {
            phase = Phase.IDLE
            candidateSince = -1L
          }
        } else if (nowMs - candidateSince >= TRIGGER_HOLD_MS) {
          lockedSign = candidateSign
          stepCount = 1
          pausedBelow = false
          recenterSince = -1L
          if (candidateVertical) {
            phase = Phase.LOCKED_VOLUME
            events += DuoRightStickEvent.VolumeStep(if (lockedSign < 0) 1 else -1)
            nextRepeatAt = nowMs + VOL_HOLD_MS
          } else {
            phase = Phase.LOCKED_SEEK
            seekBaseSec = positionSec.coerceAtLeast(0)
            seekDurationSec = durationSec.coerceAtLeast(0)
            seekCanCommit = seekable && seekDurationSec > 0
            seekMinSec = abLoopStartSec?.coerceIn(0, seekDurationSec) ?: 0
            seekMaxSec = abLoopEndSec?.coerceIn(seekMinSec, seekDurationSec) ?: seekDurationSec
            val firstStep = duoRightStickSeekStep(isMusic, stepCount)
            seekStepSec = firstStep
            val firstTarget = clampSeekTarget(seekBaseSec + lockedSign * firstStep)
            seekDeltaSec = firstTarget - seekBaseSec
            events += DuoRightStickEvent.SeekPreview(seekBaseSec, firstTarget, seekDeltaSec)
            val firstBoundary =
              seekCanCommit &&
                ((lockedSign > 0 && firstTarget >= seekMaxSec) || (lockedSign < 0 && firstTarget <= seekMinSec))
            nextRepeatAt = if (firstBoundary) Long.MAX_VALUE else nowMs + SEEK_HOLD_MS
          }
        }
      }

      Phase.LOCKED_VOLUME -> {
        if (neutral) {
          pausedBelow = true
          if (recenterSince < 0L) recenterSince = nowMs
          if (nowMs - recenterSince >= RECENTER_HOLD_MS) {
            phase = Phase.IDLE
            recenterSince = -1L
            nextRepeatAt = Long.MAX_VALUE
          }
          return events
        }
        recenterSince = -1L
        val reversed = (y * lockedSign) < -REVERSE_THRESHOLD
        val switchedAxis = abs(x) >= TRIGGER_MIN && abs(x) >= abs(y) * DOMINANCE_RATIO
        if (reversed || switchedAxis) {
          phase = Phase.WAIT_CENTER
          nextRepeatAt = Long.MAX_VALUE
          return events
        }
        val mag = y * lockedSign
        if (mag < PAUSE_BELOW) {
          pausedBelow = true
        } else if (pausedBelow && mag >= RESUME_AT) {
          pausedBelow = false
          nextRepeatAt = nowMs + VOL_REPEAT_MS
        }
        if (!pausedBelow && stepCount < VOL_MAX_STEPS && nowMs >= nextRepeatAt) {
          stepCount++
          events += DuoRightStickEvent.VolumeStep(if (lockedSign < 0) 1 else -1)
          nextRepeatAt = if (stepCount < VOL_MAX_STEPS) nowMs + VOL_REPEAT_MS else Long.MAX_VALUE
        }
      }

      Phase.LOCKED_SEEK -> {
        if (neutral) {
          pausedBelow = true
          if (recenterSince < 0L) recenterSince = nowMs
          if (nowMs - recenterSince >= RECENTER_HOLD_MS) {
            val target = clampSeekTarget(seekBaseSec + seekDeltaSec)
            if (seekCanCommit) {
              events += DuoRightStickEvent.SeekCommit(target)
            } else {
              events += DuoRightStickEvent.SeekCancel
            }
            phase = Phase.IDLE
            recenterSince = -1L
            nextRepeatAt = Long.MAX_VALUE
          }
          return events
        }
        recenterSince = -1L
        val reversed = (x * lockedSign) < -REVERSE_THRESHOLD
        val switchedAxis = abs(y) >= TRIGGER_MIN && abs(y) >= abs(x) * DOMINANCE_RATIO
        if (reversed || switchedAxis) {
          pausedBelow = true
          nextRepeatAt = Long.MAX_VALUE
          return events
        }
        val mag = x * lockedSign
        if (mag < PAUSE_BELOW) {
          pausedBelow = true
        } else if (pausedBelow && mag >= RESUME_AT) {
          pausedBelow = false
          nextRepeatAt = nowMs + SEEK_REPEAT_MS
        }
        if (!pausedBelow && nowMs >= nextRepeatAt) {
          val prevTarget = clampSeekTarget(seekBaseSec + seekDeltaSec)
          stepCount++
          val stepSec = duoRightStickSeekStep(isMusic, stepCount)
          val nextTarget = clampSeekTarget(prevTarget + lockedSign * stepSec)
          seekDeltaSec = nextTarget - seekBaseSec
          if (nextTarget != prevTarget) {
            events += DuoRightStickEvent.SeekPreview(seekBaseSec, nextTarget, seekDeltaSec)
          }
          val atBoundary =
            seekCanCommit &&
              ((lockedSign > 0 && nextTarget >= seekMaxSec) || (lockedSign < 0 && nextTarget <= seekMinSec))
          nextRepeatAt = if (atBoundary || nextTarget == prevTarget) Long.MAX_VALUE else nowMs + SEEK_REPEAT_MS
        }
      }
    }
    return events
  }

  private fun clampSeekTarget(raw: Int): Int {
    if (!seekCanCommit) return raw.coerceAtLeast(0)
    return raw.coerceIn(seekMinSec, seekMaxSec)
  }

  private fun isNeutral(x: Float, y: Float): Boolean =
    abs(x) <= ARM_DEADZONE && abs(y) <= ARM_DEADZONE

  private fun detectCandidate(x: Float, y: Float, mode: DuoRightStickMode): Pair<Boolean, Int>? {
    val ax = abs(x)
    val ay = abs(y)
    if (ay >= TRIGGER_MIN && ay >= ax * DOMINANCE_RATIO) {
      return true to if (y > 0f) 1 else -1
    }
    if (mode == DuoRightStickMode.VOLUME_AND_SEEK && ax >= TRIGGER_MIN && ax >= ay * DOMINANCE_RATIO) {
      return false to if (x > 0f) 1 else -1
    }
    return null
  }

  companion object {
    const val ARM_DEADZONE = 0.22f
    const val ARM_HOLD_MS = 80L
    const val TRIGGER_MIN = 0.55f
    const val DOMINANCE_RATIO = 1.6f
    const val TRIGGER_HOLD_MS = 70L
    const val PAUSE_BELOW = 0.40f
    const val RESUME_AT = 0.55f
    const val REVERSE_THRESHOLD = 0.22f
    const val RECENTER_HOLD_MS = 80L
    const val VOL_HOLD_MS = 400L
    const val VOL_REPEAT_MS = 180L
    const val VOL_MAX_STEPS = 5
    const val SEEK_HOLD_MS = 450L
    const val SEEK_REPEAT_MS = 250L
    const val MUSIC_SEEK_STEP = 5
    const val VIDEO_SEEK_STEP = 10
  }
}

/**
 * Pure monotonic-clock vertical scroll controller for the right stick on browsing screens.
 * Pushing up (y < 0) scrolls upward (negative delta); pushing down (y > 0) scrolls downward.
 * Speed ramps smoothly with sustained hold duration up to a fixed cap.
 */
internal class DuoBrowserScrollStick {
  private var lastY = 0f
  private var heldSign = 0
  private var heldSince = -1L
  private var lastTickAt = -1L

  val isActive: Boolean get() = heldSign != 0

  fun reset() {
    lastY = 0f
    heldSign = 0
    heldSince = -1L
    lastTickAt = -1L
  }

  fun update(y: Float, nowMs: Long): Boolean {
    if (!y.isFinite()) {
      reset()
      return false
    }
    lastY = y.coerceIn(-1f, 1f)
    val mag = abs(lastY)
    if (mag <= DEADZONE) {
      heldSign = 0
      heldSince = -1L
      lastTickAt = -1L
      return false
    }
    val sign = if (lastY > 0f) 1 else -1
    if (sign != heldSign) {
      heldSign = sign
      heldSince = nowMs
      lastTickAt = nowMs
    }
    return true
  }

  fun speedDpPerSec(nowMs: Long): Float {
    if (heldSign == 0 || heldSince < 0L) return 0f
    val mag = abs(lastY)
    if (mag <= DEADZONE) return 0f
    val strength = ((mag - DEADZONE) / (1f - DEADZONE)).coerceIn(0f, 1f)
    val heldMs = (nowMs - heldSince).coerceAtLeast(0L)
    val ramp = (heldMs.toFloat() / RAMP_DURATION_MS).coerceIn(0f, 1f)
    val eased = ramp * ramp
    val baseSpeed = MIN_SPEED_DP_S + (MAX_SPEED_DP_S - MIN_SPEED_DP_S) * eased
    return baseSpeed * (0.45f + 0.55f * strength)
  }

  fun stepPx(nowMs: Long, density: Float): Float {
    if (heldSign == 0 || heldSince < 0L || density <= 0f) return 0f
    val dtMs = if (lastTickAt < 0L) FRAME_MS else (nowMs - lastTickAt).coerceIn(1L, MAX_DT_MS)
    lastTickAt = nowMs
    val speedPx = speedDpPerSec(nowMs) * density
    return heldSign * speedPx * (dtMs / 1000f)
  }

  companion object {
    const val DEADZONE = 0.22f
    const val MIN_SPEED_DP_S = 260f
    const val MAX_SPEED_DP_S = 1900f
    const val RAMP_DURATION_MS = 1_200L
    const val FRAME_MS = 16L
    const val MAX_DT_MS = 50L
  }
}

internal data class DuoItemSnapshot(val key: Any?, val bounds: DuoBounds)
internal data class DuoFocusAnchor(val key: Any?, val bounds: DuoBounds)

internal fun resolveRememberedDuoItem(visible: List<DuoItemSnapshot>, anchor: DuoFocusAnchor?): Int {
  if (anchor == null) return -1
  if (anchor.key != null) return visible.indexOfFirst { it.key == anchor.key }
  val a = anchor.bounds
  var nearest = maxOf(24f, minOf(a.width, a.height) * 0.35f)
  var result = -1
  visible.forEachIndexed { index, item ->
    val b = item.bounds
    if (item.key != null || kotlin.math.abs(a.width - b.width) > a.width * .25f ||
      kotlin.math.abs(a.height - b.height) > a.height * .25f) return@forEachIndexed
    val distance = kotlin.math.hypot(a.x - b.x + (a.width - b.width)/2, a.y - b.y + (a.height - b.height)/2)
    if (distance <= nearest) {
      nearest = distance
      result = index
    }
  }
  return result
}

internal enum class DuoFadeTarget { FADE_OUT_EXITING, FADE_IN_INCOMING }

internal fun duoHandoffFadeTarget(exitingOrder: Long, incomingOrder: Long): DuoFadeTarget =
  if (exitingOrder > incomingOrder) DuoFadeTarget.FADE_OUT_EXITING else DuoFadeTarget.FADE_IN_INCOMING

internal enum class DuoMusicAction {
  PREV_TRACK, NEXT_TRACK, TOGGLE_PLAY_PAUSE, TOGGLE_QUEUE,
  TOGGLE_MORE, TOGGLE_FAVORITE, DISMISS_SHEET, CANCEL_OR_BACK, PASS_THROUGH, CONSUME,
}

internal fun resolveDuoMusicKey(
  key: DuoKey, hasOverlay: Boolean, isPlaylistSheet: Boolean, isMoreSheet: Boolean,
): DuoMusicAction {
  if (key.directional || key == DuoKey.OK || (hasOverlay && key == DuoKey.BACK)) return DuoMusicAction.PASS_THROUGH
  if (hasOverlay) {
    val sameSheet = (key == DuoKey.AUDIO && isPlaylistSheet) || (key == DuoKey.SELECT && isMoreSheet)
    return if (sameSheet) DuoMusicAction.DISMISS_SHEET else DuoMusicAction.CONSUME
  }
  return when (key) {
    DuoKey.PREV -> DuoMusicAction.PREV_TRACK
    DuoKey.NEXT -> DuoMusicAction.NEXT_TRACK
    DuoKey.TAB_LEFT, DuoKey.TAB_RIGHT -> DuoMusicAction.CONSUME
    DuoKey.MENU -> DuoMusicAction.TOGGLE_PLAY_PAUSE
    DuoKey.SUB -> DuoMusicAction.TOGGLE_FAVORITE
    DuoKey.AUDIO -> DuoMusicAction.TOGGLE_QUEUE
    DuoKey.SELECT -> DuoMusicAction.TOGGLE_MORE
    DuoKey.BACK -> DuoMusicAction.CANCEL_OR_BACK
    else -> DuoMusicAction.PASS_THROUGH
  }
}
