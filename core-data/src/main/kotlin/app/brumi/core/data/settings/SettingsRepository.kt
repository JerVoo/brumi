package app.brumi.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.brumi.core.model.Connector
import app.brumi.core.model.DayNightMode
import app.brumi.core.model.Drive
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import app.brumi.core.model.Vehicle
import app.brumi.core.model.VehicleType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** User settings, stored on the device only. */
data class AppSettings(
    /** Null means: use the default theme. */
    val themeId: String? = null,
    val dayNightMode: DayNightMode = DayNightMode.SUN,
    val spokenInstructions: Boolean = true,
    val avoidMotorways: Boolean = false,
    val avoidTolls: Boolean = false,
    val avoidFerries: Boolean = false,
    val askReportConfirmation: Boolean = true,
    val showTraffic: Boolean = true,
    /** Charging locations on the map (free points, power, price). */
    val showCharging: Boolean = false,
    /** Fuel stations on the map, with their brand. */
    val showFuel: Boolean = false,
    /** Aerial photos under the map, whatever the theme. */
    val satellite: Boolean = false,
    /** Set after the first-run explanation (permissions and disclaimer) has been shown. */
    val onboardingDone: Boolean = false,
    val home: Place? = null,
    val work: Place? = null,
    /** km/h above the limit before the speed turns red. */
    val speedMarginKmh: Int = 2,
    /** Short tone when the driver goes over the limit plus margin. */
    val speedWarningSound: Boolean = true,
    /** Speed factor of "Simuleer rit" (developer setting). */
    val simulationSpeed: Float = 2f,
    /** Developer setting: a pretend electric car with this range (km) when no car tells its own; 0 is off. */
    val testRangeKm: Int = 0,
    /** The driver's vehicles, on the phone only. */
    val vehicles: List<Vehicle> = emptyList(),
    /** The vehicle driven now; null for none, and then the map shows every place. */
    val activeVehicleId: String? = null,
) {
    val activeVehicle: Vehicle? get() = vehicles.firstOrNull { it.id == activeVehicleId }
}

/** Which saved place. */
enum class SavedPlace(val label: String) { HOME("Thuis"), WORK("Werk") }

