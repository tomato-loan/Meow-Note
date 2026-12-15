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
        versionCode = 1000
        versionName = "1.0.1"
        buildConfigField("String", "SITE_BASE", "\"https://note.tomato.loan\"")
        buildConfigField("String", "API_BASE", "\"https://note.tomato.loan/api\"")
        buildConfigField("long", "BUILD_TIME", "${System.currentTimeMillis()}L")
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
