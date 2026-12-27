# 架构说明

本文解释「为什么这样分层」，以及改动时容易踩的坑。改代码前建议先读完第 1、3 节。

---

## 1. 模块依赖规则

```
                    ┌──────────┐
                    │   app    │  组装层：唯一知道所有模块的地方
                    └────┬─────┘
        ┌────────────────┼────────────────┐
        ▼                ▼                ▼
   ┌─────────┐      ┌─────────┐      ┌──────────┐
   │ feature │ ...  │ feature │      │  update  │
   └────┬────┘      └────┬────┘      └────┬─────┘
        │                │                │
        │    ┌───────────┴────────┐       │
        ▼    ▼                    ▼       ▼
   ┌─────────┐  ┌──────────┐  ┌──────────┐
   │  data   │  │ station  │  │  update  │  station = 测站页独立仓储
   │ 地震数据 │  │ 测站仓储  │  │ 更新仓储  │
   └────┬────┘  └────┬─────┘  └────┬─────┘
        │            │             │
   ┌────┴────┐
   │ history │  history = 历史查询，直连 network 只读，不落库
   │ 历史查询 │
   └────┬────┘
        ▼            │             │
  ┌──────────────────┼──────────┐  │
  │ network │ database │location│  │  设备能力：定位 / 网络 / 存储
  └────┬───────────────┬────────┘  │
       │   ┌───────────┘           │
       ▼   ▼  seisjs（测站 WS 客户端+解析，独立数据域，不进 data 层）
  ┌─────────┐   ┌──────────────┐
  │ common  │◄──│ designsystem │
  └─────────┘   └──────────────┘
```

**四条硬规则**：

1. `feature` **不允许**依赖另一个 `feature`。跨页面共享状态走导航参数，或像 `EewCenter` 那样显式建一个总线。
2. `feature` **不允许**直接依赖 `retrofit` / `OkHttp` / `Room`。只能通过 `Repository`。
3. 依赖必须单向。出现过 `network → database` 的需求就说明分层错了，应该是 `data` 层来组合。
4. `app` 是唯一可以 new 任何对象的模块，它的职责就是组装，不放业务逻辑。
5. **特例：`core:seisjs` + `feature:station`**：测站监测是与地震列表完全不同的数据域
   （WebSocket 实时观测 vs HTTP 拉取历史），它自带仓储 `SeisJsRepository`，由 `feature:station`
   直接依赖，不经过 `core:data`。这样隔离是为了不让测站的高频推送污染地震列表的数据流。
   两者仍只依赖 `core:common`，不反向依赖 network/data。详见 `docs/SEISJS.md`。
6. **全球源仍在 `core:network`**：USGS/EMSC/CWA/HKO/GeoNet/BMKG 与 Wolfx 同为「HTTP 拉取历史列表」，
   输出同一个 `Earthquake` 模型，因此放在 network 模块内（新文件 `GlobalQuakeApi/Parser/RemoteDataSource`），
   由 `data` 层按 `isGlobal` 分流合并。不新建模块，避免为同类数据多一层依赖。详见 `docs/GLOBAL-QUAKES.md`。
7. **特例：`feature:history`**：历史查询是**一次性只读请求**，结果不写 Room、不污染「离线优先」的实时列表，
   因此它直接依赖 `core:network` 的 `GlobalQuakeRemoteDataSource.queryHistory()`（同测站的隔离思路），
   不经过 `core:data`。这样历史查询的临时结果不会覆盖实时缓存。
8. **关注区域 / 提醒规则 / 更新体验的偏好**都落在 `core:database` 的 `UserPreferences`（DataStore），
   纯判定函数（免打扰时段、距离、CSV 转义）抽成顶层函数放在 `core:common` / `core:database`，便于单测。

违反规则的后果很直接：循环依赖会让 Gradle 直接报错，而反向依赖会让单测没法独立跑（比如 feature 里直接 new Retrofit，就没法注入假数据）。

---

## 2. 为什么用手动依赖注入，不用 Hilt

`app/AppContainer.kt` 是唯一的对象图，全文约 60 行。

**选择它的理由**：

| 维度 | 手动 Container | Hilt |
|---|---|---|
| 构建速度 | 无注解处理器 | KSP 全量处理，增量构建明显变慢 |
| 报错可读性 | 就是普通 Kotlin 栈 | 编译期生成的代码栈很难读 |
| 依赖可见性 | 打开一个文件看全貌 | 散落在十几个 `@Module` 里 |
| 学习成本 | 会 Kotlin 就会 | 需要理解 Component / Scope / Qualifier |
| 规模上限 | 约 20 个依赖、3-4 人 | 无限 |

v0.0.1 只有 10 来个依赖，手动组装更划算。

**什么时候该迁移到 Hilt**：模块超过 20 个、需要按页面作用域管理对象、多人并行开发且频繁冲突。

**迁移路径（不需要重写业务代码）**：

1. 给 `AppContainer` 里的每个 `val` 加 `@Provides` 到一个 `@Module`
2. `QuakeApp` 加 `@HiltAndroidApp`，`MainActivity` 加 `@AndroidEntryPoint`
3. `ViewModel` 改成 `@HiltViewModel` + `@Inject constructor`
4. 删掉 `QuakeSenseApp.kt` 里的 `viewModelFactory { initializer { ... } }`，改用 `hiltViewModel()`

