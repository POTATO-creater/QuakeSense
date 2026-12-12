# 发布与上架指南

---

## 0. 先搞清楚三种「发布」

| 方式 | 谁能装 | 需要什么 | 本项目是否已配 |
|---|---|---|---|
| **GitHub Release（推荐先走这条）** | 任何人拿到 APK 就能装 | 一个 GitHub 仓库 | 已配好，打 tag 自动发布 |
| Google Play 内测轨道 | 受邀测试者 | 开发者账号（$25 一次性）+ AAB | 产物已出，需手动上传 |
| 国内应用商店 | 国内用户 | **软件著作权 + APP 备案** | 不建议 v0.0.1 阶段做 |

> **关于国内上架的现实**：2023 年起中国大陆要求 App 完成工信部备案（需要主体资质、域名、隐私政策），
> 各商店还要软著。个人学习项目走 **GitHub Release 分发** 最省事，也不违规。
> 应用内更新（update.json）也是围绕这条路设计的。

---

## 1. 首次准备：签名密钥

### 1.1 生成本地 keystore

在项目根目录之外的安全位置执行（**不要提交到仓库**）：

```bash
keytool -genkeypair -v \
  -keystore release.jks \
  -alias quakemonitor \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass 你的仓库密码 \
  -keypass 你的密钥密码 \
  -dname "CN=QuakeSense, OU=Personal, O=Personal, L=City, ST=Province, C=CN"
```

生成后**立刻做两件事**：

1. 备份 `release.jks` 到网盘/U盘（丢了就永远无法给已安装用户发更新，只能换包名重发）
2. 把密码记进密码管理器

### 1.2 配置 GitHub Secrets

仓库 → Settings → Secrets and variables → Actions → New repository secret：

| Secret 名 | 值 | 获取方式 |
|---|---|---|
| `SIGNING_KEYSTORE_BASE64` | keystore 的 base64 | `base64 -w 0 release.jks`（macOS 用 `base64 -i release.jks`） |
| `SIGNING_STORE_PASSWORD` | 仓库密码 | 生成时你设的 |
| `SIGNING_KEY_ALIAS` | `quakemonitor` | 生成时你设的 |
| `SIGNING_KEY_PASSWORD` | 密钥密码 | 生成时你设的 |

> 四个都没配也能跑 CI，但产物会用 debug 签名 —— **可以内测，绝不能上架**。
> 流水线会打一条 `::warning::` 提醒。

### 1.3 本地出签名包（可选）

在项目根目录建 `keystore.properties`（已在 `.gitignore` 中）：

```properties
storeFile=release.jks
storePassword=你的仓库密码
keyAlias=quakemonitor
keyPassword=你的密钥密码
```

然后：

```bash
./gradlew assembleRelease    # 产物：app/build/outputs/apk/release/app-release.apk
./gradlew bundleRelease      # 产物：app/build/outputs/bundle/release/app-release.aab
```

---

## 2. 发版流程（每次发布都走这五步）

### 第 1 步：改版本号

`gradle.properties`：

```properties
app.version.code=2        # 必须比上一版大，否则更新检测失效
app.version.name=0.0.2    # 必须与 tag 一致，CI 会校验
```

### 第 2 步：写更新日志

`docs/CHANGELOG.md` 顶部加一节（CI 会解析它生成 update.json 的 `changelog`）：

```markdown
## [0.0.2] - 2026-12-11
- 新增震中地图缩略图
- 修复日本地震时间显示差 1 小时的问题
- 优化冷启动速度
```

> 格式必须严格：`## [版本号]` 开头，条目用 `- ` 开头。否则 update.json 的 changelog 会是空的（不报错，但用户体验差）。

### 第 3 步：本地自检

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

装到真机上点一遍：列表能刷、详情能开、设置能存、更新能查。

### 第 4 步：打 tag 并推送

```bash
git add -A
git commit -m "release: v0.0.2"
git tag v0.0.2
git push origin main --tags
```

### 第 5 步：看流水线

Actions → Release 工作流，会依次执行：

```
校验 tag 与版本号 → 解码 keystore → 出 APK/AAB → 生成 update.json
→ 创建 Release → 回写 update.json 到 main
```

完成后：
- Release 页面出现 `QuakeSense-0.0.2.apk`、`.aab`、`update.json`
- `main` 分支的 `update.json` 已指向新版本
- 已装 0.0.1 的手机会在下次启动时收到更新提示

---

## 3. update.json 字段说明

| 字段 | 类型 | 作用 | 注意 |
|---|---|---|---|
| `versionCode` | int | 与本地比对，大于才提示 | 必须严格递增 |
| `versionName` | string | 展示用 | 建议与 tag 一致 |
| `minSupportedVersionCode` | int | 本地低于它 → **强制更新** | 用于接口不兼容、严重 bug |
| `publishedAt` | string | 发布时间 RFC3339 | CI 自动填 |
| `channel` | string | `beta` / `stable` | v0.0.1 用 beta |
| `apkUrl` | string | APK 直链 | 必须是 https，且能直接下载 |
| `sha256` | string | 下载后校验 | 为空则跳过校验（不建议） |
| `sizeBytes` | long | 展示包大小、算进度 | CI 自动填 |
| `changelog` | string[] | 更新说明，最多展示 5 条 | CI 从 CHANGELOG.md 提取 |
| `forceUpdate` | bool | true → 弹窗不可关闭 | 紧急撤回版本时用 |
| `releaseNotesUrl` | string | Release 页面 | CI 自动填 |

