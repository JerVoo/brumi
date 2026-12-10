package app.brumi.core.map

import android.graphics.RectF
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import app.brumi.core.theme.slots.MapDecorationParams
import app.brumi.core.theme.slots.Slot
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A theme's ornaments (Christmas trees, pumpkins, fireworks) scattered over the map, as in the prototype.
 * They stand on fixed places in a grid over the world, so they move with the map and come back on the same
 * spot. A place on a road, the route, water or a label stays empty: the ornament may never hide what the
 * driver needs. The theme draws the ornament; the map decides where.
 */
@Composable
internal fun MapOrnaments(
    map: MapLibreMap,
    tick: () -> Int,
    width: Float,
    height: Float,
    ornament: Slot<MapDecorationParams>,
) {
    val density = LocalDensity.current
    val clearance = with(density) { ORNAMENT_SIZE.toPx() } * 0.6f
    // Whether a cell's place is free, worked out once when it first comes on screen.
    val free = remember(map) { HashMap<Long, Boolean>() }
    val places by remember(map, width, height) {
        derivedStateOf {
            tick()
            if (map.cameraPosition.zoom < MIN_ZOOM) return@derivedStateOf emptyList()
            val bounds = map.projection.visibleRegion.latLngBounds
            val rows = floor(bounds.latitudeSouth / CELL_LAT).toLong()..floor(bounds.latitudeNorth / CELL_LAT).toLong()
            val cols = floor(bounds.longitudeWest / CELL_LON).toLong()..floor(bounds.longitudeEast / CELL_LON).toLong()
            if ((rows.last - rows.first + 1) * (cols.last - cols.first + 1) >
                MAX_CELLS
            ) {
                return@derivedStateOf emptyList()
            }
            buildList {
                for (row in rows) {
                    for (col in cols) {
                        val cell = row * CELL_KEY + col
                        val hash = mix(cell)
                        if ((hash and 0xFF) >= DENSITY) continue
                        val lat = (row + 0.15 + 0.7 * ((hash ushr 8) and 0xFF) / 255.0) * CELL_LAT
                        val lon = (col + 0.15 + 0.7 * ((hash ushr 16) and 0xFF) / 255.0) * CELL_LON
                        val screen = map.projection.toScreenLocation(LatLng(lat, lon))
                        val onScreen = screen.x in 0f..width && screen.y in 0f..height
                        val ok =
                            free[cell] ?: if (onScreen) {
                                isFree(map, screen.x, screen.y, clearance).also { free[cell] = it }
                            } else {
                                continue
                            }
                        if (ok) add(Ornament(cell, LatLng(lat, lon), ((hash ushr 24) and 0xFF).toInt()))
                    }
                }
            }
        }
    }
    places.forEach { place ->
        key(place.cell) {
            Box(
                Modifier.layout { measurable, constraints ->
                    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        tick()
                        val screen = map.projection.toScreenLocation(place.at)
                        p.place(
                            IntOffset((screen.x - p.width / 2f).roundToInt(), (screen.y - p.height / 2f).roundToInt()),
                        )
                    }
                },
            ) { ornament(MapDecorationParams(place.index, ORNAMENT_SIZE), Modifier) }
        }
    }
}

private data class Ornament(val cell: Long, val at: LatLng, val index: Int)

/** No road, route, railway, river, water area or label within [r] px of the place. */
private fun isFree(
    map: MapLibreMap,
    x: Float,
    y: Float,
    r: Float,
): Boolean =
    map.queryRenderedFeatures(RectF(x - r, y - r, x + r, y + r)).none { feature ->
        val type = feature.geometry()?.type()
        type == "LineString" ||
            type == "MultiLineString" ||
            type == "Point" ||
            type == "MultiPoint" ||
            feature.getStringProperty("class") in WATER
    }

/** A fixed pseudo-random number per cell (SplitMix64). */
private fun mix(cell: Long): Long {
    var z = cell + -0x61c8864680b583ebL
    z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
    z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
    return z xor (z ushr 31)
}

private val WATER = setOf("water", "ocean", "lake", "river", "pond", "basin", "dock", "swimming_pool")
private val ORNAMENT_SIZE =
    androidx.compose.ui.unit
        .Dp(34f)

/** About 330 m by 330 m in the Netherlands. */
private const val CELL_LAT = 0.003
private const val CELL_LON = 0.0049
private const val CELL_KEY = 1_000_000L

/** Out of 256: about one cell in four gets an ornament. */
private const val DENSITY = 64L
private const val MIN_ZOOM = 13.5
private const val MAX_CELLS = 600
