# 地震 API 源清单（候选数据源地图）

> **这是什么**：一次系统性的网络调研，把 Wolfx 之外全球可用的地震数据源整理成一份清单，
> 逐项给出端点、字段、国内可达性实测、授权与**接入评估**。
>
> **怎么用**：想给 QuakeSense 加新数据源时，先在这里看结论和踩坑，再决定要不要写解析代码。
> 接入后同步更新 `docs/API-MAP.md`（已接入接口表）和本文件的「接入评估」。
>
> **调研日期**：2026-12-19　**实测环境**：本沙箱出口 IP（国内联通出口，非中国大陆住宅宽带）

---

## 0. 一句话结论

| 优先级 | 源 | 理由 |
|---|---|---|
| ⭐⭐⭐ 强烈建议 | **USGS GeoJSON feed** | 全球覆盖、免 key、GeoJSON 标准、国内 200 直连、每分钟更新，最适合做「全球地震」补充源 |
| ⭐⭐⭐ 强烈建议 | **EMSC SeismicPortal FDSN** | 全球覆盖（欧洲/地中海尤强）、免 key、CC BY 4.0、国内 200 直连 |
| ⭐⭐ 可选 | **ExpTech DPIP（中国台湾地区）** | 免 token、可商用需署名、有震度分布+SSE 实时流，国内 200 直连；补充中国台湾地区细分震度 |
| ⭐⭐ 可选 | **HKO 中国香港天文台** | 官方开放数据、免 key、国内 200 直连；但只有 M6.0+ 速报和本地有感，信息量有限 |
| ⭐ 谨慎 | **EQSC（equake.top）** | 一个 key 聚合 JMA/CEA/CENC/CWA/HKO/USGS/EMSC 全部源，但需邮件申请 token（实测未授权 401），依赖第三方稳定性 |
| ❌ 不建议 | 中国地震台网官方 / 聚合数据平台 | 官方无公开实时 JSON API（仅协议共享/数据下载）；第三方平台需付费 key 且免费额度低 |

> **现状**：项目已用 Wolfx（CENC/JMA/地方预警/SeisJS/geoip/ntp）覆盖中国和日本，
> 缺口是**全球地震**。USGS + EMSC 正好补上，且都是免 key、国内可直连的权威源。

---

## 1. USGS（美国地质调查局）⭐⭐⭐

**机构**：USGS Earthquake Hazards Program，全球最权威的地震目录之一（ANSS ComCat）。

### 端点（免 key，国内实测 200）

```
# 实时 GeoJSON feed（按时间段 + 震级，每分钟更新）
https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/{震级}_{时间段}.geojson
#   震级: all / 1.0 / 2.5 / 4.5 / significant
#   时间段: hour / day / week / month
# 例：过去一天 M4.5+
https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson

# 自定义查询（FDSN Event Web Service，支持时间/经纬度/震级过滤）
https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&starttime=...&minmagnitude=4.5
# 本应用实际使用：从现在往前 30 天 + 服务端按时间倒序只返回 50 条（GlobalQuakeApi.usgsQueryUrl()）
```

### 数据格式（GeoJSON）

```jsonc
{
  "type": "FeatureCollection",
  "metadata": { "generated": 1234, "count": 100, ... },
  "features": [{
    "type": "Feature",
    "properties": {
      "mag": 5.2,              // 震级
      "place": " Afghanistan",  // 位置描述（英文）
      "time": 1697495094131,    // 发震时刻，Unix 毫秒
      "updated": 1697496425040,
      "tsunami": 0,             // 是否海啸标志
      "mmi": 4.2,               // 修订麦加利烈度
      "alert": "green",         // PAGER 警报色
      "type": "earthquake",
      "magType": "mww"
    },
    "geometry": {
      "type": "Point",
      "coordinates": [70.75, 36.40, 10.0]  // [经度, 纬度, 深度km]
    },
    "id": "us6000lg18"
  }]
}
```

### 接入评估

- ✅ **优点**：免鉴权、标准 GeoJSON、字段稳定、每分钟更新、覆盖全球、国内直连 200。
- ⚠️ **注意**：`place` 是英文地名（需要自行翻译或只显示英文）；坐标是 WGS84，上图仍需 `CoordTransform.wgs84ToGcj02()`。
- ⚠️ 与 Wolfx CENC 会有**重复记录**（同一地震两边都报），需要在 UI 标注来源、做去重提示。
- **建议**：作为「全球地震」独立数据源开关，默认关闭或放在「国际」筛选分类，不混入中国列表。

