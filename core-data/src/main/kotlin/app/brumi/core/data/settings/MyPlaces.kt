package app.brumi.core.data.settings

import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * One of "Mijn plaatsen": Thuis and Werk (always there, [fixed]) and up to [MAX_MY_PLACES] in all with the driver's
 * own. Kept on the phone only; [uses] counts the trips to it, for the order of the suggestions.
 */
data class MyPlace(
    val id: String,
    val name: String,
    val icon: String,
    val place: Place? = null,
    val uses: Int = 0,
) {
    val fixed: Boolean get() = id == HOME_ID || id == WORK_ID

    companion object {
        const val HOME_ID = "home"
        const val WORK_ID = "work"
    }
}

/** Thuis and Werk included. */
const val MAX_MY_PLACES = 10

/** The icons a place can have. */
val PLACE_ICONS: List<String> =
    listOf(
        "home",
        "work",
        "star",
        "heart",
        "people",
        "school",
        "shop",
        "food",
        "cafe",
        "medical",
        "sport",
        "tree",
        "beach",
        "parking",
        "train",
        "plane",
        "hotel",
        "music",
        "paw",
        "flag",
    )

/** A trip ends at a place of mine when it is this close (m). */
internal const val SAME_PLACE_METERS = 100.0

/** Thuis, Werk and the own places in the driver's order; places not in [order] (new ones) at the end. */
internal fun myPlaces(
    home: Place?,
    work: Place?,
    own: List<MyPlace>,
    order: List<String>,
    uses: Map<String, Int>,
): List<MyPlace> {
    val all =
        listOf(
            MyPlace(MyPlace.HOME_ID, SavedPlace.HOME.label, "home", home),
            MyPlace(MyPlace.WORK_ID, SavedPlace.WORK.label, "work", work),
        ) + own
    return all
        .map { it.copy(uses = uses[it.id] ?: 0) }
        .sortedBy { p -> order.indexOf(p.id).let { if (it < 0) Int.MAX_VALUE else it } }
}

/** The one of [places] that [point] is, if any: the nearest within [SAME_PLACE_METERS]. */
internal fun placeAt(places: List<MyPlace>, point: GeoPoint): MyPlace? =
    places
        .filter { it.place != null }
        .map { it to it.place!!.point.distanceTo(point) }
        .filter { it.second <= SAME_PLACE_METERS }
        .minByOrNull { it.second }
        ?.first

internal fun encodeMyPlaces(list: List<MyPlace>): String =
    buildJsonArray {
        list.filter { !it.fixed }.forEach { p ->
            add(
                buildJsonObject {
                    put("id", p.id)
                    put("name", p.name)
                    put("icon", p.icon)
                    p.place?.let { put("place", encodePlace(it)) }
                },
            )
        }
    }.toString()

internal fun decodeMyPlaces(s: String): List<MyPlace> =
    runCatching {
        Json.parseToJsonElement(s).jsonArray.mapNotNull { e ->
            val o = e.jsonObject

            fun str(key: String) = o[key]?.jsonPrimitive?.contentOrNull
            MyPlace(
                id = str("id") ?: return@mapNotNull null,
                name = str("name").orEmpty(),
                icon = str("icon") ?: "star",
                place = str("place")?.let(::decodePlace),
            )
        }
    }.getOrDefault(emptyList())

internal fun encodeUses(uses: Map<String, Int>): String =
    buildJsonObject { uses.forEach { (k, v) -> put(k, v) } }.toString()

internal fun decodeUses(s: String): Map<String, Int> =
    runCatching {
        Json
            .parseToJsonElement(s)
            .jsonObject
            .mapNotNull { (k, v) ->
                v.jsonPrimitive.intOrNull?.let { k to it }
            }.toMap()
    }.getOrDefault(emptyMap())
