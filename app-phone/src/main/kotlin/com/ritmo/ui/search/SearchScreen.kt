package com.ritmo.ui.search

import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ritmo.core.data.network.ServiceException
import com.ritmo.core.data.search.PlaceCategory
import com.ritmo.core.data.search.PlaceSearch
import com.ritmo.core.data.settings.SavedPlace
import com.ritmo.core.data.settings.SettingsRepository
import com.ritmo.core.model.Format
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Place
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.ThemedIcon
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.trip.LocationSource
import com.ritmo.trip.TripRepository
import com.ritmo.ui.SearchDest
import com.ritmo.ui.components.ListRow
import com.ritmo.ui.components.ThemedBackground
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/** What a choice in the search did. */
enum class SearchOutcome { DESTINATION, SAVED, STOP }

/** What the search is for: a destination, places of a category nearby, or setting Thuis or Werk. */
data class SearchMode(
    val category: PlaceCategory? = null,
    val saveAs: SavedPlace? = null,
    /** Choosing a stop on the way during a trip; categories then search along the route. */
    val stop: Boolean = false,
) {
    val placeholder: String
        get() =
            when {
                saveAs != null -> "Adres van ${saveAs.label.lowercase()}"
                stop && category == null -> "Tussenstop: adres of naam"
                category != null -> "${category.label}: zoek op naam"
                else -> "Adres, plaats of naam"
            }

    val hint: String
        get() =
            when {
                saveAs != null -> "Kies het adres voor ${saveAs.label}."
                stop -> "Zoek een tussenstop, of kies tanken, laden of parkeren langs de route."
                else -> "Zoek een adres, plaats of naam."
            }
}

data class SearchUiState(
    val query: String = "",
    val results: List<Place> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val origin: GeoPoint? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel
    @Inject
    constructor(
        savedState: SavedStateHandle,
        private val search: PlaceSearch,
        private val location: LocationSource,
        private val trip: TripRepository,
        private val settings: SettingsRepository,
    ) : ViewModel() {
        val mode: SearchMode =
            savedState.toRoute<SearchDest>().let { d ->
                SearchMode(
                    category = PlaceCategory.entries.firstOrNull { it.name == d.category },
                    saveAs = SavedPlace.entries.firstOrNull { it.name == d.saveAs },
                    stop = d.stop,
                )
            }
        val query = MutableStateFlow("")

        /** The category chosen with the chips in stop mode (or fixed by the quick pick). */
        val category = MutableStateFlow(mode.category)

        val state: StateFlow<SearchUiState> =
            combine(query.debounce(350), category) { q, c -> q to c }
                .transformLatest { (q, category) ->
                    val origin =
                        if (mode.stop) {
                            trip.lastPosition ?: location.startPoint().point
                        } else {
                            location
                                .startPoint()
                                .point
                        }
                    if (q.trim().length < 2 && category != null) {
                        emit(SearchUiState(q, loading = true, origin = origin))
                        emit(
                            try {
                                val route = trip.route
                                val places =
                                    if (mode.stop && route != null) {
                                        alongRoute(category, route.points, origin)
                                    } else {
                                        search.nearby(category, origin)
                                    }
                                SearchUiState(q, places, origin = origin)
                            } catch (e: ServiceException) {
                                SearchUiState(q, error = e.message, origin = origin)
                            },
                        )
                        return@transformLatest
                    }
                    if (q.trim().length < 2) {
                        emit(SearchUiState(q, origin = origin))
                        return@transformLatest
                    }
                    emit(SearchUiState(q, loading = true, origin = origin))
                    emit(
                        try {
                            SearchUiState(q, search.search(q, origin), origin = origin)
                        } catch (e: ServiceException) {
                            SearchUiState(q, error = e.message, origin = origin)
                        },
                    )
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

        /** Places of [category] near points ahead on the route, in driving order. */
        private suspend fun alongRoute(category: PlaceCategory, points: List<GeoPoint>, from: GeoPoint): List<Place> {
            val start = points.indices.minByOrNull { points[it].distanceTo(from) } ?: 0
            val samples = mutableListOf<GeoPoint>()
            var along = 0.0
            var nextAt = 0.0
            for (i in start until points.size) {
                if (i > start) along += points[i - 1].distanceTo(points[i])
                if (along >= nextAt) {
                    samples += points[i]
                    nextAt = AHEAD_SAMPLES_METERS.firstOrNull { it > along } ?: break
                }
            }
            val found =
                coroutineScope {
                    samples.map { p -> async { p to search.nearby(category, p, limit = 5) } }.awaitAll()
                }
            return found
                // A few per stretch, so the list covers the road ahead instead of only the first kilometres.
                .flatMap { (p, places) ->
                    places.filter { it.point.distanceTo(p) < NEAR_ROUTE_METERS }.take(PER_STRETCH)
                }.distinctBy { it.name + it.point }
                .take(MAX_ALONG)
        }

        /** Plans a route to [place], stores it as Thuis or Werk, or adds it as a stop. */
        fun choose(place: Place): SearchOutcome {
            if (mode.stop) {
                trip.addStop(place)
                return SearchOutcome.STOP
            }
            val saveAs = mode.saveAs
            if (saveAs != null) {
                viewModelScope.launch { settings.setSavedPlace(saveAs, place) }
                return SearchOutcome.SAVED
            }
            trip.destination = place
            trip.route = null
            trip.clearStops(notify = false)
            return SearchOutcome.DESTINATION
        }

        private companion object {
            /** Where along the route (from the car) to look for places. */
            val AHEAD_SAMPLES_METERS = listOf(0.0, 3_000.0, 8_000.0, 15_000.0, 25_000.0, 40_000.0)
            const val NEAR_ROUTE_METERS = 2_500.0
            const val MAX_ALONG = 12
            const val PER_STRETCH = 2
        }
    }

/** [onChosen] gets true when a destination was chosen, false when Thuis or Werk was stored. */
@Composable
fun SearchRoute(onBack: () -> Unit, onChosen: (SearchOutcome) -> Unit, viewModel: SearchViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val category by viewModel.category.collectAsStateWithLifecycle()
    var spoken by remember { mutableStateOf<String?>(null) }
    val voice =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.let { spoken = it }
        }
    val context = LocalContext.current
    val voiceAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }
    SearchScreen(
        query = query,
        state = state,
        mode = viewModel.mode.copy(category = category),
        onCategory = { viewModel.category.value = it },
        spoken = spoken,
        onQuery = { viewModel.query.value = it },
        onBack = onBack,
        onVoice =
            if (voiceAvailable) {
                {
                    voice.launch(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "nl-NL")
                            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Waar wil je heen?"),
                    )
                }
            } else {
                null
            },
        onPick = { onChosen(viewModel.choose(it)) },
    )
}

