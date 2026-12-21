plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.paparazzi)
}

android {
    namespace = "com.offlineshorts.studio"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.offlineshorts.studio"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "1.4.1"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("String", "UPDATE_URL", "\"https://engibrahim527.github.io/offline-shorts-studio/\"")
    }

    signingConfigs {
        // Release signing is read from environment variables so no secret ever lives in the repo.
        // Without them the release build falls back to the debug key (fine for sideloading/testing).
        create("release") {
            val ks = System.getenv("SIGNING_KEYSTORE")
            if (!ks.isNullOrBlank() && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            } else {
                // A fixed key kept in the repo, so every CI build installs over the previous one
                // (a fresh CI runner would otherwise sign each build with a new debug key).
                // For store releases set the SIGNING_* secrets instead.
                storeFile = file("signing/sideload.jks")
                storePassword = "shortsstudio"
                keyAlias = "sideload"
                keyPassword = "shortsstudio"
            }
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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "3g"
                it.systemProperty("fontsDir", file("src/main/assets/fonts").absolutePath)
                it.systemProperty("assetsDir", file("src/main/assets").absolutePath)
                System.getProperty("stillsDir")?.let { d -> it.systemProperty("stillsDir", d) }
            }
        }
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
}
