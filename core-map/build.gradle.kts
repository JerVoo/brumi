plugins {
    id("ritmo.android.library")
    id("ritmo.android.compose")
}

android {
    namespace = "com.ritmo.core.map"
}

dependencies {
    api(project(":core-theme"))
}
