// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RenderNode
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt

internal val LocalDuoBrowserSpan = staticCompositionLocalOf<DuoBrowserSpan?> { null }

/**
 * One real, tall browser view lives in the lower presentation. Both windows draw
 * adjacent slices of the same display list. No second Navigator or bitmap copies.
 * All view and RenderNode operations run on the activity main thread.
 */
internal class DuoBrowserSpan {
  private var upper: Top? = null
  private var lower: Bottom? = null
  var lowerDeckActive by mutableStateOf(false)
    private set
  var modalActive by mutableStateOf(false)
    private set
  val isSpanned get() = dimensions.extended && dimensions.split > 0
  val inDuoLowerDeck get() = lowerDeckActive && dimensions.bottomHeight > 0
  val inDuoPreviewMode get() = inDuoLowerDeck && !isSpanned
  private var modal = false
  private var upperCovered = false

  val splitPx: Int get() = dimensions.split
  val bottomHeightPx: Int get() = dimensions.bottomHeight

  fun setModal(active: Boolean) {
    modalActive = active
    DuoUpperStageBridge.modalActive = active
    modal = active
    upper?.invalidate()
  }

  fun setUpperCovered(covered: Boolean) {
    if (upperCovered == covered) return
    upperCovered = covered
    if (!covered) {
      lower?.invalidate()
      upper?.postInvalidateOnAnimation()
    }
  }

  private var tint = Color.BLACK
  private var enabled = true
  private var dimensions by mutableStateOf(DuoViewport(0, 0, false))

  // A stationary lazy grid may reuse its display list when only the cursor moves.
  fun invalidateCursor() {
    if (Build.VERSION.SDK_INT < 29) return
    lower?.postInvalidateOnAnimation()
    upper?.postInvalidateOnAnimation()
  }

  fun configure(color: Int, browsing: Boolean, lowerDeck: Boolean = browsing) {
    if (lowerDeckActive != lowerDeck) {
      lowerDeckActive = lowerDeck
      lower?.requestLayout()
    }
    if (color != tint) {
      tint = color
      upper?.invalidate()
    }
    if (enabled != browsing) {
      enabled = browsing
      lower?.requestLayout()
      upper?.invalidate()
    }
  }

  @Composable
  fun BrowserConfiguration(content: @Composable () -> Unit) {
    val original = LocalConfiguration.current
    val density = LocalDensity.current.density
    val size = dimensions
    val preview = lowerDeckActive && size.width > 0 && size.bottomHeight > 0
    val config = remember(original, size, density, preview) {
      if (!size.extended && !preview) original else Configuration(original).apply {
        screenWidthDp = (size.width / density).roundToInt()
        screenHeightDp = (size.documentHeight / density).roundToInt()
        // The joined column uses phone layouts even on a tablet-class secondary display.
        smallestScreenWidthDp = minOf(screenWidthDp, 599)
        orientation = Configuration.ORIENTATION_PORTRAIT
      }
    }
    CompositionLocalProvider(
      LocalConfiguration provides config,
      LocalDuoBrowserSpan provides this,
      content = content,
    )
  }

  @RequiresApi(29)
  fun wrap(child: View): View = Bottom(child)

  @RequiresApi(29)
  fun topView(context: Context): View = Top(context)

  private fun layoutChanged() {
    lower?.requestLayout()
    upper?.invalidate()
  }

