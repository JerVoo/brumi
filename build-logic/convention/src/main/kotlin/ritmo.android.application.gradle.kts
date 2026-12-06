plugins {
    id("com.android.application")
    id("org.jlleitschuh.gradle.ktlint")
}

android {
    compileSdk {
        version = release(RitmoBuild.COMPILE_SDK) { minorApiLevel = RitmoBuild.COMPILE_SDK_MINOR }
    }
    defaultConfig {
        minSdk = RitmoBuild.MIN_SDK
        targetSdk = RitmoBuild.TARGET_SDK
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    lint {
        warningsAsErrors = false
        abortOnError = true
        // local.properties is machine-local and never committed.
        disable += "PropertyEscape"
    }
}

dependencies {
    "testImplementation"(catalog.lib("junit"))
    "testImplementation"(catalog.lib("kotlinx-coroutines-test"))
}

// Modules without tests yet (placeholders) must not fail the build.
tasks.withType<Test>().configureEach { failOnNoDiscoveredTests = false }
