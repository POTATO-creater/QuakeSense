# 测站监测功能地图（SEISJS）

> 这是「测站监测」功能的**地图指引**：新增/改动本功能时，先读这份文档，
> 就能知道每个文件干什么、数据怎么流、改一处会影响哪里。
> 最后更新：2026-12-19（v0.0.7）

---

## 1. 这个功能是什么

通过 WebSocket 实时接收 Wolfx **SeisJS 测站**的地面运动观测数据，在 App 里展示一个
「测站监测」页面：在线测站列表、震度/烈度、PGA/PGV/PGD、最大震度，点卡片看全部字段。

- API 文档：<https://wolfx.jp/zh/docs/seisjs-api>
- 参考实现：<https://ssv.bousai.cn>（本项目按其解析方式：连 `all_seis` → 逐条解析 → 按 UUID 聚合）
- 连接地址：`wss://seisjs.wolfx.jp/all_seis`（**一条连接收全部测站**，不是一站一连）

⚠️ 使用限制：该 API 仅提供 SeisJS 测站数据，限合法研究与开发使用。

---

## 2. 文件地图（谁负责什么）

| 文件 | 职责 | 改动影响面 |
|---|---|---|
| `core/seisjs/StationModels.kt` | 领域模型 `StationObservation` + 快照 `StationSnapshot` + 连接态 `StationConnection` | 字段口径、排序权重、是否上图都在这里；加字段要同步 Parser 与 UI |
| `core/seisjs/StationParser.kt` | JSON → 领域模型，容错取值；过滤 heartbeat/pong | 接口字段改名/改类型先改这里；单测在 `StationParserTest` |
| `core/seisjs/SeisJsSocketClient.kt` | WebSocket 连接、heartbeat 回 ping、指数退避重连 | 重连策略、保活参数在这里；与 EEW 客户端同套路 |
| `core/seisjs/SeisJsRepository.kt` | 按 UUID 聚合最新值、500ms 节流发射、stale 剔除、连接生命周期 | **性能关键**：节流间隔/stale 阈值在这里；改大更省电但更新更慢 |
| `feature/station/StationViewModel.kt` | 页面可见才连接、筛选（全部/有震感/公开位置）、搜索 | 筛选逻辑、连接时机；离开页面务必 stop |
| `feature/station/StationScreen.kt` | 统计条、筛选 chip、测站卡片、详情弹层 | 纯 UI；复用 designsystem 组件，不自绘颜色 |
| `settings.gradle.kts` | 注册 `core:seisjs` 与 `feature:station` | 新增模块必须注册，否则 Gradle 找不到工程 |
| `AppContainer.kt` | 创建 `seisJsRepository` 单例 | 全 App 唯一仓储实例在这里组装 |
| `QuakeMonitorApp.kt` | `Route.STATION` 路由 + 列表页入口 | 改路由名要同步所有 `navigate` 调用 |
| `EarthquakeListScreen.kt` | 顶栏「测站监测」入口按钮（Magnitude 波形图标） | 入口回调链：ListRoute → Screen → NavHost |

---

## 3. 数据流

```
wss://seisjs.wolfx.jp/all_seis
        │  每站一条消息（推送间隔取决于站端上报频率，非固定）
        ▼
SeisJsSocketClient.onMessage ── 过滤 heartbeat/pong（heartbeat 回 "ping"）
        │  原始文本
        ▼
StationParser.parse ── 容错解析 → StationObservation
        │  （JMA 震度走 fromJmaShindo；CSIS 烈度走 fromCencIntensity，不混算）
        ▼
SeisJsRepository.latest[UUID] = station  （ConcurrentHashMap 按站聚合）
        │  500ms 节流合并（高频推送 → 低频快照）
        ▼
StationSnapshot(stations 排序, hasData, lastReceivedAtMs)
        │  + stale 过滤（>3 分钟无更新剔除）
        ▼
StationViewModel.uiState = combine(snapshot, filter, query)
        │
        ▼
StationScreen（统计条 + 卡片列表 + 详情弹层）
```

