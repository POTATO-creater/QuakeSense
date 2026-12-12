# 兼容性与低内存适配说明

本文记录「适配 Android 8.1 / 1GB RAM」这一目标的判定依据、改动清单与验证方法。
改任何设备分级相关的代码前，先读这里，避免把已经处理过的坑重新踩一遍。

---

## 1. 目标设备

| 项 | 值 | 说明 |
|---|---|---|
| 最低系统 | Android 8.1（API 27） | 工程实际 `minSdk = 26`（8.0），向下多覆盖一档，8.1 天然可用 |
| 目标内存 | 1GB RAM 机型 | 典型：红米 6A、荣耀 7A 等，`memoryClass` 约 128–160MB |
| 编译目标 | JDK 17 / SDK 35 / AGP 8.7.3 | 只影响构建，不影响 8.1 运行 |

> **重要认知**：`minSdk=26` 从第一天起就覆盖 8.1，"装不上"从来不是问题。
> 真正要处理的是两类运行时差异：**系统行为分支** 与 **内存不足**。

---

## 2. 系统行为分支（为什么这样写）

| 能力 | 分界 API | 处理 | 代码位置 |
|---|---|---|---|
| 通知渠道 | 26 (8.0) | `ensureChannels` 在 <26 直接 return；8.1 走创建渠道分支 | `EewNotifier.ensureChannels` |
| POST_NOTIFICATIONS 运行时权限 | 33 (13) | `MainActivity` 只在 ≥33 申请；8.1 免申请 | `MainActivity.askNotificationPermissionIfNeeded` |
| 前台服务类型（显式传参） | 34 (14) | ≥34 用三参数 `startForeground` 并传 `TYPE_DATA_SYNC`；8.1 及 29–33 走两参数重载 | `EewService.onCreate` |
| 自适应图标 / 单色图标 | 26 / 33 | 8.1 读 `mipmap-anydpi-v26`；33 的设备才读 `v33` 单色层 | `res/mipmap-anydpi-v26,v33` |
| `enableOnBackInvokedCallback` | 33 | Manifest 声明，8.1 系统忽略该属性，无副作用 | `AndroidManifest.xml` |
| `PendingIntent.FLAG_IMMUTABLE` | 31 起推荐 | 显式加上，8.1 内核同样接受该 flag | `EewNotifier.launcherPendingIntent` |
| `java.time.*` | 26 引入 | minSdk=26 原生自带，**不开**核心库脱糖（脱糖会增大 dex，反而伤低端机） | `app/build.gradle.kts` |

**踩坑记录**：`FOREGROUND_SERVICE_TYPE_DATA_SYNC` 是 API 34 才引入的常量，不是 29。
早期版本误按 API 29 分支传该常量，会让 29–33 的设备在 `startForeground` 时面临类型不匹配风险。
现统一按 34 分派。

---

## 3. 1GB 内存适配（改动清单）

### 3.1 设备分级 `core/common/DeviceProfile.kt`

两个信号取或：系统 `isLowRamDevice()` + 堆上限 `memoryClass ≤ 160MB`。命中任一即按低端处理：

| 参数 | 正常设备 | 低端设备 | 影响 |
|---|---|---|---|
| 列表条数 | 200 | 60 | 单次入内存的地震对象数量 |
| 缓存天数 | 7 天 | 3 天 | Room 数据库体积 |
| EEW 去重表上限 | 120 | 60 | 常驻服务的 Map 占用 |
| reduceMotion | false | true | 预留开关，v0.0.1 无动画可关 |

分级结果在 `AppContainer` 里算一次，注入 `EarthquakeRepository`；纯函数 `derive()` 有单测覆盖。

### 3.2 修复真实内存泄漏 `EewService.notifiedSerial`

原实现是无界 `mutableMap`，每个 EEW 事件一个条目，永不删除 —— 服务常驻数周后在 1GB 机型上会累积占用。
现改为「**容量上限 + 1 小时 TTL**」双重淘汰：

- 超过上限（低端 60 / 正常 120）淘汰最早插入的；
- 单条目 1 小时未更新视作事件结束，一并清理。

### 3.3 系统内存回收 `QuakeApp.onTrimMemory / onLowMemory`

系统发出内存紧张信号时，异步删除过期缓存（保留近期数据，不清空）。
目的：降低进程被系统整体回收的概率，保住前台预警服务。

### 3.4 网络资源收紧 `NetworkFactory`

OkHttp 连接池从默认 5 连接 / 5 分钟，收紧到 3 连接 / 2 分钟。
本 App 只有「HTTP 拉取」和「WebSocket 预警」两条链路，用不满默认额度。

---

## 4. 验证方法

### 4.1 静态验证（已在开发环境完成）

- 46 个单元测试全绿，含 `DeviceProfileTest` 6 个边界用例；
- `assembleDebug` 编译通过；
- `aapt2 dump badging` 确认 `minSdk=26` / `targetSdk=35`。

### 4.2 真机验证建议（1GB 机型）

1. **安装**：8.1 设备上直接装 debug APK，确认桌面图标、应用名「震知」正常；
2. **列表**：断网启动，确认显示缓存数据；联网下拉刷新，确认无卡顿/闪退；
3. **预警**：设置页打开后台监听 → 确认常驻通知出现 → 杀掉后台后服务仍能重连；
4. **内存**：开发者选项打开「内存」-> 连续使用 30 分钟，观察内存曲线是否平稳（去重表淘汰生效则不应单调上涨）；
5. **低内存模拟**：开发者选项开启「不保留活动」+ 后台放满应用，回到本 App，确认不 OOM。

### 4.3 无模拟器的说明

本机无 `/dev/kvm`，无法运行 Android 模拟器，因此 8.1 真机行为**未在本环境实机验证**。
上述 8.x 分支处理基于 Android API 规则与版本边界推导，静态与编译层面已验证。
真机结果以你本地测试为准，遇到崩溃请把堆栈贴回。

---

## 5. 后续可做（v0.0.2+）

- 补 `RECEIVE_BOOT_COMPLETED` 实现开机自启（需引导用户关闭电池优化）；
- 低端机进一步关闭 `mipmap-xxxhdpi` 之外的资源打包（`resConfigs` + 密度裁剪）；
- release 开启 R8 + 资源压缩，减小 APK 体积（当前为求稳关闭）。
