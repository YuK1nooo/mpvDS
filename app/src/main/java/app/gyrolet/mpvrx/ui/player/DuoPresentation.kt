// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import android.app.Presentation
import android.content.Intent
import android.net.Uri
import android.util.AndroidRuntimeException
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.util.Log
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.gyrolet.mpvrx.R

internal val LocalDuoInput = staticCompositionLocalOf<DuoPresentation?> { null }

/** One lower focus tree, sharing the Activity's result registry, navigation and ViewModels. */
private val nextWindowOrder = java.util.concurrent.atomic.AtomicLong()

internal class DuoPresentation(
  private val host: AppCompatActivity,
  display: Display,
  private val browserSpan: DuoBrowserSpan?,
  private val body: @Composable () -> Unit,
) : Presentation(host, display, android.R.style.Theme_Material_NoActionBar_Fullscreen) {
  val windowOrder = nextWindowOrder.incrementAndGet()
  val cursor = DuoBrowserCursor()
  private val stick = DuoStick()
  private val rightStick = DuoRightStick()
  private val browserScrollStick = DuoBrowserScrollStick()
  private var rightStickDeviceId = Int.MIN_VALUE
  private var rightStickAxes: Pair<InputDevice.MotionRange, InputDevice.MotionRange>? = null
  private var rightStickBackConsumed = false
  var rightStickTarget: DuoRightStickTarget? = null
    set(value) {
      if (field !== value) {
        cancelRightStick(requireRecenter = false)
        if (value != null) stopBrowserScroll()
        field = value
        if (value != null) {
          rightStick.arm(android.os.SystemClock.uptimeMillis())
          scheduleRightStickTick()
        }
      }
    }
  private lateinit var root: ComposeView
  var browser: ((DuoKey) -> Boolean)? = null
  var console: ((DuoKey) -> Boolean)? = null
  var dismissPlayerSheet: (() -> Unit)? = null
  private var move: ((FocusDirection) -> Unit)? = null
  private var focused = false
  private val modalBack = object : androidx.activity.OnBackPressedCallback(true) {
    override fun handleOnBackPressed() { modals.back() }
  }
  val modals: DuoModals = DuoModals { active ->
    generation++
    clearHeldInput()
    browserSpan?.setModal(active)
    if (active) {
      cursor.suspended = true
      cursor.clear()
    } else if (!exiting && (focused || host.hasWindowFocus())) {
      cursor.suspended = false
    }
    DuoMusicBridge.modalActive = active
    if (!active && ::root.isInitialized) root.post { rearmRightStick() }
    modalBack.remove()
    if (active) host.onBackPressedDispatcher.addCallback(host, modalBack)
  }
  var exiting = false
  var contentOnly = false
  private val accepting get() = !exiting && !modals.active && isShowing && (focused || host.hasWindowFocus())
  private var generation = 0
  val shortcuts = androidx.compose.runtime.mutableStateMapOf<DuoKey, () -> Unit>()
  private val directions = DuoDirections()
  private val leftTrigger = DuoTrigger(DuoKey.TAB_LEFT)
  private val rightTrigger = DuoTrigger(DuoKey.TAB_RIGHT)
  private var repeating: DuoKey? = null
  private val repeatDirection = object : Runnable {
    override fun run() {
      val key = repeating ?: return
      if (!accepting || !root.isAttachedToWindow || !root.isShown) return
      enqueue(key, android.os.SystemClock.uptimeMillis(), repeated = true)
      root.postDelayed(this, if (key.shoulder) 360L else 105L)
    }
  }

  private fun syncDirection(time: Long) {
    val next = directions.current
    if (next == repeating) return
    root.removeCallbacks(repeatDirection)
    repeating = next
    if (next != null) {
      enqueue(next, time)
      root.postDelayed(repeatDirection, if (next.shoulder) 480L else 330L)
    }
  }

  private val rightStickTick = Runnable {
    val target = rightStickTarget ?: return@Runnable
    if (!accepting || !root.isAttachedToWindow || !root.isShown || target.isBlocked()) {
      cancelRightStick(requireRecenter = false)
      return@Runnable
    }
    val now = android.os.SystemClock.uptimeMillis()
    val events = rightStick.tick(
      nowMs = now,
      mode = target.mode(),
      isMusic = target.isMusic,
      positionSec = target.positionSec(),
      durationSec = target.durationSec(),
      abLoopStartSec = target.abLoopStartSec(),
      abLoopEndSec = target.abLoopEndSec(),
    )
    dispatchRightStickEvents(target, events)
    scheduleRightStickTick()
  }

  private fun scheduleRightStickTick() {
    if (!::root.isInitialized) return
    root.removeCallbacks(rightStickTick)
    if (rightStickTarget?.isBlocked?.invoke() != false || !accepting || !root.isShown) return
    val delay = rightStick.nextWakeDelayMs(android.os.SystemClock.uptimeMillis()) ?: return
    root.postDelayed(rightStickTick, delay)
  }

  private fun dispatchRightStickEvents(target: DuoRightStickTarget, events: List<DuoRightStickEvent>) {
    for (event in events) {
      when (event) {
        is DuoRightStickEvent.VolumeStep -> target.onVolumeStep(event.delta)
        is DuoRightStickEvent.SeekPreview -> target.onSeekPreview(event.baseSec, event.targetSec, event.deltaSec)
        is DuoRightStickEvent.SeekCommit -> target.onSeekCommit(event.targetSec)
        DuoRightStickEvent.SeekCancel -> target.onSeekCancel()
      }
    }
  }

  fun cancelRightStick(requireRecenter: Boolean = false) {
    if (::root.isInitialized) root.removeCallbacks(rightStickTick)
    val target = rightStickTarget
    val events = rightStick.cancel(requireRecenter, android.os.SystemClock.uptimeMillis())
    if (target != null && events.isNotEmpty()) dispatchRightStickEvents(target, events)
    scheduleRightStickTick()
  }

  private var lastRightStickBlocked = false
  fun rearmRightStick() {
    if (rightStickTarget?.isBlocked?.invoke() != false) return
    lastRightStickBlocked = false
    rightStick.arm(android.os.SystemClock.uptimeMillis())
    scheduleRightStickTick()
  }

  private fun resolveRightStickAxes(event: MotionEvent): Pair<InputDevice.MotionRange, InputDevice.MotionRange>? {
    val device = event.device ?: return null
    if (device.id == rightStickDeviceId) return rightStickAxes
    val changedDevice = rightStickDeviceId != Int.MIN_VALUE
    rightStickDeviceId = device.id
    fun centeredPair(axisX: Int, axisY: Int): Pair<InputDevice.MotionRange, InputDevice.MotionRange>? {
      val rx = device.getMotionRange(axisX, event.source) ?: device.getMotionRange(axisX) ?: return null
      val ry = device.getMotionRange(axisY, event.source) ?: device.getMotionRange(axisY) ?: return null
      if (rx.min >= -0.5f || rx.max <= 0.5f || ry.min >= -0.5f || ry.max <= 0.5f) return null
      return rx to ry
    }
    rightStickAxes = centeredPair(MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ)
      ?: centeredPair(MotionEvent.AXIS_RX, MotionEvent.AXIS_RY)
    if (changedDevice && rightStickTarget != null) {
      rightStick.arm(android.os.SystemClock.uptimeMillis())
      scheduleRightStickTick()
    }
    Log.i("mpvRx-Duo", "Right stick axes for device ${device.id} (${device.name}): ${rightStickAxes?.let { "${it.first.axis}/${it.second.axis}" } ?: "none"}")
    return rightStickAxes
  }

  private fun normalizeAxis(value: Float, range: InputDevice.MotionRange): Float {
    val center = (range.min + range.max) * 0.5f
    val half = ((range.max - range.min) * 0.5f).takeIf { it > 0.001f } ?: return 0f
    return ((value - center) / half).coerceIn(-1f, 1f)
  }

  private val browserScrollTick = object : Runnable {
    override fun run() {
      if (!accepting || rightStickTarget != null || !browserScrollStick.isActive ||
        !::root.isInitialized || !root.isAttachedToWindow || !root.isShown
      ) {
        browserScrollStick.reset()
        return
      }
      val now = android.os.SystemClock.uptimeMillis()
      val density = root.resources.displayMetrics.density
      val deltaPx = browserScrollStick.stepPx(now, density)
      if (deltaPx != 0f) {
        if (cursor.scrollVertical(deltaPx)) {
          browserSpan?.invalidateCursor()
        }
      }
      root.postDelayed(this, DuoBrowserScrollStick.FRAME_MS)
    }
  }

  private fun stopBrowserScroll() {
    if (::root.isInitialized) root.removeCallbacks(browserScrollTick)
    browserScrollStick.reset()
    cursor.releaseRightStickPull()
  }

  private fun clearHeldInput() {
    if (::root.isInitialized) {
      root.removeCallbacks(repeatDirection)
      root.removeCallbacks(rightStickTick)
      root.removeCallbacks(browserScrollTick)
    }
    repeating = null
    directions.reset()
    stick.reset()
    leftTrigger.reset()
    rightTrigger.reset()
    browserScrollStick.reset()
    cursor.releaseRightStickPull()
    cancelRightStick(requireRecenter = false)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setCancelable(false)
    val frame = requireNotNull(window)
    frame.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    frame.setWindowAnimations(0)
    frame.decorView.apply {
      setViewTreeLifecycleOwner(host)
      setViewTreeViewModelStoreOwner(host)
      setViewTreeSavedStateRegistryOwner(host)
      setViewTreeOnBackPressedDispatcherOwner(host)
    }
    root = ComposeView(context).apply {
      setBackgroundColor(Color.BLACK)
      id = R.id.duo_controls
      setContent {
        val manager = LocalFocusManager.current
        val input = LocalInputModeManager.current
        val contentHasFocus = remember { mutableStateOf(false) }
        DisposableEffect(manager, input) {
          move = { direction ->
            input.requestInputMode(InputMode.Keyboard)
            // Only seed focus when the page has no focused item yet. Falling back to Enter at a
            // directional boundary can jump back into a bar the user just left (for example a
            // self-drawn settings back button) instead of stopping at the edge.
            if (!manager.moveFocus(direction) && !contentHasFocus.value) {
              manager.moveFocus(FocusDirection.Enter)
            }
          }
          onDispose { move = null }
        }
        val hostUriHandler = remember(host) {
          object : UriHandler {
            override fun openUri(uri: String) {
              val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
              try {
                host.startActivity(intent)
              } catch (_: AndroidRuntimeException) {
                host.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
              }
            }
          }
        }
        CompositionLocalProvider(
          LocalDuoInput provides this@DuoPresentation,
          LocalActivity provides host,
          LocalActivityResultRegistryOwner provides host,
          LocalOnBackPressedDispatcherOwner provides host,
          LocalContext provides host,
          LocalUriHandler provides hostUriHandler,
        ) {
          Box(
            Modifier
              .fillMaxSize()
              .onFocusChanged { contentHasFocus.value = it.hasFocus },
          ) { body() }
        }
      }
    }
    val windowHost = LidAudioWindowHostView(context)
    val content =
      if (android.os.Build.VERSION.SDK_INT >= 29 && browserSpan != null) browserSpan.wrap(root)
      else root
    setContentView(windowHost.wrap(content))
    WindowCompat.getInsetsController(frame, root).hide(WindowInsetsCompat.Type.systemBars())
  }

  fun requestControlFocus() {
    cursor.suspended = false
    root.post {
      rearmRightStick()
      if (isShowing && root.isAttachedToWindow) root.getChildAt(0)?.requestFocus()
    }
  }

  fun suspendInput() {
    cursor.suspended = true
    generation++
    focused = false
    cursor.clear()
    clearHeldInput()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (!hasFocus) suspendInput()
    else {
      focused = true
      cursor.suspended = modals.active
      rearmRightStick()
    }
  }

  override fun onStop() {
    suspendInput()
    super.onStop()
  }

  override fun dispatchKeyEvent(event: KeyEvent) = routeKey(event) || super.dispatchKeyEvent(event)
  override fun dispatchGenericMotionEvent(event: MotionEvent) = routeMotion(event) || super.dispatchGenericMotionEvent(event)

  @Suppress("OVERRIDE_DEPRECATION")
  override fun onBackPressed() {
    if (!modals.back() && accepting) host.onBackPressedDispatcher.onBackPressed()
  }

  fun routeKey(event: KeyEvent): Boolean {
    if (exiting) return true
    val key = when (event.keyCode) {
      KeyEvent.KEYCODE_DPAD_UP -> DuoKey.UP
      KeyEvent.KEYCODE_DPAD_DOWN -> DuoKey.DOWN
      KeyEvent.KEYCODE_DPAD_LEFT -> DuoKey.LEFT
      KeyEvent.KEYCODE_DPAD_RIGHT -> DuoKey.RIGHT
      KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> DuoKey.OK
      KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> DuoKey.BACK
      KeyEvent.KEYCODE_BUTTON_L1 -> DuoKey.PREV
      KeyEvent.KEYCODE_BUTTON_R1 -> DuoKey.NEXT
      KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_MENU -> DuoKey.MENU
      KeyEvent.KEYCODE_BUTTON_SELECT -> DuoKey.SELECT
      KeyEvent.KEYCODE_BUTTON_L2 -> DuoKey.TAB_LEFT
      KeyEvent.KEYCODE_BUTTON_R2 -> DuoKey.TAB_RIGHT
      KeyEvent.KEYCODE_BUTTON_X -> DuoKey.SUB
      KeyEvent.KEYCODE_BUTTON_Y -> DuoKey.AUDIO
      else -> return false
    }
    // Thor can keep the Activity focused while a lower dialog owns navigation.
    // Consume the entire press, including repeats, before queuing any page action.
    if (modals.active) {
      val down = event.action == KeyEvent.ACTION_DOWN && !event.isCanceled
      if (modals.key(key, down, event.repeatCount > 0)) return true
      if (key == DuoKey.BACK && down && event.repeatCount == 0) {
        cursor.preferAutoFocus = true
        modals.back()
      }
      return true
    }
    if (key == DuoKey.BACK) {
      if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && !event.isCanceled) {
        val (consumed, events) = rightStick.onBack()
        if (consumed) {
          rightStickBackConsumed = true
          rightStickTarget?.let { dispatchRightStickEvents(it, events) }
          scheduleRightStickTick()
          return true
        }
      } else if (rightStickBackConsumed) {
        if (event.action == KeyEvent.ACTION_UP || event.isCanceled) rightStickBackConsumed = false
        return true
      }
    }
    if (!accepting || event.repeatCount > 0 && event.action == KeyEvent.ACTION_DOWN) return true
    val down = event.action == KeyEvent.ACTION_DOWN && !event.isCanceled
    when {
      key.directional || key == DuoKey.PREV || key == DuoKey.NEXT -> {
        directions.button(key, down)
        syncDirection(event.eventTime)
      }
      key == DuoKey.TAB_LEFT || key == DuoKey.TAB_RIGHT -> {
        val trigger = if (key == DuoKey.TAB_LEFT) leftTrigger else rightTrigger
        trigger.update(pressed = down)
        directions.button(key, trigger.held)
        syncDirection(event.eventTime)
      }
      down -> enqueue(key, event.eventTime)
    }
    return true
  }

  fun routeMotion(event: MotionEvent): Boolean {
    if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) && !event.isFromSource(InputDevice.SOURCE_GAMEPAD)) return false
    if (event.actionMasked == MotionEvent.ACTION_CANCEL) clearHeldInput()
    if (accepting && event.actionMasked == MotionEvent.ACTION_MOVE && event.pointerCount > 0) {
      directions.motion(stick.move(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y),
        event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y)))
      leftTrigger.update(value = maxOf(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE)))
      rightTrigger.update(value = maxOf(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS)))
      directions.button(DuoKey.TAB_LEFT, leftTrigger.held)
      directions.button(DuoKey.TAB_RIGHT, rightTrigger.held)
      syncDirection(event.eventTime)
      val target = rightStickTarget
      val blocked = target?.isBlocked?.invoke() == true
    if (lastRightStickBlocked && !blocked) rearmRightStick()
    lastRightStickBlocked = blocked
    if (target != null && !blocked) {
        stopBrowserScroll()
        val pair = resolveRightStickAxes(event)
        if (pair != null) {
          val rx = normalizeAxis(event.getAxisValue(pair.first.axis), pair.first)
          val ry = normalizeAxis(event.getAxisValue(pair.second.axis), pair.second)
          val events = rightStick.update(
            x = rx,
            y = ry,
            nowMs = android.os.SystemClock.uptimeMillis(),
            mode = target.mode(),
            isMusic = target.isMusic,
            positionSec = target.positionSec(),
            durationSec = target.durationSec(),
            abLoopStartSec = target.abLoopStartSec(),
            abLoopEndSec = target.abLoopEndSec(),
          )
          dispatchRightStickEvents(target, events)
          scheduleRightStickTick()
        }
      } else {
        if (rightStick.isPreviewing) cancelRightStick(requireRecenter = false)
        if (target == null && cursor.panes.isNotEmpty()) {
          val pair = resolveRightStickAxes(event)
          if (pair != null) {
            val ry = normalizeAxis(event.getAxisValue(pair.second.axis), pair.second)
            val wasActive = browserScrollStick.isActive
            val nowActive = browserScrollStick.update(ry, android.os.SystemClock.uptimeMillis())
            if (nowActive && !wasActive) {
              root.removeCallbacks(browserScrollTick)
              root.post(browserScrollTick)
            } else if (!nowActive && wasActive) {
              stopBrowserScroll()
            }
          }
        } else if (browserScrollStick.isActive) {
          stopBrowserScroll()
        }
      }
    }
    return true
  }

  private fun enqueue(key: DuoKey, time: Long, repeated: Boolean = false) {
    if (!accepting || !stick.accept(key, time)) return
    val token = generation
    root.post {
      if (token != generation || !accepting || !root.isAttachedToWindow || host.isFinishing || host.isDestroyed) return@post
      if (repeated && key != repeating) return@post
      // A new action ends a held direction before another page or modal can receive it.
      if (!key.directional && !key.shoulder && repeating != null) {
        directions.reset()
        syncDirection(time)
      }
      if (console?.invoke(key) == true) return@post
      if (contentOnly && cursor.items.isEmpty() && (key.directional || key == DuoKey.OK)) return@post
      if (cursor.handle(key)) return@post
      if (!key.directional && key != DuoKey.OK && key != DuoKey.BACK) {
        val shortcut = shortcuts[key]
        if (shortcut != null) {
          shortcut()
          return@post
        }
        if (browser != null) {
          val _ = browser?.invoke(key)
          return@post
        }
        if (!key.allowDefaultFocus()) {
          return@post
        }
      }
      if (key == DuoKey.BACK) {
        cursor.preferAutoFocus = true
        host.onBackPressedDispatcher.onBackPressed()
        return@post
      }
      // Navigate the lower Compose tree directly. Never inject a joystick key into Activity/MPV.
      try {
        when (key) {
          DuoKey.UP -> move?.invoke(FocusDirection.Up)
          DuoKey.DOWN -> move?.invoke(FocusDirection.Down)
          DuoKey.LEFT -> move?.invoke(FocusDirection.Left)
          DuoKey.RIGHT -> move?.invoke(FocusDirection.Right)

          DuoKey.OK -> {
            val target = root.getChildAt(0) ?: return@post
            target.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
            target.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
          }
          else -> Unit
        }
      } catch (failure: IllegalStateException) {
        Log.w("mpvRx-Duo", "Focus target changed while handling $key", failure)
      }
    }
  }
}

internal class DuoRightStickTarget(
  val isMusic: Boolean,
  val mode: () -> DuoRightStickMode,
  val isBlocked: () -> Boolean,
  val positionSec: () -> Int,
  val durationSec: () -> Int,
  val abLoopStartSec: () -> Int? = { null },
  val abLoopEndSec: () -> Int? = { null },
  val onVolumeStep: (Int) -> Unit,
  val onSeekPreview: (baseSec: Int, targetSec: Int, deltaSec: Int) -> Unit,
  val onSeekCommit: (targetSec: Int) -> Unit,
  val onSeekCancel: () -> Unit,
)
