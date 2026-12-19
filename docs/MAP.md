# 地图功能说明（震中分布图）

本文是地图功能的「地图指引」：新增这块功能时改哪些文件、为什么这样设计、踩坑在哪。
配合 `README.md` 第 3 节的「想改东西该动哪个文件」一起看。

---

## 1. 这块功能做了什么

| 入口 | 行为 |
|---|---|
| 列表页顶栏的**定位针图标** | 进入地图总览，显示全部有坐标的震中 |
| 详情页的**「在地图中查看震中」按钮** | 进入地图并自动定位到该条震中、弹出信息卡 |

- 地图上每个震中是一个**自绘靶心圆**：颜色 = 震度档位，半径 = 震级。
- 点击标记弹出信息卡（地点 / 震级 / 深度 / 坐标 / 来源），可一键跳转完整详情。
- 断网时仍能看到**已缓存瓦片区域**和全部震中点（震中数据来自 Room，不依赖地图在线）。
- **用户位置**：蓝色同心圆标记 = 我的位置，点击不弹详情。定位方式由设置页决定：
  - **系统定位（默认）**：安卓原生 `LocationManager`（GPS + 网络）取精确定位，米级精度，需运行时授权；
  - **IP 粗略定位**：`geoip.php` 按出口 IP 反查，城市级精度（VPN 下会定位到出口 IP 所在地）；
  - 状态条如实标注来源与精度半径；系统定位失败（超时/无 fix）自动降级 IP，权限/开关问题给一键授权引导。
- **标准时间条**（v0.0.6）：地图页顶部显示北京时间(CST)/日本时间(JST)，点一下可重新校准。数据来自 `ntp.json`，服务器校准后本地走秒。

---

## 2. 模块结构（改代码先对照这里）

```
feature/map/
├── build.gradle.kts        依赖 osmdroid；命名空间 com.zhenzhi.quakesense.feature.map
└── src/main/java/.../feature/map/
    ├── MapConfig.kt        ★ osmdroid 全局配置：UA + 瓦片缓存目录 + 线程/缓存上限（必须在 new MapView 前调用）
    ├── AmapTileSource.kt   ★ 高德矢量瓦片源（境内可加载；替代默认 OSM）
    ├── CoordTransform.kt   ★ WGS84 → GCJ-02 坐标转换（上图前必调，防震中偏移）
    ├── MapViewModel.kt     ★ 唯一状态源：地震列表 + 用户位置（经 Repository），持有 ServerClock
    ├── ServerClock.kt      ★ 标准时钟：服务器校准 + 本地走秒，独立 StateFlow 每秒 tick
    ├── QuakeMapView.kt     ★ Compose ↔ osmdroid 桥接：AndroidView 包 MapView，管理 Marker/Overlay
    ├── QuakeMarker.kt      自绘震中标记 + 用户位置蓝点（带 Bitmap LruCache）
    └── MapRoute.kt         页面脚手架 + 信息卡 BottomSheet + 标准时间条（无状态 Screen 便于 Preview/测试）
```

各文件职责边界：

- **MapConfig**：只管 osmdroid 的全局设置，调用一次即可，幂等。按设备分级收紧缓存与线程。
- **AmapTileSource / CoordTransform**：高德瓦片 URL 拼装、坐标系换算。纯逻辑，可单测。
- **MapViewModel**：不碰 View/地图 API，只输出 `MapUiState` 与 `userLocation`。feature 不许直接依赖 Retrofit/Room。
- **ServerClock**：标准时间独立状态，不并入 `MapUiState`——否则每秒 tick 会触发地图重组、 Marker 重建（v0.0.5 卡顿优化的硬边界）。
- **QuakeMapView**：唯一认识 `org.osmdroid.*` 的地方。Compose 持有状态，这里只负责把状态翻译成地图 Overlay。
- **MapRoute / MapScreen**：纯 Compose UI。时间条单独 collect 时钟 state；Marker 点击通过回调把「选中了谁」交回上层，地图 View 本身不存业务状态。

---

## 3. 技术决策：osmdroid 引擎 + 高德瓦片源

**引擎选 osmdroid，瓦片源选高德**——两者分开决策：

| 维度 | osmdroid（引擎，选用） | 高德/Google Maps SDK（整套换掉） |
|---|---|---|
| API Key | ❌ 不需要 | ✅ 必须申请，绑定包名/签名 |
| 包体积 | 小（无 Google Play Services） | 大，低配 1GB 机压力大 |
| Compose 集成 | `AndroidView` 桥接，简单 | 同样需桥接，但 SDK 更重 |
| 离线缓存 | 瓦片缓存在应用 cacheDir | 受限或需额外配置 |

