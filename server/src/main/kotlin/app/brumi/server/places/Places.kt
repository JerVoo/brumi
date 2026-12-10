package app.brumi.server.places

import app.brumi.server.BBox
import app.brumi.server.LatLon
import app.brumi.server.Overpass
import app.brumi.server.RouteLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.slf4j.LoggerFactory
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.zip.GZIPInputStream
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

/** A charging location as the app shows it: how many points are free, the fastest one and the price. */
@Serializable
data class ChargingDto(
    val id: String,
    val lat: Double,
    val lon: Double,
    val operator: String?,
    /** Points free now; null when the operator gives no status. */
    val available: Int?,
    val total: Int,
    /** Fastest connector in kW. */
    val maxKw: Int?,
    /** Ad hoc price per kWh in euro, as the operator publishes it. */
    val pricePerKwh: Double?,
    /** Plug types with the fastest power for each, so the app can pick a charger that fits the car. */
    val connectors: List<ConnectorDto> = emptyList(),
    /** "Stationsweg 12, Utrecht". */
    val address: String? = null,
    /** Location name, e.g. "Fastned Velsen". */
    val name: String? = null,
    /** The cheapest tariff per kWh, with its other fees. */
    val tariff: TariffDto? = null,
)

/**
 * A charging tariff in euro, VAT included: per kWh, a start fee per session, per hour of charging, and an idle or
 * parking fee per hour from [idleAfterMinutes] on. Null where it is not charged.
 */
@Serializable
data class TariffDto(
    val perKwh: Double? = null,
    val perSession: Double? = null,
    val perHour: Double? = null,
    val idlePerHour: Double? = null,
    val idleAfterMinutes: Int? = null,
)

/** [type]: type1, type2, ccs1, ccs2, chademo, tesla or other. */
@Serializable
data class ConnectorDto(val type: String, val kw: Int?)

/** A place near the route: how far along it lies and how far beside it. */
@Serializable
data class AlongPlaceDto(val charging: ChargingDto? = null, val fuel: FuelDto? = null, val along: Int, val offset: Int)

@Serializable
data class PlacesAlongRequest(
    val polyline: String,
    val precision: Int = 6,
    /** "charging" or "fuel". */
    val kind: String,
    val fromMeters: Double = 0.0,
    val toMeters: Double = Double.MAX_VALUE,
    val corridorMeters: Double = 4_000.0,
)

@Serializable
data class FuelDto(
    val id: String,
    val lat: Double,
    val lon: Double,
    val brand: String?,
    val name: String?,
    val address: String? = null,
    /** Fuels sold, as far as tagged: petrol, diesel, lpg, cng, lng, hydrogen. Empty when not known. */
    val fuels: List<String> = emptyList(),
)

@Serializable
data class PlacesDto(val charging: List<ChargingDto>, val fuel: List<FuelDto>)

/**
 * Charging locations (NDW, the Dutch national access point under AFIR: status, power and tariffs) and fuel
 * stations (OpenStreetMap, with their brand). Kept in memory; the app asks for what is on screen.
 */
class PlacesService {
    @Volatile var charging: List<ChargingDto> = emptyList()
        set(value) {
            field = value
            chargingGrid = Grid(value) { LatLon(it.lat, it.lon) }
        }

    @Volatile var fuel: List<FuelDto> = emptyList()
        set(value) {
            field = value
            fuelGrid = Grid(value) { LatLon(it.lat, it.lon) }
        }

    @Volatile private var chargingGrid = Grid(emptyList<ChargingDto>()) { LatLon(it.lat, it.lon) }

    @Volatile private var fuelGrid = Grid(emptyList<FuelDto>()) { LatLon(it.lat, it.lon) }

