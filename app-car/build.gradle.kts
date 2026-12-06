plugins {
    id("ritmo.android.library")
}

android {
    namespace = "com.ritmo.car"
}

dependencies {
    implementation(project(":core-navigation"))
    implementation(project(":core-theme"))
    implementation(project(":core-map"))
}
