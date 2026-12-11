package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.movepulse.domain.DayListItem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun dayFmt() = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())

/** Previous / next day buttons and the date; tapping the date opens the list of days. */
@Composable
fun DayNavigator(vm: DayViewModel, onOpenList: () -> Unit) {
    val today = LocalDate.now()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TextButton(onClick = { vm.selectDate(vm.date.minusDays(1)) }) { Text(stringResource(R.string.nav_previous)) }
        Column(Modifier.clickable(onClick = onOpenList).padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(vm.date.format(dayFmt()), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (vm.date == today) R.string.nav_today else R.string.nav_tap_days), style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = { vm.selectDate(vm.date.plusDays(1)) }, enabled = vm.date.isBefore(today)) { Text(stringResource(R.string.nav_next)) }
    }
}

@Composable
fun DayListDialog(vm: DayViewModel, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { vm.refreshHistory() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.days_title)) },
        text = {
            if (vm.history.isEmpty()) Text(stringResource(R.string.loading)) else LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(vm.history, key = { it.date.toString() }) { item ->
                    DayRow(item, selected = item.date == vm.date) { vm.selectDate(item.date); onDismiss() }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}

@Composable
private fun DayRow(item: DayListItem, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Text(
            item.date.format(dayFmt()) + if (item.validated) "  ✓" else "",
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            when {
                item.segmentCount > 0 -> stringResource(R.string.days_item_trips, item.segmentCount, km(item.km), co2(item.co2Grams))
                item.hasPoints -> stringResource(R.string.days_gps_only)
                else -> stringResource(R.string.days_no_data)
            },
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
