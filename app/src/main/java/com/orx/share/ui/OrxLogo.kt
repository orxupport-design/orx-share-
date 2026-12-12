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
import androidx.compose.ui.graphics.StrokeCap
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

private const val SHIELD =
    "M0,-170 L140,-120 L140,10 C140,110 70,165 0,200 C-70,165 -140,110 -140,10 L-140,-120 Z"

/**
 * The Tabadl Web logo: a globe (the browser), the two exchange arrows (file sharing)
 * and a small gold shield with the star (ad blocking and protection). Drawn on a 1024 x 1024 grid.
 */
@Composable
fun WebLogo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val arrow = remember { PathParser().parsePathString(ARROW).toPath() }
    val shield = remember { PathParser().parsePathString(SHIELD).toPath() }
    val emerald = Brush.linearGradient(listOf(Color(0xFF0B8C6E), Color(0xFF2EE6B6)), Offset(0f, 1024f), Offset(1024f, 0f))
    val gold = Brush.linearGradient(listOf(Color(0xFFC58B2E), Color(0xFFF6D27A)), Offset(0f, 1024f), Offset(1024f, 0f))
    val ivory = Color(0xFFF6EFE0)
    val navy = Color(0xFF0B2530)

    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 1024f
        withTransform({ scale(u, u, pivot = Offset.Zero) }) {
            drawRoundRect(navy, Offset.Zero, Size(1024f, 1024f), CornerRadius(230f))
            // Globe
            val line = ivory.copy(alpha = 0.55f)
            val st = Stroke(width = 20f, cap = StrokeCap.Round)
            drawCircle(line, radius = 215f, center = Offset(512f, 512f), style = st)
            drawOval(line, Offset(420f, 297f), Size(184f, 430f), style = st)
            drawLine(line, Offset(297f, 512f), Offset(727f, 512f), strokeWidth = 20f, cap = StrokeCap.Round)
            // The two exchange arrows
            withTransform({ scale(0.78f, 0.78f, pivot = Offset(512f, 512f)) }) {
                drawPath(arrow, emerald)
                drawPath(arrow, emerald, style = Stroke(width = 18f, join = StrokeJoin.Round))
                rotate(degrees = 180f, pivot = Offset(512f, 512f)) {
                    drawPath(arrow, gold)
                    drawPath(arrow, gold, style = Stroke(width = 18f, join = StrokeJoin.Round))
                }
            }
            // Shield with the eight-point star
            withTransform({
                translate(815f, 815f)
                scale(0.5f, 0.5f, pivot = Offset.Zero)
            }) {
                drawPath(shield, Color(0xFF071824), style = Stroke(width = 60f, join = StrokeJoin.Round))
                drawPath(shield, Color(0xFF071824))
                drawPath(shield, gold)
                drawRect(navy, Offset(-38f, -48f), Size(76f, 76f))
                rotate(degrees = 45f, pivot = Offset(0f, -10f)) {
                    drawRect(navy, Offset(-38f, -48f), Size(76f, 76f))
                }
            }
        }
    }
}
