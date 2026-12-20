package com.zhenzhi.quakesense

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import androidx.room.Room
import com.zhenzhi.quakesense.core.common.AppDispatchers
import com.zhenzhi.quakesense.core.common.DefaultAppDispatchers
import com.zhenzhi.quakesense.core.common.DeviceProfile
import com.zhenzhi.quakesense.core.data.AggregateRepository
import com.zhenzhi.quakesense.core.data.EarthquakeRepository
import com.zhenzhi.quakesense.core.database.QuakeDatabase
import com.zhenzhi.quakesense.core.database.UserPreferences
import com.zhenzhi.quakesense.core.database.quakePreferences
import com.zhenzhi.quakesense.core.location.SystemLocationProvider
import com.zhenzhi.quakesense.core.network.AggregateRemoteDataSource
import com.zhenzhi.quakesense.core.network.GlobalQuakeParser
import com.zhenzhi.quakesense.core.network.GlobalQuakeRemoteDataSource
import com.zhenzhi.quakesense.core.network.NetworkFactory
import com.zhenzhi.quakesense.core.network.WolfxDtosParser
import com.zhenzhi.quakesense.core.network.WolfxRemoteDataSource
import com.zhenzhi.quakesense.core.seisjs.SeisJsRepository
import com.zhenzhi.quakesense.core.update.ApkDownloader
import com.zhenzhi.quakesense.core.update.UpdateChecker
import com.zhenzhi.quakesense.core.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 手动依赖注入容器 —— 全 App 的对象图都在这里组装。
 *
 * 为什么不用 Hilt？
 *  - v0.0.1 只有 10 来个依赖，手写 30 行就够，出问题时栈信息一目了然
 *  - 没有注解处理器，构建更快、报错更好懂
 *  - 依赖关系是「看得见」的：谁依赖谁，读这个文件就够
 * 什么时候该换 Hilt：模块超过 20 个、多人协作、需要按页面作用域管理依赖时。
 * 迁移方式见 docs/ARCHITECTURE.md 第 6 节。
 *
 * ⚠️ 本类只能在主进程创建，且只创建一次（[QuakeApp.onCreate]）。
 */
class AppContainer(private val context: Context) {

    val dispatchers: AppDispatchers = DefaultAppDispatchers()

    /** 设备分级结果，全 App 共用一份（1GB 低端机参数会自动收紧） */
    val deviceProfile: DeviceProfile.Profile = DeviceProfile.from(context)

    /** 应用级协程作用域：不随 Activity 销毁，用于更新检查这类"长活" */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // ---------------- 网络 ----------------
    private val okHttpClient = NetworkFactory.createOkHttpClient(
        verboseLogging = BuildConfig.DEBUG,
    )

    private val wolfxApi = NetworkFactory.createWolfxApi(okHttpClient)
    private val globalQuakeApi = NetworkFactory.createGlobalQuakeApi(okHttpClient)

    private val parser = WolfxDtosParser()
    private val globalParser = GlobalQuakeParser()

    private val remoteDataSource = WolfxRemoteDataSource(wolfxApi, parser, dispatchers)
    /** 全球/地区免费源：USGS / EMSC / CWA(ExpTech) / HKO / GeoNet / BMKG，免鉴权 */
    val globalRemoteDataSource = GlobalQuakeRemoteDataSource(globalQuakeApi, globalParser, dispatchers)

    // ---------------- 设备能力 ----------------
    /** 安卓系统定位（GPS + 网络，无 GMS 依赖）；用 applicationContext 避免持有 Activity */
    val systemLocationProvider = SystemLocationProvider(context.applicationContext, dispatchers)

    /** SeisJS 测站监测：WebSocket 观测数据。页面可见时才连接，独立仓储不与地震列表共用 */
    val seisJsRepository = SeisJsRepository(okHttpClient, dispatchers)

    // ---------------- 本地存储 ----------------
    private val database: QuakeDatabase = Room.databaseBuilder(
        context,
        QuakeDatabase::class.java,
        QuakeDatabase.NAME,
    )
        // v0.0.1 内测期允许破坏性迁移：改表结构不用写迁移也能跑。
        // 正式发布前必须删掉这行并补 DatabaseMigrations，否则用户数据会丢。
        .fallbackToDestructiveMigration()
        .build()

    val preferences: UserPreferences = UserPreferences(context.quakePreferences)

    // ---------------- 业务 ----------------
    val repository: EarthquakeRepository = EarthquakeRepository(
        remote = remoteDataSource,
        globalRemote = globalRemoteDataSource,
        dao = database.earthquakeDao(),
        preferences = preferences,
        dispatchers = dispatchers,
        deviceProfile = deviceProfile,
        systemLocation = systemLocationProvider,
    )

    // ---------------- 聚合源（v0.2.0：CAPQHT + WHEWS 两条 WS 收全部源） ----------------
    val aggregateRemote = AggregateRemoteDataSource(okHttpClient, applicationScope, dispatchers)
    val aggregateRepository = AggregateRepository(
        remote = aggregateRemote,
        dao = database.earthquakeDao(),
        preferences = preferences,
        scope = applicationScope,
        dispatchers = dispatchers,
    )

    // ---------------- 更新 ----------------
    private val appVersion: Pair<Int, String> = readAppVersion()

    val versionCode: Int get() = appVersion.first
    val versionName: String get() = appVersion.second

    val updateManager: UpdateManager = UpdateManager(
        context = context,
        checker = UpdateChecker(okHttpClient, dispatchers),
        downloader = ApkDownloader(context, okHttpClient, dispatchers),
        preferences = preferences,
        scope = applicationScope,
        builtInManifestUrl = BuildConfig.UPDATE_JSON_URL,
        currentVersionCode = appVersion.first,
        currentVersionName = appVersion.second,
        builtInRawManifestUrl = BuildConfig.UPDATE_RAW_URL,
    )

    private fun readAppVersion(): Pair<Int, String> = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        PackageInfoCompat.getLongVersionCode(info).toInt() to (info.versionName ?: "0.0.0")
    }.getOrDefault(0 to "0.0.0")
}