@Composable
fun SearchScreen(
    query: String,
    state: SearchUiState,
    onQuery: (String) -> Unit,
    onBack: () -> Unit,
    onPick: (Place) -> Unit,
    mode: SearchMode = SearchMode(),
    spoken: String? = null,
    onVoice: (() -> Unit)? = null,
    onCategory: (PlaceCategory?) -> Unit = {},
) {
    val t = RitmoTheme.current
    val focus = remember { FocusRequester() }
    val field = rememberTextFieldState(query)
    LaunchedEffect(Unit) { if (mode.category == null) focus.requestFocus() }
    LaunchedEffect(spoken) { spoken?.let { field.setTextAndPlaceCursorAtEnd(it) } }
    LaunchedEffect(field) { snapshotFlow { field.text.toString() }.collect(onQuery) }
    ThemedBackground(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                t.slots.actionButton(ActionButtonParams(null, "back", onBack, contentDescription = "Terug"), Modifier)
                Row(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .themedSurface(shape = t.shapes.controlShape)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ThemedIcon("search", t.colors.onPanel, size = 22.dp)
                    BasicTextField(
                        state = field,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = t.typography.title.copy(color = t.colors.onPanel),
                        cursorBrush = SolidColor(t.colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        onKeyboardAction = { state.results.firstOrNull()?.let(onPick) },
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        decorator = { inner ->
                            if (field.text.isEmpty()) {
                                Text(
                                    t.typography.transform(mode.placeholder),
                                    style = t.typography.title,
                                    color = t.colors.onPanelMuted,
                                )
                            }
                            inner()
                        },
                    )
                    if (onVoice != null) {
                        ThemedIcon(
                            "mic",
                            t.colors.onPanel,
                            size = 22.dp,
                            modifier =
                                Modifier
                                    .clickable(role = Role.Button, onClickLabel = "Inspreken", onClick = onVoice)
                                    .semantics { contentDescription = "Zoeken met spraak" },
                        )
                    }
                }
            }
            if (mode.stop) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlaceCategory.entries.forEach { c ->
                        t.slots.actionButton(
                            ActionButtonParams(
                                c.label,
                                c.iconKey,
                                { onCategory(if (mode.category == c) null else c) },
                                selected = mode.category == c,
                            ),
                            Modifier,
                        )
                    }
                }
            }
            val message =
                when {
                    state.error != null -> state.error
                    state.loading -> "Zoeken…"
                    (query.trim().length >= 2 || mode.category != null) && state.results.isEmpty() -> NOTHING_FOUND
                    query.isBlank() && mode.category == null -> mode.hint
                    else -> null
                }
            message?.let {
                Text(
                    it,
                    style = t.typography.body,
                    color = t.colors.onPanel,
                    modifier = Modifier.fillMaxWidth().themedSurface(withEffect = false).padding(14.dp),
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(state.results, key = { it.name + it.detail + it.point }) { place ->
                    ListRow(
                        title = place.name,
                        subtitle = place.detail.ifBlank { null },
                        trailing = state.origin?.let { Format.distance(it.distanceTo(place.point).roundToInt()) },
                        iconKey = mode.category?.iconKey ?: "pin",
                        onClick = { onPick(place) },
                    )
                }
            }
        }
    }
}

private const val NOTHING_FOUND = "Niets gevonden in Nederland, België, Luxemburg of Duitsland."
