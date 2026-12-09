// Screenshot tests with Roborazzi on Robolectric (JVM, no device needed).
plugins {
    id("io.github.takahirom.roborazzi")
}

dependencies {
    "testImplementation"(catalog.lib("robolectric"))
    "testImplementation"(catalog.lib("roborazzi"))
    "testImplementation"(catalog.lib("roborazzi-compose"))
    "testImplementation"(catalog.lib("roborazzi-junit-rule"))
    "testImplementation"(catalog.lib("compose-ui-test-junit4"))
    "debugImplementation"(catalog.lib("compose-ui-test-manifest"))
}

tasks.withType<Test>().configureEach {
    // Robolectric native graphics is required for Compose screenshots.
    systemProperty("robolectric.graphicsMode", "NATIVE")
    systemProperty("robolectric.pixelCopyRenderMode", "hardware")
    maxHeapSize = "3g"
}
