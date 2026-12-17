// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.lifecycle.lifecycleScope
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Only controls move to display 2. Android and mpv retain the original playback surface. */
internal class DuoHost(
  private val activity: AppCompatActivity,
  private val prefs: PlayerPreferences,
  private val allowed: () -> Boolean,
  private val setActive: (Boolean) -> Unit,
  private val browserSpan: DuoBrowserSpan? = null,
  private val video: () -> Boolean = { false },
  private val content: @Composable () -> Unit,
) : DisplayManager.DisplayListener {
  private val displays = requireNotNull(activity.getSystemService(DisplayManager::class.java))
  private val handler = Handler(Looper.getMainLooper())
  private var panel: DuoPresentation? = null
  private var observer: Job? = null
  private var started = false

  private val guard = DuoWakeGuard()
  private val curtains = mutableListOf<android.view.View>()
  private var settling = false
  private var generation = 0
  private val retry = Runnable { refresh() }
  private var showRetryCount = 0
  private val showRetry = Runnable { refresh() }
  private val showRetryDelaysMs = longArrayOf(160L, 320L, 500L, 800L)
  private val failsafe = Runnable { clearCurtains() }
  private val settle = Runnable {
    if (PlayerSheetTransitions.reducedMotion) clearCurtains()
    else {
      val epoch = generation
      curtains.forEach { view ->
        view.animate().alpha(0f).setDuration(220L)
          .setInterpolator(android.view.animation.DecelerateInterpolator())
          .withEndAction { if (epoch == generation) clearCurtains() }.start()
      }
    }
  }
  private fun clearCurtains() {
    generation++
    settling = false
    handler.removeCallbacks(failsafe)
    handler.removeCallbacks(settle)
    curtains.forEach {
      it.animate().cancel()
      (it.parent as? android.view.ViewGroup)?.removeView(it)
    }
    curtains.clear()
  }

  // Add to each physical window above its content, independent of the stitched Compose document.
  private fun cover() {
    if (settling) clearCurtains()
    val first = curtains.isEmpty()
    listOfNotNull(activity.window.decorView, decor).forEach { root ->
      val parent = root as? android.view.ViewGroup ?: return@forEach
      if (curtains.any { it.parent === parent }) return@forEach
      val black = android.view.View(parent.context).apply {
        setBackgroundColor(android.graphics.Color.BLACK)
        isClickable = true
        importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
      }
      parent.addView(black, -1, -1)
      curtains += black
    }
    if (first) handler.postDelayed(failsafe, DuoWakeGuard.WAKE_FAILSAFE_MS)
  }

  private fun revealWhenReady() {
    if (curtains.isEmpty() || settling) return
    val view = decor ?: return
    cover()
    settling = true
    val epoch = generation
    val ready = Runnable {
      if (generation == epoch && started && view.isShown)
        handler.postDelayed(settle, DuoWakeGuard.WAKE_SETTLE_MS)
    }
    if (Build.VERSION.SDK_INT >= 29 && view.isHardwareAccelerated) {
      view.viewTreeObserver.registerFrameCommitCallback(ready)
      view.invalidate()
    } else view.postOnAnimation { view.postOnAnimation(ready) }
  }

  private fun resetWake(resetGrace: Boolean = true) {
    if (resetGrace) guard.reset()
    handler.removeCallbacks(retry)
    handler.removeCallbacks(showRetry)
    clearCurtains()
  }

  val order get() = panel?.windowOrder ?: 0L
  val decor get() = panel?.window?.decorView
  private var revealed = false

  fun revealUnderHandoff(display: Int): android.view.View? {
    val browser = panel ?: return null
    if (activity.isFinishing || activity.isDestroyed || browser.display.displayId != display ||
      !browser.isShowing || !browser.display.isValid || !prefs.duoMode.get() ||
      prefs.externalDisplayProjection.get()) return null
    val view = decor ?: return null
    view.animate().cancel()
    view.alpha = 1f
    revealed = true
    // A hidden Dialog keeps its existing window. Do not re-add it or change the stacking order.
    view.visibility = android.view.View.VISIBLE
    return view
  }

  fun prepareExitHandoff(expectBrowserReturn: Boolean = true) {
    val current = panel ?: return
    if (!started || current.exiting) return
    current.exiting = true
    current.suspendInput()
    val displayId = current.display.displayId
    if (!video()) {
      // 浏览器宿主让位给即将打开的播放器：保持原有交接等待
      DuoPresentationHandoff.defer(this, displayId)
      return
    }
    if (expectBrowserReturn && DuoPresentationHandoff.canRevealBrowser(this, displayId)) {
      // 返回本应用 MainActivity：保持原有无缝切换浏览器交接
      DuoPresentationHandoff.defer(this, displayId)
      DuoPresentationHandoff.revealBrowser(this, displayId)
      return
    }
    // 退回外部应用（无底层浏览器可交接）：绝不挂 550ms defer，与上屏 duo_fade_out (200ms) 同步淡出并立即收起
    val view = decor
    if (view == null || PlayerSheetTransitions.reducedMotion) {
      stop()
    } else {
      view.animate().cancel()
      view.animate()
        .alpha(0f)
        .setDuration(200L)
        .setInterpolator(android.view.animation.DecelerateInterpolator())
        .withLayer()
        .withEndAction { if (panel === current && current.exiting) stop() }
        .start()
    }
  }

  internal fun canRevealForHandoff(display: Int): Boolean {
    val browser = panel ?: return false
    if (activity.isFinishing || activity.isDestroyed || browser.display.displayId != display ||
      !browser.isShowing || !browser.display.isValid || !prefs.duoMode.get() ||
      prefs.externalDisplayProjection.get()) return false
    return decor != null
  }

  fun resume() {
    DuoPresentationHandoff.clear(this)
    if (revealed || panel?.exiting == true) {
      revealed = false
      panel?.window?.decorView?.apply { animate().cancel(); alpha = 1f }
      panel?.exiting = false
      panel?.requestControlFocus()
      panel?.let { DuoPresentationHandoff.attach(this, it.display.displayId) }
    }
    if (!started) {
      started = true
      displays.registerDisplayListener(this, handler)
      observer = activity.lifecycleScope.launch {
        combine(prefs.duoMode.changes(), prefs.externalDisplayProjection.changes()) { duo, cast ->
          duo && !cast
        }.collect { refresh() }
      }
    }
    refresh()
  }

  fun stopAfterHandoff() {
    if (DuoPresentationHandoff.waiting(this)) return
    if (panel?.exiting == true && activity.isFinishing && (decor?.alpha ?: 0f) > 0f) return
    stop()
  }

  fun stop() {
    showRetryCount = 0
    handler.removeCallbacks(showRetry)
    resetWake()
    DuoPresentationHandoff.detach(this)
    revealed = false
    decor?.apply { animate().cancel(); alpha = 1f }
    DuoPresentationHandoff.clear(this)
    if (!started) return
    started = false
    observer?.cancel()
    observer = null
    displays.unregisterDisplayListener(this)
    panel?.suspendInput()
    panel?.hide() // keep browser back stack and scroll position while playing
  }

  private fun closePanel(resetGrace: Boolean = true) {
    resetWake(resetGrace)
    val previous = panel ?: return
    panel = null
    revealed = false
    DuoPresentationHandoff.forget(this)
    DuoPresentationHandoff.detach(this)
    DuoPresentationHandoff.clear(this)
    previous.window?.decorView?.animate()?.cancel()
    previous.suspendInput()
    previous.dismiss()
    setActive(false)
  }

  fun release() {
    stop()
    closePanel()
  }

  @Suppress("DEPRECATION")
  fun refresh() {
    if (!started || activity.isFinishing || activity.isDestroyed) return
    handler.removeCallbacks(retry)
    val current =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display?.displayId ?: 0
      } else {
        activity.windowManager.defaultDisplay.displayId
      }
    val enabled = prefs.duoMode.get()
    val projection = prefs.externalDisplayProjection.get()
    val device = "${Build.MODEL} ${Build.DEVICE} ${Build.PRODUCT}"
    val screens = displays.displays.map {
      val valid = it.isValid && it.flags and Display.FLAG_PRIVATE == 0
      DuoPolicy.Screen(it.displayId, it.name, it.mode.physicalWidth, it.mode.physicalHeight,
        valid && it.state == Display.STATE_ON, valid && it.state != Display.STATE_ON)
    }
    val lower = DuoPolicy.lower(device, screens)
    val eligible = enabled && !projection && current == 0 && !activity.isInPictureInPictureMode && allowed()
    val remaining = guard.remaining(android.os.SystemClock.uptimeMillis(),
      eligible && lower == null && DuoPolicy.hasDormantLower(device, screens))
    if (remaining > 0) {
      cover()
      handler.postDelayed(retry, remaining)
      return
    }
    if (!DuoPolicy.usePanel(enabled, projection, current, lower, eligible)) {
      closePanel(resetGrace = false)
      return
    }
    val display = lower?.let(displays::getDisplay) ?: return closePanel()
    if (panel?.display?.displayId != lower) closePanel()
    if (panel?.isShowing == true && panel?.window?.decorView?.visibility == android.view.View.VISIBLE) {
      val existingView = panel?.window?.decorView
      if (existingView != null && existingView.alpha < 1f && !DuoPresentationHandoff.hasActiveTransition()) {
        existingView.animate().cancel()
        existingView.alpha = 1f
      }
      showRetryCount = 0
      revealWhenReady()
      return
    }
    val hostDecor = activity.window?.decorView
    if (hostDecor != null && !hostDecor.isAttachedToWindow) {
      handler.removeCallbacks(showRetry)
      hostDecor.post(showRetry)
      return
    }
    try {
      val next = panel ?: DuoPresentation(activity, display, browserSpan, content)
      panel = next
      next.setOnDismissListener {
        if (panel === next) {
          DuoPresentationHandoff.forget(this)
          DuoPresentationHandoff.detach(this)
          DuoPresentationHandoff.clear(this)
          panel = null
          setActive(false)
        }
      }
      val fade = DuoPresentationHandoff.prepare(this, display.displayId, video())
      next.window?.decorView?.apply {
        animate().cancel()
        alpha = if (fade) 0f else 1f
      }
      next.show()
      showRetryCount = 0
      handler.removeCallbacks(showRetry)
      revealWhenReady()
      if (activity is app.gyrolet.mpvrx.MainActivity) DuoPresentationHandoff.rememberBrowser(this)
      DuoPresentationHandoff.attach(this, display.displayId)
      next.window?.decorView?.let { view ->
        DuoPresentationHandoff.shown(this, display.displayId, view) {
          started && panel === next && !next.exiting && view.isShown
        }
      }
      next.requestControlFocus()
      setActive(true)
      Log.i("mpvRx-Duo", "Control panel on display $lower, video stays on $current")
    } catch (failure: RuntimeException) {
      Log.e("mpvRx-Duo", "Cannot show lower panel (attempt ${showRetryCount + 1}), retrying if eligible", failure)
      closePanel(resetGrace = false)
      if (started && showRetryCount < showRetryDelaysMs.size) {
        val delayMs = showRetryDelaysMs[showRetryCount++]
        handler.removeCallbacks(showRetry)
        handler.postDelayed(showRetry, delayMs)
      }
    }
  }

  override fun onDisplayAdded(displayId: Int) = refresh()
  override fun onDisplayChanged(displayId: Int) = refresh()
  override fun onDisplayRemoved(displayId: Int) = refresh()

  fun key(event: KeyEvent) = started && panel?.takeIf { it.isShowing }?.routeKey(event) == true
  fun motion(event: MotionEvent) = started && panel?.takeIf { it.isShowing }?.routeMotion(event) == true
}