  @RequiresApi(29)
  private inner class Bottom(val browser: View) : FrameLayout(browser.context) {
    val page = RenderNode("mpvRx browser")
    var viewport = DuoViewport(0, 0, false)
      private set
    // Compose can update a nested display list without rerecording this parent.
    private val redraw = ViewTreeObserver.OnDrawListener {
      if (viewport.extended && isShown && !upperCovered) upper?.postInvalidateOnAnimation()
    }

    init {
      clipChildren = false
      clipToPadding = false
      addView(browser)
    }

    override fun onAttachedToWindow() {
      super.onAttachedToWindow()
      lower = this
      viewTreeObserver.addOnDrawListener(redraw)
      layoutChanged()
    }

    override fun onDetachedFromWindow() {
      viewTreeObserver.removeOnDrawListener(redraw)
      if (lower === this) {
        lower = null
        upper?.invalidate()
      }
      page.discardDisplayList()
      super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
      val w = MeasureSpec.getSize(widthMeasureSpec)
      val h = MeasureSpec.getSize(heightMeasureSpec)
      val top = upper
      val stretch = enabled && w > 0 && h > 0 && isHardwareAccelerated &&
        top != null && top.isHardwareAccelerated && top.width > 0 && top.height > 0
      viewport = DuoViewport(w, h, stretch)
      dimensions = viewport
      setMeasuredDimension(w, h)
      browser.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
        MeasureSpec.makeMeasureSpec(viewport.documentHeight, MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
      browser.layout(0, -viewport.split, viewport.width, viewport.bottomHeight)
      if (changed || viewport.extended) invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
      val v = viewport
      if (!v.extended || !canvas.isHardwareAccelerated || upperCovered) {
        super.dispatchDraw(canvas)
        return
      }
      page.setPosition(0, 0, v.width, v.documentHeight)
      val recording = page.beginRecording(v.width, v.documentHeight)
      try {
        // Undo the child's negative layout offset only while recording the full page.
        recording.translate(0f, v.split.toFloat())
        super.dispatchDraw(recording)
      } finally {
        page.endRecording()
      }
      val save = canvas.save()
      canvas.clipRect(0, 0, v.width, v.bottomHeight)
      canvas.translate(0f, -v.split.toFloat())
      canvas.drawRenderNode(page)
      canvas.restoreToCount(save)
    }
  }

  @RequiresApi(29)
  private inner class Top(context: Context) : View(context) {
    private var gesture: Bottom? = null

    override fun onAttachedToWindow() {
      super.onAttachedToWindow()
      upper = this
      layoutChanged()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
      super.onSizeChanged(w, h, oldw, oldh)
      layoutChanged()
    }

    override fun onDetachedFromWindow() {
      gesture = null
      if (upper === this) {
        upper = null
        layoutChanged()
      }
      super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
      canvas.drawColor(if (enabled) tint else Color.BLACK)
      val source = lower ?: return
      if (!enabled || !canvas.isHardwareAccelerated || !source.isShown || !source.page.hasDisplayList()) return
      val region = source.viewport.aperture(width, height) ?: return
      val saved = canvas.save()
      canvas.translate(region.left, region.top)
      canvas.clipRect(0, 0, region.edge, region.edge)
      canvas.scale(region.scale, region.scale)
      canvas.drawRenderNode(source.page)
      canvas.restoreToCount(saved)
      // A dialog dims only its own display. Cover the upper side margins too.
      if (modal) canvas.drawColor(0x99000000.toInt())
    }

    // Direct taps on the upper title/search controls use the same document coordinates.
    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
      if (modal) {
        gesture = null
        return true
      }
      val source = lower ?: return false
      val region = source.viewport.aperture(width, height) ?: return false
      if (!enabled || !source.isShown) return false
      if (event.actionMasked == MotionEvent.ACTION_DOWN) {
        gesture = source.takeIf { region.contains(event.x, event.y) }
      }
      if (gesture !== source) return false
      val mapped = MotionEvent.obtain(event)
      try {
        mapped.transform(Matrix().apply {
          setTranslate(-region.left, -region.top)
          postScale(1f / region.scale, 1f / region.scale)
        })
        source.browser.dispatchTouchEvent(mapped)
      } finally {
        mapped.recycle()
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) gesture = null
      }
      return true
    }
  }
}

@Composable
internal fun Modifier.duoUpperCenter(): Modifier {
  val span = LocalDuoBrowserSpan.current ?: return this
  val split = span.splitPx
  val lower = span.bottomHeightPx
  if (split <= 0 || lower <= 0) return this
  val density = LocalDensity.current
  val minimum = with(density) { 120.dp.roundToPx() }
  var pad by remember(split, lower) { androidx.compose.runtime.mutableIntStateOf(lower) }
  return onGloballyPositioned {
    val top = it.positionInRoot().y
    pad = duoUpperCenterBottomPaddingPx(top, top + it.size.height, split, minimum)
  }.padding(bottom = with(density) { pad.toDp() })
}

/** Measure children in lower-screen coordinates. Dialogs already in a physical window keep their size. */
@Composable
internal fun Modifier.duoLowerViewport(): Modifier {
  val span = LocalDuoBrowserSpan.current ?: return this
  val split = span.splitPx
  val lower = span.bottomHeightPx
  if (split <= 0 || lower <= 0) return this
  return layout { measurable, constraints ->
    val inset = if (constraints.hasBoundedHeight)
      duoLowerOverlayTopInsetPx(constraints.maxHeight, split, lower) else 0
    val child = measurable.measure(constraints.offset(vertical = -inset))
    layout(child.width, child.height + inset) { child.place(0, inset) }
  }.clipToBounds()
}
