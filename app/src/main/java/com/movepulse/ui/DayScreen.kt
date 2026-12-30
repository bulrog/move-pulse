package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.material3.IconButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.movepulse.data.TripSegment
import com.movepulse.domain.Calculations
import com.movepulse.domain.DayIssue
import com.movepulse.domain.SegmentOps
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
internal fun fmt(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFmt)

private fun toMillis(date: LocalDate, time: LocalTime): Long =
    date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun toLocalTime(millis: Long): LocalTime =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime().withSecond(0).withNano(0)

internal fun co2(grams: Double) =
    if (grams >= 1000) String.format(Locale.getDefault(), "%.2f kg", grams / 1000) else String.format(Locale.getDefault(), "%.0f g", grams)

@Composable
internal fun issueText(i: DayIssue) = when (i) {
    is DayIssue.Overlap -> stringResource(R.string.issue_overlap, i.firstIndex + 1, i.firstIndex + 2)
    is DayIssue.ZeroDistance -> stringResource(R.string.issue_zero_distance)
    DayIssue.Empty -> stringResource(R.string.issue_empty)
}

@Composable
private fun SummaryCard(vm: DayViewModel) {
    val s = vm.summary
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.day_total, km(s.totalKm), co2(s.totalCo2Grams)), style = MaterialTheme.typography.titleMedium)
            s.byPreset.forEach {
                Text(stringResource(R.string.mode_line, it.preset.displayName(), km(it.km), it.minutes, co2(it.co2Grams)), style = MaterialTheme.typography.bodySmall)
            }
            s.issues.forEach {
                Text("⚠ ${issueText(it)}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (vm.isValidated) {
                Text(stringResource(R.string.day_validated), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            } else {
                Button(onClick = { vm.validateDay() }, enabled = s.isValid) { Text(stringResource(R.string.validate_day)) }
            }
        }
    }
}