因为所有类都是构造器注入（`class XxxRepository(private val ...)`），迁移只需要动这一圈「接线」，业务代码一行不用改。

---

## 3. 数据流：以列表页为例

```
用户打开 App
   │
   ├─(1) Room Flow 立刻吐出缓存 ──► 列表显示旧数据（首屏不空白）
   │
   └─(2) refresh() 打网络
            │
            ├─ 成功 → 写 Room → Flow 再吐一次 → 列表自动更新
            └─ 失败 → 返回 Failure → 顶部错误横幅，旧数据保留
```

对应代码：

```kotlin
// EarthquakeRepository.kt
fun observeEarthquakes(): Flow<List<Earthquake>> =      // (1) 缓存优先
    dao.observeRecent().map { it.map(EarthquakeEntity::toDomain) }

suspend fun refresh(): ApiResult<Int> { ... }           // (2) 刷新落库
```

```kotlin
// EarthquakeListViewModel.kt
init {
    viewModelScope.launch {                              // 订阅缓存
        repository.observeEarthquakes().collect { ... }
    }
    refresh(isInitial = true)                            // 同时触发刷新
}
```

**关键点**：ViewModel 不把网络结果直接塞进 UI 状态。网络结果只写数据库，UI 只信数据库。
这样「缓存」和「网络」永远只有一条渲染路径，不会出现"刷新后列表闪一下又变回去"的经典 bug。

### 3.1 v0.1.3 读取层改动地图

修复「按源筛选只剩一条」与「关闭源仍显示」，改动集中在这几处：

| 文件 | 改动 | 影响 |
|---|---|---|
| `core/database/.../QuakeDatabase.kt` | DAO 新增 `observeBySource(source, limit)`（按源直查）、`deleteSourcesNotIn(sources)`（删非启用源缓存） | 表结构未变（version 仍为 1），无需 Room 迁移 |
| `core/data/.../EarthquakeRepository.kt` | `observeEarthquakes()` 读取时按 `settings.sources` 过滤；新增 `observeBySource()`；`refresh()` 成功后清理已关闭源缓存；`isSourceEnabled()` 判定抽成顶层纯函数 | 列表、地图共用同一读取层，关闭源后两处即时隐藏；未知/损坏 source 不展示 |
| `feature/list/.../EarthquakeListViewModel.kt` | `BySource` 筛选改用 `repository.observeBySource()`（绕开全局 limit 截断），其余模式仍用 `observeEarthquakes()` | 按源筛选能看到该源完整记录（如中国台网 50 条），不再受全球源条目挤占 |
| `core/data/src/test/.../SourceVisibilityTest.kt` | 新增启用源可见性单测 | 锁定关闭源/未知源/损坏字符串不展示的行为 |

**为什么按源筛选要单独查**：「全部」视图为控制内存只取最近 `deviceProfile.listLimit`（低端机 60 / 正常 200）条，
6 个全球源条目多，会把 CENC/JMA 挤出截断线；按源筛选若仍从这已截断的结果里过滤，中国台网就只剩最新一条。
直查该源（最多 50 条）绕开了截断，是正确的修复层级。

### 3.2 v0.1.4 第三批改动地图

体验增强 + 调研，按模块列出改动文件与影响：

| 文件/模块 | 改动 | 影响 / 注意 |
|---|---|---|
| `core/common/AccentColor.kt`（新增） | 强调色枚举 + ARGB 色值，放 common 是被 database 与 designsystem 共用 | common 不依赖 Compose，色值用 Long 存 |
| `core/common/AccessibilityLabels.kt`（新增） | 列表项/图表的 TalkBack 朗读文案纯函数 | 只吃基础类型，便于单测 |
| `core/common/StartupMetrics.kt`（新增） | 启动耗时分阶段计算纯函数 | 时钟采样在 app 层，纯函数可测 |
| `core/database/UserPreferences.kt` | `UserSettings` 加 `accentColor`，DataStore key + setter + 导出/导入 JSON | 旧用户无此字段回退品牌红，无需 Room 迁移 |
| `core/designsystem/Theme.kt` | `QuakeSenseTheme` 加 `accentColor` 参数，按色生成 ColorScheme；震度色阶保持恒定 | 中性色（背景/表面/文字）不变，只覆盖 primary/secondary |
| `core/designsystem/QuakeIcons.kt` | 新增 `Chart` 统计图标 | 纯代码 ImageVector，无资源 |
| `feature/stats/`（新增模块） | 统计聚合纯函数 + ViewModel + 自绘图表页 | 读本地缓存，不额外发请求；不引第三方图表库 |
| `feature/widget/`（新增模块） | AppWidgetProvider + 取数桥 `WidgetDataHolder` | 用 RemoteViews 不用 Glance（省体积）；provider 由 app 层注册，避免循环依赖 |
| `feature/map/MapLegend.kt`（新增） | 可折叠的震度/震级图例 | 默认折叠，低端机少一次持续绘制 |
| `feature/list/EarthquakeListScreen.kt` | 顶栏加统计入口；列表行加 `clearAndSetSemantics` 完整语义 | clear 必须放在 clickable 之前，否则 Button role 被清 |
| `feature/settings/` | 外观区加主题色选择 | 主题色纳入设置备份/恢复 |
| `app/QuakeApp.kt` | 注册 WidgetDataProvider + 数据变化刷新小组件；启动埋点 | 用 `drop(1)` 跳过首次 Room 发射，避免冷启动无谓刷新 |
| `app/MainActivity.kt` | 传 accentColor 给主题；首帧启动打点 | — |
| `app/StartupTracer.kt` / `WidgetProviderAdapter.kt`（新增） | 单调时钟采样 / Repository→widget 取数适配 | 都放 app 层隔离 feature 与底层 |
| `app/AndroidManifest.xml` | 注册 `LatestQuakeWidget` receiver | exported=false |
| `docs/PERFORMANCE.md` / `docs/EEW-SOURCES.md`（新增） | 性能内存审查 / EEW 免费源调研 | 调研类产出，本版本不新增 EEW 源 |

