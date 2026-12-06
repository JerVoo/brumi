package com.ritmo.core.theme.slots

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ritmo.core.model.Format
import com.ritmo.core.model.MatrixAspect
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.ReportBadge
import com.ritmo.core.theme.components.SurfaceRole
import com.ritmo.core.theme.components.ThemedIcon
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.tokens.ReportTileStyle

/** Standard implementations of every slot, following the phone prototype. */
object DefaultSlots {
    val reportTooltip: Slot<ReportTooltipParams> = { p, m -> DefaultReportTooltip(p, m) }
    val speedSign: Slot<SpeedSignParams> = { p, m -> DefaultSpeedSign(p, m) }
    val currentSpeed: Slot<CurrentSpeedParams> = { p, m -> DefaultCurrentSpeed(p, m) }
    val instructionCompact: Slot<InstructionParams> = { p, m -> DefaultInstructionCompact(p, m) }
    val instructionBanner: Slot<InstructionParams> = { p, m -> DefaultInstructionBanner(p, m) }
    val laneGuidance: Slot<LaneGuidanceParams> = { p, m -> DefaultLaneGuidance(p, m) }
    val matrixBoard: Slot<MatrixBoardParams> = { p, m -> DefaultMatrixBoard(p, m) }
    val etaCard: Slot<EtaCardParams> = { p, m -> DefaultEtaCard(p, m) }
    val rerouteAdvice: Slot<RerouteAdviceParams> = { p, m -> DefaultRerouteAdvice(p, m) }
    val toast: Slot<ToastParams> = { p, m -> DefaultToast(p, m) }
    val actionButton: Slot<ActionButtonParams> = { p, m -> DefaultActionButton(p, m) }
    val reportTile: Slot<ReportTileParams> = { p, m -> DefaultReportTile(p, m) }
    val vehicle: Slot<VehicleParams> = { p, m -> DefaultVehicle(p, m) }
}

/** Makes a component clickable only when an action is given. */
fun Modifier.clickableIf(onClick: (() -> Unit)?): Modifier =
    if (onClick !=
        null
    ) {
        clickable(role = Role.Button, onClick = onClick)
    } else {
        this
    }

