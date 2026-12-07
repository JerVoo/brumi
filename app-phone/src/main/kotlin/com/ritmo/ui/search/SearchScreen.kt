package com.ritmo.ui.search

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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ritmo.core.data.network.ServiceException
import com.ritmo.core.data.search.PlaceSearch
import com.ritmo.core.model.Format
import com.ritmo.core.model.GeoPoint
import com.ritmo.core.model.Place
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.ThemedIcon
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.trip.LocationSource
import com.ritmo.trip.TripRepository
import com.ritmo.ui.components.ListRow
import com.ritmo.ui.components.ThemedBackground
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import javax.inject.Inject
import kotlin.math.roundToInt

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
        private val search: PlaceSearch,
        private val location: LocationSource,
        private val trip: TripRepository,
    ) : ViewModel() {
        val query = MutableStateFlow("")

        val state: StateFlow<SearchUiState> =
            query
                .debounce(350)
                .transformLatest { q ->
                    val origin = location.startPoint().point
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

        fun choose(place: Place) {
            trip.destination = place
            trip.route = null
        }
    }

@Composable
fun SearchRoute(onBack: () -> Unit, onChosen: () -> Unit, viewModel: SearchViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    SearchScreen(
        query = query,
        state = state,
        onQuery = { viewModel.query.value = it },
        onBack = onBack,
        onPick = {
            viewModel.choose(it)
            onChosen()
        },
    )
}

@Composable
fun SearchScreen(
    query: String,
    state: SearchUiState,
    onQuery: (String) -> Unit,
    onBack: () -> Unit,
    onPick: (Place) -> Unit,
) {
    val t = RitmoTheme.current
    val focus = remember { FocusRequester() }
    val field = rememberTextFieldState(query)
    LaunchedEffect(Unit) { focus.requestFocus() }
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
                                    t.typography.transform("Adres, plaats of naam"),
                                    style = t.typography.title,
                                    color = t.colors.onPanelMuted,
                                )
                            }
                            inner()
                        },
                    )
                }
            }
            val message =
                when {
                    state.error != null -> state.error
                    state.loading -> "Zoeken…"
                    query.trim().length >= 2 && state.results.isEmpty() -> NOTHING_FOUND
                    query.isBlank() -> "Zoek een adres, plaats of naam."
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
                        iconKey = "pin",
                        onClick = { onPick(place) },
                    )
                }
            }
        }
    }
}

private const val NOTHING_FOUND = "Niets gevonden in Nederland, België, Luxemburg of Duitsland."
