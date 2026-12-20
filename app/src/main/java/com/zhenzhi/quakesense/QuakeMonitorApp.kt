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
import com.zhenzhi.quakesense.feature.eew.DemoAlert
import com.zhenzhi.quakesense.feature.eew.EewAlertOverlay
import com.zhenzhi.quakesense.feature.eew.EewService
import com.zhenzhi.quakesense.feature.list.EarthquakeListRoute
import com.zhenzhi.quakesense.feature.list.EarthquakeListViewModel
import com.zhenzhi.quakesense.feature.map.MapRoute
import com.zhenzhi.quakesense.feature.map.MapViewModel
import com.zhenzhi.quakesense.feature.settings.PrivacyPolicyScreen
import com.zhenzhi.quakesense.feature.settings.SettingsRoute
import com.zhenzhi.quakesense.feature.settings.SettingsViewModel
import com.zhenzhi.quakesense.feature.settings.SourceManagerScreen
import com.zhenzhi.quakesense.feature.station.StationRoute
import com.zhenzhi.quakesense.feature.station.StationViewModel
import com.zhenzhi.quakesense.feature.tsunami.TsunamiRoute
import com.zhenzhi.quakesense.feature.tsunami.TsunamiViewModel

/**
 * 应用根 Composable —— 三个角色：
 *  1. 导航宿主（NavHost）
 *  2. 全局底部 5 栏的固定挂载点（首页/地图/测站/时光机/设置）
 *  3. 全局浮层的挂载点（EEW 全屏告警、更新提示）
 *
 * v0.1.7：底部栏从 6 项改成 5 项，取消各页面顶部的返回/退出箭头，
 * 页面切换完全靠点底栏；首页刷新图标在首页顶栏。
 */
