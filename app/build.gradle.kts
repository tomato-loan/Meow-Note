plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.tomato.miaoji"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.tomato.miaoji"
        minSdk = 24
        targetSdk = 37
        versionCode = 1004
        versionName = "1.1.2"
        buildConfigField("String", "SITE_BASE", "\"https://note.tomato.loan\"")
        // 仅本机联调：设置环境变量 MJ_TEST_API 时接口指向隔离的测试服务并允许明文；正式打包不设置，始终用线上地址
        val testApi = System.getenv("MJ_TEST_API")
        buildConfigField("String", "API_BASE", "\"${testApi ?: "https://note.tomato.loan/api"}\"")
        manifestPlaceholders["cleartext"] = if (testApi != null) "true" else "false"
        buildConfigField("long", "BUILD_TIME", "${System.currentTimeMillis()}L")
        // 拍照识字的离线模型带原生库：只打包手机用的两种 ARM 架构，控制安装包体积（x86_64 模拟器靠系统自带的 ARM 转译运行）
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("MJ_KEYSTORE") ?: "miaoji.jks")
            storePassword = System.getenv("MJ_KS_PASS") ?: ""
            keyAlias = "miaoji"
            keyPassword = System.getenv("MJ_KS_PASS") ?: ""
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.mlkit.text.chinese)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
