package com.zhenzhi.quakesense

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zhenzhi.quakesense.feature.history.HistoryRoute
import com.zhenzhi.quakesense.feature.history.HistoryViewModel
import com.zhenzhi.quakesense.feature.stats.StatsRoute
import com.zhenzhi.quakesense.feature.stats.StatsViewModel

/**
 * 「时光机」容器页（v0.1.7）。
 *
 * 底部栏 5 栏中的「时光机」就是原来的历史查询，外加数据统计作为第二个标签：
 *  - 标签「历史查询」：按时间段查 USGS 全球历史地震
 *  - 标签「数据统计」：本地缓存的频次/震级/来源统计
 *
 * 两个子页各自带 Scaffold，这里用 embedded=true 让它们不显示自己的顶栏与返回箭头，
 * 由本容器统一提供顶栏和 TabRow，页面切换全靠底部 5 栏，不再有退出/返回按钮。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeMachineRoute(container: AppContainer) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("历史查询", "数据统计")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("时光机", fontWeight = FontWeight.Bold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
                SecondaryTabRow(selectedTabIndex = tab) {
                    tabs.forEachIndexed { index, label ->
                        Tab(
                            selected = tab == index,
                            onClick = { tab = index },
                            text = { Text(label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .padding(innerPadding)
            .fillMaxSize()
        when (tab) {
            0 -> {
                val vm: HistoryViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { HistoryViewModel(container.globalRemoteDataSource) }
                    },
                )
                HistoryRoute(viewModel = vm, modifier = contentModifier, embedded = true)
            }
            else -> {
                val vm: StatsViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { StatsViewModel(container.repository) }
                    },
                )
                StatsRoute(viewModel = vm, modifier = contentModifier, embedded = true)
            }
        }
    }
}
