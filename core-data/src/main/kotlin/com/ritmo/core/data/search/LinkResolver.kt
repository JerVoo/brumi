package com.ritmo.core.data.search

import com.ritmo.core.data.network.JsonHttp
import com.ritmo.core.data.network.ServiceException
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.LinkTarget
import com.ritmo.core.model.Place
import com.ritmo.core.model.PlaceLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale

/**
 * Turns an address or link sent by another app into a destination: coordinates are looked up for a
 * readable address, text is searched for. Short Google Maps links are expanded first (one request to
 * Google, which already knows the link; nothing else is sent).
 */
class LinkResolver(
    private val search: PlaceSearch,
    private val client: OkHttpClient =
        JsonHttp
            .defaultClient()
            .newBuilder()
            .followRedirects(false)
            .build(),
) {
    suspend fun resolve(text: String, near: GeoPoint?): Place? {
        val expanded = if (PlaceLink.isShortLink(text)) expand(text) ?: text else text
        return when (val target = PlaceLink.parse(expanded)) {
            null -> null
            is LinkTarget.Point -> pointPlace(target)
            is LinkTarget.Query -> search.search(target.text, near).firstOrNull()
        }
    }

    private suspend fun pointPlace(target: LinkTarget.Point): Place {
        val address =
            try {
                search.reverse(target.point)
            } catch (_: ServiceException) {
                null
            }
        val name = target.label ?: address?.name ?: coordinates(target.point)
        return Place(
            name,
            address?.let { listOf(it.name, it.detail).filter { s -> s.isNotBlank() && s != name }.joinToString(", ") }
                ?: "",
            target.point,
        )
    }

    private suspend fun expand(text: String): String? =
        withContext(Dispatchers.IO) {
            val url = Regex("""https?://\S+""").find(text)?.value ?: return@withContext null
            var current = url
            repeat(MAX_REDIRECTS) {
                val request =
                    Request
                        .Builder()
                        .url(current)
                        .header("User-Agent", JsonHttp.USER_AGENT)
                        .head()
                        .build()
                val location =
                    try {
                        client.newCall(request).execute().use { it.header("Location") }
                    } catch (_: IOException) {
                        return@withContext null
                    } ?: return@withContext current
                current = location
            }
            current
        }

    companion object {
        private const val MAX_REDIRECTS = 4

        fun coordinates(p: GeoPoint): String = String.format(Locale.ROOT, "%.5f, %.5f", p.lat, p.lon)
    }
}