    /**
     * Places of [kind] within [corridor] metres of the route between [from] and [to] metres along it, nearest to
     * the route first per stretch. The route is sampled every few hundred metres; only grid cells near a sample
     * are looked at, so a long route stays cheap.
     */
    fun along(
        route: RouteLine,
        kind: String,
        from: Double,
        to: Double,
        corridor: Double,
    ): List<AlongPlaceDto> {
        val samples = route.samples(SAMPLE_M).filter { it.first in from..to }
        val found = HashMap<Any, AlongPlaceDto>()

        fun <T : Any> collect(
            grid: Grid<T>,
            at: (T) -> LatLon,
            dto: (T, Int, Int) -> AlongPlaceDto,
        ) {
            for ((along, p) in samples) {
                for (item in grid.near(p, corridor)) {
                    val d = at(item).distanceTo(p)
                    if (d > corridor) continue
                    val old = found[item]
                    if (old == null || d < old.offset) found[item] = dto(item, along.toInt(), d.toInt())
                }
            }
        }
        when (kind) {
            "charging" -> collect(chargingGrid, { LatLon(it.lat, it.lon) }) { c, a, o -> AlongPlaceDto(charging = c, along = a, offset = o) }
            "fuel" -> collect(fuelGrid, { LatLon(it.lat, it.lon) }) { f, a, o -> AlongPlaceDto(fuel = f, along = a, offset = o) }
            else -> throw IllegalArgumentException("Onbekende soort")
        }
        return found.values.sortedBy { it.along }.take(MAX_ALONG)
    }

    fun area(
        box: BBox,
        limit: Int = MAX_PER_KIND,
    ): PlacesDto {
        val inBox = { lat: Double, lon: Double -> lon in box.minLon..box.maxLon && lat in box.minLat..box.maxLat }
        return PlacesDto(
            charging.filter { inBox(it.lat, it.lon) }.sortedByDescending { it.maxKw ?: 0 }.take(limit),
            fuel.filter { inBox(it.lat, it.lon) }.take(limit),
        )
    }

    companion object {
        const val MAX_PER_KIND = 300
        const val MAX_ALONG = 400
        private const val SAMPLE_M = 500.0

        /** Largest box the app may ask for, in square degrees (a city and its ring road). */
        const val MAX_AREA = 0.5
    }
}

/** Items in cells of about 2 km, to find what is near a point without looking at all of them. */
internal class Grid<T : Any>(
    items: List<T>,
    private val at: (T) -> LatLon,
) {
    private val cells: Map<Long, List<T>> = items.groupBy { key(at(it).lat, at(it).lon) }

    private fun key(lat: Double, lon: Double): Long = (floor(lat / CELL).toLong() shl 32) + floor(lon / CELL).toLong()

    fun near(p: LatLon, meters: Double): List<T> {
        val dLat = meters / 111_195.0
        val dLon = meters / (111_195.0 * cos(Math.toRadians(p.lat)))
        val out = ArrayList<T>()
        var lat = floor((p.lat - dLat) / CELL) * CELL
        while (lat <= p.lat + dLat) {
            var lon = floor((p.lon - dLon) / CELL) * CELL
            while (lon <= p.lon + dLon) {
                cells[key(lat + CELL / 2, lon + CELL / 2)]?.let(out::addAll)
                lon += CELL
            }
            lat += CELL
        }
        return out
    }

    private companion object {
        const val CELL = 0.02
    }
}

/** Points every [step] metres along the route, with their distance from the start. */
internal fun RouteLine.samples(step: Double): List<Pair<Double, LatLon>> {
    val out = ArrayList<Pair<Double, LatLon>>()
    var along = 0.0
    var next = 0.0
    for (i in points.indices) {
        if (i > 0) along += points[i - 1].distanceTo(points[i])
        if (along >= next || i == points.lastIndex) {
            out += along to points[i]
            next = along + step
        }
    }
    return out
}

// ---------------------------------------------------------------------------------------------------------
// NDW charging points (OCPI)
// ---------------------------------------------------------------------------------------------------------

