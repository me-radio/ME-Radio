package org.onedroid.radiowave.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatform
import org.onedroid.radiowave.app.utils.AppPreferences
import org.onedroid.radiowave.presentation.news.NewsSpeechTextNormalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

actual class NewsSpeechController actual constructor(context: Any) {
    private val appContext = (context as Context).applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val speechScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engineManager: SpeechEngineManager by lazy {
        KoinPlatform.getKoin().get<SpeechEngineManager>()
    }
    private val appPreferences: AppPreferences by lazy {
        KoinPlatform.getKoin().get<AppPreferences>()
    }

    private var completion: (() -> Unit)? = null
    private var pendingText: String? = null
    private var ready = false
    private var utteranceSequence = 0
    private var activeUtteranceId: String? = null
    private var synthesisJob: Job? = null
    @Volatile private var activeAudioTrack: AudioTrack? = null
    private lateinit var engine: TextToSpeech

    init {
        engine = TextToSpeech(appContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                // Some Android TV builds expose an incomplete TTS implementation.
                // Voice discovery/configuration must never crash the bulletin activity.
                runCatching { configureArabicVoice() }
                pendingText?.let { text ->
                    pendingText = null
                    speakSystemNow(text)
                }
            }
        }

        runCatching {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    if (utteranceId == activeUtteranceId) {
                        activeUtteranceId = null
                        val callback = completion
                        completion = null
                        callback?.invoke()
                    }
                }
            }

            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    if (utteranceId == activeUtteranceId) {
                        activeUtteranceId = null
                        val callback = completion
                        completion = null
                        callback?.invoke()
                    }
                }
            }
            })
        }
    }

    private fun configureArabicVoice() {
        val egyptianArabic = Locale("ar", "EG")
        val voices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())

        val bestArabicVoice = voices
            .asSequence()
            .filter { it.locale.language.equals("ar", ignoreCase = true) }
            .filterNot { voice ->
                voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
            }
            .sortedWith(
                compareBy<Voice> { if (it.locale.country.equals("EG", ignoreCase = true)) 0 else 1 }
                    .thenBy { if (it.isNetworkConnectionRequired) 1 else 0 }
                    .thenByDescending { it.quality }
                    .thenBy { it.latency }
            )
            .firstOrNull()

        val languageStatus = engine.setLanguage(egyptianArabic)
        if (bestArabicVoice != null) {
            val voiceStatus = runCatching { engine.setVoice(bestArabicVoice) }
                .getOrDefault(TextToSpeech.ERROR)
            if (voiceStatus == TextToSpeech.SUCCESS) {
                engine.setSpeechRate(0.94f)
                engine.setPitch(1.0f)
                return
            }
        }

        if (languageStatus == TextToSpeech.LANG_MISSING_DATA ||
            languageStatus == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            engine.setLanguage(Locale("ar"))
        }
        engine.setSpeechRate(0.94f)
        engine.setPitch(1.0f)
    }

    actual fun speak(text: String, onDone: () -> Unit) {
        stop()
        completion = onDone

        val optionalEngineInstalled = runCatching { engineManager.isInstalled() }.getOrDefault(false)
        if (optionalEngineInstalled) {
            speakWithOptionalEngine(text)
        } else {
            // Prepare pronunciations off the main thread for both Android TTS and TinyVoca.
            val requestId = utteranceSequence
            speechScope.launch {
                val preparedText = withContext(Dispatchers.Default) {
                    NewsSpeechTextNormalizer.prepare(text)
                }
                mainHandler.post {
                    if (requestId == utteranceSequence) {
                        if (ready) speakSystemNow(preparedText) else pendingText = preparedText
                    }
                }
            }
        }
    }

    private fun speakWithOptionalEngine(text: String) {
        val requestId = utteranceSequence
        synthesisJob = speechScope.launch {
            var preparedText = text
            try {
                preparedText = withContext(Dispatchers.Default) {
                    NewsSpeechTextNormalizer.prepare(text)
                }
                val audio = synthesizeWithTinyVoca(preparedText)
                if (requestId != utteranceSequence) return@launch
                playGeneratedAudio(audio, requestId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mainHandler.post {
                    if (requestId == utteranceSequence) {
                        if (ready) speakSystemNow(preparedText) else pendingText = preparedText
                    }
                }
            }
        }
    }

    private suspend fun synthesizeWithTinyVoca(text: String): FloatArray = withContext(Dispatchers.Default) {
        val bridge = engineManager.runtimeBridge()
        bridge.initialize()

        val expandedText = ArabicNumberExpander.expand(text)
        val phrases = ArabicPhonemizer(CattArabicDiacritizer(bridge)).phonemize(expandedText)
        if (phrases.isEmpty()) throw IllegalArgumentException("لا يوجد نص عربي صالح للنطق")

        val voice = if (appPreferences.getNewsSpeechVoiceSync() == "nm2") 3 else 2
        val output = ArrayList<Float>()
        val silenceSamples = (SAMPLE_RATE * 0.16f).toInt()

        phrases.forEachIndexed { index, phrase ->
            if (phrase.ids.size > MAX_PHONEMES) {
                throw IllegalArgumentException("النص أطول من الحد المسموح للنطق في مقطع واحد")
            }
            val samples = bridge.runTinyVoca(phrase.ids, phrase.stress, voice)
            val peak = samples.maxOfOrNull { abs(it) } ?: 0f
            val gain = if (peak > 0.0001f) min(TARGET_PEAK / peak, MAX_GAIN) else 1f
            samples.forEach { sample -> output += (sample * gain).coerceIn(-1f, 1f) }
            if (index < phrases.lastIndex) repeat(silenceSamples) { output += 0f }
        }
        output.toFloatArray()
    }

    private suspend fun playGeneratedAudio(samples: FloatArray, requestId: Int) {
        if (samples.isEmpty()) {
            finishGeneratedSpeech(requestId)
            return
        }

        var track: AudioTrack? = null
        try {
            val minimumBuffer = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(minimumBuffer * 4)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeAudioTrack = track
            val pcm = ShortArray(samples.size) { index ->
                (samples[index].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            }
            track.play()

            var offset = 0
            while (offset < pcm.size && requestId == utteranceSequence) {
                val count = min(4096, pcm.size - offset)
                val written = track.write(pcm, offset, count, AudioTrack.WRITE_BLOCKING)
                if (written < 0) throw IllegalStateException("تعذر تشغيل الصوت")
                if (written == 0) delay(10) else offset += written
            }

            while (requestId == utteranceSequence && track.playbackHeadPosition < pcm.size) {
                delay(20)
            }
            if (requestId == utteranceSequence) finishGeneratedSpeech(requestId)
        } finally {
            runCatching { track?.pause() }
            runCatching { track?.flush() }
            runCatching { track?.stop() }
            runCatching { track?.release() }
            if (activeAudioTrack === track) activeAudioTrack = null
        }
    }

    private fun finishGeneratedSpeech(requestId: Int) {
        mainHandler.post {
            if (requestId == utteranceSequence) {
                synthesisJob = null
                val callback = completion
                completion = null
                callback?.invoke()
            }
        }
    }

    private fun speakSystemNow(text: String) {
        val cleanText = text.replace(Regex("\\s+"), " ").trim()
        if (cleanText.isEmpty()) {
            val callback = completion
            completion = null
            callback?.invoke()
            return
        }
        if (!ready) {
            pendingText = text
            return
        }

        utteranceSequence += 1
        val utteranceId = "me-radio-news-$utteranceSequence"
        activeUtteranceId = utteranceId
        val result = runCatching {
            engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (result == TextToSpeech.ERROR) {
            activeUtteranceId = null
            val callback = completion
            completion = null
            callback?.invoke()
        }
    }

    actual fun startBackgroundPlayback() {
        val intent = Intent(appContext, NewsPlaybackService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        }
    }

    actual fun stopBackgroundPlayback() {
        runCatching {
            appContext.stopService(Intent(appContext, NewsPlaybackService::class.java))
        }
    }

    actual fun stop() {
        utteranceSequence += 1
        synthesisJob?.cancel()
        synthesisJob = null
        pendingText = null
        completion = null
        activeUtteranceId = null

        val track = activeAudioTrack
        activeAudioTrack = null
        if (track != null) {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
            runCatching { track.release() }
        }
        if (ready) runCatching { engine.stop() }
    }

    companion object {
        private const val SAMPLE_RATE = 24_000
        private const val TARGET_PEAK = 0.82f
        private const val MAX_GAIN = 4.0f
        private const val MAX_PHONEMES = 500
    }
}
