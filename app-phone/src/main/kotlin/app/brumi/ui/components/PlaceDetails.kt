package app.brumi.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.brumi.core.model.ChargingTariff
import app.brumi.core.model.Format
import app.brumi.core.model.GeoPoint
import app.brumi.core.model.MapPlace
import app.brumi.core.model.Place
import app.brumi.core.model.PlaceKind
import app.brumi.core.theme.BrumiTheme
import app.brumi.core.theme.components.themedSurface
import app.brumi.core.theme.slots.ActionButtonParams
import app.brumi.core.theme.slots.ButtonEmphasis
import java.util.Locale
import kotlin.math.roundToInt

/**
 * A page with everything known about a charging location or fuel station tapped on the map, and a button to drive
 * there ([primaryLabel]). Fuel: name, brand, address and fuels. Charging: location, operator, address, free points,
 * power, plugs and every fee.
 */
@Composable
fun PlaceDetailsPage(
    place: MapPlace,
    from: GeoPoint?,
    primaryLabel: String,
    onPrimary: (Place) -> Unit,
    onClose: () -> Unit,
) {
    val t = BrumiTheme.current
    val charging = place.kind == PlaceKind.CHARGING
    BackHandler(onBack = onClose)
    ThemedBackground(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(12.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .themedSurface()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                t.slots.actionButton(ActionButtonParams(null, "back", onClose, contentDescription = "Terug"), Modifier)
                SectionTitle(if (charging) "Laadlocatie" else "Tankstation", Modifier.weight(1f))
            }
            ListRow(
                title = displayName(place),
                subtitle = place.address,
                trailing = from?.let { Format.distance(it.distanceTo(place.point).roundToInt()) },
                iconKey = place.kind.icon,
            )
            t.slots.actionButton(
                ActionButtonParams(primaryLabel, "route", { onPrimary(asPlace(place)) }, ButtonEmphasis.Primary),
                Modifier.fillMaxWidth(),
            )
            sections(place).forEach { (heading, lines) ->
                Text(t.typography.transform(heading), style = t.typography.title, color = t.colors.onPanel)
                lines.forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            label,
                            style = t.typography.body,
                            color = t.colors.onPanelMuted,
                            modifier = Modifier.weight(0.45f),
                        )
                        Text(
                            value,
                            style = t.typography.body,
                            color = t.colors.onPanel,
                            modifier = Modifier.weight(0.55f),
                        )
                    }
                }
            }
        }
    }
}

private fun displayName(place: MapPlace): String =
    place.title ?: place.name ?: if (place.kind == PlaceKind.CHARGING) "Laadlocatie" else "Tankstation"

/** Headed groups of label and value lines for the page. */
internal fun sections(place: MapPlace): List<Pair<String, List<Pair<String, String>>>> {
    if (place.kind == PlaceKind.FUEL) {
        val about =
            listOfNotNull(
                place.title?.let { "Naam" to it },
                place.name?.let { "Merk" to it },
                place.address?.let { "Adres" to it },
                ("Brandstoffen" to place.fuels.sortedBy { it.ordinal }.joinToString(", ") { it.label })
                    .takeIf { place.fuels.isNotEmpty() },
            )
        return listOf("Gegevens" to about.ifEmpty { listOf("Gegevens" to "Onbekend") })
    }
    val about =
        listOfNotNull(
            place.title?.let { "Locatie" to it },
            place.name?.let { "Merk" to it },
            place.address?.let { "Adres" to it },
        )
    val total = place.total
    val free =
        when {
            total == null -> null
            place.available != null -> "${place.available} van $total vrij"
            else -> "$total ${if (total == 1) "laadplek" else "laadplekken"}, bezetting onbekend"
        }
    val charging =
        listOfNotNull(
            free?.let { "Laadplekken" to it },
            place.maxKw?.let { "Laadcapaciteit" to "tot $it kW" },
        ) +
            place.connectors.entries
                .sortedByDescending { it.value ?: 0 }
                .map { (c, kw) -> "Stekker" to (if (kw != null) "${c.label} · $kw kW" else c.label) }
    val prices = prices(place.tariff ?: place.pricePerKwh?.let { ChargingTariff(perKwh = it) })
    return listOfNotNull(
        ("Gegevens" to about).takeIf { about.isNotEmpty() },
        ("Laden" to charging).takeIf { charging.isNotEmpty() },
        "Prijzen" to prices,
    )
}

private fun prices(t: ChargingTariff?): List<Pair<String, String>> {
    if (t == null) return listOf("Tarief" to "Niet bekend")
    val lines =
        listOfNotNull(
            t.perKwh?.let { "Per kWh" to euro(it) },
            t.perSession?.let { "Starttarief" to "${euro(it)} per sessie" },
            t.perHour?.let { "Laadtijd" to "${euro(it)} per uur" },
            t.idlePerHour?.let { idle ->
                "Blokkeertarief" to
                    "${euro(idle)} per uur" + (t.idleAfterMinutes?.let { " na ${minutes(it)}" } ?: "")
            },
        )
    return lines.ifEmpty { listOf("Tarief" to "Niet bekend") }
}

private fun minutes(m: Int): String = if (m % 60 == 0) "${m / 60} uur" else "$m min"

private fun euro(v: Double): String = "€ " + String.format(Locale.forLanguageTag("nl-NL"), "%.2f", v)

/** The place to plan a route to. */
fun asPlace(place: MapPlace): Place =
    Place(
        name = displayName(place),
        detail = place.address ?: place.summary.orEmpty(),
        point = place.point,
    )
