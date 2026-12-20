pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "QuakeSense"

// ============================================================================
// 模块地图（新增模块请同步在这里 + 该模块 build.gradle.kts + docs/ARCHITECTURE.md）
// ============================================================================
include(":app")

include(":core:common")        // 通用工具、Result、震度/时间格式化
include(":core:network")       // Retrofit + Wolfx API + WebSocket 客户端
include(":core:database")      // Room 缓存 + DataStore 偏好
include(":core:data")          // Repository：把 network 与 database 组合起来
include(":core:designsystem")  // 主题、Design Token、震度色阶组件
include(":core:update")        // update.json 应用内更新
include(":core:location")      // 安卓系统定位（LocationManager，GPS+网络，无 GMS 依赖）
include(":core:seisjs")        // SeisJS 测站监测（WebSocket 观测数据，独立数据域）

include(":feature:list")       // 地震列表
include(":feature:detail")     // 地震详情
include(":feature:history")    // 历史地震查询（USGS FDSN 时间窗，v0.1.2）
include(":feature:stats")      // 地震统计（频次/震级分布/来源占比，v0.1.4）
include(":feature:eew")        // 紧急地震速报
include(":feature:settings")   // 设置
include(":feature:map")        // 震中地图（osmdroid，开源无 Key）
include(":feature:station")    // 测站监测（SeisJS 实时观测数据）
include(":feature:widget")     // 桌面小组件（最近地震，v0.1.4）
include(":feature:tsunami")    // 海啸预警页（v0.2.0，聚合海啸源）
