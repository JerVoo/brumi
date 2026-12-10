package app.brumi.ui.menu

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brumi.BuildConfig
import app.brumi.core.data.settings.AppSettings
import app.brumi.core.data.settings.SavedPlace
import app.brumi.core.map.IMAGERY_CREDITS
import app.brumi.core.map.PlaceholderMap
import app.brumi.core.map.PlaceholderScene
import app.brumi.core.model.Connector
import app.brumi.core.model.DayNightMode
import app.brumi.core.model.Drive
import app.brumi.core.model.Place
import app.brumi.core.model.Vehicle
import app.brumi.core.model.VehicleType
import app.brumi.core.theme.BrumiTheme
import app.brumi.core.theme.ThemeSpec
import app.brumi.core.theme.components.Motion
import app.brumi.core.theme.components.themedSurface
import app.brumi.core.theme.slots.ActionButtonParams
import app.brumi.core.theme.slots.ButtonEmphasis
import app.brumi.core.theme.slots.VehicleParams
import app.brumi.ui.AppViewModel
import app.brumi.ui.components.ListRow
import app.brumi.ui.components.SectionTitle
import app.brumi.ui.components.StepperRow
import app.brumi.ui.components.TextInputRow
import app.brumi.ui.components.ThemedBackground
import app.brumi.ui.components.ToggleRow
import java.util.UUID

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
    val appVersion: String = "",
    val vehicles: List<Vehicle> = emptyList(),
    val activeVehicleId: String? = null,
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
    val onSelectVehicle: (String?) -> Unit = {},
    val onSaveVehicle: (Vehicle) -> Unit = {},
    val onRemoveVehicle: (String) -> Unit = {},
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
                appVersion = BuildConfig.VERSION_NAME,
                vehicles = settings.vehicles,
                activeVehicleId = settings.activeVehicleId,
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
                onSelectVehicle = appViewModel::setActiveVehicle,
                onSaveVehicle = appViewModel::saveVehicle,
                onRemoveVehicle = appViewModel::removeVehicle,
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

/** The menu's pages: a short main page, and one page per group of settings. */
enum class MenuPage(val title: String) {
    MAIN("Menu"),
    DISPLAY("Weergave"),
    ROUTE("Route"),
    MAP("Kaart"),
    WARNINGS("Waarschuwingen"),
    DEVELOPER("Ontwikkelaar"),
    ABOUT("Over Brumi"),
    VEHICLES("Voertuigen"),
    VEHICLE("Voertuig"),
    ;

    /** Where back goes. */
    val parent: MenuPage get() = if (this == VEHICLE) VEHICLES else MAIN

    /** How deep the page is: deeper pages slide in from the right. */
    val depth: Int get() = if (this == MAIN) 0 else parent.depth + 1
}