> osmdroid 项目已归档（最后稳定版 6.1.20），但 API 稳定、无 Key 依赖、bug 不再变动，
> 对「低配 + 无密钥」诉求反而是优点。

**瓦片源从 OSM 换成高德**（v0.0.5）：

| 瓦片源 | 境内核实 | 结论 |
|---|---|---|
| OpenStreetMap `tile.openstreetmap.org` | 连接被重置（HTTP 000） | ❌ 地图永远加载不出来（v0.0.4 的 bug） |
| 高德 `webrd0{1-4}.is.autonavi.com` | 直连 200，正常 PNG | ✅ 选用，免费、无需 Key |
| 腾讯 `rt0.map.gtimg.com` | 200 但返回 169B 占位图 | ❌ 低缩放级别无数据 |

⚠️ **换高德必须做坐标转换**：高德瓦片是 GCJ-02，Wolfx 原始经纬度是 WGS84。
若直接上图，震中会整体偏移约 300~600 米。所有坐标上图前经 `CoordTransform.wgs84ToGcj02()` 转换；
境外坐标（如 JMA 日本数据）原样返回，不施加无意义偏移。

---

## 4. 数据流

```
Room 缓存（Repository.observeEarthquakes）
        │  MapViewModel 过滤 hasLocation
        ▼
  MapUiState.earthquakes ─────────────┐
                                      │  合并为 Overlay 列表
  Repository.resolveLocation(mode)    │  （震中标 + 定位蓝点）
        │  SYSTEM: core:location 系统定位（GPS/网络）
        │  IP:     geoip.php 粗定位
        │  → WGS84（上图前 CoordTransform 转 GCJ-02）
        ▼                             │
  MapViewModel.userLocation ──────────┤
                                      ▼
                          osmdroid MapView（AndroidView，高德瓦片）
                                      │  点击震中 Marker → onMarkerClick(quake)
                                      ▼
                          MapRoute.selected → ModalBottomSheet（信息卡）
                                      │  「查看完整详情」→ onItemClick(id) → 详情页

  Repository.fetchServerTime() → ServerClock（独立 StateFlow，每秒 tick）
                                      │  单独 collect
                                      ▼
                          MapRoute.StandardTimeBar（CST/JST 标准时间）
```

关键点：
1. **地图和列表共用同一份 Repository 数据流**，不会出现「列表有、地图没有」的不一致。
2. **标准时钟是独立状态**，时间条单独 collect，每秒 tick 不会触发地图 Marker 重建。
3. **用户位置**按设置页模式解析：系统定位失败（超时/无 fix）自动降级 IP；权限/开关问题返回错误码由 UI 弹引导；两者都失败时保持 null，地图只显示震中，主功能不受影响。

---

## 5. 常见改动 & 坑位

| 想改什么 | 改哪里 | 注意 |
|---|---|---|
| 默认视野 / 缩放级别 | `QuakeMapView` 的 `DEFAULT_LAT/LON/ZOOM` | 中心定在中国东部~日本，覆盖 CENC+JMA 两个源 |
| 震中标记样式 | `QuakeMarker.create()` | 颜色来自 `designsystem.intensityColor(tier)`，改色只改 `Theme.kt`；Bitmap 有 LruCache |
| 信息卡内容 | `MapRoute.QuakeInfoSheet()` | 文案走 Formatters / TimeFormats，别自己拼时间；显示的坐标是原始 WGS84 |
| 标记数量上限 | `QuakeMapView` 的 `maxMarkers` | 低配 120 / 正常 200；地图点太多会卡，别放大 |
| 换瓦片源 | `AmapTileSource` 的 baseUrl / `getTileURLString` | ⚠️ 换源务必确认坐标系：高德/腾讯是 GCJ-02（已有 CoordTransform），OSM/天地图是 WGS84（需去掉转换） |
| 缓存位置 / UA / 线程 | `MapConfig.configure()` | 必须在 `MapView` 构造前调用；UA 不能是默认值否则瓦片服务可能 403 |
| 用户位置标记样式 | `QuakeMarker.createUserLocation()` | 蓝色同心圆，区别于震中靶心；snippet 固定前缀 `USER_MARKER_SNIPPET`，点击跳过 |
| 用户位置数据来源 | `Repository.resolveLocation(mode)` → `core:location` 或 `geoip.php` | SYSTEM 走 `SystemLocationProvider`（GPS/网络，无 GMS 依赖），IP 走 geoip；两者都是 WGS84，上图前过 CoordTransform |
| 定位模式开关 | `UserPreferences.locationMode` | 设置页「地图定位」切换；默认 SYSTEM；`MapViewModel` 每次进页面读一次 |
| 定位权限申请 | `MapRoute` 的 `permissionLauncher` | 仅 SYSTEM 模式且无权限时弹；拒绝不崩，Repository 返回 PERMISSION_DENIED 由状态条引导 |
| 定位状态条 | `MapRoute.LocationStatusStrip()` | 显示来源/精度/降级原因，附「重新定位」或「去授权」按钮 |
| 标准时间校准间隔 / 走秒 | `ServerClock` | 校准走 ntp.json，之后本地走秒不联网；tick 状态独立，别并入 MapUiState |
| 标准时间条样式 | `MapRoute.StandardTimeBar()` | 点一下重新校准；定位精度改由状态条如实标注，时间条不再写死 |

