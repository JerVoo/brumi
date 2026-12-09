package app.brumi.core.model

import java.net.URLDecoder

/** What another app sent us: a point (maybe with a label) or only text to search for. */
sealed interface LinkTarget {
    data class Point(val point: GeoPoint, val label: String? = null) : LinkTarget

    data class Query(val text: String) : LinkTarget
}

/**
 * Reads `geo:` URIs, Google Maps links and shared text into a [LinkTarget], so other apps (and the
 * Google Assistant) can send an address or coordinates to Brumi. Short links (maps.app.goo.gl) must be
 * resolved to their full form first.
 */
object PlaceLink {
    private val COORDS = Regex("""(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)""")
    private val AT = Regex("""@(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)""")
    private val DATA = Regex("""!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)""")
    private val URL = Regex("""(https?://\S+|geo:\S+|google\.navigation:\S+)""")

    /** True for links that redirect to a full Google Maps link. */
    fun isShortLink(text: String): Boolean =
        Regex("""https?://(maps\.app\.goo\.gl|goo\.gl/maps)/\S+""").containsMatchIn(text)

    fun parse(text: String?): LinkTarget? {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val link = URL.find(trimmed)?.value
        if (link == null) return LinkTarget.Query(trimmed.lines().first().take(200))
        return when {
            link.startsWith("geo:") -> geo(link)
            link.startsWith("google.navigation:") -> navigation(link)
            else -> web(link)
        }
    }

    /** `geo:52.1,5.1`, `geo:0,0?q=52.1,5.1(Label)` or `geo:0,0?q=Domplein+9+Utrecht`. */
    private fun geo(uri: String): LinkTarget? {
        val body = uri.removePrefix("geo:")
        val path = body.substringBefore('?')
        val q = param(body, "q")
        if (q != null) return fromQuery(q)
        val m = COORDS.find(path) ?: return null
        val p = point(m) ?: return null
        return if (p.lat == 0.0 && p.lon == 0.0) null else LinkTarget.Point(p)
    }

    /** `google.navigation:q=52.1,5.1` or `google.navigation:q=Domplein+9`. */
    private fun navigation(
        uri: String,
    ): LinkTarget? = param(uri.removePrefix("google.navigation:"), "q")?.let(::fromQuery)

    private fun web(url: String): LinkTarget? {
        DATA.find(url)?.let { m -> point(m)?.let { return LinkTarget.Point(it, placeName(url)) } }
        for (key in listOf("daddr", "destination", "q", "query", "ll")) {
            param(url, key)?.let { return fromQuery(it) }
        }
        AT.find(url)?.let { m -> point(m)?.let { return LinkTarget.Point(it, placeName(url)) } }
        return placeName(url)?.let { LinkTarget.Query(it) }
    }

    /** The name in `/maps/place/Domplein+9,+Utrecht/@…`. */
    private fun placeName(url: String): String? =
        Regex("""/place/([^/@?]+)""")
            .find(url)
            ?.groupValues
            ?.get(1)
            ?.let(::decode)
            ?.takeIf { it.isNotBlank() }

    private fun fromQuery(q: String): LinkTarget {
        val m = COORDS.matchEntire(q.substringBefore('(').trim())
        val p = m?.let(::point)
        val label = Regex("""\((.+)\)""").find(q)?.groupValues?.get(1)
        return if (p != null) LinkTarget.Point(p, label) else LinkTarget.Query(q)
    }

    private fun param(s: String, key: String): String? {
        val query = s.substringAfter('?', s)
        return query
            .split('&')
            .map { it.split('=', limit = 2) }
            .firstOrNull { it.size == 2 && it[0] == key }
            ?.let { decode(it[1]) }
            ?.takeIf { it.isNotBlank() }
    }

    private fun decode(s: String) = URLDecoder.decode(s, "UTF-8").trim()

    private fun point(m: MatchResult): GeoPoint? {
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lon = m.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return GeoPoint(lat, lon)
    }
}
