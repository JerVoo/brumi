package com.ritmo.car

import android.app.Presentation
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.ritmo.core.map.LocalMapSource
import com.ritmo.core.map.MapAnchor
import com.ritmo.core.map.MapCamera
import com.ritmo.core.map.ThemedMap
import com.ritmo.core.map.overviewCamera
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Route
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.slots.CurrentSpeedParams
import com.ritmo.core.theme.slots.SpeedSignParams

/** What the car map shows: free browsing, the route choices before the trip, or the trip itself. */
sealed interface CarMapMode {
    data object Browse : CarMapMode

    data class Preview(val routes: List<Route>, val selected: Int) : CarMapMode

    data object Navigate : CarMapMode
}

/**
 * Draws the theme's map on the car's surface. MapLibre needs a View, so the map is composed in a
 * [Presentation] on a virtual display that renders into the car's surface: the same [ThemedMap], vehicle,
 * report markers and speed sign as on the phone. Day or night follows the car ([CarContext.isDarkMode]).
 */
class CarMapRenderer(
    private val carContext: CarContext,
    private val bridge: CarBridge,
) : SurfaceCallback {
    var mode by mutableStateOf<CarMapMode>(CarMapMode.Browse)

    /** Browsing: where the map looks and how far it is zoomed in; null follows the own position. */
    private var browseCenter by mutableStateOf<GeoPoint?>(null)
    private var browseZoom by mutableStateOf(BROWSE_ZOOM)
    private var visible by mutableStateOf<Rect?>(null)
    private var size by mutableStateOf(0 to 0)
    private var night by mutableStateOf(carContext.isDarkMode)

    private var display: VirtualDisplay? = null
    private var presentation: Presentation? = null
    private val owner = PresentationOwner()

    fun register() {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
    }

    fun onDarkModeChanged() {
        night = carContext.isDarkMode
    }

    /** "Centreren": follow the own position again. */
    fun recenter() {
        browseCenter = null
        browseZoom = BROWSE_ZOOM
    }

    fun zoom(by: Double) {
        browseZoom = (browseZoom + by).coerceIn(MIN_ZOOM, MAX_ZOOM)
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val surface = container.surface ?: return
        release()
        size = container.width to container.height
        val dm = carContext.getSystemService(DisplayManager::class.java)
        val vd =
            dm.createVirtualDisplay(
                "ritmo-car-map",
                container.width,
                container.height,
                container.dpi,
                surface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
            )
        display = vd
        val p = Presentation(carContext, vd.display)
        val view =
            ComposeView(p.context).apply {
                setContent { CarMap() }
            }
        p.setContentView(view)
        p.window?.decorView?.let {
            it.setViewTreeLifecycleOwner(owner)
            it.setViewTreeSavedStateRegistryOwner(owner)
        }
        owner.resume()
        p.show()
        presentation = p
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        visible = visibleArea
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        if (visible == null) visible = stableArea
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        if (mode != CarMapMode.Browse) return
        val center = browseCenter ?: bridge.position.value
        // Metres per pixel at this zoom (512 px tiles), roughly; enough for panning.
        val metersPerPx = 78_271.5 / Math.pow(2.0, browseZoom) * Math.cos(Math.toRadians(center.lat)) / 2
        val dLat = distanceY * metersPerPx / 111_320.0
        val dLon = distanceX * metersPerPx / (111_320.0 * Math.cos(Math.toRadians(center.lat)))
        browseCenter = GeoPoint(center.lat + dLat, center.lon + dLon)
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        zoom(Math.log(scaleFactor.toDouble()) / Math.log(2.0))
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        release()
    }

    private fun release() {
        presentation?.dismiss()
        presentation = null
        display?.release()
        display = null
    }

    @Composable
    private fun CarMap() {
        val spec by bridge.theme.collectAsState()
        val position by bridge.position.collectAsState()
        val trip by bridge.trip.collectAsState(null)
        RitmoTheme(spec, night) {
            CompositionLocalProvider(LocalMapSource provides bridge.mapSource) {
                val area = visible
                val (w, h) = size
                // The vehicle sits low in the part of the screen the template leaves free.
                val anchor =
                    if (area != null && w > 0 && h > 0) {
                        MapAnchor(area.exactCenterX() / w, (area.top + area.height() * 0.72f) / h)
                    } else {
                        MapAnchor(0.5f, 0.7f)
                    }
                val m = mode
                val u = trip?.update
                val camera =
                    when {
                        m is CarMapMode.Preview && m.routes.isNotEmpty() -> overviewCamera(m.routes[m.selected].points)
                        m == CarMapMode.Navigate && u != null ->
                            MapCamera(
                                u.snapped,
                                zoom = if (u.state.onMotorway) 15.0 else 16.3,
                                bearing = u.bearing,
                                tilt = 45.0,
                            )
                        else -> MapCamera(browseCenter ?: position, zoom = browseZoom)
                    }
                val previewRoutes = (m as? CarMapMode.Preview)?.routes.orEmpty()
                Box(Modifier.fillMaxSize()) {
                    ThemedMap(
                        Modifier.fillMaxSize(),
                        camera = camera,
                        route =
                            when (m) {
                                is CarMapMode.Preview -> previewRoutes.getOrNull(m.selected)?.points.orEmpty()
                                CarMapMode.Navigate -> trip?.route?.points.orEmpty()
                                CarMapMode.Browse -> emptyList()
                            },
                        alternatives =
                            if (m is CarMapMode.Preview) {
                                previewRoutes
                                    .filterIndexed {
                                        i,
                                        _,
                                        ->
                                        i != m.selected
                                    }.map { it.points }
                            } else {
                                emptyList()
                            },
                        anchor = if (m is CarMapMode.Preview) MapAnchor() else anchor,
                        showVehicle = m !is CarMapMode.Preview,
                        showTraffic = trip?.showTraffic ?: false,
                        traffic = trip?.traffic,
                        marks = if (m == CarMapMode.Navigate) trip?.marks.orEmpty() else emptyList(),
                    )
                    if (m == CarMapMode.Navigate && u != null && area != null) SpeedCorner(area, u.state.speed)
                }
            }
        }
    }

    /** Limit and current speed in the lower left corner of the free area, in the theme's slots. */
    @Composable
    private fun SpeedCorner(
        area: Rect,
        speed: com.ritmo.core.model.SpeedInfo,
    ) {
        val t = RitmoTheme.current
        val d = LocalDensity.current
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    start = with(d) { area.left.toDp() } + 8.dp,
                    top = with(d) { area.top.toDp() },
                    end = with(d) { (size.first - area.right).toDp() },
                    bottom = with(d) { (size.second - area.bottom).toDp() } + 8.dp,
                ),
        ) {
            Row(
                Modifier.align(Alignment.BottomStart),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                speed.limitKmh?.let { t.slots.speedSign(SpeedSignParams(it, size = 44.dp), Modifier) }
                t.slots.currentSpeed(CurrentSpeedParams(speed), Modifier)
            }
        }
    }

    /** Lifecycle and saved state for the composition in the presentation. */
    private class PresentationOwner :
        LifecycleOwner,
        SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)

        init {
            saved.performRestore(Bundle())
        }

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

        fun resume() {
            registry.currentState = Lifecycle.State.RESUMED
        }
    }

    private companion object {
        const val BROWSE_ZOOM = 14.5
        const val MIN_ZOOM = 6.0
        const val MAX_ZOOM = 18.0
    }
}
