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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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

    actual var onSpeechUnavailable: ((String) -> Unit)? = null
    actual var onEngineDisabled: ((String) -> Unit)? = null

    actual fun consumeEngineCrashNotice(): String? =
        runCatching { engineManager.consumeCrashNotice() }.getOrNull()

    private fun disableEngineAfterFailure() {
        runCatching { engineManager.disableAfterFailure() }
        val message = runCatching { engineManager.consumeCrashNotice() }.getOrNull()
            ?: return
        mainHandler.post { onEngineDisabled?.invoke(message) }
    }
    private var completion: (() -> Unit)? = null
    private var initFailed = false
    private var arabicAvailable = true
    private var unavailableNotified = false
    private var startedUtteranceId: String? = null
    private var pendingText: String? = null
    private var ready = false
    private var utteranceSequence = 0
    private var activeUtteranceId: String? = null
    private var synthesisJob: Job? = null
    private var prefetchJob: Job? = null
    @Volatile private var prefetchText: String? = null
    @Volatile private var prefetchedAudio: FloatArray? = null
    @Volatile private var prefetchedForText: String? = null
    @Volatile private var preparedPrefetchText: String? = null
    @Volatile private var preparedPrefetch: String? = null
    @Volatile private var activeAudioTrack: AudioTrack? = null
    private lateinit var engine: TextToSpeech

    init {
        engine = TextToSpeech(appContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) {
                // Some Android TV builds expose an incomplete TTS implementation.
                // Voice discovery/configuration must never crash the bulletin activity.
                arabicAvailable = runCatching { configureArabicVoice() }.getOrDefault(false)
                pendingText?.let { text ->
                    pendingText = null
                    speakSystemNow(text)
                }
            } else {
                // No TTS engine on this device (common on Android TV boxes).
                // Previously pendingText/completion were dropped here, so the
                // bulletin hung in silence after the opening theme.
                initFailed = true
                pendingText = null
                notifyUnavailable()
                val callback = completion
                completion = null
                callback?.invoke()
            }
        }

        runCatching {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { startedUtteranceId = utteranceId }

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
                        notifyUnavailable()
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

    private fun configureArabicVoice(): Boolean {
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
                return true
            }
        }

        var available = languageStatus != TextToSpeech.LANG_MISSING_DATA &&
            languageStatus != TextToSpeech.LANG_NOT_SUPPORTED
        if (!available) {
            val genericStatus = engine.setLanguage(Locale("ar"))
            available = genericStatus != TextToSpeech.LANG_MISSING_DATA &&
                genericStatus != TextToSpeech.LANG_NOT_SUPPORTED
        }
        engine.setSpeechRate(0.94f)
        engine.setPitch(1.0f)
        return available
    }

    private fun notifyUnavailable() {
        if (unavailableNotified) return
        unavailableNotified = true
        val message = "لا يوجد صوت عربي على هذا الجهاز، فتعذرت قراءة الأخبار. " +
            "ثبّت محرك الصوت الإضافي من إعدادات التطبيق لسماع النشرة."
        mainHandler.post { onSpeechUnavailable?.invoke(message) }
    }

    actual fun warmUp() {
        speechScope.launch {
            withContext(Dispatchers.Default) {
                // Compile the ~960 dictionary regexes and load ONNX models
                // before the opening theme ends, not after it.
                runCatching { NewsSpeechTextNormalizer.warmUp() }
                if (runCatching { engineManager.isEnabled() }.getOrDefault(false) &&
                    engineManager.beginNativeUse("warmup-initialize")
                ) {
                    try {
                        engineManager.runtimeBridge().initialize()
                    } catch (error: Throwable) {
                        disableEngineAfterFailure()
                    } finally {
                        engineManager.endNativeUse()
                    }
                }
            }
        }
    }

    actual fun prefetch(text: String, skipDictionary: Boolean) {
        if (text == prefetchText || text == prefetchedForText || text == preparedPrefetchText) return
        prefetchJob?.cancel()
        prefetchText = text
        prefetchJob = speechScope.launch {
            try {
                val preparedText = if (skipDictionary) text else withContext(Dispatchers.Default) {
                    prepareWithBudget(text, PREFETCH_PREPARE_BUDGET_MS)
                }
                if (!runCatching { engineManager.isEnabled() }.getOrDefault(false)) {
                    // System TTS: cache the prepared text so speak() after
                    // the theme/separator does not pay dictionary cost then.
                    // Previously prefetch no-oped without the optional
                    // engine, so preparation only started after the theme.
                    if (prefetchText == text) {
                        preparedPrefetch = preparedText
                        preparedPrefetchText = text
                        prefetchText = null
                    }
                    return@launch
                }
                if (!engineManager.beginNativeUse("prefetch-synthesis")) {
                    return@launch
                }
                val audio = try {
                    synthesizeWithTinyVoca(preparedText)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    disableEngineAfterFailure()
                    throw error
                } finally {
                    engineManager.endNativeUse()
                }
                if (prefetchText == text) {
                    prefetchedAudio = audio
                    prefetchedForText = text
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                // Prefetch is best-effort; speak() synthesizes normally.
                if (prefetchText == text) prefetchText = null
            }
        }
    }

    private fun prepareWithBudget(text: String, budgetMs: Long): String {
        val deadline = System.nanoTime() + budgetMs * 1_000_000L
        return NewsSpeechTextNormalizer.prepare(text) { System.nanoTime() < deadline }
    }

    actual fun speak(text: String, skipDictionary: Boolean, onDone: () -> Unit) {
        stop()
        unavailableNotified = false
        completion = onDone

        val optionalEngineInstalled = runCatching { engineManager.isEnabled() }.getOrDefault(false)
        if (optionalEngineInstalled) {
            speakWithOptionalEngine(text, skipDictionary)
        } else {
            // Prepare pronunciations off the main thread for both Android TTS and TinyVoca.
            val requestId = utteranceSequence
            speechScope.launch {
                // Use text prepared during the theme/separator when ready;
                // wait briefly for an in-flight prefetch of this same text.
                if (preparedPrefetchText != text && prefetchText == text) {
                    withTimeoutOrNull(PREFETCH_WAIT_MS) { prefetchJob?.join() }
                }
                val cachedPrepared = if (preparedPrefetchText == text) preparedPrefetch else null
                if (cachedPrepared != null) {
                    preparedPrefetch = null
                    preparedPrefetchText = null
                }
                // Short cooperative budget: phones finish well inside it
                // (full pronunciation quality); weak TVs stop early with
                // partial dictionary + number normalization instead of
                // ~30s of silence. The old 15s coroutine timeout could not
                // interrupt the CPU-bound regex loop.
                val preparedText = when {
                    skipDictionary -> text
                    cachedPrepared != null -> cachedPrepared
                    else -> withContext(Dispatchers.Default) {
                        prepareWithBudget(text, SPEAK_PREPARE_BUDGET_MS)
                    }
                }
                mainHandler.post {
                    if (requestId == utteranceSequence) {
                        if (ready) speakSystemNow(preparedText) else pendingText = preparedText
                    }
                }
            }
        }
    }

    private fun speakWithOptionalEngine(text: String, skipDictionary: Boolean = false) {
        val requestId = utteranceSequence
        synthesisJob = speechScope.launch {
            var preparedText = text
            var playedAny = false
            var nativeUseBegun = false
            try {
                // Audio prefetched during the opening theme / stinger.
                if (prefetchText == text) {
                    prefetchJob?.join()
                } else {
                    // Stale prefetch would block the shared ONNX bridge.
                    prefetchJob?.cancel()
                    prefetchText = null
                }
                val cached = if (prefetchedForText == text) prefetchedAudio else null
                if (cached != null) {
                    prefetchedAudio = null
                    prefetchedForText = null
                    if (requestId != utteranceSequence) return@launch
                    playedAny = true
                    playGeneratedAudio(cached, requestId, finish = true)
                    return@launch
                }

                // Breadcrumb covers first bulletin synthesis (model load
                // + phonemize + TinyVoca): the Xiaomi Box went silent
                // here, then the app closed.
                nativeUseBegun = engineManager.beginNativeUse("bulletin-synthesis")
                if (!nativeUseBegun) {
                    mainHandler.post {
                        if (requestId == utteranceSequence) {
                            if (ready) speakSystemNow(text) else pendingText = text
                        }
                    }
                    return@launch
                }
                preparedText = if (skipDictionary) text else withContext(Dispatchers.Default) {
                    NewsSpeechTextNormalizer.prepare(text)
                }
                val (phrases, voice) = phonemize(preparedText)
                if (requestId != utteranceSequence) return@launch

                // Stream phrase by phrase: first audio starts after the
                // first phrase is synthesized, and the next phrase is
                // synthesized while the current one plays. Previously the
                // whole bulletin was synthesized before any playback.
                coroutineScope {
                    var nextAudio = async(Dispatchers.Default) {
                        synthesizePhrase(phrases.first(), voice)
                    }
                    phrases.forEachIndexed { index, _ ->
                        val audio = nextAudio.await()
                        if (index < phrases.lastIndex) {
                            val nextPhrase = phrases[index + 1]
                            nextAudio = async(Dispatchers.Default) {
                                synthesizePhrase(nextPhrase, voice)
                            }
                        }
                        if (requestId != utteranceSequence) return@coroutineScope
                        playedAny = true
                        val withPause = if (index < phrases.lastIndex) {
                            audio + FloatArray((SAMPLE_RATE * 0.16f).toInt())
                        } else {
                            audio
                        }
                        playGeneratedAudio(withPause, requestId, finish = index == phrases.lastIndex)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                disableEngineAfterFailure()
                if (playedAny) {
                    // Do not repeat already-played speech via system TTS.
                    finishGeneratedSpeech(requestId)
                } else {
                    mainHandler.post {
                        if (requestId == utteranceSequence) {
                            if (ready) speakSystemNow(preparedText) else pendingText = preparedText
                        }
                    }
                }
            } finally {
                if (nativeUseBegun) engineManager.endNativeUse()
            }
        }
    }

    private suspend fun phonemize(text: String) = withContext(Dispatchers.Default) {
        val bridge = engineManager.runtimeBridge()
        bridge.initialize()

        val expandedText = ArabicNumberExpander.expand(text)
        val phrases = ArabicPhonemizer(CattArabicDiacritizer(bridge)).phonemize(expandedText)
        if (phrases.isEmpty()) throw IllegalArgumentException("لا يوجد نص عربي صالح للنطق")
        if (phrases.any { it.ids.size > MAX_PHONEMES }) {
            throw IllegalArgumentException("النص أطول من الحد المسموح للنطق في مقطع واحد")
        }
        val voice = if (appPreferences.getNewsSpeechVoice() == "nm2") 3 else 2
        phrases to voice
    }

    private fun synthesizePhrase(phrase: ArabicPhonemized, voice: Int): FloatArray {
        val bridge = engineManager.runtimeBridge()
        val samples = bridge.runTinyVoca(phrase.ids, phrase.stress, voice)
        val peak = samples.maxOfOrNull { abs(it) } ?: 0f
        val gain = if (peak > 0.0001f) min(TARGET_PEAK / peak, MAX_GAIN) else 1f
        return FloatArray(samples.size) { index ->
            (samples[index] * gain).coerceIn(-1f, 1f)
        }
    }

    private suspend fun synthesizeWithTinyVoca(text: String): FloatArray {
        val (phrases, voice) = phonemize(text)
        val output = ArrayList<Float>()
        val silenceSamples = (SAMPLE_RATE * 0.16f).toInt()
        phrases.forEachIndexed { index, phrase ->
            val samples = withContext(Dispatchers.Default) { synthesizePhrase(phrase, voice) }
            samples.forEach { output += it }
            if (index < phrases.lastIndex) repeat(silenceSamples) { output += 0f }
        }
        return output.toFloatArray()
    }

    private suspend fun playGeneratedAudio(samples: FloatArray, requestId: Int, finish: Boolean) {
        if (samples.isEmpty()) {
            if (finish) finishGeneratedSpeech(requestId)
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
            if (finish && requestId == utteranceSequence) finishGeneratedSpeech(requestId)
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
        if (initFailed || (ready && !arabicAvailable)) {
            notifyUnavailable()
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
        startedUtteranceId = null
        runCatching {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        }
        // Watchdog: some TV TTS engines accept speak() but never start.
        mainHandler.postDelayed({
            if (activeUtteranceId == utteranceId && startedUtteranceId != utteranceId) {
                activeUtteranceId = null
                notifyUnavailable()
                val callback = completion
                completion = null
                callback?.invoke()
            }
        }, 8_000)
        val result = runCatching {
            engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (result == TextToSpeech.ERROR) {
            notifyUnavailable()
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
        private const val PREFETCH_PREPARE_BUDGET_MS = 7_000L
        private const val SPEAK_PREPARE_BUDGET_MS = 2_500L
        private const val PREFETCH_WAIT_MS = 2_000L
    }
}
