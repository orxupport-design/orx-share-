package com.orx.share.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val ARROW =
    "M236,478 C300,360 450,285 640,295 L640,205 L880,360 L640,515 L640,430 C480,420 340,430 236,478 Z"

/**
 * The tABADL logo: two arrows swapping places (emerald one way, gold the other way)
 * around a small eight-point star, with two soft "speed" lines. Drawn on a 1024 x 1024 grid.
 */
@Composable
fun OrxLogo(size: Dp = 96.dp, modifier: Modifier = Modifier) {
    val arrow = remember { PathParser().parsePathString(ARROW).toPath() }
    val emerald = Brush.linearGradient(listOf(Color(0xFF0B8C6E), Color(0xFF2EE6B6)), Offset(0f, 1024f), Offset(1024f, 0f))
    val gold = Brush.linearGradient(listOf(Color(0xFFC58B2E), Color(0xFFF6D27A)), Offset(0f, 1024f), Offset(1024f, 0f))
    val ivory = Color(0xFFF6EFE0)

    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 1024f
        withTransform({ scale(u, u, pivot = Offset.Zero) }) {
            // The same arrow drawn twice: the second copy is turned half a circle.
            for (turn in 0..1) {
                rotate(degrees = 180f * turn, pivot = Offset(512f, 512f)) {
                    val line = if (turn == 0) Color(0xFF2EE6B6) else Color(0xFFF6D27A)
                    drawRoundRect(line.copy(alpha = 0.9f), Offset(120f, 262f), Size(150f, 30f), CornerRadius(15f))
                    drawRoundRect(line.copy(alpha = 0.5f), Offset(90f, 326f), Size(110f, 30f), CornerRadius(15f))
                    val brush = if (turn == 0) emerald else gold
                    drawPath(arrow, brush)
                    drawPath(arrow, brush, style = Stroke(width = 18f, join = StrokeJoin.Round))
                }
            }
            // Eight-point star: two squares, one turned 45 degrees.
            drawRect(ivory, Offset(486f, 486f), Size(52f, 52f))
            rotate(degrees = 45f, pivot = Offset(512f, 512f)) {
                drawRect(ivory, Offset(486f, 486f), Size(52f, 52f))
            }
        }
    }
}
