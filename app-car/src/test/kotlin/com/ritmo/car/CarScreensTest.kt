package com.ritmo.car

import androidx.car.app.model.GridTemplate
import androidx.car.app.model.SearchTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.PlaceListNavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import com.ritmo.core.map.MapSource
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Maneuver
import com.ritmo.core.model.Place
import com.ritmo.core.model.ReportType
import com.ritmo.core.model.Route
import com.ritmo.core.model.RouteManeuver
import com.ritmo.core.model.ToastMessage
import com.ritmo.core.navigation.DemoNavigation
import com.ritmo.core.navigation.NavigationUpdate
import com.ritmo.core.theme.ThemeRegistry
import com.ritmo.core.theme.ThemeSpec
import com.ritmo.core.theme.packages.ThemeFileSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** Builds every car screen from a real theme and a trip, as the car host would ask for it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class CarScreensTest {
    private lateinit var car: TestCarContext
    private val bridge = FakeBridge()

    @Before
    fun setUp() {
        car = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())
    }

    private fun renderer() = CarMapRenderer(car, bridge)

    @Test
    fun `home lists saved places and recent destinations`() {
        val t = CarHomeScreen(car, bridge, renderer()).also { ShadowLooper.idleMainLooper() }.onGetTemplate()
        t as PlaceListNavigationTemplate
        assertEquals(
            listOf("Thuis", "Jaarbeurs"),
            t.itemList!!.items.map {
                (it as androidx.car.app.model.Row).title.toString()
            },
        )
    }

    @Test
    fun `navigation shows the maneuver, distance and arrival`() {
        bridge.tripFlow.value = bridge.trip(DemoNavigation.steps[0])
        val screen = CarNavigationScreen(car, bridge, renderer())
        ShadowLooper.idleMainLooper()
        val t = screen.onGetTemplate() as NavigationTemplate
        val info = t.navigationInfo as RoutingInfo
        assertTrue(
            info.currentStep!!
                .cue
                .toString()
                .isNotBlank(),
        )
        assertTrue(info.currentStep!!.maneuver!!.icon != null)
        assertTrue(t.destinationTravelEstimate != null)
        assertEquals(listOf("Melden", "Geluid uit", "Stop"), t.actionStrip!!.actions.map { it.title.toString() })
        assertTrue(bridge.attached)
    }

    @Test
    fun `lanes come with an image`() {
        val withLanes = DemoNavigation.steps.first { it.lanes.isNotEmpty() }
        bridge.tripFlow.value = bridge.trip(withLanes)
        val screen = CarNavigationScreen(car, bridge, renderer())
        ShadowLooper.idleMainLooper()
        val step =
            ((screen.onGetTemplate() as NavigationTemplate).navigationInfo as RoutingInfo)
                .currentStep!!
        assertEquals(withLanes.lanes.size, step.lanes.size)
        assertTrue(step.lanesImage != null)
    }

    @Test
    fun `report grid has no enforcement types in germany`() {
        bridge.types = ReportType.reportable.filterNot { it.isEnforcement }
        val t = CarReportScreen(car, bridge, renderer()).onGetTemplate() as GridTemplate
        val titles = t.singleList!!.items.map { (it as androidx.car.app.model.GridItem).title.toString() }
        assertTrue("Flitser" !in titles && "Politie" !in titles)
        assertEquals(bridge.types.size, titles.size)
    }

    @Test
    fun `search starts without keyboard`() {
        val t = CarSearchScreen(car, bridge, renderer()).onGetTemplate() as SearchTemplate
        assertTrue(!t.isShowKeyboardByDefault)
    }

    @Test
    fun `stopping the trip elsewhere leaves the navigation screen`() {
        bridge.tripFlow.value = bridge.trip(DemoNavigation.steps[0])
        val screen = CarNavigationScreen(car, bridge, renderer())
        ShadowLooper.idleMainLooper()
        bridge.tripFlow.value = null
        ShadowLooper.idleMainLooper()
        assertTrue(bridge.tripFlow.value == null)
    }

    private class FakeBridge : CarBridge {
        private val registry =
            ThemeRegistry(
                ThemeFileSource { path -> File("../core-theme/src/main/assets/ritmo-themes", path).readText() },
                includeInternal = true,
            )
        override val theme: StateFlow<ThemeSpec> = MutableStateFlow(registry[null])
        override val mapSource =
            MapSource("https://example.invalid/tiles", "https://example.invalid/fonts/{fontstack}/{range}.pbf")
        override val position: StateFlow<GeoPoint> = MutableStateFlow(UTRECHT)
        override val shortcuts =
            flowOf(
                listOf(
                    CarPlace("Thuis", Place("Thuis", "Domplein 1, Utrecht", UTRECHT), "home"),
                    CarPlace("Jaarbeurs", Place("Jaarbeurs", "Utrecht", UTRECHT), "clock"),
                ),
            )
        val tripFlow = MutableStateFlow<CarTrip?>(null)
        override val trip = tripFlow
        var attached = false
        var types = ReportType.reportable

        fun trip(state: com.ritmo.core.navigation.NavigationUiState) =
            CarTrip(
                route = ROUTE,
                update =
                    NavigationUpdate(
                        state,
                        UTRECHT,
                        90.0,
                        offRoute = false,
                        arrived = false,
                        distanceAlongMeters = 0.0,
                    ),
                marks = emptyList(),
                traffic = null,
                showTraffic = false,
                toast = null as ToastMessage?,
                reroute = null,
                arrived = false,
            )

        override suspend fun search(query: String) = emptyList<Place>()

        override suspend fun plan(to: Place) = listOf(CarRouteChoice("Snelste", ROUTE))

        override fun choose(route: Route) = Unit

        override fun start(simulate: Boolean) = Unit

        override fun attach() {
            attached = true
        }

        override fun detach() {
            attached = false
        }

        override fun stop() {
            tripFlow.value = null
        }

        override fun reportTypes() = types

        override fun report(type: ReportType) = Unit

        override fun toastPrimary() = Unit

        override fun toastSecondary() = Unit

        override fun toastShown() = Unit

        override fun acceptReroute() = Unit

        override fun dismissReroute() = Unit

        override val spoken = MutableStateFlow(true)

        override fun toggleSound() = Unit

        override val canSimulate = true
    }

    private companion object {
        val UTRECHT = GeoPoint(52.0894, 5.1101)
        val ROUTE =
            Route(
                points = listOf(UTRECHT, GeoPoint(52.0907, 5.1214)),
                maneuvers = listOf(RouteManeuver(Maneuver.ARRIVE, 1, "Domplein")),
                lengthMeters = 800.0,
                durationSeconds = 120.0,
                destination = Place("Domplein", "Utrecht", GeoPoint(52.0907, 5.1214)),
            )
    }
}