**主题色与震度色的边界**：强调色只改 primary/secondary 系列（按钮、选中态、进度条），
震度色阶 `intensityColor()` 全 App 恒定——用户靠颜色判断危险程度，绝不能随主题变化。

### 3.3 v0.1.5 界面修缮与性能优化改动地图

| 文件/模块 | 改动 | 影响 / 注意 |
|---|---|---|
| `feature/list/HomeBottomBar.kt`（v0.1.6 已迁移） | 首页底部 6 按钮一排（历史/统计/测站/地图/刷新/设置） | **v0.1.6 起该文件已删除，组件提升为 `core/designsystem/AppBottomBar.kt` 并挂在 `app/QuakeSenseApp.kt` 全局底部** |
| `feature/list/EarthquakeListScreen.kt` | 顶栏只留品牌+条数；v0.1.6 移除 bottomBar 与导航回调，只留列表自身 | 底部入口统一走全局 AppBottomBar |
| `feature/list/EarthquakeListViewModel.kt` | 筛选/距离计算 `.flowOn(Dispatchers.Default)` | 状态更新仍写 StateFlow，线程安全 |
| `feature/settings/AppearanceSection.kt`（新增） | 外观分组抽出；深浅模式/强调色用 `FlowRow` 自动换行 | 解决窄屏紫罗兰被裁切 |
| `feature/settings/WatchAreaSection.kt`（新增） | 关注区域分组抽出；城市搜索框 + FlowRow；默认只展示 20 个 | 搜索过滤用 `filterPresetCities` 纯函数 |
| `feature/settings/SettingsScreen.kt` | 整页 `Column+verticalScroll` → `LazyColumn`；滑块本地草稿 + 松手写盘 | 只组合可见分组，低端机进入设置页更流畅 |
| `core/common/WatchArea.kt` | 预设城市 19 → 86 个；新增 `filterPresetCities()` 纯函数 | 名称唯一、不可含 `\|`；坐标 WGS84 |
| `core/data/EarthquakeRepository.kt` | 新增 `enabledSources` 源集合流；实体→领域转换 `flowOn(IO)` | 其它设置变化不再触发列表/地图重算 |
| `app/MainActivity.kt` | 主题订阅改为 `ThemeSpec` 两字段 + `distinctUntilChanged` | 设置写入不再整树重组 |
| `core/designsystem/Theme.kt` | ColorScheme 用 `remember(darkTheme, accentColor)` 缓存 | 减少每次重组 copy 配色 |
| `feature/map/QuakeMapView.kt` | MapConfig 移入 `remember`；关闭瓦片横/纵重复绘制；Marker 上限 60/150 | 低端机地图 overdraw 与绘制量显著下降 |
| `feature/map/MapViewModel.kt` | 候选上限 500 → 200 | 减少数据库读取与转换 |
| `app/QuakeApp.kt` | 小组件刷新加 `distinctUntilChanged()` | 同内容不重复刷新 |

**性能改动守住的边界**：Room 查询仍在 Room 自己的执行器上；`flowOn(IO)` 只改变下游转换所在线程；
`distinctUntilChanged` 只比较数据内容，不会漏掉真正的数据变化。

### 3.4 v0.1.6 全局底部栏改动地图

| 文件/模块 | 改动 | 影响 / 注意 |
|---|---|---|
| `core/designsystem/AppBottomBar.kt`（新增） | 定义 `BottomBarTab` 枚举（6 项）与 `AppBottomBar(selectedTab, isRefreshing, onTabClick)`；选中项用 primary 高亮并带 selected 语义 | 原 `feature/list/HomeBottomBar.kt` 已删除；新增入口只改这个枚举 |
| `app/QuakeMonitorApp.kt` | 根布局改为 `Column { Box(weight 1f){ NavHost } ; AppBottomBar }`；列表 ViewModel 提升到根；`bottomTabForRoute()` 推导高亮项；`navigateToTopLevel()` 收拢返回栈；内容区 `consumeWindowInsets(navigationBars)` 避免页面重复留白 | 底部栏在 NavHost 外，切页不重建；`Route` 常量仍在此文件 |
| `feature/list/EarthquakeListScreen.kt` | 删除 bottomBar 及 5 个导航回调参数，`EarthquakeListRoute` 只保留 `onItemClick` | 底部栏回调统一由 app 层接 |
| `app/src/test/.../BottomTabRoutingTest.kt`（新增） | 路由→高亮 tab 纯函数单测 | 改路由名时同步改 `bottomTabForRoute` |

**底部栏边界**：底部栏只负责展示与回调，不认识导航与业务；所有导航、刷新动作在 `QuakeSenseApp` 的 `onTabClick` 一处分发。
页面自己的 Scaffold 不再放任何 bottomBar。

