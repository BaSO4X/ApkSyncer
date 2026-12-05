plugins {
    id("com.android.application")
    // Compose 编译器插件（AGP 9 下仍然要单独应用这一个）
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.miuixdemo"

    // Miuix 0.9.5-rc04 的 AAR 元数据写着 minCompileSdk=37 / minCompileMinorSdk=2，
    // 所以必须是 37.2 这个 minor 版本，只写 37 会编译失败。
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

    // AGP 9 移除了 android.kotlinOptions；Kotlin 的 jvmTarget 会自动跟随这里
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    // 核心组件：MiuixTheme / Scaffold / SmallTopAppBar / Card / Button / NavigationBar / Text
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc04")
    // 图标：MiuixIcons.Symbol.*（rc04 起旧的 miuix-icons 已删除，改成 icons-symbol）
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc04")

    implementation("androidx.activity:activity-compose:1.13.0")
}
