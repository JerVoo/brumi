package com.ritmo.trip

import com.ritmo.core.model.Place
import com.ritmo.core.model.Route
import com.ritmo.core.navigation.TrackPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Where the positions of a trip come from. */
enum class TripMode { GPS, SIMULATE, REPLAY }

/** What a finished trip looked like, for the arrival screen. */
data class TripSummary(
    val destination: Place,
    val arrivalTime: String,
    val drivenMeters: Int,
    val drivingMinutes: Int,
    val reportsMade: Int,
)

/** The trip being planned or driven. Kept in memory only: no trip history leaves the device. */
@Singleton
class TripRepository
    @Inject
    constructor() {
        var destination: Place? = null
        var route: Route? = null

        /** A recorded GPS track to play back instead of real GPS (developer setting). */
        var replayTrack: List<TrackPoint>? = null

        /** Reports sent during the current trip. */
        var reportsMade: Int = 0

        /** The last trip that was stopped before arriving, so it can be resumed from the start screen. */
        private val stopped = MutableStateFlow<Place?>(null)
        val unfinished: StateFlow<Place?> = stopped

        fun markUnfinished(place: Place?) {
            stopped.value = place
        }

        /** The summary of the trip that just ended, shown once on the arrival screen. */
        var lastSummary: TripSummary? = null
    }
