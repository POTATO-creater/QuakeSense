// ============================================================================
// 根构建脚本 —— 只声明插件，不做具体配置（具体配置在各模块内）
// ============================================================================
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

// 一键清理：./gradlew clean
tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
