package com.ritmo.core.map

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.tokens.MapPalette

/** What the placeholder map shows. */
enum class PlaceholderScene { City, Motorway }

/**
 * Stylised map drawn in the theme's map palette. Stands in for the MapLibre map until phase 2,
 * so screens, themes and screenshot tests can be built now. Draws in a 1000 x 1000 world that is
 * scaled to fill the available space.
 */
@Composable
fun PlaceholderMap(
    modifier: Modifier = Modifier,
    scene: PlaceholderScene = PlaceholderScene.City,
    showRoute: Boolean = false,
    showTraffic: Boolean = false,
    zoom: Float = 1f,
) {
    val palette = RitmoTheme.map
    Canvas(modifier.semantics { contentDescription = "Kaart" }) {
        drawRect(palette.land)
        val s = minOf(size.width, size.height) / WORLD * 1.4f * zoom
        withTransform({
            translate(size.width / 2, size.height / 2)
            scale(s, s, pivot = Offset.Zero)
            translate(-WORLD / 2, -WORLD / 2)
        }) {
            when (scene) {
                PlaceholderScene.City -> drawCity(palette, showRoute, showTraffic)
                PlaceholderScene.Motorway -> drawMotorway(palette, showRoute, showTraffic)
            }
        }
    }
}

private const val WORLD = 1000f

private fun DrawScope.drawCity(p: MapPalette, showRoute: Boolean, showTraffic: Boolean) {
    // Fields, parks and water.
    drawRect(p.field, Offset(0f, 0f), Size(320f, 260f))
    drawRect(p.park, Offset(640f, 80f), Size(260f, 180f))
    drawOval(p.water, Offset(80f, 640f), Size(300f, 180f))
    drawRect(p.water, Offset(0f, 860f), Size(1000f, 60f))
    repeat(14) { i -> drawCircle(p.tree, 14f, Offset(660f + (i % 7) * 34f, 110f + (i / 7) * 90f)) }
    // Building blocks.
    for (bx in 0..4) {
        for (by in 0..3) {
            val x = 360f + bx * 120f
            val y = 320f + by * 120f
            if (x < 1000f) drawRoundRect(p.block, Offset(x + 14f, y + 14f), Size(92f, 92f), CornerRadius(6f))
        }
    }
    // Minor street grid.
    for (i in 0..5) {
        val c = 350f + i * 120f
        drawLine(p.minorRoad, Offset(c, 300f), Offset(c, 820f), 14f)
        drawLine(p.minorRoad, Offset(340f, c - 30f), Offset(1000f, c - 30f), 14f)
    }
    // Major roads.
    drawLine(p.majorRoad, Offset(-20f, 300f), Offset(1020f, 300f), 26f)
    drawLine(p.majorRoad, Offset(340f, -20f), Offset(340f, 1020f), 26f)
    // Motorway along the top.
    drawMotorwaySegment(p, Offset(-20f, 40f), Offset(1020f, 40f), lanes = 3)
    if (showTraffic) {
        drawLine(p.busy, Offset(400f, 300f), Offset(700f, 300f), 10f, StrokeCap.Round)
        drawLine(p.jam, Offset(700f, 300f), Offset(980f, 300f), 10f, StrokeCap.Round)
    }
    if (showRoute) {
        val route =
            Path().apply {
                moveTo(500f, 1020f)
                lineTo(470f, 740f)
                lineTo(470f, 560f)
                lineTo(340f, 560f)
                lineTo(340f, 300f)
                lineTo(820f, 300f)
            }
        drawPath(route, p.route.copy(alpha = 0.35f), style = Stroke(30f, cap = StrokeCap.Round))
        drawPath(route, p.route, style = Stroke(16f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawMotorway(p: MapPalette, showRoute: Boolean, showTraffic: Boolean) {
    drawRect(p.field, Offset(0f, 0f), Size(360f, 1000f))
    drawRect(p.park, Offset(700f, 0f), Size(300f, 420f))
    drawRect(p.water, Offset(760f, 560f), Size(240f, 440f))
    repeat(10) { i -> drawCircle(p.tree, 16f, Offset(80f + (i % 3) * 70f, 120f + i * 80f)) }
    // Exit ramp to the right.
    val exit =
        Path().apply {
            moveTo(600f, 640f)
            cubicTo(640f, 520f, 700f, 420f, 1020f, 300f)
        }
    drawPath(exit, p.motorwayEdge, style = Stroke(44f))
    drawPath(exit, p.motorway, style = Stroke(36f))
    drawMotorwaySegment(p, Offset(500f, 1020f), Offset(500f, -20f), lanes = 4)
    // Gantry with matrix signs.
    drawRect(p.gantry, Offset(380f, 380f), Size(240f, 10f))
    if (showTraffic) drawLine(p.busy, Offset(560f, 220f), Offset(560f, -20f), 12f, StrokeCap.Round)
    if (showRoute) {
        val route =
            Path().apply {
                moveTo(560f, 1020f)
                lineTo(560f, 700f)
                cubicTo(580f, 600f, 640f, 500f, 700f, 450f)
                cubicTo(780f, 380f, 900f, 330f, 1020f, 300f)
            }
        drawPath(route, p.route, style = Stroke(14f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawMotorwaySegment(p: MapPalette, from: Offset, to: Offset, lanes: Int) {
    val laneWidth = 40f
    val width = laneWidth * lanes * 2 + 30f
    drawLine(p.motorwayEdge, from, to, width + 10f)
    drawLine(p.motorway, from, to, width)
    drawLine(p.median, from, to, 22f)
    val dir = (to - from).let { it / it.getDistance() }
    val normal = Offset(-dir.y, dir.x)
    val dash = PathEffect.dashPathEffect(floatArrayOf(28f, 26f))
    for (side in listOf(-1f, 1f)) {
        for (i in 1 until lanes) {
            val o = normal * (side * (15f + laneWidth * i))
            drawLine(p.laneMarking, from + o, to + o, 3f, pathEffect = dash)
        }
    }
}
