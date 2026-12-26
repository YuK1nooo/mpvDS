// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.browser.filesystem

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate

/** Let the current listing publish even if another filesystem event arrives during the delay. */
internal suspend fun Flow<*>.collectDirectoryChanges(refresh: suspend () -> Unit) {
  conflate().collect {
    delay(750L)
    refresh()
  }
}

/** Main-thread owner. Superseding a request transfers responsibility for clearing the spinner. */
internal class DirectoryLoadSequence {
  private val generation = AtomicLong()

  fun begin(): Long = generation.incrementAndGet()

  fun get(): Long = generation.get()

  fun shouldShowLoading(path: String, loadedPath: String?): Boolean = path != loadedPath

  inline fun finish(seq: Long, onCurrent: () -> Unit) {
    if (seq == get()) onCurrent()
  }
}

/** Only a known miss against the very same immutable listing can be discarded. */
internal class DirectoryPlaybackIndex(val listing: List<*>, private val keys: Set<String>) {
  enum class Decision { EMPTY, BULK, STALE, MATCH, SKIP }

  companion object {
    fun classify(items: List<*>, index: DirectoryPlaybackIndex?, id: String): Decision =
      when {
        items.isEmpty() -> Decision.EMPTY
        id.isBlank() -> Decision.BULK
        index == null || index.listing !== items -> Decision.STALE
        id in index.keys -> Decision.MATCH
        else -> Decision.SKIP
      }
  }
}
