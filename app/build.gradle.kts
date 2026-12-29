plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The release key lives outside the repository; without it, release builds come out unsigned.
val keystore = providers.environmentVariable("HARMONIOUS_KEYSTORE").orNull

android {
    namespace = "app.harmonious.tv"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.harmonious.tv"
        minSdk = 28
        targetSdk = 37
        versionCode = 4
        versionName = "1.2.1"
    }

    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = providers.environmentVariable("HARMONIOUS_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("HARMONIOUS_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("HARMONIOUS_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            // Shrunk and optimized, which matters for smoothness on modest TVs.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Newer releases need compileSdk 37.1 or later.
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.tv:tv-material:1.1.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation("org.jellyfin.sdk:jellyfin-core:1.9.4")
    // The SDK logs through SLF4J but leaves adding it to the app; without it the first request crashes.
    implementation("org.slf4j:slf4j-api:2.0.20")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
}
