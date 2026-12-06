package com.ritmo.core.theme.slots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ritmo.core.model.Format
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.ReportBadge
import com.ritmo.core.theme.components.SurfaceRole
import com.ritmo.core.theme.components.ThemedIcon
import com.ritmo.core.theme.components.drawTexture
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.tokens.Texture

/**
 * Deliberately different slot implementations in an 8-bit game style, used by the internal test theme to
 * prove that whole components can be replaced without touching screen code. Also the starting point for
 * the Retro arcade and Pixel-RPG themes after release.
 */
object PixelSlots {
    val reportTooltip: Slot<ReportTooltipParams> = { p, m -> PixelReportTooltip(p, m) }
    val instructionBanner: Slot<InstructionParams> = { p, m -> PixelInstructionBanner(p, m) }
    val instructionCompact: Slot<InstructionParams> = { p, m -> PixelInstructionCompact(p, m) }
    val actionButton: Slot<ActionButtonParams> = { p, m -> PixelActionButton(p, m) }
    val vehicle: Slot<VehicleParams> = { p, m -> PixelVehicle(p, m) }
}

/** Pixel car, top view: rows of colour indices (0 empty, 1 body, 2 window, 3 wheel). */
private val CAR =
    listOf(
        "00111100",
        "01222210",
        "31222213",
        "31111113",
        "01111110",
        "31111113",
        "31222213",
        "01111110",
    )

@Composable
private fun PixelVehicle(p: VehicleParams, modifier: Modifier) {
    val map = RitmoTheme.map
    Canvas(modifier.size(p.size).rotate(p.bearing).semantics { contentDescription = "Jouw positie" }) {
        val cell = size.minDimension / (CAR.size + 2)
        val origin = Offset((size.width - cell * 8) / 2, (size.height - cell * 8) / 2)
        drawRect(map.vehicle.copy(alpha = 0.2f), origin - Offset(cell, cell), Size(cell * 10, cell * 10))
        CAR.forEachIndexed { y, row ->
            row.forEachIndexed { x, c ->
                val color =
                    when (c) {
                        '1' -> map.vehicle
                        '2' -> map.vehicleInner
                        '3' -> map.label
                        else -> null
                    }
                if (color != null) drawRect(color, origin + Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}

@Composable
private fun PixelReportTooltip(p: ReportTooltipParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val c = t.variant.reportColor(p.hazard.type)
    val leader: @Composable () -> Unit = {
        Canvas(Modifier.width(24.dp).size(width = 24.dp, height = 8.dp)) {
            val step = size.height
            var x = 0f
            while (x < size.width) {
                drawRect(c, Offset(x, 0f), Size(step, step))
                x += step * 2
            }
        }
    }
    val bubble: @Composable () -> Unit = {
        Column(Modifier.themedSurface(shape = t.shapes.panelShape).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportBadge(p.hazard.type, size = 28.dp)
                Text("! ${p.hazard.label.uppercase()}", style = t.typography.label, color = c)
            }
            Text(
                ">> ${Format.distance(p.hazard.distanceMeters)}",
                style = t.typography.caption,
                color = t.colors.onPanel,
            )
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (p.pointsLeft) {
            leader()
            bubble()
        } else {
            bubble()
            leader()
        }
    }
}

@Composable
private fun PixelInstructionBanner(p: InstructionParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val i = p.instruction
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .themedSurface()
                .clickableIf(p.onClick)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("== VOLGENDE OPDRACHT ==", style = t.typography.caption, color = t.colors.accent)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(64.dp)) {
                    drawRect(t.colors.accent)
                    drawTexture(Texture.Checker(t.colors.onAccent.copy(alpha = 0.15f), 4.dp))
                }
                ThemedIcon(i.maneuver.iconKey, t.colors.onAccent, size = 44.dp)
            }
            Column {
                Text("${Format.distance(i.distanceMeters)}", style = t.typography.display, color = t.colors.onPanel)
                Text("> ${i.road.uppercase()}", style = t.typography.title, color = t.colors.onPanel, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PixelInstructionCompact(p: InstructionParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val i = p.instruction
    Row(
        modifier =
            modifier
                .themedSurface(SurfaceRole.Accent)
                .clickableIf(p.onClick)
                .heightIn(min = 52.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemedIcon(i.maneuver.iconKey, t.colors.onAccent, size = 30.dp)
        Text("${Format.distance(i.distanceMeters)} >", style = t.typography.title, color = t.colors.onAccent)
    }
}

@Composable
private fun PixelActionButton(p: ActionButtonParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val primary = p.selected || p.emphasis == ButtonEmphasis.Primary
    val role =
        when {
            primary -> SurfaceRole.Accent
            p.emphasis == ButtonEmphasis.Danger -> SurfaceRole.Danger
            else -> SurfaceRole.Panel
        }
    val ink =
        when (role) {
            SurfaceRole.Accent -> t.colors.onAccent
            SurfaceRole.Danger -> t.colors.onDanger
            else -> t.colors.onPanel
        }
    val a11y = Modifier.semantics { p.contentDescription?.let { contentDescription = it } }
    Box(
        modifier =
            modifier
                .heightIn(min = 52.dp)
                .then(if (p.label == null) Modifier.size(56.dp) else Modifier)
                .themedSurface(role, shape = t.shapes.controlShape)
                .clickable(role = Role.Button, onClick = p.onClick)
                .then(a11y)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (p.label == null) {
            p.iconKey?.let { ThemedIcon(it, ink, size = 28.dp) }
        } else {
            Text("[ ${p.label.uppercase()} ]", style = t.typography.label, color = ink)
        }
    }
}
