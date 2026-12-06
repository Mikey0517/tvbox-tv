plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.tvbox"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.tvbox"
        // tv-material 1.1.0 / compose-foundation 1.10.3 的 AAR 声明 minSdkVersion=23，
        // 21 会被 manifest merger 直接拒绝，因此这里取 23。
        minSdk = 23
        targetSdk = 37
        versionCode = 70
        versionName = "0.10.6"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // 更新检查要读 BuildConfig.VERSION_CODE
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    // Material 图标（Home / History / Refresh / PlayArrow 等），比手写字形清楚
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tv.foundation)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    // spider jar 里的解析器/加固壳会直接引用 Gson（宿主得提供，跟 TVBox/FongMi 保持一致）
    implementation(libs.gson)
    // 扫码推送：把推送地址渲染成二维码
    implementation(libs.zxing.core)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.ui.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
