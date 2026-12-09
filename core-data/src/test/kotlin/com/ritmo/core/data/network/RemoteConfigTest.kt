package com.ritmo.core.data.network

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RemoteConfigTest {
    private val server = MockWebServer()
    private val prefs =
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(
            "t",
            Context.MODE_PRIVATE,
        )
    private val config = RemoteConfig(prefs, JsonHttp())
    private val base =
        ServiceEndpoints(
            "https://tiles.a",
            "https://fonts.a/{fontstack}/{range}.pbf",
            "https://search.a",
            "https://route.a",
        )

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `takes over https addresses at the next start`() =
        runTest {
            server.enqueue(
                MockResponse().setBody(
                    """{"tilesUrl":"https://tiles.b/","glyphsUrl":"https://fonts.b/{fontstack}/{range}.pbf",
                       "routingUrl":"http://route.b","searchUrl":"https://search.b"}""",
                ),
            )
            config.refresh(server.url("/").toString())
            val e = config.apply(base)
            assertEquals("https://tiles.b", e.tilesUrl)
            assertEquals("https://fonts.b/{fontstack}/{range}.pbf", e.glyphsUrl)
            // Plain http is never taken over.
            assertEquals("https://route.a", e.valhallaUrl)
            assertEquals("https://search.b", e.photonUrl)
        }

    @Test
    fun `without a server nothing changes`() =
        runTest {
            config.refresh("")
            assertEquals(base, config.apply(base))
        }
}
