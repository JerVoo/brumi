package com.ritmo.server.admin

import com.ritmo.server.ServerConfig
import com.ritmo.server.reports.ReportService
import com.ritmo.server.traffic.TrafficService
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64

/**
 * A plain admin page: active reports with "verloop nu" and "verwijder", plus the state of the traffic import.
 * Protected with HTTP basic auth (user "admin", password from ADMIN_PASSWORD); off when no password is set.
 */
fun Route.adminRoutes(config: ServerConfig, reports: ReportService, traffic: TrafficService) {
    val password = config.adminPassword ?: return
    suspend fun RoutingCall.authorized(): Boolean {
        val header = request.headers["Authorization"]?.removePrefix("Basic ")
        val given = header?.let { runCatching { String(Base64.getDecoder().decode(it)) }.getOrNull() }
        val ok = given != null && MessageDigest.isEqual(given.toByteArray(), "admin:$password".toByteArray())
        if (!ok) {
            response.header("WWW-Authenticate", "Basic realm=\"Ritmo admin\"")
            respond(HttpStatusCode.Unauthorized)
        }
        return ok
    }

    route("/admin") {
        get {
            if (!call.authorized()) return@get
            call.respondText(page(reports, traffic), ContentType.Text.Html)
        }
        post("/reports/{id}/expire") {
            if (!call.authorized()) return@post
            reports.expireNow(call.parameters["id"]!!)
            call.respondRedirect("/admin")
        }
        post("/reports/{id}/delete") {
            if (!call.authorized()) return@post
            reports.delete(call.parameters["id"]!!)
            call.respondRedirect("/admin")
        }
    }
}

private val TIME = DateTimeFormatter.ofPattern("d MMM HH:mm").withZone(ZoneId.of("Europe/Amsterdam"))

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun page(reports: ReportService, traffic: TrafficService): String {
    val now = System.currentTimeMillis()
    val t = traffic.snapshot
    val rows =
        reports.all().joinToString("") { r ->
            val active = r.expiresAt > now
            """
            <tr class="${if (active) "" else "old"}">
              <td>${TIME.format(Instant.ofEpochMilli(r.createdAt))}</td>
              <td>${esc(r.kind.key)}${r.subtype?.let { " · " + esc(it) } ?: ""}</td>
              <td><a href="https://www.openstreetmap.org/?mlat=${r.position.lat}&mlon=${r.position.lon}#map=17/${r.position.lat}/${r.position.lon}">
                ${"%.5f".format(r.position.lat)}, ${"%.5f".format(r.position.lon)}</a></td>
              <td>+${r.confirmations} / −${r.denials}</td>
              <td>${TIME.format(Instant.ofEpochMilli(r.expiresAt))}</td>
              <td>
                <form method="post" action="/admin/reports/${esc(r.id)}/expire"><button>Verloop nu</button></form>
                <form method="post" action="/admin/reports/${esc(r.id)}/delete"><button>Verwijder</button></form>
              </td>
            </tr>
            """.trimIndent()
        }
    val updated = if (t.updatedAt == 0L) "nog niet" else TIME.format(Instant.ofEpochMilli(t.updatedAt))
    return """
        <!DOCTYPE html>
        <html lang="nl"><head><meta charset="utf-8"><title>Ritmo beheer</title>
        <style>
          body { font: 14px system-ui, sans-serif; margin: 24px; }
          table { border-collapse: collapse; width: 100%; }
          td, th { border-bottom: 1px solid #ddd; padding: 6px; text-align: left; }
          tr.old { opacity: .45; }
          form { display: inline; }
        </style></head><body>
        <h1>Ritmo beheer</h1>
        <p>Verkeer (NDW): bijgewerkt $updated · ${t.situations.size} situaties · ${t.displays.size} matrixborden ·
          ${t.speeds.size} meetpunten met snelheid · ${t.signs.size} borden met positie</p>
        <h2>Meldingen</h2>
        <table><tr><th>Gemeld</th><th>Type</th><th>Plek</th><th>Stemmen</th><th>Verloopt</th><th></th></tr>$rows</table>
        </body></html>
        """.trimIndent()
}
