// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.player

import android.content.res.Resources
import app.gyrolet.mpvrx.R

internal fun Resources.duoLabel(label: DuoLabel): String =
  getString(
    when (label) {
      DuoLabel.ADD_MEDIA -> R.string.duo_add_media
      DuoLabel.APP_SETTINGS -> R.string.duo_app_settings
      DuoLabel.AUDIO -> R.string.duo_audio
      DuoLabel.BOOKS -> R.string.duo_books
      DuoLabel.BOOKS_LIBRARY -> R.string.duo_books_library
      DuoLabel.CHANGE -> R.string.duo_change
      DuoLabel.CHOOSE_MEDIA -> R.string.duo_choose_media
      DuoLabel.EDIT -> R.string.duo_edit
      DuoLabel.FILES -> R.string.duo_files
      DuoLabel.FILES_HINT -> R.string.duo_files_hint
      DuoLabel.LIKE -> R.string.duo_like
      DuoLabel.LOCAL -> R.string.duo_local
      DuoLabel.MINUTE -> R.string.duo_minute
      DuoLabel.MORE -> R.string.duo_more
      DuoLabel.MUSIC_KEYS -> R.string.duo_music_keys
      DuoLabel.NAVIGATE -> R.string.duo_navigate
      DuoLabel.NETWORK -> R.string.duo_network
      DuoLabel.RECENT -> R.string.duo_recent
      DuoLabel.RECENT_HINT -> R.string.duo_recent_hint
      DuoLabel.SEC -> R.string.duo_sec
      DuoLabel.SEEK -> R.string.duo_seek
      DuoLabel.SETTINGS -> R.string.duo_settings
      DuoLabel.SHOW_QUEUE -> R.string.duo_show_queue
      DuoLabel.SNAP -> R.string.duo_snap
      DuoLabel.SNAP_HINT -> R.string.duo_snap_hint
      DuoLabel.SNAPS -> R.string.duo_snaps
      DuoLabel.STATS -> R.string.duo_stats
      DuoLabel.STATS_HINT -> R.string.duo_stats_hint
      DuoLabel.STICK -> R.string.duo_stick
      DuoLabel.STICK_VOL -> R.string.duo_stick_vol
      DuoLabel.STREAMS -> R.string.duo_streams
      DuoLabel.SUB -> R.string.duo_sub
      DuoLabel.VIDEO_KEYS -> R.string.duo_video_keys
    },
  )
