package org.onedroid.radiowave.presentation.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import org.onedroid.radiowave.app.utils.AppPreferences
import org.onedroid.radiowave.app.speech.SpeechEngineManager

class SettingViewModel(
    private val appPreferences: AppPreferences,
    private val speechEngineManager: SpeechEngineManager,
) : ViewModel() {

    var isSpeechEngineDialog by mutableStateOf(false)
        private set
    // Enabled, not merely present on disk: a crash-disabled engine shows
    // as not installed so the user can explicitly retry or delete it.
    var speechEngineInstalled by mutableStateOf(speechEngineManager.isEnabled())
        private set
    var isSpeechEngineDownloading by mutableStateOf(false)
        private set
    var speechEngineProgress by mutableStateOf(0f)
        private set
    var speechEngineError by mutableStateOf(speechEngineManager.disabledAfterCrashMessage())
        private set
    val speechEngineWarning: String? = speechEngineManager.preflightWarning()
    var newsSpeechVoice by mutableStateOf("nf2")
        private set

    // Guards the async load below: a voice the user picks before the saved
    // value arrives must not be overwritten by that late result.
    private var newsSpeechVoiceChangedByUser = false

    init {
        viewModelScope.launch {
            val savedVoice = appPreferences.getNewsSpeechVoice()
            if (!newsSpeechVoiceChangedByUser) {
                newsSpeechVoice = savedVoice
            }
        }
    }

    fun speechEngineDialogToggle() {
        isSpeechEngineDialog = !isSpeechEngineDialog
        speechEngineInstalled = speechEngineManager.isEnabled()
        speechEngineError = if (isSpeechEngineDialog) {
            speechEngineManager.disabledAfterCrashMessage()
        } else {
            null
        }
    }

    fun installSpeechEngine() {
        if (isSpeechEngineDownloading || speechEngineInstalled) return
        viewModelScope.launch {
            isSpeechEngineDownloading = true
            speechEngineProgress = 0f
            speechEngineError = null
            try {
                speechEngineManager.install { progress ->
                    speechEngineProgress = progress.coerceIn(0f, 1f)
                }
                speechEngineInstalled = speechEngineManager.isEnabled()
                if (!speechEngineInstalled) {
                    speechEngineError = speechEngineManager.disabledAfterCrashMessage()
                        ?: "لم يكتمل تثبيت محرك الصوت"
                }
            } catch (error: Throwable) {
                speechEngineError = error.message ?: "تعذر تنزيل محرك الصوت"
            } finally {
                isSpeechEngineDownloading = false
            }
        }
    }

    fun deleteSpeechEngine() {
        if (isSpeechEngineDownloading) return
        speechEngineManager.delete()
        speechEngineInstalled = false
        newsSpeechVoiceChangedByUser = true
        newsSpeechVoice = "nf2"
        viewModelScope.launch { appPreferences.changeNewsSpeechVoice("nf2") }
    }

    fun changeNewsSpeechVoice(value: String) {
        val safeValue = if (value == "nm2") "nm2" else "nf2"
        newsSpeechVoiceChangedByUser = true
        if (newsSpeechVoice == safeValue) {
            // Still persist: the saved value may not have loaded yet, so the
            // stored choice could differ from what is currently shown.
            viewModelScope.launch { appPreferences.changeNewsSpeechVoice(safeValue) }
            return
        }
        newsSpeechVoice = safeValue
        viewModelScope.launch { appPreferences.changeNewsSpeechVoice(safeValue) }
    }
}