### 3.5 v0.1.7 底部 5 栏与取消退出按钮改动地图

| 文件/模块 | 改动 | 影响 / 注意 |
|---|---|---|
| `core/designsystem/AppBottomBar.kt` | 6 项改 5 项：首页/地图/测站/时光机/设置；去掉刷新项 | `BottomBarTab` 枚举顺序即底栏顺序，改顺序只动这里 |
| `core/designsystem/QuakeIcons.kt` | 新增 `Home`（房子）和 `TimeMachine`（时钟+回转箭头）图标 | 自绘 ImageVector，无图片资源 |
| `app/QuakeMonitorApp.kt` | 移除 HISTORY/STATS 独立路由，新增 `Route.TIMEMACHINE`；`bottomTabForRoute` 映射 5 栏；`navigateToTopLevel` 回首页用 popBackStack | 详情/隐私下钻页不在底栏，系统返回键可退出 |
| `app/TimeMachineRoute.kt`（新增） | 时光机容器：TopAppBar + SecondaryTabRow（历史查询/数据统计），内嵌 HistoryRoute/StatsRoute | 两个子页用 `embedded=true` 隐藏自己的顶栏，避免双层顶栏 |
| `feature/history/HistoryScreen.kt` / `feature/stats/StatsScreen.kt` | 加 `embedded` 参数；移除顶栏返回箭头 | 独立运行时仍显示自己的顶栏 |
| `feature/{map,station,settings,detail}/`、`feature/settings/PrivacyPolicyScreen.kt` | 移除 TopAppBar 的 navigationIcon 返回箭头 | 页面切换靠底栏；详情页空状态"返回"是容错按钮，保留 |
| `feature/list/EarthquakeListScreen.kt` | 顶栏加刷新 IconButton（转圈态），刷新从底栏移来 | 刷新逻辑仍走 `viewModel.refresh()` |

**退出按钮边界**：系统返回键（Android Back）始终可用，用于退出详情页/隐私政策等下钻页；界面上不再有显式返回箭头。

### 3.6 v0.2.0 全源接入改动地图

| 文件/模块 | 改动 | 影响 / 注意 |
|---|---|---|
| `core/network/model/Models.kt` | `QuakeSource` 从 11 扩到 50+，新增 `SourceCategory`(INFO/EEW/TSUNAMI)、`defaultEnabled`、`aggregateOnly`；新增 `TsunamiAlert`/`TsunamiAreaInfo` 模型 | 扩展枚举后两个穷举 `when`（WolfxRemoteDataSource / EarthquakeRepository.refreshSource）已改 `else` 兜底 |
| `core/network/AggregateParser.kt`（新增） | 两个 API 的帧/快照统一解析成领域模型；繁简海啸等级归一；时间兼容毫秒戳/斜杠/ISO/空格格式 | 纯函数，用两个 API 实测真实帧单测覆盖 |
| `core/network/AggregateSocketClient.kt`（新增） | 通用 WS 客户端：单连接、30s 心跳、指数退避、可选重连动态 endpoint（主备站切换） | 关闭码 4403/1008 拉长退避防爆 IP |
| `core/network/AggregateRemoteDataSource.kt`（新增） | 组装 CAPQHT + WHEWS 两条 WS，暴露 events/连接状态 Flow；WHEWS 连续失败 3 次切备用站；启动快照 `/v3/all` | 两条长连收全部源 |
| `core/data/EarthquakeDeduplicator.kt`（新增） | 跨源去重纯函数：时空聚类 + 择优代表 + 返回被合并 id | 距用 Haversine(asin)，时间窗/距离/震级差可调 |
| `core/data/AggregateAlertBus.kt`（新增） | core 层单例总线：EEW/海啸事件 + 连接状态，解耦生产者(core:data)与消费者(feature) | 类似 EewCenter，主进程单例 |
| `core/data/AggregateRepository.kt`（新增） | 订阅聚合帧：情报攒批落库(去重)、EEW 发总线+落库、海啸发总线；启动拉快照；设置变化同步启用源 | 批量写库减少重组 |
| `core/database/UserPreferences.kt` | DEFAULT_SOURCES 增补聚合源；新增 v0.2.0 一次性迁移 `migrateNewSourcesOnceV020` | 老用户升级自动开启核心情报/预警/海啸源，可关 |
| `core/database/QuakeDatabase.kt` | DAO 加 `deleteByIds`（去重删旧代表） | 表结构未变，无需迁移版本 |
| `feature/tsunami/`（新增模块） | 海啸预警页：ViewModel 订阅总线、按 eventId 覆盖、级别配色卡片、空状态 | 模块地图 + settings.gradle + app 依赖已登记 |
| `app/TsunamiBanner.kt`（新增） | 全局海啸横幅，活跃预警时任意页可见，点击进入海啸页 | 挂在 QuakeSenseApp 顶部 |
| `feature/settings/SourceManagerScreen.kt`（新增） | 多源管理页：分类分组、搜索、逐源开关、连接状态 | 设置页数据源区块改为入口按钮 |
| `feature/eew/EewService.kt` | 订阅 AggregateAlertBus.eew 并入弹窗；跳过 JMA_EEW 避免与 Wolfx 通道重复 | 沿用现有去重表/阈值/免打扰 |
| `app/AppContainer.kt` / `QuakeApp.kt` | 组装并启动聚合仓储（随进程常驻） | 两条 WS + 30s 心跳，远比逐源轮询省电 |
| `app/QuakeMonitorApp.kt` | 加 TSUNAMI / SOURCE_MANAGER 路由；bottomTabForRoute 映射 SOURCE_MANAGER→设置 | 底栏仍 5 栏不变 |

