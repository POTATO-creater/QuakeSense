import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// ============================================================================
// 版本号 —— 唯一来源是 gradle.properties 里的 app.version.code / app.version.name
// 发版流程：改 gradle.properties → 改 docs/CHANGELOG.md → git tag v0.0.2 → push
// versionCode 每次发布必须 +1，App 更新比对（update.json）就靠它
// ============================================================================
val appVersionCode = providers.gradleProperty("app.version.code")
    .getOrElse("1").toInt()
val appVersionName = providers.gradleProperty("app.version.name")
    .getOrElse("0.0.1")

// ============================================================================
// update.json 地址 —— 来自 gradle.properties 的 owner/repo
// ============================================================================
val ghOwner = providers.gradleProperty("quakemonitor.github.owner").getOrElse("YOUR_GITHUB_USER")
val ghRepo = providers.gradleProperty("quakemonitor.github.repo").getOrElse("QuakeSense")
val ghBranch = providers.gradleProperty("quakemonitor.github.branch").getOrElse("main")
val ghRepoSlug = "$ghOwner/$ghRepo"
val updateJsonUrl = "https://raw.githubusercontent.com/$ghRepoSlug/$ghBranch/update.json"

// ============================================================================
// 签名配置：优先读环境变量（CI），其次读 keystore.properties（本地），都没有就用 debug 签名
// 绝不把密钥写进仓库
// ============================================================================
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) FileInputStream(f).use { load(it) }
}

fun secret(envKey: String, propKey: String): String? =
    System.getenv(envKey) ?: keystoreProps.getProperty(propKey)

val releaseStoreFile = secret("SIGNING_STORE_FILE", "storeFile")
val hasReleaseKeystore = !releaseStoreFile.isNullOrBlank() && rootProject.file(releaseStoreFile).exists()

android {
    namespace = "com.zhenzhi.quakesense"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zhenzhi.quakesense"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resourceConfigurations += listOf("zh", "ja", "en")

        buildConfigField("String", "UPDATE_JSON_URL", "\"$updateJsonUrl\"")
        buildConfigField("String", "GITHUB_REPO", "\"$ghRepoSlug\"")
        buildConfigField("long", "BUILD_TIME_MS", "${System.currentTimeMillis()}L")
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = secret("SIGNING_STORE_PASSWORD", "storePassword")
                keyAlias = secret("SIGNING_KEY_ALIAS", "keyAlias")
                keyPassword = secret("SIGNING_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isMinifyEnabled = false
        }
        release {
            // v0.0.1 先不开混淆：避免序列化/反射在 R8 下被裁掉导致崩溃
            // 上线稳定后把下面两行打开，并按 docs/RELEASE.md 校验 proguard 规则
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 有正式密钥就用正式签名；没有（比如别人 fork 后直接跑 CI）就退回 debug 签名，
            // 保证产物是可安装的 APK 而不是 unsigned 包。
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = false
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:update"))

    implementation(project(":feature:list"))
    implementation(project(":feature:detail"))
    implementation(project(":feature:eew"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.navigation.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
}
