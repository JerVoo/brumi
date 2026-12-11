package app.brumi.core.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
    /** The Brumi server (reports, traffic); empty when there is none, which turns those features off. */
    val brumiUrl: String = "",
    /** GraphHopper for curvy routes; empty when the server has none, and curvy routes are then scenic ones. */
    val curvyUrl: String = "",
)

/** Thrown when a server cannot be reached or answers with an error. The message is shown to the user. */
class ServiceException(message: String, cause: Throwable? = null, val status: Int? = null) : IOException(message, cause)

/**
 * Small JSON-over-HTTP helper. Sends no personal data: a generic user agent and only the
 * coordinates or text needed for the request.
 */
class JsonHttp(
    private val client: OkHttpClient = defaultClient(),
) {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): JsonElement =
        call(
            Request
                .Builder()
                .url(url)
                .get()
                .build(),
            headers,
        )

    suspend fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): JsonElement =
        call(
            Request
                .Builder()
                .url(url)
                .post(body.toRequestBody(JSON))
                .build(),
            headers,
        )

    suspend fun delete(url: String, headers: Map<String, String> = emptyMap()): JsonElement =
        call(
            Request
                .Builder()
                .url(url)
                .delete()
                .build(),
            headers,
        )

    private suspend fun call(request: Request, headers: Map<String, String> = emptyMap()): JsonElement =
        withContext(Dispatchers.IO) {
            val response =
                try {
                    val builder = request.newBuilder().header("User-Agent", USER_AGENT)
                    headers.forEach { (k, v) -> builder.header(k, v) }
                    client.newCall(builder.build()).execute()
                } catch (e: IOException) {
                    throw ServiceException("Geen verbinding met de server", e)
                }
            response.use {
                val text = it.body.string()
                if (!it.isSuccessful) {
                    // The Brumi server explains a refusal in Dutch: {"error": "..."}.
                    val reason =
                        runCatching {
                            Json
                                .parseToJsonElement(
                                    text,
                                ).jsonObject["error"]
                                ?.jsonPrimitive
                                ?.content
                        }.getOrNull()
                    throw ServiceException(reason ?: "Server antwoordt met fout ${it.code}", status = it.code)
                }
                if (text.isBlank()) return@use JsonNull
                try {
                    Json.parseToJsonElement(text)
                } catch (e: IllegalArgumentException) {
                    throw ServiceException("Onverwacht antwoord van de server", e)
                }
            }
        }

    companion object {
        const val USER_AGENT = "Brumi/0.1 (Android navigation app)"
        private val JSON = "application/json".toMediaType()

        fun defaultClient(): OkHttpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
    }
}
