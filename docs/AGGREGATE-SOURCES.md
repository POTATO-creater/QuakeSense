# 聚合数据源接入说明（v0.2.0）

本应用接入两个免费、免鉴权的灾害预警聚合 API，用**两条 WebSocket** 收全部地震/预警/海啸源。
本文档记录**实测**的接口结构（与官方 docs 描述有出入，以实测为准），以及字段映射与去重策略。

## 1. 两个 API

| 项目 | CAPQHT | WHEWS |
|---|---|---|
| 主站 | `api.capquake.top` | `api.2v8.cn` |
| 备用站 | 无 | `api.beecld.com`（连续失败 3 次自动切换） |
| WS 端点 | `wss://api.capquake.top/v3/ws/all` | `wss://api.2v8.cn/ws/all` |
| 快照 | `GET /v3/all`（各源最新一条） | WS 首连即推数组（各源最新一条） |
| 源数 | 37 | 46 |
| 鉴权 | 无 | 无 |

> 官方 docs 说 `/v3/{源名}` 返回单条，但实测返回的是「按 eventId 分组的历史数组」；
> `/v3/all` 才是各源最新一条的 Data 外壳。解析器按实测结构实现。

## 2. 帧结构（实测）

### CAPQHT
```
单帧： {"type":"usgs","Data":{…},"md5":"…"}
心跳： {"type":"heartbeat"}
快照： {"type":"all","usgs":{"Data":{…},"md5":"…"},"cenc":{…},…}
```
`Data` 基础字段：`OriginTime`/`AnnouncedTime`/`Recvtime`（毫秒戳）、`originTime`/`announcedTime`/`recvtime`（UTC+8 字符串）、`location`、`latitude`/`longitude`、`magnitude`（数字或字符串）、`id`、`depth`。
源特有：`max_intensity`/`serial`/`is_cancel`（预警）、`level`/`areas`/`cancelled`（海啸）、`mmi`（USGS）。

### WHEWS
```
首连： [{"Data":{…},"md5":"…","source":"usgs"}, …]   // 46 条
后续： {"Data":{…},"md5":"…","source":"jma_eew"}
```
`Data` 基础字段：`id`/`eventId`、`shockTime`（UTC+8 字符串）、`createTime`/`updateTime`、`latitude`/`longitude`、`depth`、`magnitude`、`placeName`、`infoTypeName`。
海啸源字段差异大：`jma_tsunami` 给 `areas` 数组、`tsunami`(中国) 给 `shockInfo` 嵌套、`cwa_tsunami` 给 `level`/`reportColor`。

## 3. 统一领域模型

`AggregateParser` 把两家的帧归一到三个模型（定义在 `core/network/model/Models.kt`）：

| 源分类 | 领域模型 | 去向 |
|---|---|---|
| `INFO` | `Earthquake` | 列表 / 地图 / 详情 / 统计 |
| `EEW` | `EewAlert` | 全屏预警弹窗（并入现有 EewService） |
| `TSUNAMI` | `TsunamiAlert` | 海啸预警页 + 全局横幅 |

归一要点：
- **时间**：毫秒戳 / `yyyy/MM/dd HH:mm:ss.SSS` / ISO 带偏移 / `yyyy-MM-dd HH:mm:ss` 全部支持；JMA 系按 UTC+9，其余 UTC+8
- **海啸等级**：统一到 0~4（信息/预报/注意报/警报/大警报）；繁简兼容（津波警報 = 津波警报）
- **震级**：字符串数字转 Double；烈度按源体系选 JMA 震度 / CENC 烈度 / MMI

## 4. 去重

`EarthquakeDeduplicator`（`core/data`）判定同一地震：发震时刻差 ≤120s、震中距离 ≤200km、震级差 ≤1.0（三者同时满足）。
同簇选代表：`isReviewed` 优先 → 来源权威度（CENC/JMA>USGS/EMSC>CEA>其他）→ 字段完整度 → 发布时刻新。
被合并的旧 id 从数据库删除，避免列表重复。

## 5. 省电与稳定性

- 两条长连 + 30s ping 保活，替代逐源 HTTP 轮询
- 断线指数退避 1→2→4→8→16→30s 封顶；关闭码 4403/1008（疑似封禁）拉长退避
- WHEWS 主备站自动切换（连续失败 3 次）
- 关闭的源在解析层即丢弃，不产生写库；聚合条目攒批落库（800ms 或 20 条）
- 启动时拉一次 CAPQHT `/v3/all` 快照补齐连上前的最新事件

## 6. 免责声明

两个 API 均声明「仅供学习研究，不可作为避险决策依据」。本应用展示的数据仅供参考，
紧急避险请以官方渠道（中国地震台网、当地气象/应急部门）发布的信息为准。
