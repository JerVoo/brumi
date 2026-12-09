import java.util.Properties

plugins {
    id("ritmo.android.application")
    id("ritmo.android.compose")
    id("ritmo.hilt")
    id("ritmo.screenshot")
    id("ritmo.serialization")
}

// Release signing for sideloading. Values come from local.properties or environment variables, never from git.
val localProps =
    Properties().apply {
        rootProject
            .file("local.properties")
            .takeIf { it.exists() }
            ?.inputStream()
            ?.use { load(it) }
    }

fun secret(name: String): String? = System.getenv(name) ?: localProps.getProperty(name)

android {
    namespace = "com.ritmo"

    defaultConfig {
        applicationId = "com.ritmo"
        // CI sets these: the commit count as version code (always rising), the tag as version name.
        versionCode = System.getenv("RITMO_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("RITMO_VERSION_NAME") ?: "0.1.0"
        // Map, search and routing servers. Defaults are public services until our own servers run (phase 2).
        buildConfigField(
            "String",
            "TILES_URL",
            "\"${secret("RITMO_TILES_URL") ?: "https://tiles.openfreemap.org/planet"}\"",
        )
        buildConfigField(
            "String",
            "GLYPHS_URL",
            "\"${secret("RITMO_GLYPHS_URL") ?: "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"}\"",
        )
        buildConfigField("String", "PHOTON_URL", "\"${secret("RITMO_PHOTON_URL") ?: "https://photon.komoot.io"}\"")
        buildConfigField(
            "String",
            "VALHALLA_URL",
            "\"${secret("RITMO_VALHALLA_URL") ?: "https://valhalla1.openstreetmap.de"}\"",
        )
    }

    signingConfigs {
        val storePath = secret("RITMO_KEYSTORE_PATH")
        if (storePath != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = secret("RITMO_KEYSTORE_PASSWORD")
                keyAlias = secret("RITMO_KEY_ALIAS")
                keyPassword = secret("RITMO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // The Ritmo server (reports, traffic). In the emulator 10.0.2.2 is the computer running `server/`.
            buildConfigField("String", "RITMO_URL", "\"${secret("RITMO_SERVER_URL") ?: "http://10.0.2.2:8080"}\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            // Empty until our own server runs: reports and live traffic are then switched off.
            buildConfigField("String", "RITMO_URL", "\"${secret("RITMO_SERVER_URL") ?: ""}\"")
        }
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":app-car"))
    implementation(project(":core-model"))
    implementation(project(":core-theme"))
    implementation(project(":core-map"))
    implementation(project(":core-navigation"))
    implementation(project(":core-data"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.androidx.test.core)
}
