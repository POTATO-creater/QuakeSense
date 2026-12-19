package com.zhenzhi.quakesense

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zhenzhi.quakesense.core.designsystem.AppBottomBar
import com.zhenzhi.quakesense.core.designsystem.BottomBarTab
import com.zhenzhi.quakesense.feature.detail.EarthquakeDetailRoute
import com.zhenzhi.quakesense.feature.detail.EarthquakeDetailViewModel
import com.zhenzhi.quakesense.feature.eew.EewAlertOverlay
import com.zhenzhi.quakesense.feature.eew.EewService
import com.zhenzhi.quakesense.feature.history.HistoryRoute
import com.zhenzhi.quakesense.feature.history.HistoryViewModel
import com.zhenzhi.quakesense.feature.list.EarthquakeListRoute
import com.zhenzhi.quakesense.feature.list.EarthquakeListViewModel
import com.zhenzhi.quakesense.feature.map.MapRoute
import com.zhenzhi.quakesense.feature.map.MapViewModel
import com.zhenzhi.quakesense.feature.settings.PrivacyPolicyScreen
import com.zhenzhi.quakesense.feature.settings.SettingsRoute
import com.zhenzhi.quakesense.feature.settings.SettingsViewModel
import com.zhenzhi.quakesense.feature.stats.StatsRoute
import com.zhenzhi.quakesense.feature.stats.StatsViewModel
import com.zhenzhi.quakesense.feature.station.StationRoute
import com.zhenzhi.quakesense.feature.station.StationViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 应用根 Composable —— 同时扮演三个角色：
 *  1. 导航宿主（NavHost）
 *  2. 全局底部操作栏的固定挂载点（历史/统计/测站/地图/刷新/设置）
 *  3. 全局浮层的挂载点（EEW 全屏告警、更新提示）
 *
 * 底部栏放在 NavHost 外面（下方），而不是某个页面的 Scaffold 里：
 *  - 所有页面共用同一条栏，切页时栏不动、不重建
 *  - 首页也只是其中一个页面
 *
 * 所有 ViewModel 都在这里用工厂创建，feature 模块本身不认识 AppContainer。
 * 这样 feature 可以独立预览、独立测试。
 */
