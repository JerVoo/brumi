package app.brumi.car

import androidx.car.app.CarContext
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.versioning.CarAppApiLevels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.brumi.core.model.ReportType
import app.brumi.core.theme.BrumiTheme
import app.brumi.core.theme.components.SurfaceRole
import app.brumi.core.theme.components.ThemedIcon
import app.brumi.core.theme.components.themedSurface
import app.brumi.core.theme.slots.ActionButtonParams
import app.brumi.core.theme.slots.ReportTileParams
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A button the theme draws on the car screen; without [label] a square icon button. */
data class CarButton(
    val label: String?,
    val iconKey: String,
    val description: String = label.orEmpty(),
    val primary: Boolean = false,
    val onClick: () -> Unit,
)

/** One row of a list the theme draws on the car screen. */
data class CarListItem(
    val title: String,
    val text: String? = null,
    val iconKey: String? = null,
    /** The current choice (a theme, a route). */
    val selected: Boolean = false,
    /** The main action of the list ("Start"), in the theme's accent. */
    val primary: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * What the theme draws over the map on the car screen, instead of the host's own cards (which do not follow
 * the theme). [owner] is the screen that shows it, so a screen that goes away only removes its own panel.
 */
sealed interface CarPanel {
    val owner: Any
    val title: String
    val onBack: (() -> Unit)?

    data class Items(
        override val owner: Any,
        override val title: String,
        /** Null while loading. */
        val items: List<CarListItem>?,
        val emptyMessage: String,
        override val onBack: (() -> Unit)?,
    ) : CarPanel

    data class Report(
        override val owner: Any,
        override val title: String,
        val types: List<ReportType>,
        val onPick: (ReportType) -> Unit,
        override val onBack: (() -> Unit)?,
    ) : CarPanel
}

/**
 * A car screen whose content the theme draws on the map, buttons included. The host keeps only what it
 * requires: one button of its own (shown briefly on touch) and the pan button that lets the map be dragged.
 * Hosts before car API level 5 do not pass taps on the map: there the host's own list is shown instead.
 */
abstract class CarPanelScreen(
    carContext: CarContext,
    bridge: CarBridge,
    map: CarMapRenderer,
) : BrumiCarScreen(carContext, bridge, map) {
    /** The panel for the theme; built again on every template. */
    protected abstract fun panel(): CarPanel

    /** The same content in the host's own template, for knobs and older hosts. */
    protected abstract fun hostTemplate(): Template

    /** The screen's own buttons, drawn by the theme next to the map buttons. */
    protected open fun buttons(): List<CarButton> = emptyList()

    private val themed: Boolean
        get() = map.hostLevel() >= CarAppApiLevels.LEVEL_5

    /**
     * The one button the host requires in its own strip (shown briefly on touch). Back by default; a screen
     * without a way back gives its main action.
     */
    protected open fun hostAction(): Action = iconAction("back") { screenManager.pop() }

    init {
        lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStop(owner: LifecycleOwner) = map.hidePanel(this@CarPanelScreen)
            },
        )
    }

    final override fun onGetTemplate(): Template {
        if (map.hostLevelOrNull() == null) {
            // Asked before the host told its level: the host's list for now, the theme as soon as it is known.
            lifecycleScope.launch {
                while (map.hostLevelOrNull() == null) delay(LEVEL_RETRY_MS)
                invalidate()
            }
        }
        if (!themed) {
            map.hidePanel(this)
            return hostTemplate()
        }
        map.showPanel(panel(), buttons())
        // The host wants one button of its own.
        return NavigationTemplate
            .Builder()
            .setActionStrip(
                ActionStrip
                    .Builder()
                    .addAction(hostAction())
                    .build(),
            ).setMapActionStrip(mapActions())
            .build()
    }

    /** Shows the panel again after a change (a loaded list, a new choice). */
    protected fun refresh() = invalidate()
}

