plugins {
    id("brumi.android.library")
    id("brumi.android.compose")
    id("brumi.hilt")
}

android {
    namespace = "app.brumi.car"
}

dependencies {
    api(project(":core-model"))
    api(project(":core-navigation"))
    api(project(":core-theme"))
    api(project(":core-map"))
    api(libs.androidx.car.app)
    // Battery, tank and range from a phone-projected (Android Auto) car.
    implementation(libs.androidx.car.app.projected)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.car.app.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
