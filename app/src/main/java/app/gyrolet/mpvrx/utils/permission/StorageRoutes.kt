package app.gyrolet.mpvrx.utils.permission

internal fun allFilesAccessIntents(packageName: String) = listOf(
  "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION" to "package:$packageName",
  "android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION" to null,
  "android.settings.APPLICATION_DETAILS_SETTINGS" to "package:$packageName",
)
