// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import app.gyrolet.mpvrx.domain.media.model.Video
import app.gyrolet.mpvrx.utils.memory.BitmapMemoryCache

// Activity and progress changes must not invalidate the upper artwork or palette.
internal fun videoStageId(video: Video): String =
    "video:${video.path}|${video.uri}|${video.size}|${video.dateModified}|${video.duration}"

enum class DuoPreviewKind {
  VIDEO,
  FOLDER,
  AUDIO_TRACK,
  AUDIO_ALBUM,
  AUDIO_ARTIST,
  PLAYLIST,
  PROFILE_ENTRY,
  SETTINGS_ENTRY,
  GENERIC,
}

@Immutable
data class DuoPreviewItem(
  val id: String,                          // 稳定唯一标识（如 video.path / folder.bucketId / track uri）
  val kind: DuoPreviewKind,
  val title: String,                       // 主标题（绝不为空）
  val subtitle: String = "",               // 副标题（如艺术家 / 文件夹路径 / 所属目录）
  val badges: List<String> = emptyList(),  // 参数胶囊（如 ["4K", "60fps", "HEVC", "内封字幕"] / ["FLAC", "无损"]）
  val metaLine: String = "",               // 单行元数据（如 "01:42:10 · 2.8 GB" / "12 个视频 · 04:15:20"）
  val progressFraction: Float? = null,     // 0f..1f，null 表示不显示进度条
  val progressLabel: String = "",          // 如 "已观看 64%"
  val videoForThumb: Video? = null,        // 仅视频/音轨项传入，用于复用 ThumbnailRepository
  val artworkUrl: String? = null,          // 远程或本地封面 URL/URI
  val cachedBitmap: Bitmap? = null,        // 卡片已持有内存位图时直接透传，实现 0ms 零延迟首帧
  val squareArtwork: Boolean = false,      // 音乐/专辑/艺术家为 true（1:1），视频/目录为 false（16:9）
  val folderBucketId: String? = null,      // 文件夹项传入目录 bucketId，上屏懒加载代表视频封面
  val folderIncludeAudio: Boolean = false, // 文件夹上屏封面查询是否包含音频
)

@Immutable
internal data class DuoStageContext(
  val sectionTitle: String = "mpvDS",  // 顶栏左侧面包屑（如 "视频库 · Movies" / "音乐 · 歌曲" / "设置"）
  val emptyHeadline: String = "",          // 无焦点/空页兜底大标题
  val emptySubtitle: String = "",          // 无焦点/空页兜底说明
)

@Immutable
internal data class DuoProfileSummary(
  val displayName: String,
  val avatarPath: String,
  val recentCount: Int,
  val playlistCount: Int,
  val snapshotCount: Int,
)

internal object DuoUpperStageBridge {
  var context by mutableStateOf(DuoStageContext())
  var focusedItem by mutableStateOf<DuoPreviewItem?>(null)
  var profileSummary by mutableStateOf<DuoProfileSummary?>(null)
  var lastFocusedByScope = LinkedHashMap<Any, DuoPreviewItem>() // 切回页面恢复瞬间避免闪白
  var modalActive by mutableStateOf(false)
  var stageScopeKey by mutableStateOf<Any?>(null)
  var lastDisplayedBitmap by mutableStateOf<Bitmap?>(null)
  var lastDisplayedItemId by mutableStateOf<String?>(null)
  var lastBgPrimary by mutableStateOf<Color?>(null)
  var lastBgSecondary by mutableStateOf<Color?>(null)
  var pendingEmptyScope by mutableStateOf<Any?>(null)
  var pagerScrolling by mutableStateOf(false)

  private val paletteCache = LruCache<String, Pair<Color, Color>>(64)
  // Charge actual allocations and join app-wide memory trimming. Keep the 16-entry ceiling
  // even for tiny avatars, and avoid flushing the working set for a single oversized cover.
  private val bitmapCache =
    object : BitmapMemoryCache<String>(heapDivisor = 12, maxSizeMiB = 32) {
      override fun sizeOf(key: String, value: Bitmap): Int =
        maxOf(super.sizeOf(key, value), (maxSize() + 15) / 16)
    }

  fun cachedPalette(itemId: String): Pair<Color, Color>? = paletteCache.get(itemId)

  fun rememberPalette(itemId: String, colors: Pair<Color, Color>) {
    paletteCache.put(itemId, colors)
  }

  fun cachedBitmap(itemId: String): Bitmap? = bitmapCache.get(itemId)

  fun rememberBitmap(itemId: String, bitmap: Bitmap) {
    if (bitmap.allocationByteCount.toLong() > bitmapCache.maxSize() * 1024L) {
      bitmapCache.remove(itemId)
      return
    }
    bitmapCache.put(itemId, bitmap)
  }

  private fun rememberForScope(key: Any, item: DuoPreviewItem) {
    lastFocusedByScope.remove(key)
    lastFocusedByScope[key] = item
    if (lastFocusedByScope.size > 24) lastFocusedByScope.remove(lastFocusedByScope.keys.first())
  }

  private var displayLanguages: String? = null

  // Scope snapshots contain translated titles and badges. Artwork is language independent.
  fun updateDisplayLanguages(languages: String) {
    if (displayLanguages != null && displayLanguages != languages) {
      lastFocusedByScope.clear()
      clearFocus()
      stageScopeKey = null
      pendingEmptyScope = null
      context = DuoStageContext()
    }
    displayLanguages = languages
  }

  fun seedScopeIfEmpty(scopeKey: Any, item: DuoPreviewItem) {
    if (scopeKey !in lastFocusedByScope) {
      rememberForScope(scopeKey, item)
    }
  }

  fun publishFocus(scope: Any?, item: DuoPreviewItem?) {
    if (item != null) pendingEmptyScope = null
    focusedItem = item
    if (item != null) {
      if (scope != null) rememberForScope(scope, item)
      stageScopeKey?.let { rememberForScope(it, item) }
    }
  }

  fun clearFocus() {
    focusedItem = null
  }

  fun onPageScopeChanged(scopeKey: Any) {
    if (stageScopeKey == scopeKey) return
    stageScopeKey = scopeKey
    val remembered = lastFocusedByScope[scopeKey]
    if (remembered != null) {
      pendingEmptyScope = null
      focusedItem = remembered
    } else {
      // 暂不立即置空，等待新页自动聚焦；若新页真为空列表，由 DuoUpperStageScreen 宽限超时后回落空态
      pendingEmptyScope = scopeKey
    }
  }
}
