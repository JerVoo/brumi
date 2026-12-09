package com.ritmo.car

import android.text.SpannableString
import android.text.Spanned
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Distance
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.DurationSpan
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.PlaceListNavigationTemplate
import androidx.car.app.navigation.model.RoutePreviewNavigationTemplate
import androidx.lifecycle.lifecycleScope
import com.ritmo.core.model.Format
import com.ritmo.core.model.Place
import com.ritmo.core.model.Route
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Shared bits of the car screens: the theme's icons for the car, day or night as the car asks. */
abstract class RitmoCarScreen(
    carContext: CarContext,
    internal val bridge: CarBridge,
    protected val map: CarMapRenderer,
) : Screen(carContext) {
    internal val icons: CarIcons get() = CarIcons(bridge.theme.value, carContext.isDarkMode)

    protected fun action(
        title: String,
        iconKey: String? = null,
        onClick: () -> Unit,
    ): Action {
        val b = Action.Builder().setTitle(title).setOnClickListener(onClick)
        iconKey?.let { icons.glyph(it) }?.let(b::setIcon)
        return b.build()
    }

    /** The main button of a screen ("Start", "Ja") in the theme's accent, like the phone's primary button. */
    protected fun primaryAction(
        title: String,
        onClick: () -> Unit,
    ): Action =
        Action
            .Builder()
            .setTitle(title)
            .setBackgroundColor(icons.accent)
            .setOnClickListener(onClick)
            .build()

    /** An icon-only button: the map action strip allows no titles. */
    protected fun iconAction(
        iconKey: String,
        onClick: () -> Unit,
    ): Action =
        Action
            .Builder()
            .setIcon(icons.glyph(iconKey) ?: androidx.car.app.model.CarIcon.APP_ICON)
            .setOnClickListener(onClick)
            .build()

    /** The menu button (as on the phone). */
    protected fun menuAction(navigating: Boolean): Action =
        iconAction("menu") { screenManager.push(CarMenuScreen(carContext, bridge, map, navigating)) }

    /** Pan, centre and zoom buttons on the map, as on the phone. */
    protected fun mapActions(): ActionStrip =
        ActionStrip
            .Builder()
            .addAction(Action.PAN)
            .addAction(iconAction("locate") { map.recenter() })
            .addAction(iconAction("zoom_in") { map.zoom(1.0) })
            .addAction(iconAction("zoom_out") { map.zoom(-1.0) })
            .build()

    /** "12 km · Utrecht": the car wants a distance with every place. */
    protected fun withDistance(place: Place): CharSequence {
        val meters =
            bridge.position.value
                .distanceTo(place.point)
                .toInt()
        val text = SpannableString("  · ${place.detail.ifBlank { place.name }}")
        text.setSpan(DistanceSpan.create(CarGuidance.distance(meters)), 0, 1, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
        return text
    }

    protected fun openPlace(place: Place) {
        screenManager.push(CarRoutePreviewScreen(carContext, bridge, map, place))
    }
}

/** Start screen: Thuis, Werk and recent destinations next to the map, search and report in the action strip. */
class CarHomeScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
) : RitmoCarScreen(carContext, bridge, map) {
    private var places: List<CarPlace>? = null

    init {
        lifecycleScope.launch {
            bridge.shortcuts.collect {
                places = it
                invalidate()
            }
        }
    }

    override fun onGetTemplate(): Template {
        map.mode = CarMapMode.Browse
        val b =
            PlaceListNavigationTemplate
                .Builder()
                .setTitle("Ritmo")
                .setHeaderAction(Action.APP_ICON)
                .setActionStrip(
                    ActionStrip
                        .Builder()
                        .addAction(
                            action("Zoeken", "search") { screenManager.push(CarSearchScreen(carContext, bridge, map)) },
                        ).addAction(menuAction(navigating = false))
                        .build(),
                ).setMapActionStrip(mapActions())
        val list = places
        if (list == null) {
            b.setLoading(true)
        } else {
            val items = ItemList.Builder().setNoItemsMessage("Nog geen bestemmingen. Zoek een adres.")
            list.take(MAX_ROWS).forEach { p ->
                val row =
                    Row
                        .Builder()
                        .setTitle(p.label)
                        .addText(withDistance(p.place))
                        .setOnClickListener { openPlace(p.place) }
                icons.glyph(p.iconKey)?.let { row.setImage(it, Row.IMAGE_TYPE_ICON) }
                items.addItem(row.build())
            }
            b.setItemList(items.build())
        }
        return b.build()
    }

    private companion object {
        const val MAX_ROWS = 6
    }
}

