package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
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

/** Title, story and lesson (string resources) of each worked example. */
private val EXAMPLE_TEXTS = mapOf(
    "walk_stop" to Triple(R.string.example_walk_stop_title, R.string.example_walk_stop_story, R.string.example_walk_stop_lesson),
    "wander_home" to Triple(R.string.example_wander_home_title, R.string.example_wander_home_story, R.string.example_wander_home_lesson),
    "coarse_fix" to Triple(R.string.example_coarse_fix_title, R.string.example_coarse_fix_story, R.string.example_coarse_fix_lesson),
    "jog" to Triple(R.string.example_jog_title, R.string.example_jog_story, R.string.example_jog_lesson),
    "traffic_jam" to Triple(R.string.example_traffic_jam_title, R.string.example_traffic_jam_story, R.string.example_traffic_jam_lesson),
)

private fun defaultName(id: String) = com.movepulse.data.DefaultPresets.all.firstOrNull { it.id == id }?.name ?: id

private fun n(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.getDefault(), "%.1f", v)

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
                TopAppBar(title = { Text(stringResource(R.string.method_title)) }, actions = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.method_close)) } })
            },
        ) { padding ->
            Column(
                Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Body(stringResource(R.string.method_intro))

                H(stringResource(R.string.method_h_steps))
                val acc = n(MAX_ACCURACY_M.toDouble())
                Step(stringResource(R.string.step1_title), stringResource(R.string.step1_text, acc))
                Step(stringResource(R.string.step2_title), stringResource(R.string.step2_text, "${th.maxPointGapMs / 60_000}"))
                Step(stringResource(R.string.step3_title), stringResource(R.string.step3_text, "${th.smoothing}"))
                Step(stringResource(R.string.step4_title), stringResource(R.string.step4_text, n(th.stillKmh), n(th.walkMaxKmh)))
                Step(stringResource(R.string.step5_title), stringResource(R.string.step5_text))
                Step(stringResource(R.string.step6_title), stringResource(R.string.step6_text, "${th.mergeStopMs / 60_000}"))
                Step(stringResource(R.string.step7_title), stringResource(R.string.step7_text, n(th.stillKmh)))
                Step(stringResource(R.string.step8_title), stringResource(R.string.step8_text, "${th.minSegmentMs / 60_000}", n(th.minSegmentKm * 1000), n(th.minExtentM), n(th.walkMinMeanKmh)))
                Step(stringResource(R.string.step9_title), stringResource(R.string.step9_text))
                Rule(stringResource(R.string.rule_car), stringResource(R.string.rule_car_cond, n(th.carMaxKmh), n(th.carMedianKmh)))
                Rule(stringResource(R.string.rule_run), stringResource(R.string.rule_run_cond, n(th.runMedianMaxKmh), n(th.runP90MaxKmh), n(th.runMaxKmh)))
                Rule(stringResource(R.string.rule_bike), stringResource(R.string.rule_bike_cond, n(th.bikeMedianMinKmh), n(th.bikeP90MaxKmh)))
                Rule(stringResource(R.string.rule_other), stringResource(R.string.rule_other_cond))
                Step(stringResource(R.string.step10_title), stringResource(R.string.step10_text))

                H(stringResource(R.string.method_h_modes))
                Body(stringResource(R.string.method_modes_text))

                H(stringResource(R.string.method_h_gaps))
                Body(stringResource(R.string.method_gaps_text))

                H(stringResource(R.string.method_h_examples))
                Body(stringResource(R.string.method_examples_text, n(th.stillKmh), n(th.walkMaxKmh)))
                examples.forEach { ExampleCard(it) }

                H(stringResource(R.string.method_h_limits))
                Body(stringResource(R.string.method_limits_text, n(th.carMaxKmh), n(th.walkMaxKmh)))
                Body(stringResource(R.string.method_footer))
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
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val (title, story, lesson) = EXAMPLE_TEXTS.getValue(ex.id)
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(story), style = MaterialTheme.typography.bodySmall)
            SpeedChart(ex)
            val result = if (ex.segments.isEmpty()) stringResource(R.string.method_result_none)
            else stringResource(R.string.method_result, ex.segments.joinToString("; ") {
                ctx.getString(R.string.method_result_item, PresetNames.display(ctx, it.presetId, defaultName(it.presetId)), km(it.distanceKm), (it.endMillis - it.startMillis) / 60_000)
            })
            Text(result, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(lesson), style = MaterialTheme.typography.bodySmall)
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
    val tZero = stringResource(R.string.method_chart_zero)
    val tAxis = stringResource(R.string.method_chart_axis, (ex.endMillis - ex.startMillis) / 60_000)
    val names = ex.segments.associate { it.presetId to presetDisplayName(it.presetId, defaultName(it.presetId)) }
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
            drawText(measurer, names.getValue(s.presetId), Offset(x0 + 3.dp.toPx(), top + 1.dp.toPx()), label.copy(color = c))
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
        drawText(measurer, tZero, Offset(left, size.height - 14.dp.toPx()), label)
        val total = tAxis
        val tw = measurer.measure(total, label).size.width
        drawText(measurer, total, Offset(left + w - tw, size.height - 14.dp.toPx()), label)
    }
}
