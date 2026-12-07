package com.ritmo.screenshots

import androidx.compose.runtime.Composable
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.ritmo.core.data.history.RecentDestination
import com.ritmo.core.model.DayNightMode
import com.ritmo.core.model.ToastMessage
import com.ritmo.core.navigation.DemoNavigation
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.ThemeRegistry
import com.ritmo.ui.home.HomeActions
import com.ritmo.ui.home.HomeScreen
import com.ritmo.ui.home.HomeUiState
import com.ritmo.ui.menu.MenuActions
import com.ritmo.ui.menu.MenuScreen
import com.ritmo.ui.menu.MenuUiState
import com.ritmo.ui.navigation.NavigationActions
import com.ritmo.ui.navigation.NavigationScreen
import com.ritmo.ui.navigation.NavigationScreenState
import com.ritmo.ui.navigation.OverviewRow
import com.ritmo.ui.navigation.RouteOverview
import com.ritmo.ui.onboarding.OnboardingScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every phone screen in every theme, in day and night, portrait and landscape.
 * A new theme that breaks a screen shows up here (see docs/ontwikkelplan.md, fase 1).
 *
 * Record new reference images with `gradlew recordRoborazziDebug`; CI runs `verifyRoborazziDebug`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
class ScreenScreenshotTest(private val themeId: String, private val night: Boolean, private val landscape: Boolean) {
    private val registry by lazy {
        ThemeRegistry.fromAssets(ApplicationProvider.getApplicationContext(), includeInternal = true)
    }

    private val variant = "${themeId}_${if (night) "nacht" else "dag"}_${if (landscape) "liggend" else "staand"}"

    private fun shoot(screen: String, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(if (landscape) "w891dp-h411dp-land-xxhdpi" else "w411dp-h891dp-port-xxhdpi")
        captureRoboImage("src/test/screenshots/$screen/$variant.png") {
            RitmoTheme(registry[themeId], night) { content() }
        }
    }

    @Test
    fun onboarding() = shoot("onboarding") { OnboardingScreen(onAllow = {}, onLater = {}) }

    @Test
    fun home() =
        shoot("start") {
            HomeScreen(HomeUiState(recent = SAMPLE_RECENT, showTraffic = true), HomeActions())
        }

    @Test
    fun homeEmpty() =
        shoot("start-leeg") {
            HomeScreen(
                HomeUiState(recent = emptyList(), showTraffic = false, toast = ToastMessage("Verkeer verborgen")),
                HomeActions(),
            )
        }

    @Test
    fun navigationCity() = shoot("navigatie-stad") { Navigation(4) }

    @Test
    fun navigationMatrix() = shoot("navigatie-matrixbord") { Navigation(1) }

    @Test
    fun navigationHazardReroute() = shoot("navigatie-flitser-omleiding") { Navigation(2) }

    @Test
    fun navigationExitLanes() = shoot("navigatie-afrit-rijstroken") { Navigation(3) }

    @Test
    fun navigationReport() = shoot("melden") { Navigation(0, reportOpen = true) }

    /** In Germany the camera, police and average-speed tiles are gone and the camera warning is hidden. */
    @Test
    fun navigationReportGermany() = shoot("melden-duitsland") { Navigation(2, reportOpen = true, germany = true) }

    @Test
    fun navigationOverview() = shoot("route-overzicht") { Navigation(4, overview = SAMPLE_OVERVIEW) }

    @Test
    fun menu() =
        shoot("menu") {
            MenuScreen(
                MenuUiState(
                    themes = registry.themes,
                    selectedThemeId = themeId,
                    dayNightMode = DayNightMode.SUN,
                    spokenInstructions = true,
                    avoidMotorways = false,
                    askReportConfirmation = true,
                    navigating = true,
                ),
                MenuActions(),
            )
        }

    @Composable
    private fun Navigation(
        step: Int,
        reportOpen: Boolean = false,
        overview: RouteOverview? = null,
        germany: Boolean = false,
    ) {
        NavigationScreen(
            NavigationScreenState(
                nav = DemoNavigation.steps[step],
                spokenInstructions = true,
                showTraffic = true,
                reportOpen = reportOpen,
                overview = overview,
                enforcementRestricted = germany,
                toast = if (step == 0 && !reportOpen) ToastMessage("Route naar Werk gestart") else null,
            ),
            NavigationActions(),
        )
    }

    companion object {
        private val SAMPLE_RECENT =
            listOf(
                RecentDestination(1, "Werk", "Stationsweg 12, Houten", 52.03, 5.17, 1_765_000_000_000, 21_400),
                RecentDestination(2, "Sportschool", "Kanaalweg 3, Utrecht", 52.08, 5.10, 1_764_900_000_000, 6_200),
            )

        private val SAMPLE_OVERVIEW =
            RouteOverview(
                destination = "Werk",
                eta = DemoNavigation.steps[4].eta,
                rows =
                    listOf(
                        OverviewRow("Sla linksaf", "Stationsweg", 300, "left"),
                        OverviewRow("Neem op de rotonde de tweede afslag", "N201", 1_200, "roundabout"),
                        OverviewRow("Neem afrit 16", "richting Houten", 4_600, "exit_right"),
                        OverviewRow("Werk", "Bestemming", 6_100, "arrive"),
                    ),
            )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} nacht={1} liggend={2}")
        fun params(): List<Array<Any>> {
            val themes =
                listOf(
                    "klassiek-licht",
                    "klassiek-donker",
                    "klassiek-nacht",
                    "pixel-rpg",
                    "retro-arcade",
                    "steampunk",
                    "cyberpunk",
                    "test-pixel",
                )
            return themes.flatMap { theme ->
                listOf(false, true).flatMap { night ->
                    listOf(false, true).map { land -> arrayOf<Any>(theme, night, land) }
                }
            }
        }
    }
}
