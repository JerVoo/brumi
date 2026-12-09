/**
 * Hard rule from CLAUDE.md: screen code never hardcodes colours, shapes, fonts or icons.
 * Everything must come from ThemeSpec. This check scans the screen layers (phone and car)
 * and fails the build when it finds a forbidden construct.
 */
tasks.register("checkThemeUsage") {
    group = "verification"
    description = "Fails when screen code contains hardcoded colours, shapes, fonts or icons."
    val screenDirs = listOf("app-phone/src/main", "app-car/src/main").map { layout.projectDirectory.dir(it) }
    val root = rootDir
    inputs.files(screenDirs.map { fileTree(it) { include("**/*.kt") } })
    doLast {
        val forbidden = listOf(
            Regex("""\bColor\(\s*0x""") to "hex colour",
            Regex("""\bColor\.(Red|Blue|Green|White|Black|Gray|Yellow|Cyan|Magenta|DarkGray|LightGray)\b""") to "named colour",
            Regex("""\b(RoundedCornerShape|CutCornerShape|CircleShape|RectangleShape)\b""") to "shape",
            Regex("""\bFontFamily\.""") to "font family",
            Regex("""\bIcons\.(Default|Filled|Outlined|Rounded|Sharp|TwoTone)\b""") to "material icon",
            Regex("""\bMaterialTheme\.colorScheme\b""") to "Material colour (use BrumiTheme tokens)",
        )
        val problems = mutableListOf<String>()
        screenDirs.forEach { dir ->
            dir.asFile.takeIf { it.exists() }?.walkTopDown()?.filter { it.extension == "kt" }?.forEach { file ->
                file.readLines().forEachIndexed { i, line ->
                    if (line.trimStart().startsWith("//")) return@forEachIndexed
                    forbidden.forEach { (regex, what) ->
                        if (regex.containsMatchIn(line)) {
                            problems += "${file.relativeTo(root)}:${i + 1}: $what -> ${line.trim()}"
                        }
                    }
                }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException("Hardcoded styling found in screen code:\n" + problems.joinToString("\n"))
        }
    }
}