@Composable
fun QuakeSenseApp(container: AppContainer) {
    val navController = rememberNavController()
    val context = LocalContext.current

    // 列表 ViewModel 提升到根作用域：
    //  - 底部栏的“刷新”在任何页面都能触发
    //  - 从底栏切走再回首页，列表数据与筛选状态不丢
    val listViewModel: EarthquakeListViewModel = viewModel(
        factory = viewModelFactory {
            initializer { EarthquakeListViewModel(container.repository) }
        },
    )
    val listRefreshing by remember(listViewModel) {
        listViewModel.uiState
            .map { it.isRefreshing }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val selectedTab = bottomTabForRoute(currentRoute)

    EewAlertOverlay {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            // 内容区占满“除底部栏以外”的高度；
            // 底部系统手势条的安全区由底部栏自己处理，所以这里把 navigationBars inset 消耗掉，
            // 避免各页面 Scaffold 再为手势条留一次空白。
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .consumeWindowInsets(WindowInsets.navigationBars),
            ) {
                NavHost(navController = navController, startDestination = Route.LIST) {

                    // ---------------- 地震列表（首页） ----------------
                    composable(Route.LIST) {
                        EarthquakeListRoute(
                            viewModel = listViewModel,
                            onItemClick = { id ->
                                navController.navigate("${Route.DETAIL}/${Uri.encode(id)}")
                            },
                        )
                    }

                    // ---------------- 地震详情 ----------------
                    composable("${Route.DETAIL}/{id}") { entry ->
                        val id = entry.arguments?.getString("id").orEmpty()
                        val viewModel: EarthquakeDetailViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { EarthquakeDetailViewModel(container.repository, id) }
                            },
                        )
                        EarthquakeDetailRoute(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            // 带 id 跳转：地图页会自动定位到这一条并弹信息卡
                            onOpenMap = { quakeId ->
                                navController.navigate("${Route.MAP}?focus=${Uri.encode(quakeId)}")
                            },
                        )
                    }

                    // ---------------- 历史地震查询 ----------------
                    composable(Route.HISTORY) {
                        val viewModel: HistoryViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { HistoryViewModel(container.globalRemoteDataSource) }
                            },
                        )
                        HistoryRoute(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    // ---------------- 地震统计 ----------------
                    composable(Route.STATS) {
                        val viewModel: StatsViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { StatsViewModel(container.repository) }
                            },
                        )
                        StatsRoute(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    // ---------------- 震中地图 ----------------
                    composable(
                        route = "${Route.MAP}?focus={focus}",
                        arguments = listOf(
                            navArgument("focus") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) { entry ->
                        val focus = entry.arguments?.getString("focus")
                        val viewModel: MapViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { MapViewModel(container.repository) }
                            },
                        )
                        MapRoute(
                            viewModel = viewModel,
                            focusedQuakeId = focus,
                            onBack = { navController.popBackStack() },
                            onItemClick = { id ->
                                navController.navigate("${Route.DETAIL}/${Uri.encode(id)}")
                            },
                        )
                    }

                    // ---------------- 测站监测 ----------------
                    composable(Route.STATION) {
                        val viewModel: StationViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { StationViewModel(container.seisJsRepository) }
                            },
                        )
                        StationRoute(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    // ---------------- 设置 ----------------
                    composable(Route.SETTINGS) {
                        val viewModel: SettingsViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer {
                                    SettingsViewModel(
                                        preferences = container.preferences,
                                        updateManager = container.updateManager,
                                        currentVersionName = container.versionName,
                                        repository = container.repository,
                                    )
                                }
                            },
                        )
                        SettingsRoute(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenPrivacy = { navController.navigate(Route.PRIVACY) },
                            onOpenFeedback = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/POTATO-creater/QuakeSense/issues"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            onEewToggle = { enabled ->
                                if (enabled) EewService.start(context) else EewService.stop(context)
                            },
                        )
                    }

                    // ---------------- 隐私政策 ----------------
                    composable(Route.PRIVACY) {
                        PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                    }
                }
            }

            // 全局底部栏：固定在屏幕最下方，切任何页面都不动
            AppBottomBar(
                selectedTab = selectedTab,
                isRefreshing = listRefreshing,
                onTabClick = { tab ->
                    when (tab) {
                        BottomBarTab.REFRESH -> listViewModel.refresh()
                        BottomBarTab.HISTORY -> navController.navigateToTopLevel(Route.HISTORY, currentRoute)
                        BottomBarTab.STATS -> navController.navigateToTopLevel(Route.STATS, currentRoute)
                        BottomBarTab.STATION -> navController.navigateToTopLevel(Route.STATION, currentRoute)
                        BottomBarTab.MAP -> {
                            // 地图页可能带 ?focus= 参数，用高亮态判断是否已在地图，避免重复创建地图
                            if (selectedTab != BottomBarTab.MAP) {
                                navController.navigateToTopLevel(Route.MAP, currentRoute)
                            }
                        }
                        BottomBarTab.SETTINGS -> navController.navigateToTopLevel(Route.SETTINGS, currentRoute)
                    }
                },
            )
        }

        // 全局更新提示：任何页面都能弹
        UpdatePromptDialog(updateManager = container.updateManager)
    }
}

/**
 * 一级页面之间平级切换：始终把返回栈收拢到首页之上，
 * 避免“首页→历史→统计→测站→地图→设置”越叠越深、返回要按好几次。
 */
private fun NavHostController.navigateToTopLevel(route: String, currentRoute: String?) {
    if (currentRoute == route) return
    navigate(route) {
        popUpTo(Route.LIST) { inclusive = false }
        launchSingleTop = true
    }
}

/**
 * 当前路由 → 底部栏高亮项（纯函数，便于单测）。
 * 详情页、首页不高亮任何一级 tab；隐私政策属于设置子页，高亮“设置”。
 */
internal fun bottomTabForRoute(route: String?): BottomBarTab? = when {
    route == null -> null
    route == Route.HISTORY -> BottomBarTab.HISTORY
    route == Route.STATS -> BottomBarTab.STATS
    route == Route.STATION -> BottomBarTab.STATION
    route.startsWith(Route.MAP) -> BottomBarTab.MAP
    route == Route.SETTINGS || route == Route.PRIVACY -> BottomBarTab.SETTINGS
    else -> null
}

/** 路由常量集中在这里，避免各处手写字符串拼错 */
object Route {
    const val LIST = "list"
    const val DETAIL = "detail"
    const val SETTINGS = "settings"
    const val MAP = "map"
    const val STATION = "station"
    const val PRIVACY = "privacy"
    const val HISTORY = "history"
    const val STATS = "stats"
}
