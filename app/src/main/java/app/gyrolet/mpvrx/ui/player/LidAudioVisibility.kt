// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import app.gyrolet.mpvrx.ui.player.controls.components.sheets.readMediaOutputDevices
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlinx.coroutines.flow.StateFlow

/**
 * A view container that reports window/ancestor visibility changes on every supported API.
 * Presentation.hide() keeps its view tree attached, so View.onWindowVisibilityChanged (and the
 * visibility propagation caused by hiding the dialog decor) is the event source that does not
 * depend on API 34's ViewTreeObserver listener.
 */
internal interface LidAudioWindowVisibilitySource {
  fun addWindowVisibilityListener(listener: () -> Unit)

  fun removeWindowVisibilityListener(listener: () -> Unit)
}

internal class LidAudioWindowHostView
@JvmOverloads
constructor(
  context: Context,
  attrs: android.util.AttributeSet? = null,
  defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr), LidAudioWindowVisibilitySource {
  private val listeners = mutableListOf<() -> Unit>()

  fun wrap(child: View): View {
    (child.parent as? ViewGroup)?.removeView(child)
    addView(
      child,
      LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
    )
    return this
  }

  override fun addWindowVisibilityListener(listener: () -> Unit) {
    if (!listeners.contains(listener)) listeners.add(listener)
  }

  override fun removeWindowVisibilityListener(listener: () -> Unit) {
    listeners.remove(listener)
  }

  override fun onWindowVisibilityChanged(visibility: Int) {
    super.onWindowVisibilityChanged(visibility)
    dispatchVisibilityChanged()
  }

  override fun onVisibilityChanged(
    changedView: View,
    visibility: Int,
  ) {
    super.onVisibilityChanged(changedView, visibility)
    dispatchVisibilityChanged()
  }

  private fun dispatchVisibilityChanged() {
    listeners.toList().forEach { it() }
  }
}

private fun findWindowVisibilitySource(view: View): LidAudioWindowVisibilitySource? {
  var current: View? = view
  while (current != null) {
    if (current is LidAudioWindowVisibilitySource) return current
    current = current.parent as? View
  }
  return null
}

/**
 * API-34-only ViewTreeObserver listener. The nested listener type only exists on API 34+, so
 * both the type reference and registration live inside this version-gated object; callers hold
 * an opaque registration token and never reference the listener type on older releases.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private object Api34WindowVisibility {
  private class Registration(
    val observer: ViewTreeObserver,
    val listener: ViewTreeObserver.OnWindowVisibilityChangeListener,
  )

  fun register(
    view: View,
    onChange: () -> Unit,
  ): Any {
    val observer = view.viewTreeObserver
    val listener = ViewTreeObserver.OnWindowVisibilityChangeListener { onChange() }
    observer.addOnWindowVisibilityChangeListener(listener)
    return Registration(observer, listener)
  }

  fun observerOf(token: Any): ViewTreeObserver? = (token as? Registration)?.observer

  fun unregister(token: Any) {
    val registration = token as? Registration ?: return
    if (registration.observer.isAlive) {
      registration.observer.removeOnWindowVisibilityChangeListener(registration.listener)
    }
  }
}

/**
 * True only when this window can actually present UI: started, attached and shown in a visible
 * window on an interactive, unlocked, ON display. Playback is not consulted here.
 */
internal fun isWindowRenderVisible(view: View): Boolean {
  return shouldRenderLidAudioUi(windowRenderState(view))
}

internal fun windowRenderState(view: View): LidAudioWindowState {
  val lifecycle = view.findViewTreeLifecycleOwner()?.lifecycle
  val power = view.context.getSystemService(Context.POWER_SERVICE) as? PowerManager
  val keyguard = view.context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
  return LidAudioWindowState(
    lifecycleStarted = lifecycle == null || lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
    windowVisible = view.isAttachedToWindow && view.isShown && view.windowVisibility == View.VISIBLE,
    displayOn = view.display?.state == Display.STATE_ON,
    interactive = power?.isInteractive == true,
    keyguardLocked = keyguard?.isDeviceLocked == true,
  )
}

/**
 * Tracks the window instances currently showing playback UI. Main-thread only: entries are
 * registered by [rememberWindowRenderVisible] and removed with the composition.
 */
internal object LidAudioRenderRegistry {
  private val entries = mutableMapOf<Any, Boolean>()
  private val viewIds = java.util.WeakHashMap<View, String>()
  private var nextWindowId = 0L
  private val anyVisibleState = mutableStateOf(false)
  val anyVisible: Boolean
    get() = anyVisibleState.value

  /** Stable per-window identity for the lifetime of a view; shared by all its subscribers. */
  fun windowId(view: View): String =
    viewIds.getOrPut(view) { "window-${++nextWindowId}" }

  fun update(
    token: Any,
    visible: Boolean,
  ) {
    entries[token] = visible
    recompute()
  }

  fun remove(token: Any) {
    if (entries.remove(token) != null) recompute()
  }

  private fun recompute() {
    val next = entries.values.any { it }
    if (anyVisibleState.value != next) anyVisibleState.value = next
  }
}

/** Collects a flow only while at least one playback window is render-visible.
 * The last value is retained while hidden and the current state arrives on resume.
 */
