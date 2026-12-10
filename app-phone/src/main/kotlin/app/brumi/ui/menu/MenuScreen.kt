package app.brumi.ui.menu

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brumi.core.data.settings.AppSettings
import app.brumi.core.data.settings.SavedPlace
import app.brumi.core.map.PlaceholderMap
import app.brumi.core.map.PlaceholderScene
import app.brumi.core.model.DayNightMode
import app.brumi.core.model.Place
import app.brumi.core.theme.BrumiTheme
import app.brumi.core.theme.ThemeSpec
import app.brumi.core.theme.components.themedSurface
import app.brumi.core.theme.slots.ActionButtonParams
import app.brumi.core.theme.slots.ButtonEmphasis
import app.brumi.core.theme.slots.VehicleParams
import app.brumi.ui.AppViewModel
import app.brumi.ui.components.ListRow
import app.brumi.ui.components.SectionTitle
import app.brumi.ui.components.StepperRow
import app.brumi.ui.components.ThemedBackground
import app.brumi.ui.components.ToggleRow

data class MenuUiState(
    val themes: List<ThemeSpec>,
    val selectedThemeId: String,
    val dayNightMode: DayNightMode,
    val spokenInstructions: Boolean,
    val avoidMotorways: Boolean,
    val askReportConfirmation: Boolean,
    val navigating: Boolean,
    val avoidTolls: Boolean = false,
    val avoidFerries: Boolean = false,
    val home: Place? = null,
    val work: Place? = null,
    val speedMarginKmh: Int = 2,
    val speedWarningSound: Boolean = true,
    val showCharging: Boolean = false,
    val showFuel: Boolean = false,
    /** Shown in debug builds only. */
    val simulationSpeed: Float? = null,
    val trackPoints: Int = 0,
    val testRangeKm: Int = 0,
    val stops: List<Place> = emptyList(),
)

data class MenuActions(
    val onTheme: (String) -> Unit = {},
    val onDayNight: (DayNightMode) -> Unit = {},
    val onSpoken: (Boolean) -> Unit = {},
    val onAvoidMotorways: (Boolean) -> Unit = {},
    val onAskReportConfirmation: (Boolean) -> Unit = {},
    val onStopNavigation: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onAvoidTolls: (Boolean) -> Unit = {},
    val onShowCharging: (Boolean) -> Unit = {},
    val onShowFuel: (Boolean) -> Unit = {},
    val onAvoidFerries: (Boolean) -> Unit = {},
    val onEditSaved: (SavedPlace) -> Unit = {},
    val onSpeedMargin: (Int) -> Unit = {},
    val onSpeedWarningSound: (Boolean) -> Unit = {},
    val onSimulationSpeed: (Float) -> Unit = {},
    val onTestRange: (Int) -> Unit = {},
    val onLoadTrack: () -> Unit = {},
    val onAddStop: () -> Unit = {},
    val onRemoveStops: () -> Unit = {},
)

