plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.zhenzhi.quakesense.core.location"
    compileSdk = 35

    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // 只依赖 core:common（拿 LocationSource / AppDispatchers / AppLog），
    // 不依赖 network —— 设备定位与 Wolfx 网络 API 解耦，避免反向依赖。
    api(project(":core:common"))

    testImplementation(libs.junit)
}