@Composable
fun MenuScreen(state: MenuUiState, actions: MenuActions, initialPage: MenuPage = MenuPage.MAIN) {
    val t = BrumiTheme.current
    var page by rememberSaveable { mutableStateOf(initialPage) }
    // The vehicle being edited; a new one has an id that is not in the list yet.
    var editing by remember { mutableStateOf(state.vehicles.firstOrNull()) }
    BackHandler(enabled = page != MenuPage.MAIN) { page = page.parent }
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
                if (page != MenuPage.MAIN) {
                    t.slots.actionButton(
                        ActionButtonParams(null, "back", { page = page.parent }, contentDescription = "Terug"),
                        Modifier,
                    )
                }
                SectionTitle(page.title, Modifier.weight(1f))
                t.slots.actionButton(
                    ActionButtonParams("Klaar", null, actions.onClose, ButtonEmphasis.Primary),
                    Modifier,
                )
            }
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState.depth > initialState.depth
                    Motion.pageEnter(forward) togetherWith Motion.pageExit(forward)
                },
                label = "menu",
            ) { target ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (target) {
                        MenuPage.MAIN -> MainPage(state, actions) { page = it }
                        MenuPage.DISPLAY -> DisplayPage(state, actions)
                        MenuPage.ROUTE -> {
                            ToggleRow("Snelwegen vermijden", state.avoidMotorways, actions.onAvoidMotorways)
                            ToggleRow("Tol vermijden", state.avoidTolls, actions.onAvoidTolls)
                            ToggleRow("Veerboten vermijden", state.avoidFerries, actions.onAvoidFerries)
                        }
                        MenuPage.MAP -> {
                            ToggleRow("Laadpalen tonen", state.showCharging, actions.onShowCharging)
                            ToggleRow("Tankstations tonen", state.showFuel, actions.onShowFuel)
                        }
                        MenuPage.WARNINGS -> {
                            StepperRow(
                                "Snelheidsmarge",
                                "${state.speedMarginKmh} km/u",
                                onMinus = { actions.onSpeedMargin(state.speedMarginKmh - 1) },
                                onPlus = { actions.onSpeedMargin(state.speedMarginKmh + 1) },
                            )
                            ToggleRow("Geluid bij te hard rijden", state.speedWarningSound, actions.onSpeedWarningSound)
                            ToggleRow(
                                "Vragen of meldingen kloppen",
                                state.askReportConfirmation,
                                actions.onAskReportConfirmation,
                            )
                        }
                        MenuPage.DEVELOPER -> DeveloperPage(state, actions)
                        MenuPage.ABOUT -> AboutPage(state)
                        MenuPage.VEHICLES ->
                            VehiclesPage(
                                state,
                                actions,
                                onEdit = {
                                    editing = it
                                    page = MenuPage.VEHICLE
                                },
                            )
                        MenuPage.VEHICLE ->
                            editing?.let { vehicle ->
                                VehicleEditor(
                                    vehicle = vehicle,
                                    isNew = state.vehicles.none { it.id == vehicle.id },
                                    onSave = {
                                        actions.onSaveVehicle(it)
                                        page = MenuPage.VEHICLES
                                    },
                                    onDelete = {
                                        actions.onRemoveVehicle(vehicle.id)
                                        page = MenuPage.VEHICLES
                                    },
                                )
                            }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainPage(state: MenuUiState, actions: MenuActions, open: (MenuPage) -> Unit) {
    val t = BrumiTheme.current
    if (state.navigating) {
        GroupTitle("Rit")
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
        t.slots.actionButton(
            ActionButtonParams("Navigatie stoppen", "stop", actions.onStopNavigation, ButtonEmphasis.Danger),
            Modifier.fillMaxWidth(),
        )
    }

    GroupTitle("Voertuig")
    val active = state.vehicles.firstOrNull { it.id == state.activeVehicleId }
    ListRow(
        title = active?.title ?: "Geen voertuig gekozen",
        subtitle = active?.summary?.ifEmpty { null } ?: "Alle laad- en tankstations zichtbaar",
        trailing = "Wisselen ›",
        onClick = { open(MenuPage.VEHICLES) },
    )

    GroupTitle("Snel")
    ToggleRow("Gesproken instructies", state.spokenInstructions, actions.onSpoken)
    ToggleRow("Geluid bij te hard rijden", state.speedWarningSound, actions.onSpeedWarningSound)

    GroupTitle("Mijn plaatsen")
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

    GroupTitle("Instellingen")
    val theme = state.themes.firstOrNull { it.id == state.selectedThemeId }?.name
    PageRow(
        MenuPage.DISPLAY,
        listOfNotNull(
            theme,
            state.dayNightMode.label.replaceFirstChar {
                it.lowercase()
            },
        ).joinToString(" · "),
        open,
    )
    PageRow(MenuPage.ROUTE, state.routeSummary(), open)
    PageRow(MenuPage.MAP, state.mapSummary(), open)
    PageRow(MenuPage.WARNINGS, "Marge ${state.speedMarginKmh} km/u", open)
    if (state.simulationSpeed != null) PageRow(MenuPage.DEVELOPER, "Simulatie, actieradius, GPS-spoor", open)
    PageRow(MenuPage.ABOUT, listOf("Versie ${state.appVersion}", "bronnen", "privacy").joinToString(" · "), open)
}

@Composable
private fun DisplayPage(state: MenuUiState, actions: MenuActions) {
    val t = BrumiTheme.current
    GroupTitle("Dag en nacht")
    DayNightMode.entries.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { mode ->
                t.slots.actionButton(
                    ActionButtonParams(
                        mode.short,
                        null,
                        { actions.onDayNight(mode) },
                        contentDescription = mode.label,
                        selected = mode == state.dayNightMode,
                    ),
                    Modifier.weight(1f),
                )
            }
        }
    }

    GroupTitle("Thema")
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
}

