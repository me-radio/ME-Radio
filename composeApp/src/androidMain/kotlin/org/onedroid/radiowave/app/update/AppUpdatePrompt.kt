package org.onedroid.radiowave.app.update

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun AppUpdatePrompt() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        update = AppUpdateChecker.check(context)
    }

    val availableUpdate = update ?: return

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) update = null
        },
        title = { Text("يتوفر تحديث جديد لـ ME Radio") },
        text = {
            Column {
                Text(availableUpdate.versionName)
                if (isDownloading) {
                    androidx.compose.foundation.layout.Spacer(
                        androidx.compose.ui.Modifier.height(androidx.compose.ui.unit.dp(12f))
                    )
                    CircularProgressIndicator(progress = { progress / 100f })
                    Text("جارٍ التنزيل: $progress%")
                }
                error?.let { Text(it) }
            }
        },
        confirmButton = {
            Button(
                enabled = !isDownloading,
                onClick = {
                    scope.launch {
                        isDownloading = true
                        error = null
                        try {
                            val apk = AppUpdateDownloader.download(context, availableUpdate) {
                                progress = it
                            }
                            PendingApkInstaller.installOrRequestPermission(context, apk)
                            update = null
                        } catch (exception: Exception) {
                            error = exception.message ?: "تعذر تنزيل التحديث"
                        } finally {
                            isDownloading = false
                        }
                    }
                }
            ) {
                Text(if (isDownloading) "جارٍ التنزيل..." else "تنزيل وتثبيت")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isDownloading,
                onClick = { update = null }
            ) {
                Text("لاحقًا")
            }
        }
    )
}
