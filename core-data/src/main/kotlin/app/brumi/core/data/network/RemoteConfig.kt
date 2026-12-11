package app.brumi.core.data.network

import android.content.SharedPreferences
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Service addresses from the Brumi server (`/v1/config`), so tiles, routing or search can move without an app
 * update. Fetched in the background and applied at the next app start; only https addresses are taken over,
 * and without a server or an answer the built-in addresses stay.
 */
class RemoteConfig(
    private val prefs: SharedPreferences,
    private val http: JsonHttp,
) {
    /** [base] with the addresses the server gave last time. */
    fun apply(base: ServiceEndpoints): ServiceEndpoints =
        base.copy(
            tilesUrl = prefs.getString(TILES, null) ?: base.tilesUrl,
            glyphsUrl = prefs.getString(GLYPHS, null) ?: base.glyphsUrl,
            valhallaUrl = prefs.getString(ROUTING, null) ?: base.valhallaUrl,
            photonUrl = prefs.getString(SEARCH, null) ?: base.photonUrl,
            curvyUrl = prefs.getString(CURVY, null) ?: base.curvyUrl,
        )

    suspend fun refresh(brumiUrl: String) {
        if (brumiUrl.isBlank()) return
        val o = http.get("${brumiUrl.trimEnd('/')}/v1/config") as? JsonObject ?: return
        val edit = prefs.edit()
        val fields =
            mapOf(
                "tilesUrl" to TILES,
                "glyphsUrl" to GLYPHS,
                "routingUrl" to ROUTING,
                "searchUrl" to SEARCH,
                "curvyRoutingUrl" to CURVY,
            )
        fields.forEach { (field, key) ->
            val value = o[field]?.jsonPrimitive?.contentOrNull
            if (value != null && isSafe(value)) edit.putString(key, value.trimEnd('/')) else edit.remove(key)
        }
        edit.apply()
    }

    companion object {
        const val PREFS = "brumi_remote_config"
        private const val TILES = "tiles"
        private const val GLYPHS = "glyphs"
        private const val ROUTING = "routing"
        private const val SEARCH = "search"
        private const val CURVY = "curvy"

        /** Only https, so a wrong config can never send traffic in plain text. */
        fun isSafe(url: String): Boolean = url.startsWith("https://") && url.length < 300
    }
}
