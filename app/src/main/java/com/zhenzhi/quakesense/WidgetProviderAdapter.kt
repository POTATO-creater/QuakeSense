package com.zhenzhi.quakesense

import com.zhenzhi.quakesense.core.common.Formatters
import com.zhenzhi.quakesense.core.common.TimeFormats
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.feature.widget.WidgetDataProvider
import com.zhenzhi.quakesense.feature.widget.WidgetQuake
import kotlinx.coroutines.flow.first

/**
 * 把 app 层的 Repository 适配成 widget 需要的取数接口。
 * 放在 app 层是为了让 feature:widget 不反向依赖 app（避免循环依赖）。
 */
class WidgetProviderAdapter(
    private val repository: EarthquakeRepository,
) : WidgetDataProvider {

    override suspend fun recentEarthquakes(limit: Int): List<WidgetQuake> =
        repository.observeEarthquakes(limit).first()
            .filter { it.hasLocation || it.place.isNotBlank() }
            .take(limit)
            .map { q ->
                WidgetQuake(
                    place = q.place.ifBlank { "未知地点" },
                    magnitudeText = Formatters.magnitude(q.magnitudeValue),
                    timeText = TimeFormats.toRelative(q.originTime),
                    intensityTier = q.intensity.tier,
                    intensityLabel = if (q.intensity.isKnown) q.intensity.shortLabel else "—",
                )
            }
}