// Main thread only. A stale frame callback must never close a newer player.
internal object DuoPresentationHandoff {
  private val handler = Handler(Looper.getMainLooper())
  private class Pending(val host: DuoHost, val display: Int) : Runnable {
    override fun run() {
      if (pending === this) host.stop()
    }
  }
  private var pending: Pending? = null

  private var browser = java.lang.ref.WeakReference<DuoHost>(null)
  fun rememberBrowser(host: DuoHost) { browser = java.lang.ref.WeakReference(host) }
  fun forget(host: DuoHost) { if (browser.get() === host) browser.clear() }

  fun hasActiveTransition(): Boolean = pending != null

  fun canRevealBrowser(host: DuoHost, display: Int): Boolean {
    val target = browser.get() ?: return false
    return target !== host && target.order < host.order && target.canRevealForHandoff(display)
  }

  fun revealBrowser(host: DuoHost, display: Int) {
    val target = browser.get() ?: return
    if (target === host || target.order >= host.order) return
    val view = target.revealUnderHandoff(display) ?: return
    shown(target, display, view) { target.decor === view && view.isShown }
  }

  private var visible: Pair<DuoHost, Int>? = null
  fun waiting(host: DuoHost) = pending?.host === host
  fun attach(host: DuoHost, display: Int) { visible = host to display }
  fun detach(host: DuoHost) { if (visible?.first === host) visible = null }

