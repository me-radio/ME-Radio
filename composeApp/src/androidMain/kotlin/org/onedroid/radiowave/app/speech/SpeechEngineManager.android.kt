package org.onedroid.radiowave.app.speech

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream
actual class SpeechEngineManager actual constructor(context: Any) {
    private val appContext = (context as Context).applicationContext
    private val engineDirectory = File(appContext.filesDir, "speech-engine")
    private val downloadFile = File(appContext.cacheDir, "me-radio-speech-engine.zip")
    private val stagingDirectory = File(appContext.filesDir, "speech-engine-installing")
    private var sharedRuntimeBridge: OrtRuntimeBridge? = null

    // Native-crash guard. A breadcrumb is committed synchronously before
    // any DexClassLoader/native ONNX work (install test synthesis, model
    // load, bulletin synthesis) and removed when that work finishes. If
    // the process dies in native code (SIGSEGV/SIGILL/OOM on weak TV
    // hardware), the breadcrumb survives; the next launch detects it in
    // init, disables the optional engine, and speech falls back to the
    // system TTS instead of crashing again.
    private val guardPrefs =
        appContext.getSharedPreferences("speech-engine-guard", Context.MODE_PRIVATE)
    private var nativeUseDepth = 0

    init {
        if (guardPrefs.getBoolean(KEY_NATIVE_BREADCRUMB, false)) {
            guardPrefs.edit()
                .putBoolean(KEY_DISABLED_AFTER_CRASH, true)
                .putBoolean(KEY_CRASH_NOTICE_PENDING, true)
                .remove(KEY_NATIVE_BREADCRUMB)
                .remove(KEY_NATIVE_STAGE)
                .commit()
        }
    }

    actual fun isEnabled(): Boolean =
        isInstalled() && !guardPrefs.getBoolean(KEY_DISABLED_AFTER_CRASH, false)

    actual fun disabledAfterCrashMessage(): String? =
        if (guardPrefs.getBoolean(KEY_DISABLED_AFTER_CRASH, false)) CRASH_DISABLED_MESSAGE else null

    actual fun consumeCrashNotice(): String? {
        if (!guardPrefs.getBoolean(KEY_CRASH_NOTICE_PENDING, false)) return null
        guardPrefs.edit().remove(KEY_CRASH_NOTICE_PENDING).commit()
        return CRASH_DISABLED_MESSAGE
    }

    actual fun preflightWarning(): String? {
        val uiMode = appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTv = uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            appContext.packageManager.hasSystemFeature("android.software.leanback")
        val activityManager =
            appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val totalMem = ActivityManager.MemoryInfo().also { info ->
            activityManager?.getMemoryInfo(info)
        }.totalMem
        val lowMemory = activityManager?.isLowRamDevice == true ||
            (totalMem in 1 until LOW_MEMORY_TOTAL_BYTES)
        return if (isTv || lowMemory) {
            "تنبيه: محرك الصوت الإضافي ثقيل وقد لا يعمل على أجهزة التلفزيون " +
                "أو الأجهزة ضعيفة الذاكرة. إذا توقف التطبيق أثناء تثبيته أو " +
                "استخدامه، سيتم تعطيله تلقائيًا والرجوع لصوت النظام."
        } else {
            null
        }
    }

    /**
     * Marks the start of native engine work. Returns false when the
     * engine is crash-disabled and the caller must use system TTS.
     * [allowDisabled] is only for the explicit install/retry validation.
     */
    @Synchronized
    internal fun beginNativeUse(stage: String, allowDisabled: Boolean = false): Boolean {
        if (!allowDisabled && guardPrefs.getBoolean(KEY_DISABLED_AFTER_CRASH, false)) {
            return false
        }
        nativeUseDepth += 1
        // commit(), not apply(): the breadcrumb must be on disk before
        // native code runs, or a native crash would lose it.
        guardPrefs.edit()
            .putBoolean(KEY_NATIVE_BREADCRUMB, true)
            .putString(KEY_NATIVE_STAGE, stage)
            .commit()
        return true
    }

    @Synchronized
    internal fun endNativeUse() {
        nativeUseDepth = (nativeUseDepth - 1).coerceAtLeast(0)
        if (nativeUseDepth == 0) {
            guardPrefs.edit()
                .remove(KEY_NATIVE_BREADCRUMB)
                .remove(KEY_NATIVE_STAGE)
                .commit()
        }
    }

    /** Disables the engine after a caught native failure (no process death). */
    @Synchronized
    internal fun disableAfterFailure() {
        nativeUseDepth = 0
        guardPrefs.edit()
            .putBoolean(KEY_DISABLED_AFTER_CRASH, true)
            .putBoolean(KEY_CRASH_NOTICE_PENDING, true)
            .remove(KEY_NATIVE_BREADCRUMB)
            .remove(KEY_NATIVE_STAGE)
            .commit()
        // Do not call into native code to close sessions after a native
        // failure; just drop the bridge so it is never used again.
        sharedRuntimeBridge = null
    }

    @Synchronized
    private fun clearCrashDisabled() {
        guardPrefs.edit()
            .remove(KEY_DISABLED_AFTER_CRASH)
            .remove(KEY_CRASH_NOTICE_PENDING)
            .commit()
    }

    actual fun isInstalled(): Boolean {
        val runtime = runtimeDirectory() ?: return false
        return File(engineDirectory, "ort/onnxruntime.jar").isFile &&
            File(engineDirectory, "models/catt/encoder.onnx").isFile &&
            File(engineDirectory, "models/catt/decoder.onnx").isFile &&
            File(engineDirectory, "models/tiny-voca/model.onnx").isFile &&
            File(runtime, "libonnxruntime.so").isFile &&
            File(runtime, "libonnxruntime4j_jni.so").isFile &&
            File(engineDirectory, "MANIFEST-SHA256.txt").isFile
    }

    actual fun engineRootPath(): String = engineDirectory.absolutePath

    actual fun runtimePath(): String? = runtimeDirectory()?.absolutePath

    @Synchronized
    internal fun runtimeBridge(): OrtRuntimeBridge {
        return sharedRuntimeBridge ?: OrtRuntimeBridge(appContext, this).also {
            sharedRuntimeBridge = it
        }
    }

    @Synchronized
    internal fun releaseRuntimeSessions() {
        sharedRuntimeBridge?.close()
    }

    private fun runtimeDirectory(): File? {
        val abi = Build.SUPPORTED_ABIS.firstOrNull { supported ->
            File(engineDirectory, "runtime/$supported/libonnxruntime.so").isFile &&
                File(engineDirectory, "runtime/$supported/libonnxruntime4j_jni.so").isFile
        } ?: return null
        return File(engineDirectory, "runtime/$abi")
    }

    actual suspend fun install(onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        if (isEnabled()) {
            onProgress(1f)
            return@withContext
        }
        // Installed but crash-disabled: an explicit install tap is a
        // manual retry. It re-downloads and re-validates under the
        // breadcrumb; the disabled flag clears only after the test
        // synthesis succeeds.

        downloadFile.parentFile?.mkdirs()
        stagingDirectory.deleteRecursively()
        stagingDirectory.mkdirs()
        downloadFile.delete()

        try {
            downloadPackage(onProgress)
            extractPackage()
            verifyPackage()
            verifyRequiredFiles()
            engineDirectory.deleteRecursively()
            if (!stagingDirectory.renameTo(engineDirectory)) {
                throw IllegalStateException("تعذر تثبيت ملفات محرك الصوت")
            }
            validateInstalledEngine()
            clearCrashDisabled()
            onProgress(1f)
        } catch (error: Throwable) {
            stagingDirectory.deleteRecursively()
            engineDirectory.deleteRecursively()
            releaseRuntimeSessions()
            throw error
        } finally {
            downloadFile.delete()
        }
    }

    private suspend fun downloadPackage(onProgress: (Float) -> Unit) {
        val abi = Build.SUPPORTED_ABIS.firstOrNull { it in ENGINE_PACKAGE_SHA256.keys }
            ?: throw IllegalStateException("محرك الصوت لا يدعم معالج هذا الجهاز")
        val packageUrl = "$ENGINE_PACKAGE_BASE$abi.zip"
        val connection = (URL(packageUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 120_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "ME-Radio-Android")
        }

        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("تعذر تنزيل محرك الصوت (${connection.responseCode})")
            }
            val total = connection.contentLengthLong
            var downloaded = 0L
            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(downloadFile).use { fileOutput ->
                    BufferedOutputStream(fileOutput).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            if (total > 0L) {
                                onProgress((downloaded.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 0.99f))
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (downloadFile.length() < MINIMUM_PACKAGE_BYTES) {
                throw IllegalStateException("ملف محرك الصوت الذي تم تنزيله غير مكتمل")
            }
            val actualArchiveHash = sha256(downloadFile)
            val expectedArchiveHash = ENGINE_PACKAGE_SHA256.getValue(abi)
            if (!actualArchiveHash.equals(expectedArchiveHash, ignoreCase = true)) {
                throw IllegalStateException("فشل التحقق من ملف تنزيل محرك الصوت")
            }
            onProgress(0.99f)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun validateInstalledEngine() = withContext(Dispatchers.Default) {
        // Breadcrumb covers the install-time test synthesis too: this is
        // where the Xiaomi Box died during engine installation.
        beginNativeUse("install-test-synthesis", allowDisabled = true)
        val bridge = runtimeBridge()
        try {
            bridge.initialize()
            val phrase = ArabicPhonemizer(CattArabicDiacritizer(bridge))
                .phonemize("هذا اختبار لمحرك النطق العربي")
                .firstOrNull()
                ?: throw IllegalStateException("تعذر تجهيز اختبار النطق")
            val audio = bridge.runTinyVoca(phrase.ids, phrase.stress, 2)
            if (audio.size < 2_400 || audio.any { !it.isFinite() } ||
                audio.none { kotlin.math.abs(it) > 0.0001f }
            ) {
                throw IllegalStateException("لم ينتج محرك الصوت عينة صوتية سليمة")
            }
            bridge.close()
        } catch (error: Throwable) {
            disableAfterFailure()
            throw error
        } finally {
            endNativeUse()
        }
    }

    private fun extractPackage() {
        val root = stagingDirectory.canonicalFile
        var expandedBytes = 0L
        ZipInputStream(BufferedInputStream(FileInputStream(downloadFile))).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val target = File(root, entry.name).canonicalFile
                if (target != root && !target.path.startsWith(root.path + File.separator)) {
                    throw SecurityException("مسار غير صالح داخل حزمة محرك الصوت")
                }
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            expandedBytes += count
                            if (expandedBytes > MAXIMUM_EXPANDED_BYTES) {
                                throw IllegalStateException("حزمة محرك الصوت أكبر من الحجم المتوقع")
                            }
                            output.write(buffer, 0, count)
                        }
                        output.flush()
                    }
                }
                zip.closeEntry()
            }
        }
    }

    private fun verifyPackage() {
        val manifest = File(stagingDirectory, "MANIFEST-SHA256.txt")
        if (!manifest.isFile) throw IllegalStateException("ملف التحقق من محرك الصوت غير موجود")

        manifest.readLines().forEach { line ->
            val match = HASH_LINE.matchEntire(line) ?: return@forEach
            val expectedHash = match.groupValues[1].lowercase()
            val relativePath = match.groupValues[2]
            val file = File(stagingDirectory, relativePath).canonicalFile
            if (!file.path.startsWith(stagingDirectory.canonicalPath + File.separator) || !file.isFile) {
                throw SecurityException("ملف غير صالح داخل حزمة محرك الصوت")
            }
            val actualHash = sha256(file)
            if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                throw IllegalStateException("فشل التحقق من أحد ملفات محرك الصوت")
            }
        }
    }

    private fun verifyRequiredFiles() {
        val abi = Build.SUPPORTED_ABIS.firstOrNull { supported ->
            File(stagingDirectory, "runtime/$supported/libonnxruntime.so").isFile &&
                File(stagingDirectory, "runtime/$supported/libonnxruntime4j_jni.so").isFile
        } ?: throw IllegalStateException("محرك الصوت لا يدعم معالج هذا الجهاز")

        val required = listOf(
            "ort/onnxruntime.jar",
            "models/catt/encoder.onnx",
            "models/catt/decoder.onnx",
            "models/tiny-voca/model.onnx",
            "runtime/$abi/libonnxruntime.so",
            "runtime/$abi/libonnxruntime4j_jni.so"
        )
        required.forEach { path ->
            if (!File(stagingDirectory, path).isFile) {
                throw IllegalStateException("ملف أساسي مفقود من محرك الصوت")
            }
        }

        // Android 14+ requires dynamically loaded code to be read-only.
        val executableFiles = listOf(
            File(stagingDirectory, "ort/onnxruntime.jar"),
            File(stagingDirectory, "runtime/$abi/libonnxruntime.so"),
            File(stagingDirectory, "runtime/$abi/libonnxruntime4j_jni.so")
        )
        executableFiles.forEach { file ->
            if (!file.setReadOnly()) {
                throw IllegalStateException("تعذر تأمين ملفات تشغيل محرك الصوت")
            }
        }
    }

    actual fun delete() {
        synchronized(this) {
            nativeUseDepth = 0
            guardPrefs.edit()
                .remove(KEY_DISABLED_AFTER_CRASH)
                .remove(KEY_CRASH_NOTICE_PENDING)
                .remove(KEY_NATIVE_BREADCRUMB)
                .remove(KEY_NATIVE_STAGE)
                .commit()
        }
        releaseRuntimeSessions()
        engineDirectory.deleteRecursively()
        stagingDirectory.deleteRecursively()
        downloadFile.delete()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val ENGINE_PACKAGE_BASE =
            "https://github.com/me-radio/ME-Radio/releases/download/speech-engine-v2.1.0/ME-Radio-Arabic-Speech-Engine-v2.1.0-"
        private val ENGINE_PACKAGE_SHA256 = mapOf(
            "arm64-v8a" to "8eda67e030fe6c773d42eabfea3e08805f7f96d162da7df67759c6ae05241792",
            "armeabi-v7a" to "76ae473dcc8cf1926bd376f8947ed4c83e86dc649dd6664399de9ba279e718c0",
            "x86" to "f25cfa2df87beaa090e9ea0d94eafea1fd84995b1a978133e06a88e048ab33e5",
            "x86_64" to "51853a89063b490668cc27203bd783c3645904e6c91842897430ff06a51e5f44"
        )
        private const val MINIMUM_PACKAGE_BYTES = 90_000_000L
        private const val MAXIMUM_EXPANDED_BYTES = 450_000_000L
        private val HASH_LINE = Regex("^([0-9a-fA-F]{64})\\s+(.+)$")
        private const val KEY_NATIVE_BREADCRUMB = "native_breadcrumb"
        private const val KEY_NATIVE_STAGE = "native_stage"
        private const val KEY_DISABLED_AFTER_CRASH = "disabled_after_crash"
        private const val KEY_CRASH_NOTICE_PENDING = "crash_notice_pending"
        private const val LOW_MEMORY_TOTAL_BYTES = 2_684_354_560L // 2.5 GiB
        private const val CRASH_DISABLED_MESSAGE =
            "توقف التطبيق أثناء استخدام محرك الصوت الإضافي، فتم تعطيله " +
                "على هذا الجهاز والرجوع لصوت النظام لقراءة الأخبار. " +
                "يمكنك إعادة محاولة تثبيته من إعدادات محرك النطق."
    }
}
