package com.ritmo.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import com.ritmo.core.model.Place
import kotlinx.coroutines.launch

/** Marker of the navigation screen, to come back to it after adding a stop. */
internal const val NAV_MARKER = "navigation"

/**
 * The menu, as on the phone: stops, sound, theme and stopping the trip while driving; the theme on the start
 * screen. What the car needs while driving, nothing more.
 */
class CarMenuScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    private val navigating: Boolean,
) : RitmoCarScreen(carContext, bridge, map) {
    override fun onGetTemplate(): Template {
        val items = ItemList.Builder()

        fun row(
            title: String,
            iconKey: String,
            text: String? = null,
            browsable: Boolean = false,
            onClick: () -> Unit,
        ) {
            val r =
                Row
                    .Builder()
                    .setTitle(title)
                    .setOnClickListener(onClick)
                    .setBrowsable(browsable)
            text?.let(r::addText)
            icons.glyph(iconKey)?.let { r.setImage(it, Row.IMAGE_TYPE_ICON) }
            items.addItem(r.build())
        }
        if (navigating) {
            row("Tussenstop toevoegen", "pin_add", "Tanken, laden, parkeren of zoeken", browsable = true) {
                screenManager.push(CarStopScreen(carContext, bridge, map))
            }
            val stops = bridge.stops.value
            if (stops.isNotEmpty()) {
                row("Tussenstop verwijderen", "trash", stops.joinToString(", ") { it.name }) {
                    bridge.clearStops()
                    CarToast.makeText(carContext, "Tussenstop verwijderd", CarToast.LENGTH_SHORT).show()
                    screenManager.pop()
                }
            }
            val spoken = bridge.spoken.value
            row(if (spoken) "Geluid uit" else "Geluid aan", if (spoken) "volume_off" else "volume") {
                bridge.toggleSound()
                screenManager.pop()
            }
        }
        row("Thema", "star", bridge.theme.value.name, browsable = true) {
            screenManager.push(CarThemeScreen(carContext, bridge, map))
        }
        if (navigating) {
            row("Navigatie stoppen", "stop") { bridge.stop() }
        }
        return ListTemplate
            .Builder()
            .setTitle("Menu")
            .setHeaderAction(Action.BACK)
            .setSingleList(items.build())
            .build()
    }
}

/** The theme for phone and car; the car switches at once. */
class CarThemeScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
) : RitmoCarScreen(carContext, bridge, map) {
    override fun onGetTemplate(): Template {
        val themes = bridge.themes
        val items = ItemList.Builder()
        themes.forEach { items.addItem(Row.Builder().setTitle(it.name).build()) }
        val current = themes.indexOfFirst { it.id == bridge.theme.value.id }.coerceAtLeast(0)
        items.setSelectedIndex(current).setOnSelectedListener { i ->
            bridge.selectTheme(themes[i].id)
            invalidate()
        }
        return ListTemplate
            .Builder()
            .setTitle("Thema")
            .setHeaderAction(Action.BACK)
            .setSingleList(items.build())
            .build()
    }
}

/** A stop on the way: a category along the route, or search. */
class CarStopScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
) : RitmoCarScreen(carContext, bridge, map) {
    override fun onGetTemplate(): Template {
        val items = ItemList.Builder()
        bridge.stopCategories.forEach { c ->
            val r =
                Row
                    .Builder()
                    .setTitle(c.label)
                    .addText("Langs de route")
                    .setBrowsable(true)
                    .setOnClickListener { screenManager.push(CarStopResultsScreen(carContext, bridge, map, c)) }
            icons.glyph(c.iconKey)?.let { r.setImage(it, Row.IMAGE_TYPE_ICON) }
            items.addItem(r.build())
        }
        val search =
            Row
                .Builder()
                .setTitle("Zoeken")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarSearchScreen(carContext, bridge, map, stop = true)) }
        icons.glyph("search")?.let { search.setImage(it, Row.IMAGE_TYPE_ICON) }
        items.addItem(search.build())
        return ListTemplate
            .Builder()
            .setTitle("Tussenstop")
            .setHeaderAction(Action.BACK)
            .setSingleList(items.build())
            .build()
    }
}

/** Places of one category ahead on the route, nearest along the way first. */
class CarStopResultsScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    private val category: CarStopCategory,
) : RitmoCarScreen(carContext, bridge, map) {
    private var places: List<Place>? = null

    init {
        lifecycleScope.launch {
            places = runCatching { bridge.alongRoute(category) }.getOrDefault(emptyList())
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val b =
            ListTemplate
                .Builder()
                .setTitle(category.label)
                .setHeaderAction(Action.BACK)
        val list = places ?: return b.setLoading(true).build()
        val items = ItemList.Builder().setNoItemsMessage("Niets gevonden langs de route")
        list.take(MAX_ROWS).forEach { p ->
            items.addItem(
                Row
                    .Builder()
                    .setTitle(p.name)
                    .addText(withDistance(p))
                    .setOnClickListener { addStop(p) }
                    .build(),
            )
        }
        return b.setSingleList(items.build()).build()
    }

    private companion object {
        const val MAX_ROWS = 6
    }
}

/** Adds [place] as a stop and goes back to the trip. */
internal fun RitmoCarScreen.addStop(place: Place) {
    bridge.addStop(place)
    CarToast.makeText(carContext, "Tussenstop: ${place.name}", CarToast.LENGTH_SHORT).show()
    screenManager.popTo(NAV_MARKER)
}
