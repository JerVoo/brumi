package app.brumi.core.data.update

import app.brumi.core.data.network.JsonHttp
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What changed in one release: its version and the titles of its changes. */
data class ReleaseNotes(val version: String, val changes: List<String>)

/**
 * A newer release than the installed app: its version, the APK to install ([apkUrl], null when the release has
 * none) or else its release page ([pageUrl]), and the notes of every release since the installed one, newest first.
 */
data class AvailableUpdate(
    val version: String,
    val apkUrl: String?,
    val pageUrl: String,
    val notes: List<ReleaseNotes> = emptyList(),
)

interface UpdateCheck {
    /** The newer release, or null when the app is up to date or the check could not be done. */
    suspend fun newerThan(installed: String): AvailableUpdate?
}

/**
 * Asks GitHub for the recent releases of [repo] ("owner/name"). Sends nothing but the request itself: no
 * identifiers, no installed version.
 */
class GitHubUpdateCheck(
    private val repo: String,
    private val http: JsonHttp,
    private val apiUrl: String = "https://api.github.com",
) : UpdateCheck {
    override suspend fun newerThan(installed: String): AvailableUpdate? {
        val releases =
            runCatching {
                http
                    .get(
                        "${apiUrl.trimEnd('/')}/repos/$repo/releases?per_page=$PAGE",
                        mapOf("Accept" to "application/vnd.github+json"),
                    ).jsonArray
                    .map { it.jsonObject }
            }.getOrNull() ?: return null
        val newer =
            releases
                .filter { it.flag("draft") != true && it.flag("prerelease") != true }
                .filter { r -> r.text("tag_name")?.let { isNewer(it, installed) } == true }
                .sortedWith { a, b ->
                    val x = a.text("tag_name").orEmpty()
                    val y = b.text("tag_name").orEmpty()
                    if (isNewer(x, y)) {
                        -1
                    } else if (isNewer(y, x)) {
                        1
                    } else {
                        0
                    }
                }
        val latest = newer.firstOrNull() ?: return null
        val tag = latest.text("tag_name") ?: return null
        val apk =
            latest["assets"]
                ?.jsonArray
                ?.map { it.jsonObject }
                ?.firstOrNull { it.text("name")?.endsWith(".apk", ignoreCase = true) == true }
                ?.text("browser_download_url")
        val page = latest.text("html_url") ?: apk ?: return null
        return AvailableUpdate(
            version = tag.removePrefix("v"),
            apkUrl = apk,
            pageUrl = page,
            notes =
                newer.mapNotNull { r ->
                    val version = r.text("tag_name")?.removePrefix("v") ?: return@mapNotNull null
                    ReleaseNotes(version, changes(r.text("body").orEmpty()))
                },
        )
    }

    private fun JsonObject.flag(name: String) = this[name]?.jsonPrimitive?.booleanOrNull

    private fun JsonObject.text(name: String) = this[name]?.jsonPrimitive?.contentOrNull

    companion object {
        private const val PAGE = 20
        private val AUTHOR = Regex("""\s+by @\S+(\s+in\s+\S+)?\s*$""")
        private val BULLET = Regex("""^\s*[*-]\s+""")

        /**
         * The change lines of a release text: GitHub's generated notes ("* Title by @who in https://…/pull/21")
         * become "Title"; headings, "Full Changelog" and empty lines are left out.
         */
        fun changes(body: String): List<String> =
            body
                .lineSequence()
                .filter { BULLET.containsMatchIn(it) }
                .map { it.replace(BULLET, "").replace(AUTHOR, "").trim() }
                .filter { it.isNotEmpty() }
                .toList()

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
