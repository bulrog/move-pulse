package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movepulse.data.LocationPoint
import com.movepulse.domain.AutoSegmenter
import com.movepulse.domain.Calculations
import com.movepulse.domain.MAX_ACCURACY_M
import com.movepulse.domain.SegmentOps
import com.movepulse.domain.Thresholds
import com.movepulse.domain.usablePoints
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.max

private const val SPEED_MAX_KMH = 60.0
private const val ACC_MAX_M = 150.0
private val GOOD = Color(0xFF2E7D32)
private val MEDIUM = Color(0xFFE0A21B)
private val BAD = Color(0xFFD32F2F)
private val hm = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

/** Draws text without width constraints: drawText(measurer, ...) crashes when the text starts near or beyond the right edge. */
private fun DrawScope.txt(m: TextMeasurer, text: String, at: Offset, style: TextStyle) {
    drawText(m.measure(text, style, softWrap = false), topLeft = at)
}

private fun accuracyColor(a: Float?) = when {
    a == null || a <= 50f -> GOOD
    a < MAX_ACCURACY_M -> MEDIUM
    else -> BAD
}

/**
 * Debug view under the timeline, on the same time axis (pinch/pan works here too):
 * speed between GPS points (raw dots, smoothed line used by the detector) and the accuracy of each point.
 */
