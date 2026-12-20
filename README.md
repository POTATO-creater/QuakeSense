# 震知 QuakeSense（v0.2.0 正式版）

[![CI](https://github.com/POTATO-creater/QuakeSense/actions/workflows/ci.yml/badge.svg)](https://github.com/POTATO-creater/QuakeSense/actions/workflows/ci.yml)

> 应用名：**震知**　包名：`com.zhenzhi.quakesense`

一个 Android 端的地震信息与紧急地震速报应用。数据来自 [Wolfx Open API](https://wolfx.jp/docs/open-api)
（转发中国地震台网 CENC、日本气象厅 JMA 及四川/福建/重庆地方台网），
并接入 USGS、EMSC、中国台湾地区（ExpTech）、中国香港天文台、新西兰 GeoNet、印尼 BMKG
共 6 个**免费免鉴权**全球源，覆盖中日之外的全球地震（详见 [docs/GLOBAL-QUAKES.md](docs/GLOBAL-QUAKES.md)）。

> **免责声明**：本项目是个人学习作品，非官方应用。所有地震与预警信息仅供参考，
> **紧急情况下请以当地官方机构发布的权威信息为准**。开发者不对依赖本应用所做的任何决定承担责任。

---

## 1. 这个版本能做什么 / 不能做什么

| 能做到 | 说明 |
|---|---|
| 地震列表 | 中国地震台网 + 日本气象厅（最多各 50 条，按发震时刻倒序）；四川/福建/重庆有实时预警时也显示一条；另接入 USGS / EMSC / 中国台湾地区 / 中国香港天文台 / 新西兰 GeoNet / 印尼 BMKG 6 个免费全球源（免鉴权，详见 docs/GLOBAL-QUAKES.md）；十一个来源均可在列表筛选（按源筛选直查该源完整记录，不会因全球源条目多而被截断）；设置页关闭某源后，其缓存会被清理且列表/地图即时隐藏；支持「附近」按关注区域距离排序 |
| 历史查询 | 首页底部「历史」入口，按起止日期 + 最小震级查询 USGS 历史地震（近 7/30/90 天快捷），结果只读展示不写缓存 |
| 关注区域 | 内置 86 个预设城市（全国省会/地震多发城市/港澳台/海外主要城市），支持关键字搜索添加；列表「附近」筛选按距离排序并显示距关注点公里数 |
| 提醒规则 | 通知最低震级过滤 + 免打扰时段（支持跨午夜，紧急预警仍放行） |
| 数据导出 | 导出地震记录 CSV、备份/恢复设置为 JSON（仅本机处理，不上传） |
| 地震统计 | 首页底部「统计」入口，基于本地缓存展示近 7 天频次、震级分布、来源占比、平均/最大震级（纯自绘轻量图表） |
| 主题色 | 设置 → 外观可选 4 套强调色（红/蓝/绿/紫），明暗通用；震度色阶恒定不随主题变化 |
| 地图图例 | 地图右下角可折叠图例，说明颜色=震度、圆点大小=震级 |
| 桌面小组件 | 「最近地震」小组件显示最近 3 条地震，点击打开应用，随刷新自动更新 |
| 地震详情 | 震度/烈度、震级、深度、震中坐标、发布机构、测定状态 |
| 震中地图 | osmdroid 展示全部震中（自绘靶心标记：颜色=震度、半径=震级），点击看信息卡；可从首页底部「地图」或详情页进入并定位；无 API Key、瓦片可离线缓存 |
| 用户位置 | 地图页蓝色定位点，设置页可切换「系统定位（GPS/网络，米级精度，需授权）」或「IP 粗定位（geoip.php，城市级，免权限）」；如实标注来源与精度 |
| 标准时间 | 地图页顶部显示北京时间(CST)/日本时间(JST)，ntp.json 服务器校时 + 本地走秒，点击可重新校准 |
| 测站监测 | 首页底部「测站」入口，WebSocket 实时展示 SeisJS 测站的震度/烈度、PGA/PGV/PGD、最大震度；有震感筛选 + 搜索 + 详情弹层（详见 docs/SEISJS.md） |
| 紧急地震速报 | 后台前台服务监听 WebSocket，按震度阈值推送本地通知 + 应用内全屏告警 |
| 离线可用 | Room 缓存历史记录，断网也能看；正常机 7 天 / 1GB 低端机 3 天（自动分级） |
| 应用内更新 | 静态清单 + GitHub Release 直链；三档更新源（GitHub 直连/GHPROXY 加速/自定义）、大小+SHA-256 双重校验；仅 Wi-Fi 下载、后台静默下载（下载完仅提示安装） |
| 双通道 CI/CD | push 出 debug APK；打 tag 出签名 APK/AAB 并自动发布 Release |

| 暂不支持（v0.1 计划） | 原因 |
|---|---|
| 津波/特别情报界面 | 接口已接入数据层（`fetchTsunami` / `fetchSpecialReports`），UI 待做 |
| 开机自启、强杀保活 | 需要引导用户关闭电池优化，属体验优化项 |
| 多语言 | 资源目录已留 `zh/ja/en`，v0.0.1 只有中文文案 |
| 代码混淆 | release 暂关 minify，避免序列化在 R8 下被裁掉 |

---

## 2. 目录地图

```
QuakeSense/
├── app/                        壳工程：只做组装，不写业务
│   ├── AppContainer.kt         手动依赖注入容器（对象图全在这里）
│   ├── MainActivity.kt         唯一 Activity，挂 Compose
│   ├── QuakeSenseApp.kt      NavHost + 全局底部5栏 + 全局浮层(海啸横幅/EEW)挂载点
│   ├── UpdatePromptDialog.kt   全局更新弹窗
│   └── build.gradle.kts        签名、版本号、BuildConfig 注入
│
├── core/
│   ├── common/                 Result 封装、震度模型、时区解析、格式化
│   │   ├── ApiResult.kt
│   │   ├── SeismicIntensity.kt  ★ 中日两套震度体系的统一模型
│   │   ├── TimeFormats.kt       ★ UTC+8 / UTC+9 / ISO 三种时间解析
│   │   └── Formatters.kt
│   ├── network/                Retrofit + Wolfx API + 全球源 + WebSocket
│   │   ├── WolfxApi.kt          ★ Wolfx 接口定义（改接口先看这里）
│   │   ├── WolfxDtosParser.kt   ★ 容错解析（最重要、最易出错的文件）
│   │   ├── WolfxRemoteDataSource.kt
│   │   ├── GlobalQuakeApi.kt    ★ 全球源端点（USGS/EMSC/CWA/HKO，详见 docs/GLOBAL-QUAKES.md）
│   │   ├── GlobalQuakeParser.kt ★ 全球源容错解析（4 种格式 → Earthquake）
│   │   ├── GlobalQuakeRemoteDataSource.kt
│   │   ├── EewSocketClient.kt   WebSocket + 指数退避重连
│   │   └── model/Models.kt      ★ 领域模型（Earthquake / EewAlert / TsunamiStatus）
│   ├── database/               Room + DataStore
│   │   ├── QuakeDatabase.kt     实体、DAO、领域模型互转
│   │   ├── UserPreferences.kt   用户设置（数据源、阈值、主题、跳过版本）
│   │   └── PreferencesDataStore.kt
│   ├── data/                   Repository：唯一的数据入口
│   │   └── EarthquakeRepository.kt  ★ 离线优先策略在这里
│   ├── designsystem/           主题、震度色阶、通用组件
│   │   ├── Theme.kt             ★ 配色与震度色阶，改颜色只改这里
│   │   └── Components.kt
│   ├── location/               安卓系统定位（LocationManager，GPS+网络，无 GMS）
│   │   └── SystemLocationProvider.kt
│   ├── seisjs/                 测站监测数据域（详见 docs/SEISJS.md）
│   │   ├── StationModels.kt    ★ 测站观测模型（JMA 震度 + CSIS 烈度）
│   │   ├── StationParser.kt    ★ 容错解析 + 控制帧过滤
│   │   ├── SeisJsSocketClient.kt  测站 WebSocket + 指数退避重连
│   │   └── SeisJsRepository.kt ★ 按 UUID 聚合 + 500ms 节流 + stale 剔除
│   └── update/                 应用内更新
│       ├── UpdateManifest.kt    ★ update.json 的字段契约
│       ├── UpdateUrls.kt        纯函数：两级更新源 + 下载代理拼接
│       ├── UpdateChecker.kt     拉取 + 解析
│       ├── UpdateRules.kt       纯函数版本判定（可单测）
│       ├── ApkVerifier.kt       纯函数：大小快筛 + SHA-256 双重校验
│       ├── ApkDownloader.kt     流式下载 + 进度 + 协程取消 + 双重校验
│       ├── ApkInstaller.kt      FileProvider + 未知来源授权
│       └── UpdateManager.kt     UI 状态机
│
├── feature/
│   ├── list/                   地震列表（ViewModel + Screen）
│   ├── detail/                 地震详情
│   ├── eew/                    紧急地震速报
│   │   ├── EewService.kt       前台服务，WebSocket 常驻
│   │   ├── EewNotifier.kt      通知渠道与告警通知
│   │   ├── EewCenter.kt        服务 ↔ UI 的事件总线
│   │   └── EewAlertOverlay.kt  全屏告警浮层
│   ├── map/                    震中地图（详见 docs/MAP.md）
│   │   ├── MapConfig.kt        osmdroid 配置：UA + 瓦片缓存
│   │   ├── MapViewModel.kt     有坐标的地震列表
│   │   ├── QuakeMapView.kt     Compose ↔ osmdroid 桥接
│   │   ├── QuakeMarker.kt      自绘震中标记
│   │   └── MapRoute.kt         页面 + 信息卡
│   ├── station/                测站监测（详见 docs/SEISJS.md）
│   │   ├── StationViewModel.kt 页面可见才连接 + 筛选 + 搜索
│   │   └── StationScreen.kt    统计条 + 卡片列表 + 详情弹层
│   ├── history/                历史地震查询（USGS FDSN 时间窗）
│   ├── stats/                  地震统计（v0.1.4）
│   │   ├── QuakeStats.kt       统计聚合纯函数（近7天频次/震级分布/来源占比）
│   │   ├── StatsViewModel.kt   读本地缓存快照
│   │   └── StatsScreen.kt      自绘轻量图表
│   ├── widget/                 桌面小组件（v0.1.4）
│   │   ├── LatestQuakeWidget.kt AppWidgetProvider
│   │   └── WidgetDataHolder.kt 取数桥（app 层注册 provider）
│   └── settings/               设置页（含检查更新入口）
│
├── .github/workflows/
│   ├── ci.yml                  push/PR：单测 + Debug APK
│   └── release.yml             tag：签名出包 + 发布 + 回写 update.json
│
├── scripts/gen_update_json.py  update.json 生成器：aapt2 读版本 + git 提交生成说明
├── gradle/libs.versions.toml   ★ 所有依赖版本，只有这一处
├── gradle.properties           ★ 版本号 + GitHub 仓库信息
└── docs/
    ├── update.json             ★ App 读取的更新清单（CI 自动回写，GitHub Pages 托管）
    ├── ARCHITECTURE.md         分层设计、数据流、为什么这么分层
    ├── MAP.md                  ★ 震中地图：模块结构、坐标系、瓦片源、坑位
    ├── SEISJS.md               ★ 测站监测：模块结构、数据流、字段口径、坑位
    ├── GLOBAL-QUAKES.md        ★ 全球源：USGS/EMSC/CWA/HKO 数据流、字段口径、坑位
    ├── EARTHQUAKE-APIS.md      候选地震 API 源调研与接入评估
    ├── API-MAP.md              接口 ↔ 代码 ↔ 字段坑位 对照表（已接入的接口）
    ├── EARTHQUAKE-APIS.md       ★ 候选地震 API 源清单：USGS/EMSC/ExpTech/HKO/EQSC 等调研与接入评估
    ├── RELEASE.md              发版、签名、上架完整流程
    └── CHANGELOG.md            更新日志（CI 会读它生成 update.json 的 changelog）
```

---

## 3. 想改东西，该动哪个文件

这张表是本项目的「地图指引」，改代码前先查这里。

| 我想做的事 | 改这里 | 会影响到 |
|---|---|---|
| 改依赖版本（Kotlin/Compose/Room…） | `gradle/libs.versions.toml` | 全项目编译；改完跑一次 `./gradlew assembleDebug` |
| 加一个新的 Wolfx 接口 | `WolfxApi.kt` → `WolfxDtosParser.kt` → `WolfxRemoteDataSource.kt` | 三处都要加，否则拿不到数据；同步更新 `docs/API-MAP.md` |
| 加/改一个全球源 | `GlobalQuakeApi.kt` → `GlobalQuakeParser.kt` → `QuakeSource` 枚举 → 设置页/筛选表（详见 `docs/GLOBAL-QUAKES.md`） | 改解析先改 `GlobalQuakeParserTest.kt` 样例；震度体系不混算 |
| 接口字段变了 / 解析报错 | `WolfxDtosParser.kt` + `model/Models.kt` | `WolfxDtosParserTest.kt` 会红，按新结构改样例 |
| 改震度配色 | `core/designsystem/Theme.kt` 的 `IntensityTierColors` | 全 App 震度色（列表徽标、详情、全屏告警） |
| 改震度阈值判定逻辑 | `core/common/SeismicIntensity.kt` 的 `tierOf()` | 通知阈值、配色档位、排序；务必同步改单测 |
| 改时区/时间解析 | `core/common/TimeFormats.kt` | 列表时间、详情时间、通知时间 |
| 改列表页 UI | `feature/list/EarthquakeListScreen.kt` | 只影响列表，不动数据 |
| 改详情页字段 | `feature/detail/EarthquakeDetailScreen.kt` 的 `DetailContent` | 只影响详情页 |
| 改地图视野/标记/信息卡 | `feature/map/`（详见 `docs/MAP.md` 第 5 节） | 只影响地图页；换瓦片源注意 GCJ-02 偏移 |
| 改测站功能/字段/节流 | `core/seisjs/` + `feature/station/`（详见 `docs/SEISJS.md`） | 只影响测站页；改字段先改 Parser 与单测 |
| 改震中标记颜色 | `core/designsystem/Theme.kt` 的 `IntensityTierColors` | 列表徽标、详情、地图标记一起变（单一色阶来源） |
| 改数据库表结构 | `core/database/QuakeDatabase.kt` | **必须 version+1 并写迁移**，否则老用户升级闪退 |
| 加一个用户设置项 | `core/database/UserPreferences.kt`（Keys + UserSettings + setter）→ `feature/settings/SettingsScreen.kt` | 两处都要改，否则设置存了但不显示 |
| 改更新判定规则（强制更新等） | `core/update/UpdateRules.kt` | 应用内更新行为；`UpdateRulesTest.kt` 要同步 |
| 改更新源/代理逻辑 | `core/update/UpdateUrls.kt` + `core/update/UpdateManager.kt` + 设置页更新源区 | `UpdateUrlsTest.kt` 要同步 |
| 改下载校验逻辑 | `core/update/ApkVerifier.kt` + `ApkDownloader.kt` | `ApkVerifierTest.kt` 要同步 |
| 改 update.json 字段 | `core/update/UpdateManifest.kt` + `scripts/gen_update_json.py` + `docs/update.json` | **三处必须同步**，漏一处 App 就解析不到 |
| 改 App 名称/图标 | `app/src/main/res/values/strings.xml`、`res/mipmap-*` | 桌面显示名与图标；图标建议同时替换 `store/play-icon-512.png` |
| 改发版流程 | `.github/workflows/release.yml` | 发布产物与 update.json 回写 |
| 改最低支持 Android 版本 | 各模块 `build.gradle.kts` 的 `minSdk` | **必须全部模块一起改**，否则合并清单报错 |

---

## 4. 本地跑起来

### 环境要求

| 项 | 版本 |
|---|---|
| JDK | 17（必须，AGP 8.x 不支持 8/11） |
| Android Studio | Ladybug 2024.2.1 或更新 |
| Android SDK | compileSdk 35，minSdk 26（Android 8.0） |
| Gradle | 用仓库自带的 `./gradlew`，不要用系统 Gradle |

### 仓库地址（已配置）

owner 已设为 `POTATO-creater`，应用内更新会从 GitHub Pages
`https://POTATO-creater.github.io/QuakeSense/update.json` 拉取（清单在 main 的 `docs/` 目录）。
如果你 fork 到自己账号下，需要改这三处：

1. `gradle.properties` 的 `quakemonitor.github.owner` —— 决定 App 去哪个 Pages 查更新
2. 仓库 Settings → Pages，Source 设为 `main` / `docs`（首次启用，fork 后需重新开）
3. `docs/update.json` 的 `apkUrl` / `releaseNotesUrl`

```properties
# gradle.properties
quakemonitor.github.owner=你的GitHub用户名
quakemonitor.github.repo=QuakeSense
```

### 编译运行

```bash
git clone https://github.com/POTATO-creater/QuakeSense.git
cd QuakeSense

./gradlew testDebugUnitTest    # 跑单测（不需要设备）
./gradlew assembleDebug        # 出 debug APK
./gradlew installDebug         # 连真机/模拟器直接装
```

产物路径：`app/build/outputs/apk/debug/app-debug.apk`

### 没有 Android Studio 也能验证

```bash
# 只检查能不能编译（比 assembleDebug 快）
./gradlew :core:network:compileDebugKotlin
./gradlew :core:update:testDebugUnitTest
```

---

## 5. 发版（一句话版）

```bash
# 1. 改版本号
#    gradle.properties: app.version.code=2 / app.version.name=0.0.2
# 2. 写更新日志
#    docs/CHANGELOG.md 加一节 "## [0.0.2]"
# 3. 提交并打 tag
git commit -am "release: v0.0.2"
git tag v0.0.2
git push origin main --tags
```

push 之后 GitHub Actions 会自动：
签名出包 → 创建 Release → 生成 `docs/update.json` → 回写 main 分支 → Pages 自动重新部署。
已安装 v0.0.1 的手机会在下次启动时收到更新提示。

完整流程（含签名密钥配置、Google Play 上架清单）见 [docs/RELEASE.md](docs/RELEASE.md)。

---

## 6. 架构一句话

```
UI (Compose)  →  ViewModel  →  Repository  →  RemoteDataSource (Retrofit/WebSocket)
                                    ↘         LocalDataSource (Room / DataStore)
```

依赖方向永远单向：`feature` 只依赖 `core`，`core` 之间不允许互相反向依赖。
feature 之间**不允许**相互依赖 —— 跨页面通信走导航参数或 `EewCenter` 这类显式总线。
详细理由与扩展方式见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 7. 已知限制（诚实清单）

1. **构建已验证**：本仓库已在 JDK 17 + Android SDK 35 + Build-Tools 35 下真实执行 `assembleDebug` 并产出 APK，不是"纸面工程"。
2. **Wolfx 是第三方免费服务**：有连接频率限制，请勿高频轮询；本项目已做 6 小时节流与 WebSocket 复用。
3. **update.json 有 CDN 缓存**：GitHub Pages 约几分钟（首次部署更久），代码里已加时间戳参数绕过。
4. **debug 包与 release 包不能互相覆盖安装**：debug 的 applicationId 带 `.debug` 后缀，这是刻意设计。
5. **预警不保证送达**：网络、系统省电策略、通知权限都会影响，不能作为唯一预警手段。
6. **8.1 / 1GB 适配**：已做设备分级、去重表淘汰与系统内存回收；分支逻辑与验证方法见 [`docs/COMPATIBILITY.md`](docs/COMPATIBILITY.md)。真机行为未在本机实测（无模拟器）。

---

## 8. 数据与许可

- 地震数据：[Wolfx Project Open API](https://wolfx.jp/docs/open-api)，请遵守其使用条款
- 原始数据源：中国地震台网（CENC）、日本气象厅（JMA）、四川省/福建省/重庆市地震局（仅预警）
- 定位：安卓系统定位（`core:location`，LocationManager，GPS+网络，可选）+ Wolfx `geoip.php`（IP 粗定位，可切换/降级）
- 标准时间：Wolfx `ntp.json`（服务器时间）
- 测站数据：[Wolfx SeisJS API](https://wolfx.jp/zh/docs/seisjs-api)（`wss://seisjs.wolfx.jp/all_seis`，限合法研究与开发使用；数据仅供参考，以官方发布为准）
- 本项目代码：仅供学习使用

---

## 9. 视觉资产（全部自绘，无第三方图标库）

| 资产 | 文件 | 生成方式 |
|---|---|---|
| 桌面图标（5 档密度） | `app/src/main/res/mipmap-*/ic_launcher*.png` | `scripts/gen_icons.py`，PIL 绘制，超采样抗锯齿 |
| 自适应图标 | `mipmap-anydpi-v26/`、`mipmap-anydpi-v33/` | XML；v33 版本额外带 `monochrome` 层，支持 Android 13 主题图标 |
| 通知栏小图标 | `feature/eew/src/main/res/drawable/ic_stat_eew.xml` | 矢量，纯白剪影（状态栏只认剪影） |
| 应用内图标（17 个） | `core/designsystem/.../QuakeIcons.kt` | 手写 `ImageVector`，24×24 画布、1.9dp 描边 |
| 空态/错误插画 | `core/designsystem/.../Illustrations.kt` | Compose `Canvas` 现场绘制，跟随主题变色 |
| 商店图标 + 特色图 | `store/play-icon-512.png`、`store/feature-graphic-1024x500.png` | `scripts/gen_store_assets.py` |

**为什么不用 `material-icons-extended`**：那个包会把几千个图标打进 APK（4MB+，R8 也裁不干净），
而且凑不出"地震监测"该有的视觉语言（波形、震中靶心、震源深度）。

**图标是同一个坐标系画出来的**：启动图标的波形、顶栏 Logo、商店特色图上的折线，
用的是同一组归一化坐标，所以三处看起来是同一个东西，而不是三个相似的东西。

**改图标的顺序**：改 `QuakeIcons.kt` 里的 path → 跑 `scripts/gen_icons.py` 重出 PNG →
`scripts/gen_store_assets.py` 重出商店图。三处必须一起改，否则品牌会走形。