/** Search by voice (the car's keyboard only works while parked); [stop] adds the place as a stop to the trip. */
class CarSearchScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    private val stop: Boolean = false,
) : RitmoCarScreen(carContext, bridge, map) {
    private var results: List<Place> = emptyList()
    private var query = ""
    private var loading = false
    private var job: Job? = null

    override fun onGetTemplate(): Template {
        val items =
            ItemList.Builder().setNoItemsMessage(
                if (query.isBlank()) "Zeg of typ een adres" else "Niets gevonden",
            )
        results.take(MAX_RESULTS).forEach { p ->
            items.addItem(
                Row
                    .Builder()
                    .setTitle(p.name)
                    .addText(withDistance(p))
                    .setOnClickListener { if (stop) addStop(p) else openPlace(p) }
                    .build(),
            )
        }
        return SearchTemplate
            .Builder(
                object : SearchTemplate.SearchCallback {
                    override fun onSearchTextChanged(searchText: String) = Unit

                    override fun onSearchSubmitted(searchText: String) = find(searchText)
                },
            ).setHeaderAction(Action.BACK)
            .setSearchHint(if (stop) "Tussenstop zoeken" else "Waar wil je heen?")
            .setShowKeyboardByDefault(false)
            .setLoading(loading)
            .apply { if (!loading) setItemList(items.build()) }
            .build()
    }

    private fun find(text: String) {
        query = text
        job?.cancel()
        loading = true
        invalidate()
        job =
            lifecycleScope.launch {
                results = runCatching { bridge.search(text) }.getOrDefault(emptyList())
                loading = false
                invalidate()
            }
    }

    private companion object {
        const val MAX_RESULTS = 6
    }
}

/** Route choice: the alternatives on the map, start with one tap. */
class CarRoutePreviewScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    private val place: Place,
) : RitmoCarScreen(carContext, bridge, map) {
    private var choices: List<CarRouteChoice>? = null
    private var selected = 0
    private var error: String? = null

    init {
        lifecycleScope.launch {
            try {
                val c = bridge.plan(place)
                choices = c
                c.firstOrNull()?.let { bridge.choose(it.route) }
                map.mode = CarMapMode.Preview(c.map { it.route }, 0)
            } catch (e: Exception) {
                error = e.message ?: "Route lukt niet"
            }
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        error?.let { msg ->
            return MessageTemplate
                .Builder(msg)
                .setTitle(place.name)
                .setHeaderAction(Action.BACK)
                .addAction(action("Terug") { screenManager.pop() })
                .build()
        }
        val b =
            RoutePreviewNavigationTemplate
                .Builder()
                .setTitle(place.name)
                .setHeaderAction(Action.BACK)
        val list = choices
        if (list == null) return b.setLoading(true).build()
        val items =
            ItemList
                .Builder()
                .setOnSelectedListener { i ->
                    selected = i
                    bridge.choose(list[i].route)
                    map.mode = CarMapMode.Preview(list.map { it.route }, i)
                }.setSelectedIndex(selected)
        list.forEach { c ->
            items.addItem(
                Row
                    .Builder()
                    .setTitle(c.label)
                    .addText(durationAndDistance(c.route))
                    .build(),
            )
        }
        b.setItemList(items.build())
        b.setNavigateAction(primaryAction("Start") { startTrip(simulate = false) })
        if (bridge.canSimulate) {
            b.setActionStrip(ActionStrip.Builder().addAction(action("Simuleer") { startTrip(simulate = true) }).build())
        }
        return b.build()
    }

    /**
     * "25 min · 18 km" with the spans the host requires: a route preview row without a duration or
     * distance span makes the template invalid and the app crash in the car.
     */
    private fun durationAndDistance(route: Route): CharSequence {
        val minutes = (route.durationSeconds / 60).toInt()
        val time = Format.minutes(minutes)
        val distance = Format.distance(route.lengthMeters.toInt())
        val text = SpannableString("$time · $distance")
        text.setSpan(
            DurationSpan.create(route.durationSeconds.toLong()),
            0,
            time.length,
            Spanned.SPAN_INCLUSIVE_EXCLUSIVE,
        )
        val km = route.lengthMeters / 1000.0
        val span =
            if (km >= 1) {
                DistanceSpan.create(Distance.create(km, Distance.UNIT_KILOMETERS))
            } else {
                DistanceSpan.create(Distance.create(route.lengthMeters, Distance.UNIT_METERS))
            }
        text.setSpan(span, time.length + 3, text.length, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
        return text
    }

    private fun startTrip(simulate: Boolean) {
        bridge.start(simulate)
        screenManager.popToRoot()
        screenManager.push(CarNavigationScreen(carContext, bridge, map))
    }
}

/** Report: the report types as large tiles in the theme's colours; one tap reports here and goes back. */
class CarReportScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
) : RitmoCarScreen(carContext, bridge, map) {
    override fun onGetTemplate(): Template {
        val items = ItemList.Builder()
        bridge.reportTypes().forEach { type ->
            items.addItem(
                GridItem
                    .Builder()
                    .setTitle(type.label)
                    .setImage(icons.report(type), GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener {
                        bridge.report(type)
                        CarToast.makeText(carContext, "${type.label} gemeld. Bedankt!", CarToast.LENGTH_SHORT).show()
                        screenManager.pop()
                    }.build(),
            )
        }
        return GridTemplate
            .Builder()
            .setTitle("Melden")
            .setHeaderAction(Action.BACK)
            .setSingleList(items.build())
            .build()
    }
}

/** After arriving: a short message; rating is done on the phone. */
class CarArrivalScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
    private val destination: String,
) : RitmoCarScreen(carContext, bridge, map) {
    override fun onGetTemplate(): Template =
        MessageTemplate
            .Builder("Je bent aangekomen bij $destination")
            .setTitle("Aangekomen")
            .setIcon(icons.glyph("flag") ?: CarIcon.APP_ICON)
            .addAction(
                action("Klaar") {
                    bridge.stop()
                    screenManager.popToRoot()
                },
            ).build()
}

/** Waits for the shared trip to have a route before showing it (start from the car or the phone). */
internal suspend fun CarBridge.awaitTrip() = trip.first { it != null }
