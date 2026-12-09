plugins {
    id("brumi.android.library")
}

android {
    namespace = "app.brumi.core.navigation"
}

dependencies {
    api(project(":core-model"))
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
