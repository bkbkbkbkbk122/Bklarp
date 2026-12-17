package com.baryal.invention.ui.components

import android.text.format.DateUtils
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.baryal.invention.ui.theme.LocalGlass

/** Changes every time the app comes back to the foreground (e.g. after granting a permission). */
@Composable
fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    return tick
}

fun timeAgo(time: Long): String =
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

/** Glowing status ring; spins while [busy]. */
@Composable
fun StatusRing(color: Color, icon: ImageVector, busy: Boolean, fraction: Float? = null, size: Dp = 96.dp) {
    val g = LocalGlass.current
    val spin = rememberInfiniteTransition(label = "ring")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "angle")
    val sweep by animateFloatAsState(if (busy) (fraction ?: 0.3f) * 360f else 360f, label = "sweep")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = g.chip, startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke),
            )
            rotate(if (busy && fraction == null) angle else -90f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(color.copy(alpha = 0.35f), color, color)),
                    startAngle = 0f, sweepAngle = if (busy && fraction == null) 110f else sweep, useCenter = false,
                    topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            drawCircle(
                brush = Brush.radialGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)),
                radius = this.size.minDimension * 0.42f,
            )
        }
        Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.4f))
    }
}

/** Simple smooth line chart for the FPS history. */
@Composable
fun LineChart(values: List<Float>, color: Color, maxValue: Float, modifier: Modifier = Modifier) {
    val g = LocalGlass.current
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // grid lines
        for (i in 1..3) {
            val y = h * i / 4f
            drawLine(g.chip, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }
        if (values.size < 2) return@Canvas
        val step = w / (60 - 1).toFloat()
        val startX = w - step * (values.size - 1)
        val path = androidx.compose.ui.graphics.Path()
        val fillPath = androidx.compose.ui.graphics.Path()
        values.forEachIndexed { i, v ->
            val x = startX + i * step
            val y = h - (v / maxValue).coerceIn(0f, 1f) * h
            if (i == 0) {
                path.moveTo(x, y); fillPath.moveTo(x, h); fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y); fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(startX + (values.size - 1) * step, h)
        fillPath.close()
        drawPath(fillPath, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}
