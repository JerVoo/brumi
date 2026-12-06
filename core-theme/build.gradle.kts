plugins {
    id("ritmo.android.library")
    id("ritmo.android.compose")
    id("ritmo.screenshot")
    id("ritmo.serialization")
}

android {
    namespace = "com.ritmo.core.theme"
}

dependencies {
    api(project(":core-model"))
    testImplementation(libs.robolectric)
}
