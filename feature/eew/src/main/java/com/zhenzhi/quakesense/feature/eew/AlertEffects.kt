package com.zhenzhi.quakesense.feature.eew

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.zhenzhi.quakesense.core.common.AlertSoundType
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.database.UserSettings
import com.zhenzhi.quakesense.core.network.model.EewAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 预警音效 + 震动的实际执行器（v0.2.1）。
 *
 * 设计要点：
 *  - 决策与执行分离：怎么响/怎么震由 [AlertEffectPlan] 这个纯函数决定，这里只管调用系统 API。
 *  - 全部 runCatching： notification 权限被拒、无振动器、音频焦点被抢等任何失败
 *    都不能影响「全屏弹窗」这条主流程 —— 弹窗是 EewAlertOverlay 独立显示的。
 *  - 去重：同一 eventId+serial 在 [DEDUPE_WINDOW_MS] 内只播一次，避免
 *    EewService 的聚合通道和模拟按钮同时触发导致重复响。
 *  - 播放放到 IO 线程：ToneGenerator 的 sleep 与 Ringtone 起播都是阻塞的，不能卡主线程。
 */
object AlertEffects {

    private const val DEDUPE_WINDOW_MS = 5_000L

    /** 去重表：key = eventId:serial，value = 上次播放时间戳 */
    private val lastPlayed = HashMap<String, Long>()
    private val playScope = CoroutineScope(Dispatchers.IO)

    /** 当前正在播放的真实音频播放器，新预警到来时先停旧的再播新的 */
    @Volatile
    private var activePlayer: MediaPlayer? = null

    /**
     * 播放一次预警效果。
     *
     * @param force 模拟按钮传 true 跳过去重（用户主动点，每次都想听到）
     */
    fun play(context: Context, alert: EewAlert, settings: UserSettings, force: Boolean = false) {
        val key = "${alert.eventId}:${alert.serial}"
        val now = System.currentTimeMillis()
        if (!force) {
            synchronized(lastPlayed) {
                val last = lastPlayed[key]
                if (last != null && now - last < DEDUPE_WINDOW_MS) {
                    AppLog.d("AlertEffects 去重：${key} 已在 ${now - last}ms 前播放")
                    return
                }
                lastPlayed[key] = now
                // 顺手清理过期条目，避免常驻内存无限增长
                lastPlayed.entries.removeAll { now - it.value > DEDUPE_WINDOW_MS * 12 }
            }
        }

        val plan = AlertEffectPlan.from(settings)
        if (!plan.playSound && !plan.vibrate && !plan.voice) return

        val appContext = context.applicationContext
        // v0.2.2：紧急预警先亮屏 + 把闹钟音量拉到最大（无障碍服务同时兜底执行一次）
        EmergencyEffects.boost(appContext, alert, settings)
        playScope.launch {
            if (plan.playSound) playSound(appContext, plan)
            if (plan.vibrate) vibrate(appContext, plan.vibrationPattern)
        }
        // v0.2.2：语音播报放在警报音之后，先停掉正在播放的音频避免盖住人声。
        // 单独起一个协程，不阻塞音效/震动的触发时机。
        if (plan.voice) {
            playScope.launch {
                Thread.sleep(VOICE_DELAY_MS)
                stopActiveAudio()
                val script = VoiceScript.build(alert, settings.watchAreas)
                VoiceAnnouncer.speak(appContext, script)
            }
        }
    }

    /** 停掉正在播放的警报音，给语音让路 */
    private fun stopActiveAudio() {
        runCatching {
            activePlayer?.let { player ->
                if (player.isPlaying) player.stop()
                player.release()
            }
            activePlayer = null
        }.onFailure { AppLog.w("停止警报音失败：${it.message}") }
    }

    // ------------------------------------------------------------------

    private fun playSound(context: Context, plan: AlertEffectPlan) {
        when (plan.soundType) {
            AlertSoundType.JAPAN_EEW -> playRawRes(context, R.raw.eew_japan)
            AlertSoundType.SIREN -> playRawRes(context, R.raw.eew_siren)
            AlertSoundType.BEEP -> playBeep(plan.beepSequence)
            AlertSoundType.SYSTEM_ALARM -> playSystemAlarm(context)
            AlertSoundType.NONE -> Unit
        }
    }

    /**
     * 播放随包内置的真实预警音频（v0.2.1）。
     *
     * 用 MediaPlayer 走 alarm 流：即使用户把媒体音量调低或静音键拨到振动，
     * 闹钟流仍会出声，符合预警场景。播放结束/出错都 release，避免长期持有。
     * 若上次播放尚未结束又来新预警，先停掉旧的再播新的。
     */
    private fun playRawRes(context: Context, resId: Int) {
        runCatching {
            activePlayer?.let { old ->
                runCatching { if (old.isPlaying) old.stop() }
                runCatching { old.release() }
            }
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val player = MediaPlayer()
            player.setAudioAttributes(attrs)
            player.setDataSource(context, android.net.Uri.parse("android.resource://${context.packageName}/$resId"))
            player.setOnCompletionListener { mp ->
                runCatching { mp.release() }
                if (activePlayer === mp) activePlayer = null
            }
            player.setOnErrorListener { mp, _, _ ->
                runCatching { mp.release() }
                if (activePlayer === mp) activePlayer = null
                true
            }
            player.prepare()
            player.start()
            activePlayer = player
        }.onFailure { AppLog.w("真实预警音频播放失败：${it.message}") }
    }

    /** 内置蜂鸣：用 alarm 流，即使用户静音键拨到振动也照样出声（alarm 流自带高优先级，无需抢音频焦点） */
    private fun playBeep(sequence: List<Pair<Long, Long>>) {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            try {
                sequence.forEach { (onMs, offMs) ->
                    tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, onMs.toInt())
                    Thread.sleep(onMs)
                    if (offMs > 0) Thread.sleep(offMs)
                }
            } finally {
                tone.release()
            }
        }.onFailure { AppLog.w("预警蜂鸣播放失败：${it.message}") }
    }

    /** 系统默认闹钟铃声：更响亮，但受用户媒体/闹钟音量影响 */
    private fun playSystemAlarm(context: Context) {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ringtone = RingtoneManager.getRingtone(context, uri) ?: return@runCatching
            ringtone.play()
            // Ringtone 自行播放完整铃声，无需手动 sleep；给它一个宽松上限后停止
            playScope.launch {
                Thread.sleep(MAX_ALARM_MS)
                runCatching { if (ringtone.isPlaying) ringtone.stop() }
            }
        }.onFailure { AppLog.w("系统警报音播放失败：${it.message}") }
    }

    private fun vibrate(context: Context, pattern: LongArray) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, -1)
                }
            }
        }.onFailure { AppLog.w("预警震动失败：${it.message}") }
    }

    /** 警报音起播后多久停下来让位给语音播报（避免人声被警报盖住） */
    private const val VOICE_DELAY_MS = 2_500L

    private const val MAX_ALARM_MS = 4_000L
}
