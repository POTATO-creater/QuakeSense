package com.zhenzhi.quakesense.feature.eew

import android.content.Context
import com.zhenzhi.quakesense.core.common.SeismicIntensity
import com.zhenzhi.quakesense.core.database.UserSettings
import com.zhenzhi.quakesense.core.network.model.EewAlert
import com.zhenzhi.quakesense.core.network.model.QuakeSource
import java.time.Instant

/**
 * 模拟预警（v0.2.1）：设置页「模拟预警」按钮用。
 *
 * 造一条字段完整、[EewAlert.shouldNotify] 为 true 的演示数据，
 * 让 [EewAlertOverlay] 正常弹全屏、并触发音效与震动 —— 但不经过网络、
 * 不写数据库、不进历史记录，纯前端预览。
 */
object DemoAlert {

    /** eventId 固定加前缀，避免与真实预警在去重表撞车 */
    private const val DEMO_EVENT_ID = "DEMO-EEW-PREVIEW"

    fun build(): EewAlert {
        val now = Instant.now()
        return EewAlert(
            id = "demo:eew:preview",
            source = QuakeSource.JMA_EEW,
            eventId = DEMO_EVENT_ID,
            serial = 1,
            originTime = now,
            announceTime = now,
            place = "演示区域 · 模拟预警",
            latitude = 35.68,
            longitude = 139.69,
            magnitude = 7.2,
            depth = 10.0,
            maxIntensity = SeismicIntensity.fromJmaShindo("5+"),
            isWarning = true,
            isFinal = false,
            isCancel = false,
            isTraining = false,
            isSea = false,
            text = "这是一条模拟预警，用于预览全屏弹窗、音效与震动效果。",
        )
    }

    /**
     * 触发一次完整演示：全屏弹窗 + 按当前设置的音效/震动。
     *
     * @param settings 当前用户设置，由调用方（设置页 ViewModel）传入，避免重复读盘
     */
    fun trigger(context: Context, settings: UserSettings) {
        val appContext = context.applicationContext
        val alert = build()
        EewCenter.publish(alert)
        // force=true 跳过去重：用户主动点，每次都想听到
        AlertEffects.play(appContext, alert, settings, force = true)
    }
}
