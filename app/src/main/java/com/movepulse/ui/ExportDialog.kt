package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider

/** Exports the trips (and, if ticked, the GPS points) as JSON or CSV through the Android share sheet. */
@Composable
fun ExportDialog(vm: DayViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var csv by remember { mutableStateOf(false) }
    var gps by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf<Pair<List<java.io.File>, String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.export_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.export_intro), style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(!csv, { csv = false; ready = null }); Text(stringResource(R.string.export_json))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(csv, { csv = true; ready = null }); Text(stringResource(if (gps) R.string.export_csv_with_gps else R.string.export_csv))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(gps, { gps = it; ready = null })
                    Text(stringResource(R.string.export_include_gps))
                }
                Text(
                    stringResource(if (gps) R.string.export_gps_warning else R.string.export_no_coords),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (busy) Text(stringResource(R.string.export_busy))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                ready?.let { Text(it.second) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val r = ready
                if (r == null) {
                    busy = true; error = null
                    vm.export(csv, gps) { res ->
                        busy = false
                        res.onSuccess { ready = it }.onFailure { error = it.message ?: context.getString(R.string.export_failed) }
                    }
                    return@TextButton
                }
                run {
                    val files = r.first
                    val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
                    val send = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
                        type = if (csv) "text/csv" else "application/json"
                        if (uris.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) else putExtra(Intent.EXTRA_STREAM, uris.first())
                        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.export_subject))
                        clipData = ClipData.newRawUri("export", uris.first()).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, context.getString(R.string.export_chooser)))
                    onDismiss()
                }
            }) { Text(stringResource(if (ready == null) R.string.export_button else R.string.export_share)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