internal fun km(v: Double) = String.format(Locale.getDefault(), "%.1f km", v)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(vm: DayViewModel, modifier: Modifier = Modifier) {
    if (!vm.loaded) return
    var showAdd by remember { mutableStateOf(false) }
    var showDays by remember { mutableStateOf(false) }
    var showMethod by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmRedetect by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var addPrefill by remember { mutableStateOf<Pair<Long, Long>?>(null) }

    val activity = LocalContext.current as? Activity
    DisposableEffect(vm.mode) {
        activity?.requestedOrientation = if (vm.mode == ViewMode.TIMELINE) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        // Leaving the Entry tab: the other tabs are portrait.
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
    }
    val context = LocalContext.current
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun toast(res: Int, vararg args: Any) = toast(context.getString(res, *args))

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(modifier = Modifier.tourTarget("add"), onClick = { addPrefill = null; showAdd = true }) { Text("➕") }
                    IconButton(modifier = Modifier.tourTarget("view"), onClick = {
                        vm.mode = if (vm.mode == ViewMode.LIST) ViewMode.TIMELINE else ViewMode.LIST
                    }) { Text(if (vm.mode == ViewMode.LIST) "🕒" else "📋") }
                    if (vm.mode == ViewMode.TIMELINE) IconButton(onClick = { vm.debug = !vm.debug }) { Text(if (vm.debug) "🐞✓" else "🐞") }
                    IconButton(modifier = Modifier.tourTarget("refresh"), onClick = {
                        vm.recomputeFromGps { n -> if (n > 0) toast(R.string.toast_segments_added, n) else toast(R.string.toast_no_new_trip) }
                    }) { Text("🔄") }
                    IconButton(modifier = Modifier.tourTarget("help"), onClick = { showMethod = true }) { Text("❓") }
                    Box {
                        IconButton(onClick = { menu = true }) { Text("⋮") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_redetect)) }, onClick = { menu = false; confirmRedetect = true })
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_reset_day), color = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmReset = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            DayNavigator(vm) { showDays = true }
            Box(Modifier.weight(1f)) {
                when (vm.mode) {
                    ViewMode.LIST -> ListView(vm, onAddGap = { st, en -> addPrefill = st to en; showAdd = true })
                    ViewMode.TIMELINE -> TimelineView(vm, onSelect = { vm.selectedId = it })
                }
            }
        }
    }
    vm.selectedId?.let { SegmentSheet(vm, it) { vm.selectedId = null } }
    if (showDays) DayListDialog(vm) { showDays = false }
    if (showMethod) MethodScreen { showMethod = false }
    if (confirmRedetect) AlertDialog(
        onDismissRequest = { confirmRedetect = false },
        title = { Text(stringResource(R.string.redetect_title)) },
        text = { Text(stringResource(R.string.redetect_text)) },
        confirmButton = {
            TextButton(onClick = {
                confirmRedetect = false
                vm.redetectFromGps { n -> toast(R.string.toast_detected, n) }
            }) { Text(stringResource(R.string.action_replace)) }
        },
        dismissButton = { TextButton(onClick = { confirmRedetect = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text(stringResource(R.string.reset_title)) },
        text = { Text(stringResource(R.string.reset_text)) },
        confirmButton = { TextButton(onClick = { vm.resetDay(); confirmReset = false; toast(R.string.toast_day_reset) }) { Text(stringResource(R.string.action_delete)) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (showAdd) AddSegmentDialog(vm, addPrefill) { showAdd = false }
}

@Composable
private fun ListView(vm: DayViewModel, onAddGap: (Long, Long) -> Unit) {
    val segments = vm.segments
    LazyColumn(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { SummaryCard(vm) }
        itemsIndexed(segments, key = { _, s -> s.id }) { i, seg ->
            Column {
                Box(if (i == 0) Modifier.tourTarget("card") else Modifier) { SegmentCard(vm, seg) }
                val next = segments.getOrNull(i + 1)
                if (next != null && !SegmentOps.isContiguous(segments, i)) {
                    TextButton(onClick = { onAddGap(seg.endMillis, next.startMillis) }) {
                        Text(
                            stringResource(R.string.gap_row, fmt(seg.endMillis), fmt(next.startMillis)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentCard(vm: DayViewModel, seg: TripSegment) {
    val minutes = (seg.endMillis - seg.startMillis) / SegmentOps.MINUTE
    val speed = Calculations.averageSpeedKmh(seg.distanceKm, seg.startMillis, seg.endMillis)
    val excluded = vm.excludedFromShift(seg)
    Card(
        Modifier.fillMaxWidth().hatched(excluded, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
            .clickable { vm.selectedId = seg.id },
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("${fmt(seg.startMillis)} – ${fmt(seg.endMillis)}  ·  ${vm.preset(seg.presetId).displayName()}" +
                if (seg.manual) "  " + stringResource(R.string.manual_suffix) else "", style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.card_line, km(seg.distanceKm), minutes, String.format(Locale.getDefault(), "%.1f", speed)))
            Text("CO₂ ${co2(vm.segmentCo2(seg))}" +
                if (vm.preset(seg.presetId).usesPassengers && vm.preset(seg.presetId).perVehicle) "  ·  " + stringResource(R.string.card_passengers, seg.passengers) else "",
                style = MaterialTheme.typography.bodySmall)
            seg.comment?.let { Text("“$it”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic) }
            if (excluded) Text(stringResource(R.string.excluded_shift), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AddSegmentDialog(vm: DayViewModel, prefill: Pair<Long, Long>?, onDismiss: () -> Unit) {
    val gap = remember { prefill ?: vm.firstGap() }
    // The previous trip usually ends at a time with seconds: round the start UP to the next minute (and the end down,
    // as toLocalTime does), otherwise the prefilled range overlaps the neighbours by a few seconds.
    var startTime by remember { mutableStateOf(gap?.let { toLocalTime((it.first + 59_999) / 60_000 * 60_000) } ?: LocalTime.of(12, 0)) }
    var endTime by remember { mutableStateOf(gap?.let { toLocalTime(it.second) } ?: LocalTime.of(13, 0)) }
    var presetId by remember { mutableStateOf(vm.presets.first().id) }
    var menu by remember { mutableStateOf(false) }
    var passengersText by remember { mutableStateOf("1") }
    var distanceText by remember { mutableStateOf("") }

    val start = toMillis(vm.date, startTime)
    val end = toMillis(vm.date, endTime)
    val preset = vm.preset(presetId)
    val error = when (vm.validate(start, end)) {
        SegmentOps.RangeError.START_NOT_BEFORE_END -> stringResource(R.string.err_start_before_end)
        SegmentOps.RangeError.OVERLAP -> stringResource(R.string.err_overlap)
        null -> null
    }
    val gps = if (error == null) vm.gpsDistanceKm(start, end) else null
    val manualKm = distanceText.replace(',', '.').toDoubleOrNull()
    val passengers = passengersText.toIntOrNull()
    // A distance typed by hand wins over the GPS one (a flight has GPS points at the airports, not along the way).
    val distance = manualKm ?: gps
    val canSave = error == null && distance != null && distance >= 0 && (!preset.usesPassengers || (passengers ?: 0) >= 1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeField(stringResource(R.string.field_start), startTime, Modifier.weight(1f)) { startTime = it }
                    TimeField(stringResource(R.string.field_end), endTime, Modifier.weight(1f)) { endTime = it }
                }
                Column {
                    OutlinedButton(onClick = { menu = true }) { Text(stringResource(R.string.add_mode, preset.displayName())) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        vm.presets.forEach {
                            DropdownMenuItem(text = { Text(it.displayName()) }, onClick = { presetId = it.id; menu = false })
                        }
                    }
                }
                if (preset.usesPassengers) {
                    OutlinedTextField(passengersText, { passengersText = it }, label = { Text(stringResource(R.string.field_passengers)) }, singleLine = true)
                }
                if (gps != null) {
                    Text(stringResource(R.string.distance_gps, km(gps)))
                    Text(stringResource(R.string.distance_override_hint), style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(distanceText, { distanceText = it }, label = { Text(stringResource(R.string.field_distance)) }, singleLine = true)
                TextButton(
                    enabled = error == null,
                    onClick = { distanceText = String.format(Locale.getDefault(), "%.1f", vm.estimateKm(presetId, start, end)) },
                ) { Text(stringResource(R.string.estimate_duration)) }
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                vm.addManual(start, end, presetId, passengers?.coerceAtLeast(1) ?: 1, distance!!)
                onDismiss()
            }) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Read-only time field; tapping it opens a Material time picker (dial, switchable to keypad). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeField(label: String, value: LocalTime, modifier: Modifier = Modifier, onChange: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Text("$label ${value.format(timeFmt)}")
    }
    if (open) {
        val state = rememberTimePickerState(initialHour = value.hour, initialMinute = value.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                // the dial does not fit in landscape: use the compact numeric input there
                val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                if (landscape) TimeInput(state = state) else TimePicker(state = state)
            },
            confirmButton = {
                TextButton(onClick = { onChange(LocalTime.of(state.hour, state.minute)); open = false }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