**接入改动影响**：新增 `core/network` 一个 Retrofit 接口 + 解析器（GeoJSON 用 kotlinx.serialization 的 `JsonElement` 解析）→ `QuakeSource` 加 `USGS` 枚举 → 设置页/列表筛选加开关。改动约 5-6 个文件，不动架构。

---

## 2. EMSC / SeismicPortal（欧洲-地中海地震中心）⭐⭐⭐

**机构**：EMSC，欧洲-地中海区域权威机构；FDSN 标准 web service，数据 CC BY 4.0。

### 端点（免 key，国内实测 200）

```
# FDSN Event 查询
https://www.seismicportal.eu/fdsnws/event/1/query?format=json&limit=50&minmagnitude=4
# 可用参数：starttime/endtime/minlatitude/maxlatitude/minlongitude/maxlongitude
#          minmagnitude/mindepth/maxdepth/orderby(time|magnitude)/limit(最大20000)
# 输出格式：format=json | xml(QuakeML) | text(csv)
```

### 数据格式（GeoJSON）

```jsonc
{
  "type": "FeatureCollection",
  "features": [{
    "type": "Feature",
    "geometry": { "type": "Point", "coordinates": [11.75, 45.58, 16.0] },
    "properties": {
      "mag": 2.3,
      "magtype": "ml",
      "time": "2026-11-22T18:39:36.17Z",   // ISO 8601 UTC 字符串
      "lastupdate": "2026-11-22T18:57:38Z",
      "auth": "INGV",                       // 数据来源台网
      "source_id": "20261122_0000252",
      "flynn_region": "NORTHERN ITALY"      // 区域名
    },
    "id": "20261122_0000252"
  }]
}
```

### 接入评估

- ✅ **优点**：免 key、FDSN 标准、CC BY 4.0（可商用需署名）、国内 200 直连、欧洲/地中海覆盖强。
- ⚠️ **注意**：`time` 是 ISO 8601 字符串不是毫秒，解析器要区别 USGS；区域名是英文 Flynn 分区。
- ⚠️ 与 USGS 覆盖范围重叠（全球都有），若两个都接，建议 Europe 用 EMSC、其余用 USGS，或只选其一。
- **建议**：与 USGS 二选一作为全球源；若追求区域权威，欧洲用 EMSC。

**接入改动影响**：与 USGS 类似，新增接口+解析器。可复用同一个 GeoJSON 解析器抽象，只处理 `time` 格式差异。

---

## 3. ExpTech DPIP（中国台湾地区）⭐⭐

**机构**：ExpTech Studio（探索科技），转发中国台湾地区气象部门（CWA）地震报告；自建 ES-net 136 测站。

### 端点（免 token，国内实测 200）

```
# 地震报告列表（默认返回最大震度≥1，按时间倒序）
https://api.core.exptech.dev/api/v2/eq/report?limit=20&minIntensity=4
# 单条报告（含各县市/测站震度分布）
https://api.core.exptech.dev/api/v2/eq/report/{id}
# 备用节点：api.core-tnn1.exptech.dev / api.core-tyo1.exptech.dev
# SSE 实时流：eq.report.v1（新报告发布即推送）
```

### 数据格式

```jsonc
// 列表
[{
  "id": "115079-2026-1109-122157",
  "lat": 23.62, "lon": 120.66, "depth": 10.5,
  "loc": "雲林縣政府東南東方 23.2 公里",  // 繁体中文
  "mag": 4.2,
  "time": 1794198117000,                  // Unix 毫秒
  "int": 3,                               // 全台最大震度 0-9
  "md5": "3F2A9C1E7B..."                  // 内容哈希，判断是否需要重取详情
}]
// 详情新增 list：{ "縣市": { int, town: { 測站: {lat,lon,int} } } }
```

### 接入评估

