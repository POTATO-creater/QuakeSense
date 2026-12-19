# 全球/地区免费地震源（地图指引）

> **这是什么**：Wolfx 之外接入的 6 个**免费、免鉴权**地震源——USGS、EMSC、
> ExpTech（中国台湾地区）、HKO（中国香港天文台）、GeoNet（新西兰）、BMKG（印尼）。
> 补齐项目「中日之外」的全球覆盖。GeoNet/BMKG 于 v0.1.2 加入。
>
> **怎么用**：改这些源的端点、解析、字段口径前先读本文；改完同步更新
> `docs/API-MAP.md` 的「已接入接口表」和本文。调研全过程见 `docs/EARTHQUAKE-APIS.md`。

---

## 1. 六个源速览

| QuakeSource | 机构/地区 | 端点（免 key） | 格式 | 实测国内可达 |
|---|---|---|---|---|
| `USGS` | 美国地质调查局 | `earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&starttime=...&endtime=...&orderby=time&limit=50&minmagnitude=4.5`（近 30 天，由 `GlobalQuakeApi.usgsQueryUrl()` 动态构造） | GeoJSON | 200 ✅ |
| `EMSC` | 欧洲-地中海地震中心 | `seismicportal.eu/fdsnws/event/1/query?...` | GeoJSON | 200 ✅ |
| `CWA` | 中国台湾地区气象部门（ExpTech 转发） | `api.core.exptech.dev/api/v2/eq/report?limit=30` | JSON 数组 | 200 ✅ |
| `HKO` | 中国香港天文台 | `data.weather.gov.hk/weatherAPI/opendata/earthquake.php?dataType=qem&lang=sc` | 单对象/数组 | 200 ✅ |
| `GEONET` | 新西兰 GeoNet（v0.1.2） | `api.geonet.org.nz/quake?MMI=3` | GeoJSON | 200 ✅ |
| `BMKG` | 印尼气象地球物理局（v0.1.2） | `data.bmkg.go.id/DataMKG/TEWS/gempadirasakan.json`（旧 `autogempa.json` 已 301） | `Infogempa.gempa` 对象/数组 | 200 ✅ |

全部**不需要注册、不需要 token、不需要 key**。GeoNet 的 `quality=deleted` 条目由解析器过滤
（人工复核后删除的假地震）；BMKG 的 `Wilayah` 是印尼语地名，保留原文不做臆造翻译。
EQSC 和国内聚合平台因需鉴权/付费被排除（见 `docs/EARTHQUAKE-APIS.md`）。

---

## 2. 文件职责（改动影响速查）

| 文件 | 职责 | 改动影响 |
|---|---|---|
| `core/network/.../GlobalQuakeApi.kt` | 4 个源的 Retrofit 接口，URL 常量也在这里 | 改端点只改这里 |
| `core/network/.../GlobalQuakeParser.kt` | 4 种格式 → 统一 `Earthquake`，容错解析 | 改字段口径/加字段先改这里 + 单测 |
| `core/network/.../GlobalQuakeRemoteDataSource.kt` | 包 `ApiResult`，单源失败隔离 | 改并发/重试策略在这里 |
| `core/network/.../NetworkFactory.kt` | `createGlobalQuakeApi()`，复用 OkHttp | 改 UA/超时/连接池影响全局 |
| `core/network/.../model/Models.kt` | `QuakeSource` 加 4 个枚举 + `isGlobal` | 加源要同步设置页/筛选表 |
| `core/data/.../EarthquakeRepository.kt` | `refresh()` 按 `isGlobal` 分流并合并落库 | 合并逻辑/去重在这里 |
| `core/database/.../UserPreferences.kt` | 默认源、`mergeSourcesForMigration()` 迁移规则、迁移标记 | 改默认勾选/迁移行为，同步 SourceMigrationTest |
| `core/database/src/test/.../SourceMigrationTest.kt` | 迁移合并规则单测（5 例） | 改迁移逻辑必须补测试 |
| `core/data/.../EarthquakeRepository.kt` | `refresh()` 开头触发一次性迁移 | 迁移时机 |
| `feature/settings/.../SettingsViewModel.kt` | `toggleSource()` 后立即 refresh | 开关即时生效逻辑 |
| `app/.../AppContainer.kt` | 组装 globalRemote 并注入 Repository | 新建对象只在这里 |
| `feature/settings/.../SettingsScreen.kt` | `DATA_SOURCE_OPTIONS` 数据源开关 | 加源要加一行 |
| `feature/list/.../EarthquakeListScreen.kt` | `FILTER_SOURCES` 筛选 chip | 加源要加一行 |
| `core/network/src/test/.../GlobalQuakeParserTest.kt` | 实测样本单测 | 解析改动必须补测试 |

---

## 3. 数据流

```
刷新触发（进入列表 / 下拉 / 定时）
        │
        ▼
Repository.refresh()
        │  preferences.sources 按 isGlobal 分流
        ├──────────────────┬─────────────────────┐
        ▼                  ▼                     ▼
 WolfxRemote         GlobalQuakeRemote      （两路各自内部
 fetchEarthquakes    fetchAll               单源失败隔离）
 (CENC/JMA/地方)      (USGS/EMSC/CWA/HKO)
        │                  │
        └────────┬─────────┘
                 ▼
        合并 + distinctBy{id}
                 ▼
         dao.upsertAll → Room
                 ▼
         observeEarthquakes → 列表/详情/地图（离线优先）
```

**关键结论**：全球源和 Wolfx 共用同一套 Room 缓存与展示链路，
UI 层完全无感——只是多了 4 个 `QuakeSource` 和筛选 chip。

---

## 4. 字段口径与坑位（实测踩坑）