@Serializable
internal data class OcpiLocation(
    val id: String,
    val coordinates: OcpiCoordinates? = null,
    val operator: OcpiParty? = null,
    val owner: OcpiParty? = null,
    val evses: List<OcpiEvse>? = null,
    val publish: Boolean? = null,
    val address: String? = null,
    val city: String? = null,
    val name: String? = null,
)

@Serializable
internal data class OcpiCoordinates(val latitude: String, val longitude: String)

@Serializable
internal data class OcpiParty(val name: String? = null)

@Serializable
internal data class OcpiEvse(val status: String? = null, val connectors: List<OcpiConnector>? = null)

@Serializable
internal data class OcpiConnector(
    val standard: String? = null,
    val max_electric_power: Long? = null,
    val max_voltage: Long? = null,
    val max_amperage: Long? = null,
    val power_type: String? = null,
    val tariff_ids: List<String>? = null,
)

@Serializable
internal data class OcpiTariff(val id: String, val elements: List<OcpiTariffElement>? = null)

@Serializable
internal data class OcpiTariffElement(
    val price_components: List<OcpiPriceComponent>? = null,
    val restrictions: OcpiRestrictions? = null,
)

@Serializable
internal data class OcpiRestrictions(val min_duration: Long? = null)

@Serializable
internal data class OcpiPriceComponent(val type: String, val price: Double, val vat: Double? = null)

object NdwCharging {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { ignoreUnknownKeys = true }

    /** Each tariff that charges anything, its prices VAT included when the tariff gives the VAT. */
    @OptIn(ExperimentalSerializationApi::class)
    fun tariffs(input: InputStream): Map<String, TariffDto> =
        json
            .decodeFromStream<List<OcpiTariff>>(input)
            .mapNotNull { t -> tariff(t)?.let { t.id to it } }
            .toMap()

    /**
     * The fees of a tariff: the lowest of each kind. A time fee that starts only after a while (OCPI
     * min_duration), and any parking time fee, is the idle fee: what standing at the charger costs.
     */
    internal fun tariff(t: OcpiTariff): TariffDto? {
        val parts =
            t.elements.orEmpty().flatMap { e ->
                e.price_components.orEmpty().filter { it.price > 0 }.map { it to (e.restrictions?.min_duration ?: 0L) }
            }
        if (parts.isEmpty()) return null

        fun euro(c: OcpiPriceComponent) = round2(c.price * (1 + (c.vat ?: 0.0) / 100))
        val idle =
            parts
                .filter { (c, after) -> c.type == "PARKING_TIME" || (c.type == "TIME" && after > 0) }
                .minByOrNull { euro(it.first) }
        return TariffDto(
            perKwh = parts.filter { it.first.type == "ENERGY" }.minOfOrNull { euro(it.first) },
            perSession = parts.filter { it.first.type == "FLAT" }.minOfOrNull { euro(it.first) },
            perHour = parts.filter { (c, after) -> c.type == "TIME" && after == 0L }.minOfOrNull { euro(it.first) },
            idlePerHour = idle?.let { euro(it.first) },
            idleAfterMinutes = idle?.second?.takeIf { it > 0 }?.let { (it / 60).toInt() },
        )
    }

    private fun round2(v: Double) = (v * 100).roundToInt() / 100.0

    @OptIn(ExperimentalSerializationApi::class)
    fun locations(
        input: InputStream,
        tariffs: Map<String, TariffDto>,
    ): List<ChargingDto> =
        json.decodeFromStream<List<OcpiLocation>>(input).mapNotNull { l -> location(l, tariffs) }

