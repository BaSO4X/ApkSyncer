import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/**
 * 发布签名配置。
 *
 * 密钥库不放在仓库里，来源有两种，按优先级：
 *   1. SIGNING_KEY_STORE_BASE64 —— CI 用，GitHub Secrets 里的 base64 字符串，
 *      构建时解码到 build/ 下的临时文件（不在版本库内，构建结束随 workspace 丢弃）；
 *   2. keystore.properties —— 本地开发用，只在自己机器上存在，反正不会提交。
 *
 * 两者都缺失时 release 不带 signingConfig，产出 unsigned APK。
 * 这样 clone 下来直接 ./gradlew assembleRelease 不会报错，
 * 但也装不上 —— 正式发布必须走 CI 或自己配好本地密钥。
 */
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingValue(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: keystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

// CI 传的是 base64 内容，先落成文件再交给 signingConfig
val keystoreBase64 = signingValue("SIGNING_KEY_STORE_BASE64", "storeBase64")
val decodedKeystore: File? = keystoreBase64?.let { raw ->
    val out = layout.buildDirectory.file("signing/release.jks").get().asFile
    out.parentFile.mkdirs()
    out.writeBytes(Base64.getMimeDecoder().decode(raw))
    out
}

val releaseStoreFile: File? = decodedKeystore
    ?: signingValue("SIGNING_KEY_STORE_FILE", "storeFile")?.let { rootProject.file(it) }
val releaseStorePassword = signingValue("SIGNING_KEY_STORE_PASSWORD", "storePassword")
val releaseKeyAlias = signingValue("SIGNING_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = signingValue("SIGNING_KEY_PASSWORD", "keyPassword")
val hasReleaseSigning = releaseStoreFile?.exists() == true &&
    releaseStorePassword != null &&
    releaseKeyAlias != null &&
    releaseKeyPassword != null

android {
    namespace = "com.apk.syncer"

    // Miuix 0.9.5-rc05 的 AAR 要求 minCompileSdk=37 / minCompileMinorSdk=2
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.apk.syncer"
        minSdk = 36
        targetSdk = 37
        // 版本规则：0.1.x，versionCode 从 5 开始递增。
        // 每次发版两者一起加，versionCode 必须单调递增，否则装不上覆盖包。
        versionCode = 5
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                // 关掉 v1（JAR）签名：minSdk 36 不需要它，v2/v3 足够，
                // 少一个签名块能让 APK 小一点点，也避免旧工具误判。
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            // debug 用默认调试签名，便于本地直接装
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
