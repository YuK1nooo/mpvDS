// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player.controls

import app.gyrolet.mpvrx.ui.player.duoLabel

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.player.DuoVideoPreviewBridge
import app.gyrolet.mpvrx.ui.player.formatDuoSeekDelta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private object DuoSeekFrameCache {
  private val cache =
    object : LruCache<String, Bitmap>(8 * 1024) {
      override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

  fun get(key: String): Bitmap? = synchronized(cache) { cache.get(key) }
  fun put(key: String, bitmap: Bitmap) {
    synchronized(cache) { cache.put(key, bitmap) }
  }
}

private object DuoSeekPreviewDecoder {
  @OptIn(ExperimentalCoroutinesApi::class)
  private val dispatcher = Dispatchers.IO.limitedParallelism(1)
  private val scope = CoroutineScope(SupervisorJob() + dispatcher)
  private var openedSource: String? = null
  private var retriever: MediaMetadataRetriever? = null

  suspend fun decode(context: Context, source: String, sec: Long): Bitmap? =
    withContext(dispatcher) {
      val cacheKey = "$source|$sec"
      DuoSeekFrameCache.get(cacheKey)?.let { return@withContext it }
      if (!DuoVideoPreviewBridge.active) return@withContext null
      if (
        source.startsWith("http://", ignoreCase = true) ||
          source.startsWith("https://", ignoreCase = true) ||
          source.startsWith("smb://", ignoreCase = true) ||
          source.startsWith("ftp://", ignoreCase = true) ||
          source.startsWith("sftp://", ignoreCase = true) ||
          source.startsWith("webdav", ignoreCase = true)
      ) {
        return@withContext null
      }
      if (openedSource != source || retriever == null) {
        releaseLocked()
        val next = MediaMetadataRetriever()
        try {
          when {
            source.startsWith("content://", ignoreCase = true) ||
              source.startsWith("file://", ignoreCase = true) ->
              next.setDataSource(context, Uri.parse(source))
            File(source).exists() -> next.setDataSource(source)
            else -> {
              runCatching { next.release() }
              return@withContext null
            }
          }
          retriever = next
          openedSource = source
        } catch (_: Throwable) {
          runCatching { next.release() }
          retriever = null
          openedSource = null
          return@withContext null
        }
      }
      try {
        val activeRetriever = retriever ?: return@withContext null
        val timeUs = (sec.coerceAtLeast(0L) * 1_000_000L)
        val frame =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activeRetriever.getScaledFrameAtTime(
              timeUs,
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
              320,
              180,
            )
          } else {
            @Suppress("DEPRECATION")
            activeRetriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          }
        if (frame != null) DuoSeekFrameCache.put(cacheKey, frame)
        frame
      } catch (_: Throwable) {
        releaseLocked()
        null
      }
    }

  fun releaseAsync() {
    scope.launch { releaseLocked() }
  }

  private fun releaseLocked() {
    retriever?.let { runCatching { it.release() } }
    retriever = null
    openedSource = null
  }
}

private fun formatPreviewStamp(sec: Long, duration: Long): String {
  if (duration <= 0L) return "—:—"
  val s = sec.coerceAtLeast(0L)
  return if (s >= 3600L) "%d:%02d:%02d".format(s / 3600L, s / 60L % 60L, s % 60L)
  else "%02d:%02d".format(s / 60L, s % 60L)
}

/**
 * Transient bottom-center seek preview overlay rendered on the upper video display ONLY while
 * right-stick seek preview or lower timeline drag is active.
 */
@Composable
internal fun DuoVideoUpperPreviewOverlay(modifier: Modifier = Modifier) {
  val active = DuoVideoPreviewBridge.active
  LaunchedEffect(active) {
    if (!active) DuoSeekPreviewDecoder.releaseAsync()
  }
  DisposableEffect(Unit) {
    onDispose { DuoSeekPreviewDecoder.releaseAsync() }
  }
  if (!active) return
  val context = LocalContext.current
  val source = DuoVideoPreviewBridge.mediaSource
  val targetSec = DuoVideoPreviewBridge.targetSec
  val liveSec = DuoVideoPreviewBridge.liveSec
  val deltaSec = DuoVideoPreviewBridge.deltaSec
  val durationSec = DuoVideoPreviewBridge.durationSec
  val showDelta = DuoVideoPreviewBridge.showDelta

  var previewFrame by remember(source) { mutableStateOf<Bitmap?>(null) }
  LaunchedEffect(source, targetSec) {
    if (source.isNullOrBlank()) {
      previewFrame = null
      return@LaunchedEffect
    }
    DuoSeekFrameCache.get("$source|$targetSec")?.let {
      previewFrame = it
      return@LaunchedEffect
    }
    delay(90L)
    if (!DuoVideoPreviewBridge.active) return@LaunchedEffect
    val decoded = DuoSeekPreviewDecoder.decode(context, source, targetSec)
    if (decoded != null) previewFrame = decoded
  }

  val accent = MaterialTheme.colorScheme.primary
  val rawAccent = MaterialTheme.colorScheme.primary
  val previewAccent =
    if (rawAccent.luminance() < 0.35f) lerp(rawAccent, Color.White, 0.42f) else rawAccent
  Box(
    modifier = modifier
      .fillMaxSize()
      .padding(bottom = 26.dp),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = Color(0xCC14121B),
      shadowElevation = 10.dp,
      modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
    ) {
      Column(
        modifier = Modifier
          .width(244.dp)
          .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val frame = previewFrame
        if (frame != null) {
          val imageBitmap = remember(frame) { frame.asImageBitmap() }
          Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .fillMaxWidth()
              .height(126.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(Color.Black),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = formatPreviewStamp(targetSec, durationSec),
              color = Color.White,
              style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.SemiBold,
            )
            if (showDelta) {
              Text(
                text = formatDuoSeekDelta(deltaSec.toInt(), androidx.compose.ui.platform.LocalResources.current::duoLabel),
                color = previewAccent,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
          Text(
            text = formatPreviewStamp(durationSec, durationSec),
            color = Color.White.copy(alpha = 0.65f),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
          )
        }
        if (durationSec > 0L) {
          val liveFrac = (liveSec.toFloat() / durationSec.toFloat()).coerceIn(0f, 1f)
          val targetFrac = (targetSec.toFloat() / durationSec.toFloat()).coerceIn(0f, 1f)
          Canvas(modifier = Modifier.fillMaxWidth().height(5.dp)) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = Color.White.copy(alpha = 0.22f), size = size, cornerRadius = radius)
            drawRoundRect(
              color = accent,
              size = Size(size.width * liveFrac, size.height),
              cornerRadius = radius,
            )
            val startX = minOf(liveFrac, targetFrac) * size.width
            val spanW = kotlin.math.abs(targetFrac - liveFrac) * size.width
            drawRoundRect(
              color = previewAccent.copy(alpha = 0.72f),
              topLeft = Offset(startX, 0f),
              size = Size(spanW, size.height),
              cornerRadius = radius,
            )
            drawCircle(
              color = Color.White,
              radius = 4.5.dp.toPx(),
              center = Offset(size.width * targetFrac, size.height / 2f),
            )
          }
        }
      }
    }
  }
}