### 4.1 USGS（GeoJSON）
- 震级在 `properties.mag`（数字）；坐标在 `geometry.coordinates = [lon, lat, depth]`，**经度在前**。
- `time` / `updated` 是 **Unix 毫秒** → `Instant.ofEpochMilli`。
- `mmi` 是修订麦加利烈度，**与中国烈度/日本震度不同体系** → 只写 `info`，不塞 `intensity`。
- `place` 是英文地名，如实展示英文（不强行机翻）。

### 4.2 EMSC（GeoJSON，FDSN）
- `time` / `lastupdate` 是 **ISO-8601 字符串**（如 `2026-12-19T02:16:30.0Z`）→ `TimeFormats.parseIso`。
- `depth` 在 coordinates 第三位是**负数**（FDSN 约定：海平面以下为负）→ 取绝对值才是公里数。
- 区域名在 `properties.flynn_region`（英文）；`properties.auth` 是实际台网（如 JMA/INGV）→ 写进 info。
- 限制 `limit=50&minmagnitude=4&orderby=time`，避免拉太多。

### 4.3 ExpTech / CWA（JSON 数组）
- 时间是 **Unix 毫秒**；震级 `mag`；深度 `depth`（正数，公里）。
- `int` 是 **CWA 10 级震度**（0-9，映射 0/1/2/3/4/5弱/5强/6弱/6强/7）——**又一套体系**，只写 info。
- `loc` 是繁体中文地名（如「花蓮縣」），如实展示。
- 参数需 canonical form（字典序），否则先 302；本项目用 `?limit=30` 已符合规范。
- 响应有 ETag 缓存（1 秒），重复请求可能 304 —— 已用 Retrofit String 返回，空 body 会走解析失败但不影响其他源。

### 4.4 HKO（单对象/数组）
- ⚠️ **实测 `dataType=qem` 返回单个对象** `{lat,lon,mag,region,ptime,updateTime}`，
  而文档描述的是 `{records:[...]}` —— 解析器两种都兼容（`parseHko`）。
- `ptime` 带 `+08:00` 偏移，`Instant.parse` 能直接吃（`TimeFormats.parseIso`）。
- 速报**只有全球 M6.0+**，日常小震没有；定位是「大震权威复核」而非主列表源。

### 4.5 通用约定
- 所有源经纬度都是 **WGS84**，上图前统一过 `CoordTransform.wgs84ToGcj02()`（与高德底图对齐）。
- **震度体系绝不混算**：`intensity` 一律 `SeismicIntensity.Unknown`，原始强度（MMI/CWA 10级/HKO 描述）写入 `info`。
  列表徽标显示「—」是诚实设计，不是 bug。
- id 加来源前缀（`usgs:` / `emsc:` / `cwa:` / `hko:`），避免与 CENC/JMA 撞车；Repository 再 `distinctBy{id}` 去重。
- 每条记录单独 `runCatching`，坏一条不影响整批；空响应/非 JSON 返回空列表不抛异常。

---

## 5. 默认行为与诚实性

- **默认勾选**：CENC + JMA + USGS + EMSC + CWA + HKO（新装用户，全部 4 个全球源默认开启）。
  地方源 SC/FJ/CQ 只有实时预警，默认关闭、按需开启。
- **老用户迁移（v0.0.8 修复，v0.0.9 发布）**：老用户 DataStore 里存的是旧 sources，
  原本不含 4 个全球源，导致升级后这些源默认关闭、列表筛选永远为空（表现为「新加的源没数据」）。
  `UserPreferences.migrateGlobalSourcesOnce()` 在每次 `refresh()` 前幂等执行一次：
  把 4 个全球源并入存量选择（保留用户原有选择），并打 `sources_migrated_v008` 标记只执行一次。
  用户此后可自由关闭任意源，标记确保不再被重新打开。合并规则见 `mergeSourcesForMigration()` 纯函数 +
  `SourceMigrationTest`（5 例）。
- **开关即时生效**：设置页 `toggleSource()` 写入 DataStore 后立即调用 `repository.refresh(force=true)`，
  回到列表页即可看到新开启源的数据，无需手动下拉。
- **免鉴权**：4 个源都不需要 key，符合本项目「用户装了就能用」的原则。
- **标注来源**：列表/详情显示 `QuakeSource.displayName`（如「美国地质调查局」）。
- **第三方转发**：CWA 经 ExpTech 转发、非官方预警，info 明确标注「ExpTech 转发，以官方发布为准」。
- **参考免责**：全球源数据仅供参考，以各国官方发布为准。

---

## 6. 验证与排查

- 单测：`core/network/src/test/.../GlobalQuakeParserTest.kt`，用 2026-12-19 实测样本。
- 手动验证端点可达性：
  ```bash
  curl -s -o /dev/null -w "%{http_code}" "https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&starttime=2026-11-19T00:00:00&endtime=2026-12-19T00:00:00&orderby=time&limit=50&minmagnitude=4.5"
  curl -s -o /dev/null -w "%{http_code}" "https://www.seismicportal.eu/fdsnws/event/1/query?format=json&limit=1"
  curl -s -o /dev/null -w "%{http_code}" "https://api.core.exptech.dev/api/v2/eq/report"
  curl -s -o /dev/null -w "%{http_code}" "https://data.weather.gov.hk/weatherAPI/opendata/earthquake.php?dataType=qem&lang=sc"
  ```
- 某源列表为空：先看日志 `AppLog.w("全球源 $source 拉取失败...")`，再按上面 curl 看端点是否变了。
- 境外源在国内不通：可引导用户用设置页的「下载代理前缀」（目前仅更新 APK 用，未来可扩展到数据源）。
