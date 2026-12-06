package com.ritmo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ritmo.core.data.history.HistoryRepository
import com.ritmo.core.data.history.RecentDestination
import com.ritmo.core.data.settings.AppSettings
import com.ritmo.core.data.settings.SettingsRepository
import com.ritmo.core.model.DayNightMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
    ) : ViewModel() {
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
