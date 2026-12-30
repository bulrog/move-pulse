package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import com.movepulse.domain.PeriodKind
import com.movepulse.domain.PeriodSummaries
import com.movepulse.domain.PeriodSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun dayFmt() = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private fun monthFmt() = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

private fun pct(v: Double) = String.format(Locale.getDefault(), "%.0f %%", v)

/** Week / month / all-time totals and what modal shift avoided. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(vm: DayViewModel, onDismiss: (() -> Unit)? = null) {
    LaunchedEffect(Unit) { vm.refreshSummary() }
    var kind by remember { mutableStateOf(PeriodKind.WEEK) }
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var validatedOnly by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val range = PeriodSummaries.range(kind, anchor)
    val summary = remember(vm.allSegments, vm.allPresets, vm.versionHistory, vm.validatedDates, kind, anchor, validatedOnly) {
        PeriodSummaries.build(vm.allSegments, vm.allPresets, vm.validatedDates, range, vm.versionHistory, validatedOnly)
    }
    fun step(d: Long) { anchor = if (kind == PeriodKind.WEEK) anchor.plusWeeks(d) else anchor.plusMonths(d) }
    val title = when (kind) {
        PeriodKind.WEEK -> "${range!!.start.format(dayFmt())} – ${range.endInclusive.format(dayFmt())}"
        PeriodKind.MONTH -> anchor.format(monthFmt())
        PeriodKind.ALL -> stringResource(R.string.period_all_title)
    }

    DialogOrInline(onDismiss) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = { TopAppBar(title = { Text(stringResource(R.string.title_stats)) }, actions = { onDismiss?.let { TextButton(onClick = it) { Text(stringResource(R.string.action_close)) } } }) },
        ) { padding ->
            Column(
                Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PeriodKind.WEEK to R.string.period_week, PeriodKind.MONTH to R.string.period_month, PeriodKind.ALL to R.string.period_all).forEach { (k, name) ->
                        FilterChip(selected = kind == k, onClick = { kind = k; anchor = today }, label = { Text(stringResource(name)) })
                    }
                }
                if (kind != PeriodKind.ALL) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { step(-1) }) { Text(stringResource(R.string.nav_previous)) }
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { step(1) }, enabled = range!!.endInclusive.isBefore(today)) { Text(stringResource(R.string.nav_next)) }
                } else Text(title, style = MaterialTheme.typography.titleMedium)

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.stats_validated_only))
                    Switch(checked = validatedOnly, onCheckedChange = { validatedOnly = it })
                }
                if (!vm.summaryLoaded) Text(stringResource(R.string.loading)) else if (summary.days == 0) Text(stringResource(if (validatedOnly) R.string.stats_none_validated else R.string.stats_none)) else {
                    ModalShiftCard(summary)
                    TotalsCard(summary)
                    TrendCard(vm, validatedOnly)
                    Text(
                        if (validatedOnly) stringResource(R.string.stats_days_validated_all, summary.days) else stringResource(R.string.stats_days_counted, summary.days, summary.validatedDays),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModalShiftCard(s: PeriodSummary) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.shift_title), style = MaterialTheme.typography.titleMedium)
            if (s.shift.km <= 0.0) {
                Text(stringResource(R.string.shift_none))
            } else {
                Text(stringResource(R.string.shift_saved, co2(s.shift.avoidedGrams)), style = MaterialTheme.typography.headlineSmall)
                s.extraPercentIfCar?.let {
                    Text(stringResource(R.string.shift_extra, pct(it)))
                } ?: Text(stringResource(R.string.shift_zero, co2(s.shift.carCo2Grams)))
                s.reductionPercent?.let {
                    Text(stringResource(R.string.shift_reduction, pct(it)), style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    stringResource(R.string.shift_detail, km(s.shift.km), co2(s.shift.carCo2Grams), co2(s.shift.actualCo2Grams)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun TotalsCard(s: PeriodSummary) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.tl_total, km(s.totalKm), co2(s.co2Grams)), style = MaterialTheme.typography.titleMedium)
            s.byMode.forEach {
                Text(stringResource(R.string.mode_line, it.preset.displayName(), km(it.km), it.minutes, co2(it.co2Grams)), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
