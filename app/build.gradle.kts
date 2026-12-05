plugins {
    id("com.android.application")
    // Compose 编译器插件（AGP 9 下仍需单独应用这一个）
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.miuixdemo"

    // Miuix 0.9.5-rc04 的 AAR 元数据写着 minCompileSdk=37 / minCompileMinorSdk=2，
    // 必须是 37.2 这个 minor 版本，只写 37 会编译失败。
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.example.miuixdemo"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    // 核心组件：MiuixTheme / Scaffold / SmallTopAppBar / Card / Button / Text / SmallTitle
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc04")
    // 图标：MiuixIcons.Symbol.*（rc04 起旧的 miuix-icons 已删除）
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc04")
    // 液态玻璃：GlassNavigationBar 等（内部会传递 miuix-blur / miuix-material）
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc04")

    implementation("androidx.activity:activity-compose:1.13.0")
}
