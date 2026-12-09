plugins {
    id("ritmo.android.library")
    id("ritmo.android.compose")
    id("ritmo.hilt")
}

android {
    namespace = "com.ritmo.car"
}

dependencies {
    api(project(":core-model"))
    api(project(":core-navigation"))
    api(project(":core-theme"))
    api(project(":core-map"))
    api(libs.androidx.car.app)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.car.app.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
