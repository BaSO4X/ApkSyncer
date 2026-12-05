// 根目录只声明插件版本，不应用到任何模块。
//
// 两个关键点：
// 1. AGP 9 起 Kotlin 是内置的，不能再 apply org.jetbrains.kotlin.android，
//    否则报 "Cannot add extension with name 'kotlin'"。
// 2. AGP 9.5 自带的是 KGP 2.2.10，而 Miuix 0.9.5-rc04 是 Kotlin 2.5.0 编的，
//    所以这里用 apply false 的方式把 KGP 版本顶到 2.5.0。
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.android") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