@Composable
fun QuakeSenseApp(container: AppContainer) {
    val navController = rememberNavController()
    val context = LocalContext.current

    // 列表 ViewModel 提升到根作用域：切走再回首页时列表数据与筛选状态不丢
    val listViewModel: EarthquakeListViewModel = viewModel(
        factory = viewModelFactory {
            initializer { EarthquakeListViewModel(container.repository) }
        },
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val selectedTab = bottomTabForRoute(currentRoute)

    EewAlertOverlay {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            // 全局海啸预警横幅：任何页面有活跃海啸预警都可见，点击进入海啸页
            TsunamiBanner(onClick = { navController.navigate(Route.TSUNAMI) })

            // 内容区占满"除底部栏以外"的高度；手势条安全区由底部栏自己处理
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .consumeWindowInsets(WindowInsets.navigationBars),
            ) {
                NavHost(navController = navController, startDestination = Route.LIST) {

                    // ---------------- 首页：地震列表 ----------------
                    composable(Route.LIST) {
                        EarthquakeListRoute(
                            viewModel = listViewModel,
                            onItemClick = { id ->
                                navController.navigate("${Route.DETAIL}/${Uri.encode(id)}")
                            },
                        )
                    }

                    // ---------------- 地震详情（下钻页，系统返回键可退出） ----------------
                    composable("${Route.DETAIL}/{id}") { entry ->
                        val id = entry.arguments?.getString("id").orEmpty()
                        val vm: EarthquakeDetailViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { EarthquakeDetailViewModel(container.repository, id) }
                            },
                        )
                        EarthquakeDetailRoute(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenMap = { quakeId ->
                                navController.navigate("${Route.MAP}?focus=${Uri.encode(quakeId)}")
                            },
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
                        val vm: MapViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { MapViewModel(container.repository) }
                            },
                        )
                        MapRoute(
                            viewModel = vm,
                            focusedQuakeId = focus,
                            onBack = { navController.popBackStack() },
                            onItemClick = { quakeId ->
                                navController.navigate("${Route.DETAIL}/${Uri.encode(quakeId)}")
                            },
                        )
                    }

                    // ---------------- 测站监测 ----------------
                    composable(Route.STATION) {
                        val vm: StationViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { StationViewModel(container.seisJsRepository) }
                            },
                        )
                        StationRoute(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    // ---------------- 时光机：历史查询 + 数据统计 ----------------
                    composable(Route.TIMEMACHINE) {
                        TimeMachineRoute(container = container)
                    }

                    // ---------------- 设置 ----------------
                    composable(Route.SETTINGS) {
                        val vm: SettingsViewModel = viewModel(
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
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenPrivacy = { navController.navigate(Route.PRIVACY) },
                            onOpenSourceManager = { navController.navigate(Route.SOURCE_MANAGER) },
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
                            onSimulateAlert = { DemoAlert.trigger(context, vm.settings.value) },
                        )
                    }

                    // ---------------- 数据源管理（下钻页，从设置进入） ----------------
                    composable(Route.SOURCE_MANAGER) {
                        val vm: SettingsViewModel = viewModel(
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
                        val settings by vm.settings.collectAsStateWithLifecycle()
                        SourceManagerScreen(
                            enabledSources = settings.sources,
                            onToggleSource = vm::toggleSource,
                            onBack = { navController.popBackStack() },
                        )
                    }

                    // ---------------- 海啸预警（下钻页，全局横幅/设置入口进入） ----------------
                    composable(Route.TSUNAMI) {
                        val vm: TsunamiViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer { TsunamiViewModel(container.aggregateRepository.currentTsunami()) }
                            },
                        )
                        TsunamiRoute(viewModel = vm)
                    }

                    // ---------------- 隐私政策（下钻页） ----------------
                    composable(Route.PRIVACY) {
                        PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                    }
                }
            }

            // 全局底部 5 栏：固定在屏幕最下方，切任何页面都不动
            AppBottomBar(
                selectedTab = selectedTab,
                onTabClick = { tab ->
                    when (tab) {
                        BottomBarTab.HOME -> navController.navigateToTopLevel(Route.LIST, currentRoute)
                        BottomBarTab.MAP -> navController.navigateToTopLevel(Route.MAP, currentRoute)
                        BottomBarTab.STATION -> navController.navigateToTopLevel(Route.STATION, currentRoute)
                        BottomBarTab.TIMEMACHINE -> navController.navigateToTopLevel(Route.TIMEMACHINE, currentRoute)
                        BottomBarTab.SETTINGS -> navController.navigateToTopLevel(Route.SETTINGS, currentRoute)
                    }
                },
            )
        }

        UpdatePromptDialog(updateManager = container.updateManager)
    }
}

/**
 * 一级页面之间平级切换：始终把返回栈收拢到首页之上，避免越叠越深。
 * 回首页直接用 popBackStack，不在栈里重复压一个 LIST。
 */
private fun NavHostController.navigateToTopLevel(route: String, currentRoute: String?) {
    if (currentRoute == route) return
    if (route == Route.LIST) {
        popBackStack(Route.LIST, inclusive = false)
        return
    }
    navigate(route) {
        popUpTo(Route.LIST) { inclusive = false }
        launchSingleTop = true
    }
}

/**
 * 当前路由 → 底部栏高亮项（纯函数，便于单测）。
 * 详情页不高亮任何一级 tab；隐私政策属于设置子页，高亮"设置"。
 */
internal fun bottomTabForRoute(route: String?): BottomBarTab? = when {
    route == null -> null
    route == Route.LIST -> BottomBarTab.HOME
    route.startsWith(Route.MAP) -> BottomBarTab.MAP
    route == Route.STATION -> BottomBarTab.STATION
    route == Route.TIMEMACHINE -> BottomBarTab.TIMEMACHINE
    route == Route.SETTINGS || route == Route.PRIVACY || route == Route.SOURCE_MANAGER -> BottomBarTab.SETTINGS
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
    const val TIMEMACHINE = "timemachine"
    const val TSUNAMI = "tsunami"
    const val SOURCE_MANAGER = "source_manager"
}
