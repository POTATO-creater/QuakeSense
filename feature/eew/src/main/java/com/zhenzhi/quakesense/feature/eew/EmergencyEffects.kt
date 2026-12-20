package com.zhenzhi.quakesense.feature.eew

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import com.zhenzhi.quakesense.core.common.AppLog
import com.zhenzhi.quakesense.core.database.UserSettings
import com.zhenzhi.quakesense.core.network.model.EewAlert

/**
 * 紧急预警增强（v0.2.2）：亮屏 + 把闹钟音量临时拉到最大。
 *
 * 设计要点：
 *  - 只对 **紧急预警**（[EewAlert.isWarning]）生效，训练报/取消报/普通速报不打扰。
 *  - 用 [PowerManager.WakeLock] 的 ACQUIRE_CAUSES_WAKEUP 点亮屏幕，30 秒后系统自动释放；
 *    持锁期间屏幕常亮，确保用户一定看得到弹窗。
 *  - 音量改的是 STREAM_ALARM（应用所有警报音/TTS 都走这条流），先记住原值，
 *    60 秒后恢复，避免永久改动用户系统设置。
 *  - 全部 runCatching：权限被拒、无电源服务、音量被策略锁定等任何失败都吞掉，
 *    绝不影响「全屏弹窗 + 音效 + 震动」主流程。
 *  - 无障碍服务收到广播时会再执行一次 [boostDirect]，作为进程被杀时的兜底。
 */
object EmergencyEffects {

    private const val WAKE_TAG = "QuakeSense:EewEmergency"
    /** 紧急亮屏保持时长：30 秒足够用户看到并处置弹窗 */
    private const val WAKE_MS = 30_000L
    /** 音量放大后多久恢复，留足警报音 + TTS 播报的时间 */
    private const val RESTORE_MS = 60_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var restoreRunnable: Runnable? = null
    /** 首次放大前记住的闹钟音量；null 表示当前没有待恢复的放大 */
    private var savedAlarmVolume: Int? = null

    /**
     * 按预警与设置决定是否执行增强。由 [AlertEffects.play] 调用。
     */
    fun boost(context: Context, alert: EewAlert, settings: UserSettings) {
        if (!settings.emergencyScreenWakeEnabled) return
        if (!alert.isWarning) return
        apply(context.applicationContext, notifyService = true)
    }

    /**
     * 无障碍服务的兜底通道：不检查 isWarning，只按开关执行。
     * 广播只在紧急预警时发出，所以这里无需重复判断预警类型。
     */
    fun boostDirect(context: Context, settings: UserSettings) {
        if (!settings.emergencyScreenWakeEnabled) return
        // 兜底通道不再发广播，避免「服务收到广播→再发广播」的无限循环
        apply(context.applicationContext, notifyService = false)
    }

    // ------------------------------------------------------------------

    private fun apply(appContext: Context, notifyService: Boolean) {
        runCatching { wakeScreen(appContext) }
            .onFailure { AppLog.w("紧急亮屏失败：${it.message}") }
        runCatching { maxAlarmVolume(appContext) }
            .onFailure { AppLog.w("紧急音量放大失败：${it.message}") }
        if (notifyService) {
            runCatching {
                val intent = Intent(EmergencyAccessibilityService.ACTION_EMERGENCY_BOOST)
                    .setPackage(appContext.packageName)
                appContext.sendBroadcast(intent)
            }.onFailure { AppLog.w("通知无障碍兜底失败：${it.message}") }
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreen(appContext: Context) {
        val manager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        @Suppress("DEPRECATION")
        val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
            PowerManager.ACQUIRE_CAUSES_WAKEUP or
            PowerManager.ON_AFTER_RELEASE
        val lock = manager.newWakeLock(flags, WAKE_TAG)
        // 非引用计数：重复 acquire 不会叠加，超时由系统自动 release
        lock.setReferenceCounted(false)
        if (lock.isHeld) lock.release()
        lock.acquire(WAKE_MS)
    }

    private fun maxAlarmVolume(appContext: Context) {
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val current = audio.getStreamVolume(AudioManager.STREAM_ALARM)
        if (savedAlarmVolume == null) savedAlarmVolume = current

        // flags=0 不弹系统音量条，避免遮挡预警弹窗
        audio.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)

        // 新一次预警重置恢复计时，避免上一次的恢复把本次音量降回去
        restoreRunnable?.let { mainHandler.removeCallbacks(it) }
        val restore = Runnable { restoreVolume(appContext) }
        restoreRunnable = restore
        mainHandler.postDelayed(restore, RESTORE_MS)
    }

    private fun restoreVolume(appContext: Context) {
        val saved = savedAlarmVolume ?: return
        runCatching {
            val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audio?.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0)
        }.onFailure { AppLog.w("恢复闹钟音量失败：${it.message}") }
        savedAlarmVolume = null
        restoreRunnable = null
    }
}