  fun prepare(host: DuoHost, display: Int, video: Boolean): Boolean {
    if (video) visible?.takeIf { it.second == display && it.first !== host }?.first?.prepareExitHandoff()
    val old = pending ?: return false
    return old.host !== host && old.display == display && old.host.decor?.isShown == true &&
      !PlayerSheetTransitions.reducedMotion &&
      duoHandoffFadeTarget(old.host.order, host.order) == DuoFadeTarget.FADE_IN_INCOMING
  }

  fun defer(host: DuoHost, display: Int) {
    pending?.run()
    host.decor?.apply { animate().cancel(); alpha = 1f }
    val next = Pending(host, display)
    pending = next
    handler.postDelayed(next, 550L)
  }

  fun clear(host: DuoHost) {
    val old = pending ?: return
    if (old.host !== host) return
    pending = null
    handler.removeCallbacks(old)
  }

  fun shown(host: DuoHost, display: Int, view: android.view.View, valid: () -> Boolean) {
    val old = pending ?: return
    if (old.host === host || old.display != display) return
    val outgoing = old.host.decor
    val fadeOut = duoHandoffFadeTarget(old.host.order, host.order) == DuoFadeTarget.FADE_OUT_EXITING
    val animated = if (fadeOut) outgoing ?: return else view
    val commit = Runnable {
      if (!valid() || pending !== old) return@Runnable
      animated.animate().cancel()
      if (PlayerSheetTransitions.reducedMotion) {
        view.alpha = 1f
        old.run()
      } else {
        animated.animate().alpha(if (fadeOut) 0f else 1f).setDuration(200L)
          .setInterpolator(android.view.animation.DecelerateInterpolator()).withLayer()
          .withEndAction { if (pending === old && valid()) old.run() }.start()
      }
    }
    if (!fadeOut) view.postDelayed({
      if (pending === old && valid() && view.alpha < 1f) {
        view.animate().cancel()
        view.alpha = 1f
        old.run()
      }
    }, 500L)
    if (Build.VERSION.SDK_INT >= 29 && view.isHardwareAccelerated) {
      view.viewTreeObserver.registerFrameCommitCallback(commit)
      view.invalidate()
    } else {
      view.postOnAnimation { view.postOnAnimation(commit) }
    }
  }
}
