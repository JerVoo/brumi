package com.ritmo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ritmo.core.data.history.HistoryRepository
import com.ritmo.core.data.history.RecentDestination
import com.ritmo.core.data.settings.AppSettings
import com.ritmo.core.data.settings.SettingsRepository
import com.ritmo.core.model.DayNightMode
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Place
import com.ritmo.trip.LocationSource
import com.ritmo.trip.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** App-wide state: settings (theme, day/night, toggles) and history. Shared by all phone screens. */
@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        historyRepository: HistoryRepository,
        private val location: LocationSource,
        private val trip: TripRepository,
    ) : ViewModel() {
        /** Own position for the home map; a demo point when unknown or outside the region. */
        val position: StateFlow<GeoPoint?> =
            location
                .fixes()
                .map { if (LocationSource.inRegion(it.point)) it.point else location.startPoint().point }
                .onStart { emit(location.startPoint().point) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        fun planTo(place: Place) {
            trip.destination = place
            trip.route = null
        }

        /** Null until the settings have been read, so the first frame never shows the wrong theme. */
        val settings: StateFlow<AppSettings?> =
            settingsRepository.settings
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)

        val recent: StateFlow<List<RecentDestination>> =
            historyRepository
                .recent()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        fun setTheme(id: String) = launch { settingsRepository.setTheme(id) }

        fun setDayNightMode(mode: DayNightMode) = launch { settingsRepository.setDayNightMode(mode) }

        fun setSpokenInstructions(on: Boolean) = launch { settingsRepository.setSpokenInstructions(on) }

        fun setAvoidMotorways(on: Boolean) = launch { settingsRepository.setAvoidMotorways(on) }

        fun setAskReportConfirmation(on: Boolean) = launch { settingsRepository.setAskReportConfirmation(on) }

        fun setShowTraffic(on: Boolean) = launch { settingsRepository.setShowTraffic(on) }

        fun completeOnboarding() = launch { settingsRepository.setOnboardingDone() }

        private fun launch(block: suspend () -> Unit) {
            viewModelScope.launch { block() }
        }
    }
