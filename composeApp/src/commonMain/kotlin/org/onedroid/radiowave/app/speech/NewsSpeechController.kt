package org.onedroid.radiowave.app.speech

expect class NewsSpeechController(context: Any) {
    fun speak(text: String, onDone: () -> Unit)

    /** Compile the pronunciation dictionary and load speech models early. */
    fun warmUp()

    /** Synthesize [text] in the background so a later speak() starts instantly. */
    fun prefetch(text: String)
    fun stop()
    fun startBackgroundPlayback()
    fun stopBackgroundPlayback()
}
