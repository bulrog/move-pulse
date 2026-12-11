package com.movepulse.ui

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
    if (grams >= 1000) String.format(Locale.US, "%.2f kg", grams / 1000) else String.format(Locale.US, "%.0f g", grams)

internal fun issueText(i: DayIssue) = when (i) {
    is DayIssue.Overlap -> "Segments ${i.firstIndex + 1} and ${i.firstIndex + 2} overlap"
    is DayIssue.ZeroDistance -> "A segment has no distance"
    DayIssue.Empty -> "No segment for this day"
}

@Composable
private fun SummaryCard(vm: DayViewModel) {
    val s = vm.summary
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Total ${km(s.totalKm)}  ·  CO₂ ${co2(s.totalCo2Grams)}", style = MaterialTheme.typography.titleMedium)
            s.byPreset.forEach {
                Text("${it.preset.name}: ${km(it.km)} · ${it.minutes} min · ${co2(it.co2Grams)}", style = MaterialTheme.typography.bodySmall)
            }
            s.issues.forEach {
                Text("⚠ ${issueText(it)}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (vm.isValidated) {
                Text("✓ Day validated", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            } else {
                Button(onClick = { vm.validateDay() }, enabled = s.isValid) { Text("Validate day") }
            }
        }
    }
}

internal fun km(v: Double) = String.format(Locale.US, "%.1f km", v)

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

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("MovePulse") },
                actions = {
                    IconButton(onClick = { addPrefill = null; showAdd = true }) { Text("➕") }
                    IconButton(onClick = {
                        vm.mode = if (vm.mode == ViewMode.LIST) ViewMode.TIMELINE else ViewMode.LIST
                    }) { Text(if (vm.mode == ViewMode.LIST) "🕒" else "📋") }
                    if (vm.mode == ViewMode.TIMELINE) IconButton(onClick = { vm.debug = !vm.debug }) { Text(if (vm.debug) "🐞✓" else "🐞") }
                    IconButton(onClick = { showMethod = true }) { Text("❓") }
                    Box {
                        IconButton(onClick = { menu = true }) { Text("⋮") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Detect trips from GPS") }, onClick = {
                                menu = false
                                vm.recomputeFromGps { n -> toast(if (n > 0) "$n segment(s) added from GPS." else "No new trip found in the free time.") }
                            })
                            DropdownMenuItem(text = { Text("Re-detect from GPS") }, onClick = { menu = false; confirmRedetect = true })
                            DropdownMenuItem(
                                text = { Text("Reset this day", color = MaterialTheme.colorScheme.error) },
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
        title = { Text("Re-detect from GPS?") },
        text = { Text("This day's trips are replaced by a new detection. Your manual edits, comments and the validation are lost. GPS points are kept.") },
        confirmButton = {
            TextButton(onClick = {
                confirmRedetect = false
                vm.redetectFromGps { n -> toast("$n segment(s) detected.") }
            }) { Text("Replace") }
        },
        dismissButton = { TextButton(onClick = { confirmRedetect = false }) { Text("Cancel") } },
    )
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset this day?") },
        text = { Text("This permanently deletes this day's trips, GPS points and validation. It cannot be undone.") },
        confirmButton = { TextButton(onClick = { vm.resetDay(); confirmReset = false; toast("The day was reset.") }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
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
                SegmentCard(vm, seg)
                val next = segments.getOrNull(i + 1)
                if (next != null && !SegmentOps.isContiguous(segments, i)) {
                    TextButton(onClick = { onAddGap(seg.endMillis, next.startMillis) }) {
                        Text(
                            "Not moving ${fmt(seg.endMillis)} – ${fmt(next.startMillis)} · tap to add",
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
            Text("${fmt(seg.startMillis)} – ${fmt(seg.endMillis)}  ·  ${vm.preset(seg.presetId).name}" +
                if (seg.manual) "  (manual)" else "", style = MaterialTheme.typography.titleSmall)
            Text("${km(seg.distanceKm)}  ·  $minutes min  ·  ${String.format(Locale.US, "%.1f", speed)} km/h")
            Text("CO₂ ${co2(vm.segmentCo2(seg))}" +
                if (vm.preset(seg.presetId).usesPassengers && vm.preset(seg.presetId).perVehicle) "  ·  ${seg.passengers} pers." else "",
                style = MaterialTheme.typography.bodySmall)
            seg.comment?.let { Text("“$it”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic) }
            if (excluded) Text("Not counted in modal shift", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AddSegmentDialog(vm: DayViewModel, prefill: Pair<Long, Long>?, onDismiss: () -> Unit) {
    val gap = remember { prefill ?: vm.firstGap() }
    var startTime by remember { mutableStateOf(gap?.let { toLocalTime(it.first) } ?: LocalTime.of(12, 0)) }
    var endTime by remember { mutableStateOf(gap?.let { toLocalTime(it.second) } ?: LocalTime.of(13, 0)) }
    var presetId by remember { mutableStateOf(vm.presets.first().id) }
    var menu by remember { mutableStateOf(false) }
    var passengersText by remember { mutableStateOf("1") }
    var distanceText by remember { mutableStateOf("") }

    val start = toMillis(vm.date, startTime)
    val end = toMillis(vm.date, endTime)
    val preset = vm.preset(presetId)
    val error = when (vm.validate(start, end)) {
        SegmentOps.RangeError.START_NOT_BEFORE_END -> "Start must be before end"
        SegmentOps.RangeError.OVERLAP -> "Overlaps an existing segment"
        null -> null
    }
    val gps = if (error == null) vm.gpsDistanceKm(start, end) else null
    val manualKm = distanceText.replace(',', '.').toDoubleOrNull()
    val passengers = passengersText.toIntOrNull()
    val distance = gps ?: manualKm
    val canSave = error == null && distance != null && distance >= 0 && (!preset.usesPassengers || (passengers ?: 0) >= 1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a segment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeField("Start", startTime, Modifier.weight(1f)) { startTime = it }
                    TimeField("End", endTime, Modifier.weight(1f)) { endTime = it }
                }
                Column {
                    OutlinedButton(onClick = { menu = true }) { Text("Preset: ${preset.name}") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        vm.presets.forEach {
                            DropdownMenuItem(text = { Text(it.name) }, onClick = { presetId = it.id; menu = false })
                        }
                    }
                }
                if (preset.usesPassengers) {
                    OutlinedTextField(passengersText, { passengersText = it }, label = { Text("Passengers") }, singleLine = true)
                }
                if (gps != null) {
                    Text("Distance from GPS: ${km(gps)}")
                } else {
                    OutlinedTextField(distanceText, { distanceText = it }, label = { Text("Distance (km)") }, singleLine = true)
                    TextButton(
                        enabled = error == null,
                        onClick = { distanceText = String.format(Locale.US, "%.1f", vm.estimateKm(presetId, start, end)) },
                    ) { Text("Estimate from duration") }
                }
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                vm.addManual(start, end, presetId, passengers?.coerceAtLeast(1) ?: 1, distance!!)
                onDismiss()
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
                TextButton(onClick = { onChange(LocalTime.of(state.hour, state.minute)); open = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        )
    }
}
