package com.zhenzhi.quakesense

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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

/**
 * 应用根 Composable —— 同时扮演两个角色：
 *  1. 导航宿主（NavHost）
 *  2. 全局浮层的挂载点（EEW 全屏告警、更新提示）
 *
 * 所有 ViewModel 都在这里用工厂创建，feature 模块本身不认识 AppContainer。
 * 这样 feature 可以独立预览、独立测试。
 */
@Composable
fun QuakeSenseApp(container: AppContainer) {
    val navController = rememberNavController()
    val context = LocalContext.current

    EewAlertOverlay {
        NavHost(navController = navController, startDestination = Route.LIST) {

            // ---------------- 地震列表 ----------------
            composable(Route.LIST) {
                val viewModel: EarthquakeListViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { EarthquakeListViewModel(container.repository) }
                    },
                )
                EarthquakeListRoute(
                    viewModel = viewModel,
                    onItemClick = { id ->
                        navController.navigate("${Route.DETAIL}/${Uri.encode(id)}")
                    },
                    onOpenSettings = { navController.navigate(Route.SETTINGS) },
                    onOpenMap = { navController.navigate(Route.MAP) },
                    onOpenStations = { navController.navigate(Route.STATION) },
                    onOpenHistory = { navController.navigate(Route.HISTORY) },
                    onOpenStats = { navController.navigate(Route.STATS) },
                )
            }

            // ---------------- 地震详情 ----------------
            composable("${Route.DETAIL}/{id}") { backStackEntry ->
                val id = backStackEntry.arguments?.getString("id").orEmpty()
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
            ) { backStackEntry ->
                val focus = backStackEntry.arguments?.getString("focus")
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

        // 全局更新提示：任何页面都能弹
        UpdatePromptDialog(updateManager = container.updateManager)
    }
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
