package com.ritmo.ui.arrival

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ritmo.core.data.network.ServiceException
import com.ritmo.core.data.search.PlaceCategory
import com.ritmo.core.data.search.PlaceSearch
import com.ritmo.core.map.MapAnchor
import com.ritmo.core.map.MapCamera
import com.ritmo.core.map.ThemedMap
import com.ritmo.core.model.Format
import com.ritmo.core.model.Place
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.ThemedIcon
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.core.theme.slots.ButtonEmphasis
import com.ritmo.trip.TripRepository
import com.ritmo.trip.TripSummary
import com.ritmo.ui.components.ListRow
import com.ritmo.ui.components.SectionTitle
import com.ritmo.ui.components.isLandscape
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class ArrivalState(
    val summary: TripSummary? = null,
    val parking: List<Place> = emptyList(),
    /** 0 = not rated yet. Stays on this device; v1 has no server for ratings. */
    val rating: Int = 0,
)

@HiltViewModel
class ArrivalViewModel
    @Inject
    constructor(
        trip: TripRepository,
        private val search: PlaceSearch,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ArrivalState(summary = trip.lastSummary))
        val state: StateFlow<ArrivalState> = _state

        init {
            trip.lastSummary?.destination?.point?.let { at ->
                viewModelScope.launch {
                    val parking =
                        try {
                            search.nearby(PlaceCategory.PARKING, at, limit = 3)
                        } catch (_: ServiceException) {
                            emptyList()
                        }
                    _state.update { it.copy(parking = parking) }
                }
            }
        }

        fun rate(stars: Int) = _state.update { it.copy(rating = stars) }
    }

data class ArrivalActions(
    val onDone: () -> Unit = {},
    val onWhereNext: () -> Unit = {},
    val onParking: (Place) -> Unit = {},
    val onRate: (Int) -> Unit = {},
)

@Composable
fun ArrivalRoute(
    onDone: () -> Unit,
    onWhereNext: () -> Unit,
    onParking: (Place) -> Unit,
    viewModel: ArrivalViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ArrivalScreen(state, ArrivalActions(onDone, onWhereNext, onParking, viewModel::rate))
}

/** "Je bent er": address, times, distance, reports on the way, parking nearby and a rating. */
@Composable
fun ArrivalScreen(state: ArrivalState, actions: ArrivalActions) {
    val t = RitmoTheme.current
    val summary = state.summary
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = isLandscape
        ThemedMap(
            Modifier.fillMaxSize(),
            camera = summary?.let { MapCamera(it.destination.point, zoom = 16.5) },
            anchor = if (landscape) MapAnchor(0.7f, 0.5f) else MapAnchor(0.5f, 0.22f),
            showVehicle = false,
            pin = summary?.destination?.point,
        )
        Column(
            Modifier
                .align(if (landscape) Alignment.CenterStart else Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(12.dp)
                .then(if (landscape) Modifier.width(400.dp) else Modifier.widthIn(max = 640.dp).fillMaxWidth())
                .themedSurface()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle("Je bent er")
            if (summary == null) {
                Text("Je bent aangekomen.", style = t.typography.body, color = t.colors.onPanel)
            } else {
                Text(summary.destination.name, style = t.typography.title, color = t.colors.onPanel)
                summary.destination.detail.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = t.typography.caption, color = t.colors.onPanelMuted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Fact("Aankomst", summary.arrivalTime, Modifier.weight(1f))
                    Fact("Afstand", Format.distance(summary.drivenMeters), Modifier.weight(1f))
                    Fact("Rijtijd", Format.minutes(summary.drivingMinutes), Modifier.weight(1f))
                }
                Text(
                    when (summary.reportsMade) {
                        0 -> "Geen meldingen onderweg"
                        1 -> "1 melding onderweg gedaan. Bedankt!"
                        else -> "${summary.reportsMade} meldingen onderweg gedaan. Bedankt!"
                    },
                    style = t.typography.body,
                    color = t.colors.onPanel,
                )
            }
            if (state.parking.isNotEmpty()) {
                Text(
                    t.typography.transform("Parkeren in de buurt"),
                    style = t.typography.title,
                    color = t.colors.onPanel,
                )
                state.parking.forEach { p ->
                    ListRow(
                        title = p.name,
                        subtitle = p.detail.ifBlank { null },
                        trailing =
                            summary?.let {
                                Format.distance(
                                    it.destination.point
                                        .distanceTo(p.point)
                                        .roundToInt(),
                                )
                            },
                        iconKey = "parking",
                        onClick = { actions.onParking(p) },
                    )
                }
            }
            Text(t.typography.transform("Hoe ging de rit?"), style = t.typography.title, color = t.colors.onPanel)
            Stars(state.rating, actions.onRate)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                t.slots.actionButton(ActionButtonParams("Klaar", "check", actions.onDone), Modifier.weight(1f))
                t.slots.actionButton(
                    ActionButtonParams("Waarheen nu?", "search", actions.onWhereNext, ButtonEmphasis.Primary),
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    val t = RitmoTheme.current
    Column(modifier) {
        Text(t.typography.transform(label), style = t.typography.caption, color = t.colors.onPanelMuted)
        Text(value, style = t.typography.title, color = t.colors.onPanel)
    }
}

@Composable
private fun Stars(rating: Int, onRate: (Int) -> Unit) {
    val t = RitmoTheme.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..5).forEach { n ->
            Box(
                Modifier
                    .clickable(role = Role.Button) { onRate(n) }
                    .semantics { contentDescription = "$n van 5 sterren" }
                    .padding(4.dp),
            ) {
                ThemedIcon(
                    if (n <= rating) "star_filled" else "star",
                    if (n <= rating) t.colors.accent else t.colors.onPanel,
                    size = 34.dp,
                )
            }
        }
    }
}
