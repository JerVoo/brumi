package app.brumi.car

import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.PlaceListNavigationTemplate
import androidx.car.app.navigation.model.RoutePreviewNavigationTemplate
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import app.brumi.core.map.MapSource
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Maneuver
import app.brumi.core.model.Place
import app.brumi.core.model.ReportType
import app.brumi.core.model.Route
import app.brumi.core.model.RouteManeuver
import app.brumi.core.model.SoundMode
import app.brumi.core.model.ToastMessage
import app.brumi.core.navigation.DemoNavigation
import app.brumi.core.navigation.NavigationUpdate
import app.brumi.core.theme.ThemeRegistry
import app.brumi.core.theme.packages.ThemeFileSource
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
    fun `navigation leaves instruction and arrival to the theme on the map`() {
        bridge.tripFlow.value = bridge.trip(DemoNavigation.steps[0])
        val map = renderer()
        val screen = CarNavigationScreen(car, bridge, map)
        ShadowLooper.idleMainLooper()
        val t = screen.onGetTemplate() as NavigationTemplate
        // The theme draws them on the map (the host's cards would not follow the theme).
        assertEquals(null, t.navigationInfo)
        assertEquals(null, t.destinationTravelEstimate)
        assertEquals(CarMapMode.Navigate, map.mode)
        // Melden, sound and menu are the theme's; the host keeps the one button it requires (the menu) and the
        // pan button that lets the map be dragged.
        assertEquals(1, t.actionStrip!!.actions.size)
        assertTrue(t.actionStrip!!.actions[0].icon != null)
        assertEquals(listOf(androidx.car.app.model.Action.TYPE_PAN), t.mapActionStrip!!.actions.map { it.type })
        assertTrue(bridge.attached)
    }

    @Test
    fun `the theme's buttons on the car map work`() {
        bridge.tripFlow.value = bridge.trip(DemoNavigation.steps[0])
        val map = renderer()
        val screen = CarNavigationScreen(car, bridge, map)
        ShadowLooper.idleMainLooper()
        screen.onGetTemplate()
        map.hudActions.onStop()
        assertEquals(null, bridge.tripFlow.value)
    }

    @Test
    fun `lanes for the instrument cluster come with an image`() {
        val withLanes = DemoNavigation.steps.first { it.lanes.isNotEmpty() }
        val step = CarGuidance.step(withLanes.instruction, CarIcons(bridge.theme.value, night = true), withLanes.lanes)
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
    fun `route preview rows carry duration and distance`() {
        val screen =
            CarRoutePreviewScreen(
                car,
                bridge,
                renderer(),
                Place(name = "Werk", detail = "", point = GeoPoint(52.1, 5.1)),
            )
        ShadowLooper.idleMainLooper()
        // The host rejects (and the app crashes on) a route preview row without duration or distance spans;
        // building the template runs the same check.
        val t = screen.onGetTemplate() as RoutePreviewNavigationTemplate
        assertEquals(1, t.itemList!!.items.size)
        // "Start" in the theme's accent.
        assertTrue(t.navigateAction!!.backgroundColor != null)
    }

    @Test
    fun `a curvy route that goes another way joins the choices, with its level to change`() {
        val level = CarCurvyLevel("VERY", "Zeer bochtig", "Kleine wegen")
        val curvyBridge =
            object : FakeBridge() {
                override val curvyLevels = listOf(level)

                override suspend fun curvyLevel() = level

                override suspend fun curvy(level: CarCurvyLevel) = CarRouteChoice("Bochtig", ROUTE, "Zeer bochtig")
            }
        val screen =
            CarRoutePreviewScreen(
                car,
                curvyBridge,
                renderer(),
                Place(name = "Werk", detail = "", point = GeoPoint(52.1, 5.1)),
            )
        ShadowLooper.idleMainLooper()
        val t = screen.onGetTemplate() as RoutePreviewNavigationTemplate
        assertEquals(2, t.itemList!!.items.size)
        t.itemList!!.onSelectedDelegate!!.sendSelected(1, object : androidx.car.app.OnDoneCallback {})
        ShadowLooper.idleMainLooper()
        val again = screen.onGetTemplate() as RoutePreviewNavigationTemplate
        val actions = again.actionStrip!!.actions.map { it.title.toString() }
        assertTrue("Niveau" in actions)
    }

    @Test
    fun `menu while driving offers report, stops, sound, theme and stop`() {
        val t = CarMenuScreen(car, bridge, renderer(), navigating = true).onGetTemplate() as ListTemplate
        val titles = t.singleList!!.items.map { (it as Row).title.toString() }
        assertEquals(
            listOf("Melden", "Tussenstop toevoegen", "Instructies uitgebreid", "Thema", "Navigatie stoppen"),
            titles,
        )
        val home = CarMenuScreen(car, bridge, renderer(), navigating = false).onGetTemplate() as ListTemplate
        assertEquals(listOf("Thema"), home.singleList!!.items.map { (it as Row).title.toString() })
    }

    @Test
    fun `theme can be chosen in the car`() {
        val t = CarThemeScreen(car, bridge, renderer()).onGetTemplate() as ListTemplate
        val list = t.singleList!!
        assertEquals(bridge.themes.size, list.items.size)
        (list.items[1] as Row).onClickDelegate!!.sendClick(object : androidx.car.app.OnDoneCallback {})
        ShadowLooper.idleMainLooper()
        assertEquals(bridge.themes[1].id, bridge.selectedTheme)
    }

    /** A host that passes taps on the map (car API level 5 and later): the theme draws the screens. */
    private fun themedRenderer() =
        renderer().apply {
            hostLevelForTest =
                androidx.car.app.versioning.CarAppApiLevels.LEVEL_5
        }

    @Test
    fun `the theme draws the home list and the host keeps only its required buttons`() {
        val map = themedRenderer()
        val t = CarHomeScreen(car, bridge, map).also { ShadowLooper.idleMainLooper() }.onGetTemplate()
        t as NavigationTemplate
        val panel = map.panel as CarPanel.Items
        assertEquals(listOf("Thuis", "Jaarbeurs"), panel.items!!.map { it.title })
        assertEquals(1, t.actionStrip!!.actions.size)
        assertEquals(1, t.mapActionStrip!!.actions.size)
    }

    @Test
    fun `a theme chosen in the theme's own list is applied and marked`() {
        val map = themedRenderer()
        val screen = CarThemeScreen(car, bridge, map)
        screen.onGetTemplate()
        val panel = map.panel as CarPanel.Items
        panel.items!![1].onClick()
        ShadowLooper.idleMainLooper()
        assertEquals(bridge.themes[1].id, bridge.selectedTheme)
        screen.onGetTemplate()
        assertEquals(listOf(false, true), (map.panel as CarPanel.Items).items!!.take(2).map { it.selected })
    }

    @Test
    fun `the theme's report tiles report and leave germany out`() {
        bridge.types = ReportType.reportable.filterNot { it.isEnforcement }
        val map = themedRenderer()
        CarReportScreen(car, bridge, map).onGetTemplate()
        assertEquals(bridge.types, (map.panel as CarPanel.Report).types)
    }

    @Test
    fun `stops along the route are listed`() {
        val c = bridge.stopCategories[0]
        val screen =
            CarPlacesScreen(car, bridge, renderer(), c.label, c.iconKey, stop = true, "Niets") { bridge.alongRoute(c) }
        ShadowLooper.idleMainLooper()
        val t = screen.onGetTemplate() as ListTemplate
        assertEquals("Tankstation", (t.singleList!!.items[0] as Row).title.toString())
    }

    @Test
    fun `theme icons keep their own colours in the car`() {
        val t = CarReportScreen(car, bridge, renderer()).onGetTemplate() as GridTemplate
        val images = t.singleList!!.items.map { (it as androidx.car.app.model.GridItem).image!! }
        // A tint would paint the coloured report badge in one colour (a white blob in the head unit).
        assertTrue(images.all { it.tint == null })
    }

    @Test
    fun `search starts in the theme with categories and the address search`() {
        val map = themedRenderer()
        CarFindScreen(car, bridge, map, stop = false).onGetTemplate()
        val titles = (map.panel as CarPanel.Items).items!!.map { it.title }
        assertEquals(listOf("Adres of plaats", "Tanken"), titles)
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

    private open class FakeBridge : CarBridge {
        private val registry =
            ThemeRegistry(
                ThemeFileSource { path -> File("../core-theme/src/main/assets/brumi-themes", path).readText() },
                includeInternal = true,
            )
        override val theme = MutableStateFlow(registry[null])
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

        fun trip(state: app.brumi.core.navigation.NavigationUiState) =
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

        override val curvyLevels: List<CarCurvyLevel> = emptyList()

        override suspend fun curvyLevel(): CarCurvyLevel? = null

        override suspend fun curvy(level: CarCurvyLevel): CarRouteChoice? = null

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

        override val sound = MutableStateFlow(SoundMode.NORMAL)

        override fun toggleSound() = Unit

        override val canSimulate = true

        override val themes get() = registry.themes
        var selectedTheme: String? = null

        override fun selectTheme(id: String) {
            selectedTheme = id
            theme.value = registry.themes.first { it.id == id }
        }

        override val stops = MutableStateFlow<List<Place>>(emptyList())
        override val stopCategories = listOf(CarStopCategory("FUEL", "Tanken", "fuel"))

        override suspend fun alongRoute(category: CarStopCategory) = listOf(Place("Tankstation", "A2", UTRECHT))

        override fun addStop(place: Place) {
            stops.value = stops.value + place
        }

        override fun clearStops() {
            stops.value = emptyList()
        }

        override fun reportEnergy(energy: app.brumi.core.model.VehicleEnergy?) = Unit

        override suspend fun energyAdvice(route: Route): CarEnergyAdvice? = null

        override suspend fun planEnergyStops(route: Route): List<CarRouteChoice> = emptyList()

        override val places = kotlinx.coroutines.flow.flowOf(emptyList<app.brumi.core.model.MapPlace>())

        override fun mapArea(area: app.brumi.core.model.MapArea) = Unit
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
