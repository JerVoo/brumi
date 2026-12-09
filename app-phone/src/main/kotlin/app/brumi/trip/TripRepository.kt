package app.brumi.trip

import app.brumi.core.model.Place
import app.brumi.core.model.Route
import app.brumi.core.navigation.TrackPoint
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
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

        /** Stops on the way, in order. */
        private val stopList = MutableStateFlow<List<Place>>(emptyList())
        val stops: StateFlow<List<Place>> = stopList
        private val stopEdits = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Fires when the driver adds or removes a stop, so a running trip plans again. */
        val stopsEdited: SharedFlow<Unit> = stopEdits

        fun addStop(place: Place) {
            stopList.value = stopList.value + place
            stopEdits.tryEmit(Unit)
        }

        fun clearStops(notify: Boolean = true) {
            stopList.value = emptyList()
            if (notify) stopEdits.tryEmit(Unit)
        }

        /** The first stop was reached: it is no longer part of the trip (no new route needed). */
        fun stopReached() {
            stopList.value = stopList.value.drop(1)
        }

        /** A recorded GPS track to play back instead of real GPS (developer setting). */
        var replayTrack: List<TrackPoint>? = null

        /** Last known position during a trip (also simulated), for searching along the route. */
        @Volatile
        var lastPosition: app.brumi.core.model.GeoPoint? = null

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
