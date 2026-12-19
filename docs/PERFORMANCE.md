# 性能与内存审查报告（v0.1.4）

> 本文是第三批「启动先测再优化 / 内存先审查再优化」两项调研的产出。
> 目标机型：**Android 8.1（API 27）、1GB RAM** 的低配设备。所有结论以"不牺牲稳定性"为前提。

---

## 1. 启动耗时：测量方法

v0.1.4 起内置了轻量启动埋点，用**单调时钟** `SystemClock.elapsedRealtime()` 采样三个阶段：

| 阶段 | 打点位置 | 含义 |
|---|---|---|
| `appOnCreate` | `QuakeApp.onCreate` 入口 | Application 创建起点 |
| `containerReady` | `AppContainer(this)` 之后 | 依赖容器（Retrofit/Room/DataStore 对象图）创建完成 |
| `firstCompose` | 首帧 `LaunchedEffect` | 首个 Compose 组合完成，用户看到界面 |

首帧后打印一行 INFO 日志：

```
QuakeSense: 启动耗时：appOnCreate=12ms container=68ms firstCompose=140ms
```

单阶段 > 500ms 会额外打一条 WARN（`启动慢阶段：…`），便于开发期发现问题。**release 保留这一行 INFO**，可用于线上抽样排查。

过滤方式：`adb logcat -s QuakeSense`

---

## 2. 启动优化：哪些做了，哪些刻意没做

### 已做（低风险）

- **非关键对象懒创建**：`SeisJsRepository` 只在测站页进入时连接 WebSocket；`SystemLocationProvider` 只在地图页调用；网络请求由列表页 `refresh` 触发，不在 Application 启动期同步发。
- **Room 在后台线程首次访问**：`observeEarthquakes` 返回 Flow，数据库打开与查询不阻塞主线程首帧。
- **更新检查延迟**：`checkOnLaunch()` 内部有 6 小时节流，且异步执行，不占首帧。
- **小组件取数桥异步**：`WidgetDataHolder.loadRecent` 在 IO 协程中取数，不阻塞 widget 更新回调。

### 刻意没做（避免踩坑）

- **没有引入 App Startup / 启动框架**：模块仅十几个、依赖图简单，手动 `AppContainer` 已足够；引入框架反而增加初始化复杂度与体积。
- **没有做多 Dex / 延迟按需加载**：`minifyEnabled=false` 下单 Dex 尚未触及 65k 上限，拆 Dex 无收益。
- **没有把 Room 换成更轻的方案**：缓存是本应用"离线优先"的核心，不能为省几十毫秒牺牲首屏有数据。

---

## 3. 内存审查

### 3.1 已知内存热点与现状

| 热点 | 现状 | 风险 | 处理 |
|---|---|---|---|
| 震中 Marker Bitmap | `QuakeMarker` LruCache 上限 96 张，`sizeOf` 按 KB 计，总量 < 1MB | 低 | v0.0.5 已优化，保持 |
| 地图 Marker 数量 | 按设备分级封顶：低配 120 / 正常 200 | 中 | 低端机已收紧，保持 |
| 地震缓存表 | 只留最近 3 天（低配）/ 7 天（正常） | 中 | `refresh` 后 `deleteOlderThan` 清理 |
| 全球源单批条数 | USGS FDSN `limit=50`，其余源客户端 `take(50)` | 中 | v0.1.0 已控量 |
| WebSocket 聚合 | 500ms 节流 + stale 剔除，避免消息堆积 | 低 | 已实现 |
| 页面离屏 | 地图 `DisposableEffect` 里 `onPause`，停止拉瓦片 | 低 | 已实现 |

### 3.2 系统内存紧张时的主动回收

`QuakeApp` 覆写了 `onTrimMemory` / `onLowMemory`：

- `TRIM_MEMORY_RUNNING_CRITICAL` / `COMPLETE` / `MODERATE` / `UI_HIDDEN` 时触发 `repository.trimCache()`，异步删除过期缓存。
- 只删过期数据，不清掉用户当前能看到的近期记录（与 `clearCache` 区别）。
- 容器未初始化时静默跳过，避免启动早期崩溃。

### 3.3 审查结论

1. **没有发现常驻大对象泄漏**：所有大对象（地图、WebSocket、定位）都随页面生命周期创建/销毁。
2. **统计页/小组件不额外持有缓存**：统计走 `observeEarthquakes` 的临时快照；小组件每次刷新重新取数，不常驻内存。
3. **后续建议（未实施，收益有限）**：
   - 若未来引入大量历史数据，可给统计页加"按天聚合的增量缓存"，避免每次全量遍历——但当前数据量（几百条）下无必要。
   - 地图瓦片磁盘缓存可设上限，防止长期使用后占用过多存储（属于存储而非内存，优先级低）。

---

## 4. 复测清单

在 1GB 真机上验证时：

1. 冷启动（杀进程后启动），记录 `启动耗时` 日志，确认 `container` < 200ms。
2. 连续进出地图页 10 次，观察 logcat 无 `onTrimMemory` 频繁触发、无 OOM。
3. 下拉刷新后进入统计页，确认不卡顿（一次性遍历几百条，< 16ms 量级）。
4. 添加桌面小组件，确认刷新后数据更新、无常驻进程额外开销。