@Composable
internal fun <T> StateFlow<T>.collectAsStateRenderVisible(
  initial: T,
  visible: Boolean,
  onUpdate: (() -> Unit)? = null,
): State<T> =
  produceState(initial, this, visible) {
    if (visible) {
      this@collectAsStateRenderVisible.collect {
        value = it
        onUpdate?.invoke()
      }
    }
  }

/**
 * Compose-observed render visibility for a playback window. Stops UI frame/sampling work when
 * both the window and its display are off, while the service continues audio playback untouched.
 */
@Composable
internal fun rememberWindowRenderVisible(
    musicSide: LidAudioWindowKind? = null,
    host: Any? = null,
): Boolean {
  val view = LocalView.current
  val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  val gate = remember(view) { LidAudioVisibilityGate() }
  val windowId = remember(view) { LidAudioRenderRegistry.windowId(view) }
  val windowSource = remember(view) { findWindowVisibilitySource(view) }
  var visible by remember(view) {
    gate.update(windowRenderState(view))
    mutableStateOf(gate.visible)
  }
  val token = remember(view) { Any() }
  DisposableEffect(view, lifecycleOwner, musicSide, host) {
    val handler = Handler(Looper.getMainLooper())
    var lastRecorded: Boolean? = null
    var api34Registration: Any? = null
    var api34Observer: ViewTreeObserver? = null
    lateinit var refresh: () -> Unit

    fun syncApi34TreeObserver() {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
      if (windowSource != null) return
      val current = view.viewTreeObserver
      if (api34Observer === current) return
      api34Registration?.let { token -> Api34WindowVisibility.unregister(token) }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        api34Registration = Api34WindowVisibility.register(view) { refresh() }
        api34Observer = Api34WindowVisibility.observerOf(api34Registration!!)
      }
    }

    refresh = {
      // Re-attach to a replaced ViewTreeObserver (detach/attach or root replacement).
      syncApi34TreeObserver()
      val next = gate.update(windowRenderState(view))
      if (lastRecorded != next) {
        lastRecorded = next
        LidAudioPowerPerf.onWindowVisibility(
          token = token,
          visible = next,
          windowId = windowId,
          nowMs = SystemClock.uptimeMillis(),
        )
      }
      if (musicSide != null && host != null) {
                val attached = view.isAttachedToWindow && view.display != null
                MusicLid.window(token, host, musicSide, next.takeIf { attached })
            }
            LidAudioRenderRegistry.update(token, next)
      if (next != visible) visible = next
    }

    val lifecycleObserver = LifecycleEventObserver { _, _ -> refresh() }
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

    val attachListener = object : View.OnAttachStateChangeListener {
      override fun onViewAttachedToWindow(v: View) = refresh()
      override fun onViewDetachedFromWindow(v: View) = refresh()
    }
    view.addOnAttachStateChangeListener(attachListener)

    val sourceListener = { refresh() }
    if (windowSource != null) windowSource.addWindowVisibilityListener(sourceListener)

    val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> refresh() }
    view.addOnLayoutChangeListener(layoutListener)

    val displayManager = view.context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    val displayListener = object : DisplayManager.DisplayListener {
      override fun onDisplayAdded(displayId: Int) = Unit
      override fun onDisplayRemoved(displayId: Int) {
        refresh()
      }
      override fun onDisplayChanged(displayId: Int) {
        refresh()
      }
    }
    displayManager?.registerDisplayListener(displayListener, handler)

    val screenReceiver = object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        refresh()
      }
    }
    val registered = runCatching {
      ContextCompat.registerReceiver(
        view.context,
        screenReceiver,
        IntentFilter().apply {
          addAction(Intent.ACTION_SCREEN_OFF)
          addAction(Intent.ACTION_SCREEN_ON)
          addAction(Intent.ACTION_USER_PRESENT)
        },
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
    }.isSuccess

    refresh()

    onDispose {
      if (musicSide != null && host != null) MusicLid.window(token, host, musicSide, null)
            LidAudioRenderRegistry.remove(token)
      LidAudioPowerPerf.onWindowRemoved(token, SystemClock.uptimeMillis())
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      view.removeOnAttachStateChangeListener(attachListener)
      if (windowSource != null) windowSource.removeWindowVisibilityListener(sourceListener)
      api34Registration?.let { token ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          Api34WindowVisibility.unregister(token)
        }
      }
      view.removeOnLayoutChangeListener(layoutListener)
      displayManager?.unregisterDisplayListener(displayListener)
      if (registered) {
        val _ = runCatching { view.context.unregisterReceiver(screenReceiver) }
      }
    }
  }
  return visible
}

internal fun configureMusicTrace(context: Context) {
    if (!LidAudioPowerPerf.enabled) {
        MusicTrace.reset()
        return
    }
    val app = context.applicationContext
    MusicTrace.reset(SystemClock::elapsedRealtime) {
        val up = SystemClock.uptimeMillis()
        val stamp = MusicStamp(
            SystemClock.elapsedRealtime(), up, android.os.Process.getElapsedCpuTime(),
            LidAudioPowerPerf.snapshot(up)["wakeLockMs"] ?: 0L,
        )
        // Query only route types, off the visibility callback. Never retain device identifiers.
        java.util.concurrent.ForkJoinPool.commonPool().execute {
            stamp.route = runCatching {
                val manager = app.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                manager.readMediaOutputDevices()?.joinToString { it.type.toString() }?.ifEmpty { "?" }
            }.getOrNull() ?: "?"
        }
        stamp
    }
}
