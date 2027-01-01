package org.onedroid.radiowave.presentation.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SpeechEngineDialog(
    installed: Boolean,
    downloading: Boolean,
    progress: Float,
    error: String?,
    warning: String? = null,
    selectedVoice: String,
    onInstall: () -> Unit,
    onDelete: () -> Unit,
    onVoiceChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("محرك النطق العربي") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "محرك صوت مستقل يعمل دون إنترنت بعد تنزيله. التنزيل اختياري ويبلغ حجمه حوالي 112 ميجابايت."
                )
                Text(
                    "النطق باللغة العربية الفصحى، وليس باللهجة المصرية.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (downloading) {
                    LinearProgressIndicator(
                        progress = progress,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${(progress * 100).toInt()}%")
                } else if (installed) {
                    Text(
                        "المحرك مثبت وجاهز للاستخدام دون اتصال.",
                        color = MaterialTheme.colorScheme.primary
                    )
                    VoiceOption(
                        label = "صوت نسائي — نشرة الأخبار",
                        selected = selectedVoice == "nf2",
                        onClick = { onVoiceChange("nf2") }
                    )
                    VoiceOption(
                        label = "صوت رجالي — نشرة الأخبار",
                        selected = selectedVoice == "nm2",
                        onClick = { onVoiceChange("nm2") }
                    )
                }

                if (!installed && !downloading && !warning.isNullOrBlank()) {
                    Text(warning, color = MaterialTheme.colorScheme.error)
                }

                if (!error.isNullOrBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            when {
                downloading -> TextButton(onClick = {}, enabled = false) {
                    Text("جارٍ التنزيل…")
                }
                installed -> TextButton(onClick = onDelete) {
                    Text("حذف المحرك")
                }
                else -> TextButton(onClick = onInstall) {
                    Text("تنزيل المحرك")
                }
            }
        },
        dismissButton = {
            if (!downloading) {
                TextButton(onClick = onDismiss) {
                    Text("إغلاق")
                }
            }
        }
    )
}

@Composable
private fun VoiceOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label, modifier = Modifier.padding(start = 4.dp))
    }
}
