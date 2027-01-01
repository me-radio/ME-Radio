package org.onedroid.radiowave.app.speech

import android.content.Context
import dalvik.system.DexClassLoader
import java.io.File
import java.lang.reflect.InvocationTargetException

internal class OrtRuntimeBridge(
    context: Context,
    private val engineManager: SpeechEngineManager
) {
    private val appContext = context.applicationContext
    private var classLoader: DexClassLoader? = null
    private var bridgeClass: Class<*>? = null
    private var initialized = false

    @Synchronized
    fun initialize() {
        if (initialized) return
        try {
            initializeNative()
        } catch (error: Throwable) {
            // UnsatisfiedLinkError / OOM / native init failures must not
            // escape as-is; callers disable the engine and fall back to
            // system TTS. (A hard native crash cannot be caught here --
            // the breadcrumb guard in SpeechEngineManager covers that.)
            initialized = false
            throw IllegalStateException(
                "تعذر تحميل محرك الصوت على هذا الجهاز",
                unwrap(error)
            )
        }
    }

    private fun initializeNative() {

        val root = File(engineManager.engineRootPath())
        val runtimePath = engineManager.runtimePath()
            ?: throw IllegalStateException("محرك الصوت لا يدعم معالج هذا الجهاز")
        val runtimeJar = File(root, "ort/onnxruntime.jar")
        if (!runtimeJar.isFile) throw IllegalStateException("ملفات تشغيل محرك الصوت غير مكتملة")
        listOf(
            runtimeJar,
            File(runtimePath, "libonnxruntime.so"),
            File(runtimePath, "libonnxruntime4j_jni.so")
        ).forEach { file ->
            if (file.canWrite() && !file.setReadOnly()) {
                throw IllegalStateException("تعذر تأمين ملفات تشغيل محرك الصوت")
            }
        }

        val optimizedDirectory = File(appContext.codeCacheDir, "me-radio-ort").apply {
            if (!exists()) mkdirs()
        }
        val loader = classLoader ?: DexClassLoader(
            runtimeJar.absolutePath,
            optimizedDirectory.absolutePath,
            runtimePath,
            appContext.classLoader
        ).also { classLoader = it }
        val bridge = bridgeClass ?: loader.loadClass("org.onedroid.radiowave.speechengine.OrtBridge").also { bridgeClass = it }
        bridge.getMethod(
            "initialize",
            String::class.java,
            String::class.java,
            String::class.java
        ).invoke(
            null,
            File(root, "models/catt/encoder.onnx").absolutePath,
            File(root, "models/catt/decoder.onnx").absolutePath,
            File(root, "models/tiny-voca/model.onnx").absolutePath
        )

        initialized = true
    }

    @Synchronized
    fun runCattEncoder(source: LongArray): Array<Array<FloatArray>> {
        val bridge = requireBridge()
        return try {
            bridge.getMethod("runCattEncoder", LongArray::class.java)
                .invoke(null, source as Any) as Array<Array<FloatArray>>
        } catch (error: Throwable) {
            throw IllegalStateException("تعذر تشغيل محرك الصوت على هذا الجهاز", unwrap(error))
        }
    }

    @Synchronized
    fun runCattDecoder(
        target: LongArray,
        encodedSource: Array<Array<FloatArray>>,
        sourceLength: Int
    ): Array<Array<FloatArray>> {
        val bridge = requireBridge()
        return try {
            bridge.getMethod(
                "runCattDecoder",
                LongArray::class.java,
                Array<Array<FloatArray>>::class.java,
                Int::class.javaPrimitiveType!!
            ).invoke(null, target as Any, encodedSource, sourceLength) as Array<Array<FloatArray>>
        } catch (error: Throwable) {
            throw IllegalStateException("تعذر تشغيل محرك الصوت على هذا الجهاز", unwrap(error))
        }
    }

    @Synchronized
    fun runTinyVoca(tokens: LongArray, stress: LongArray, voice: Int): FloatArray {
        val bridge = requireBridge()
        return try {
            bridge.getMethod(
                "runTinyVoca",
                LongArray::class.java,
                LongArray::class.java,
                Int::class.javaPrimitiveType
            ).invoke(null, tokens as Any, stress as Any, voice) as FloatArray
        } catch (error: Throwable) {
            throw IllegalStateException("تعذر تشغيل محرك الصوت على هذا الجهاز", unwrap(error))
        }
    }

    @Synchronized
    fun close() {
        val bridge = bridgeClass ?: return
        try {
            bridge.getMethod("closeSessions").invoke(null)
        } catch (error: Throwable) {
            // Closing must never crash the app.
        }
        initialized = false
    }

    private fun unwrap(error: Throwable): Throwable =
        (error as? InvocationTargetException)?.targetException ?: error

    private fun requireBridge(): Class<*> {
        return bridgeClass ?: throw IllegalStateException("محرك الصوت لم يتم تحميله")
    }
}
