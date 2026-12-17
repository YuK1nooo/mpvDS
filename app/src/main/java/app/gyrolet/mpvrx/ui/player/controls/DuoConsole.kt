// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player.controls

import app.gyrolet.mpvrx.ui.player.duoLabel

import app.gyrolet.mpvrx.R as DuoR

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.preferences.preference.minusAssign
import app.gyrolet.mpvrx.preferences.preference.plusAssign
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.*
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.BRIGHTNESS
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.EXIT
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.FWD
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.LIST
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.MORE
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.PLAY
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.REW
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.SEEK
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.SPEED
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.TRACKS
import app.gyrolet.mpvrx.ui.player.DuoCursor.Companion.VOLUME
import app.gyrolet.mpvrx.ui.player.controls.components.sheets.toFixed
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.koin.compose.koinInject
import kotlin.math.roundToInt


private data class DuoSeekPreviewState(val baseSec: Int, val targetSec: Int, val deltaSec: Int)

private fun parseRightStickMode(raw: String): DuoRightStickMode =
  DuoRightStickMode.entries.firstOrNull { it.name == raw } ?: DuoRightStickMode.VOLUME_AND_SEEK

@Composable
internal fun DuoConsole(vm: PlayerViewModel, exit: () -> Unit, original: @Composable () -> Unit) {
  val duoRes = androidx.compose.ui.platform.LocalResources.current
  val tabs = remember(duoRes.configuration.locales) {
    listOf(
      duoRes.getString(DuoR.string.duo_queue),
      duoRes.getString(DuoR.string.duo_tracks),
      duoRes.getString(DuoR.string.duo_settings),
    )
  }
  val trackTools = remember(duoRes.configuration.locales) {
    listOf(
      duoRes.getString(DuoR.string.duo_sub_track),
      duoRes.getString(DuoR.string.duo_audio_track),
      duoRes.getString(DuoR.string.duo_sub_style),
      duoRes.getString(DuoR.string.duo_sub_delay),
      duoRes.getString(DuoR.string.duo_audio_delay),
      duoRes.getString(DuoR.string.duo_output),
      duoRes.getString(DuoR.string.duo_eq),
    )
  }
  val settings = remember(duoRes.configuration.locales) {
    listOf(
      duoRes.getString(DuoR.string.duo_player),
      duoRes.getString(DuoR.string.duo_tools),
      duoRes.getString(DuoR.string.duo_ratio),
      duoRes.getString(DuoR.string.duo_zoom),
      duoRes.getString(DuoR.string.duo_decoder),
      duoRes.getString(DuoR.string.duo_filters),
      duoRes.getString(DuoR.string.duo_info),
      duoRes.getString(DuoR.string.duo_timer),
      duoRes.getString(DuoR.string.duo_classic),
    )
  }

  val input = LocalDuoInput.current
  val options = koinInject<PlayerPreferences>()
  val activity = LocalActivity.current
  val context = androidx.compose.ui.platform.LocalContext.current
  val windowRenderVisible = rememberWindowRenderVisible()
  val chapters by vm.playbackChapters.collectAsStateWithLifecycle(persistentListOf())
  val sheet by vm.sheetShown.collectAsState()
  val panel by vm.panelShown.collectAsState()
  val overlay = sheet != Sheets.None || panel != Panels.None
  val playlist by vm.playlistItems.collectAsStateWithLifecycle()
  val paused by PlaybackSession.propBoolean["pause"].collectAsStateWithLifecycle()
  val speed by PlaybackSession.propFloat["speed"].collectAsStateWithLifecycle()
  val media by PlaybackSession.propString["media-title"].collectAsStateWithLifecycle()
  val currentPath by PlaybackSession.propString["path"].collectAsStateWithLifecycle()
  val queue by PlaybackSession.queue.collectAsStateWithLifecycle()
  val mediaSource = queue.currentItem?.originalUri?.takeIf { it.isNotBlank() }
    ?: queue.currentItem?.playableUri?.takeIf { it.isNotBlank() }
    ?: currentPath?.takeIf { it.isNotBlank() }
  val position by
    vm.precisePosition.collectAsStateRenderVisible(
      0f,
      windowRenderVisible,
      onUpdate = { LidAudioPowerPerf.onProgressUpdate(LidAudioWindowKind.LOWER) },
    )
  val length by vm.preciseDuration.collectAsStateWithLifecycle()
  val estimate by PlaybackSession.propInt["duration"].collectAsStateWithLifecycle()
  val abLoop by vm.abLoopState.collectAsStateWithLifecycle()
  val volumePercent by vm.currentVolumePercent.collectAsStateWithLifecycle()
  val brightness by vm.currentBrightness.collectAsStateWithLifecycle()
  val rightStickPref by options.duoRightStickMode.collectAsState()
  val rightStickMode = remember(rightStickPref) { parseRightStickMode(rightStickPref) }

  val endSec = (length.takeIf { it.isFinite() && it > 0f } ?: (estimate ?: 0).coerceAtLeast(0).toFloat()).toInt()
  val title = queue.currentItem?.title?.takeIf { it.isNotBlank() }
    ?: (activity as? PlayerActivity)?.getTitleForControls()?.takeIf { it.isNotBlank() }
    ?: media ?: duoRes.getString(DuoR.string.duo_opening)

  var classic by remember { mutableStateOf(false) }
  var cursor by remember { mutableStateOf(DuoCursor()) }
  var editingSlot by remember { mutableStateOf<Int?>(null) }
  var touchingSlider by remember { mutableStateOf(false) }
  var seekPreview by remember { mutableStateOf<DuoSeekPreviewState?>(null) }
  var touchDragSec by remember { mutableStateOf<Int?>(null) }
  var volumeHudPercent by remember { mutableStateOf<Int?>(null) }
  var volumeHudToken by remember { mutableIntStateOf(0) }
  var autoBrightness by remember {
    mutableStateOf(
      activity?.window?.attributes?.screenBrightness == WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
    )
  }

  // Bidirectional sync with system STREAM_MUSIC (hardware volume keys / Bluetooth / route changes).
  LaunchedEffect(vm, windowRenderVisible) {
    if (!windowRenderVisible) return@LaunchedEffect
    vm.syncCurrentVolumeState()
    LidAudioPowerPerf.onVolumeInitialSync()
    while (isActive) {
      delay(350L)
      vm.syncCurrentVolumeState()
      LidAudioPowerPerf.onVolumePoll()
    }
  }

  // Auto-hide right-stick volume HUD 800 ms after release.
  LaunchedEffect(volumeHudToken) {
    if (volumeHudToken > 0) {
      delay(800L)
      volumeHudPercent = null
    }
  }

  // Cancel seek preview on track change or overlay open.
  LaunchedEffect(queue.currentItem?.stableId, overlay, classic) {
    if (seekPreview != null) {
      input?.cancelRightStick(requireRecenter = false)
      seekPreview = null
    }
    if (overlay || classic) {
      editingSlot = null
      touchDragSec = null
    }
  }

  // Publish transient seek preview to upper video screen (inactive during normal playback).
  val livePositionSec = position.takeIf { it.isFinite() }?.toInt()?.coerceAtLeast(0) ?: 0
  SideEffect {
    val sp = seekPreview
    val td = touchDragSec
    when {
      overlay || classic -> DuoVideoPreviewBridge.clear()
      sp != null -> DuoVideoPreviewBridge.show(mediaSource, livePositionSec, sp.targetSec, sp.deltaSec, endSec, includeDelta = true)
      td != null -> DuoVideoPreviewBridge.show(mediaSource, livePositionSec, td, td - livePositionSec, endSec, includeDelta = false)
      else -> DuoVideoPreviewBridge.clear()
    }
  }
  DisposableEffect(Unit) {
    onDispose { DuoVideoPreviewBridge.clear() }
  }

  val labels = when (cursor.tab) {
    0 -> listOf(duoRes.getString(DuoR.string.duo_manage), duoRes.getString(DuoR.string.duo_chapters))
    1 -> trackTools
    else -> settings
  }
  val count = labels.size + if (cursor.tab == 0) playlist.size else 0
  val focus = cursor.clamp(count)
  val list = rememberLazyListState()
  val leftScroll = rememberScrollState()

  LaunchedEffect(focus.slot) {
    if (focus.slot == VOLUME || focus.slot == BRIGHTNESS) {
      leftScroll.animateScrollTo(leftScroll.maxValue)
    } else if (focus.slot in EXIT..FWD) {
      leftScroll.animateScrollTo(0)
    }
  }

  LaunchedEffect(focus.tab, focus.row, focus.slot == LIST, count) {
    if (focus.slot == LIST) {
      val visible = list.layoutInfo.visibleItemsInfo
      val item = visible.find { it.index == focus.row }
      if (item == null || item.offset < 0 || item.offset + item.size > list.layoutInfo.viewportEndOffset) {
        list.scrollToItem(focus.row)
      }
    } else if (focus.tab != 0 || focus.row == 0) list.scrollToItem(0)
  }

  fun open(value: Sheets) {
    input?.cancelRightStick(requireRecenter = false)
    vm.panelShown.value = Panels.None
    vm.sheetShown.value = value
  }
  fun configure(value: Panels) {
    input?.cancelRightStick(requireRecenter = false)
    vm.sheetShown.value = Sheets.None
    vm.panelShown.value = value
  }
  fun stepBrightness(delta: Float) {
    val base = if (autoBrightness) brightness.coerceIn(0.05f, 1f) else brightness.coerceIn(0.05f, 1f)
    val next = (base + delta).coerceIn(0.05f, 1f)
    autoBrightness = false
    vm.changeBrightnessTo(next)
  }
  fun setBrightnessManual(value: Float) {
    autoBrightness = false
    vm.changeBrightnessTo(value.coerceIn(0.05f, 1f))
  }
  fun setBrightnessAuto() {
    autoBrightness = true
    vm.resetBrightnessToSystem()
  }

  fun activate(at: DuoCursor) {
    cursor = at
    when (at.slot) {
      EXIT -> exit()
      SEEK, PLAY -> vm.pauseUnpause()
      REW -> { input?.cancelRightStick(false); vm.seekBy(-10) }
      FWD -> { input?.cancelRightStick(false); vm.seekBy(10) }
      SPEED -> open(Sheets.PlaybackSpeed)
      TRACKS -> open(Sheets.AspectRatios)
      MORE -> vm.takeSnapshot(context)
      VOLUME, BRIGHTNESS -> {
        editingSlot = if (editingSlot == at.slot) null else at.slot
        if (editingSlot != null) input?.cancelRightStick(false)
      }
      LIST -> when (at.tab) {
        0 -> when (at.row) {
          0 -> open(Sheets.Playlist)
          1 -> open(Sheets.Chapters)
          else -> playlist.getOrNull(at.row - 2)?.let { vm.playPlaylistItem(it.index) }
        }
        1 -> when (at.row) {
          0 -> open(Sheets.SubtitleTracks)
          1 -> open(Sheets.AudioTracks)
          2 -> configure(Panels.SubtitleSettings)
          3 -> configure(Panels.SubtitleDelay)
          4 -> configure(Panels.AudioDelay)
          5 -> open(Sheets.AudioOutput)
          6 -> open(Sheets.Equalizer)
        }
        2 -> when (at.row) {
          0 -> configure(Panels.PlayerSettings)
          1 -> open(Sheets.More)
          2 -> open(Sheets.AspectRatios)
          3 -> open(Sheets.VideoZoom)
          4 -> open(Sheets.Decoders)
          5 -> configure(Panels.VideoFilters)
          6 -> open(Sheets.MediaInfo)
          7 -> open(Sheets.SleepTimer)
          8 -> { classic = true; vm.showControls() }
        }
      }
    }
  }

  fun back() {
    when {
      editingSlot != null -> editingSlot = null
      vm.sheetShown.value != Sheets.None -> open(Sheets.None)
      vm.panelShown.value != Panels.None -> configure(Panels.None)
      classic -> classic = false
      cursor.slot == LIST -> cursor = cursor.copy(slot = PLAY)
      else -> exit()
    }
  }
  BackHandler { back() }

  // Register right-stick target for video playback.
  val currentPosSec by rememberUpdatedState(position.takeIf { it.isFinite() }?.toInt()?.coerceAtLeast(0) ?: 0)
  val currentEndSec by rememberUpdatedState(endSec)
  val currentAbLoop by rememberUpdatedState(abLoop)
  val currentRightMode by rememberUpdatedState(rightStickMode)
  val currentBlocked by rememberUpdatedState(overlay || classic || editingSlot != null || touchingSlider)

  DisposableEffect(input, vm) {
    val target = DuoRightStickTarget(
      isMusic = false,
      mode = { currentRightMode },
      isBlocked = { currentBlocked },
      positionSec = { currentPosSec },
      durationSec = { currentEndSec },
      abLoopStartSec = { currentAbLoop.a?.toInt() },
      abLoopEndSec = { currentAbLoop.b?.toInt() },
      onVolumeStep = { delta ->
        val pct = vm.changeSystemVolumeBy(delta)
        volumeHudPercent = pct
        volumeHudToken++
      },
      onSeekPreview = { baseSec, targetSec, deltaSec ->
        seekPreview = DuoSeekPreviewState(baseSec, targetSec, deltaSec)
      },
      onSeekCommit = { targetSec ->
        seekPreview = null
        DuoVideoPreviewBridge.clear()
        vm.seekFromScrub(targetSec.toFloat())
      },
      onSeekCancel = {
        seekPreview = null
      },
    )
    input?.rightStickTarget = target
    onDispose {
      if (input?.rightStickTarget === target) input.rightStickTarget = null
    }
  }

  val process by rememberUpdatedState<(DuoKey) -> Boolean> { key ->
    if (vm.sheetShown.value != Sheets.None || vm.panelShown.value != Panels.None || classic) {
      false // lower sheet/panel owns focus and the Back dispatcher
    } else if (editingSlot != null) {
      when (key) {
        DuoKey.OK, DuoKey.BACK -> editingSlot = null
        DuoKey.LEFT -> when (editingSlot) {
          VOLUME -> vm.changeSystemVolumeBy(-1)
          BRIGHTNESS -> stepBrightness(-0.05f)
        }
        DuoKey.RIGHT -> when (editingSlot) {
          VOLUME -> vm.changeSystemVolumeBy(1)
          BRIGHTNESS -> stepBrightness(0.05f)
        }
        else -> Unit
      }
      true
    } else {
      val current = cursor.clamp(count)
      when {
        key == DuoKey.BACK -> back()
        key == DuoKey.MENU -> vm.pauseUnpause()
        key == DuoKey.SELECT -> open(Sheets.More)
        key == DuoKey.PREV -> {
          input?.cancelRightStick(false)
          when {
            playlist.size > 1 -> vm.playPrevious()
            chapters.size > 1 -> vm.stepPlaybackChapter(-1)
          }
        }
        key == DuoKey.NEXT -> {
          input?.cancelRightStick(false)
          when {
            playlist.size > 1 -> vm.playNext()
            chapters.size > 1 -> vm.stepPlaybackChapter(1)
          }
        }
        key == DuoKey.SUB -> open(Sheets.SubtitleTracks)
        key == DuoKey.AUDIO -> open(Sheets.AudioTracks)
        key == DuoKey.OK -> activate(current)
        current.slot == SEEK && key == DuoKey.LEFT -> { input?.cancelRightStick(false); vm.seekBy(-10) }
        current.slot == SEEK && key == DuoKey.RIGHT -> { input?.cancelRightStick(false); vm.seekBy(10) }
        else -> cursor = current.move(key, count)
      }
      true
    }
  }
  DisposableEffect(input) {
    input?.console = { process(it) }
    onDispose { input?.console = null }
  }

  if (classic) {
    Column(Modifier.fillMaxSize().background(Color.Black)) {
      TextButton(onClick = { classic = false }) { Text(duoRes.getString(DuoR.string.duo_back_console)) }
      Box(Modifier.weight(1f)) { original() }
    }
    return
  }

  val colors = MaterialTheme.colorScheme
  val type = MaterialTheme.typography
  fun Modifier.ring(selected: Boolean, radius: Int = 14): Modifier =
    if (selected && !overlay) border(3.dp, DuoFocusColor, RoundedCornerShape(radius.dp)) else this
  fun select(slot: Int) = activate(focus.copy(slot = slot))

  Box(Modifier.fillMaxSize().background(colors.surface)) {
    if (!overlay) {
      Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
        // Header bar
        Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
          TextButton(onClick = { select(EXIT) }, modifier = Modifier.ring(focus.slot == EXIT)) { Text(duoRes.getString(DuoR.string.duo_back)) }
          Text(
            title,
            Modifier.weight(1f).padding(horizontal = 8.dp),
            color = colors.onSurface,
            style = type.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(if (paused == true) duoRes.getString(DuoR.string.duo_paused) else duoRes.getString(DuoR.string.duo_active), style = type.labelMedium, color = colors.primary)
        }

        // Main 46:54 split
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          // Left column: Play card + Adjustment card, equal width & corner radius, 10 dp gap
          Column(
            modifier = Modifier
              .weight(.46f)
              .fillMaxHeight()
              .verticalScroll(leftScroll),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            // Card 1: Playback controls
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(20.dp),
              color = colors.surfaceContainer,
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Timeline(
                  vm = vm,
                  preview = seekPreview,
                  modifier = Modifier.ring(focus.slot == SEEK),
                  onFocus = { cursor = focus.copy(slot = SEEK) },
                  onTouchStateChanged = { touching, dragTargetSec ->
                    touchingSlider = touching
                    touchDragSec = dragTargetSec
                    if (touching) {
                      input?.cancelRightStick(false)
                      seekPreview = null
                    }
                  },
                )
                Row(
                  Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceEvenly,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  for (slot in REW..FWD) {
                    val main = slot == PLAY
                    val icon = when (slot) {
                      REW -> Icons.Platform.Replay10
                      FWD -> Icons.Platform.Forward10
                      else -> if (paused == true) Icons.Platform.Play else Icons.Platform.Pause
                    }
                    val label = when (slot) {
                      REW -> duoRes.getString(DuoR.string.duo_rewind)
                      FWD -> duoRes.getString(DuoR.string.duo_forward)
                      else -> if (paused == true) duoRes.getString(DuoR.string.duo_play) else duoRes.getString(DuoR.string.duo_pause)
                    }
                    Box(
                      Modifier
                        .size(if (main) 64.dp else 48.dp)
                        .ring(focus.slot == slot, 50)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(if (main) colors.primary else colors.surfaceContainerHighest)
                        .clickable { select(slot) },
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        painterResource(icon),
                        label,
                        Modifier.size(if (main) 30.dp else 22.dp),
                        tint = if (main) colors.onPrimary else colors.onSurface,
                      )
                    }
                  }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  listOf("${speed ?: 1f}×", duoRes.getString(DuoR.string.duo_ratio), duoRes.getString(DuoR.string.duo_snap)).forEachIndexed { i, text ->
                    Box(
                      Modifier
                        .weight(1f)
                        .height(44.dp)
                        .ring(focus.slot == SPEED + i)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceContainerHigh)
                        .clickable { select(SPEED + i) },
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(text, style = type.labelLarge, maxLines = 1)
                    }
                  }
                }
              }
            }

            // Card 2: Volume & Upper-screen brightness sliders
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(20.dp),
              color = colors.surfaceContainer,
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                // Volume row (system media volume only, capped at 100%)
                val volEditing = editingSlot == VOLUME
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .ring(focus.slot == VOLUME)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = duoRes.getString(DuoR.string.duo_volume),
                      style = type.labelMedium,
                      color = if (volEditing) colors.primary else colors.onSurface,
                      fontWeight = if (volEditing) FontWeight.SemiBold else FontWeight.Medium,
                    )
                    Text(
                      text = "$volumePercent%",
                      style = type.labelLarge.copy(fontFeatureSettings = "tnum"),
                      color = if (volEditing) colors.primary else colors.onSurfaceVariant,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                  DuoThinSlider(
                    value = volumePercent / 100f,
                    activeColor = if (volEditing) colors.primary else colors.primary.copy(alpha = 0.85f),
                    trackColor = colors.surfaceContainerHighest,
                    onValueChange = { fraction ->
                      touchingSlider = true
                      input?.cancelRightStick(false)
                      cursor = focus.copy(slot = VOLUME)
                      vm.changeVolumePercentTo((fraction * 100f).roundToInt().coerceIn(0, 100), showUi = false)
                    },
                    onValueChangeFinished = { touchingSlider = false },
                  )
                }

                // Upper-screen brightness row (5%-100% manual + Auto toggle)
                val brightEditing = editingSlot == BRIGHTNESS
                val brightFraction = brightness.coerceIn(0.05f, 1f)
                val brightPct = (brightFraction * 100f).roundToInt().coerceIn(5, 100)
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .ring(focus.slot == BRIGHTNESS)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = duoRes.getString(DuoR.string.duo_brightness),
                      style = type.labelMedium,
                      color = if (brightEditing) colors.primary else colors.onSurface,
                      fontWeight = if (brightEditing) FontWeight.SemiBold else FontWeight.Medium,
                    )
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Box(
                        modifier = Modifier
                          .clip(RoundedCornerShape(10.dp))
                          .background(if (autoBrightness) colors.primaryContainer else colors.surfaceContainerHigh)
                          .clickable {
                            cursor = focus.copy(slot = BRIGHTNESS)
                            if (autoBrightness) setBrightnessManual(brightFraction) else setBrightnessAuto()
                          }
                          .padding(horizontal = 8.dp, vertical = 2.dp),
                      ) {
                        Text(
                          text = duoRes.getString(DuoR.string.duo_auto),
                          style = type.labelSmall,
                          color = if (autoBrightness) colors.onPrimaryContainer else colors.onSurfaceVariant,
                          fontWeight = FontWeight.SemiBold,
                        )
                      }
                      Text(
                        text = if (autoBrightness) duoRes.getString(DuoR.string.duo_system) else "$brightPct%",
                        style = type.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = if (brightEditing) colors.primary else colors.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                      )
                    }
                  }
                  DuoThinSlider(
                    value = ((brightFraction - 0.05f) / 0.95f).coerceIn(0f, 1f),
                    activeColor = if (brightEditing) colors.primary else colors.primary.copy(alpha = 0.85f),
                    trackColor = colors.surfaceContainerHighest,
                    onValueChange = { fraction ->
                      touchingSlider = true
                      input?.cancelRightStick(false)
                      cursor = focus.copy(slot = BRIGHTNESS)
                      setBrightnessManual(0.05f + fraction * 0.95f)
                    },
                    onValueChangeFinished = { touchingSlider = false },
                  )
                }
              }
            }
          }

          // Right column: Queue / Tracks / Settings (unchanged behavior)
          Column(Modifier.weight(.54f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().height(42.dp)) {
              tabs.forEachIndexed { i, text ->
                val active = i == focus.tab
                Box(
                  Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (active) colors.secondaryContainer else colors.surface)
                    .clickable { cursor = DuoCursor(LIST, i) },
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text,
                    style = type.titleSmall,
                    color = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
                  )
                }
              }
            }
            LazyColumn(
              Modifier.weight(1f).padding(top = 6.dp),
              state = list,
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              items(count) { i ->
                val item = if (focus.tab == 0) playlist.getOrNull(i - labels.size) else null
                val playing = item?.isPlaying == true
                Row(
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .ring(focus.slot == LIST && focus.row == i)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (playing) colors.primaryContainer else colors.surfaceContainerLow)
                    .clickable { activate(focus.copy(slot = LIST, row = i)) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (item != null) {
                    Text(
                      if (playing) "▶" else (i - 1).toString(),
                      Modifier.width(30.dp),
                      color = colors.primary,
                      style = type.labelMedium,
                    )
                  }
                  Text(
                    item?.title ?: labels.getOrNull(i).orEmpty(),
                    Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = if (playing) colors.onPrimaryContainer else colors.onSurface,
                    style = type.bodyMedium,
                    fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,
                  )
                  if (item == null) Text("›", color = colors.onSurfaceVariant)
                }
              }
            }
          }
        }

        // Bottom hint bar: shared across video and music, with temporary overrides for preview / edit.
        val (hintLine1, hintLine2) = duoVideoHintLines(
          text = duoRes::duoLabel,
          seekPreview = seekPreview != null,
          editingSlider = editingSlot != null,
          rightStickMode = rightStickMode,
        )
        DuoControlHintBar(
          line1 = hintLine1,
          line2 = hintLine2,
          highlight = seekPreview != null || editingSlot != null,
          modifier = Modifier.padding(top = 4.dp),
        )
      }

      // Floating volume HUD pill when adjusted via right stick (auto-hides after 800 ms)
      volumeHudPercent?.let { pct ->
        Surface(
          modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 52.dp),
          shape = RoundedCornerShape(20.dp),
          color = colors.inverseSurface,
          shadowElevation = 6.dp,
        ) {
          Text(
            text = duoRes.getString(DuoR.string.duo_volume) + " $pct%",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = colors.inverseOnSurface,
            style = type.labelLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
    if (overlay) DuoMenus(vm, options, sheet, panel, speed, ::open, ::configure)
  }
}