@Composable
fun DebugCharts(vm: DayViewModel) {
    val raw = vm.rawPoints
    val profileRaw = remember(raw) { AutoSegmenter.speedProfile(raw) }
    val profileUsed = remember(raw) { AutoSegmenter.speedProfile(usablePoints(raw)) }
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val line = MaterialTheme.colorScheme.primary
    val dots = MaterialTheme.colorScheme.outline
    val th = Thresholds()
    val tSpeed = stringResource(R.string.dbg_speed_legend)
    val tIgnored = stringResource(R.string.dbg_ignored_from, MAX_ACCURACY_M.toInt())
    val tAccuracy = stringResource(R.string.dbg_accuracy)
    val gestures = Modifier.fillMaxWidth().pointerInput(Unit) {
        detectTransformGestures { centroid, pan, zoom, _ -> vm.transform(centroid.x, pan.x, zoom, size.width.toFloat()) }
    }

    Column {
        Canvas(gestures.height(96.dp)) {
            val ppm = size.width / vm.visibleMin
            fun x(t: Long) = (vm.minuteOfDay(t) - vm.viewStartMin) * ppm
            val top = 4.dp.toPx(); val h = size.height - top - 12.dp.toPx()
            fun y(v: Double) = top + h - (v.coerceIn(0.0, SPEED_MAX_KMH) / SPEED_MAX_KMH * h).toFloat()
            segmentBands(vm, ::x, top, h)
            for (v in listOf(0.0, 20.0, 40.0, 60.0)) {
                drawLine(Color.Gray.copy(alpha = 0.25f), Offset(0f, y(v)), Offset(size.width, y(v)))
                txt(measurer, "${v.toInt()}", Offset(2.dp.toPx(), y(v) - 10.dp.toPx()), label)
            }
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
            for (v in listOf(th.stillKmh, th.walkMaxKmh)) drawLine(Color.Gray, Offset(0f, y(v)), Offset(size.width, y(v)), 1f, pathEffect = dash)
            // raw speed of every stored point (including imprecise ones: red), smoothed speed of the reliable points
            profileRaw.forEach { s -> s.rawKmh?.let { drawCircle(dots.copy(alpha = 0.7f), 2.dp.toPx(), Offset(x(s.timeMillis), y(it))) } }
            val path = Path(); var started = false
            profileUsed.forEach { s ->
                val v = s.smoothedKmh
                if (v == null) started = false else {
                    val p = Offset(x(s.timeMillis), y(v))
                    if (!started) { path.moveTo(p.x, p.y); started = true } else path.lineTo(p.x, p.y)
                }
            }
            drawPath(path, line, style = Stroke(2.dp.toPx()))
            hourTicks(vm, measurer, label, ::x)
            txt(measurer, tSpeed, Offset(34.dp.toPx(), 0f), label)
        }
        Canvas(gestures.height(52.dp)) {
            val ppm = size.width / vm.visibleMin
            fun x(t: Long) = (vm.minuteOfDay(t) - vm.viewStartMin) * ppm
            val top = 4.dp.toPx(); val h = size.height - top - 2.dp.toPx()
            fun y(a: Double) = top + h - (a.coerceIn(0.0, ACC_MAX_M) / ACC_MAX_M * h).toFloat()
            segmentBands(vm, ::x, top, h)
            drawLine(BAD, Offset(0f, y(MAX_ACCURACY_M.toDouble())), Offset(size.width, y(MAX_ACCURACY_M.toDouble())), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            txt(measurer, tIgnored, Offset(2.dp.toPx(), y(MAX_ACCURACY_M.toDouble()) + 1.dp.toPx()), label.copy(color = BAD))
            raw.forEach { p -> p.accuracyMeters?.let { drawCircle(accuracyColor(it), 2.2.dp.toPx(), Offset(x(p.timestampMillis), y(it.toDouble()))) } }
            txt(measurer, tAccuracy, Offset(2.dp.toPx(), 0f), label)
        }
    }
}

private fun DrawScope.segmentBands(vm: DayViewModel, x: (Long) -> Float, top: Float, h: Float) {
    vm.segments.forEach { s ->
        val x0 = x(s.startMillis); val x1 = x(s.endMillis)
        drawRect(presetColor(s.presetId).copy(alpha = 0.2f), Offset(x0, top), Size(x1 - x0, h))
    }
}

private fun DrawScope.hourTicks(vm: DayViewModel, m: TextMeasurer, style: TextStyle, x: (Long) -> Float) {
    val first = Math.ceil(vm.viewStartMin / 60.0).toInt()
    val last = Math.floor((vm.viewStartMin + vm.visibleMin) / 60.0).toInt()
    for (hour in first..last) {
        val t = vm.millisOfMinute(hour * 60f)
        txt(m, "%02d:00".format(hour), Offset(x(t) + 2.dp.toPx(), size.height - 12.dp.toPx()), style)
    }
}

/**
 * Positions of the points inside the visible time window, relative to the first one (metres, no real coordinates).
 * Colour = accuracy; red ring = ignored by the detector. The line follows the reliable points.
 */
@Composable
fun PositionCloud(vm: DayViewModel, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val from = vm.millisOfMinute(vm.viewStartMin)
    val to = vm.millisOfMinute(vm.viewStartMin + vm.visibleMin)
    val shown = vm.rawPoints.filter { it.timestampMillis in from..to }.sortedBy { it.timestampMillis }
    val tTitle = stringResource(R.string.dbg_map_title)
    val tInfo = stringResource(R.string.dbg_map_info, hm.format(Instant.ofEpochMilli(from)), hm.format(Instant.ofEpochMilli(to)), shown.size)
    val tStart = stringResource(R.string.dbg_start)
    val tEnd = stringResource(R.string.dbg_end)
    val tIgn = stringResource(R.string.dbg_ignored)
    val tGrey = stringResource(R.string.dbg_grey_line)
    Canvas(modifier) {
        txt(measurer, tTitle, Offset(0f, 0f), label.copy(fontSize = 10.sp))
        txt(measurer, tInfo, Offset(0f, 12.dp.toPx()), label)
        if (shown.size < 2) return@Canvas
        val lat0 = shown.first().latitude; val lon0 = shown.first().longitude
        val k = 111_190.0
        val xs = shown.map { (it.longitude - lon0) * k * cos(Math.toRadians(lat0)) }
        val ys = shown.map { (it.latitude - lat0) * k }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        val span = max(max(maxX - minX, maxY - minY), 20.0)
        val pad = 8.dp.toPx(); val top = 28.dp.toPx(); val legendH = 40.dp.toPx()
        val side = minOf(size.width, size.height - top - legendH) - 2 * pad
        val scale = side / span
        fun px(i: Int) = Offset(pad + ((xs[i] - minX) * scale).toFloat(), top + pad + side - ((ys[i] - minY) * scale).toFloat())
        val path = Path(); var started = false
        shown.indices.forEach { i ->
            if ((shown[i].accuracyMeters ?: 0f) >= MAX_ACCURACY_M) return@forEach
            if (!started) { path.moveTo(px(i).x, px(i).y); started = true } else path.lineTo(px(i).x, px(i).y)
        }
        drawRect(Color.Gray.copy(alpha = 0.4f), Offset(pad / 2, top + pad / 2), Size(side + pad, side + pad), style = Stroke(1f))
        drawPath(path, Color.Gray, style = Stroke(1.dp.toPx()))
        shown.indices.forEach { i ->
            val a = shown[i].accuracyMeters
            drawCircle(accuracyColor(a), 3.dp.toPx(), px(i))
            if ((a ?: 0f) >= MAX_ACCURACY_M) drawCircle(BAD, 6.dp.toPx(), px(i), style = Stroke(1.5.dp.toPx()))
        }
        // first and last point of the period
        val first = px(0); val last = px(shown.size - 1)
        drawCircle(Color.Black, 6.dp.toPx(), first, style = Stroke(2.dp.toPx()))
        txt(measurer, tStart, first + Offset(7.dp.toPx(), -5.dp.toPx()), label.copy(color = Color.Black))
        drawCircle(Color.Black, 6.dp.toPx(), last, style = Stroke(2.dp.toPx()))
        txt(measurer, tEnd, last + Offset(7.dp.toPx(), -5.dp.toPx()), label.copy(color = Color.Black))
        // scale bar: a round number of metres
        val bar = listOf(10.0, 20.0, 50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0, 20000.0, 50000.0).lastOrNull { it * scale <= side / 2 } ?: 10.0
        val by = top + side + pad * 2 + 4.dp.toPx()
        drawLine(Color.Black, Offset(pad, by), Offset(pad + (bar * scale).toFloat(), by), 2.dp.toPx())
        txt(measurer, if (bar >= 1000) "${(bar / 1000).toInt()} km" else "${bar.toInt()} m", Offset(pad + (bar * scale).toFloat() + 4.dp.toPx(), by - 6.dp.toPx()), label)
        var lx = 0f
        listOf(GOOD to "≤50 m", MEDIUM to "<100 m", BAD to tIgn).forEach { (c, t) ->
            drawCircle(c, 3.dp.toPx(), Offset(lx + 3.dp.toPx(), by + 11.dp.toPx()))
            txt(measurer, t, Offset(lx + 9.dp.toPx(), by + 5.dp.toPx()), label)
            lx += 62.dp.toPx()
        }
        txt(measurer, tGrey, Offset(0f, by + 17.dp.toPx()), label)
    }
}
