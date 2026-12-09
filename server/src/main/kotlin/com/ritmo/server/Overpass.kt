package com.ritmo.server

import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** OpenStreetMap data through the Overpass API, with the back-off Overpass asks of its clients. */
class Overpass(
    private val url: String = "https://overpass-api.de/api/interpreter",
) {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build()

    fun query(q: String): String {
        val request =
            HttpRequest
                .newBuilder(URI(url))
                .header("User-Agent", "Ritmo/0.1 (navigation server)")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofMinutes(10))
                .POST(HttpRequest.BodyPublishers.ofString("data=" + URLEncoder.encode(q, Charsets.UTF_8)))
                .build()
        var wait = 15_000L
        repeat(RETRIES) { attempt ->
            val response = http.send(request, HttpResponse.BodyHandlers.ofString())
            when {
                response.statusCode() == 200 -> return response.body()
                response.statusCode() in BUSY && attempt < RETRIES - 1 -> {
                    Thread.sleep(wait)
                    wait *= 2
                }
                else -> throw IllegalStateException("Overpass: ${response.statusCode()}")
            }
        }
        throw IllegalStateException("Overpass: no answer")
    }

    companion object {
        private const val RETRIES = 4
        private val BUSY = setOf(429, 502, 503, 504)

        /** Nederland, België en Luxemburg as Overpass area `.a`. */
        const val BENELUX =
            """(area["ISO3166-1"="NL"][admin_level=2];area["ISO3166-1"="BE"][admin_level=2];area["ISO3166-1"="LU"][admin_level=2];)->.a;"""

        /** The whole v1 region, Germany included, as area `.a`. */
        const val REGION =
            """(area["ISO3166-1"="NL"][admin_level=2];area["ISO3166-1"="BE"][admin_level=2];""" +
                """area["ISO3166-1"="LU"][admin_level=2];area["ISO3166-1"="DE"][admin_level=2];)->.a;"""
    }
}
