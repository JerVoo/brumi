package app.brumi.trip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.brumi.R
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What the navigation notification shows. */
data class TripNotice(
    val title: String,
    val text: String,
)

/**
 * Keeps navigation running while the app is in the background or the screen is off: a foreground service of
 * type location. Navigation itself stays in the view model; this only holds the process in the foreground and
 * shows the next instruction in the notification.
 */
@Singleton
class TripForeground
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val location: LocationSource,
    ) {
        private val _notice = MutableStateFlow<TripNotice?>(null)
        val notice: StateFlow<TripNotice?> = _notice
        private var running = false

        /** Set by the service once it is in the foreground. */
        @Volatile internal var serviceStarted = false

        /** Stopped before the service got going: it stops itself right after going to the foreground. */
        @Volatile internal var stopWhenStarted = false

        /** Shows [notice]; the first call starts the service. */
        fun show(notice: TripNotice) {
            _notice.value = notice
            stopWhenStarted = false
            // A location service may only start with location permission; a simulated trip without it stays in the app.
            if (running || !location.hasPermission()) return
            running = true
            ContextCompat.startForegroundService(context, Intent(context, NavigationService::class.java))
        }

        fun stop() {
            _notice.value = null
            if (!running) return
            running = false
            // A service asked to start must reach the foreground before it may go; stopping it earlier (a trip that
            // arrives at once, because the destination is right here) makes Android end the app.
            if (serviceStarted) {
                context.stopService(Intent(context, NavigationService::class.java))
            } else {
                stopWhenStarted = true
            }
        }
    }

@AndroidEntryPoint
class NavigationService : Service() {
    @Inject lateinit var trip: TripForeground

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        createChannel()
        val first = trip.notice.value ?: TripNotice("Brumi", "Navigatie actief")
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(first),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (_: RuntimeException) {
            // Not allowed now (for example permission withdrawn): navigation then only runs while the app is open.
            stopSelf()
            return START_NOT_STICKY
        }
        trip.serviceStarted = true
        if (trip.stopWhenStarted) {
            trip.stopWhenStarted = false
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch {
            trip.notice.filterNotNull().collect { n ->
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(n))
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        trip.serviceStarted = false
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val channel =
            NotificationChannel(CHANNEL, "Navigatie", NotificationManager.IMPORTANCE_LOW).apply {
                description = "De volgende instructie terwijl je navigeert"
                setShowBadge(false)
            }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun notification(n: TripNotice): Notification {
        val open =
            PendingIntent.getActivity(
                this,
                0,
                packageManager.getLaunchIntentForPackage(packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        return NotificationCompat
            .Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_navigation)
            .setContentTitle(n.title)
            .setContentText(n.text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private companion object {
        const val CHANNEL = "navigation"
        const val NOTIFICATION_ID = 1
    }
}
