import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 正式签名可选配置：优先读 MelodyPlayer/keystore.properties，其次读环境变量
// （MELODY_KEYSTORE_FILE / MELODY_KEYSTORE_PASSWORD / MELODY_KEY_ALIAS / MELODY_KEY_PASSWORD）。
// 两者都没有时回退到 debug 签名，保证本地和 CI 无需密钥也能构建；密钥与密码不入库。
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        FileInputStream(keystorePropertiesFile).use { load(it) }
    }
}
val releaseKeystorePath = keystoreProperties.getProperty("storeFile")
    ?: System.getenv("MELODY_KEYSTORE_FILE")
val releaseKeystorePassword = keystoreProperties.getProperty("storePassword")
    ?: System.getenv("MELODY_KEYSTORE_PASSWORD")
val releaseKeyAlias = keystoreProperties.getProperty("keyAlias")
    ?: System.getenv("MELODY_KEY_ALIAS")
val releaseKeyPassword = keystoreProperties.getProperty("keyPassword")
    ?: System.getenv("MELODY_KEY_PASSWORD")
val releaseKeystoreFile = releaseKeystorePath?.takeIf { it.isNotBlank() }?.let { rootProject.file(it) }
val hasReleaseKeystore = releaseKeystoreFile?.exists() == true &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.melody.player"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.melody.player"
        minSdk = 24
        targetSdk = 35
        versionCode = 66
        versionName = "2.20.0"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ""
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 有正式密钥时用 release 签名，否则回退 debug 签名方便直接安装体验
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            // 单元测试里允许调用 android.util.Log 等空实现
            isReturnDefaultValues = true
        }
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// 受限网络（需要本地代理）时可传入 -PproxyHost=127.0.0.1 -PproxyPort=8080，
// 让联网单元测试也走代理；不影响应用本身的运行。
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    val host = project.findProperty("proxyHost") as String?
    val port = project.findProperty("proxyPort") as String?
    if (host != null && port != null) {
        systemProperty("http.proxyHost", host)
        systemProperty("http.proxyPort", port)
        systemProperty("https.proxyHost", host)
        systemProperty("https.proxyPort", port)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    implementation("androidx.media3:media3-common:1.4.1")
    implementation("androidx.media3:media3-datasource:1.4.1")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // 单元测试里 android.jar 的 org.json 是空实现，换成真实实现以便验证解析逻辑
    testImplementation("org.json:json:20240303")
}
