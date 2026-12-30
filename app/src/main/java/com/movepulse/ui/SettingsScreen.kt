package com.movepulse.ui

import com.movepulse.AppLanguage
import com.movepulse.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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

/** Settings tab: recording switch, daily reminder, export and import. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: DayViewModel) {
    val context = LocalContext.current
    val tracking by TrackingService.isRunning.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var showExport by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Triple<com.movepulse.domain.Importer.Imported, DayViewModel.Counts, DayViewModel.Counts>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.prepareImport(uri) { r ->
            r.onSuccess { pendingImport = it }.onFailure { message = (it as? com.movepulse.domain.Importer.ImportException)?.let { e -> importMessage(context, e) } ?: it.message ?: context.getString(R.string.settings_import_unreadable) }
        }
    }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            TrackingService.setWanted(context, true)
            TrackingService.start(context)
        } else {
            message = context.getString(R.string.settings_perm_needed)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { TopAppBar(title = { Text(stringResource(R.string.title_settings)) }) },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.settings_record))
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
                stringResource(R.string.settings_record_note),
                style = MaterialTheme.typography.bodySmall,
            )
            val activity = context as? android.app.Activity
            var language by remember { mutableStateOf(AppLanguage.get(context)) }
            Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf(AppLanguage.SYSTEM) + AppLanguage.supported).forEach { code ->
                    FilterChip(
                        selected = language == code,
                        onClick = {
                            if (language != code) {
                                language = code
                                AppLanguage.set(context, code)
                                activity?.recreate()
                            }
                        },
                        label = { Text(if (code == AppLanguage.SYSTEM) stringResource(R.string.settings_language_system) else AppLanguage.nativeName(code)) },
                    )
                }
            }
            TimeField(stringResource(R.string.settings_reminder), LocalTime.of(vm.reminderHour, vm.reminderMinute), Modifier.fillMaxWidth()) {
                vm.setReminder(it.hour, it.minute)
            }
            val tour = LocalTour.current
            OutlinedButton(onClick = { tour?.start() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_tour)) }
            OutlinedButton(onClick = { showExport = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_export)) }
            OutlinedButton(onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_import)) }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }

    if (showExport) ExportDialog(vm) { showExport = false }

    pendingImport?.let { (data, now, inFile) ->
        fun line(c: DayViewModel.Counts) = context.getString(R.string.import_counts, c.trips, c.days, c.points, c.addedModes)
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.import_replace_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (now.trips > 0 || now.points > 0) stringResource(R.string.import_existing, line(now)) else stringResource(R.string.import_empty))
                    Text(stringResource(R.string.import_will_replace, line(inFile)))
                    Text(stringResource(R.string.import_cannot_undo), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    vm.importData(data) { err -> message = err ?: context.getString(R.string.import_done, line(inFile)) }
                }) { Text(stringResource(R.string.action_replace)) }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
