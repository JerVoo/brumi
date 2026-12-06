package com.ritmo.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.ritmo.core.data.history.RecentDestinationDao
import com.ritmo.core.data.history.RitmoDatabase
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
    fun recentDestinationDao(db: RitmoDatabase): RecentDestinationDao = db.recentDestinations()
}
