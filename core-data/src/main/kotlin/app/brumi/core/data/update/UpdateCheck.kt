package app.brumi.core.data.update

import app.brumi.core.data.network.JsonHttp
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A newer release than the installed app: its version and where to download it. */
data class AvailableUpdate(val version: String, val downloadUrl: String)

interface UpdateCheck {
    /** The newer release, or null when the app is up to date or the check could not be done. */
    suspend fun newerThan(installed: String): AvailableUpdate?
}

/**
 * Asks GitHub for the latest release of [repo] ("owner/name"). Sends nothing but the request itself: no
 * identifiers, no installed version. Prefers the APK of the release, otherwise its release page.
 */
class GitHubUpdateCheck(
    private val repo: String,
    private val http: JsonHttp,
    private val apiUrl: String = "https://api.github.com",
) : UpdateCheck {
    override suspend fun newerThan(installed: String): AvailableUpdate? {
        val release =
            runCatching {
                http
                    .get(
                        "${apiUrl.trimEnd('/')}/repos/$repo/releases/latest",
                        mapOf("Accept" to "application/vnd.github+json"),
                    ).jsonObject
            }.getOrNull() ?: return null
        val tag = release.text("tag_name") ?: return null
        if (!isNewer(tag, installed)) return null
        val apk =
            release["assets"]
                ?.jsonArray
                ?.map { it.jsonObject }
                ?.firstOrNull { it.text("name")?.endsWith(".apk", ignoreCase = true) == true }
                ?.text("browser_download_url")
        val url = apk ?: release.text("html_url") ?: return null
        return AvailableUpdate(tag.removePrefix("v"), url)
    }

    private fun JsonObject.text(name: String) = this[name]?.jsonPrimitive?.contentOrNull

    companion object {
        /**
         * True when [candidate] ("v0.1.5") is a higher version than [installed] ("0.1.4"). Only the numbers
         * count; a version that cannot be read is never newer, so a strange tag never locks the app.
         */
        fun isNewer(candidate: String, installed: String): Boolean {
            val a = numbers(candidate) ?: return false
            val b = numbers(installed) ?: return false
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }

        private fun numbers(version: String): List<Int>? {
            val core =
                version
                    .trim()
                    .removePrefix("v")
                    .substringBefore('-')
                    .substringBefore('+')
            val parts = core.split('.')
            return parts.map { it.toIntOrNull() ?: return null }.takeIf { it.isNotEmpty() }
        }
    }
}