### v0.2.1 预警音效/震动模块（新增）

| 文件 | 作用 | 改动影响面 |
| --- | --- | --- |
| `core/common/AlertSoundType.kt` | 音效类型枚举：JAPAN_EEW(默认)/SIREN/BEEP/SYSTEM_ALARM/NONE；`fromKey` 容错回退到 JAPAN_EEW | 改枚举值会影响 DataStore 存储值与 UI 选项 |
| `core/common/AlertVibrationPattern.kt` | 震动节奏枚举：SHORT/LONG/SOS，含 `pattern` | 模式只存意图，实际震动在 feature:eew |
| `core/database/UserPreferences.kt` | UserSettings 加 4 个音效/震动字段 + Key + setter + JSON 导入导出 | 默认值改动影响新用户；旧值自动兼容 |
| `feature/eew/AlertEffectPlan.kt` | 纯函数：按设置生成「怎么响/怎么震」计划，无 Android API，可单测 | 决策与执行分离，改这里需同步单测 |
| `feature/eew/AlertEffects.kt` | 执行器：MediaPlayer 播放 raw 资源(alarm流)、ToneGenerator 蜂鸣、系统铃声、Vibrator；含去重与失败兜底 | 播放失败被吞掉，绝不影响全屏弹窗主流程 |
| `feature/eew/res/raw/eew_japan.mp3` / `eew_siren.mp3` | 随包内置的真实预警音频（MIT 开源项目采集），离线可用 | 替换/新增音频只需换文件 + AlertEffects 的 when 分支 |
| `feature/eew/DemoAlert.kt` | 模拟预警：构造演示 EewAlert + 触发弹窗/音效/震动，供设置页试听 | 不联网、不写库、不进历史 |
| `feature/eew/EewService.kt` | 真实预警弹窗时同步调 `AlertEffects.play` | 与模拟按钮共用效果引擎，靠 eventId 去重 |
| `feature/settings/SettingsScreen.kt` / `SettingsViewModel.kt` | 设置页「提醒方式」区块 + 模拟按钮；ViewModel 补 4 个 setter | 音效/震动开关受 EEW 总开关联动禁用 |
| `app/QuakeMonitorApp.kt` | SettingsRoute 接线 `onSimulateAlert = DemoAlert.trigger(context, vm.settings.value)` | 之前缺此参数导致编译不过，v0.2.1 补齐 |

### v0.2.2 语音播报 / 紧急增强模块（新增）

| 文件 | 作用 | 改动影响面 |
| --- | --- | --- |
| `feature/eew/VoiceScript.kt` | 纯函数：EewAlert + 关注区域 → 中文播报文案（震级/震度/位置/S 波到时），无 Android API 可单测 | 改文案或到时算法需同步 `VoiceScriptTest` |
| `feature/eew/VoiceAnnouncer.kt` | 系统 TextToSpeech 执行器：中文检测、alarm 流、异步初始化待播队列、失败静默降级 | 无中文语音包的设备自动只响警报音 |
| `feature/eew/EmergencyEffects.kt` | 紧急预警亮屏（WakeLock 30s）+ 闹钟音量临时拉满（60s 恢复）+ 发兜底广播 | 只对 isWarning 生效；全程 runCatching 不影响弹窗 |
| `feature/eew/EmergencyAccessibilityService.kt` | 可选无障碍服务：只收一条应用内广播，兜底再执行一次亮屏/增音 | 不读屏、不代点、不采集；用户可随时关闭 |
| `core/common/AccessibilityHelper.kt` | 查询无障碍服务是否已启用 + 跳转系统设置；服务类名常量集中于此 | 设置页无需依赖 feature:eew |
| `app/src/main/res/xml/accessibility_service_config.xml` | 无障碍服务声明：eventTypes=typeWindowStateChanged、feedbackGeneric | 与 Manifest 的 meta-data 引用必须一致 |
| `core/database/UserPreferences.kt` | 加 `alertVoiceEnabled` / `emergencyScreenWakeEnabled` 字段、Key、setter、JSON 导入导出 | 默认值 true；旧版本导入自动兼容 |
| `feature/settings/SettingsScreen.kt` | 「提醒方式」加语音播报、紧急增强、无障碍入口与状态 | 开关受 EEW 总开关联动禁用 |

**音效播放通道**：真实音频走 `USAGE_ALARM`（静音键/媒体音量下调也响）；蜂鸣走 `STREAM_ALARM`；系统铃声走系统默认闹钟；TTS 走 alarm 流。全部做过失败兜底，任一失败都不阻断全屏弹窗。

**紧急增强触发链**：`AlertEffects.play` → `EmergencyEffects.boost`（亮屏 + 音量拉满 + 发广播）→ 若用户已授权无障碍，`EmergencyAccessibilityService` 收到广播再兜底执行一次（不再发广播，避免循环）。

### v0.2.3 离线中文语音模块（新增）

