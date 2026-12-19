# API 对照表（Wolfx Open API ↔ 代码）

官方文档：<https://wolfx.jp/docs/open-api> ｜ WebSocket：<https://wolfx.jp/docs/websocket>

改动接口相关代码时，请同时更新本文档 —— 否则半年后没人知道某个字段为什么这么解析。

---

## 1. 已接入的接口

| 用途 | 接口 | 代码位置 | 状态 |
|---|---|---|---|
| 中国地震台网 地震列表 | `GET https://api.wolfx.jp/cenc_eqlist.json` | `WolfxApi.cencEqList()` → `parseCencEqList()` | 已用于列表页 |
| 日本气象厅 地震列表 | `GET https://api.wolfx.jp/jma_eqlist.json` | `WolfxApi.jmaEqList()` → `parseJmaEqList()` | 已用于列表页 |
| 中国地震台网 预警 | `GET https://api.wolfx.jp/cenc_eew.json` | `WolfxApi.cencEew()` → `parseChinaEew()` | 已接入数据层 |
| 日本气象厅 紧急地震速报 | `GET https://api.wolfx.jp/jma_eew.json` | `WolfxApi.jmaEew()` → `parseJmaEew()` | 已接入数据层 |
| 四川省地震局 预警 | `GET https://api.wolfx.jp/sc_eew.json` | `WolfxApi.scEew()` → `parseChinaEew()` | 已接入，有预警时转成一条列表记录 |
| 福建省地震局 预警 | `GET https://api.wolfx.jp/fj_eew.json` | `WolfxApi.fjEew()` → `parseChinaEew()` | 已接入，有预警时转成一条列表记录 |
| 重庆市地震局 预警 | `GET https://api.wolfx.jp/cq_eew.json` | `WolfxApi.cqEew()` → `parseChinaEew()` | 已接入，有预警时转成一条列表记录 |
| 用户粗略定位 | `GET https://api.wolfx.jp/geoip.php` | `WolfxApi.geoip()` → `parseGeoip()` | 已用于地图页，IP 粗定位非 GPS |
| 服务器标准时间 | `GET https://api.wolfx.jp/ntp.json` | `WolfxApi.serverTime()` → `parseNtp()` | 已用于地图页标准时钟 |
| 日本气象厅 津波 | `GET https://api.wolfx.jp/jma_tsunami.json` | `WolfxApi.jmaTsunami()` → `parseTsunami()` | 数据层就绪，UI 待做 |
| 日本气象厅 特别情报 | `GET https://api.wolfx.jp/jma_special_eq.json` | `WolfxApi.jmaSpecialEq()` → `parseSpecialEq()` | 数据层就绪，UI 待做 |
| 地震详细（含各地观测） | `GET https://api.wolfx.jp/jma_earthquake_detail.json` | 未接入 | v0.1 计划 |
| 聚合预警通道 | `wss://ws-api.wolfx.jp/all_eew` | `EewSocketClient` + `EewService` | 已用于后台监听 |
| USGS 全球地震列表 | `GET https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&starttime=...&endtime=...&orderby=time&limit=50&minmagnitude=4.5`（近 30 天，动态构造） | `GlobalQuakeApi.usgsQueryUrl()` → `usgsFeed()` → `parseUsgs()` | 已接入，免鉴权，默认开启（详见 `docs/GLOBAL-QUAKES.md`） |
| EMSC 全球地震列表 | `GET https://www.seismicportal.eu/fdsnws/event/1/query` | `GlobalQuakeApi.emscQuery()` → `parseEmsc()` | 已接入，免鉴权 |
| 中国台湾地区地震列表 | `GET https://api.core.exptech.dev/api/v2/eq/report` | `GlobalQuakeApi.expTechReports()` → `parseExpTech()` | 已接入，免鉴权，ExpTech 转发 |
| 中国香港天文台地震速报 | `GET https://data.weather.gov.hk/weatherAPI/opendata/earthquake.php` | `GlobalQuakeApi.hkoEarthquakes()` → `parseHko()` | 已接入，免鉴权，仅 M6+ |
| 新西兰 GeoNet 地震目录 | `GET https://api.geonet.org.nz/quake?MMI=3` | `GlobalQuakeApi.geoNetQuakes()` → `parseGeoNet()` | v0.1.2 接入，免鉴权，过滤 `quality=deleted` |
| 印尼 BMKG 有感地震 | `GET https://data.bmkg.go.id/DataMKG/TEWS/gempadirasakan.json` | `GlobalQuakeApi.bmkgQuakes()` → `parseBmkg()` | v0.1.2 接入，免鉴权，印尼语地名保留原文 |
| USGS 历史查询 | `GET https://earthquake.usgs.gov/fdsnws/event/1/query?starttime=...&endtime=...&minmagnitude=...&limit=...` | `GlobalQuakeApi.historyQueryUrl()` → `queryHistory()` → `parseUsgs()` | v0.1.2 接入，历史查询页用，结果不落库 |

---

## 2. WebSocket 约定

