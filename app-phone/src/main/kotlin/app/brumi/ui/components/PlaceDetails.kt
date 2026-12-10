package app.brumi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
 * Everything known about a charging location or fuel station tapped on the map: operator or brand, address,
 * free points, every plug with its power, and the price; with a button to drive there ([primaryLabel]).
 */
@Composable
fun PlaceDetailsSheet(
    place: MapPlace,
    from: GeoPoint?,
    primaryLabel: String,
    onPrimary: (Place) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = BrumiTheme.current
    val charging = place.kind == PlaceKind.CHARGING
    Column(modifier.fillMaxWidth().themedSurface().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(if (charging) "Laadpunt" else "Tankstation")
        ListRow(
            title = place.title ?: place.name ?: if (charging) "Laadpunt" else "Tankstation",
            subtitle =
                listOfNotNull(
                    place.name.takeIf { place.title != null },
                    place.address,
                ).joinToString(" · ").ifEmpty { null },
            trailing = from?.let { Format.distance(it.distanceTo(place.point).roundToInt()) },
            iconKey = place.kind.icon,
        )
        details(place).forEach { (label, value) ->
            Row(Modifier.fillMaxWidth()) {
                Text(label, style = t.typography.body, color = t.colors.onPanelMuted, modifier = Modifier.weight(0.4f))
                Text(value, style = t.typography.body, color = t.colors.onPanel, modifier = Modifier.weight(0.6f))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            t.slots.actionButton(ActionButtonParams("Sluiten", "close", onClose), Modifier.weight(1f))
            t.slots.actionButton(
                ActionButtonParams(primaryLabel, "route", { onPrimary(asPlace(place)) }, ButtonEmphasis.Primary),
                Modifier.weight(1f),
            )
        }
    }
}

/** Label and value lines for the sheet. */
internal fun details(place: MapPlace): List<Pair<String, String>> {
    if (place.kind != PlaceKind.CHARGING) return emptyList()
    val total = place.total
    val free =
        when {
            total == null -> null
            place.available != null -> "${place.available} van $total vrij"
            else -> "$total ${if (total == 1) "laadpunt" else "laadpunten"}, status onbekend"
        }
    val plugs =
        place.connectors.entries
            .sortedByDescending { it.value ?: 0 }
            .joinToString(" · ") { (c, kw) -> if (kw != null) "${c.label} $kw kW" else c.label }
            .ifEmpty { null }
    return listOfNotNull(
        free?.let { "Beschikbaar" to it },
        place.maxKw?.let { "Laadsnelheid" to "tot $it kW" },
        plugs?.let { "Stekkers" to it },
        place.pricePerKwh?.let {
            "Tarief" to
                "€ " + String.format(Locale.forLanguageTag("nl-NL"), "%.2f", it) + " per kWh"
        },
    )
}

/** The place to plan a route to. */
fun asPlace(place: MapPlace): Place =
    Place(
        name = place.title ?: place.name ?: if (place.kind == PlaceKind.CHARGING) "Laadpunt" else "Tankstation",
        detail = place.address ?: place.summary.orEmpty(),
        point = place.point,
    )
