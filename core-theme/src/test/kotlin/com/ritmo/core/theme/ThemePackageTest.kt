package com.ritmo.core.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ritmo.core.model.LaneDirection
import com.ritmo.core.model.Maneuver
import com.ritmo.core.model.ReportType
import com.ritmo.core.theme.icons.Glyph
import com.ritmo.core.theme.packages.ThemeFileSource
import com.ritmo.core.theme.packages.ThemePackageException
import com.ritmo.core.theme.packages.ThemePackageLoader
import com.ritmo.core.theme.slots.DefaultSlots
import com.ritmo.core.theme.tokens.ThemeVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ThemePackageTest {
    private val themes = TestThemes.all

    @Test
    fun `catalogue starts with the classic themes, has all prototype themes and ends with the test theme`() {
        val ids = themes.map { it.id }
        assertEquals(listOf("klassiek-licht", "klassiek-donker", "klassiek-nacht"), ids.take(3))
        assertEquals("test-pixel", ids.last())
        assertTrue(themes.single { it.id == "test-pixel" }.internal)
        // The 43 themes of the prototype (prototypes/telefoon.html), each once.
        assertEquals(43, ids.count { it != "test-pixel" })
        assertEquals(ids.size, ids.toSet().size)
        listOf("pixel-rpg", "retro-arcade", "steampunk", "cyberpunk", "kerst", "halloween", "e-ink").forEach {
            assertTrue("$it missing", it in ids)
        }
    }

    @Test
    fun `internal themes are hidden when not included`() {
        val release = ThemeRegistry(TestThemes.source, includeInternal = false)
        assertTrue(release.themes.none { it.internal })
        assertEquals("klassiek-licht", release["test-pixel"].id)
    }

    @Test
    fun `every theme has a day and a night variant and the night variant is dark`() {
        themes.forEach { theme ->
            assertTrue("${theme.id}: night variant must be dark", theme.night.colors.isDark)
        }
    }

    @Test
    fun `every theme has a colour and an icon for every report type`() {
        themes.forEach { theme ->
            ReportType.entries.forEach { type ->
                assertTrue("${theme.id}: no icon for ${type.key}", theme.icons.has(type.key))
                listOf(theme.day, theme.night).forEach { v ->
                    assertTrue("${theme.id}/${v.id}: no colour for ${type.key}", v.reportColors.containsKey(type))
                }
            }
        }
    }

    @Test
    fun `every theme has icons for all manoeuvres, lanes and buttons`() {
        val uiKeys =
            listOf(
                "menu",
                "search",
                "pin",
                "volume",
                "volume_off",
                "zoom_in",
                "zoom_out",
                "locate",
                "traffic",
                "report",
                "pin_add",
                "close",
                "back",
                "clock",
            )
        val keys = Maneuver.entries.map { it.iconKey } + LaneDirection.entries.map { it.iconKey } + uiKeys
        themes.forEach { theme -> keys.forEach { assertTrue("${theme.id}: no icon '$it'", theme.icons.has(it)) } }
    }

    @Test
    fun `pixel themes draw every icon in pixels, never a smooth fallback`() {
        val classic = themes.single { it.id == "klassiek-licht" }.icons
        val keys = classic.keys
        themes.filter { "pixel" in it.icons.setIds }.forEach { theme ->
            keys.forEach { key ->
                assertTrue("${theme.id}: '$key' is not a pixel icon", theme.icons[key] is Glyph.Pixels)
            }
        }
    }

    @Test
    fun `test theme overrides at least four slots and has a texture`() {
        val test = themes.single { it.id == "test-pixel" }
        assertTrue(
            test.overriddenSlots.containsAll(listOf("navigationHud", "vehicle", "instructionBanner", "mapMarker")),
        )
        assertTrue(test.texture != null)
        assertNotSame(DefaultSlots.vehicle, test.slots.vehicle)
        assertNotSame(DefaultSlots.navigationHud, test.slots.navigationHud)
        assertNotSame(DefaultSlots.instructionBanner, test.slots.instructionBanner)
        assertNotSame(DefaultSlots.mapMarker, test.slots.mapMarker)
    }

    @Test
    fun `klassiek licht and donker use the default slots, the early themes replace components`() {
        themes.filter { it.id in listOf("klassiek-licht", "klassiek-donker") }.forEach { theme ->
            assertSame(DefaultSlots.vehicle, theme.slots.vehicle)
            assertTrue(theme.overriddenSlots.isEmpty())
        }
        val early = listOf("klassiek-nacht", "pixel-rpg", "retro-arcade", "steampunk", "cyberpunk", "test-pixel")
        themes.filter { it.id in early }.forEach { theme ->
            assertTrue("${theme.id} should replace components", theme.overriddenSlots.size >= 3)
            assertNotSame("${theme.id} vehicle", DefaultSlots.vehicle, theme.slots.vehicle)
        }
    }

    @Test
    fun `visible themes are distinguishable by day and by night`() {
        val visible = themes.filter { !it.internal }
        visible.forEach { a ->
            visible.filter { it.id > a.id }.forEach { b ->
                assertTrue("${a.id} and ${b.id} look the same by day", a.day != b.day)
                assertTrue("${a.id} and ${b.id} look the same at night", a.night != b.night)
            }
        }
    }

    @Test
    fun `games themes rearrange the navigation screen`() {
        listOf("pixel-rpg", "retro-arcade").forEach { id ->
            assertNotSame(id, DefaultSlots.navigationHud, themes.single { it.id == id }.slots.navigationHud)
        }
    }

    @Test(expected = ThemePackageException::class)
    fun `unknown slot style is rejected`() {
        val broken =
            ThemeFileSource { path ->
                val text = TestThemes.source.read(path)
                if (path ==
                    "themes/klassiek-licht.json"
                ) {
                    text.replace("\"borderWidth\"", "\"slots\": {\"vehicle\": \"bestaat-niet\"},\n  \"borderWidth\"")
                } else {
                    text
                }
            }
        ThemePackageLoader(broken).load("klassiek-licht")
    }

    @Test
    fun `colour parsing supports rgb and argb`() {
        assertEquals(Color(0xFF1A6DE0), ThemePackageLoader.color("#1A6DE0"))
        assertEquals(Color(0x59000000), ThemePackageLoader.color("#59000000"))
    }

    /**
     * Contrast requirements (WCAG 2.x). Android Auto requires everything on the map to meet contrast
     * requirements; we apply the same rules on the phone.
     */
    @Test
    fun `all themes meet the contrast requirements in day and night`() {
        val failures = mutableListOf<String>()
        themes.forEach { theme ->
            listOf(theme.day, theme.night).forEach { v -> failures += contrastFailures(theme.id, v) }
        }
        assertTrue("Contrast too low:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private fun contrastFailures(themeId: String, v: ThemeVariant): List<String> {
        val c = v.colors
        val m = v.map
        val checks =
            listOf(
                Triple("onPanel/panel", contrast(c.onPanel, c.panel), TEXT),
                Triple("onPanel/panelAlt", contrast(c.onPanel, c.panelAlt), TEXT),
                Triple("onPanelMuted/panel", contrast(c.onPanelMuted, c.panel), LARGE),
                Triple("onPanel/control", contrast(c.onPanel, c.control), TEXT),
                Triple("speedNumber/control", contrast(c.speedNumber, c.control), LARGE),
                Triple("onAccentMuted/accentDeep", contrast(c.onAccentMuted, c.accentDeep), LARGE),
                Triple("onAccent/accent", contrast(c.onAccent, c.accent), LARGE),
                Triple("onDanger/danger", contrast(c.onDanger, c.danger), LARGE),
                Triple("positiveText/panel", contrast(c.positiveText, c.panel), LARGE),
                Triple("onWarning/warning", contrast(c.onWarning, c.warning), TEXT),
                Triple("map route/land", contrast(m.route, m.land), GRAPHIC),
                Triple("map vehicle/land", contrast(m.vehicle, m.land), GRAPHIC),
                Triple("map jam/land", contrast(m.jam, m.land), GRAPHIC),
                Triple("map hazard/land", contrast(m.hazard, m.land), GRAPHIC),
                Triple("map label/land", contrast(m.label, m.land), GRAPHIC),
                Triple("speed sign text/fill", contrast(v.speedSign.text, v.speedSign.fill), TEXT),
            )
        return checks
            .filter {
                it.second < it.third
            }.map { "$themeId/${v.id}: ${it.first} = ${"%.2f".format(it.second)} (needs ${it.third})" }
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private companion object {
        const val TEXT = 4.5
        const val LARGE = 3.0
        const val GRAPHIC = 3.0
    }
}