@Composable
private fun DeveloperPage(state: MenuUiState, actions: MenuActions) {
    val speed = state.simulationSpeed ?: return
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

@Composable
private fun AboutPage(state: MenuUiState) {
    val t = BrumiTheme.current
    Text(
        "Brumi is een navigatie-app voor Nederland, België, Luxemburg en Duitsland, voor telefoon en Android Auto, " +
            "met live verkeer, snelheidslimieten, matrixborden en meldingen.",
        style = t.typography.body,
        color = t.colors.onPanel,
    )
    ListRow(title = "Versie", trailing = state.appVersion)

    GroupTitle("Privacy")
    Text(
        "Je ritten blijven op je telefoon. De server krijgt alleen wat nodig is voor verkeer, limieten en meldingen, " +
            "en bewaart geen ritgeschiedenis die naar jou te herleiden is.",
        style = t.typography.body,
        color = t.colors.onPanel,
    )

    GroupTitle("Bronnen")
    ABOUT_SOURCES.forEach { (title, what) ->
        Column {
            Text(title, style = t.typography.label, color = t.colors.onPanel)
            Text(what, style = t.typography.caption, color = t.colors.onPanel)
        }
    }
}

@Composable
private fun VehiclesPage(state: MenuUiState, actions: MenuActions, onEdit: (Vehicle) -> Unit) {
    val t = BrumiTheme.current
    Text(
        "Tik op een voertuig om ermee te rijden. De kaart toont dan alleen laadpunten met een passende stekker en " +
            "tankstations met de juiste brandstof.",
        style = t.typography.body,
        color = t.colors.onPanel,
    )
    state.vehicles.forEach { v ->
        ListRow(
            title = v.title.ifEmpty { "Voertuig" },
            subtitle = v.summary.ifEmpty { "Geen gegevens" },
            selected = v.id == state.activeVehicleId,
            onClick = { actions.onSelectVehicle(v.id) },
            actionIcon = "edit",
            actionLabel = "${v.title} wijzigen",
            onAction = { onEdit(v) },
        )
    }
    ListRow(
        title = "Geen voertuig",
        subtitle = "Alle laad- en tankstations zichtbaar",
        selected = state.activeVehicleId == null || state.vehicles.none { it.id == state.activeVehicleId },
        onClick = { actions.onSelectVehicle(null) },
    )
    t.slots.actionButton(
        ActionButtonParams(
            "Voertuig toevoegen",
            "pin_add",
            { onEdit(Vehicle(id = UUID.randomUUID().toString(), description = "")) },
        ),
        Modifier.fillMaxWidth(),
    )
}

/** Description, licence plate, type, drive and, for a vehicle that charges, its plugs. */
@Composable
private fun VehicleEditor(vehicle: Vehicle, isNew: Boolean, onSave: (Vehicle) -> Unit, onDelete: () -> Unit) {
    val t = BrumiTheme.current
    val description = rememberTextFieldState(vehicle.description)
    val plate = rememberTextFieldState(vehicle.plate)
    var type by remember(vehicle.id) { mutableStateOf(vehicle.type) }
    var drive by remember(vehicle.id) { mutableStateOf(vehicle.drive) }
    var plugs by remember(vehicle.id) { mutableStateOf(vehicle.plugs) }
    TextInputRow("Omschrijving", description, placeholder = "Bijvoorbeeld: Tesla Model 3")
    TextInputRow("Kenteken", plate, placeholder = "AB-123-C", capitals = true)

    GroupTitle("Soort voertuig")
    Choices(VehicleType.entries, type, { it.label }, { it.icon }) { type = it }

    GroupTitle("Brandstof")
    Choices(Drive.entries, drive, { it.label }, { null }) { drive = it }

    if (drive?.charges == true) {
        GroupTitle("Stekkers")
        Text(
            "Kies alle stekkers die passen. Zonder keuze toont de kaart alle laadpunten.",
            style = t.typography.caption,
            color = t.colors.onPanel,
        )
        PLUG_ORDER.forEach { c ->
            ToggleRow(c.longLabel, c in plugs, { on -> plugs = if (on) plugs + c else plugs - c })
        }
    }

    t.slots.actionButton(
        ActionButtonParams(
            "Opslaan",
            "check",
            {
                onSave(
                    vehicle.copy(
                        description = description.text.toString().trim(),
                        plate =
                            plate.text
                                .toString()
                                .trim()
                                .uppercase(),
                        type = type,
                        drive = drive,
                        plugs = if (drive?.charges == true) plugs else emptySet(),
                    ),
                )
            },
            ButtonEmphasis.Primary,
        ),
        Modifier.fillMaxWidth(),
    )
    if (!isNew) {
        t.slots.actionButton(
            ActionButtonParams("Verwijderen", "trash", onDelete, ButtonEmphasis.Danger),
            Modifier.fillMaxWidth(),
        )
    }
}

/** Buttons to pick one of [options]; tapping the chosen one again leaves it open. */
@Composable
private fun <T> Choices(
    options: List<T>,
    chosen: T?,
    label: (T) -> String,
    icon: (T) -> String?,
    onChoose: (T?) -> Unit,
) {
    val t = BrumiTheme.current
    options.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { o ->
                t.slots.actionButton(
                    ActionButtonParams(
                        label(o),
                        icon(o),
                        { onChoose(if (o == chosen) null else o) },
                        selected = o == chosen,
                    ),
                    Modifier.weight(1f),
                )
            }
            repeat(2 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

private val PLUG_ORDER =
    listOf(Connector.CCS2, Connector.TYPE2, Connector.CHADEMO, Connector.TESLA, Connector.TYPE1, Connector.CCS1)

private val Connector.longLabel: String
    get() =
        when (this) {
            Connector.CCS2 -> "CCS (snelladen)"
            Connector.TYPE2 -> "Type 2 (laadpaal)"
            Connector.CHADEMO -> "CHAdeMO (snelladen)"
            Connector.TESLA -> "Tesla"
            Connector.TYPE1 -> "Type 1"
            Connector.CCS1 -> "CCS1"
        }

/** A heading for a group of rows. */
@Composable
private fun GroupTitle(text: String) {
    val t = BrumiTheme.current
    Text(t.typography.transform(text), style = t.typography.title, color = t.colors.onPanel)
}

/** A row that opens a page, with its current settings below the name. */
@Composable
private fun PageRow(page: MenuPage, summary: String, open: (MenuPage) -> Unit) {
    ListRow(title = page.title, subtitle = summary, trailing = "›", onClick = { open(page) })
}

private fun MenuUiState.routeSummary(): String =
    listOfNotNull(
        "geen snelwegen".takeIf { avoidMotorways },
        "geen tol".takeIf { avoidTolls },
        "geen veerboten".takeIf { avoidFerries },
    ).joinToString(", ").ifEmpty { "Snelste route" }.replaceFirstChar { it.uppercase() }

private fun MenuUiState.mapSummary(): String =
    listOfNotNull("laadpalen".takeIf { showCharging }, "tankstations".takeIf { showFuel })
        .joinToString(", ")
        .ifEmpty { "Geen extra's" }
        .replaceFirstChar { it.uppercase() }

/** Short name for the day and night buttons, so it fits on one line in wide fonts too. */
private val DayNightMode.short: String
    get() =
        when (this) {
            DayNightMode.SUN -> "Automatisch"
            DayNightMode.SYSTEM -> "Systeem"
            DayNightMode.DAY -> "Dag"
            DayNightMode.NIGHT -> "Nacht"
        }

private val ABOUT_SOURCES =
    listOf(
        "OpenStreetMap" to "Kaartgegevens, tankstations en snelheidslimieten · © OpenStreetMap-bijdragers (ODbL)",
        "OpenFreeMap" to "Kaarttegels",
        "Valhalla (FOSSGIS)" to "Routes",
        "Photon (Komoot)" to "Zoeken naar adressen en plaatsen",
        "NDW" to "Verkeer, files, matrixborden en laadpalen in Nederland",
        "Luchtfoto's" to IMAGERY_CREDITS.removePrefix("Luchtfoto's: "),
        "MapLibre" to "Kaartweergave",
    )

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
