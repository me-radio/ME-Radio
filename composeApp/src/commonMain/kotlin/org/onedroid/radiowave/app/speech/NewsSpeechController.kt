package org.onedroid.radiowave.app.speech

expect class NewsSpeechController(context: Any) {
    /** Called with an Arabic explanation when no speech output is available
     *  (e.g. a TV without a TTS engine or Arabic voice and no optional
     *  speech engine installed), instead of failing silently. */
    var onSpeechUnavailable: ((String) -> Unit)?

    fun speak(text: String, onDone: () -> Unit)

    /** Compile the pronunciation dictionary and load speech models early. */
    fun warmUp()

    /** Synthesize [text] in the background so a later speak() starts instantly. */
    fun prefetch(text: String)
    fun stop()
    fun startBackgroundPlayback()
    fun stopBackgroundPlayback()
}
