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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import com.movepulse.data.TransportPreset
import com.movepulse.domain.PresetForm
import java.util.Locale

private fun num(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v)

/** Edit the CO₂ factor, typical speed and name of the transport modes, hide them, or add new ones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetsScreen(vm: DayViewModel, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<TransportPreset?>(null) }
    var isNew by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<TransportPreset?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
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
                    "CO₂ is computed from these values when shown, so a change also updates past trips and the summaries. " +
                        "A hidden mode is no longer offered, but trips that use it keep it.",
                    style = MaterialTheme.typography.bodySmall,
                )
                vm.allPresets.forEach { p ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(p.name + if (p.hidden) "  (hidden)" else "", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${num(p.emissionGPerKm)} g CO₂/km" + (if (p.perVehicle) " per vehicle (÷ passengers)" else " per person") +
                                " · typical ${num(p.typicalSpeedKmh)} km/h" + (if (p.shiftByDefault) " · counts in modal shift" else ""),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row {
                            TextButton(onClick = { isNew = false; editing = p }) { Text("Edit") }
                            if (!DefaultPresets.isBuiltIn(p.id)) TextButton(onClick = { toDelete = p }) { Text("Delete") }
                            if (p.id != DefaultPresets.MY_CAR) {
                                TextButton(onClick = { vm.savePreset(p.copy(hidden = !p.hidden)) }) { Text(if (p.hidden) "Show" else "Hide") }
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
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                Text("Built-in modes can be hidden but not deleted; modes you add can be deleted when no trip uses them. “My car” is the reference of the modal-shift summary and cannot be hidden.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete ${p.name}?") },
            text = { Text("The mode is removed for good. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { toDelete = null; vm.deletePreset(p.id) { err -> message = err ?: "${p.name} deleted." } }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
    editing?.let { base ->
        var name by remember(base.id) { mutableStateOf(base.name) }
        var emission by remember(base.id) { mutableStateOf(if (isNew) "" else num(base.emissionGPerKm)) }
        var speed by remember(base.id) { mutableStateOf(num(base.typicalSpeedKmh)) }
        var perVehicle by remember(base.id) { mutableStateOf(base.perVehicle) }
        var shift by remember(base.id) { mutableStateOf(base.shiftByDefault) }
        var error by remember(base.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (isNew) "New mode" else "Edit ${base.name}") },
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
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when (val r = PresetForm.build(base, name, emission, speed, perVehicle, shift)) {
                        is PresetForm.Result.Ok -> { vm.savePreset(r.preset); editing = null }
                        is PresetForm.Result.Error -> error = r.message
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}