@Singleton
class SettingsRepository
    @Inject
    constructor(private val store: DataStore<Preferences>) {
        val settings: Flow<AppSettings> =
            store.data.map { p ->
                AppSettings(
                    themeId = p[THEME_ID],
                    dayNightMode =
                        p[DAY_NIGHT]?.let { v ->
                            DayNightMode.entries.firstOrNull { it.name == v }
                        } ?: DayNightMode.SUN,
                    spokenInstructions = p[SPOKEN] ?: true,
                    avoidMotorways = p[AVOID_MOTORWAYS] ?: false,
                    avoidTolls = p[AVOID_TOLLS] ?: false,
                    avoidFerries = p[AVOID_FERRIES] ?: false,
                    askReportConfirmation = p[ASK_CONFIRM] ?: true,
                    showTraffic = p[SHOW_TRAFFIC] ?: true,
                    showCharging = p[SHOW_CHARGING] ?: false,
                    showFuel = p[SHOW_FUEL] ?: false,
                    satellite = p[SATELLITE] ?: false,
                    onboardingDone = p[ONBOARDING_DONE] ?: false,
                    home = p[HOME]?.let(::decodePlace),
                    work = p[WORK]?.let(::decodePlace),
                    speedMarginKmh = p[SPEED_MARGIN] ?: 2,
                    speedWarningSound = p[SPEED_SOUND] ?: true,
                    simulationSpeed = p[SIM_SPEED] ?: 2f,
                    testRangeKm = p[TEST_RANGE] ?: 0,
                    vehicles = p[VEHICLES]?.let(::decodeVehicles).orEmpty(),
                    activeVehicleId = p[ACTIVE_VEHICLE],
                )
            }

        /**
         * A random id for this installation, only sent to the Brumi server with reports and votes (for rate limits
         * and the trust score). It says nothing about the person and is reset by clearing the app data.
         */
        suspend fun deviceId(): String {
            store.data.first()[DEVICE_ID]?.let { return it }
            val id = UUID.randomUUID().toString()
            store.edit { if (it[DEVICE_ID] == null) it[DEVICE_ID] = id }
            return store.data.first()[DEVICE_ID] ?: id
        }

        suspend fun setTheme(id: String) {
            store.edit { it[THEME_ID] = id }
        }

        suspend fun setDayNightMode(mode: DayNightMode) {
            store.edit { it[DAY_NIGHT] = mode.name }
        }

        suspend fun setSpokenInstructions(on: Boolean) {
            store.edit { it[SPOKEN] = on }
        }

        suspend fun setAvoidMotorways(on: Boolean) {
            store.edit { it[AVOID_MOTORWAYS] = on }
        }

        suspend fun setAvoidTolls(on: Boolean) {
            store.edit { it[AVOID_TOLLS] = on }
        }

        suspend fun setAvoidFerries(on: Boolean) {
            store.edit { it[AVOID_FERRIES] = on }
        }

        suspend fun setAskReportConfirmation(on: Boolean) {
            store.edit { it[ASK_CONFIRM] = on }
        }

        suspend fun setShowTraffic(on: Boolean) {
            store.edit { it[SHOW_TRAFFIC] = on }
        }

        suspend fun setShowCharging(on: Boolean) {
            store.edit { it[SHOW_CHARGING] = on }
        }

        suspend fun setSatellite(on: Boolean) {
            store.edit { it[SATELLITE] = on }
        }

        suspend fun setShowFuel(on: Boolean) {
            store.edit { it[SHOW_FUEL] = on }
        }

        suspend fun setOnboardingDone() {
            store.edit { it[ONBOARDING_DONE] = true }
        }

        suspend fun setSavedPlace(which: SavedPlace, place: Place?) {
            val key = if (which == SavedPlace.HOME) HOME else WORK
            store.edit { if (place == null) it.remove(key) else it[key] = encodePlace(place) }
        }

        suspend fun setSpeedMargin(kmh: Int) {
            store.edit { it[SPEED_MARGIN] = kmh.coerceIn(0, 10) }
        }

        suspend fun setSpeedWarningSound(on: Boolean) {
            store.edit { it[SPEED_SOUND] = on }
        }

        suspend fun setSimulationSpeed(factor: Float) {
            store.edit { it[SIM_SPEED] = factor }
        }

        suspend fun setTestRangeKm(km: Int) {
            store.edit { it[TEST_RANGE] = km.coerceIn(0, 1_000) }
        }

        /** Adds [vehicle], or replaces the one with its id. A new vehicle becomes the one driven. */
        suspend fun saveVehicle(vehicle: Vehicle) {
            store.edit { p ->
                val list = p[VEHICLES]?.let(::decodeVehicles).orEmpty()
                val isNew = list.none { it.id == vehicle.id }
                p[VEHICLES] =
                    encodeVehicles(if (isNew) list + vehicle else list.map { if (it.id == vehicle.id) vehicle else it })
                if (isNew) p[ACTIVE_VEHICLE] = vehicle.id
            }
        }

        suspend fun removeVehicle(id: String) {
            store.edit { p ->
                p[VEHICLES] = encodeVehicles(p[VEHICLES]?.let(::decodeVehicles).orEmpty().filter { it.id != id })
                if (p[ACTIVE_VEHICLE] == id) p.remove(ACTIVE_VEHICLE)
            }
        }

        /** The vehicle driven now; null for none. */
        suspend fun setActiveVehicle(id: String?) {
            store.edit { if (id == null) it.remove(ACTIVE_VEHICLE) else it[ACTIVE_VEHICLE] = id }
        }

        private companion object {
            val VEHICLES = stringPreferencesKey("vehicles")
            val ACTIVE_VEHICLE = stringPreferencesKey("active_vehicle")
            val DEVICE_ID = stringPreferencesKey("device_id")
            val HOME = stringPreferencesKey("home")
            val WORK = stringPreferencesKey("work")
            val SPEED_MARGIN = intPreferencesKey("speed_margin_kmh")
            val SPEED_SOUND = booleanPreferencesKey("speed_warning_sound")
            val SIM_SPEED = floatPreferencesKey("simulation_speed")
            val TEST_RANGE = intPreferencesKey("test_range_km")
            val THEME_ID = stringPreferencesKey("theme_id")
            val DAY_NIGHT = stringPreferencesKey("day_night_mode")
            val SPOKEN = booleanPreferencesKey("spoken_instructions")
            val AVOID_MOTORWAYS = booleanPreferencesKey("avoid_motorways")
            val AVOID_TOLLS = booleanPreferencesKey("avoid_tolls")
            val AVOID_FERRIES = booleanPreferencesKey("avoid_ferries")
            val ASK_CONFIRM = booleanPreferencesKey("ask_report_confirmation")
            val SHOW_TRAFFIC = booleanPreferencesKey("show_traffic")
            val SHOW_CHARGING = booleanPreferencesKey("show_charging")
            val SHOW_FUEL = booleanPreferencesKey("show_fuel")
            val SATELLITE = booleanPreferencesKey("satellite")
            val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        }
    }

/** The avoid-settings as routing options. */
val AppSettings.routeOptions: app.brumi.core.data.routing.RouteOptions
    get() =
        app.brumi.core.data.routing
            .RouteOptions(avoidMotorways, avoidTolls, avoidFerries)

internal fun encodeVehicles(list: List<Vehicle>): String =
    buildJsonArray {
        list.forEach { v ->
            add(
                buildJsonObject {
                    put("id", v.id)
                    put("description", v.description)
                    put("plate", v.plate)
                    v.type?.let { put("type", it.name) }
                    v.drive?.let { put("drive", it.name) }
                    putJsonArray("plugs") { v.plugs.forEach { add(it.key) } }
                },
            )
        }
    }.toString()

internal fun decodeVehicles(s: String): List<Vehicle> =
    runCatching {
        Json.parseToJsonElement(s).jsonArray.mapNotNull { e ->
            val o = e.jsonObject

            fun str(key: String) = o[key]?.jsonPrimitive?.contentOrNull
            Vehicle(
                id = str("id") ?: return@mapNotNull null,
                description = str("description").orEmpty(),
                plate = str("plate").orEmpty(),
                type = str("type")?.let { n -> VehicleType.entries.firstOrNull { it.name == n } },
                drive = str("drive")?.let { n -> Drive.entries.firstOrNull { it.name == n } },
                plugs =
                    o["plugs"]
                        ?.jsonArray
                        .orEmpty()
                        .mapNotNull { it.jsonPrimitive.contentOrNull?.let(Connector::fromKey) }
                        .toSet(),
            )
        }
    }.getOrDefault(emptyList())

private const val SEP = ''

internal fun encodePlace(p: Place): String =
    listOf(
        p.name,
        p.detail,
        p.point.lat,
        p.point.lon,
    ).joinToString(SEP.toString())

internal fun decodePlace(s: String): Place? {
    val parts = s.split(SEP)
    if (parts.size != 4) return null
    val lat = parts[2].toDoubleOrNull() ?: return null
    val lon = parts[3].toDoubleOrNull() ?: return null
    return Place(parts[0], parts[1], GeoPoint(lat, lon))
}
