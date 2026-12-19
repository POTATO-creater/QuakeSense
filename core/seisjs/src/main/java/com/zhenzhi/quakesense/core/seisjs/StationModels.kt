package com.zhenzhi.quakesense.core.seisjs

import com.zhenzhi.quakesense.core.common.SeismicIntensity

/**
 * SeisJS 测站观测数据（领域模型）。
 *
 * 数据来源：WebSocket `wss://seisjs.wolfx.jp/all_seis`，一条连接推送所有测站，
 * 每个测站一条消息，字段口径见 docs/SEISJS.md 与 API 文档。
 *
 * 设计取舍：
 *  - 服务端推送间隔取决于测站上报频率（不是固定 1 秒），所以每条消息都带 [observedAt]，
 *    UI 用「刚刚 / N 秒前」展示，而不是假设固定刷新率。
 *  - 震度（JMA 震度，Shindo）与烈度（中国 CSIS，Intensity）是两套体系，分别用
 *    [SeismicIntensity] 的 JMA / CENC 解析，绝不混算。
 *  - 坐标 0/0 表示测站位置不公开（private=true 或坐标不完整），[hasPublicLocation]
 *    为 false 时不得上图，避免把测站画到几内亚湾。
 */
data class StationObservation(
    /** 测站 UUID（对应服务端 type 字段） */
    val id: String,
    /** 测站所在位置描述 */
    val region: String,
    val latitude: Double,
    val longitude: Double,
    /** SeisJS 版本号 */
    val version: Int?,
    /** 合成峰值地面加速度 cm/s² */
    val pga: Double,
    /** 合成峰值地面速度 cm/s */
    val pgv: Double,
    /** 合成峰值地面位移 cm */
    val pgd: Double,
    /** 本次观测的日本气象厅震度 */
    val shindo: SeismicIntensity,
    /** 本次观测的最大日本气象厅震度 */
    val maxShindo: SeismicIntensity,
    /** 计测震度（JMA 数值） */
    val calcShindo: Double?,
    /** 本次观测的中国地震烈度 CSIS */
    val intensity: SeismicIntensity,
    /** 本次观测的最大中国烈度 CSIS */
    val maxIntensity: SeismicIntensity,
    /** 长周期地震动等级 */
    val lpgm: Int?,
    /** 水平地震动绝对速度反应谱最大值 cm/s */
    val sva30: Double?,
    /** 测站端错误代码 */
    val errorCodes: List<Int>,
    /** 位置是否设为不公开 */
    val private: Boolean,
    /** 是否为桌面端 */
    val isDesktop: Boolean,
    /** 服务端是否识别为 iOS 设备 */
    val highPrecision: Boolean,
    /** 测站数据时间（字符串，UTC+8，如 "2026-12-19 10:55:06"） */
    val observedAt: String,
    /** 服务端生成 JSON 的时间（字符串） */
    val serverCreatedAt: String,
    /** 本地收到该条消息的时间戳（毫秒），用于 stale 判断 */
    val receivedAtMs: Long,
) {
    /** 坐标可用（非 0/0 且非不公开）才允许上图 */
    val hasPublicLocation: Boolean
        get() = !private && latitude != 0.0 && longitude != 0.0 &&
            kotlin.math.abs(latitude) <= 90 && kotlin.math.abs(longitude) <= 180

    /**
     * 有可感知震动的测站。
     * JMA 震度 1 以上算有感；CSIS 烈度 1 度是「仪器记录、人体无感」，需 2 度以上才算。
     * 否则实测里几乎所有测站 Intensity=1.0 都会命中，筛选就失去意义。
     */
    val hasFeltShaking: Boolean
        get() = maxShindo.level > 0 || maxIntensity.level >= 2

    /** 排序权重：先看最大震度档位，再看最大烈度，最后看 PGA。用于列表把最强的排前面。 */
    val severity: Int get() = maxOf(maxShindo.tier, maxIntensity.tier)
}

/**
 * 测站页面的一次快照。仓储把高频推送聚合成列表快照再交给 UI，
 * 避免每条消息都触发一次重组（低频发射是省电与流畅的关键）。
 */
data class StationSnapshot(
    val stations: List<StationObservation> = emptyList(),
    /** 是否曾收到过至少一条数据（区分"连接中"与"连上了但没测站"） */
    val hasData: Boolean = false,
    /** 本地最近一次收到数据的时间戳 */
    val lastReceivedAtMs: Long = 0L,
)

/** WebSocket 连接状态 */
enum class StationConnection(val label: String) {
    IDLE("未连接"),
    CONNECTING("连接中"),
    CONNECTED("已连接"),
    RECONNECTING("重连中"),
    FAILED("连接失败"),
}
