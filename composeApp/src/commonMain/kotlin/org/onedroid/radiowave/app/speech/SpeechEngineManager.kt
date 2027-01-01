package org.onedroid.radiowave.app.speech

/**
 * Manages the optional offline Arabic speech engine package.
 * Model and runtime files live only in the app's private files directory.
 */
expect class SpeechEngineManager(context: Any) {
    fun isInstalled(): Boolean

    /** Installed and not disabled by the native-crash guard. */
    fun isEnabled(): Boolean

    /** Arabic explanation if a previous native crash disabled the engine. */
    fun disabledAfterCrashMessage(): String?

    /** One-time Arabic notice after a crash-disabled engine is detected. */
    fun consumeCrashNotice(): String?

    /** Arabic warning for TV / low-memory devices, null on normal phones. */
    fun preflightWarning(): String?
    fun engineRootPath(): String
    fun runtimePath(): String?
    suspend fun install(onProgress: (Float) -> Unit)
    fun delete()
}