@Composable
private fun DefaultInstructionBanner(p: InstructionParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val i = p.instruction
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .themedSurface()
                .clickableIf(p.onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier
                .size(
                    58.dp,
                ).themedSurface(SurfaceRole.Accent, shape = t.shapes.controlShape, border = false, withEffect = false),
            contentAlignment = Alignment.Center,
        ) {
            ThemedIcon(i.maneuver.iconKey, t.colors.onAccent, size = 40.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(Format.distance(i.distanceMeters), style = t.typography.display, color = t.colors.onPanel)
            Text(
                t.typography.transform(i.exitNumber?.let { "Afrit $it · ${i.road}" } ?: i.road),
                style = t.typography.title,
                color = t.colors.onPanel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            i.towards?.let {
                Text(
                    "Richting $it",
                    style = t.typography.caption,
                    color = t.colors.onPanel.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            }
        }
        i.thenManeuver?.let {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("dan", style = t.typography.caption, color = t.colors.onPanel)
                ThemedIcon(it.iconKey, t.colors.onPanel, size = 26.dp)
            }
        }
    }
}

@Composable
private fun DefaultInstructionCompact(p: InstructionParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val i = p.instruction
    Row(
        modifier =
            modifier
                .themedSurface()
                .clickableIf(p.onClick)
                .heightIn(min = 52.dp)
                .padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(
                    38.dp,
                ).themedSurface(SurfaceRole.Accent, shape = t.shapes.controlShape, border = false, withEffect = false),
            contentAlignment = Alignment.Center,
        ) {
            ThemedIcon(i.maneuver.iconKey, t.colors.onAccent, size = 26.dp)
        }
        Column {
            Text(Format.distance(i.distanceMeters), style = t.typography.title, color = t.colors.onPanel)
            Text(
                t.typography.transform(i.road),
                style = t.typography.caption,
                color = t.colors.onPanel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DefaultLaneGuidance(p: LaneGuidanceParams, modifier: Modifier) {
    val t = RitmoTheme.current
    Row(
        modifier =
            modifier.themedSurface().padding(horizontal = 8.dp, vertical = 6.dp).semantics {
                contentDescription =
                    "Rijstroken"
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        p.lanes.forEach { lane ->
            val boxModifier =
                if (lane.recommended) {
                    Modifier.themedSurface(
                        SurfaceRole.Accent,
                        shape = t.shapes.badgeShape,
                        border = false,
                        withEffect = false,
                    )
                } else {
                    Modifier.alpha(0.38f)
                }
            Box(Modifier.size(width = 34.dp, height = 38.dp).then(boxModifier), contentAlignment = Alignment.Center) {
                val tint = if (lane.recommended) t.colors.onAccent else t.colors.onPanel
                lane.directions.forEach { d -> ThemedIcon(d.iconKey, tint, size = 28.dp) }
            }
        }
    }
}

@Composable
private fun DefaultSpeedSign(p: SpeedSignParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val style = t.variant.speedSign
    val fontSize = with(LocalDensity.current) { (p.size * 0.38f).toSp() }
    Box(
        modifier.size(p.size).semantics {
            contentDescription = "Maximumsnelheid ${p.limitKmh}"
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(p.size)) {
            val ring = size.minDimension * 0.1f
            drawCircle(style.fill)
            drawCircle(style.ring, radius = size.minDimension / 2 - ring / 2, style = Stroke(ring))
        }
        Text(
            "${p.limitKmh}",
            style = t.typography.number.copy(fontSize = fontSize, lineHeight = fontSize),
            color = style.text,
        )
    }
}

@Composable
private fun DefaultCurrentSpeed(p: CurrentSpeedParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val over = p.speed.isOverLimit
    val ink = if (over) t.colors.onDanger else t.colors.onPanel
    Column(
        modifier =
            modifier
                .themedSurface(if (over) SurfaceRole.Danger else SurfaceRole.Panel, shape = t.shapes.controlShape)
                .padding(horizontal = 12.dp, vertical = 5.dp)
                .semantics { contentDescription = "Huidige snelheid ${p.speed.currentKmh} kilometer per uur" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${p.speed.currentKmh}", style = t.typography.number, color = ink)
        Text("km/u", style = t.typography.caption, color = ink)
    }
}

@Composable
private fun DefaultEtaCard(p: EtaCardParams, modifier: Modifier) {
    val t = RitmoTheme.current
    Row(
        modifier = modifier.clickableIf(p.onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(Format.minutes(p.eta.remainingMinutes), style = t.typography.number, color = t.colors.positiveText)
            Text(
                "${Format.distance(p.eta.remainingMeters)} · aankomst ${p.eta.arrivalTime}",
                style = t.typography.caption,
                color = t.colors.onPanel,
            )
        }
        if (p.eta.delayMinutes > 0) {
            Text("+${p.eta.delayMinutes} min", style = t.typography.label, color = t.colors.danger)
        }
    }
}

@Composable
private fun DefaultRerouteAdvice(p: RerouteAdviceParams, modifier: Modifier) {
    val t = RitmoTheme.current
    Column(
        modifier = modifier.fillMaxWidth().themedSurface().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            t.typography.transform("${p.offer.savedMinutes} min sneller via ${p.offer.viaRoad}"),
            style = t.typography.title,
            color = t.colors.onPanel,
        )
        Text(p.offer.reason, style = t.typography.caption, color = t.colors.onPanel)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            t.slots.actionButton(ActionButtonParams("Blijven", null, p.onDismiss), Modifier.weight(1f))
            t.slots.actionButton(
                ActionButtonParams("Kies route", null, p.onAccept, ButtonEmphasis.Primary),
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DefaultToast(p: ToastParams, modifier: Modifier) {
    val t = RitmoTheme.current
    Row(
        modifier = modifier.themedSurface().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(p.message.text, style = t.typography.label, color = t.colors.onPanel, modifier = Modifier.weight(1f))
        val undo = p.message.undoLabel
        if (undo != null && p.onUndo != null) {
            Text(
                undo,
                style = t.typography.label.copy(textDecoration = TextDecoration.Underline),
                color = t.colors.onPanel,
                modifier =
                    Modifier
                        .clickable(
                            role = Role.Button,
                            onClick = p.onUndo,
                        ).padding(start = 10.dp, top = 12.dp, bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun DefaultActionButton(p: ActionButtonParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val role =
        when {
            p.selected -> SurfaceRole.Accent
            p.emphasis == ButtonEmphasis.Primary -> SurfaceRole.Accent
            p.emphasis == ButtonEmphasis.Danger -> SurfaceRole.Danger
            p.label == null -> SurfaceRole.Panel
            else -> SurfaceRole.PanelAlt
        }
    val ink =
        when (role) {
            SurfaceRole.Accent -> t.colors.onAccent
            SurfaceRole.Danger -> t.colors.onDanger
            else -> t.colors.onPanel
        }
    val a11y = Modifier.semantics { p.contentDescription?.let { contentDescription = it } }
    if (p.label == null) {
        Box(
            modifier =
                modifier
                    .size(52.dp)
                    .themedSurface(role, shape = t.shapes.controlShape)
                    .clickable(role = Role.Button, onClick = p.onClick)
                    .then(a11y),
            contentAlignment = Alignment.Center,
        ) {
            p.iconKey?.let { ThemedIcon(it, ink, size = 26.dp) }
        }
    } else {
        Row(
            modifier =
                modifier
                    .heightIn(min = 48.dp)
                    .themedSurface(role, shape = t.shapes.controlShape, withEffect = false)
                    .clickable(role = Role.Button, onClick = p.onClick)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            p.iconKey?.let { ThemedIcon(it, ink, size = 22.dp) }
            Text(t.typography.transform(p.label), style = t.typography.label, color = ink, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun DefaultReportTile(p: ReportTileParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val variant = t.variant
    val style: ReportTileStyle = variant.reportTile
    val reportColor = variant.reportColor(p.type)
    val bg = style.background.resolve(reportColor, variant.colors)
    val ink = style.content.resolve(reportColor, variant.colors)
    val borderColor = style.border.resolve(reportColor, variant.colors)
    Row(
        modifier =
            modifier
                .heightIn(min = 84.dp)
                .themedSurface(shape = t.shapes.controlShape, border = false, withEffect = false, color = bg)
                .border(t.spec.borderWidth.coerceAtLeast(2.dp), borderColor, t.shapes.controlShape)
                .clickable(role = Role.Button, onClick = p.onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ReportBadge(p.type, size = 46.dp)
        Text(
            t.typography.transform(p.type.label),
            style = t.typography.title.copy(fontFamily = t.typography.display.fontFamily),
            color = ink,
        )
    }
}

@Composable
private fun DefaultReportTooltip(p: ReportTooltipParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val dotColor = t.variant.reportColor(p.hazard.type)
    val dot: @Composable () -> Unit = {
        Canvas(Modifier.size(12.dp)) {
            drawCircle(Color.White)
            drawCircle(dotColor, radius = size.minDimension / 2 - 2.dp.toPx())
        }
    }
    val line: @Composable () -> Unit = {
        Canvas(Modifier.width(18.dp).height(3.dp)) {
            drawLine(dotColor, Offset(0f, center.y), Offset(size.width, center.y), 2.5.dp.toPx())
        }
    }
    val bubble: @Composable () -> Unit = {
        Row(
            Modifier
                .themedSurface(
                    shape = t.shapes.controlShape,
                ).padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReportBadge(p.hazard.type, size = 32.dp)
            Column {
                Text(
                    t.typography.transform(p.hazard.label),
                    style = t.typography.label,
                    color = t.colors.onPanel,
                    maxLines = 1,
                )
                Text(Format.distance(p.hazard.distanceMeters), style = t.typography.caption, color = t.colors.onPanel)
            }
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (p.pointsLeft) {
            dot()
            line()
            bubble()
        } else {
            bubble()
            line()
            dot()
        }
    }
}

@Composable
private fun DefaultVehicle(p: VehicleParams, modifier: Modifier) {
    val map = RitmoTheme.map
    Canvas(modifier.size(p.size).rotate(p.bearing).semantics { contentDescription = "Jouw positie" }) {
        val r = size.minDimension / 2
        drawCircle(map.vehicle.copy(alpha = 0.18f), r)
        drawCircle(map.vehicleInner, r * 0.62f)
        drawCircle(map.vehicle, r * 0.62f, style = Stroke(2.dp.toPx()))
        val u = r * 0.42f
        val arrow =
            Path().apply {
                moveTo(center.x, center.y - u)
                lineTo(center.x + u * 0.8f, center.y + u * 0.8f)
                lineTo(center.x, center.y + u * 0.4f)
                lineTo(center.x - u * 0.8f, center.y + u * 0.8f)
                close()
            }
        drawPath(arrow, map.vehicle)
    }
}

@Composable
private fun DefaultMatrixBoard(p: MatrixBoardParams, modifier: Modifier) {
    val t = RitmoTheme.current
    val style = t.variant.matrix
    Column(
        modifier = modifier.themedSurface().padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier
                .themedSurface(
                    shape = t.shapes.badgeShape,
                    border = false,
                    withEffect = false,
                    color = style.frame,
                ).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            p.board.aspects.forEach { aspect ->
                MatrixCell(aspect, style.cell, style.red, style.white, t.typography.number)
            }
        }
        p.board.advice?.let { Text(t.typography.transform(it), style = t.typography.label, color = t.colors.onPanel) }
    }
}

@Composable
private fun MatrixCell(aspect: MatrixAspect, cell: Color, red: Color, white: Color, numberStyle: TextStyle) {
    val fontSize = with(LocalDensity.current) { 17.dp.toSp() }
    Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(46.dp)) {
            drawRect(cell)
            val s = size.minDimension
            val w = s * 0.09f
            val c = center
            val k = s * 0.28f
            when (aspect) {
                MatrixAspect.LaneClosed -> {
                    drawLine(red, Offset(c.x - k, c.y - k), Offset(c.x + k, c.y + k), w, StrokeCap.Round)
                    drawLine(red, Offset(c.x + k, c.y - k), Offset(c.x - k, c.y + k), w, StrokeCap.Round)
                }
                MatrixAspect.MoveLeft, MatrixAspect.MoveRight -> {
                    val dir = if (aspect == MatrixAspect.MoveLeft) -1f else 1f
                    val tip = Offset(c.x + dir * k, c.y + k)
                    drawLine(white, Offset(c.x - dir * k, c.y - k), tip, w, StrokeCap.Round)
                    drawLine(white, tip, Offset(tip.x - dir * k * 0.9f, tip.y), w, StrokeCap.Round)
                    drawLine(white, tip, Offset(tip.x, tip.y - k * 0.9f), w, StrokeCap.Round)
                }
                MatrixAspect.EndOfRestrictions ->
                    drawLine(
                        white,
                        Offset(c.x - k, c.y + k),
                        Offset(c.x + k, c.y - k),
                        w,
                        StrokeCap.Round,
                    )
                is MatrixAspect.SpeedLimit -> drawCircle(red, radius = s * 0.4f, style = Stroke(w * 0.8f))
                MatrixAspect.Blank -> Unit
            }
        }
        if (aspect is MatrixAspect.SpeedLimit) {
            Text("${aspect.kmh}", style = numberStyle.copy(fontSize = fontSize, lineHeight = fontSize), color = white)
        }
    }
}
