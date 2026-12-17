// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

/** The upper aperture is square on Thor. One logical unit always has the same
 * physical width on both panels, even when their native pixel counts differ. */
internal data class DuoViewport(val width: Int, val bottomHeight: Int, val extended: Boolean) {
  val split = if (extended) width else 0
  val documentHeight = bottomHeight + split
  fun aperture(topWidth: Int, topHeight: Int): Aperture? {
    if (split <= 0 || topWidth <= 0 || topHeight <= 0) return null
    val edge = minOf(topWidth, topHeight)
    return Aperture((topWidth - edge) / 2f, (topHeight - edge).toFloat(), edge, edge.toFloat() / width)
  }

  data class Aperture(val left: Float, val top: Float, val edge: Int, val scale: Float) {
    fun contains(x: Float, y: Float) = x >= left && x < left + edge && y >= top && y < top + edge
    fun documentX(x: Float) = (x - left) / scale
    fun documentY(y: Float) = (y - top) / scale
  }
}

internal fun duoUpperCenterBottomPaddingPx(top: Float, bottom: Float, split: Int, minimum: Int = 0): Int {
  if (split <= 0 || top >= split || bottom <= split || split - top < minimum) return 0
  return Math.round(bottom - split).coerceIn(0, (Math.round(bottom - top) - minimum).coerceAtLeast(0))
}

internal fun duoLowerOverlayTopInsetPx(containerHeightPx: Int, splitPx: Int, bottomHeightPx: Int): Int {
  if (splitPx <= 0 || bottomHeightPx <= 0 || containerHeightPx <= bottomHeightPx + 16) return 0
  return minOf(containerHeightPx - bottomHeightPx, splitPx)
}
