plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.jason.discordcompressor"
    compileSdkVersion("android-37.2")

    defaultConfig {
        applicationId = "com.jason.discordcompressor"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // jvmTarget defaults from compileOptions.targetCompatibility under
    // built-in Kotlin; no separate kotlinOptions block needed.

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // ffmpeg-kit: arthenica/ffmpeg-kit was archived/retired (July 2026); Maven Central pulled
    // its original binaries. This is the community-maintained continuation — same package
    // (com.arthenica.ffmpegkit) and API, republished under a new Maven group ID. The
    // "full-gpl" variant is the one that bundles libx264, which is required for the two-pass
    // + x264-params psy-RD/AQ tuning this app depends on (rules out plain MediaCodec hardware
    // encoding). GPL-3.0 licensed; fine for this personal, non-distributed app.
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.9")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
