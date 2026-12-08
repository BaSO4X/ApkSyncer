# 应用自身代码：R8 已能从 manifest / Compose 推断入口，这里只保留全名便于崩溃栈定位。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Miuix 是基于 Compose 的库，Compose 的运行时反射与 @Composable 合成需要这些规则兜底。
# 不保留的话 release 包可能出现组合期崩溃或图标丢失。
-keep class top.yukonga.miuix.kmp.** { *; }
-dontwarn top.yukonga.miuix.kmp.**

# Compose 本身
-dontwarn androidx.compose.**

# Kotlin 协程
-dontwarn kotlinx.coroutines.**

# 反射读取系统属性（SyncViewModel.readMarketName 里用 SystemProperties.get）
-keep class android.os.SystemProperties { *; }
-dontwarn android.os.SystemProperties

# 序列化用的数据类字段名要保留，否则 JSON 读写会拿到 null
-keepclassmembers class com.apk.syncer.data.** {
    <fields>;
}
