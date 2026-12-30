package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.movepulse.domain.Calculations
import com.movepulse.domain.PeriodSummaries
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Switch
import com.movepulse.domain.SegmentOps
import java.util.Locale

/** Edit sheet shared by the list and timeline views. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SegmentSheet(vm: DayViewModel, segmentId: Long, onDismiss: () -> Unit) {
    val index = vm.segments.indexOfFirst { it.id == segmentId }
    if (index < 0) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val seg = vm.segments[index]
    val preset = vm.preset(seg.presetId)
    val minutes = (seg.endMillis - seg.startMillis) / SegmentOps.MINUTE
    val speed = Calculations.averageSpeedKmh(seg.distanceKm, seg.startMillis, seg.endMillis)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            var editing by remember(seg.id) { mutableStateOf<Boolean?>(null) } // null = none, false = start, true = end
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { editing = false }) { Text(stringResource(R.string.sheet_start, fmt(seg.startMillis))) }
                OutlinedButton(onClick = { editing = true }) { Text(stringResource(R.string.sheet_end, fmt(seg.endMillis))) }
                if (seg.manual) Text(stringResource(R.string.manual_suffix), style = MaterialTheme.typography.bodySmall)
            }
            editing?.let { isEnd ->
                val (lo, hi) = vm.timeLimits(index, isEnd)
                TimeSliderDialog(
                    vm = vm, title = stringResource(if (isEnd) R.string.sheet_end_time else R.string.sheet_start_time),
                    current = if (isEnd) seg.endMillis else seg.startMillis, lo = lo, hi = hi,
                    shared = !vm.isFreeEdge(index, isEnd),
                    onApply = { vm.setTime(index, isEnd, it); editing = null },
                    onDismiss = { editing = null },
                )
            }
            Text(stringResource(R.string.card_line, km(seg.distanceKm), minutes, String.format(Locale.getDefault(), "%.1f", speed)))
            Text("CO₂ ${co2(vm.segmentCo2(seg))}", style = MaterialTheme.typography.bodyMedium)
            if (seg.manual || vm.gpsDistanceKm(seg.startMillis, seg.endMillis) == null) {
                var text by remember(seg.id) { mutableStateOf(String.format(Locale.getDefault(), "%.1f", seg.distanceKm)) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { t ->
                            text = t
                            t.replace(',', '.').toDoubleOrNull()?.let { vm.setDistance(seg.id, it) }
                        },
                        label = { Text(stringResource(R.string.sheet_distance_nogps)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        val est = vm.estimateKm(seg.presetId, seg.startMillis, seg.endMillis)
                        text = String.format(Locale.getDefault(), "%.1f", est)
                        vm.setDistance(seg.id, est)
                    }) { Text(stringResource(R.string.sheet_estimate)) }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.presets.forEach { p ->
                    FilterChip(selected = p.id == seg.presetId, onClick = { vm.setPreset(seg.id, p.id) }, label = { Text(p.displayName()) })
                }
            }
            if (preset.usesPassengers) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.field_passengers))
                    OutlinedButton(onClick = { vm.setPassengers(seg.id, seg.passengers - 1) }, enabled = seg.passengers > 1) { Text("−") }
                    Text("${seg.passengers}", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { vm.setPassengers(seg.id, seg.passengers + 1) }) { Text("+") }
                }
            }
            if (PeriodSummaries.replacesCar(preset, vm.preset(PeriodSummaries.CAR_PRESET))) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.sheet_count_shift))
                        Text(stringResource(R.string.sheet_count_shift_help), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = PeriodSummaries.counts(seg, preset, vm.preset(PeriodSummaries.CAR_PRESET)), onCheckedChange = { vm.setCountsAsModalShift(seg.id, it) })
                }
            }
            var note by remember(seg.id) { mutableStateOf(seg.comment ?: "") }
            OutlinedTextField(
                value = note,
                onValueChange = { t -> note = t.take(DayViewModel.MAX_COMMENT); vm.setComment(seg.id, note) },
                label = { Text(stringResource(R.string.sheet_comment)) },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { vm.split(index) }, enabled = minutes >= 2) { Text(stringResource(R.string.sheet_split)) }
                TextButton(onClick = { vm.mergeWithNext(index) }, enabled = SegmentOps.isContiguous(vm.segments, index)) { Text(stringResource(R.string.sheet_merge)) }
                TextButton(onClick = { vm.delete(seg.id) }) { Text(stringResource(R.string.action_delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
            }
        }
    }
}

/** Moves a start/end time with a slider; nothing changes until Apply. */
@Composable
private fun TimeSliderDialog(
    vm: DayViewModel, title: String, current: Long, lo: Long, hi: Long, shared: Boolean,
    onApply: (Long) -> Unit, onDismiss: () -> Unit,
) {
    val min = vm.minuteOfDay(lo).let { Math.ceil(it.toDouble()).toInt() }
    val max = vm.minuteOfDay(hi).let { Math.floor(it.toDouble()).toInt() }
    val start = Math.round(vm.minuteOfDay(current)).coerceIn(min, max.coerceAtLeast(min))
    var minute by remember { mutableStateOf(start) }
    // The slider covers one hour either side of the current time so that one minute stays easy to hit.
    val sMin = maxOf(min, start - 60)
    val sMax = minOf(max, start + 60)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(fmt(vm.millisOfMinute(minute.toFloat())), style = MaterialTheme.typography.headlineMedium)
                if (max > min) {
                    androidx.compose.material3.Slider(
                        value = minute.toFloat().coerceIn(sMin.toFloat(), sMax.toFloat()),
                        onValueChange = { minute = Math.round(it) },
                        valueRange = sMin.toFloat()..sMax.toFloat(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { minute = (minute - 1).coerceAtLeast(min) }, enabled = minute > min) { Text(stringResource(R.string.time_minus_1)) }
                        OutlinedButton(onClick = { minute = (minute + 1).coerceAtMost(max) }, enabled = minute < max) { Text(stringResource(R.string.time_plus_1)) }
                    }
                    Text(stringResource(R.string.time_ranges, fmt(vm.millisOfMinute(sMin.toFloat())), fmt(vm.millisOfMinute(sMax.toFloat())), fmt(vm.millisOfMinute(min.toFloat())), fmt(vm.millisOfMinute(max.toFloat()))), style = MaterialTheme.typography.bodySmall)
                } else Text(stringResource(R.string.time_cannot_move), style = MaterialTheme.typography.bodySmall)
                if (shared) Text(stringResource(R.string.time_shared), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onApply(vm.millisOfMinute(minute.toFloat())) }, enabled = max > min) { Text(stringResource(R.string.action_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