- ✅ **优点**：免 token（当前）、可商用（需署名 "Data: CWA, ExpTech Studio"）、繁体中文地名、**震度分布数据**（呼应已做的测站功能）、SSE 实时流。
- ⚠️ **注意**：震度是 CWA 10 级制（0-9 映射 0/1/2/3/4/5低/5上/6低/6上/7），与 JMA 震度、中国 CSIS 烈度是**三套不同体系**，不可混算。
- ⚠️ 参数是 canonical form（字典序、去默认值），否则先返回 302 再给数据；有 ETag 缓存（If-None-Match 返回 304）。
- **建议**：若要做「中国台湾地区震度」专题（配合测站功能），这是最佳数据源；否则优先级低于 USGS/EMSC。

**接入改动影响**：新建解析器（CWA 震度映射）+ 可选 SSE 客户端。可复用 `core:seisjs` 的测站展示思路。

---

## 4. HKO 中国香港天文台 ⭐⭐

**机构**：中国香港天文台（Hong Kong Observatory），官方开放数据（DATA.GOV.HK）。

### 端点（免 key，国内实测 200）

```
# 地震速报（全球 M6.0+）
https://data.weather.gov.hk/weatherAPI/opendata/earthquake.php?dataType=qem&lang=sc
# 本地有感地震报告
https://data.weather.gov.hk/weatherAPI/opendata/earthquake.php?dataType=feltearthquake&lang=sc
# lang: en / tc / sc；另有 RSS 和 GeoJSON 空间格式
```

### 数据格式（JSON）

```jsonc
{
  "updateTime": "2026-06-19T14:52:33+08:00",
  "records": [{
    "mag": 6.7,
    "region": "堪察加半岛东部附近海域",
    "intensity": "...",
    "lat": 52.75, "lon": 160.00,
    "ptime": "2026-06-19T14:52:33+08:00",
    "details": "..."
  }]
}
```

### 接入评估

- ✅ **优点**：官方权威、免 key、国内 200 直连、支持简体中文地名。
- ⚠️ **注意**：速报**只有 M6.0+**，日常小震没有；本地有感报告只覆盖中国香港。信息量有限，更适合作为「权威复核」而非主数据源。
- **建议**：低优先级。若要加，作为「大震权威确认」的补充展示，不做常规列表源。

---

## 5. EQSC（equake.top）⭐ 谨慎

**机构**：第三方聚合服务，**一个 token 聚合 JMA/CEA/CENC/CWA/HKO/USGS/EMSC 全部源**，还提供 WebSocket 实时数据。

### 端点（实测未授权返回 401，需邮件申请 token）

```
WebSocket 实时：wss://equake.top/
鉴权：/auth 申请临时密钥（邮件，5分钟有效）→ /createRefreshToken/v1（180天）→ /createAccessToken/v1（1小时）

# 历史列表（Authorization: Bearer <AccessToken>）
/eqlistCENC.json          CENC 历史地震列表
/eqlistCWA.json           CWA 历史地震列表
/eqlistHKO.json           HKO 历史地震列表
/eqlistUSGS{level}.json   USGS 历史地震列表
/eqlistEMSC{level}.json   EMSC 历史地震列表
# EEW / 情报
/eewCEA.json  /eewPRCEA.json  /eewCWA.json
/jma_eew.{type}  /jma_report.{type}  /jma_tsunami.{type}
# 其他
/listIntensityReportCENC.json  /intensityReportCENC.json
/typhoonNMC.json  /volcanoJMA.json  /ntpCST.raw
```

### 接入评估

- ✅ **优点**：一个鉴权打通全球主要源，端点命名规整，有统一 CST 时间端点。
- ❌ **缺点**：**需邮件申请 token**（有隐私收集：邮箱+IP）、无 SLA 保证、依赖单一第三方稳定性、限流 12 QPS。
- **结论**：**不建议作为主源**。如果用户愿意申请 token，可作为「统一聚合」备选；但直接用 USGS/EMSC/Wolfx 免 key 源更稳妥。

---

## 6. 国内官方与聚合平台 ❌ 不建议

### 6.1 中国地震台网官方（CEIC / CENC）

- 官网 `https://www.ceic.ac.cn/` 有地震目录网页，**无公开实时 JSON API**。
- `https://www.ceic.ac.cn/ajax/speedsearch?num=6` 实测 302 → OSS `NoSuchKey`，**已失效**。
- 国家地震科学数据中心 `data.earthquake.cn` 提供统一地震目录，但**协议共享/每周更新/在线下载**，不适合 App 实时展示。
- 微信小程序预警接口 `yjfw.cenc.ac.cn` 需注册签名，实测裸请求 404/需鉴权。

