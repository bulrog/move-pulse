package com.movepulse.ui

import com.movepulse.R
import androidx.compose.ui.res.stringResource
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

private enum class Tab(val label: Int, val icon: String) {
    ENTRY(R.string.tab_entry, "➕"), STATS(R.string.tab_stats, "📊"), MODES(R.string.tab_modes, "🚗"), SETTINGS(R.string.tab_settings, "⚙️"),
}

/** The app: a bottom bar with the four views (entry, stats, transport modes, settings). */
@Composable
fun MainScreen(vm: DayViewModel) {
    if (!vm.loaded) return
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val tour = remember { TourController() }
    tour.prepare = { tab = 0; vm.mode = ViewMode.LIST; vm.debug = false }
    // First launch: the tour starts by itself, once (it can be replayed from the settings).
    LaunchedEffect(Unit) {
        if (!TourPrefs.seen(context)) {
            TourPrefs.markSeen(context)
            delay(600) // let the screen lay out so the buttons are known
            tour.start()
        }
    }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    CompositionLocalProvider(LocalTour provides tour) {
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            // The debug view needs the whole height: no bar there (toggle 🐞 again to get it back).
            if (!(tab == 0 && vm.mode == ViewMode.TIMELINE && vm.debug))
            // Landscape (timeline): a thinner bar without labels, to keep room for the timeline.
            NavigationBar(modifier = if (landscape) Modifier.height(56.dp) else Modifier) {
                Tab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        modifier = Modifier.tourTarget("nav_$i"),
                        selected = tab == i, onClick = { tab = i },
                        icon = { Text(t.icon) }, label = if (landscape) null else ({ Text(stringResource(t.label)) }),
                    )
                }
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (Tab.entries[tab]) {
            Tab.ENTRY -> DayScreen(vm, m)
            Tab.STATS -> Box(m) { SummaryScreen(vm) }
            Tab.MODES -> Box(m) { PresetsScreen(vm) }
            Tab.SETTINGS -> Box(m) { SettingsScreen(vm) }
        }
    }
    TourOverlay(tour)
    }
    }
}