    internal fun location(
        l: OcpiLocation,
        tariffs: Map<String, TariffDto>,
    ): ChargingDto? {
        if (l.publish == false) return null
        val lat = l.coordinates?.latitude?.toDoubleOrNull() ?: return null
        val lon = l.coordinates.longitude.toDoubleOrNull() ?: return null
        val evses = l.evses.orEmpty().filter { it.status !in GONE }
        if (evses.isEmpty()) return null
        val connectors = evses.flatMap { it.connectors.orEmpty() }
        val known = evses.filter { it.status != null && it.status != "UNKNOWN" }
        val watts = connectors.mapNotNull { watts(it) }.maxOrNull()
        val prices = connectors.flatMap { it.tariff_ids.orEmpty() }.distinct().mapNotNull { tariffs[it] }
        val tariff = prices.filter { it.perKwh != null }.minByOrNull { it.perKwh!! } ?: prices.firstOrNull()
        val price = tariff?.perKwh
        return ChargingDto(
            id = l.id,
            lat = lat,
            lon = lon,
            operator = (l.operator?.name ?: l.owner?.name)?.let(::shortName),
            available = if (known.isEmpty()) null else known.count { it.status == "AVAILABLE" },
            total = evses.size,
            maxKw = watts?.let { (it / 1000.0).roundToInt() }?.takeIf { it > 0 },
            pricePerKwh = price?.let { (it * 100).roundToInt() / 100.0 },
            name = l.name?.trim()?.ifEmpty { null },
            tariff = tariff,
            address = listOfNotNull(l.address?.trim()?.ifEmpty { null }, l.city?.trim()?.ifEmpty { null }).joinToString(", ").ifEmpty { null },
            connectors =
                connectors
                    .groupBy { plug(it.standard) }
                    .map { (type, list) ->
                        ConnectorDto(type, list.mapNotNull { watts(it) }.maxOrNull()?.let { (it / 1000.0).roundToInt() })
                    }.sortedByDescending { it.kw ?: 0 },
        )
    }

    /** OCPI plug standard to the app's plug names. */
    fun plug(standard: String?): String =
        when (standard) {
            "IEC_62196_T2" -> "type2"
            "IEC_62196_T2_COMBO" -> "ccs2"
            "IEC_62196_T1" -> "type1"
            "IEC_62196_T1_COMBO" -> "ccs1"
            "CHADEMO" -> "chademo"
            "TESLA_S", "TESLA_R" -> "tesla"
            else -> "other"
        }

    /** A connector's power: as given, or from voltage and current (three phases for AC_3_PHASE). */
    private fun watts(c: OcpiConnector): Long? =
        c.max_electric_power?.takeIf { it > 0 }
            ?: run {
                val v = c.max_voltage ?: return null
                val a = c.max_amperage ?: return null
                if (c.power_type == "AC_3_PHASE") v * a * 3 else v * a
            }

    /** "Qwello Benelux BV" becomes "Qwello Benelux". */
    fun shortName(name: String): String = name.replace(LEGAL_FORM, "").trim().ifEmpty { name }

    private val LEGAL_FORM = Regex("""\s+(B\.?V\.?|N\.?V\.?|GmbH|S\.?A\.?|SRL|BVBA|Ltd\.?)$""", RegexOption.IGNORE_CASE)
    private val GONE = setOf("REMOVED", "PLANNED")
}

// ---------------------------------------------------------------------------------------------------------
// Fuel stations (OpenStreetMap)
// ---------------------------------------------------------------------------------------------------------

object OsmFuel {
    const val QUERY = """[out:json][timeout:300];${Overpass.REGION}nwr["amenity"="fuel"](area.a);out center tags;"""

    fun parse(json: String): List<FuelDto> =
        Json.parseToJsonElement(json).jsonObject["elements"]?.jsonArray.orEmpty().mapNotNull { e ->
            val o = e.jsonObject
            val center = o["center"]?.jsonObject
            val lat = (o["lat"] ?: center?.get("lat"))?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val lon = (o["lon"] ?: center?.get("lon"))?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val tags = o["tags"]?.jsonObject?.mapValues { it.value.jsonPrimitive.content }.orEmpty()
            if (tags["access"] in setOf("private", "no")) return@mapNotNull null
            FuelDto(
                id = "${o["type"]?.jsonPrimitive?.content?.first() ?: 'n'}${o["id"]?.jsonPrimitive?.content}",
                lat = lat,
                lon = lon,
                brand = tags["brand"] ?: tags["operator"],
                name = tags["name"],
                address =
                    listOfNotNull(
                        listOfNotNull(tags["addr:street"], tags["addr:housenumber"]).joinToString(" ").ifEmpty { null },
                        tags["addr:city"],
                    ).joinToString(", ").ifEmpty { null },
                fuels = fuels(tags),
            )
        }

