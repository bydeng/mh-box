plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val ciVersionCode = providers.environmentVariable("MHBOX_VERSION_CODE")
    .orNull
    ?.toIntOrNull()
val ciVersionName = providers.environmentVariable("MHBOX_VERSION_NAME").orNull
val releaseKeystorePath = providers.environmentVariable("MHBOX_SIGNING_KEYSTORE").orNull
val releaseSigningPassword = providers.environmentVariable("MHBOX_SIGNING_PASSWORD").orNull
val kernelVersion = file("libs/kernel-version.txt")
    .takeIf { it.isFile }
    ?.readText()
    ?.trim()
    .orEmpty()
    .ifBlank { "unknown" }
val kernelCommit = file("libs/kernel-commit.txt")
    .takeIf { it.isFile }
    ?.readText()
    ?.trim()
    .orEmpty()
    .ifBlank { "unknown" }
val kernelSha256 = file("libs/kernel-sha256.txt")
    .takeIf { it.isFile }
    ?.readText()
    ?.trim()
    .orEmpty()
    .ifBlank { "unknown" }

android {
    namespace = "io.singbox.compose"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.bydeng.mhbox"
        minSdk = 26
        targetSdk = 35
        versionCode = ciVersionCode ?: 1
        versionName = ciVersionName ?: "0.1.0"
        buildConfigField("String", "CORE_VERSION", "\"$kernelVersion\"")
        buildConfigField("String", "CORE_COMMIT", "\"$kernelCommit\"")
        buildConfigField("String", "CORE_SHA256", "\"$kernelSha256\"")

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (!releaseKeystorePath.isNullOrBlank() && !releaseSigningPassword.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = releaseSigningPassword
                keyAlias = "mh-box"
                keyPassword = releaseSigningPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    // Built from the pinned mihomo source by scripts/build-mihomo-bridge.sh.
    // Conditional inclusion keeps JVM-only unit tests usable without the NDK;
    // assemble tasks below require the generated AAR before packaging.
    val mihomoBridge = file("libs/mihomo-mobile.aar")
    if (mihomoBridge.isFile) implementation(files(mihomoBridge))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

tasks.matching { it.name.startsWith("assemble") }.configureEach {
    doFirst {
        check(file("libs/mihomo-mobile.aar").isFile) {
            "Missing app/libs/mihomo-mobile.aar; run scripts/build-mihomo-bridge.sh first"
        }
    }
}
