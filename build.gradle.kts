// 顶层构建脚本：只声明插件与版本，不在这里 apply。
// AGP 9 已内置 Kotlin 支持，因此不需要再应用 org.jetbrains.kotlin.android。
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
