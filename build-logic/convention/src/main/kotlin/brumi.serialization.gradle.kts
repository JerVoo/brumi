plugins {
    id("org.jetbrains.kotlin.plugin.serialization")
}

dependencies {
    "implementation"(catalog.lib("kotlinx-serialization-json"))
}
