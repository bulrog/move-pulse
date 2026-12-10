package com.movepulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movepulse.domain.MethodExample
import com.movepulse.domain.MethodExamples
import com.movepulse.domain.MAX_ACCURACY_M
import com.movepulse.domain.Thresholds
import java.util.Locale

private fun n(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v)

/** Full-screen explanation of how trips are inferred from the GPS points, with live thresholds and worked examples. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MethodScreen(onDismiss: () -> Unit) {
    val th = Thresholds()
    val examples = remember { MethodExamples.all() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(title = { Text("How detection works") }, actions = { TextButton(onClick = onDismiss) { Text("Close") } })
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Body(
                    "Trips are inferred on the phone from the GPS points it records (about one every 15–30 s while you move, " +
                        "none while the phone stays in the same place). The same rules run every time you tap “Detect trips from GPS” " +
                        "or “Re-detect from GPS”. Nothing leaves the phone. The numbers below are the values used by this version " +
                        "of the app; they are provisional and will be tuned on real outings. The result is only a proposal: " +
                        "you can always edit, split, merge or add segments by hand."
                )

                H("The steps")
                Step("1. Keep reliable points", "Points with a reported accuracy of ${n(MAX_ACCURACY_M.toDouble())} m or worse are ignored. " +
                    "The phone sometimes returns a coarse network position hundreds of metres away, which would look like a fast trip. " +
                    "An accuracy of exactly ${n(MAX_ACCURACY_M.toDouble())} m is a placeholder for such positions (on the first two days all five points with that value were spikes), so it is excluded too.")
                Step("2. Speed between points", "Distance between two consecutive points divided by the time between them. " +
                    "If two points are more than ${th.maxPointGapMs / 60_000} min apart, nothing was recorded in between (a recording gap): no speed, and a trip never spans it.")
                Step("3. Smoothing", "Each speed is replaced by the median of ${th.smoothing} neighbouring speeds, which removes isolated GPS spikes.")
                Step("4. Three classes", "Still: below ${n(th.stillKmh)} km/h. Slow: ${n(th.stillKmh)} to ${n(th.walkMaxKmh)} km/h (walking). Fast: ${n(th.walkMaxKmh)} km/h and more (running, bike, car).")
                Step("5. Runs of movement", "Consecutive intervals of the same class form a run. A burst of slow movement shorter than a minute is GPS jitter and is dropped.")
                Step("6. What does not split a trip", "A pause of up to ${th.mergeStopMs / 60_000} min between two runs of the same class (traffic light, quick errand). " +
                    "A crawl (slow) of up to ${th.mergeStopMs / 60_000} min between two fast runs (traffic jam). A longer pause, a mode change or a recording gap splits.")
                Step("7. Trim the ends of fast runs", "The smoothing can label a long stop next to a fast run as fast. " +
                    "The start and the end of a fast run are trimmed while the raw speed between two points is below ${n(th.stillKmh)} km/h, " +
                    "so a stop of several minutes before or after a drive is not counted as part of it.")
                Step("8. Filters", "A segment must last at least ${th.minSegmentMs / 60_000} min and ${n(th.minSegmentKm * 1000)} m, and its positions must spread over at least " +
                    "${n(th.minExtentM)} m (the largest distance between two of its points: a loop counts, wandering inside a house or a shop does not). " +
                    "A walk must also average at least ${n(th.walkMinMeanKmh)} km/h.")
                Step("9. Mode", "Slow runs are Walking. For fast runs the app looks at the speeds while moving (median, 90th percentile “p90”, maximum):")
                Rule("Car", "max above ${n(th.carMaxKmh)} km/h, or median above ${n(th.carMedianKmh)} km/h")
                Rule("Running", "median below ${n(th.runMedianMaxKmh)}, p90 ≤ ${n(th.runP90MaxKmh)}, max ≤ ${n(th.runMaxKmh)} km/h")
                Rule("Bike", "median ≥ ${n(th.bikeMedianMinKmh)} and p90 ≤ ${n(th.bikeP90MaxKmh)} km/h")
                Rule("Otherwise", "Car")
                Step("10. Distance", "The sum of the distances between the segment's points.")

                H("Which modes are detected")
                Body("The detection only ever picks four modes: Walking, Running, Bike and My car. They are fixed by the rules above, " +
                    "which use only the measured speeds. The modes you edit or add in ⚙ → Transport modes (and Someone else's car, trains, plane) " +
                    "are never detected: you choose them by hand in the trip's edit sheet. Editing a mode changes its CO₂ factor and its name, " +
                    "not how trips are detected: a new mode with the same speed as another one does not change anything in the detection. " +
                    "The “typical speed” of a mode is only used to estimate the distance of a trip added by hand without GPS data.")

                H("Gaps between segments")
                Body("Time between two segments is shown as “Not moving”: no trip was detected there. It does not prevent validating the day; " +
                    "tap it to add a trip by hand if you did move.")

                H("Examples")
                Body("These examples use synthetic points, but the speeds and segments are computed by the real detector. " +
                    "Thin dots: raw speed between two points. Line: smoothed speed of the reliable points. " +
                    "Dashed lines: ${n(th.stillKmh)} and ${n(th.walkMaxKmh)} km/h. Coloured bands: detected segments.")
                examples.forEach { ExampleCard(it) }

                H("Known limits")
                Body("• A car in dense traffic without any fast stretch looks like running or cycling.\n" +
                    "• A fast downhill bike ride (above ${n(th.carMaxKmh)} km/h) looks like a car.\n" +
                    "• A slow jog (under ${n(th.walkMaxKmh)} km/h) looks like walking.\n" +
                    "• A train looks like a car: change the mode by hand.\n" +
                    "• The thresholds were only validated on synthetic tracks and a few real car trips.")
                Body("The thresholds live in the code (Thresholds in AutoSegmenter.kt); this page reads them from there.")
            }
        }
    }
}

@Composable private fun H(t: String) = Text(t, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
@Composable private fun Body(t: String) = Text(t, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Step(title: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Rule(mode: String, cond: String) =
    Text("   • $mode: $cond", style = MaterialTheme.typography.bodyMedium)

@Composable
private fun ExampleCard(ex: MethodExample) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(ex.title, style = MaterialTheme.typography.titleSmall)
            Text(ex.story, style = MaterialTheme.typography.bodySmall)
            SpeedChart(ex)
            val result = if (ex.segments.isEmpty()) "Result: no segment."
            else "Result: " + ex.segments.joinToString("; ") {
                "${MethodExamples.presetName(it.presetId)}, ${km(it.distanceKm)}, ${(it.endMillis - it.startMillis) / 60_000} min"
            } + "."
            Text(result, style = MaterialTheme.typography.bodyMedium)
            Text(ex.lesson, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private const val CHART_MAX_KMH = 60.0

@Composable
private fun SpeedChart(ex: MethodExample) {
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val lineColor = MaterialTheme.colorScheme.primary
    val rawColor = MaterialTheme.colorScheme.outline
    val th = Thresholds()
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val left = 34.dp.toPx(); val right = 6.dp.toPx(); val top = 6.dp.toPx(); val bottom = 18.dp.toPx()
        val w = size.width - left - right; val h = size.height - top - bottom
        val t0 = ex.startMillis.toDouble(); val span = (ex.endMillis - ex.startMillis).toDouble().coerceAtLeast(1.0)
        fun x(t: Long) = left + ((t - t0) / span * w).toFloat()
        fun y(v: Double) = top + h - (v.coerceIn(0.0, CHART_MAX_KMH) / CHART_MAX_KMH * h).toFloat()

        // segments
        ex.segments.forEach { s ->
            val c = presetColor(s.presetId)
            val x0 = x(s.startMillis); val x1 = x(s.endMillis)
            drawRect(c.copy(alpha = 0.22f), Offset(x0, top), Size(x1 - x0, h))
            drawText(measurer, MethodExamples.presetName(s.presetId), Offset(x0 + 3.dp.toPx(), top + 1.dp.toPx()), label.copy(color = c))
        }
        // grid and thresholds
        for (v in listOf(0.0, 20.0, 40.0, 60.0)) {
            drawLine(Color.Gray.copy(alpha = 0.25f), Offset(left, y(v)), Offset(left + w, y(v)))
            drawText(measurer, n(v), Offset(2.dp.toPx(), y(v) - 6.dp.toPx()), label)
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        for (v in listOf(th.stillKmh, th.walkMaxKmh)) {
            drawLine(Color.Gray, Offset(left, y(v)), Offset(left + w, y(v)), strokeWidth = 1f, pathEffect = dash)
        }
        // raw speeds
        ex.rawProfile.forEach { s -> s.rawKmh?.let { drawCircle(rawColor, 2.2.dp.toPx(), Offset(x(s.timeMillis), y(it))) } }
        // smoothed speed of the reliable points
        val path = Path(); var started = false
        ex.usedProfile.forEach { s ->
            val v = s.smoothedKmh
            if (v == null) { started = false } else {
                val p = Offset(x(s.timeMillis), y(v))
                if (!started) { path.moveTo(p.x, p.y); started = true } else path.lineTo(p.x, p.y)
            }
        }
        drawPath(path, lineColor, style = Stroke(2.dp.toPx()))
        // axis
        drawText(measurer, "0 min", Offset(left, size.height - 14.dp.toPx()), label)
        val total = "${((ex.endMillis - ex.startMillis) / 60_000)} min  ·  km/h"
        val tw = measurer.measure(total, label).size.width
        drawText(measurer, total, Offset(left + w - tw, size.height - 14.dp.toPx()), label)
    }
}
