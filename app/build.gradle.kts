import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

val currentBuildTime: String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

android {
    namespace = "com.mockrun.app"
    // ADB tests default to .uitest. The opt-in target is the offline fixture only.
    testBuildType = if (providers.gradleProperty("fgnMotionQaInstrumentation").orNull == "true") "motionQa" else "debug"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mockrun.app"
        minSdk = 29
        targetSdk = 34
        versionCode = 87
        versionName = "v2.8.0-beta.1"
        buildConfigField("String", "BUILD_TIME", "\"$currentBuildTime\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".uitest"
            versionNameSuffix = "-ui"
        }
        // Isolated render/gesture fixture. Never publish this build type.
        create("motionQa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".qa272"
            versionNameSuffix = "-motion-qa"
            matchingFallbacks += "debug"
        }
        create("preview") {
            initWith(getByName("debug"))
            isDebuggable = false
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            matchingFallbacks += "debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Release APKs are signed outside Gradle after verification and alignment.
            signingConfig = null
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    sourceSets["preview"].res.srcDir("src/debug/res")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // 16 KB page size（Android 16+）要求 native 库按 16 KB 对齐。真机 Android 17 实测会弹
    // 「此应用不符合 16 KB 对齐要求」（libandroidx.graphics.path.so 未对齐）。
    // useLegacyPackaging=false → .so 以未压缩方式存储，交给 zipalign 处理对齐。
    // 注：AGP 需 ≥ 8.5.1 才会自动使用 `zipalign -P 16`；本工程是 8.2.2，
    //     这一步只把打包方式摆正，彻底消除告警还需升级 AGP。
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
        jniLibs { useLegacyPackaging = false }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests {
            // Robolectric 需要 android 资源与 manifest，否则测试里 Context/Resources 为空
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // OSMDroid (open source map, no API key required)
    implementation(libs.osmdroid.android)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Gson
    implementation(libs.gson)

    // AndroidLiquidGlass backdrop material, adapted locally for Compose 1.7.
    implementation(project(":backdrop"))

    // LSPosed / Xposed API (compileOnly, never pack into dex)
    compileOnly("de.robv.android.xposed:api:82")

    // Instrumentation only: match the versions already resolved by the app runtime.
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation("androidx.test:runner:1.5.0")
    androidTestImplementation("androidx.core:core-ktx:1.13.1")
    androidTestImplementation("androidx.collection:collection:1.4.4")

    // ---- 单元测试 ----
    testImplementation(libs.junit)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
