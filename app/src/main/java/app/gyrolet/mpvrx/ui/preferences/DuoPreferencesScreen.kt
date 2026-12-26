/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.preferences

import android.os.SystemClock
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.ui.player.LidAudioPowerPerf
import app.gyrolet.mpvrx.ui.player.PlayerActivity
import app.gyrolet.mpvrx.ui.player.parseDuoBrowseLayout
import app.gyrolet.mpvrx.ui.preferences.components.SwitchPreference
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import app.gyrolet.mpvrx.ui.preferences.components.AppListPreference as ListPreference

@Serializable
object DuoPreferencesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val preferences = koinInject<PlayerPreferences>()
    val duoMode by preferences.duoMode.collectAsState()
    val rightStickMode by preferences.duoRightStickMode.collectAsState()
    val browseLayout by preferences.duoBrowseLayout.collectAsState()
    val layout = parseDuoBrowseLayout(browseLayout).name
    val rightStickOptions =
      listOf(
        "VOLUME_AND_SEEK" to stringResource(R.string.pref_duo_right_stick_volume_and_seek),
        "VOLUME_ONLY" to stringResource(R.string.pref_duo_right_stick_volume_only),
        "OFF" to stringResource(R.string.pref_duo_right_stick_off),
      )
    val browsePreviewLabel = stringResource(R.string.pref_duo_browse_layout_preview)
    val browseClassicLabel = stringResource(R.string.pref_duo_browse_layout_classic)
    val volumeAndSeekLabel = stringResource(R.string.pref_duo_right_stick_volume_and_seek)
    var perfEnabled by remember { mutableStateOf(LidAudioPowerPerf.enabled) }
    var perfSnapshot by remember { mutableStateOf("") }
    Scaffold(
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(id = R.string.pref_duo_title),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val (settingsListState, settingsHighlight) =
          rememberSettingsSearchList(DuoPreferencesScreen, MaterialTheme.colorScheme.primary)
        LazyColumn(
          state = settingsListState,
          contentPadding = settingsContentPadding(),
          modifier =
            Modifier
              .fillMaxSize()
              .padding(padding)
              .then(settingsHighlight),
        ) {
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.First,
              title = stringResource(R.string.pref_section_duo),
              modifier = Modifier.settingsSearchTarget(R.string.pref_duo_title),
            )
          }
          item {
            PreferenceCard {
              SwitchPreference(
                modifier = Modifier.settingsSearchTarget(R.string.pref_duo_mode_title),
                value = duoMode,
                onValueChange = { enabled ->
                  if (enabled) {
                    preferences.externalDisplayProjection.set(false)
                    (context as? PlayerActivity)?.setExternalDisplayProjectionEnabled(false)
                  }
                  preferences.duoMode.set(enabled)
                },
                title = { Text(stringResource(R.string.pref_duo_mode_title)) },
                summary = {
                  Text(
                    stringResource(R.string.pref_duo_mode_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              ExpressivePreferenceItem {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_duo_browse_layout_title),
                  value = layout,
                  onValueChange = { preferences.duoBrowseLayout.set(it) },
                  values = listOf("PREVIEW", "CLASSIC_SPAN"),
                  valueToText = { value ->
                    AnnotatedString(if (value == "PREVIEW") browsePreviewLabel else browseClassicLabel)
                  },
                  title = { Text(stringResource(R.string.pref_duo_browse_layout_title)) },
                  summary = {
                    Text(
                      if (layout == "PREVIEW") browsePreviewLabel else browseClassicLabel,
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }

              PreferenceDivider()

              ExpressivePreferenceItem {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_duo_right_stick_mode_title),
                  value = rightStickMode,
                  onValueChange = { preferences.duoRightStickMode.set(it) },
                  values = rightStickOptions.map { it.first },
                  valueToText = { value ->
                    AnnotatedString(
                      rightStickOptions.firstOrNull { it.first == value }?.second
                        ?: volumeAndSeekLabel,
                    )
                  },
                  title = { Text(stringResource(R.string.pref_duo_right_stick_mode_title)) },
                  summary = {
                    Text(
                      rightStickOptions.firstOrNull { it.first == rightStickMode }?.second
                        ?: volumeAndSeekLabel,
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
              }
            }
          }
          if (BuildConfig.DEBUG) {
            item {
              PreferenceSectionHeader(
                position = PreferenceSectionPosition.Middle,
                title = "Debug: window audio counters",
              )
            }
            item {
              PreferenceCard {
                SwitchPreference(
                  value = perfEnabled,
                  onValueChange = { enabled ->
                    perfEnabled = enabled
                    LidAudioPowerPerf.setEnabled(enabled, SystemClock.uptimeMillis())
                                    app.gyrolet.mpvrx.ui.player.configureMusicTrace(context)
                    perfSnapshot = ""
                  },
                  title = { Text("In-memory counters (debug only)") },
                  summary = {
                    Text(
                      "Off by default. Counts visibility, render/synthesis, capture, progress, volume and wake-lock time; never logs or writes to disk.",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
                PreferenceDivider()
                androidx.compose.foundation.layout.Row {
                  TextButton(
                    onClick = {
                      LidAudioPowerPerf.reset(SystemClock.uptimeMillis())
                                    app.gyrolet.mpvrx.ui.player.configureMusicTrace(context)
                      perfSnapshot = "Counters reset."
                    },
                  ) { Text("Reset") }
                  TextButton(
                    onClick = {
                      val now = SystemClock.uptimeMillis()
                      val snapshot = LidAudioPowerPerf.snapshot(now)
                      val hidden =
                        when {
                          !LidAudioPowerPerf.enabled -> "未测（计数器未启用）"
                          snapshot["hiddenActive"] == 1L ->
                            "隐藏中：${snapshot["hiddenCurrentDurationMs"]}ms" +
                              "（收尾 ${snapshot["hiddenCurrentSettleMs"]}ms + 稳定 ${snapshot["hiddenCurrentStableMs"]}ms）"
                          (snapshot["hiddenIntervals"] ?: 0L) > 0L ->
                            "上一段隐藏：${snapshot["lastHiddenDurationMs"]}ms" +
                              "（收尾 ${snapshot["lastHiddenSettleMs"]}ms + 稳定 ${snapshot["lastHiddenStableMs"]}ms）"
                          else -> "未测（尚无完整或进行中的全隐藏区间）"
                        }
                      perfSnapshot =
                        app.gyrolet.mpvrx.ui.player.MusicTrace.summary() + "\n隐藏统计：$hidden\n" +
                          snapshot.entries.joinToString(separator = "\n") { "${it.key}=${it.value}" }
                    },
                  ) { Text("Read") }
                }
                if (perfSnapshot.isNotEmpty()) {
                  Text(
                    perfSnapshot,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
