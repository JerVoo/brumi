plugins {
    id("ritmo.android.library")
}

android {
    namespace = "com.ritmo.core.navigation"
}

dependencies {
    api(project(":core-model"))
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
