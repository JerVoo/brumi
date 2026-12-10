package app.brumi.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.Place
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

/** Android Auto entry point (navigation category). */
class BrumiCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator
                .Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(): Session = BrumiCarSession()
}

/** One connection to a car: the map surface plus the screen stack. A running trip opens straight away. */
class BrumiCarSession : Session() {
    private lateinit var bridge: CarBridge
    private lateinit var map: CarMapRenderer

    override fun onCreateScreen(intent: Intent): Screen {
        bridge = EntryPointAccessors.fromApplication(carContext.applicationContext, CarEntryPoint::class.java).bridge()
        map = CarMapRenderer(carContext, bridge).also { it.register() }
        val energy = CarEnergyReader(carContext, bridge::reportEnergy).also { it.start() }
        lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) = energy.stop()
            },
        )
        val home = CarHomeScreen(carContext, bridge, map)
        lifecycleScope.launch {
            // A trip started on the phone continues on the car screen.
            bridge.awaitTrip()
            if (carContext.getCarService(androidx.car.app.ScreenManager::class.java).top !is CarNavigationScreen) {
                carContext
                    .getCarService(
                        androidx.car.app.ScreenManager::class.java,
                    ).push(CarNavigationScreen(carContext, bridge, map))
            }
        }
        navigateIntent(intent)?.let { place ->
            carContext.getCarService(androidx.car.app.ScreenManager::class.java).push(home)
            return CarRoutePreviewScreen(carContext, bridge, map, place)
        }
        return home
    }

    override fun onNewIntent(intent: Intent) {
        val place = navigateIntent(intent) ?: return
        val screens = carContext.getCarService(androidx.car.app.ScreenManager::class.java)
        screens.popToRoot()
        screens.push(CarRoutePreviewScreen(carContext, bridge, map, place))
    }

    override fun onCarConfigurationChanged(newConfiguration: Configuration) {
        map.onDarkModeChanged()
    }

    /** "geo:52.09,5.12" or "geo:0,0?q=Utrecht Centraal" from the assistant or another app. */
    private fun navigateIntent(intent: Intent): Place? {
        if (intent.action != CarContext.ACTION_NAVIGATE) return null
        val uri = intent.data ?: return null
        val coords = uri.schemeSpecificPart.substringBefore('?').split(',')
        val lat = coords.getOrNull(0)?.toDoubleOrNull()
        val lon = coords.getOrNull(1)?.toDoubleOrNull()
        val query = uri.getQueryParameter("q")
        return when {
            lat != null && lon != null && (lat != 0.0 || lon != 0.0) ->
                Place(name = query ?: "Gekozen locatie", detail = "", point = GeoPoint(lat, lon))
            else -> null
        }
    }
}