| 文件 | 作用 | 改动影响面 |
| --- | --- | --- |
| `feature/eew/VoiceScript.kt` | 新增 `buildSegments` 纯函数：EewAlert → 片段 key 列表；含中文整数读法 `numberSegments`、震级/震度读法、预设城市最长匹配 | 改读法或匹配需同步 `VoiceScriptTest` |
| `feature/eew/OfflineVoicePlayer.kt` | MediaPlayer 顺序播放片段 key（alarm 流、IO 线程、CountDownLatch 等自然播完、generation 取消旧播报） | 片段资源缺失会跳过并记日志，不阻断主流程 |
| `feature/eew/VoiceAnnouncer.kt` | 入口改为 `speakAlert`：离线优先，系统 TTS 降为极端兜底 | 设备无中文语音包也照常播报 |
| `feature/eew/res/raw/v_*.mp3` | 113 段随包内置中文语音（14 固定语句 + 13 数字 + 86 城市名），edge-tts 预生成、压缩为单声道 32kbps | 新增城市需同步 PRESET_CITIES 并补对应片段；改音色需重新生成全部片段 |

**语音播报链**：`AlertEffects.play` → 停警报音 → `VoiceAnnouncer.speakAlert` → `VoiceScript.buildSegments` 生成 key 序列 → `OfflineVoicePlayer` 顺序拼接播放。片段与 `WatchArea.PRESET_CITIES` 下标一一对应（`pN`），改城市列表顺序会导致地名读错，需重新生成片段。

### v0.2.4 地图波前 / 持续在线 / 性能（新增）

| 文件 | 作用 | 改动影响面 |
| --- | --- | --- |
| `core/common/SeismicWave.kt` | 纯函数：P 6.0 / S 3.5 km/s 波速、半径、到达秒数、大圆距离、等时圈点列 | 改波速或几何需同步 `SeismicWaveTest` |
| `core/common/BatteryOptimizationHelper.kt` | 电池优化白名单状态检测、请求忽略、跳转系统设置 | 仅设置页调用，失败回退到系统设置列表 |
| `feature/map/WaveFrontOverlay.kt` | osmdroid Overlay：按「当前时间 - 发震时刻」现算 P/S 双色波前圈与到用户位置到时气泡 | 每秒只 `mapView.invalidate()`，不触发 Compose 重组 |
| `feature/map/QuakeMapView.kt` | 震中层与定位层拆为两个 Overlay（定位层 `UserLocationOverlay` 子类）；挂载 `WaveFrontOverlay` | 重新定位只更新 1 个定位点，不重建震中 Marker |
| `feature/map/MapRoute.kt` | 修复地图容器 `fillMaxSize()`→`weight(1f)`；新增 `WaveFrontToggle`；波前震中优先级 selected > focused > 最新 | 时间条/定位条固定顶部，地图只在剩余空间渲染 |
| `feature/map/ServerClock.kt` | `ClockState.tick` 每秒自增，仅驱动波前重绘 | 不影响时间字符串格式 |
| `feature/map/MapViewModel.kt` | `uiState` 加 `distinctUntilChanged` | Room 重吐同数据不再重建 Marker |
| `core/network/AggregateSocketClient.kt` / `EewSocketClient.kt` | 新增 `reconnectNow()`：无连接时取消退避立即重连 | 已有健康连接不受影响 |
| `core/network/AggregateRemoteDataSource.kt` / `core/data/AggregateRepository.kt` | 新增 `reconnectNow()` 透传 + 补快照；flush 间隔 800→1200ms | 预警仍走 `AggregateAlertBus` 实时总线 |
| `core/data/AggregateKeepAlive.kt` | 单例重连桥，解耦后台服务与 AppContainer | 主进程内使用 |
| `app/KeepAliveReceiver.kt` | 开机/升级/网络恢复广播：拉起预警服务 + 触发聚合重连 | 仅 `eewEnabled` 为真时拉起服务 |
| `app/QuakeApp.kt` | 注册 `AggregateKeepAlive`；冷启按 `eewEnabled` 自动恢复 `EewService` | 默认 `eewEnabled=true` |
| `feature/eew/EewService.kt` | 60 秒连接看门狗：RECONNECTING/STOPPED 时加速重连并巡检聚合连接 | scope 取消时自动停止 |
| `app/AndroidManifest.xml` | `RECEIVE_BOOT_COMPLETED` 权限 + `KeepAliveReceiver` 声明 | 静态广播豁免清单 |

**持续在线链路**：`QuakeApp.onCreate`（冷启恢复服务 + 注册重连桥）／`KeepAliveReceiver`（开机、升级、网络恢复）→ `EewService.start` 前台服务 + `EewSocketClient` / `AggregateSocketClient`（30s ping + 指数退避 + `reconnectNow` 立即重连）→ 服务内 60s 看门狗兜底；设置页引导关闭电池优化以避开 Doze 冻结。

**数据源边界**：情报源进列表/地图/详情/统计，预警源进全屏弹窗，海啸源进海啸页，三者靠 `SourceCategory` 分流，互不串扰。
两个 API 的字段/时间/等级差异全部在 `AggregateParser` 内归一，上层只见统一领域模型。

---

## 4. 震度模型：两套体系不能混算

这是本项目最容易写错的地方，单独说明。

| | 中国地震台网 | 日本气象厅 |
|---|---|---|
| 名称 | 烈度 | 震度 |
| 取值范围 | Ⅰ~Ⅻ 度（接口给数字字符串 `"5"`） | 1~7，5/6 分强弱（`"5-"` `"5+"`） |
| 时区 | UTC+8 | UTC+9 |

