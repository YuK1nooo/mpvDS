from pathlib import Path
base=Path(__file__).resolve().parents[1]/'app/src'
files=list(base.rglob('*.kt'))
def read(f): return f.read_text(encoding='utf8')
bad=[]
for f in files:
    text=read(f)
    if f.name not in ('DuoDialog.kt','CrashActivity.kt') and 'import androidx.compose.ui.window.Dialog\n' in text: bad.append(f.name)
    if 'import androidx.compose.material3.AlertDialog\n' in text and 'attachedDialogProperties(' not in text: bad.append(f.name)
    if 'BasicAlertDialog(' in text and 'attachedDialogProperties(' not in text: bad.append(f.name)
    if 'ModalBottomSheet(' in text and 'LocalDuoInput.current != null' not in text: bad.append(f.name)
assert not bad, 'Unrouted dialog entry points: '+str(bad)
dialog=read(next(base.rglob('DuoDialog.kt')))
assert 'TYPE_APPLICATION_ATTACHED_DIALOG' in dialog and 'windowToken = token' in dialog
assert 'LocalDuoInput.current ?: return original' in dialog
assert 'window?.decorView?.windowToken ?: return null' in dialog
assert 'attachedDialogProperties(properties) ?: return' in dialog
sheet=read(next(base.rglob('ResponsiveBottomSheet.kt')))
assert sheet.index('DuoDialog(')<sheet.index('ModalBottomSheet(')
print('PASS: checked dialog, alert and modal sheet entry points, root window token, detached and single-screen guards')
