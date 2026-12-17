// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.presentation.components

import android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.gyrolet.mpvrx.ui.player.DuoKey
import app.gyrolet.mpvrx.ui.player.LocalDuoInput

@Composable
internal fun DuoModalEffect(dismissOnBack: Boolean, onDismissRequest: () -> Unit) {
  val panel = LocalDuoInput.current ?: return
  val enabled = rememberUpdatedState(dismissOnBack)
  val dismiss = rememberUpdatedState(onDismissRequest)
  DisposableEffect(panel) {
    val unregister = panel.modals.push(dismiss = { if (enabled.value) dismiss.value() })
    onDispose { unregister() }
  }
}

/**
 * Optional local key handler for a popup in dual-screen mode. The popup registers it after the
 * generic modal layer so that only the topmost popup receives the press, and unregisters it when
 * the popup leaves composition.
 */
@Composable
internal fun DuoModalKeyEffect(
  onDismissRequest: () -> Unit,
  onKey: (DuoKey, Boolean, Boolean) -> Boolean,
) {
  val panel = LocalDuoInput.current ?: return
  val dismiss = rememberUpdatedState(onDismissRequest)
  val key = rememberUpdatedState(onKey)
  DisposableEffect(panel) {
    val unregister =
      panel.modals.push(
        dismiss = { dismiss.value() },
        onKey = { event, down, repeat -> key.value(event, down, repeat) },
      )
    onDispose { unregister() }
  }
}

/**
 * Android 13 rejects a TYPE_APPLICATION window opened from a Presentation context.
 * Use the actual root window token even for a dialog opened from another dialog:
 * Android does not permit a subwindow to be the parent of another subwindow.
 */
@Composable
internal fun attachedDialogProperties(original: DialogProperties = DialogProperties()): DialogProperties? {
  val presentation = LocalDuoInput.current ?: return original
  val token = presentation.window?.decorView?.windowToken ?: return null
  return DialogProperties(
    dismissOnBackPress = original.dismissOnBackPress,
    dismissOnClickOutside = original.dismissOnClickOutside,
    securePolicy = original.securePolicy,
    usePlatformDefaultWidth = original.usePlatformDefaultWidth,
    decorFitsSystemWindows = original.decorFitsSystemWindows,
    windowTitle = original.windowTitle,
    windowType = TYPE_APPLICATION_ATTACHED_DIALOG,
    windowToken = token,
  )
}

@Composable
internal fun DuoDialog(
  onDismissRequest: () -> Unit,
  properties: DialogProperties = DialogProperties(),
  content: @Composable () -> Unit,
) {
  val resolved = attachedDialogProperties(properties) ?: return
  DuoModalEffect(resolved.dismissOnBackPress, onDismissRequest)
  Dialog(onDismissRequest = onDismissRequest, properties = resolved, content = content)
}
