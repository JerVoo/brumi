pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Ritmo"

include(
    ":app-phone",
    ":app-car",
    ":core-model",
    ":core-theme",
    ":core-map",
    ":core-navigation",
    ":core-data",
    ":data-routing",
    ":data-search",
    ":data-traffic",
    ":data-reports",
    ":data-speed",
)
