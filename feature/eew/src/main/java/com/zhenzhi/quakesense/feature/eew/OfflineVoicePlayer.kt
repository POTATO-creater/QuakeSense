package com.zhenzhi.quakesense.feature.eew

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.zhenzhi.quakesense.core.common.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 离线中文语音播报（v0.2.3）：把 [VoiceScript.buildSegments] 生成的片段 key
 * 顺序拼接播放，完全依赖随包内置的中文音频，**不需要系统 TTS 语音包、不需要联网**。
 *
 * 设计要点：
 *  - 每个片段一个 MediaPlayer，顺序播放，走 alarm 流（静音键下也响）。
 *  - 播放放在 IO 线程，用 CountDownLatch 等待每个片段自然播完再播下一个，
 *    避免整句被截断；单个片段最多等 [SEGMENT_TIMEOUT_MS] 防止卡死。
 *  - fail-fast：任一片段缺失/解码失败跳过它继续播后面的，绝不因一段音频让整句播报崩掉。
 *  - 「同一次播报」用 generation 标记，新的播报会取消旧的，避免两条预警的语音叠加。
 */
object OfflineVoicePlayer {

    private const val SEGMENT_TIMEOUT_MS = 6_000L

    private val playScope = CoroutineScope(Dispatchers.IO)

    /** 递增令牌：新播报使旧播报的循环自行退出 */
    @Volatile
    private var generation = 0

    /** 当前正在播放的 MediaPlayer，用于被新播报/停止时中断 */
    @Volatile
    private var currentPlayer: MediaPlayer? = null

    /**
     * 播放一串片段 key。可在任意线程调用，立即返回，实际播放在 IO 协程。
     * @param keys [VoiceScript.buildSegments] 的输出
     */
    fun play(context: Context, keys: List<String>) {
        if (keys.isEmpty()) return
        val appContext = context.applicationContext
        val myGeneration = ++generation
        playScope.launch {
            stopCurrentPlayer()
            for (key in keys) {
                if (myGeneration != generation) break // 被新播报取消
                val resId = appContext.resources.getIdentifier("v_$key", "raw", appContext.packageName)
                if (resId == 0) {
                    AppLog.w("语音片段缺失：v_$key")
                    continue
                }
                playOne(appContext, resId, myGeneration)
            }
        }
    }

    /** 停止当前播报（新预警让位、服务销毁时调用） */
    fun stop() {
        generation++
        stopCurrentPlayer()
    }

    // ------------------------------------------------------------------

    private fun stopCurrentPlayer() {
        runCatching {
            currentPlayer?.let { player ->
                if (player.isPlaying) player.stop()
                player.release()
            }
            currentPlayer = null
        }.onFailure { AppLog.w("停止语音片段失败：${it.message}") }
    }

    /** 播放单个片段，阻塞当前 IO 线程直到播完/超时/出错 */
    private fun playOne(context: Context, resId: Int, myGeneration: Int) {
        val latch = CountDownLatch(1)
        var player: MediaPlayer? = null
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, Uri.parse("android.resource://${context.packageName}/$resId"))
                setOnCompletionListener { latch.countDown() }
                setOnErrorListener { _, _, _ ->
                    AppLog.w("语音片段解码失败：v_$resId")
                    latch.countDown()
                    true
                }
            }
            player = mp
            currentPlayer = mp
            mp.prepare()
            if (myGeneration != generation) {
                // 等待期间已被新播报取消
                latch.countDown()
                return
            }
            mp.start()
            // 等自然播完；超时或被取消也要收尾，避免线程永久挂起
            latch.await(SEGMENT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }.onFailure { AppLog.w("语音片段播放失败：${it.message}") }

        runCatching {
            player?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
            if (currentPlayer === player) currentPlayer = null
        }
    }
}