@Composable
private fun DuoThinSlider(
  value: Float,
  activeColor: Color,
  trackColor: Color,
  onValueChange: (Float) -> Unit,
  onValueChangeFinished: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(48.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
      val radius = CornerRadius(size.height / 2f, size.height / 2f)
      drawRoundRect(color = trackColor, size = size, cornerRadius = radius)
      val fillW = (size.width * value.coerceIn(0f, 1f)).coerceAtLeast(0f)
      drawRoundRect(color = activeColor, size = Size(fillW, size.height), cornerRadius = radius)
    }
    Slider(
      value = value.coerceIn(0f, 1f),
      onValueChange = onValueChange,
      onValueChangeFinished = onValueChangeFinished,
      modifier = Modifier.fillMaxWidth(),
      colors = SliderDefaults.colors(
        thumbColor = activeColor,
        activeTrackColor = Color.Transparent,
        inactiveTrackColor = Color.Transparent,
      ),
    )
  }
}

@Composable
private fun Timeline(
  vm: PlayerViewModel,
  preview: DuoSeekPreviewState?,
  modifier: Modifier,
  onFocus: () -> Unit,
  onTouchStateChanged: (Boolean, Int?) -> Unit,
) {
  val windowRenderVisible = rememberWindowRenderVisible()
  val position by
    vm.precisePosition.collectAsStateRenderVisible(
      0f,
      windowRenderVisible,
      onUpdate = { LidAudioPowerPerf.onProgressUpdate(LidAudioWindowKind.LOWER) },
    )
  val length by vm.preciseDuration.collectAsStateWithLifecycle()
  val estimate by PlaybackSession.propInt["duration"].collectAsStateWithLifecycle()
  val end = length.takeIf { it.isFinite() && it > 0f } ?: (estimate ?: 0).coerceAtLeast(0).toFloat()
  var drag by remember(vm) { mutableStateOf<Float?>(null) }
  val livePos = position.takeIf { it.isFinite() }?.coerceIn(0f, end) ?: 0f
  val current = drag ?: livePos

  fun stamp(value: Float): String {
    if (end <= 0f) return "—:—"
    val s = value.toInt().coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    else "%02d:%02d".format(s / 60, s % 60)
  }

  val colors = MaterialTheme.colorScheme
  Column(modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      if (preview != null) {
        Text(
          text = "${stamp(preview.targetSec.toFloat())}  ${formatDuoSeekDelta(preview.deltaSec, androidx.compose.ui.platform.LocalResources.current::duoLabel)}",
          style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
          color = colors.primary,
          fontWeight = FontWeight.SemiBold,
        )
      } else {
        Text(
          text = stamp(current),
          style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        )
      }
      Text(
        text = stamp(end),
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        color = colors.onSurfaceVariant,
      )
    }
    Box(
      modifier = Modifier.fillMaxWidth().height(40.dp),
      contentAlignment = Alignment.Center,
    ) {
      val liveFrac = if (end > 0f) (current / end).coerceIn(0f, 1f) else 0f
      val previewFrac = if (preview != null && end > 0f) (preview.targetSec.toFloat() / end).coerceIn(0f, 1f) else null
      Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = colors.surfaceContainerHighest, size = size, cornerRadius = radius)
        drawRoundRect(
          color = colors.primary,
          size = Size(size.width * liveFrac, size.height),
          cornerRadius = radius,
        )
        if (previewFrac != null) {
          val startX = minOf(liveFrac, previewFrac) * size.width
          val spanW = kotlin.math.abs(previewFrac - liveFrac) * size.width
          drawRoundRect(
            color = colors.primary.copy(alpha = 0.45f),
            topLeft = Offset(startX, 0f),
            size = Size(spanW, size.height),
            cornerRadius = radius,
          )
          drawCircle(
            color = colors.primary,
            radius = 6.dp.toPx(),
            center = Offset(size.width * previewFrac, size.height / 2f),
          )
        }
      }
      Slider(
        value = current.coerceIn(0f, end),
        valueRange = 0f..end.coerceAtLeast(1f),
        enabled = end > 0f,
        onValueChange = {
          onFocus()
          drag = it
          onTouchStateChanged(true, it.toInt())
        },
        onValueChangeFinished = {
          val finalPos = drag
          drag = null
          onTouchStateChanged(false, null)
          DuoVideoPreviewBridge.clear()
          finalPos?.let { vm.seekFromScrub(it) }
        },
        colors = SliderDefaults.colors(
          thumbColor = colors.primary,
          activeTrackColor = Color.Transparent,
          inactiveTrackColor = Color.Transparent,
          disabledActiveTrackColor = Color.Transparent,
          disabledInactiveTrackColor = Color.Transparent,
        ),
      )
    }
  }
}

