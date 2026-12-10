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

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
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
