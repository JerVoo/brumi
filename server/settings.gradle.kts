// The Ritmo backend: a separate Gradle build next to the Android app. Build with `../gradlew -p server build`.
rootProject.name = "ritmo-server"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}