**紧急撤回某版本**：手动改 `main` 分支的 `update.json`，把 `minSupportedVersionCode` 设成要作废的版本号 +1，
App 下次检查就会强制用户升级。

---

## 4. 分发渠道对比

| 渠道 | 优点 | 缺点 | 适合 |
|---|---|---|---|
| **GitHub Release** | 零成本、直接、可自动化 | 国内下载慢（可挂 CDN 镜像） | v0.0.1 内测 |
| Firebase App Distribution | 定向邀请、自动推送更新、有崩溃收集 | 需要 Firebase 项目 + google-services.json | 10~100 人内测 |
| Google Play 内测轨道 | 正规、可灰度 | $25 + 审核 + 需要隐私政策 | 准备公开 |
| 国内商店 | 触达国内用户 | 软著 + 备案 + 各家审核 | 长期目标 |

### 如果要接 Firebase App Distribution

1. Firebase 控制台建项目 → 加 Android 应用（包名 `com.zhenzhi.quakesense`）
2. 下载 `google-services.json` 放 `app/`
3. `app/build.gradle.kts` 加 `alias(libs.plugins.googleServices)`（需自行在 toml 加插件）
4. `release.yml` 末尾加一步：

```yaml
- name: 上传到 Firebase App Distribution
  uses: wzieba/Firebase-Distribution-Github-Action@v1
  with:
    appId: ${{ secrets.FIREBASE_APP_ID }}
    serviceCredentialsFileContent: ${{ secrets.FIREBASE_CREDENTIALS }}
    groups: testers
    file: dist/QuakeSense-${{ steps.version.outputs.version_name }}.apk
```

---

## 5. Google Play 上架清单

### 必交材料

- [ ] **AAB**（不是 APK）—— 流水线已产出
- [ ] 应用图标 512×512 PNG（`store/play-icon-512.png` 已生成，可替换）
- [ ] 特色图片 1024×500 PNG/JPG
- [ ] 手机截图 ≥2 张（建议 4 张：列表、详情、预警、设置）
- [ ] 简短说明（80 字符）+ 完整说明（4000 字符）
- [ ] **隐私政策 URL**（必须有，且可公开访问）
- [ ] 数据安全表单（本项目：不收集个人信息，仅访问网络）
- [ ] 内容分级问卷
- [ ] 目标受众与内容（含未成年人需符合 Families 政策）

### 审核红线（地震类应用特别注意）

| 红线 | 说明 |
|---|---|
| **不得声称是官方应用** | 标题/描述里不能出现"官方""气象局认证"等 |
| **必须有免责声明** | 明确"仅供参考，以官方发布为准"，本项目已在列表页和设置页内置 |
| **不得承诺预警准确性** | 描述里不要写"提前 X 秒预警"这类绝对表述 |
| **权限最小化** | 本项目只申请网络、通知、前台服务、安装包权限，均有明确用途 |
| **前台服务需说明** | Play 要求提交 `foregroundServiceType` 用途说明（选 dataSync 并说明"保持地震预警长连接"） |

### targetSdk 要求

Google Play 每年提高最低 targetSdk 要求。本项目 `targetSdk = 35`，
2026 年需关注是否要求 36。升级方式：改 `app/build.gradle.kts` 的 `compileSdk`/`targetSdk` + 回归测试。

---

## 6. 回滚方案

| 场景 | 做法 |
|---|---|
| 新版本有严重 bug | 1. 改 `update.json` 的 `minSupportedVersionCode` 为坏版本 code+1（强制降级到修复版）<br>2. 快速发一个修复版 |
| Release 资产传错了 | 删掉该 Release 与 tag，重打 tag（注意 versionCode 要再 +1） |
| update.json 写错了 | 直接改 main 分支的 `update.json` 并提交，5 分钟内生效（CDN 缓存） |
| 想让所有人暂停更新 | 把 `update.json` 的 `versionCode` 改回旧值 |

---

## 7. 流水线常见失败

| 报错 | 原因 | 解决 |
|---|---|---|
| `tag 与 gradle.properties 的版本号不一致` | 忘了改版本号就打了 tag | 改版本号后删 tag 重打：`git tag -d v0.0.2 && git push origin :v0.0.2` |
| `Keystore was tampered with` | base64 解出来不完整 | 重新 `base64 -w 0` 生成，注意不要有换行 |
| `未找到 release APK` | 构建失败但被忽略 | 看上一个 step 的日志；常见是 lint error 或 KSP 失败 |
| `Resource not accessible by integration` | 缺 `contents: write` 权限 | 检查 workflow 的 `permissions` |
| 回写 main 失败 | 分支保护规则禁止 bot 推送 | 在分支保护里允许 `github-actions[bot]`，或改成开 PR |
| `update.json` 提交了但 App 没感知 | CDN 缓存 | 等 5 分钟；App 已带时间戳参数，正常情况下 1 分钟内生效 |