`SeismicIntensity` 的设计：

```kotlin
data class SeismicIntensity(
    val raw: String,       // 原始值，展示和排查问题都用它
    val level: Int,        // 归一化：CENC 1..12，JMA 1..9，0 = 不明
    val scale: IntensityScale,  // CENC / JMA，决定"度"还是"震度"
) {
    val tier: Int  // 0..6 视觉档位，只用于配色和通知阈值
}
```

**为什么需要 `tier`**：直接比较 `level` 会出错 —— JMA 的 5 和 CENC 的 5 完全不是一个强度。
`tier` 把两者都压到 0~6 共 7 档（微/轻/中/强/甚强/剧烈/不明），只用于「配色」和「通知阈值」这两个场景，
**不用来做跨源的强度排序**。

改这部分逻辑时务必同步 `SeismicIntensityTest`，里面每个断言都对应一个真实接口的边界值。

---

## 5. 时区：三个来源三种格式

| 接口 | 时区 | 格式示例 | 解析函数 |
|---|---|---|---|
| `cenc_eqlist` / `cenc_eew` | UTC+8 | `2026-11-24 15:45:48` | `TimeFormats.parseCenc()` |
| `jma_eqlist` / `jma_eew` | UTC+9 | `2026/11/24 15:45` | `TimeFormats.parseJma()` |
| `jma_earthquake_detail` | UTC | `2026-11-24T06:45:00Z` | `TimeFormats.parseIso()` |

所有解析结果统一成 `java.time.Instant`（绝对时刻），展示时再用设备本地时区格式化。
**不要在数据层做时区转换**，只存 Instant，避免"日本时间被当成中国时间"这种错。

`TimeFormatsTest` 里有一条专门的测试：同一时刻用 JST 和 CST 两种写法解析，结果必须相等。

---

## 6. WebSocket 与重连策略

`EewSocketClient` 的约定：

- 端点 `wss://ws-api.wolfx.jp/all_eew`（聚合通道，一次连接收所有预警源）
- 服务端每 1 分钟发 `heartbeat`，客户端收到 `heartbeat` / `pong` 直接丢弃，不往业务层送
- 断线重连：1s → 2s → 4s → 8s → 16s → 30s 封顶，连上后重置计数
- 同时只保留一条连接（`webSocket` 字段），重连前先关旧的

**为什么不自己写心跳**：OkHttp 的 `pingInterval(30s)` 更底层也更可靠，应用层不需要再发 `ping`。

**为什么必须走前台服务**：Android 8+ 后台普通 Service 会被系统回收，而地震预警恰恰要求"后台持续运行"。
代价是必须常驻一条通知，且 Android 14+ 要声明 `foregroundServiceType="dataSync"`。

---

## 7. 应用内更新链路

**总体思路：没有后端服务器，靠「静态 JSON 清单 + GitHub Release 直链」实现更新。**
清单几十 KB，安装包十几 MB —— 查更新只读清单，确认有新版才下载安装包，省流量。

```
                    ┌────────────── 发布侧（tag 触发 CI）──────────────┐
  git push v0.0.2 ──► 单测/lint ──► 校验 versionCode 严格递增（防倒挂）
                     ──► aapt2 读 APK 版本 + 签名出包 ──► 创建 Release
                     ──► gen_update_json.py 写清单 ──► 回写 main（Pages 自动部署）
                    └───────────────────────────────────────────────────┘

                    ┌────────────── 客户端 ────────────────────────────┐
  启动 / 手动点检查
      │
      ▼
  UpdateUrls.resolveManifestUrl(档位, BuildConfig Pages, BuildConfig raw, 自定义) ← 三档更新源
      │
      ▼
  UpdateChecker ── GET update.json（no-cache + 时间戳）
      │
      ▼
  UpdateRules.evaluate(manifest, currentVersionCode)   ← 纯函数，可单测
      ├─ versionCode 更高 → Available(mandatory?)
      ├─ 相同或更低      → UpToDate
      └─ 数据不完整      → Failed
      │
      ▼
  UpdateManager（StateFlow 状态机）
      ├─ Downloading  → ApkDownloader
      │     ├─ UpdateUrls.resolveProxyPrefix(档位, 自定义前缀) + applyProxy  ← 可选国内加速
      │     ├─ 下载循环每批 ensureActive()                     ← 响应协程取消
      │     └─ ApkVerifier：大小快筛 + SHA-256 双重校验
      ├─ ReadyToInstall → ApkInstaller（FileProvider + ACTION_VIEW）
      └─ NeedsInstallPermission → 引导去系统设置授权
      └───────────────────────────────────────────────────────┘
```

设计要点：

- **三档更新源**（[UpdateUrls.resolveManifestUrl]）：GitHub 直连（Pages 清单 + Release 直链）/
  GHPROXY 加速（`gh-proxy.com` 前缀包住 raw 清单与 Release 下载；gh-proxy 不支持 `*.github.io`，
  所以清单走 raw.githubusercontent.com；检查失败自动回退直连重试一次）/ 自定义（用户填的清单地址优先，
  非法或留空回退内置 Pages）。
- **下载加速前缀**（[UpdateUrls.resolveProxyPrefix] + [UpdateUrls.applyProxy]）：直连为空、GHPROXY
  用内置 `https://gh-proxy.com/`、自定义用用户填的前缀；下载 APK 时才拼到官方直链前；清单里的
  `apkUrl` 始终是官方直链，所以换代理不影响清单。前缀为空即直连，非法协议（file/javascript）被忽略。
