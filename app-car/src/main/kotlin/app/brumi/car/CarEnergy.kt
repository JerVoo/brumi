package app.brumi.car

import android.content.pm.PackageManager
import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.EnergyLevel
import androidx.car.app.hardware.info.EnergyProfile
import androidx.car.app.versioning.CarAppApiLevels
import androidx.core.content.ContextCompat
import app.brumi.core.model.Connector
import app.brumi.core.model.VehicleEnergy

/**
 * Reads battery or tank level, range and plug types from the car (Android Auto, car API level 3 and up) and
 * hands them to [report]. Asks the driver once for the permission; without it, or in a car that does not
 * share these values, nothing is reported and Brumi plans no stops.
 */
class CarEnergyReader(
    private val carContext: CarContext,
    private val report: (VehicleEnergy?) -> Unit,
) {
    private var profile: EnergyProfile? = null
    private var level: EnergyLevel? = null
    private var listening = false
    private val executor = ContextCompat.getMainExecutor(carContext)
    private val onLevel = OnCarDataAvailableListener<EnergyLevel> { l -> level = l.also { publish() } }

    fun start() {
        if (carContext.carAppApiLevel < CarAppApiLevels.LEVEL_3) return
        if (ContextCompat.checkSelfPermission(carContext, PERMISSION) == PackageManager.PERMISSION_GRANTED) {
            listen()
        } else {
            runCatching {
                carContext.requestPermissions(listOf(PERMISSION)) { granted, _ -> if (PERMISSION in granted) listen() }
            }
        }
    }

    fun stop() {
        if (listening) runCatching { info()?.removeEnergyLevelListener(onLevel) }
        listening = false
        report(null)
    }

    private fun info() = runCatching { carContext.getCarService(CarHardwareManager::class.java).carInfo }.getOrNull()

    private fun listen() {
        val info = info() ?: return
        runCatching {
            info.fetchEnergyProfile(executor) { p ->
                profile = p
                publish()
            }
            info.addEnergyLevelListener(executor, onLevel)
            listening = true
        }
    }

    private fun publish() {
        val l = level ?: return
        report(energy(profile, l))
    }

    companion object {
        const val PERMISSION = "com.google.android.gms.permission.CAR_FUEL"

        private fun <T> CarValue<T>.ok(): T? = if (status == CarValue.STATUS_SUCCESS) value else null

        /** The car's values as Brumi uses them; a car with only an electric "fuel" type is electric. */
        fun energy(profile: EnergyProfile?, level: EnergyLevel): VehicleEnergy? {
            val fuels = profile?.fuelTypes?.ok().orEmpty()
            val battery = level.batteryPercent.ok()
            val tank = level.fuelPercent.ok()
            val electric =
                if (fuels.isNotEmpty()) {
                    fuels.all { it == EnergyProfile.FUEL_TYPE_ELECTRIC }
                } else {
                    battery != null && tank == null
                }
            val range = level.rangeRemainingMeters.ok() ?: return null
            return VehicleEnergy(
                electric = electric,
                percent = (if (electric) battery else tank)?.toDouble(),
                rangeMeters = range.toDouble(),
                connectors =
                    profile
                        ?.evConnectorTypes
                        ?.ok()
                        .orEmpty()
                        .mapNotNull(::connector)
                        .toSet(),
            )
        }

        fun connector(type: Int): Connector? =
            when (type) {
                EnergyProfile.EVCONNECTOR_TYPE_J1772 -> Connector.TYPE1
                EnergyProfile.EVCONNECTOR_TYPE_MENNEKES -> Connector.TYPE2
                EnergyProfile.EVCONNECTOR_TYPE_COMBO_1 -> Connector.CCS1
                EnergyProfile.EVCONNECTOR_TYPE_COMBO_2 -> Connector.CCS2
                EnergyProfile.EVCONNECTOR_TYPE_CHADEMO -> Connector.CHADEMO
                EnergyProfile.EVCONNECTOR_TYPE_TESLA_ROADSTER,
                EnergyProfile.EVCONNECTOR_TYPE_TESLA_HPWC,
                EnergyProfile.EVCONNECTOR_TYPE_TESLA_SUPERCHARGER,
                -> Connector.TESLA
                else -> null
            }
    }
}
