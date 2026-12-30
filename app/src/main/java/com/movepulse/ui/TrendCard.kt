package com.movepulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movepulse.R
import com.movepulse.domain.Trend
import com.movepulse.domain.TrendBar
import com.movepulse.domain.TrendGrouping
import com.movepulse.domain.TrendMetric
import com.movepulse.domain.TrendScale
import com.movepulse.domain.Trends
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

private val SHIFT_COLOR = Color(0xFF2E7D32)
private val OTHER_COLOR = Color(0xFF78909C)

private fun seriesColor(key: String) = when (key) {
    Trends.SHIFT_COUNTED -> SHIFT_COLOR
    Trends.SHIFT_OTHER -> OTHER_COLOR
    else -> presetColor(key)
}

@Composable
private fun seriesName(key: String, vm: DayViewModel) = when (key) {
    Trends.SHIFT_COUNTED -> stringResource(R.string.trend_series_shift)
    Trends.SHIFT_OTHER -> stringResource(R.string.trend_series_other)
    else -> vm.allPresets.firstOrNull { it.id == key }?.let { presetDisplayName(it.id, it.name) } ?: key
}

private fun value(v: Double, metric: TrendMetric) =
    if (metric == TrendMetric.CO2) co2(v) else String.format(Locale.getDefault(), "%.1f km", v)

private fun axisValue(v: Double, metric: TrendMetric): String = when {
    metric == TrendMetric.CO2 && v >= 1000 -> String.format(Locale.getDefault(), "%.3g kg", v / 1000)
    metric == TrendMetric.CO2 -> String.format(Locale.getDefault(), "%.0f g", v)
    v >= 10 -> String.format(Locale.getDefault(), "%.0f km", v)
    else -> String.format(Locale.getDefault(), "%.1f km", v)
}

