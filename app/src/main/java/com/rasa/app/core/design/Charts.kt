package com.rasa.app.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rasa.app.core.common.Fa

data class ChartPoint(val label: String, val value: Double?)

@Composable
private fun rememberGrowth(key: Any): Float {
    val reduce = LocalReduceMotion.current
    val a = remember(key) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(key, reduce) { if (!reduce) a.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    return a.value
}

/** نمودار خطی تعاملی؛ مقدارهای null به‌صورت شکاف نمایش داده می‌شوند. با لمس/کشیدن مقدار هر نقطه دیده می‌شود. */
@Composable
fun LineChart(
    points: List<ChartPoint>, color: Color, modifier: Modifier = Modifier,
    height: Dp = 160.dp, target: Double? = null, unit: String = ""
) {
    val values = points.mapNotNull { it.value }
    if (values.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text("داده‌ای برای نمایش ثبت نشده", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    var lo = minOf(values.min(), target ?: values.min())
    var hi = maxOf(values.max(), target ?: values.max())
    if (hi - lo < 1e-9) { lo -= 1; hi += 1 }
    val pad = (hi - lo) * 0.1
    lo -= pad; hi += pad
    val growth = rememberGrowth(points)
    var selected by remember(points) { mutableIntStateOf(-1) }
    val grid = MaterialTheme.colorScheme.outlineVariant
    val targetColor = MaterialTheme.colorScheme.tertiary

    Column(modifier) {
        val sel = points.getOrNull(selected)
        Text(
            if (sel?.value != null) "${sel.label}: ${Fa.n(sel.value, 1)} $unit".trim()
            else "بیشترین ${Fa.n(values.max(), 1)} · کمترین ${Fa.n(values.min(), 1)} $unit".trim(),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Canvas(
            Modifier.fillMaxWidth().height(height).padding(top = 6.dp)
                .pointerInput(points) {
                    fun pick(x: Float) {
                        if (points.size <= 1) { selected = 0; return }
                        selected = ((x / size.width) * (points.size - 1)).toInt().coerceIn(0, points.size - 1)
                    }
                    detectTapGestures { pick(it.x) }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures { change, _ ->
                        if (points.size > 1) selected = ((change.position.x / size.width) * (points.size - 1)).toInt().coerceIn(0, points.size - 1)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            fun x(i: Int) = if (points.size == 1) w / 2 else w * i / (points.size - 1)
            fun y(v: Double): Float {
                val full = (h - (((v - lo) / (hi - lo)).toFloat() * h))
                return h - (h - full) * growth
            }
            for (g in 0..3) drawLine(grid, Offset(0f, h * g / 3), Offset(w, h * g / 3), strokeWidth = 1f)
            if (target != null) {
                drawLine(targetColor, Offset(0f, y(target)), Offset(w, y(target)), strokeWidth = 2f,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            }
            val path = Path()
            var pen = false
            points.forEachIndexed { i, p ->
                val v = p.value
                if (v == null) { pen = false } else {
                    if (!pen) { path.moveTo(x(i), y(v)); pen = true } else path.lineTo(x(i), y(v))
                }
            }
            drawPath(path, color, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.forEachIndexed { i, p ->
                val v = p.value ?: return@forEachIndexed
                drawCircle(color, if (i == selected) 11f else 6f, Offset(x(i), y(v)))
                if (i == selected) drawCircle(Color.White, 5f, Offset(x(i), y(v)))
            }
        }
        if (points.size >= 2) {
            Row(Modifier.fillMaxWidth()) {
                Text(points.first().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(points.last().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** نمودار میله‌ای تعاملی با انیمیشن رشد؛ [maxValue] برای مقیاس ثابت (مثلاً ۱۰۰ درصد) */
@Composable
fun BarChart(
    bars: List<ChartPoint>, color: Color, modifier: Modifier = Modifier,
    height: Dp = 140.dp, maxValue: Double? = null, unit: String = ""
) {
    val values = bars.mapNotNull { it.value }
    if (values.isEmpty()) {
        Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            Text("داده‌ای برای نمایش ثبت نشده", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    val hi = (maxValue ?: values.max()).coerceAtLeast(1e-6)
    val growth = rememberGrowth(bars)
    var selected by remember(bars) { mutableIntStateOf(-1) }
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier) {
        val sel = bars.getOrNull(selected)
        Text(
            if (sel?.value != null) "${sel.label}: ${Fa.n(sel.value, 1)} $unit".trim() else "برای دیدن مقدار، روی میله بزنید",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Canvas(
            Modifier.fillMaxWidth().height(height).padding(top = 6.dp).pointerInput(bars) {
                detectTapGestures { o -> selected = ((o.x / size.width) * bars.size).toInt().coerceIn(0, bars.size - 1) }
            }
        ) {
            val slot = size.width / bars.size
            val bw = slot * 0.6f
            bars.forEachIndexed { i, b ->
                val left = i * slot + (slot - bw) / 2
                drawRoundRect(track, Offset(left, 0f), Size(bw, size.height), CornerRadius(10f, 10f))
                val v = b.value ?: return@forEachIndexed
                val bh = (v / hi).toFloat().coerceIn(0f, 1f) * size.height * growth
                drawRoundRect(
                    if (i == selected) color else color.copy(alpha = 0.75f),
                    Offset(left, size.height - bh), Size(bw, bh), CornerRadius(10f, 10f)
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            bars.forEach {
                Text(it.label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}
