package com.ritmo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.ritmo.core.data.network.ServiceEndpoints
import com.ritmo.core.map.LocalMapSource
import com.ritmo.core.map.MapSource
import com.ritmo.core.theme.ThemeRegistry
import com.ritmo.ui.RitmoAppRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var themes: ThemeRegistry

    @Inject lateinit var endpoints: ServiceEndpoints

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val mapSource = MapSource(endpoints.tilesUrl, endpoints.glyphsUrl)
        setContent {
            CompositionLocalProvider(LocalMapSource provides mapSource) { RitmoAppRoot(themes) }
        }
    }
}