/**
 * Trend of the CO₂ (or of the distance) per day or per month, as stacked bars split by "counted in modal shift" or by mode.
 * Tap a legend entry to hide a series (the plane, say), drag the zoom to enlarge the small bars, tap a bar for its detail.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrendCard(vm: DayViewModel, validatedOnly: Boolean) {
    var scale by remember { mutableStateOf(TrendScale.DAYS_30) }
    var metric by remember { mutableStateOf(TrendMetric.CO2) }
    var grouping by remember { mutableStateOf(TrendGrouping.SHIFT) }
    var hidden by remember { mutableStateOf(emptySet<String>()) }
    var zoom by remember { mutableStateOf(1f) }
    var relative by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Int?>(null) }
    val today = LocalDate.now()

    val trend = remember(vm.allSegments, vm.allPresets, vm.versionHistory, vm.validatedDates, validatedOnly, scale, metric, grouping) {
        Trends.build(vm.allSegments, vm.allPresets, vm.versionHistory, vm.validatedDates, validatedOnly, scale, today, metric, grouping)
    }
    val bars = trend.bars
    val visibleTotals = bars.map { it.visibleTotal(hidden) }
    val total = visibleTotals.sum()
    val autoMax = visibleTotals.maxOrNull() ?: 0.0
    val yMax = if (relative) 1.0 else Trends.niceMax(autoMax / zoom)
    // Relative: every bar is rescaled to 100 % of what it shows (hidden series left out), whatever its size.
    val drawn = if (relative) Trend(bars.map { b ->
        val t = b.visibleTotal(hidden)
        b.copy(parts = if (t > 0) b.parts.filterKeys { it !in hidden }.mapValues { it.value / t } else emptyMap())
    }, trend.series) else trend

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.trend_title), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TrendScale.DAYS_7 to R.string.trend_7d, TrendScale.DAYS_30 to R.string.trend_30d, TrendScale.MONTHS_12 to R.string.trend_12m).forEach { (s, name) ->
                    FilterChip(selected = scale == s, onClick = { scale = s; selected = null }, label = { Text(stringResource(name)) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(TrendMetric.CO2 to R.string.trend_metric_co2, TrendMetric.KM to R.string.trend_metric_km).forEach { (m, name) ->
                    FilterChip(selected = metric == m, onClick = { metric = m }, label = { Text(stringResource(name)) })
                }
                listOf(TrendGrouping.SHIFT to R.string.trend_group_shift, TrendGrouping.MODE to R.string.trend_group_mode).forEach { (g, name) ->
                    FilterChip(selected = grouping == g, onClick = { grouping = g; hidden = emptySet() }, label = { Text(stringResource(name)) })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !relative, onClick = { relative = false }, label = { Text(stringResource(R.string.trend_absolute)) })
                FilterChip(selected = relative, onClick = { relative = true }, label = { Text(stringResource(R.string.trend_relative)) })
            }

            val buckets = bars.size
            val average = if (buckets > 0) total / buckets else 0.0
            Text(
                stringResource(
                    if (scale == TrendScale.MONTHS_12) R.string.trend_summary_month else R.string.trend_summary_day,
                    value(total, metric), value(average, metric),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )

            if (total <= 0.0 && hidden.isEmpty()) {
                Text(stringResource(R.string.trend_none), style = MaterialTheme.typography.bodySmall)
            } else {
                StackedBars(drawn, hidden, yMax, metric, relative, scale, selected) { selected = if (selected == it) null else it }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.trend_zoom, String.format(Locale.getDefault(), "%.1f", zoom)), style = MaterialTheme.typography.bodySmall)
                Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..20f, enabled = !relative, modifier = Modifier.weight(1f))
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                trend.series.forEach { key ->
                    FilterChip(
                        selected = key !in hidden,
                        onClick = { hidden = if (key in hidden) hidden - key else hidden + key },
                        leadingIcon = { Box(Modifier.size(12.dp).background(seriesColor(key), CircleShape)) },
                        label = { Text(seriesName(key, vm)) },
                    )
                }
            }
            Text(stringResource(R.string.trend_hint), style = MaterialTheme.typography.bodySmall)

            selected?.let { i ->
                bars.getOrNull(i)?.let { bar -> BarDetail(bar, trend, hidden, metric, relative, scale, vm) }
            }
        }
    }
}

@Composable
private fun BarDetail(bar: TrendBar, trend: Trend, hidden: Set<String>, metric: TrendMetric, relative: Boolean, scale: TrendScale, vm: DayViewModel) {
    val title = if (scale == TrendScale.MONTHS_12) bar.start.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    else bar.start.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.trend_trips, bar.trips) + " · " + value(bar.visibleTotal(hidden), metric), style = MaterialTheme.typography.bodyMedium)
            trend.series.filter { it !in hidden }.forEach { key ->
                val v = bar.parts[key] ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(10.dp).background(seriesColor(key), CircleShape))
                    val share = bar.visibleTotal(hidden).takeIf { it > 0 }?.let { String.format(Locale.getDefault(), "%.0f %%", v / it * 100) }
                    Text(
                        "${seriesName(key, vm)} : ${value(v, metric)}" + (if (relative && share != null) " ($share)" else ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

private fun DrawScope.txt(m: TextMeasurer, text: String, at: Offset, style: TextStyle) {
    drawText(m.measure(text, style, softWrap = false), topLeft = at)
}

@Composable
private fun StackedBars(
    trend: Trend, hidden: Set<String>, yMax: Double, metric: TrendMetric, relative: Boolean, scale: TrendScale, selected: Int?, onTap: (Int) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val axis = MaterialTheme.colorScheme.outline
    val labelColor = MaterialTheme.colorScheme.onSurface
    val highlight = MaterialTheme.colorScheme.primary
    val small = TextStyle(fontSize = 10.sp, color = labelColor)
    val bars = trend.bars
    val visibleSeries = trend.series.filter { it !in hidden }
    val locale = Locale.getDefault()
    val xLabels = bars.mapIndexed { i, b ->
        when (scale) {
            TrendScale.DAYS_7 -> b.start.dayOfWeek.getDisplayName(DateTextStyle.SHORT, locale).take(3)
            TrendScale.DAYS_30 -> if ((bars.size - 1 - i) % 5 == 0) b.start.dayOfMonth.toString() else ""
            TrendScale.MONTHS_12 -> b.start.month.getDisplayName(DateTextStyle.NARROW, locale)
        }
    }
    val tops = bars.map { it.visibleTotal(hidden) }
    val clippedLabels = bars.mapIndexed { i, _ -> if (tops[i] > yMax * 1.0001) "▲ " + axisValue(tops[i], metric) else "" }
    val yLabels = listOf(0.0, yMax / 2, yMax).map { if (relative) String.format(locale, "%.0f %%", it * 100) else axisValue(it, metric) }

    Canvas(
        Modifier.fillMaxWidth().height(200.dp).pointerInput(bars.size) {
            detectTapGestures { offset ->
                val left = 56.dp.toPx()
                val slot = (size.width - left) / bars.size
                val i = ((offset.x - left) / slot).toInt()
                if (offset.x >= left && i in bars.indices) onTap(i)
            }
        },
    ) {
        val left = 56.dp.toPx()
        val top = 16.dp.toPx()
        val bottom = 18.dp.toPx()
        val plotH = size.height - top - bottom
        val slot = (size.width - left) / bars.size
        val barW = slot * 0.72f
        fun y(v: Double) = top + plotH * (1f - (v / yMax).coerceIn(0.0, 1.0).toFloat())

        listOf(0.0, yMax / 2, yMax).forEachIndexed { k, v ->
            drawLine(axis.copy(alpha = 0.35f), Offset(left, y(v)), Offset(size.width, y(v)), strokeWidth = 1f)
            txt(measurer, yLabels[k], Offset(0f, y(v) - 7.dp.toPx()), small)
        }
        bars.forEachIndexed { i, bar ->
            val x = left + slot * i + (slot - barW) / 2
            var acc = 0.0
            for (key in visibleSeries) {
                val v = bar.parts[key] ?: continue
                if (v <= 0.0) continue
                val y0 = y(acc)
                val y1 = y(acc + v)
                if (y0 - y1 >= 0.5f) drawRect(seriesColor(key), Offset(x, y1), Size(barW, y0 - y1))
                acc += v
            }
            if (selected == i) drawRect(highlight, Offset(x - 2f, top), Size(barW + 4f, plotH), style = Stroke(width = 2f))
            if (clippedLabels[i].isNotEmpty()) {
                val layout = measurer.measure(clippedLabels[i], small, softWrap = false)
                val lx = (x + barW / 2 - layout.size.width / 2).coerceIn(left, size.width - layout.size.width)
                drawText(layout, topLeft = Offset(lx, 0f))
            }
            if (xLabels[i].isNotEmpty()) {
                val layout = measurer.measure(xLabels[i], small, softWrap = false)
                drawText(layout, topLeft = Offset(x + barW / 2 - layout.size.width / 2, size.height - bottom + 3.dp.toPx()))
            }
        }
    }
}
