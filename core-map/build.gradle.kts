plugins {
    id("ritmo.android.library")
    id("ritmo.android.compose")
}

android {
    namespace = "com.ritmo.core.map"
}

dependencies {
    api(project(":core-theme"))
    implementation(libs.maplibre.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