    /** The fuels a station's tags say it sells ("fuel:diesel=yes"), in the app's names. */
    fun fuels(tags: Map<String, String>): List<String> =
        tags
            .filter { (k, v) -> k.startsWith("fuel:") && v == "yes" }
            .keys
            .mapNotNull { FUEL_TAGS[it.removePrefix("fuel:")] }
            .distinct()
            .sorted()

    private val FUEL_TAGS =
        mapOf(
            "octane_95" to "petrol",
            "octane_98" to "petrol",
            "octane_100" to "petrol",
            "octane_91" to "petrol",
            "e10" to "petrol",
            "e5" to "petrol",
            "diesel" to "diesel",
            "HGV_diesel" to "diesel",
            "GTL_diesel" to "diesel",
            "biodiesel" to "diesel",
            "lpg" to "lpg",
            "cng" to "cng",
            "biogas" to "cng",
            "lng" to "lng",
            "h70" to "hydrogen",
            "h35" to "hydrogen",
            "hydrogen" to "hydrogen",
        )
}

class PlacesImporter(
    private val places: PlacesService,
    private val ndwUrl: String = "https://opendata.ndw.nu",
    private val overpass: Overpass = Overpass(),
) {
    private val log = LoggerFactory.getLogger(PlacesImporter::class.java)
    private val http =
        HttpClient
            .newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
    private var tariffs: Map<String, TariffDto> = emptyMap()
    private var tariffsAt = 0L

    private fun open(file: String): InputStream {
        val request =
            HttpRequest
                .newBuilder(URI("$ndwUrl/$file"))
                .header("User-Agent", "Brumi/0.1 (navigation server)")
                .timeout(Duration.ofMinutes(5))
                .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofInputStream())
        if (response.statusCode() != 200) throw IllegalStateException("NDW $file: ${response.statusCode()}")
        return GZIPInputStream(response.body().buffered(), 1 shl 16)
    }

    fun refreshCharging() {
        val now = System.currentTimeMillis()
        if (now - tariffsAt > TARIFFS_EVERY) {
            tariffs = open("charging_point_tariffs_ocpi.json.gz").use { NdwCharging.tariffs(it) }
            tariffsAt = now
        }
        val list = open("charging_point_locations_ocpi.json.gz").use { NdwCharging.locations(it, tariffs) }
        if (list.size < 1_000) throw IllegalStateException("Too few charging locations: ${list.size}")
        places.charging = list
        log.info("NDW: {} charging locations, {} tariffs", list.size, tariffs.size)
    }

    fun refreshFuel() {
        val list = OsmFuel.parse(overpass.query(OsmFuel.QUERY))
        if (list.size < 1_000) throw IllegalStateException("Too few fuel stations: ${list.size}")
        places.fuel = list
        log.info("OSM: {} fuel stations", list.size)
    }

    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                runCatching { refreshCharging() }.onFailure { log.warn("NDW charging import failed", it) }
                delay(CHARGING_EVERY)
            }
        }
        scope.launch(Dispatchers.IO) {
            // After the camera import, so Overpass is not asked twice at once.
            delay(Duration.ofMinutes(3).toMillis())
            while (isActive) {
                val ok = runCatching { refreshFuel() }.onFailure { log.warn("OSM fuel import failed", it) }.isSuccess
                delay(if (ok) Duration.ofHours(24).toMillis() else Duration.ofMinutes(30).toMillis())
            }
        }
    }

    private companion object {
        val CHARGING_EVERY = Duration.ofMinutes(5).toMillis()
        val TARIFFS_EVERY = Duration.ofHours(6).toMillis()
    }
}
