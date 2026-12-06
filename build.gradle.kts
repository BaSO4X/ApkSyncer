// 根目录只声明插件，版本统一由 gradle/libs.versions.toml 管
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
