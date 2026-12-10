package com.movepulse.ui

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

private val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

private fun pct(v: Double) = String.format(Locale.US, "%.0f %%", v)

/** Week / month / all-time totals and what modal shift avoided. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(vm: DayViewModel, onDismiss: () -> Unit) {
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
        PeriodKind.WEEK -> "${range!!.start.format(dayFmt)} – ${range.endInclusive.format(dayFmt)}"
        PeriodKind.MONTH -> anchor.format(monthFmt)
        PeriodKind.ALL -> "All recorded days"
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = { TopAppBar(title = { Text("Summary") }, actions = { TextButton(onClick = onDismiss) { Text("Close") } }) },
        ) { padding ->
            Column(
                Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PeriodKind.WEEK to "Week", PeriodKind.MONTH to "Month", PeriodKind.ALL to "All").forEach { (k, name) ->
                        FilterChip(selected = kind == k, onClick = { kind = k; anchor = today }, label = { Text(name) })
                    }
                }
                if (kind != PeriodKind.ALL) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { step(-1) }) { Text("‹ Previous") }
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { step(1) }, enabled = range!!.endInclusive.isBefore(today)) { Text("Next ›") }
                } else Text(title, style = MaterialTheme.typography.titleMedium)

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Validated days only")
                    Switch(checked = validatedOnly, onCheckedChange = { validatedOnly = it })
                }
                if (!vm.summaryLoaded) Text("Loading…") else if (summary.days == 0) Text(if (validatedOnly) "No validated day in this period." else "No trip recorded in this period.") else {
                    ModalShiftCard(summary)
                    TotalsCard(summary)
                    Text(
                        "${summary.days} day(s) with trips" + (if (validatedOnly) ", all validated." else ", ${summary.validatedDays} validated; all days are counted."),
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
            Text("Avoided by not taking a combustion car", style = MaterialTheme.typography.titleMedium)
            if (s.shift.km <= 0.0) {
                Text("No trip counts as replacing a combustion car in this period. Walking and bike count by default; open a run or train trip to turn on “Count in modal shift”.")
            } else {
                Text("${co2(s.shift.avoidedGrams)} of CO₂ saved", style = MaterialTheme.typography.headlineSmall)
                s.extraPercentIfCar?.let {
                    Text("Going by combustion car instead would have emitted ${pct(it)} more than you did in this period.")
                } ?: Text("Nothing was emitted in this period; by combustion car it would have been ${co2(s.shift.carCo2Grams)}.")
                s.reductionPercent?.let {
                    Text("Compared with doing every one of these trips by combustion car, that is ${pct(it)} less CO₂.", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "${km(s.shift.km)} done by foot, bike, train or another mode that would have emitted ${co2(s.shift.carCo2Grams)} by combustion car " +
                        "(the “My car” reference, alone) instead of ${co2(s.shift.actualCo2Grams)}.",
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
            Text("Total ${km(s.totalKm)} · CO₂ ${co2(s.co2Grams)}", style = MaterialTheme.typography.titleMedium)
            s.byMode.forEach {
                Text("${it.preset.name}: ${km(it.km)} · ${it.minutes} min · ${co2(it.co2Grams)}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
