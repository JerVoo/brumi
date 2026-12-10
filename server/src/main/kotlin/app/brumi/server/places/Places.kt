package app.brumi.server.places

import app.brumi.server.BBox
import app.brumi.server.Overpass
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
)

@Serializable
data class FuelDto(val id: String, val lat: Double, val lon: Double, val brand: String?, val name: String?)

@Serializable
data class PlacesDto(val charging: List<ChargingDto>, val fuel: List<FuelDto>)

/**
 * Charging locations (NDW, the Dutch national access point under AFIR: status, power and tariffs) and fuel
 * stations (OpenStreetMap, with their brand). Kept in memory; the app asks for what is on screen.
 */
class PlacesService {
    @Volatile var charging: List<ChargingDto> = emptyList()

    @Volatile var fuel: List<FuelDto> = emptyList()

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

        /** Largest box the app may ask for, in square degrees (a city and its ring road). */
        const val MAX_AREA = 0.5
    }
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
)

@Serializable
internal data class OcpiCoordinates(val latitude: String, val longitude: String)

@Serializable
internal data class OcpiParty(val name: String? = null)

@Serializable
internal data class OcpiEvse(val status: String? = null, val connectors: List<OcpiConnector>? = null)

@Serializable
internal data class OcpiConnector(
    val max_electric_power: Long? = null,
    val max_voltage: Long? = null,
    val max_amperage: Long? = null,
    val power_type: String? = null,
    val tariff_ids: List<String>? = null,
)

@Serializable
internal data class OcpiTariff(val id: String, val elements: List<OcpiTariffElement>? = null)

@Serializable
internal data class OcpiTariffElement(val price_components: List<OcpiPriceComponent>? = null)

@Serializable
internal data class OcpiPriceComponent(val type: String, val price: Double, val vat: Double? = null)

object NdwCharging {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json { ignoreUnknownKeys = true }

    /** Price per kWh of each tariff that has one, VAT included when the tariff gives it. */
    @OptIn(ExperimentalSerializationApi::class)
    fun tariffs(input: InputStream): Map<String, Double> =
        json
            .decodeFromStream<List<OcpiTariff>>(input)
            .mapNotNull { t ->
                val energy =
                    t.elements
                        ?.flatMap { it.price_components.orEmpty() }
                        ?.firstOrNull { it.type == "ENERGY" && it.price > 0 }
                        ?: return@mapNotNull null
                t.id to energy.price * (1 + (energy.vat ?: 0.0) / 100)
            }.toMap()

    @OptIn(ExperimentalSerializationApi::class)
    fun locations(
        input: InputStream,
        tariffs: Map<String, Double>,
    ): List<ChargingDto> =
        json.decodeFromStream<List<OcpiLocation>>(input).mapNotNull { l -> location(l, tariffs) }

    internal fun location(
        l: OcpiLocation,
        tariffs: Map<String, Double>,
    ): ChargingDto? {
        if (l.publish == false) return null
        val lat = l.coordinates?.latitude?.toDoubleOrNull() ?: return null
        val lon = l.coordinates.longitude.toDoubleOrNull() ?: return null
        val evses = l.evses.orEmpty().filter { it.status !in GONE }
        if (evses.isEmpty()) return null
        val connectors = evses.flatMap { it.connectors.orEmpty() }
        val known = evses.filter { it.status != null && it.status != "UNKNOWN" }
        val watts = connectors.mapNotNull { watts(it) }.maxOrNull()
        val price = connectors.flatMap { it.tariff_ids.orEmpty() }.mapNotNull { tariffs[it] }.minOrNull()
        return ChargingDto(
            id = l.id,
            lat = lat,
            lon = lon,
            operator = (l.operator?.name ?: l.owner?.name)?.let(::shortName),
            available = if (known.isEmpty()) null else known.count { it.status == "AVAILABLE" },
            total = evses.size,
            maxKw = watts?.let { (it / 1000.0).roundToInt() }?.takeIf { it > 0 },
            pricePerKwh = price?.let { (it * 100).roundToInt() / 100.0 },
        )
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
            )
        }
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
    private var tariffs: Map<String, Double> = emptyMap()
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
