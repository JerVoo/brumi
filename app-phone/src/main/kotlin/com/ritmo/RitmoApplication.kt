package com.ritmo

import android.app.Application
import com.ritmo.core.data.network.RemoteConfig
import com.ritmo.core.data.network.ServiceException
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class RitmoApplication : Application() {
    @Inject lateinit var remoteConfig: RemoteConfig

    override fun onCreate() {
        super.onCreate()
        // New service addresses take effect at the next start, never halfway through a trip.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                remoteConfig.refresh(BuildConfig.RITMO_URL)
            } catch (_: ServiceException) {
                // Keep what we had.
            }
        }
    }
}
