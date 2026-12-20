package com.zhenzhi.quakesense.feature.eew

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.zhenzhi.quakesense.core.common.AppLog
import java.util.Locale

/**
 * 中文语音播报执行器（v0.2.2）。
 *
 * 用系统 [TextToSpeech] 现场合成中文语音——静态音频播报不了动态数据。
 * 设计要点：
 *  - 走 alarm 流：静音键拨到振动也照样出声，符合预警场景。
 *  - 异步初始化：TextToSpeech 构造后要等 onInit 回调，期间来的播报先进 [pendingText]，
 *    初始化成功后立即补播，绝不丢第一次预警。
 *  - 中文能力检测：设备无中文语音包时标记 [chineseAvailable]=false，静默降级为仅警报音，
 *    不影响全屏弹窗主流程。
 *  - 全部 runCatching：TTS 引擎崩溃、被系统回收等任何异常都不向上抛。
 */
object VoiceAnnouncer {

    private const val UTTERANCE_ID = "quake-eew-voice"

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var initialized = false

    @Volatile
    private var chineseAvailable = false

    /** 初始化完成前收到的待播文本 */
    private var pendingText: String? = null

    /**
     * 播报一段中文。可在任意线程调用。
     */
    fun speak(context: Context, text: String) {
        if (text.isBlank()) return
        runCatching {
            val engine = ensureEngine(context)
            if (engine == null) {
                // 引擎不可用，暂存等待初始化（若初始化也失败会在 onInit 里清空）
                synchronized(this) { pendingText = text }
                return
            }
            if (!initialized || !chineseAvailable) {
                synchronized(this) { pendingText = text }
                return
            }
            doSpeak(engine, text)
        }.onFailure { AppLog.w("中文语音播报失败：${it.message}") }
    }

    /** 释放资源。App 退出或服务销毁时调用；这里不主动调，避免播报中途被截断 */
    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        initialized = false
        chineseAvailable = false
        synchronized(this) { pendingText = null }
    }

    // ------------------------------------------------------------------

    /** 懒创建单例 TextToSpeech */
    private fun ensureEngine(context: Context): TextToSpeech? {
        tts?.let { return it }
        synchronized(this) {
            tts?.let { return it }
            val engine = runCatching {
                TextToSpeech(context.applicationContext) { status ->
                    onInit(status, context)
                }
            }.getOrNull()
            tts = engine
            return engine
        }
    }

    /** TextToSpeech 初始化回调 */
    private fun onInit(status: Int, context: Context) {
        if (status != TextToSpeech.SUCCESS) {
            AppLog.w("中文语音引擎初始化失败：status=$status")
            initialized = true
            synchronized(this) { pendingText = null }
            return
        }
        val engine = tts
        if (engine == null) {
            initialized = true
            return
        }
        // 中文可用性检测：SIMPLIFIED_CHINESE 在多数 ROM 自带；不支持则静默降级
        val avail = runCatching {
            engine.isLanguageAvailable(Locale.SIMPLIFIED_CHINESE)
        }.getOrElse { TextToSpeech.LANG_NOT_SUPPORTED }
        chineseAvailable = avail >= TextToSpeech.LANG_AVAILABLE

        if (chineseAvailable) {
            runCatching { engine.setLanguage(Locale.SIMPLIFIED_CHINESE) }
            // alarm 流：静音键/媒体音量下调也响
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                runCatching { engine.setAudioAttributes(attrs) }
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = Unit
                override fun onError(utteranceId: String?) {
                    AppLog.w("中文语音播报 onError")
                }
            })
        } else {
            AppLog.w("设备无中文语音包，语音播报降级为仅警报音")
        }

        initialized = true
        // 补播初始化期间暂存的文本
        val pending = synchronized(this) {
            val p = pendingText
            pendingText = null
            p
        }
        if (chineseAvailable && pending != null) {
            doSpeak(engine, pending)
        }
    }

    private fun doSpeak(engine: TextToSpeech, text: String) {
        val params = android.os.Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, android.media.AudioManager.STREAM_ALARM)
        }
        runCatching {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, UTTERANCE_ID)
        }.onFailure { AppLog.w("TTS speak 调用失败：${it.message}") }
    }
}
