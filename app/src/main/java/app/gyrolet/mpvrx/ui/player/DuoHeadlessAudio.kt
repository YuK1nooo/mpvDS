// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import app.gyrolet.mpvrx.R as DuoR

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import app.gyrolet.mpvrx.MainActivity
import app.gyrolet.mpvrx.preferences.AdvancedPreferences
import app.gyrolet.mpvrx.utils.device.DeviceFormFactor
import app.gyrolet.mpvrx.utils.media.MediaUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.koin.core.context.GlobalContext

/** Activity scoped. Only the lower browser composition registers its sheet. */
internal class DuoHeadlessAudio(private val host: MainActivity) {
  var sheet: InAppMusicSheetState? = null
  private var request = 0L
  private var job: Job? = null

  fun detach(owner: InAppMusicSheetState) {
    if (sheet !== owner) return
    cancelPending()
    sheet = null
  }

  fun cancelPending() {
    request++
    job?.cancel()
    job = null
    sheet?.let {
      if (it.preparing != null) {
        it.preparing = null
        it.dismiss()
        DuoMusicBridge.clear()
      }
    }
  }

  fun play(items: List<PlaybackItem>, index: Int, fallback: () -> Unit): Boolean {
    val owner = sheet ?: return false
    if (host.isFinishing || host.isDestroyed || DeviceFormFactor.isTelevision(host)) return false
    cancelPending()
    if (MediaUtils.userScriptRuntimeNeedsReload()) return false
    val item = items[index]
    val token = request
    owner.preparing = item
    owner.isAvailable = true
    val stage = DuoUpperStageBridge
    val focused = stage.focusedItem
    val stageMatches =
      focused != null &&
        stage.lastDisplayedBitmap != null &&
        (
          (focused.title.isNotBlank() && !item.title.isNullOrBlank() && focused.title == item.title) ||
            focused.id == item.stableId ||
            focused.videoForThumb?.path?.let { it == item.originalUri || it == item.playableUri } == true
        )
    DuoMusicBridge.apply {
      clear()
      nextSequence(item.stableId)
      title = item.title.orEmpty()
      artist = item.artist.orEmpty()
      if (stageMatches) {
        artwork = stage.lastDisplayedBitmap
        bgPrimary = stage.lastBgPrimary
        bgSecondary = stage.lastBgSecondary
      } else {
        artwork = null
        bgPrimary = null
        bgSecondary = null
      }
      showVisualizer = false
      isLoading = true
      isPlaying = false
      expansion = owner.expansion
      onCollapse = { owner.collapse() }
      active = true
    }
    owner.expand()
    job = host.lifecycleScope.launch {
      try {
        // Keep View construction on Main. This adapter is never attached, so it cannot
        // publish a Surface. Only its normal core configuration runs on the IO thread.
        if (!PlaybackSession.isInitialized) {
          val adapter = MPVView(host, null)
          withContext(Dispatchers.IO) {
            synchronized(PlayerActivity.USER_MPV_ASSET_LOCK) {
              ensureActive()
              if (!PlaybackSession.isInitialized) {
                val prefs = GlobalContext.get().get<AdvancedPreferences>()
                // Let the full player perform any required external script/config sync.
                check(!prefs.enableLuaScripts.get() && prefs.mpvConfStorageUri.get().isNullOrBlank())
                check(host.filesDir.resolve("scripts").listFiles().isNullOrEmpty())
                if (!host.filesDir.resolve("fonts.conf").exists()) {
                  `is`.xyz.mpv.Utils.copyAssets(host)
                }
                GlobalContext.get().get<MpvConfigCache>().ensureCurrent()
                adapter.initializeCoreSession(host.filesDir.path, host.cacheDir.path) { isActive }
                  .exceptionOrNull()?.let { throw it }
              }
            }
          }
        }
        ensureActive()
        if (request != token || sheet !== owner) return@launch
        check(!MediaUtils.userScriptRuntimeNeedsReload())
        MediaUtils.playInMiniPlayer(host, items, index)
        withTimeout(8000L) { MediaPlaybackService.foregroundActive.first { it } }
        if (request == token) owner.preparing = null
      } catch (failure: Exception) {
        if (!isActive || request != token || sheet !== owner) return@launch
        android.util.Log.w("DuoAudio", "Using full player for audio startup", failure)
        owner.preparing = null
        owner.dismiss()
        DuoMusicBridge.clear()
        if (!host.isFinishing && !host.isDestroyed) fallback()
      }
    }
    return true
  }
}

@Composable
internal fun DuoPreparingSong(state: InAppMusicSheetState, item: PlaybackItem, splitPx: Float) {
  val duoRes = androidx.compose.ui.platform.LocalResources.current
  val top = with(LocalDensity.current) { splitPx.toDp() }
  Surface(Modifier.fillMaxSize().padding(top = top).inAppMusicSheetDrag(state, collapsing = true, enabled = true)) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
      item.artworkUri?.let { uri ->
        app.gyrolet.mpvrx.ui.browser.music.LocalAlbumArtImage(
          android.net.Uri.parse(uri), null, Modifier.size(56.dp), artSize = 56.dp,
        )
      }
      Text(item.title.orEmpty(), style = MaterialTheme.typography.headlineSmall, maxLines = 2)
      Text(item.artist.orEmpty(), style = MaterialTheme.typography.bodyLarge)
      Spacer(Modifier.height(24.dp))
      LinearProgressIndicator(Modifier.fillMaxWidth())
      Text("—:—     " + duoRes.getString(DuoR.string.duo_preparing))
    }
  }
}
