package org.onedroid.radiowave.app.speech

expect class NewsSpeechController(context: Any) {
    /** Called with an Arabic explanation when no speech output is available
     *  (e.g. a TV without a TTS engine or Arabic voice and no optional
     *  speech engine installed), instead of failing silently. */
    var onSpeechUnavailable: ((String) -> Unit)?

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
