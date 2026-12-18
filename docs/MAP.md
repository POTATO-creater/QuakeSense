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

---

## 2. 模块结构（改代码先对照这里）

```
feature/map/
├── build.gradle.kts        依赖 osmdroid；命名空间 com.zhenzhi.quakesense.feature.map
└── src/main/java/.../feature/map/
    ├── MapConfig.kt        ★ osmdroid 全局配置：UA + 瓦片缓存目录 + 线程/缓存上限（必须在 new MapView 前调用）
    ├── AmapTileSource.kt   ★ 高德矢量瓦片源（境内可加载；替代默认 OSM）
    ├── CoordTransform.kt   ★ WGS84 → GCJ-02 坐标转换（上图前必调，防震中偏移）
    ├── MapViewModel.kt     ★ 唯一状态源：从 Repository 取「有坐标」的地震，过滤空经纬度
    ├── QuakeMapView.kt     ★ Compose ↔ osmdroid 桥接：AndroidView 包 MapView，管理 Marker/Overlay
    ├── QuakeMarker.kt      自绘震中标记（Color 来自 designsystem 色阶，带 Bitmap LruCache）
    └── MapRoute.kt         页面脚手架 + 信息卡 BottomSheet（无状态 Screen 便于 Preview/测试）
```

各文件职责边界：

- **MapConfig**：只管 osmdroid 的全局设置，调用一次即可，幂等。按设备分级收紧缓存与线程。
- **AmapTileSource / CoordTransform**：高德瓦片 URL 拼装、坐标系换算。纯逻辑，可单测。
- **MapViewModel**：不碰 View/地图 API，只输出 `MapUiState`。feature 不许直接依赖 Retrofit/Room。
- **QuakeMapView**：唯一认识 `org.osmdroid.*` 的地方。Compose 持有状态，这里只负责把状态翻译成地图 Overlay。
- **MapRoute / MapScreen**：纯 Compose UI，Marker 点击通过回调把「选中了谁」交回上层，地图 View 本身不存业务状态。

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
  MapUiState.earthquakes
        │  LaunchedEffect → 后台线程：WGS84→GCJ02 + 自绘 Marker(带缓存)
        ▼
  osmdroid MapView（AndroidView，高德瓦片）
        │  点击 Marker → onMarkerClick(quake)
        ▼
  MapRoute.selected → ModalBottomSheet（信息卡）
        │  「查看完整详情」→ onItemClick(id) → 详情页
```

关键点：**地图和列表共用同一份 Repository 数据流**，不会出现「列表有、地图没有」的不一致。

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

---

## 6. 权限

- 只需要已有的 `INTERNET` / `ACCESS_NETWORK_STATE`。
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