| 项 | 值 |
|---|---|
| 聚合端点 | `wss://ws-api.wolfx.jp/all_eew` |
| 单源端点 | `wss://ws-api.wolfx.jp/cenc_eew`、`wss://ws-api.wolfx.jp/jma_eew` 等 |
| 心跳 | 服务端每 1 分钟发 `{"type":"heartbeat",...}`，客户端丢弃即可 |
| pong | 服务端会回 `{"type":"pong"}`，同样丢弃 |
| 排除数据源 | 连接时加 `?exclude=cenc_eew,sc_eew`（v0.0.1 未使用） |
| 手动查缓存 | 发送字符串 `query_jmaeew` 等命令（v0.0.1 未使用） |

**消息的 `type` 字段决定怎么解析**：

| `type` | 解析函数 | 进入业务 |
|---|---|---|
| `jma_eew` | `parseJmaEew()` | 是 |
| `cenc_eew` | `parseChinaEew(CENC)` | 是 |
| `sc_eew` | `parseChinaEew(SC)` | 是 |
| `fj_eew` | `parseChinaEew(FJ)` | 是 |
| `cq_eew` | `parseChinaEew(CQ)` | 是 |
| `heartbeat` / `pong` | — | 丢弃 |
| 其他（eqlist/tsunami 更新） | — | v0.0.1 忽略 |

⚠️ 官方文档明确要求「**不要短时间反复连接**」，`EewSocketClient` 已实现指数退避重连，不要改成固定间隔轮询。

---

## 3. 字段坑位清单

这些是写解析时真实踩过的坑，改动解析逻辑前请逐条对照。

### 3.1 `cenc_eqlist` / `jma_eqlist`

| 坑 | 表现 | 处理方式 |
|---|---|---|
| 动态键 | 键是 `No1`~`No50`，不是数组 | `parseCencEqList` 遍历 1..50 |
| 空槽位 | 未使用的位置是 `""`（空字符串）而不是 null | `asObject()` 失败 → 跳过该条 |
| 震级非数字 | `magnitude` 可能是 `"不明"` | 保留原始字符串，展示走 `Formatters.magnitude()` |
| 坐标空串 | `latitude` 可能是 `""` | `string()` 过滤空白 → `null` |
| 坐标 0.0 | 未知震源会写 0 | `takeIf { it != 0.0 }` 转 null |
| `type` 字段 | CENC 用 `reviewed` / `automatic` | 映射成 `isReviewed`，UI 显示"自动测定" |

### 3.2 `jma_eew`（字段最多、坑最多）

| 坑 | 说明 | 处理方式 |
|---|---|---|
| `Magunitude` | **官方废弃拼写**，值与 `Magnitude` 相同 | 优先读 `Magnitude`，读不到才回退 |
| `Depth = 0` | "未知值兼容 0"，不是真的 0 公里 | `takeIf { it > 0.0 }` → null |
| `Magnitude = 0` / `1.0` | 未知值或"假定震源"固定值 | 同上，`takeIf { it > 0.0 }` |
| `MaxIntensity` | 是 `"5弱"` `"6強"` 这类字符串，不是数字 | `SeismicIntensity.fromJmaShindo()` |
| `isTraining` | **训练报**，日本气象厅定期演练 | 必须过滤，否则误报，见 `EewAlert.shouldNotify` |
| `isCancel` | **取消报** | 必须过滤 |
| `isAssumption` | 使用"假定震源要素" | v0.0.1 不特殊处理，展示时保留原样 |
| `WarnArea` | 可能序列化成**字符串**而不是数组 | `parseEewAreas()` 两种都试 |
| `WarnArea[].Time` | `HHMMSS` 格式，不明时是 `"//////"` | 原样保留，不做时间解析 |
| 时间 | `OriginTime` / `AnnouncedTime` 都是 **UTC+9** | `TimeFormats.parseJma()` |

### 3.3 `cenc_eew` / `sc_eew` / `fj_eew` / `cq_eew`

| 坑 | 说明 | 处理方式 |
|---|---|---|
| `MaxIntensity` | 中国的是**数字**（烈度），不是字符串 | `fromCencIntensity()`，能兼容 `"5"` 与 `5` |
| `Depth` | 可能是 `null` | `Double?` |
| 无 `isWarn` 字段 | 中国接口只要出报就是预警 | `isWarning = true` |
| `ReportNum` vs `Serial` | 中国用 `ReportNum`，日本用 `Serial` | 先读 `ReportNum`，回退 `Serial` |
| `EventID` 为空 | 表示当前无预警 | 返回 null |

### 3.4 `jma_tsunami`

| 坑 | 说明 |
|---|---|
| `status` 有多种值 | `uninitialized` / `unknown` / `active` / `forecast_only` / `cleared` / `expired` / `none_reported` |
| `trusted` 为 true | **不等于没有危险**，只是"与官方状态一致" |
| `validUntil` 过期 | 客户端必须自己判断，服务器不会推失效消息 |
| `areas` 为空 | **不等于安全**，可能只是没取到 |
| 波高文本 | `"10m超"`、`"巨大"` 是定性描述，`height` 可能是 null |

### 3.5 时间与时区（最容易出错）

