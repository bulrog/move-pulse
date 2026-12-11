package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movepulse.domain.SegmentOps
import kotlin.math.ceil

private val HANDLE_AREA = 46.dp
private val BLOCK_HEIGHT = 96.dp

@Composable
fun TimelineView(vm: DayViewModel, onSelect: (Long) -> Unit) {
    if (!vm.debug) { TimelineMain(vm, onSelect, Modifier.fillMaxSize()); return }
    Row(Modifier.fillMaxSize()) {
        TimelineMain(vm, onSelect, Modifier.weight(1f).fillMaxHeight(), debugCharts = true)
        PositionCloud(vm, Modifier.width(210.dp).fillMaxHeight().padding(end = 8.dp, top = 4.dp, bottom = 4.dp))
    }
}

@Composable
private fun TimelineMain(vm: DayViewModel, onSelect: (Long) -> Unit, modifier: Modifier, debugCharts: Boolean = false) {
    val segments = vm.segments
    Column(modifier.padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.tl_total, km(vm.summary.totalKm), co2(vm.summary.totalCo2Grams)) + if (vm.isValidated) " ✓" else "", style = MaterialTheme.typography.titleSmall)
            vm.presets.forEach {
                Box(Modifier.size(10.dp).clip(CircleShape).background(presetColor(it.id)))
                Text(it.displayName(), style = MaterialTheme.typography.bodySmall)
            }
            if (segments.any { it.comment != null }) Text(stringResource(R.string.tl_comment_legend), style = MaterialTheme.typography.bodySmall)
            if (segments.any { vm.excludedFromShift(it) }) {
                HatchSwatch(MaterialTheme.colorScheme.outline, Color.White.copy(alpha = 0.7f))
                Text(stringResource(R.string.tl_not_counted), style = MaterialTheme.typography.bodySmall)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val widthPx = constraints.maxWidth.toFloat()
            val ppm = widthPx / vm.visibleMin // pixels per minute
            val density = LocalDensity.current
            fun pxToDp(px: Float) = with(density) { px.toDp() }
            val xOf = { millis: Long -> (vm.minuteOfDay(millis) - vm.viewStartMin) * ppm }
            // x of every handle; a handle hides its time label when another one is just on its left
            val handleXs = buildList {
                segments.forEachIndexed { i, seg ->
                    if (i < segments.size - 1 && SegmentOps.isContiguous(segments, i)) add(xOf(seg.endMillis))
                    if (vm.isFreeEdge(i, false)) add(xOf(seg.startMillis))
                    if (vm.isFreeEdge(i, true)) add(xOf(seg.endMillis))
                }
            }
            val labelGap = with(density) { 44.dp.toPx() }
            val showLabel = { x: Float -> handleXs.none { it < x - 0.5f && x - it < labelGap } }

            Box(
                Modifier.fillMaxSize().clipToBounds()
                    .pointerInput(widthPx, ppm) {
                        detectTapGestures { pos -> vm.createAt(vm.viewStartMin + pos.x / ppm) }
                    }
                    .pointerInput(widthPx) {
                        detectTransformGestures { centroid, pan, zoom, _ -> vm.transform(centroid.x, pan.x, zoom, widthPx) }
                    },
            ) {
                Axis(vm, ppm)

                segments.forEachIndexed { i, seg ->
                    val x = xOf(seg.startMillis)
                    val w = (seg.endMillis - seg.startMillis) / SegmentOps.MINUTE * ppm
                    if (x + w >= 0 && x <= widthPx) {
                        val color = presetColor(seg.presetId)
                        Box(
                            Modifier.offset(x = pxToDp(x), y = HANDLE_AREA).width(pxToDp(w)).height(BLOCK_HEIGHT)
                                .padding(horizontal = 1.dp).clip(RoundedCornerShape(6.dp)).background(color)
                                .hatched(vm.excludedFromShift(seg), onPresetColor(color).copy(alpha = 0.45f))
                                .clickable { onSelect(seg.id) },
                        ) {
                            if (seg.comment != null) Text(
                                "✎", color = onPresetColor(color), fontSize = 12.sp,
                                modifier = Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 4.dp),
                            )
                            if (pxToDp(w) > 56.dp) Column(Modifier.padding(4.dp)) {
                                val fg = onPresetColor(color)
                                Text(vm.preset(seg.presetId).displayName(), color = fg, fontSize = 11.sp, maxLines = 1)
                                Text(km(seg.distanceKm), color = fg, fontSize = 11.sp, maxLines = 1)
                                if (vm.excludedFromShift(seg)) Text(stringResource(R.string.tl_not_in_shift), color = fg, fontSize = 10.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    val next = segments.getOrNull(i + 1)
                    if (next != null && next.startMillis > seg.endMillis) {
                        val gx = xOf(seg.endMillis)
                        val gw = (next.startMillis - seg.endMillis) / SegmentOps.MINUTE * ppm
                        Box(
                            Modifier.offset(x = pxToDp(gx), y = HANDLE_AREA).width(pxToDp(gw)).height(BLOCK_HEIGHT)
                                .padding(horizontal = 1.dp).clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (pxToDp(gw) > 40.dp) Text(
                                stringResource(R.string.tl_not_moving), fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                for (i in 0 until segments.size - 1) {
                    if (SegmentOps.isContiguous(segments, i)) {
                        Handle(
                            key = i, xPx = xOf(segments[i].endMillis), ppm = ppm, pxToDp = ::pxToDp,
                            millis = segments[i].endMillis, showLabel = showLabel(xOf(segments[i].endMillis)),
                            current = { vm.segments[i].endMillis },
                            limits = { vm.segments[i].startMillis + SegmentOps.MINUTE to vm.segments[i + 1].endMillis - SegmentOps.MINUTE },
                            onMove = { vm.moveBoundary(i, it) },
                        )
                    }
                }
                // Same handle for the edges that touch a no-data zone: it resizes the segment into it.
                segments.forEachIndexed { i, seg ->
                    for (isEnd in listOf(false, true)) {
                        if (!vm.isFreeEdge(i, isEnd)) continue
                        val m = if (isEnd) seg.endMillis else seg.startMillis
                        Handle(
                            key = "e$i$isEnd", xPx = xOf(m), ppm = ppm, pxToDp = ::pxToDp, millis = m, showLabel = showLabel(xOf(m)),
                            current = { vm.segments[i].let { if (isEnd) it.endMillis else it.startMillis } },
                            limits = { vm.edgeLimits(i, isEnd) },
                            onMove = { vm.moveEdge(i, isEnd, it) },
                        )
                    }
                }
            }
        }
        if (debugCharts) DebugCharts(vm)
    }
}

/** Draggable handle on the boundary between two contiguous segments. */
@Composable
private fun Handle(
    key: Any, xPx: Float, ppm: Float, pxToDp: (Float) -> androidx.compose.ui.unit.Dp,
    millis: Long, showLabel: Boolean,
    current: () -> Long, limits: () -> Pair<Long, Long>, onMove: (Long) -> Unit,
) {
    val currentPpm by rememberUpdatedState(ppm)
    val primary = MaterialTheme.colorScheme.primary
    Column(
        Modifier.offset(x = pxToDp(xPx) - 24.dp, y = 0.dp).width(48.dp).height(HANDLE_AREA)
            .pointerInput(key) {
                var acc = 0.0
                detectDragGestures(
                    onDragStart = { acc = current().toDouble() },
                    onDrag = { change, drag ->
                        change.consume()
                        val (lo, hi) = limits()
                        acc = (acc + drag.x / currentPpm * SegmentOps.MINUTE).coerceIn(lo.toDouble(), hi.toDouble())
                        onMove(acc.toLong())
                    },
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (showLabel) fmt(millis) else "", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface)
        Box(
            Modifier.size(22.dp).clip(CircleShape)
                .background(primary),
        )
    }
}

@Composable
private fun Axis(vm: DayViewModel, ppm: Float) {
    val measurer = rememberTextMeasurer()
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current
    val top = with(density) { HANDLE_AREA.toPx() }
    val bottom = with(density) { (HANDLE_AREA + BLOCK_HEIGHT).toPx() }
    val labelW = with(density) { 60.dp.toPx() }
    val labelH = with(density) { 20.dp.toPx() }
    Canvas(Modifier.fillMaxSize()) {
        val step = vm.axisStep()
        var t = ceil(vm.viewStartMin / step) * step
        while (t <= vm.viewStartMin + vm.visibleMin) {
            val x = (t - vm.viewStartMin) * ppm
            drawLine(lineColor, Offset(x, top), Offset(x, bottom + 6f))
            val label = "%02d:%02d".format(t.toInt() / 60, t.toInt() % 60)
            drawText(
                measurer, label, Offset(x + 3f, bottom + 6f), TextStyle(color = textColor, fontSize = 11.sp),
                overflow = TextOverflow.Visible, softWrap = false,
                size = Size(labelW, labelH), // fixed size: avoids negative constraints near the right edge
            )
            t += step
        }
    }
}
