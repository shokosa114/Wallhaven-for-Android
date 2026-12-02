plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * 从本地 keystore/RELEASE_KEY.txt 读取签名凭据。
 *
 * 该目录已进 .gitignore，密码不会出现在源码或仓库里。
 * 文件格式（每行 `键: 值`）：
 *   storePass: xxx
 *   keyPass:   xxx
 */
fun readLocalProp(key: String): String? {
    val f = File(rootDir, "keystore/RELEASE_KEY.txt")
    if (!f.exists()) return null
    return f.readLines()
        .firstOrNull { it.substringBefore(":").trim() == key }
        ?.substringAfter(":")
        ?.trim()
        ?.ifBlank { null }
}

android {
    namespace = "dev.wallhaven.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "dev.wallhaven.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        create("release") {
            // 密钥与密码一律从环境变量或本地文件读取，绝不写进源码。
            // 仓库公开时，源码里的密码等于把签名私钥交出去。
            val ksPath = System.getenv("WH_KEYSTORE") ?: "${rootDir}/keystore/release.jks"
            val ks = file(ksPath)
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("WH_STORE_PASS")
                    ?: readLocalProp("storePass")
                keyAlias = System.getenv("WH_KEY_ALIAS") ?: "wallhaven"
                keyPassword = System.getenv("WH_KEY_PASS")
                    ?: readLocalProp("keyPass")
            }
            // minSdk 24 需要 v1（JAR）签名才能在 Android 7 上安装
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
        getByName("debug") {
            // 默认会往 ~/.android 写，这里固定到项目内，避免权限问题
            val dks = file(
                System.getenv("WH_DEBUG_KEYSTORE")
                    ?: "${rootDir}/keystore/debug.keystore"
            )
            if (dks.exists()) {
                storeFile = dks
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val sc = signingConfigs.getByName("release")
            signingConfig = if (sc.storeFile != null) sc else signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.logging", "stdout")
                // Robolectric 的下载锁文件硬编码在 user.home 下，
                // 这里把 user.home 指到项目目录，规避主目录写入受限
                it.systemProperty("user.home", "${rootDir}/build/robo-home")
                it.systemProperty("java.io.tmpdir", "${rootDir}/build/tmp")
            }
        }
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "META-INF/DEPENDENCIES",
            "META-INF/INDEX.LIST"
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.navigation:navigation-compose:2.8.5")


    // 网络
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // 图片
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")

    // HTML 解析（标签页）
    implementation("org.jsoup:jsoup:1.18.3")

    // 本地存储
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    implementation("androidx.paging:paging-runtime:3.3.5")
    implementation("androidx.paging:paging-compose:3.3.5")

    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")

    // Compose UI 在 JVM 上的布局测量（无需模拟器）
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
}