/** The same sheets and panels as single-screen mpvRx, backed by its current playback session. */
@Composable
private fun DuoMenus(
  viewModel: PlayerViewModel, playerPreferences: PlayerPreferences, sheetShown: Sheets,
  panel: Panels, playbackSpeed: Float?, onOpenSheet: (Sheets) -> Unit, onOpenPanel: (Panels) -> Unit,
) {
  val windowRenderVisible = rememberWindowRenderVisible()
  val subtitles by viewModel.subtitleTracks.collectAsState(persistentListOf())
  val audioTracks by viewModel.audioTracks.collectAsState(persistentListOf())
  val chapters by viewModel.playbackChapters.collectAsStateWithLifecycle(persistentListOf())
  val presets by playerPreferences.speedPresets.collectAsState()
  val sortedSpeedPresets = remember(presets) { presets.mapNotNull { it.toFloatOrNull() }.sorted() }
  val configured by PlaybackSession.propString["hwdec"].collectAsStateWithLifecycle()
  val active by PlaybackSession.propString["hwdec-current"].collectAsStateWithLifecycle()
  val decoder = Decoder.getDecoderFromValue(active?.takeIf { it.isNotBlank() } ?: configured ?: "auto")
  val position =
    viewModel.precisePosition.collectAsStateRenderVisible(
      0f,
      windowRenderVisible,
      onUpdate = { LidAudioPowerPerf.onProgressUpdate(LidAudioWindowKind.LOWER) },
    )
  val pending = viewModel.pendingChapterSeek.collectAsStateWithLifecycle()
  val currentChapter by remember(chapters) {
    derivedStateOf { viewModel.resolveChapterIndex(chapters, position.value, pending.value).takeIf { it >= 0 } }
  }
  PlayerSheets(
    viewModel = viewModel,
    sheetShown = sheetShown,
    subtitles = subtitles.toImmutableList(),
    onAddSubtitle = viewModel::addSubtitle,
    onToggleSubtitle = viewModel::toggleSubtitle,
    isSubtitleSelected = viewModel::isSubtitleSelected,
    subtitleSelectionIndicator = viewModel::subtitleSelectionIndicator,
    onRemoveSubtitle = viewModel::removeSubtitle,
    audioTracks = audioTracks.toImmutableList(),
    onAddAudio = viewModel::addAudio,
    onSelectAudio = viewModel::selectAudioTrack,
    chapter = currentChapter?.let(chapters::getOrNull),
    chapters = chapters.toImmutableList(),
    onSeekToChapter = {
      chapters.getOrNull(it)?.let(viewModel::seekToPlaybackChapter)
    },
    decoder = decoder,
    onUpdateDecoder = { PlaybackSession.setPropertyString("hwdec", it.value) },
    speed = playbackSpeed ?: playerPreferences.defaultSpeed.get(),
    onSpeedChange = { PlaybackSession.setPropertyFloat("speed", it.toFixed(2)) },
    onAddSpeedPreset = { playerPreferences.speedPresets += it.toFixed(2).toString() },
    onRemoveSpeedPreset = { playerPreferences.speedPresets -= it.toFixed(2).toString() },
    speedPresets = sortedSpeedPresets,
    onStartSleepTimer = viewModel::startTimer,
    onOpenPanel = onOpenPanel,
    onShowSheet = onOpenSheet,
    onDismissRequest = { onOpenSheet(Sheets.None) },
  )

  PlayerPanels(panelShown = panel, viewModel = viewModel, onDismissRequest = { onOpenPanel(Panels.None) })
}
