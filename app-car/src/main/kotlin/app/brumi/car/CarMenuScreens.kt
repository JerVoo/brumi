package app.brumi.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import app.brumi.core.model.Place
import kotlinx.coroutines.launch

/** Marker of the navigation screen, to come back to it after adding a stop. */
internal const val NAV_MARKER = "navigation"

/** Builds a host list from the same items the theme draws, for knobs and older hosts. */
internal fun BrumiCarScreen.hostList(
    title: String,
    items: List<CarListItem>?,
    emptyMessage: String,
): Template {
    val b =
        ListTemplate
            .Builder()
            .setTitle(title)
            .setHeaderAction(Action.BACK)
    if (items == null) return b.setLoading(true).build()
    val list = ItemList.Builder().setNoItemsMessage(emptyMessage)
    items.forEach { item ->
        val r =
            Row
                .Builder()
                .setTitle(if (item.selected) "${item.title} ✓" else item.title)
                .setOnClickListener(item.onClick)
        item.text?.let(r::addText)
        item.iconKey?.let { icons.glyph(it) }?.let { r.setImage(it, Row.IMAGE_TYPE_ICON) }
        list.addItem(r.build())
    }
    return b.setSingleList(list.build()).build()
}

/** A list screen drawn by the theme, with the host's list as fallback. */
abstract class CarItemsScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
) : CarPanelScreen(carContext, bridge, map) {
    protected abstract val title: String
    protected open val emptyMessage: String = "Niets gevonden"

    /** Null while loading. */
    protected abstract fun items(): List<CarListItem>?

    override fun panel(): CarPanel =
        CarPanel.Items(
            this,
            title,
            items(),
            emptyMessage,
            onBack = { screenManager.pop() },
        )

    override fun hostTemplate(): Template = hostList(title, items(), emptyMessage)
}

/**
 * The menu, as on the phone: stops, sound, theme and stopping the trip while driving; the theme on the start
 * screen. What the car needs while driving, nothing more.
 */
class CarMenuScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    private val navigating: Boolean,
) : CarItemsScreen(carContext, bridge, map) {
    override val title = "Menu"

    override fun items(): List<CarListItem> =
        buildList {
            if (navigating) {
                add(
                    CarListItem("Melden", "Wat zie je op de weg?", "report") {
                        screenManager.push(CarReportScreen(carContext, bridge, map))
                    },
                )
                add(
                    CarListItem("Tussenstop toevoegen", "Tanken, laden, parkeren of zoeken", "pin_add") {
                        screenManager.push(CarFindScreen(carContext, bridge, map, stop = true))
                    },
                )
                val stops = bridge.stops.value
                if (stops.isNotEmpty()) {
                    add(
                        CarListItem("Tussenstop verwijderen", stops.joinToString(", ") { it.name }, "trash") {
                            bridge.clearStops()
                            CarToast.makeText(carContext, "Tussenstop verwijderd", CarToast.LENGTH_SHORT).show()
                            screenManager.pop()
                        },
                    )
                }
                val next = bridge.sound.value.next()
                add(
                    CarListItem(
                        next.label,
                        iconKey = next.iconKey,
                    ) {
                        bridge.toggleSound()
                        screenManager.pop()
                    },
                )
            }
            add(
                CarListItem("Thema", bridge.theme.value.name, "star") {
                    screenManager.push(CarThemeScreen(carContext, bridge, map))
                },
            )
            if (navigating) add(CarListItem("Navigatie stoppen", iconKey = "stop") { bridge.stop() })
        }
}

/** The theme for phone and car; the car switches at once. */
class CarThemeScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
) : CarItemsScreen(carContext, bridge, map) {
    override val title = "Thema"

    init {
        // The choice is stored first; mark it once the theme has really changed.
        lifecycleScope.launch { bridge.theme.collect { refresh() } }
    }

    override fun items(): List<CarListItem> =
        bridge.themes.map { theme ->
            CarListItem(theme.name, selected = theme.id == bridge.theme.value.id) {
                bridge.selectTheme(theme.id)
            }
        }
}

/** How curvy the curvy route may be; [onPick] plans it at the level picked. */
class CarCurvyLevelScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    private val current: CarCurvyLevel?,
    private val onPick: (CarCurvyLevel) -> Unit,
) : CarItemsScreen(carContext, bridge, map) {
    override val title = "Hoe bochtig?"

    override fun items(): List<CarListItem> =
        bridge.curvyLevels.map { level ->
            CarListItem(level.label, level.description, selected = level.id == current?.id) {
                onPick(level)
                screenManager.pop()
            }
        }
}

/**
 * Search in the theme: places by category (along the route while driving, nearby otherwise) or an address.
 * Only typing or speaking an address uses the host's own search screen: the car allows text input nowhere else.
 * [stop] adds the place as a stop to the trip instead of planning a route to it.
 */
class CarFindScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    private val stop: Boolean,
) : CarItemsScreen(carContext, bridge, map) {
    override val title = if (stop) "Tussenstop" else "Zoeken"

    override fun items(): List<CarListItem> =
        listOf(
            CarListItem("Adres of plaats", "Typen of inspreken", "search") {
                screenManager.push(CarSearchScreen(carContext, bridge, map, stop))
            },
        ) +
            bridge.stopCategories.map { c ->
                CarListItem(c.label, if (stop) "Langs de route" else "In de buurt", c.iconKey) {
                    screenManager.push(
                        CarPlacesScreen(
                            carContext,
                            bridge,
                            map,
                            c.label,
                            c.iconKey,
                            stop,
                            "Niets gevonden in de buurt",
                        ) {
                            bridge.alongRoute(c)
                        },
                    )
                }
            }
}

/** Found places in the theme's list; a tap plans the route, or adds a stop when [stop]. */
class CarPlacesScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    override val title: String,
    private val iconKey: String,
    private val stop: Boolean,
    override val emptyMessage: String,
    load: suspend () -> List<Place>,
) : CarItemsScreen(carContext, bridge, map) {
    private var places: List<Place>? = null

    init {
        lifecycleScope.launch {
            places = runCatching { load() }.getOrDefault(emptyList())
            refresh()
        }
    }

    override fun items(): List<CarListItem>? =
        places?.take(MAX_ROWS)?.map { p ->
            CarListItem(p.name, distanceText(p), iconKey) { if (stop) addStop(p) else openPlace(p) }
        }

    private companion object {
        const val MAX_ROWS = 12
    }
}

/** Adds [place] as a stop and goes back to the trip. */
internal fun BrumiCarScreen.addStop(place: Place) {
    bridge.addStop(place)
    CarToast.makeText(carContext, "Tussenstop: ${place.name}", CarToast.LENGTH_SHORT).show()
    screenManager.popTo(NAV_MARKER)
}