/** Draws [panel] in the theme's surfaces, type and icons, in the part of the screen the host leaves free. */
@Composable
internal fun CarPanelView(
    panel: CarPanel,
    modifier: Modifier,
) {
    val t = BrumiTheme.current
    BoxWithConstraints(modifier) {
        // Rows that fit; the host's list ("Lijst") shows the rest.
        val rows = ((maxHeight - HEADER_HEIGHT) / ROW_HEIGHT).toInt().coerceAtLeast(1)
        // The report tiles get the width up to the map buttons; lists stay a column on the left.
        val width =
            if (panel is CarPanel.Report) {
                Modifier.fillMaxWidth().padding(
                    end = MAP_BUTTONS_WIDTH,
                )
            } else {
                Modifier.width(PANEL_WIDTH)
            }
        Column(
            width
                .themedSurface()
                .padding(6.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = HEADER_HEIGHT - 12.dp)
                    .then(panel.onBack?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (panel.onBack !=
                    null
                ) {
                    ThemedIcon("back", t.colors.onPanel, size = 20.dp, contentDescription = "Terug")
                }
                BasicText(
                    t.typography.transform(panel.title),
                    style = t.typography.title.car(t.colors.onPanel),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (panel) {
                is CarPanel.Items -> PanelItems(panel, rows)
                is CarPanel.Report -> PanelReport(panel)
            }
        }
    }
}

@Composable
private fun PanelItems(
    panel: CarPanel.Items,
    rows: Int,
) {
    val t = BrumiTheme.current
    val items = panel.items
    if (items == null || items.isEmpty()) {
        BasicText(
            if (items == null) "Laden…" else panel.emptyMessage,
            style = t.typography.body.car(t.colors.onPanelMuted),
            modifier = Modifier.padding(10.dp),
        )
        return
    }
    // More than fits: pages, with the theme's buttons to turn them (the host passes no swipes on a list).
    val paged = items.size > rows
    val size = if (paged) (rows - 1).coerceAtLeast(1) else rows
    val pages = (items.size + size - 1) / size
    val start = items.indexOfFirst { it.selected }.coerceAtLeast(0) / size
    var page by remember(panel.title, items.size) { mutableIntStateOf(start) }
    page = page.coerceIn(0, pages - 1)
    items.drop(page * size).take(size).forEach { item ->
        val role =
            when {
                item.primary -> SurfaceRole.Accent
                item.selected -> SurfaceRole.Control
                else -> null
            }
        val fg = if (item.primary) t.colors.onAccent else t.colors.onPanel
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = ROW_HEIGHT - 4.dp)
                .padding(vertical = 2.dp)
                .then(if (role != null) Modifier.themedSurface(role, withEffect = false) else Modifier)
                .clickable(role = Role.Button, onClick = item.onClick)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item.iconKey?.let { ThemedIcon(it, fg, size = 22.dp) }
            Column(Modifier.weight(1f)) {
                BasicText(
                    t.typography.transform(item.title),
                    style = t.typography.title.car(fg),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                item.text?.let {
                    BasicText(
                        it,
                        style = t.typography.caption.car(if (item.primary) fg else t.colors.onPanelMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (item.selected) ThemedIcon("check", fg, size = 20.dp)
        }
    }
    if (paged) {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            t.slots.actionButton(
                ActionButtonParams(null, "left", {
                    page = (page - 1).coerceAtLeast(0)
                }, contentDescription = "Vorige"),
                Modifier,
            )
            BasicText("${page + 1} / $pages", style = t.typography.caption.car(t.colors.onPanelMuted))
            t.slots.actionButton(
                ActionButtonParams(
                    null,
                    "right",
                    { page = (page + 1).coerceAtMost(pages - 1) },
                    contentDescription = "Volgende",
                ),
                Modifier,
            )
        }
    }
}

/** The report types as the theme's tiles, four in a row. */
@Composable
private fun PanelReport(panel: CarPanel.Report) {
    val t = BrumiTheme.current
    Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        panel.types.chunked(REPORT_COLUMNS).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                line.forEach { type ->
                    Box(Modifier.weight(1f)) {
                        t.slots.reportTile(ReportTileParams(type) { panel.onPick(type) }, Modifier.fillMaxWidth())
                    }
                }
                repeat(REPORT_COLUMNS - line.size) { Box(Modifier.weight(1f).size(1.dp)) }
            }
        }
    }
}

/** Width of the panel and the space next to it, in dp (the map fits routes next to it). */
private const val LEVEL_RETRY_MS = 200L

internal const val PANEL_WIDTH_DP = 340
internal const val PANEL_GAP_DP = 12
private val PANEL_WIDTH = PANEL_WIDTH_DP.dp

/** The theme's type, larger: read at a glance from the driver's seat. */
private fun TextStyle.car(color: Color): TextStyle = copy(color = color, fontSize = fontSize * CAR_TEXT_SCALE)

private const val CAR_TEXT_SCALE = 1.3f
private val HEADER_HEIGHT = 52.dp
private val ROW_HEIGHT = 60.dp
private const val REPORT_COLUMNS = 4

/** Room for the theme's map buttons on the right. */
private val MAP_BUTTONS_WIDTH = 64.dp
