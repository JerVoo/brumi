package com.ritmo.core.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Server addresses, set per build (see app-phone/build.gradle.kts). */
data class ServiceEndpoints(
    val tilesUrl: String,
    val glyphsUrl: String,
    val photonUrl: String,
    val valhallaUrl: String,
)

/** Thrown when a server cannot be reached or answers with an error. The message is shown to the user. */
class ServiceException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Small JSON-over-HTTP helper. Sends no personal data: a generic user agent and only the
 * coordinates or text needed for the request.
 */
class JsonHttp(
    private val client: OkHttpClient = defaultClient(),
) {
    suspend fun get(url: String): JsonElement =
        call(
            Request
                .Builder()
                .url(url)
                .get()
                .build(),
        )

    suspend fun post(url: String, body: String): JsonElement =
        call(
            Request
                .Builder()
                .url(url)
                .post(body.toRequestBody(JSON))
                .build(),
        )

    private suspend fun call(request: Request): JsonElement =
        withContext(Dispatchers.IO) {
            val response =
                try {
                    client.newCall(request.newBuilder().header("User-Agent", USER_AGENT).build()).execute()
                } catch (e: IOException) {
                    throw ServiceException("Geen verbinding met de server", e)
                }
            response.use {
                val text = it.body.string()
                if (!it.isSuccessful) throw ServiceException("Server antwoordt met fout ${it.code}")
                try {
                    Json.parseToJsonElement(text)
                } catch (e: IllegalArgumentException) {
                    throw ServiceException("Onverwacht antwoord van de server", e)
                }
            }
        }

    companion object {
        const val USER_AGENT = "Ritmo/0.1 (Android navigation app)"
        private val JSON = "application/json".toMediaType()

        fun defaultClient(): OkHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
    }
}
