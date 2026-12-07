package com.ritmo.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.ritmo.core.data.history.RecentDestinationDao
import com.ritmo.core.data.history.RitmoDatabase
import com.ritmo.core.data.network.JsonHttp
import com.ritmo.core.data.network.ServiceEndpoints
import com.ritmo.core.data.routing.LaneSource
import com.ritmo.core.data.routing.Router
import com.ritmo.core.data.routing.SpeedLimits
import com.ritmo.core.data.routing.ValhallaLanes
import com.ritmo.core.data.routing.ValhallaRouter
import com.ritmo.core.data.routing.ValhallaSpeedLimits
import com.ritmo.core.data.search.LinkResolver
import com.ritmo.core.data.search.PhotonPlaceSearch
import com.ritmo.core.data.search.PlaceSearch
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun settingsStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("settings") })

    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): RitmoDatabase =
        Room.databaseBuilder(context, RitmoDatabase::class.java, "ritmo.db").build()

    @Provides
    @Singleton
    fun jsonHttp(): JsonHttp = JsonHttp()

    @Provides
    @Singleton
    fun placeSearch(
        endpoints: ServiceEndpoints,
        http: JsonHttp,
    ): PlaceSearch = PhotonPlaceSearch(endpoints.photonUrl, http)

    @Provides
    @Singleton
    fun router(endpoints: ServiceEndpoints, http: JsonHttp): Router = ValhallaRouter(endpoints.valhallaUrl, http)

    @Provides
    @Singleton
    fun speedLimits(
        endpoints: ServiceEndpoints,
        http: JsonHttp,
    ): SpeedLimits = ValhallaSpeedLimits(endpoints.valhallaUrl, http)

    @Provides
    @Singleton
    fun lanes(
        endpoints: ServiceEndpoints,
        http: JsonHttp,
    ): LaneSource = ValhallaLanes(endpoints.valhallaUrl, http)

    @Provides
    @Singleton
    fun linkResolver(search: PlaceSearch): LinkResolver = LinkResolver(search)

    @Provides
    fun recentDestinationDao(db: RitmoDatabase): RecentDestinationDao = db.recentDestinations()
}
