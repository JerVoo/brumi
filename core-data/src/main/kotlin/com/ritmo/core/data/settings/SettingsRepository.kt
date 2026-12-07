package com.ritmo.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ritmo.core.model.DayNightMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
    /** Set after the first-run explanation (permissions and disclaimer) has been shown. */
    val onboardingDone: Boolean = false,
)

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
                    onboardingDone = p[ONBOARDING_DONE] ?: false,
                )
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

        suspend fun setOnboardingDone() {
            store.edit { it[ONBOARDING_DONE] = true }
        }

        private companion object {
            val THEME_ID = stringPreferencesKey("theme_id")
            val DAY_NIGHT = stringPreferencesKey("day_night_mode")
            val SPOKEN = booleanPreferencesKey("spoken_instructions")
            val AVOID_MOTORWAYS = booleanPreferencesKey("avoid_motorways")
            val AVOID_TOLLS = booleanPreferencesKey("avoid_tolls")
            val AVOID_FERRIES = booleanPreferencesKey("avoid_ferries")
            val ASK_CONFIRM = booleanPreferencesKey("ask_report_confirmation")
            val SHOW_TRAFFIC = booleanPreferencesKey("show_traffic")
            val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        }
    }

/** The avoid-settings as routing options. */
val AppSettings.routeOptions: com.ritmo.core.data.routing.RouteOptions
    get() =
        com.ritmo.core.data.routing
            .RouteOptions(avoidMotorways, avoidTolls, avoidFerries)