@Composable
fun MenuRoute(
    themes: List<ThemeSpec>,
    settings: AppSettings,
    navigating: Boolean,
    appViewModel: AppViewModel,
    onClose: () -> Unit,
    onStopNavigation: () -> Unit,
    onEditSaved: (SavedPlace) -> Unit,
    showDeveloper: Boolean,
    onAddStop: () -> Unit = {},
) {
    val stops by appViewModel.stops.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val trackPoints by appViewModel.trackPoints.collectAsStateWithLifecycle()
    val pickTrack =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@rememberLauncherForActivityResult
            context.contentResolver
                .openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                ?.let(appViewModel::loadTrack)
        }
    MenuScreen(
        state =
            MenuUiState(
                themes = themes,
                selectedThemeId = BrumiTheme.current.spec.id,
                dayNightMode = settings.dayNightMode,
                spokenInstructions = settings.spokenInstructions,
                avoidMotorways = settings.avoidMotorways,
                askReportConfirmation = settings.askReportConfirmation,
                navigating = navigating,
                avoidTolls = settings.avoidTolls,
                avoidFerries = settings.avoidFerries,
                home = settings.home,
                work = settings.work,
                speedMarginKmh = settings.speedMarginKmh,
                speedWarningSound = settings.speedWarningSound,
                showCharging = settings.showCharging,
                showFuel = settings.showFuel,
                simulationSpeed = settings.simulationSpeed.takeIf { showDeveloper },
                testRangeKm = settings.testRangeKm,
                trackPoints = trackPoints,
                stops = stops,
            ),
        actions =
            MenuActions(
                onTheme = appViewModel::setTheme,
                onDayNight = appViewModel::setDayNightMode,
                onSpoken = appViewModel::setSpokenInstructions,
                onAvoidMotorways = appViewModel::setAvoidMotorways,
                onAskReportConfirmation = appViewModel::setAskReportConfirmation,
                onStopNavigation = onStopNavigation,
                onClose = onClose,
                onAvoidTolls = appViewModel::setAvoidTolls,
                onShowCharging = appViewModel::setShowCharging,
                onShowFuel = appViewModel::setShowFuel,
                onAvoidFerries = appViewModel::setAvoidFerries,
                onEditSaved = onEditSaved,
                onSpeedMargin = appViewModel::setSpeedMargin,
                onSpeedWarningSound = appViewModel::setSpeedWarningSound,
                onSimulationSpeed = appViewModel::setSimulationSpeed,
                onTestRange = appViewModel::setTestRangeKm,
                onAddStop = onAddStop,
                onRemoveStops = {
                    appViewModel.removeStops()
                    onClose()
                },
                onLoadTrack = {
                    pickTrack.launch(
                        arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*"),
                    )
                },
            ),
    )
}

