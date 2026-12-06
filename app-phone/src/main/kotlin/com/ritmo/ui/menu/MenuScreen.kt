package com.ritmo.ui.menu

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ritmo.core.data.settings.AppSettings
import com.ritmo.core.map.PlaceholderMap
import com.ritmo.core.map.PlaceholderScene
import com.ritmo.core.model.DayNightMode
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.ThemeSpec
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.core.theme.slots.ButtonEmphasis
import com.ritmo.core.theme.slots.VehicleParams
import com.ritmo.ui.AppViewModel
import com.ritmo.ui.components.ListRow
import com.ritmo.ui.components.SectionTitle
import com.ritmo.ui.components.ThemedBackground
import com.ritmo.ui.components.ToggleRow

data class MenuUiState(
    val themes: List<ThemeSpec>,
    val selectedThemeId: String,
    val dayNightMode: DayNightMode,
    val spokenInstructions: Boolean,
    val avoidMotorways: Boolean,
    val askReportConfirmation: Boolean,
    val navigating: Boolean,
)

data class MenuActions(
    val onTheme: (String) -> Unit = {},
    val onDayNight: (DayNightMode) -> Unit = {},
    val onSpoken: (Boolean) -> Unit = {},
    val onAvoidMotorways: (Boolean) -> Unit = {},
    val onAskReportConfirmation: (Boolean) -> Unit = {},
    val onStopNavigation: () -> Unit = {},
    val onClose: () -> Unit = {},
)

@Composable
fun MenuRoute(
    themes: List<ThemeSpec>,
    settings: AppSettings,
    navigating: Boolean,
    appViewModel: AppViewModel,
    onClose: () -> Unit,
    onStopNavigation: () -> Unit,
) {
    MenuScreen(
        state =
            MenuUiState(
                themes = themes,
                selectedThemeId = RitmoTheme.current.spec.id,
                dayNightMode = settings.dayNightMode,
                spokenInstructions = settings.spokenInstructions,
                avoidMotorways = settings.avoidMotorways,
                askReportConfirmation = settings.askReportConfirmation,
                navigating = navigating,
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
            ),
    )
}

@Composable
fun MenuScreen(state: MenuUiState, actions: MenuActions) {
    val t = RitmoTheme.current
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

            Text(t.typography.transform("Rijden"), style = t.typography.title, color = t.colors.onPanel)
            ToggleRow("Gesproken instructies", state.spokenInstructions, actions.onSpoken)
            ToggleRow("Snelwegen vermijden", state.avoidMotorways, actions.onAvoidMotorways)
            ToggleRow("Vragen of meldingen kloppen", state.askReportConfirmation, actions.onAskReportConfirmation)

            if (state.navigating) {
                t.slots.actionButton(
                    ActionButtonParams("Navigatie stoppen", "stop", actions.onStopNavigation, ButtonEmphasis.Danger),
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Small live preview of a theme: its own map colours, vehicle and a panel, drawn by that theme itself. */
@Composable
private fun ThemeTile(spec: ThemeSpec, selected: Boolean, isNight: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val outer = RitmoTheme.current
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
            RitmoTheme(spec, isNight) {
                val inner = RitmoTheme.current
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
