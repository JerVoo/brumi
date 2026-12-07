package com.ritmo.car

import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Alert
import androidx.car.app.model.AlertCallback
import androidx.car.app.model.CarText
import androidx.car.app.model.Template
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.Destination
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Trip
import androidx.car.app.versioning.CarAppApiLevels
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.ritmo.core.model.ToastMessage
import kotlinx.coroutines.launch

/**
 * The trip on the car screen: maneuver, distance and lane arrows from the shared trip, the arrival estimate and
 * the action strip (Melden, Geluid, Stop). The same data goes to the instrument cluster through
 * [NavigationManager]. Questions and the reroute advice appear as navigation alerts with a time-out.
 */
class CarNavigationScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
) : RitmoCarScreen(carContext, bridge, map) {
    private var trip: CarTrip? = null
    private var shownToast: ToastMessage? = null
    private var shownReroute: Any? = null
    private var finished = false
    private val navigation = carContext.getCarService(NavigationManager::class.java)

    init {
        bridge.attach()
        navigation.setNavigationManagerCallback(
            object : NavigationManagerCallback {
                override fun onStopNavigation() {
                    bridge.stop()
                }
            },
        )
        navigation.navigationStarted()
        lifecycleScope.launch {
            bridge.trip.collect { t ->
                if (t == null) {
                    // Stopped on the phone, or here.
                    endTrip()
                    return@collect
                }
                trip = t
                if (t.arrived) {
                    finished = true
                    navigation.navigationEnded()
                    screenManager.push(CarArrivalScreen(carContext, bridge, map, t.route.destination.name))
                    return@collect
                }
                messages(t)
                sendToCluster(t)
                invalidate()
            }
        }
        lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    if (!finished) navigation.navigationEnded()
                    bridge.detach()
                }
            },
        )
    }

    private fun endTrip() {
        if (finished) return
        finished = true
        navigation.navigationEnded()
        screenManager.popToRoot()
    }

    override fun onGetTemplate(): Template {
        map.mode = CarMapMode.Navigate
        val t = trip
        val u = t?.update
        val info =
            if (u == null) {
                RoutingInfo.Builder().setLoading(true).build()
            } else {
                val s = u.state
                RoutingInfo
                    .Builder()
                    .setCurrentStep(
                        CarGuidance.step(s.instruction, icons, s.lanes),
                        CarGuidance.distance(s.instruction.distanceMeters),
                    ).apply { CarGuidance.thenStep(s.instruction, icons)?.let(::setNextStep) }
                    .build()
            }
        val b =
            NavigationTemplate
                .Builder()
                .setNavigationInfo(info)
                .setActionStrip(
                    ActionStrip
                        .Builder()
                        .addAction(
                            action("Melden", "report") { screenManager.push(CarReportScreen(carContext, bridge, map)) },
                        ).addAction(
                            action(
                                if (bridge.spoken.value) "Geluid uit" else "Geluid aan",
                                if (bridge.spoken.value) "volume" else "volume_off",
                            ) {
                                bridge.toggleSound()
                                invalidate()
                            },
                        ).addAction(action("Stop", "stop") { bridge.stop() })
                        .build(),
                ).setMapActionStrip(
                    ActionStrip
                        .Builder()
                        .addAction(Action.PAN)
                        .addAction(iconAction("zoom_in") { map.zoom(1.0) })
                        .addAction(iconAction("zoom_out") { map.zoom(-1.0) })
                        .build(),
                )
        u?.let { b.setDestinationTravelEstimate(CarGuidance.estimate(it.state.eta)) }
        return b.build()
    }

    /** Short messages as a car toast; questions and the reroute advice as an alert with two buttons. */
    private fun messages(t: CarTrip) {
        val toast = t.toast
        if (toast != null && toast != shownToast) {
            shownToast = toast
            if (toast.undoLabel != null && alertsSupported()) {
                alert(
                    id = ALERT_TOAST,
                    title = toast.text,
                    primary = toast.undoLabel!! to bridge::toastPrimary,
                    secondary = toast.secondaryLabel?.let { it to bridge::toastSecondary },
                    seconds = if (toast.secondaryLabel != null) 10 else 6,
                )
            } else {
                CarToast.makeText(carContext, toast.text, CarToast.LENGTH_LONG).show()
            }
            bridge.toastShown()
        }
        val offer = t.reroute
        if (offer != null && offer != shownReroute && alertsSupported()) {
            shownReroute = offer
            alert(
                id = ALERT_REROUTE,
                title = "${offer.reason} · ${offer.savedMinutes} min sneller via ${offer.viaRoad}",
                primary = "Kies route" to bridge::acceptReroute,
                secondary = "Blijven" to bridge::dismissReroute,
                seconds = 20,
            )
        }
        if (offer == null) shownReroute = null
    }

    private fun alertsSupported() = carContext.carAppApiLevel >= CarAppApiLevels.LEVEL_5

    private fun alert(
        id: Int,
        title: String,
        primary: Pair<String, () -> Unit>,
        secondary: Pair<String, () -> Unit>?,
        seconds: Int,
    ) {
        val a =
            Alert
                .Builder(id, CarText.create(title), seconds * 1_000L)
                .addAction(action(primary.first) { primary.second() })
                .setCallback(
                    object : AlertCallback {
                        override fun onCancel(reason: Int) = Unit

                        override fun onDismiss() = Unit
                    },
                )
        secondary?.let { (label, act) -> a.addAction(action(label) { act() }) }
        carContext.getCarService(AppManager::class.java).showAlert(a.build())
    }

    /** The instrument cluster and the notification outside the app get the same step and estimate. */
    private fun sendToCluster(t: CarTrip) {
        val u = t.update ?: return
        val s = u.state
        val estimate = CarGuidance.estimate(s.eta)
        val cluster =
            Trip
                .Builder()
                .addStep(CarGuidance.step(s.instruction, icons), estimate)
                .addDestination(
                    Destination
                        .Builder()
                        .setName(t.route.destination.name)
                        .setAddress(t.route.destination.detail)
                        .build(),
                    estimate,
                ).apply { if (s.instruction.road.isNotBlank()) setCurrentRoad(s.instruction.road) }
                .build()
        runCatching { navigation.updateTrip(cluster) }
    }

    private companion object {
        const val ALERT_TOAST = 1
        const val ALERT_REROUTE = 2
    }
}
