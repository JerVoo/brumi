plugins {
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

dependencies {
    "implementation"(catalog.lib("hilt-android"))
    "ksp"(catalog.lib("hilt-compiler"))
}
