package com.movepulse.ui

import androidx.compose.ui.platform.LocalContext
import com.movepulse.R
import androidx.compose.ui.res.stringResource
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

private fun num(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.getDefault(), "%.1f", v)

/** Cars and planes can never replace a car, so "counts in modal shift" is not shown for them whatever the stored flag. */
@Composable
private fun describe(id: String, name: String, emission: Double, speed: Double, perVehicle: Boolean, shift: Boolean): String {
    val who = stringResource(if (perVehicle) R.string.modes_per_vehicle else R.string.modes_per_person)
    val shown = presetDisplayName(id, name)
    return (if (shown.isEmpty()) "" else "$shown · ") + stringResource(R.string.modes_describe, num(emission), who, num(speed)) +
        (if (shift && id !in NEVER_SHIFT) " · " + stringResource(R.string.modes_counts_shift) else "")
}

private val NEVER_SHIFT = setOf(DefaultPresets.MY_CAR, DefaultPresets.OTHER_CAR, DefaultPresets.PLANE)

/** Edit, hide and add the transport modes. Every edit is a version that applies from a date; earlier days keep what they had. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetsScreen(vm: DayViewModel, onDismiss: (() -> Unit)? = null) {
    var editing by remember { mutableStateOf<TransportPreset?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<TransportPreset?>(null) }
    var blocked by remember { mutableStateOf<Triple<TransportPreset, List<String>, Int>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var historyOf by remember { mutableStateOf<TransportPreset?>(null) }
    val todayKey = LocalDate.now().toString()
    DialogOrInline(onDismiss) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = { TopAppBar(title = { Text(stringResource(R.string.title_modes)) }, actions = { onDismiss?.let { TextButton(onClick = it) { Text(stringResource(R.string.action_close)) } } }) },
        ) { padding ->
            Column(
                Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.modes_intro),
                    style = MaterialTheme.typography.bodySmall,
                )
                vm.allPresets.forEach { raw ->
                    val p = PresetVersions.at(raw, vm.versionHistory, todayKey)
                    Column(Modifier.fillMaxWidth()) {
                        Text(p.displayName() + if (raw.hidden) "  " + stringResource(R.string.modes_hidden_suffix) else "", style = MaterialTheme.typography.titleSmall)
                        Text(describe(p.id, "", p.emissionGPerKm, p.typicalSpeedKmh, p.perVehicle, p.shiftByDefault), style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(onClick = { isNew = false; editing = raw }) { Text(stringResource(R.string.action_edit)) }
                            TextButton(onClick = { historyOf = raw }) { Text(stringResource(R.string.action_history)) }
                            if (!DefaultPresets.isBuiltIn(raw.id)) {
                                TextButton(onClick = {
                                    vm.presetUsage(raw.id) { dates, count -> if (dates.isEmpty()) toDelete = raw else blocked = Triple(raw, dates, count) }
                                }) { Text(stringResource(R.string.action_delete)) }
                            }
                            if (raw.id != DefaultPresets.MY_CAR) {
                                TextButton(onClick = { vm.savePreset(raw.copy(hidden = !raw.hidden)) }) { Text(stringResource(if (raw.hidden) R.string.action_show else R.string.action_hide)) }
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
                ) { Text(stringResource(R.string.modes_add)) }
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(
                    stringResource(R.string.modes_footer),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    blocked?.let { (p, dates, count) ->
        AlertDialog(
            onDismissRequest = { blocked = null },
            title = { Text(stringResource(R.string.modes_cannot_delete, p.displayName())) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.modes_used_on, count))
                    Text(dates.joinToString("\n"), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.modes_change_first), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { blocked = null }) { Text(stringResource(R.string.action_ok)) } },
        )
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.modes_delete_title, p.displayName())) },
            text = { Text(stringResource(R.string.modes_delete_text)) },
            confirmButton = {
                TextButton(onClick = { toDelete = null; vm.deletePreset(p.id) { err -> message = err ?: context.getString(R.string.modes_deleted, PresetNames.display(context, p)) } }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    historyOf?.let { raw ->
        val changes = PresetVersions.changes(raw, vm.versionHistory)
        val fmt = remember { SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { historyOf = null },
            title = { Text(stringResource(R.string.modes_history_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column {
                        Text(if (changes.isEmpty()) stringResource(R.string.modes_always) else stringResource(R.string.modes_until, changes.first().validFrom), style = MaterialTheme.typography.titleSmall)
                        Text(describe(raw.id, raw.name, raw.emissionGPerKm, raw.typicalSpeedKmh, raw.perVehicle, raw.shiftByDefault), style = MaterialTheme.typography.bodySmall)
                    }
                    changes.forEach { c ->
                        Column {
                            Text(stringResource(R.string.modes_from, c.validFrom), style = MaterialTheme.typography.titleSmall)
                            Text(describe(c.presetId, c.name, c.emissionGPerKm, c.typicalSpeedKmh, c.perVehicle, c.shiftByDefault), style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(R.string.modes_edited_on, fmt.format(Date(c.changedAtMillis))), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { vm.removeVersion(raw.id, c.validFrom) }) { Text(stringResource(R.string.modes_remove_change)) }
                        }
                    }
                    if (changes.isEmpty()) Text(stringResource(R.string.modes_no_change), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { historyOf = null }) { Text(stringResource(R.string.action_close)) } },
        )
    }

    editing?.let { raw ->
        val current = if (isNew) raw else PresetVersions.at(raw, vm.versionHistory, todayKey)
        val shownName = PresetNames.display(context, current)
        var name by remember(raw.id) { mutableStateOf(shownName) }
        var emission by remember(raw.id) { mutableStateOf(if (isNew) "" else num(current.emissionGPerKm)) }
        var speed by remember(raw.id) { mutableStateOf(num(current.typicalSpeedKmh)) }
        var perVehicle by remember(raw.id) { mutableStateOf(current.perVehicle) }
        var shift by remember(raw.id) { mutableStateOf(current.shiftByDefault) }
        var from by remember(raw.id) { mutableStateOf(LocalDate.now()) }
        var pickDate by remember(raw.id) { mutableStateOf(false) }
        var error by remember(raw.id) { mutableStateOf<String?>(null) }
        val built = PresetForm.build(current, name, emission, speed, perVehicle, shift)
        val changed = !isNew && built is PresetForm.Result.Ok && !PresetVersions.sameValues(built.preset, current.copy(name = shownName))
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (isNew) stringResource(R.string.modes_new) else stringResource(R.string.modes_edit, shownName)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.modes_field_name)) }, singleLine = true)
                    OutlinedTextField(
                        emission, { emission = it }, label = { Text(stringResource(R.string.modes_field_co2)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        speed, { speed = it }, label = { Text(stringResource(R.string.modes_field_speed)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(perVehicle, { perVehicle = it })
                        Text(stringResource(R.string.modes_per_vehicle_check))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(shift, { shift = it })
                        Text(stringResource(R.string.modes_counts_check))
                    }
                    if (changed) {
                        OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.modes_applies_from, from.toString())) }
                        Text(stringResource(R.string.modes_before_keep), style = MaterialTheme.typography.bodySmall)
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
                        is PresetForm.Result.Error -> error = context.getString(when (r.field) { PresetForm.Field.NAME -> R.string.form_err_name; PresetForm.Field.EMISSION -> R.string.form_err_emission; PresetForm.Field.SPEED -> R.string.form_err_speed })
                    }
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
        if (pickDate) {
            val state = rememberDatePickerState(initialSelectedDateMillis = from.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { pickDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { from = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        pickDate = false
                    }) { Text(stringResource(R.string.action_ok)) }
                },
                dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.action_cancel)) } },
            ) { DatePicker(state) }
        }
    }
}
