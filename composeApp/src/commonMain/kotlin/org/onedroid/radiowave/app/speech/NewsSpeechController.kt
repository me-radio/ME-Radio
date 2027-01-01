package org.onedroid.radiowave.app.speech

expect class NewsSpeechController(context: Any) {
    /** Called with an Arabic explanation when no speech output is available
     *  (e.g. a TV without a TTS engine or Arabic voice and no optional
     *  speech engine installed), instead of failing silently. */
    var onSpeechUnavailable: ((String) -> Unit)?

    /** Called when the optional engine is disabled after a native failure;
     *  speech falls back to system TTS and the bulletin continues. */
    var onEngineDisabled: ((String) -> Unit)?

    /** One-time Arabic notice if a previous launch crashed in the engine. */
    fun consumeEngineCrashNotice(): String?

    /**
     * Speak [text]. With [skipDictionary] the text is fixed/pre-normalized
     * (bulletin intro/outro) and bypasses the pronunciation dictionary,
     * so it is ready instantly even on weak TV hardware.
     */
    fun speak(text: String, skipDictionary: Boolean = false, onDone: () -> Unit)

    /** Compile the pronunciation dictionary and load speech models early. */
    fun warmUp()

    /** Synthesize [text] in the background so a later speak() starts instantly. */
    fun prefetch(text: String, skipDictionary: Boolean = false)
    fun stop()
    fun startBackgroundPlayback()
    fun stopBackgroundPlayback()
}
