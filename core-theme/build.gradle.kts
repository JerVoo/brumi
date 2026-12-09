plugins {
    id("brumi.android.library")
    id("brumi.android.compose")
    id("brumi.screenshot")
    id("brumi.serialization")
}

android {
    namespace = "app.brumi.core.theme"
}

dependencies {
    api(project(":core-model"))
    testImplementation(libs.robolectric)
}