**踩过的坑**：

1. **配置顺序**：`MapConfig.configure()` 一定要在 `remember { MapView(context) }` 之前。
   osmdroid 在构造 MapView 时会读 Configuration，晚配置会导致缓存目录不生效。
2. **重复叠加 Marker**：每次数据变化都先 `mapView.overlays` 移除旧 overlay 再加新的，
   否则多次进入地图页会看到标记重叠、越点越多。
3. **详情页跳转反复弹卡**：`focusedQuakeId` 用 `lastFocused` 去重，
   因为数据刷新会让 `earthquakes` 重吐一次，不去重会重复调用 `onMarkerClick`。
4. **低配内存**：瓦片放内部 `cacheDir` 由系统 LRU 回收，不占用 App 堆内存，
   和 `QuakeApp.onTrimMemory()` 的缓存回收策略互不干扰（回收的是地震数据 Room 缓存，不是瓦片）。
   v0.0.5 起额外收紧：内存瓦片缓存 200/400 张、磁盘上限 32/64MB、下载线程 2/1。
5. **OSM 在境内不可用**：`tile.openstreetmap.org` 连接被重置，v0.0.4 的地图是空白的。
   v0.0.5 换高德源解决。
6. **坐标系转换**：高德是 GCJ-02，Wolfx 是 WGS84，上图前必须 `CoordTransform.wgs84ToGcj02()`，
   否则震中偏移约 300~600m。境外点（JMA）原样返回。测试见 `CoordTransformTest`。
7. **卡顿主因**：v0.0.4 每次数据刷新都在主线程给每条记录新建 Bitmap（最多 500 张）。
   v0.0.5 改为：数量封顶（120/200）+ Bitmap LruCache + 后台线程生成。
8. **时钟不能污染地图 state**（v0.0.6）：标准时钟若并入 `MapUiState`，每秒 tick 会让 `QuakeMapView`
   的 `LaunchedEffect(earthquakes)` 因为外层重组而反复执行、重建 Marker，重新引入卡顿。
   所以时钟用独立 `ServerClock` StateFlow，时间条单独 collect。
9. **定位精度措辞**：状态条按 `UserLocation.source` 显示——系统定位标「GPS/网络精确定位 ±N 米」，
   IP 定位标「IP 粗略定位」；降级时明确告知。不能让用户把 IP 定位误当 GPS（安全类 App 的诚实性）。
10. **系统定位只取一次**：`SystemLocationProvider` 用 lastKnown（1 分钟内）+ 单次 requestLocationUpdates，
    拿到足够精度的 fix 或 8 秒超时即移除监听；页面离开也移除，杜绝后台耗电。FusedLocationProvider 依赖 GMS，国内机型不可用，故直接用 LocationManager。

---

## 6. 权限

- `INTERNET` / `ACCESS_NETWORK_STATE`：拉取 Wolfx API 与高德瓦片。
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`：在 `core:location` 的 manifest 声明，仅 SYSTEM 模式运行时申请。
  用户拒绝也不崩——Repository 返回 PERMISSION_DENIED，状态条给「去授权」引导；不想授权可在设置页切到 IP 模式。
- **不需要** `WRITE_EXTERNAL_STORAGE`：瓦片缓存放应用私有 `cacheDir`，规避了 Android 10+ 存储权限限制。

---

## 7. 与其他模块的依赖

```
feature/map ──► core:data（Repository）
            ──► core:common（格式化、震度）
            ──► core:designsystem（色阶、图标、组件）
            ──► osmdroid-android（外部）

app ──► feature:map（组装 ViewModel 工厂 + 导航）

feature/list   只多一个 onOpenMap 回调，不依赖 feature:map
feature/detail 只多一个 onOpenMap 回调，不依赖 feature:map
```

符合架构硬规则：**feature 之间不互相依赖**，跨页面跳转走导航参数（`?focus=<id>`）。