| 接口 | 时区 | 解析函数 |
|---|---|---|
| `cenc_*` | **UTC+8** | `parseCenc()` |
| `jma_eqlist` / `jma_eew` | **UTC+9** | `parseJma()` |
| `jma_earthquake_detail` / `jma_tsunami` / `jma_special_eq` | **UTC**（RFC3339） | `parseIso()` |

`jma_tsunami` 与其他 JMA 接口的时区**不一样**，这一点官方文档很容易看漏。

---

## 4. 新增接口的步骤

1. `WolfxApi.kt` 加一个 `@GET("xxx.json") suspend fun xxx(): String`
2. 在 `core/network/model/Models.kt` 加领域模型（如果是新概念）
3. `WolfxDtosParser.kt` 加 `parseXxx(raw: String)`，**所有字段用容错扩展读取**
4. `WolfxRemoteDataSource.kt` 加 `fetchXxx()`，用 `safeCall { }` 包装
5. `EarthquakeRepository.kt` 暴露给上层
6. `WolfxDtosParserTest.kt` 加真值样例测试（至少覆盖：正常值、脏值、空值）
7. 更新本文档第 1 节的表格

**容错扩展一览**（都在 `JsonExt.kt`）：

```kotlin
obj.string("key")   // 缺失/null/空串 → null
obj.double("key")   // 转不成数字 → null
obj.int("key")
obj.bool("key")     // "true"/"1" → true
obj.obj("key")      // 不是对象 → null
obj.array("key")    // 不是数组 → null
```

---

## 5. 速率与礼仪

| 项 | 建议 |
|---|---|
| 列表接口 | 下拉刷新频率由用户控制，代码未做额外节流 |
| WebSocket | 一条连接即可，断线退避重连（1s→30s 封顶） |
| 启动刷新 | 每次进入 App 刷新一次，可接受 |
| User-Agent | 已设 `QuakeSense/0.0.1 (Android)`，方便对方识别 |
| 缓存 | 列表数据本地存 7 天，正常使用不会反复请求历史 |

如果将来用户量上来（超过几百 DAU），应该做服务端代理而不是让客户端直连 —— 免费 API 撑不住。

---

## 6. 定位 / 标准时间 / 地方源转列表（v0.0.6 新增）

### 6.1 定位（系统定位 + `geoip.php` 降级）

定位方式由设置页 `UserPreferences.locationMode` 决定，经 `Repository.resolveLocation(mode)` 统一出口：

**SYSTEM 模式（默认）——安卓系统定位**（`core:location.SystemLocationProvider`）
- 用原生 `LocationManager`（GPS + 网络），**不依赖 Google Play 服务**，国内机型可用。
- 单次定位：lastKnown（1 分钟内复用）+ 一次 requestLocationUpdates，拿到精度 ≤30m 的 fix 或 8 秒超时即停，页面离开也移除监听（省电，适配低端机）。
- 权限运行时申请（`ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION`）；拒绝返回 `ApiError.PERMISSION_DENIED`，开关关闭返回 `LOCATION_DISABLED`，UI 弹引导。
- 经纬度是 **WGS84**，上图前经 `CoordTransform.wgs84ToGcj02()` 转 GCJ-02 与高德底图对齐。
- 超时/无 fix 等非权限失败 → 自动降级到下面的 IP 定位。

**IP 模式 / 降级——`geoip.php`**
- 不传 `ip` 参数即按**请求源 IP** 反查；也支持 `?ip=x.x.x.x` 指定。
- 返回 `latitude` / `longitude`（**数字型**，可能是 null），以及 `city_zh` / `province_name_zh`。
- ⚠️ **精度是城市级，不是 GPS**：可能有几公里偏差；VPN 下定位到出口 IP 所在地。UI 依 `UserLocation.source` 标注"IP 粗略定位"。
- 经纬度同为 WGS84，上图前同样要转 GCJ-02。
- 两种来源都失败时保持 null，地图只显示震中，不影响主功能。

### 6.2 标准时间 `ntp.json`

- 返回 `JST` / `CST` 两个嵌套对象（各有 `str` 文本 + `int` 数字），顶层 `timestamp` 是**毫秒** UNIX 时间戳。
- 客户端用 `timestamp` 校准一次，之后靠 `SystemClock.elapsedRealtime()` 本地走秒，**不每帧请求网络**。
- 断网时用最后一次校准值继续走；从未成功则退回设备本地时间并标注"未校准"。
- 标准时钟（`ServerClock`）是独立 StateFlow，地图页单独 collect 到时间条，**不污染地震列表 state**，避免每秒 tick 触发 Marker 重建。

### 6.3 地方台网源转列表

- 官方只有 CENC/JMA 提供历史地震列表（`*_eqlist`）；四川/福建/重庆**只有预警**（`*_eew`）。
- 为了让"全部数据源"在列表可见：有有效预警时经 `EewAlert.toEarthquake()` 转成一条记录（id 加 `eew:` 前缀避免撞车）；无预警时不显示。
- 必须过滤训练报/取消报/空报（`shouldNotify`），否则会把演练当真地震。
- 这三条与 CENC/JMA 共用同一份 Room 缓存，列表页/地图页筛选按 `QuakeSource` 生效。
