package com.ritmo.core.theme

import com.ritmo.core.theme.packages.ThemeFileSource
import java.io.File

/** Loads the real theme packages from the module's assets folder, without Android. */
object TestThemes {
    private val root: File =
        listOf(
            File("src/main/assets/ritmo-themes"),
            File("core-theme/src/main/assets/ritmo-themes"),
            File("../core-theme/src/main/assets/ritmo-themes"),
        ).first { it.isDirectory }

    val source = ThemeFileSource { path -> File(root, path).readText() }

    val registry: ThemeRegistry by lazy { ThemeRegistry(source, includeInternal = true) }

    val all: List<ThemeSpec> get() = registry.themes
}