@Composable
fun MenuScreen(state: MenuUiState, actions: MenuActions) {
    val t = BrumiTheme.current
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Menu", Modifier.weight(1f))
                t.slots.actionButton(
                    ActionButtonParams("Klaar", null, actions.onClose, ButtonEmphasis.Primary),
                    Modifier,
                )
            }

            if (state.navigating) {
                Text(t.typography.transform("Rit"), style = t.typography.title, color = t.colors.onPanel)
                ListRow(
                    title = "Tussenstop toevoegen",
                    subtitle = "Zoeken, of tanken, laden en parkeren langs de route",
                    iconKey = "pin_add",
                    onClick = actions.onAddStop,
                )
                if (state.stops.isNotEmpty()) {
                    ListRow(
                        title = "Tussenstop verwijderen",
                        subtitle = state.stops.joinToString(", ") { it.name },
                        iconKey = "trash",
                        onClick = actions.onRemoveStops,
                    )
                }
            }

            Text(t.typography.transform("Thema"), style = t.typography.title, color = t.colors.onPanel)
            state.themes.groupBy { it.group }.forEach { (group, themes) ->
                Text(t.typography.transform(group), style = t.typography.caption, color = t.colors.onPanel)
                themes.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { spec ->
                            ThemeTile(
                                spec = spec,
                                selected = spec.id == state.selectedThemeId,
                                isNight = t.isNight,
                                onClick = { actions.onTheme(spec.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }

            Text(t.typography.transform("Dag en nacht"), style = t.typography.title, color = t.colors.onPanel)
            DayNightMode.entries.forEach { mode ->
                ListRow(
                    title = mode.label,
                    selected = mode == state.dayNightMode,
                    onClick = { actions.onDayNight(mode) },
                )
            }

            Text(t.typography.transform("Mijn plaatsen"), style = t.typography.title, color = t.colors.onPanel)
            SavedPlace.entries.forEach { which ->
                val place = if (which == SavedPlace.HOME) state.home else state.work
                ListRow(
                    title = which.label,
                    subtitle =
                        place?.let { listOf(it.name, it.detail).filter { s -> s.isNotBlank() }.joinToString(", ") }
                            ?: "Nog niet ingesteld",
                    iconKey = if (which == SavedPlace.HOME) "home" else "work",
                    trailing = if (place == null) "Instellen" else "Wijzigen",
                    onClick = { actions.onEditSaved(which) },
                )
            }

            Text(t.typography.transform("Route"), style = t.typography.title, color = t.colors.onPanel)
            ToggleRow("Snelwegen vermijden", state.avoidMotorways, actions.onAvoidMotorways)
            ToggleRow("Tol vermijden", state.avoidTolls, actions.onAvoidTolls)
            ToggleRow("Veerboten vermijden", state.avoidFerries, actions.onAvoidFerries)

            Text(t.typography.transform("Kaart"), style = t.typography.title, color = t.colors.onPanel)
            ToggleRow("Laadpalen tonen", state.showCharging, actions.onShowCharging)
            ToggleRow("Tankstations tonen", state.showFuel, actions.onShowFuel)

            Text(t.typography.transform("Rijden"), style = t.typography.title, color = t.colors.onPanel)
            ToggleRow("Gesproken instructies", state.spokenInstructions, actions.onSpoken)
            ToggleRow("Vragen of meldingen kloppen", state.askReportConfirmation, actions.onAskReportConfirmation)
            StepperRow(
                "Snelheidsmarge",
                "${state.speedMarginKmh} km/u",
                onMinus = { actions.onSpeedMargin(state.speedMarginKmh - 1) },
                onPlus = { actions.onSpeedMargin(state.speedMarginKmh + 1) },
            )
            ToggleRow("Geluid bij te hard rijden", state.speedWarningSound, actions.onSpeedWarningSound)

            state.simulationSpeed?.let { speed ->
                Text(t.typography.transform("Ontwikkelaar"), style = t.typography.title, color = t.colors.onPanel)
                StepperRow(
                    "Snelheid simulatie",
                    "${speed.formatFactor()}×",
                    onMinus = { actions.onSimulationSpeed(SIM_SPEEDS.lastOrNull { it < speed } ?: speed) },
                    onPlus = { actions.onSimulationSpeed(SIM_SPEEDS.firstOrNull { it > speed } ?: speed) },
                )
                // A pretend electric car, to try charging stops without Android Auto.
                StepperRow(
                    "Test-actieradius",
                    if (state.testRangeKm == 0) "uit" else "${state.testRangeKm} km",
                    onMinus = { actions.onTestRange(state.testRangeKm - 25) },
                    onPlus = { actions.onTestRange(state.testRangeKm + 25) },
                )
                ListRow(
                    title = "GPS-spoor (GPX) laden",
                    subtitle =
                        if (state.trackPoints > 0) {
                            "${state.trackPoints} punten geladen: kies Spoor bij de route"
                        } else {
                            "Speelt een opgenomen rit af in plaats van GPS"
                        },
                    iconKey = "route",
                    onClick = actions.onLoadTrack,
                )
            }

            if (state.navigating) {
                t.slots.actionButton(
                    ActionButtonParams("Navigatie stoppen", "stop", actions.onStopNavigation, ButtonEmphasis.Danger),
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private val SIM_SPEEDS = listOf(0.5f, 1f, 2f, 4f, 8f)

private fun Float.formatFactor(): String = if (this % 1f == 0f) toInt().toString() else toString().replace('.', ',')

/** Small live preview of a theme: its own map colours, vehicle and a panel, drawn by that theme itself. */
@Composable
private fun ThemeTile(spec: ThemeSpec, selected: Boolean, isNight: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val outer = BrumiTheme.current
    Column(
        modifier
            .semantics { this.selected = selected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val frame = if (selected) Modifier.border(3.dp, outer.colors.accent, outer.shapes.controlShape) else Modifier
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.3f)
                .then(frame)
                .padding(3.dp)
                .clip(outer.shapes.controlShape),
        ) {
            BrumiTheme(spec, isNight) {
                val inner = BrumiTheme.current
                PlaceholderMap(Modifier.fillMaxSize(), PlaceholderScene.City, showRoute = true, zoom = 1.6f)
                inner.slots.vehicle(VehicleParams(size = 26.dp), Modifier.align(Alignment.Center))
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .themedSurface(shape = inner.shapes.badgeShape, withEffect = false)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("Aa", style = inner.typography.caption, color = inner.colors.onPanel)
                }
            }
        }
        Text(spec.name, style = outer.typography.caption, color = outer.colors.onPanel, maxLines = 2)
    }
}
