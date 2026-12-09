package app.brumi.core.data.search

import app.brumi.core.data.network.JsonHttp
import app.brumi.core.model.Country
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

/** Place categories for the quick picks and stops along the route. */
enum class PlaceCategory(val label: String, val iconKey: String, internal val osmTag: String) {
    FUEL("Tanken", "fuel", "amenity.fuel"),
    CHARGING("Laden", "charge", "amenity.charging_station"),
    PARKING("Parkeren", "parking", "amenity.parking"),
}

interface PlaceSearch {
    /** Places matching [query], nearest to [near] first when given. */
    suspend fun search(query: String, near: GeoPoint?): List<Place>

    /** Places of [category] near [near], nearest first. */
    suspend fun nearby(category: PlaceCategory, near: GeoPoint, limit: Int = 10): List<Place>

    /** The address at [point] ("Stationsweg 12"), or null when nothing is known there. */
    suspend fun reverse(point: GeoPoint): Place?
}

/** Search with a Photon server (OpenStreetMap data), limited to the v1 region. */
class PhotonPlaceSearch(
    private val baseUrl: String,
    private val http: JsonHttp,
) : PlaceSearch {
    override suspend fun search(query: String, near: GeoPoint?): List<Place> {
        if (query.isBlank()) return emptyList()
        val url =
            buildString {
                append(baseUrl.trimEnd('/'))
                append("/api?limit=10&q=")
                append(URLEncoder.encode(query.trim(), "UTF-8"))
                append("&bbox=$REGION_BBOX")
                if (near != null) append("&lat=${near.lat}&lon=${near.lon}")
            }
        val features = http.get(url).jsonObject["features"]?.jsonArray ?: return emptyList()
        return features.mapNotNull { parse(it.jsonObject) }.distinctBy { it.name + it.detail }
    }

    override suspend fun nearby(category: PlaceCategory, near: GeoPoint, limit: Int): List<Place> {
        val url =
            "${baseUrl.trimEnd('/')}/api?include=osm.${category.osmTag}&limit=$limit" +
                "&lat=${near.lat}&lon=${near.lon}&location_bias_scale=0.1&zoom=15&bbox=$REGION_BBOX"
        val features = http.get(url).jsonObject["features"]?.jsonArray ?: return emptyList()
        return features
            .mapNotNull { parse(it.jsonObject, fallbackName = category.label) }
            .sortedBy { it.point.distanceTo(near) }
    }

    override suspend fun reverse(point: GeoPoint): Place? {
        val url = "${baseUrl.trimEnd('/')}/reverse?limit=1&lat=${point.lat}&lon=${point.lon}"
        val feature =
            http
                .get(url)
                .jsonObject["features"]
                ?.jsonArray
                ?.firstOrNull() ?: return null
        // Keep the chosen point itself: the nearest address may be a few metres away.
        return parse(feature.jsonObject)?.copy(point = point)
    }

    private fun parse(feature: JsonObject, fallbackName: String? = null): Place? {
        val coords = feature["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: return null
        val p = feature["properties"]?.jsonObject ?: return null

        fun prop(name: String) = p[name]?.jsonPrimitive?.contentOrNull
        val street = listOfNotNull(prop("street"), prop("housenumber")).joinToString(" ").ifBlank { null }
        val name = prop("name") ?: street ?: fallbackName ?: return null
        val detail =
            listOfNotNull(
                street.takeIf { it != name },
                listOfNotNull(prop("postcode"), prop("city")).joinToString(" ").ifBlank { null }.takeIf { it != name },
                prop("country"),
            ).joinToString(", ")
        val country =
            when (prop("countrycode")?.uppercase()) {
                "NL" -> Country.NL
                "BE" -> Country.BE
                "LU" -> Country.LU
                "DE" -> Country.DE
                else -> Country.OTHER
            }
        return Place(name, detail, GeoPoint(coords[1].jsonPrimitive.double, coords[0].jsonPrimitive.double), country)
    }

    companion object {
        /** Netherlands, Belgium, Luxembourg and Germany: minLon,minLat,maxLon,maxLat. */
        const val REGION_BBOX = "2.5,49.4,15.1,55.1"
    }
}
