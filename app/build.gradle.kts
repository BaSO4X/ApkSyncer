// 工具链版本对齐 MiuiBackGestureHook：AGP 9.5.2 / Kotlin 2.4.21 / Gradle 9.9.2
// 只保留 UI 相关的 Miuix 依赖，模块（Xposed/LSPlt/native）的东西一概不要。
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.miuixdemo"

    // Miuix 0.9.5-beta03 的 AAR 要求 minCompileSdk=37 / minCompileMinorSdk=2
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.example.miuixdemo"
        minSdk = 36
        targetSdk = 37
        versionCode = 3
        versionName = "3.0"
    }

    buildFeatures {
        compose = true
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

    packaging {
        jniLibs.useLegacyPackaging = false
        jniLibs.excludes += "**/libandroidx.graphics.path.so"
    }
}

dependencies {
    implementation(libs.miuix.ui.android)
    implementation(libs.miuix.material.android)
    implementation(libs.miuix.blur.android)
    implementation(libs.miuix.glass.android)
    implementation(libs.miuix.preference.android)

    // 图标分两套：
    //   extended 粗图标（MiuixIcons.Sort 这类）来自 miuix-icons，只出到 rc02；
    //   Symbol 变量图标（MiuixIcons.Symbol.*）来自 miuix-icons-symbol，跟着 rc05 走。
    implementation(libs.miuix.icons.android)
    implementation(libs.miuix.icons.symbol.android)

    implementation(libs.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
}

