package com.zhenzhi.quakesense.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zhenzhi.quakesense.core.common.WatchArea
import com.zhenzhi.quakesense.core.common.filterPresetCities
import com.zhenzhi.quakesense.core.designsystem.QuakeIcons
import com.zhenzhi.quakesense.core.designsystem.SectionCard

/** 未输入搜索词时默认展示的城市 chip 数量（低端机避免一次组合过多） */
private const val DEFAULT_VISIBLE_CITIES = 20

/**
 * 设置页「关注区域」分组（v0.1.5 从 SettingsScreen 拆出）。
 *
 * 预设城市扩充到 80+ 后，不再把所有 chip 一次性铺开：
 *  - 默认只显示前 20 个常用城市；
 *  - 输入关键字后按城市名过滤全部 80+ 个城市；
 *  - chip 用 [FlowRow] 自动换行，窄屏不再被裁切。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WatchAreaSection(
    watchAreas: Set<WatchArea>,
    onAdd: (WatchArea) -> Unit,
    onRemove: (WatchArea) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matched = remember(query) { filterPresetCities(query, DEFAULT_VISIBLE_CITIES) }

    SectionCard(title = "关注区域", icon = QuakeIcons.Location, modifier = modifier) {
        Text(
            text = "添加关注的城市后，地震列表可用「附近」筛选，按距离排序优先显示你关心的地震。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))

        if (watchAreas.isEmpty()) {
            Text(
                text = "尚未添加关注区域",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            watchAreas.forEach { area ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(area.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onRemove(area) }) { Text("移除") }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "添加城市（共 ${WatchArea.PRESET_CITIES.size} 个）：",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索城市，如：成都、东京") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))

        if (matched.isEmpty()) {
            Text(
                text = "未找到匹配的城市",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                matched.forEach { city ->
                    FilterChip(
                        selected = city in watchAreas,
                        onClick = {
                            if (city in watchAreas) onRemove(city) else onAdd(city)
                        },
                        label = { Text(city.name) },
                    )
                }
            }
            if (query.isBlank() && WatchArea.PRESET_CITIES.size > matched.size) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "仅显示常用城市，输入关键字可搜索全部 ${WatchArea.PRESET_CITIES.size} 个城市",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
