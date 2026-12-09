package com.ritmo.di

import android.content.Context
import com.ritmo.BuildConfig
import com.ritmo.core.data.network.JsonHttp
import com.ritmo.core.data.network.RemoteConfig
import com.ritmo.core.data.network.ServiceEndpoints
import com.ritmo.core.theme.ThemeRegistry
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ThemeModule {
    /** The internal test theme is only available in debug builds. */
    @Provides
    @Singleton
    fun themeRegistry(
        @ApplicationContext context: Context,
    ): ThemeRegistry =
        ThemeRegistry.fromAssets(context, includeInternal = BuildConfig.DEBUG)

    @Provides
    @Singleton
    fun remoteConfig(
        @ApplicationContext context: Context,
        http: JsonHttp,
    ): RemoteConfig = RemoteConfig(context.getSharedPreferences(RemoteConfig.PREFS, Context.MODE_PRIVATE), http)

    /** Built-in addresses, with what the Ritmo server said last time on top. */
    @Provides
    @Singleton
    fun endpoints(remote: RemoteConfig): ServiceEndpoints =
        remote.apply(
            ServiceEndpoints(
                tilesUrl = BuildConfig.TILES_URL,
                glyphsUrl = BuildConfig.GLYPHS_URL,
                photonUrl = BuildConfig.PHOTON_URL,
                valhallaUrl = BuildConfig.VALHALLA_URL,
                ritmoUrl = BuildConfig.RITMO_URL,
            ),
        )
}
