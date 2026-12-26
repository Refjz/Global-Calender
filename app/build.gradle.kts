import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing. Put your keystore details in keystore.properties (never committed;
// copy keystore.properties.example) or in the KEYSTORE_* environment variables (CI).
// Without either, release builds are left unsigned and Android Studio's
// "Generate Signed App Bundle / APK" wizard can still sign them.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key) ?: System.getenv(env)
val releaseStoreFile = signingValue("storeFile", "KEYSTORE_FILE")

android {
    namespace = "app.kalenderglobal"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.kalenderglobal"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "0.5.1"
        // Where updated Culture Packs are fetched from: the pack files on the main branch.
        // Bump a pack's "version" and merge to main to ship corrected holidays to every user.
        // Empty = bundled packs only.
        buildConfigField(
            "String", "PACK_BASE_URL",
            "\"https://raw.githubusercontent.com/refjz/global-calender/main/core/src/main/resources/packs\"",
        )
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // R8 shrinks and obfuscates code; the mapping file is written to
            // build/outputs/mapping/release/mapping.txt and also packed into the AAB,
            // so Play Console picks it up automatically.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Native libs come from dependencies (Ads SDK, Compose). Pack their debug
            // symbols into the AAB so Play can symbolicate native crashes and ANRs.
            ndk {
                debugSymbolLevel = "FULL"
            }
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    implementation(libs.play.billing)
    implementation(libs.play.review)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.junit)
    // Android behaviour (alarms, jobs, screens) in plain unit tests, no phone needed.
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
