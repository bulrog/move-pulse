package com.movepulse.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.movepulse.service.TrackingService
import java.time.LocalTime

@Composable
fun SettingsDialog(vm: DayViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val tracking by TrackingService.isRunning.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmRedetect by remember { mutableStateOf(false) }
    var showMethod by remember { mutableStateOf(false) }
    var showPresets by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Triple<com.movepulse.domain.Importer.Imported, DayViewModel.Counts, DayViewModel.Counts>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepareImport(uri) { r ->
            r.onSuccess { pendingImport = it }.onFailure { message = it.message ?: "The file cannot be imported." }
        }
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            TrackingService.setWanted(context, true)
            TrackingService.start(context)
        } else {
            message = "Location permission is required to record trips."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Record trips (GPS)")
                    Switch(checked = tracking, onCheckedChange = { on ->
                        if (on) {
                            val perms = buildList {
                                add(Manifest.permission.ACCESS_FINE_LOCATION)
                                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            permissions.launch(perms.toTypedArray())
                        } else {
                            TrackingService.setWanted(context, false)
                            TrackingService.stop(context)
                        }
                    })
                }
                Text(
                    "A notification stays visible while recording. Points are stored only on this phone.",
                    style = MaterialTheme.typography.bodySmall,
                )
                TimeField("Daily reminder", LocalTime.of(vm.reminderHour, vm.reminderMinute), Modifier.fillMaxWidth()) {
                    vm.setReminder(it.hour, it.minute)
                }
                OutlinedButton(
                    onClick = { vm.recomputeFromGps { n -> message = if (n > 0) "$n segment(s) added from GPS." else "No new trip found in the free time." } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Detect trips from GPS") }
                OutlinedButton(onClick = { showExport = true }, modifier = Modifier.fillMaxWidth()) { Text("Export data") }
                OutlinedButton(onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text("Import data (JSON)") }
                OutlinedButton(onClick = { showPresets = true }, modifier = Modifier.fillMaxWidth()) { Text("Transport modes") }
                OutlinedButton(onClick = { showMethod = true }, modifier = Modifier.fillMaxWidth()) { Text("How detection works") }
                OutlinedButton(onClick = { confirmRedetect = true }, modifier = Modifier.fillMaxWidth()) { Text("Re-detect from GPS") }
                OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text("Reset today") }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )

    if (showMethod) MethodScreen { showMethod = false }
    if (showPresets) PresetsScreen(vm) { showPresets = false }
    if (showExport) ExportDialog(vm) { showExport = false }

    pendingImport?.let { (data, now, inFile) ->
        fun line(c: DayViewModel.Counts) = "${c.trips} trip(s) on ${c.days} day(s), ${c.points} GPS point(s), ${c.addedModes} added mode(s)"
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all data?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (now.trips > 0 || now.points > 0) "There is already data on this phone: ${line(now)}." else "This phone has no trips or GPS points yet.")
                    Text("It will be **completely replaced** by the imported data: ${line(inFile)}, with the transport modes and their history, the validations and the reminder time.".replace("**", ""))
                    Text("This cannot be undone. Export first if you want to keep the current data.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    vm.importData(data) { err -> message = err ?: "Data imported: ${line(inFile)}." }
                }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
        )
    }

    if (confirmRedetect) AlertDialog(
        onDismissRequest = { confirmRedetect = false },
        title = { Text("Re-detect from GPS?") },
        text = { Text("Today's segments are replaced by a new detection. Your manual edits and the validation are lost. GPS points are kept.") },
        confirmButton = {
            TextButton(onClick = {
                confirmRedetect = false
                vm.redetectFromGps { n -> message = "$n segment(s) detected." }
            }) { Text("Replace") }
        },
        dismissButton = { TextButton(onClick = { confirmRedetect = false }) { Text("Cancel") } },
    )

    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset today?") },
        text = { Text("This permanently deletes today's segments, GPS points and validation. It cannot be undone.") },
        confirmButton = { TextButton(onClick = { vm.resetDay(); confirmReset = false; message = "Today was reset." }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
    )
}