### 6.2 其他国内直连（实测）

| 端点 | 实测 | 结论 |
|---|---|---|
| `mobile-new.chinaeew.cn/v1/earlywarnings`（ICL 预警） | 200 | 可用但字段/稳定性未充分验证，且是预警非目录 |
| `api.dizhensubao.igexin.com/api.htm`（速报 APP） | 502 | 已不可用 |
| 四川/福建地震局裸 IP 端点 | — | 项目已通过 Wolfx 接入地方源，无需重复 |

### 6.3 第三方聚合平台（需付费 key）

| 平台 | 端点 | 免费情况 | 结论 |
|---|---|---|---|
| 聚合数据 juhe.cn | 地震信息 API | 需注册 | 商业化平台，免费额度低 |
| 万维易源 showapi.com | `route.showapi.com/2274-1` | 注册给免费档 | 底层就是转 USGS/CEIC，且 `area` 参数实测不生效 |
| 腾讯云 apihz.cn | `cn.apihz.cn/api/tianqi/dizhensu.php` | 需 id+key | 同上，中间商 |

> 这些平台本质是 USGS/CEIC 的二次封装，加一层 key 和限流。**项目直接接 USGS/EMSC 更可靠、更透明。**

---

## 7. 实测可达性汇总（2026-12-19）

| 源 | 端点 | HTTP | 免 key |
|---|---|---|---|
| USGS | `fdsnws/event/1/query`（近30天·limit=50） | 200 | ✅ |
| EMSC | `seismicportal.eu/fdsnws/event/1/query` | 200 | ✅ |
| ExpTech | `api.core.exptech.dev/api/v2/eq/report` | 200 | ✅ |
| HKO | `data.weather.gov.hk/...earthquake.php` | 200 | ✅ |
| Wolfx（现有） | `api.wolfx.jp/cenc_eqlist.json` | 200 | ✅ |
| EQSC | `equake.top/eqlistCENC.json` | 401 | ❌ 需 token |
| CEIC 官网 | `ceic.ac.cn/ajax/speedsearch` | 302/失效 | — |
| ICL 预警 | `mobile-new.chinaeew.cn/v1/earlywarnings` | 200 | ✅ 未充分验证 |

> ⚠️ 可达性基于沙箱出口 IP，与用户实际网络（运营商/地区）可能不同。境内住宅宽带对境外源（USGS/EMSC）的连通性需用户侧再确认；若不通，可走已有的「下载代理前缀」思路做可选加速。

---

## 8. 给你的下一步建议

1. **优先接 USGS**：全球源缺口最大，USGS 免 key、数据标准、国内可达。接入后 App 从「中日地震」升级为「全球地震」。
2. **EMSC 二选一**：若更看重欧洲区域，用 EMSC 替代 USGS；两者都接则需做重复记录提示。
3. **想做中国台湾地区震度专题**：接 ExpTech，能复用刚做的测站功能，且是免 key 里唯一有细分震度分布的。
4. **EQSC / 国内聚合平台**：除非你愿意申请 token 或买 key，否则不建议——直接源更稳。
5. 接完任一源后，务必同步 `API-MAP.md` 的「已接入接口表」和本文件的「接入评估」，保持地图指引不失效。

---

## 9. 接入约定（给未来的自己）

- **坐标**：所有源经纬度都是 WGS84，上图前统一过 `CoordTransform.wgs84ToGcj02()`（与高德底图对齐）。
- **时间**：USGS/ExpTech 是 Unix 毫秒，EMSC/HKO 是 ISO 8601 字符串，Wolfx 是 `yyyy-MM-dd HH:mm:ss`（UTC+8）——解析器要分别处理，统一转成 `Instant`。
- **震度体系**：JMA 震度 / 中国 CSIS 烈度 / CWA 10 级震度 / MMI，四套体系**绝不混算**，各自用对应模型解析并在 UI 标注体系名。
- **诚实性**：非官方源（EQSC、聚合平台、ExpTech 的 TREM 非官方预警）必须在 UI 标注「第三方数据，以官方发布为准」。