生命周期：`DisposableEffect` 进入页面 → `repository.start()`；离开 → `repository.stop()`。
**WebSocket 只在用户看测站页时活着**，不后台空耗流量电量（1GB 低端机友好）。

---

## 4. 字段口径（踩坑记录）

| 字段 | 类型 | 口径 / 坑 |
|---|---|---|
| `type` | String | 测站 UUID，作为聚合 key 与列表稳定 id |
| `region` | String | 实测常是 UUID 后 6 位（站点把位置设成不公开时），不是真实地名 |
| `latitude` / `longitude` | Double | **0/0 表示位置不公开或坐标不完整**，绝不能上图，否则画到几内亚湾 |
| `private` | Boolean | true 表示位置不公开；`hasPublicLocation` 综合该字段与坐标判断 |
| `Shindo` / `Max_Shindo` | **String** | JMA 震度，可能是 "0"、"5弱"、"6+"；走 `fromJmaShindo` |
| `Intensity` / `Max_Intensity` | **Double** | 中国 CSIS 烈度，实测是 `1.0` 这种浮点；先按 double 读再取整数档 |
| `PGA/PGV/PGD` | Double | 合成峰值；还有 EW/NS/UD 三向分量，本页详情暂只展示合成值 |
| `CalcShindo` | Double | JMA 计测震度，可能是负数（如 -3.0 表示远低于可感知），如实展示 |
| `error_code` | Int[] | 测站端错误码，非空时详情里展示 |
| `update_at` | String | 测站数据时间，**UTC+8**，格式 `yyyy-MM-dd HH:mm:ss`；用 `TimeFormats.parseCenc` 解析 |
| `create_at` | String | 服务端生成 JSON 时间（服务端本地时区），仅展示不参与计算 |

**两套强度体系不混算**：JMA 震度（0~7，含 5弱/5强等）与中国 CSIS 烈度（Ⅰ~Ⅻ）数值含义不同，
分别用 `SeismicIntensity` 的两个解析器，UI 上分别标注「震度」与「烈度」。

**「有震感」判定**：JMA 震度≥1 或 CSIS 烈度≥2。CSIS 1 度是「仪器记录、人体无感」，
若按 ≥1 判定，实测里几乎所有站 `Intensity=1.0` 都会命中，筛选就失效了。

---

## 5. 解析方式（参考 ssv.bousai.cn）

示例网页的做法（本项目一致）：
1. `new WebSocket("wss://seisjs.wolfx.jp/all_seis")`
2. `onmessage` → `JSON.parse` → **没有 `PGA` 字段的直接丢弃**（控制帧）
3. 按 `type`（UUID）存进 Map，同一站新数据覆盖旧数据
4. 心跳 `heartbeat` 建议回复 `ping`（本项目回，示例网页可不回）
5. 断线指数退避重连（1s→2s→…→30s 封顶）

震度色阶示例网页用 JMA 官方色（7 洋红 / 6强 深红 / 6弱 红 / 5强 橙 / 5弱 黄 …）。
本项目**复用现有 `intensityColor(tier)` 全 App 统一色阶**，不另起一套，保证视觉一致。

---

## 6. 性能与省电

- **500ms 节流**：实测 12 秒收到 57 条消息，若每条都 emit 会让列表疯狂重组；合并成每 500ms 一次。
- **stale 剔除**：超过 3 分钟无更新的站从列表移除，避免"幽灵测站"。
- **页面级作用域**：离开页面 `cancel()` 掉作用域与连接，重连 job 也一起停。
- **聚合而非追加**：用 `ConcurrentHashMap` 按 UUID 覆盖，不积累历史消息，内存恒定。

---

## 7. 免责声明（诚实性）

测站数据来自第三方志愿者观测网络，震度/烈度为仪器计算值，**仅供参考，以官方发布为准**。
多数测站位置不公开，列表里如实标注，不编造坐标、不上地图。
