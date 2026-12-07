package com.ritmo.trip

import com.ritmo.core.model.Place
import com.ritmo.core.model.Route
import javax.inject.Inject
import javax.inject.Singleton

/** The trip being planned or driven. Kept in memory only: no trip history leaves the device. */
@Singleton
class TripRepository
    @Inject
    constructor() {
        var destination: Place? = null
        var route: Route? = null
    }
