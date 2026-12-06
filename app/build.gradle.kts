plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.miuixdemo"

    // Miuix 0.9.5-rc04 的 AAR 要求 minCompileSdk=37 / minCompileMinorSdk=2
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.example.miuixdemo"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "2.0"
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
    // Miuix UI
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc04")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc04")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    // FileProvider，用于把 zip 通过系统分享出去
    implementation("androidx.core:core-ktx:1.19.1")
    // 轻量 HTTP server：让另一台手机能拉清单和 APK
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