- **双重校验**（[ApkVerifier]）：先比对大小（误差 >1% 判失败，挡住"下到 404 网页当 APK"），
  再校验 SHA-256（挡住大小碰巧相同的损坏/篡改包）。任一不过就删包重下。
- **协程取消**：OkHttp 的阻塞 `read()` 不响应取消，下载循环每读一批就 `ensureActive()`，
  用户退后台时不白下、也不留半截文件。
- **下载到 filesDir** 而非 cacheDir：1GB 低端机存储吃紧时系统会清 cache，filesDir 不会被回收，
  避免"下完还没装就被清掉"。FileProvider 的 `file_paths.xml` 已同步声明该目录。
- **状态机在 core 层**，UI 只消费 `StateFlow`；跳过版本记忆存 DataStore，避免反复弹框。
- **清单托管在 GitHub Pages**：`docs/update.json` 随 main 分支由 Pages 发布成
  `https://<owner>.github.io/<repo>/update.json`，比 raw 地址短、像正式接口；首次需在仓库
  Settings → Pages 把 Source 设为 `main` / `docs`。回写清单后 Pages 自动重新部署（有几十秒到几分钟延迟）。
- **版本递增卡点在 CI**：`release.yml` 会比对 main 分支现有 `docs/update.json` 的 versionCode，
  新值必须严格更大才发版。这条杜绝了「版本倒挂」——线上清单版本 ≥ 手机版本时，
  检查更新永远显示"已是最新"，是最难排查的更新失效原因。
- **aapt2 交叉校验**：`gen_update_json.py` 从 APK 读出真实版本号与 gradle 参数比对，
  防止打错包；更新说明优先取两次 tag 之间的 git 提交标题，读不到才回退 CHANGELOG.md。
- update.json 是 App 与 CI 的**契约**，改字段要三处同步（见 README 第 3 节）。

---

## 8. 新增一个 feature 的完整步骤

> 已完成的 `feature/map`（震中地图）就是这套流程的现成范例：它额外接入了外部库 osmdroid，
> 通过 `MapConfig` 集中配置、`QuakeMapView` 用 `AndroidView` 桥接，feature 之间仍只靠导航参数通信。
> 细节见 `docs/MAP.md`。

以"津波预警页"为例：

1. `settings.gradle.kts` 加 `include(":feature:tsunami")`
2. 复制 `feature/detail/build.gradle.kts`，改 `namespace`
3. 写 `TsunamiViewModel`（构造器注入 `EarthquakeRepository`）
4. 写 `TsunamiScreen`（无状态）+ `TsunamiRoute`（接 ViewModel）
5. `app/build.gradle.kts` 加 `implementation(project(":feature:tsunami"))`
6. `QuakeSenseApp.kt` 加 `composable(Route.TSUNAMI) { ... }`，用 `viewModelFactory` 创建 VM
7. `README.md` 目录地图 + `docs/ARCHITECTURE.md` 依赖图同步更新

**不需要改的地方**：`AppContainer`（除非要新依赖）、`core` 下任何模块（Repository 已有 `fetchTsunami()`）。

---

## 9. 常见坑速查

| 现象 | 原因 | 解法 |
|---|---|---|
| 列表显示「数据格式异常」 | Retrofit 只有 kotlinx-serialization 转换器，把接口返回的对象 JSON 当字符串字面量解码抛异常 | `NetworkFactory` 必须先装 `ScalarsConverterFactory` 再装 kotlinx 转换器（顺序关键）；见 `RetrofitStringParsingTest` |
| `Manifest merger failed` | 某模块 `minSdk` 与其他不一致 | 全部模块统一改 |
| 老用户升级后打开闪退 | 改了 Room 表结构没写迁移 | 加 migration，或内测期用 `fallbackToDestructiveMigration` |
| 列表刷新后变空的 | ViewModel 直接把网络结果覆盖了缓存 Flow | 只写库，UI 只读库 |
| 通知不弹 | Android 13+ 没申请 POST_NOTIFICATIONS | `MainActivity.askNotificationPermissionIfNeeded()` |
| 更新下载后装不上 | 没授权"安装未知应用" | `ApkInstaller.canInstallPackages()` 返回 false 时引导授权 |
| 检查更新永远显示"已是最新" | 版本倒挂：线上清单 versionCode ≤ 手机里的 | CI 的"严格递增"卡点会拒绝这类发版；手动改清单时也要保证递增 |
| 下载到一半进度卡住/下到网页 | CDN 返回 404 或断流 | `ApkVerifier` 大小 + SHA-256 双重校验会删包报错，不会装坏包 |
| 国内 GitHub 下载慢/失败 | 直连 objects.githubusercontent.com 不通 | 设置 → 更新源设置 切到「GHPROXY 加速」档，或在「自定义」填 `https://gh-proxy.com/` |
| 日本地震时间差了 1 小时 | 用了 `parseCenc` 解析 JMA 数据 | 按来源选解析函数 |
| 震度显示 `5` 而不是 `5弱` | 用了 `level` 而不是 `shortLabel` | 展示统一走 `displayName` / `shortLabel` |
| debug 包装不上（已有 release 版） | applicationId 后缀不同 | 先卸载旧包 |
