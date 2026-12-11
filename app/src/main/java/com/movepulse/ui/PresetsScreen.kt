package com.movepulse.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movepulse.data.DefaultPresets
import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset
import com.movepulse.domain.PresetForm
import com.movepulse.domain.PresetVersions
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

private fun num(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v)

/** Cars and planes can never replace a car, so "counts in modal shift" is not shown for them whatever the stored flag. */
private fun describe(id: String, name: String, emission: Double, speed: Double, perVehicle: Boolean, shift: Boolean) =
    "$name · ${num(emission)} g CO₂/km" + (if (perVehicle) " per vehicle (÷ passengers)" else " per person") +
        " · typical ${num(speed)} km/h" + (if (shift && id !in NEVER_SHIFT) " · counts in modal shift" else "")

private val NEVER_SHIFT = setOf(DefaultPresets.MY_CAR, DefaultPresets.OTHER_CAR, DefaultPresets.PLANE)

/** Edit, hide and add the transport modes. Every edit is a version that applies from a date; earlier days keep what they had. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetsScreen(vm: DayViewModel, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<TransportPreset?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<TransportPreset?>(null) }
    var blocked by remember { mutableStateOf<Triple<TransportPreset, List<String>, Int>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var historyOf by remember { mutableStateOf<TransportPreset?>(null) }
    val todayKey = LocalDate.now().toString()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = { TopAppBar(title = { Text("Transport modes") }, actions = { TextButton(onClick = onDismiss) { Text("Close") } }) },
        ) { padding ->
            Column(
                Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "An edit (name, CO₂, speed, options) applies from a date you choose: earlier trips keep what the mode was then (see History). " +
                        "A hidden mode is no longer offered, but trips that use it keep it.",
                    style = MaterialTheme.typography.bodySmall,
                )
                vm.allPresets.forEach { raw ->
                    val p = PresetVersions.at(raw, vm.versionHistory, todayKey)
                    Column(Modifier.fillMaxWidth()) {
                        Text(p.name + if (raw.hidden) "  (hidden)" else "", style = MaterialTheme.typography.titleSmall)
                        Text(describe(p.id, "", p.emissionGPerKm, p.typicalSpeedKmh, p.perVehicle, p.shiftByDefault).removePrefix(" · "), style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { isNew = false; editing = raw }) { Text("Edit") }
                            TextButton(onClick = { historyOf = raw }) { Text("History") }
                            if (!DefaultPresets.isBuiltIn(raw.id)) {
                                TextButton(onClick = {
                                    vm.presetUsage(raw.id) { dates, count -> if (dates.isEmpty()) toDelete = raw else blocked = Triple(raw, dates, count) }
                                }) { Text("Delete") }
                            }
                            if (raw.id != DefaultPresets.MY_CAR) {
                                TextButton(onClick = { vm.savePreset(raw.copy(hidden = !raw.hidden)) }) { Text(if (raw.hidden) "Show" else "Hide") }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        isNew = true
                        editing = TransportPreset(vm.newPresetId(), "", 0.0, perVehicle = false, usesPassengers = false, typicalSpeedKmh = 15.0)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Add a mode") }
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(
                    "Built-in modes can be hidden but not deleted; modes you add can be deleted when no trip uses them. " +
                        "“My car” is the reference of the modal-shift summary and cannot be hidden.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    blocked?.let { (p, dates, count) ->
        AlertDialog(
            onDismissRequest = { blocked = null },
            title = { Text("${p.name} cannot be deleted") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("$count trip(s) use this mode, on these days:")
                    Text(dates.joinToString("\n"), style = MaterialTheme.typography.bodyMedium)
                    Text("Change the mode of those trips first, or hide the mode instead.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { blocked = null }) { Text("OK") } },
        )
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete ${p.name}?") },
            text = { Text("No trip uses this mode. It is removed for good, with its history. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { toDelete = null; vm.deletePreset(p.id) { err -> message = err ?: "${p.name} deleted." } }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }

    historyOf?.let { raw ->
        val changes = PresetVersions.changes(raw, vm.versionHistory)
        val fmt = remember { SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { historyOf = null },
            title = { Text("History") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column {
                        Text(if (changes.isEmpty()) "Always" else "Until ${changes.first().validFrom}", style = MaterialTheme.typography.titleSmall)
                        Text(describe(raw.id, raw.name, raw.emissionGPerKm, raw.typicalSpeedKmh, raw.perVehicle, raw.shiftByDefault), style = MaterialTheme.typography.bodySmall)
                    }
                    changes.forEach { c ->
                        Column {
                            Text("From ${c.validFrom}", style = MaterialTheme.typography.titleSmall)
                            Text(describe(c.presetId, c.name, c.emissionGPerKm, c.typicalSpeedKmh, c.perVehicle, c.shiftByDefault), style = MaterialTheme.typography.bodySmall)
                            Text("edited on ${fmt.format(Date(c.changedAtMillis))}", style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { vm.removeVersion(raw.id, c.validFrom) }) { Text("Remove this change") }
                        }
                    }
                    if (changes.isEmpty()) Text("No change recorded yet.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { historyOf = null }) { Text("Close") } },
        )
    }

    editing?.let { raw ->
        val current = if (isNew) raw else PresetVersions.at(raw, vm.versionHistory, todayKey)
        var name by remember(raw.id) { mutableStateOf(current.name) }
        var emission by remember(raw.id) { mutableStateOf(if (isNew) "" else num(current.emissionGPerKm)) }
        var speed by remember(raw.id) { mutableStateOf(num(current.typicalSpeedKmh)) }
        var perVehicle by remember(raw.id) { mutableStateOf(current.perVehicle) }
        var shift by remember(raw.id) { mutableStateOf(current.shiftByDefault) }
        var from by remember(raw.id) { mutableStateOf(LocalDate.now()) }
        var pickDate by remember(raw.id) { mutableStateOf(false) }
        var error by remember(raw.id) { mutableStateOf<String?>(null) }
        val built = PresetForm.build(current, name, emission, speed, perVehicle, shift)
        val changed = !isNew && built is PresetForm.Result.Ok && !PresetVersions.sameValues(built.preset, current)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (isNew) "New mode" else "Edit ${current.name}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(
                        emission, { emission = it }, label = { Text("CO₂ (g per km)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        speed, { speed = it }, label = { Text("Typical speed (km/h)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(perVehicle, { perVehicle = it })
                        Text("Per vehicle: divided by the number of passengers")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(shift, { shift = it })
                        Text("Counts in modal shift by default")
                    }
                    if (changed) {
                        OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) { Text("Applies from: $from") }
                        Text("Trips before this date keep the current values.", style = MaterialTheme.typography.bodySmall)
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when (val r = built) {
                        is PresetForm.Result.Ok -> {
                            if (isNew) vm.savePreset(r.preset)
                            else if (changed) vm.changeVersion(r.preset, from.toString())
                            editing = null
                        }
                        is PresetForm.Result.Error -> error = r.message
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
        if (pickDate) {
            val state = rememberDatePickerState(initialSelectedDateMillis = from.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { pickDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { from = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        pickDate = false
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
            ) { DatePicker(state) }
        }
    }
}
