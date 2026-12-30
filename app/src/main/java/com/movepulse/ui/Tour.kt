package com.movepulse.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.movepulse.R

/** One step of the quick tour: [target] is the id given to [tourTarget] (null = centred message, no highlight). */
internal class TourStep(val target: String?, val title: Int, val text: Int)

internal val STEPS = listOf(
    TourStep(null, R.string.tour_welcome_title, R.string.tour_welcome_text),
    TourStep("nav_0", R.string.tour_entry_title, R.string.tour_entry_text),
    TourStep("card", R.string.tour_card_title, R.string.tour_card_text),
    TourStep("add", R.string.tour_add_title, R.string.tour_add_text),
    TourStep("refresh", R.string.tour_refresh_title, R.string.tour_refresh_text),
    TourStep("view", R.string.tour_view_title, R.string.tour_view_text),
    TourStep("nav_1", R.string.tour_stats_title, R.string.tour_stats_text),
    TourStep("nav_2", R.string.tour_modes_title, R.string.tour_modes_text),
    TourStep("help", R.string.tour_help_title, R.string.tour_help_text),
    TourStep("nav_3", R.string.tour_settings_title, R.string.tour_settings_text),
)

/** Remembers that the tour was shown once, so it only starts by itself on the first launch. */
object TourPrefs {
    private fun prefs(context: Context) = context.getSharedPreferences("tour", Context.MODE_PRIVATE)
    fun seen(context: Context) = prefs(context).getBoolean("seen", false)
    fun markSeen(context: Context) = prefs(context).edit().putBoolean("seen", true).apply()
}

/** State of the tour; the screens register the buttons to highlight with [tourTarget]. */
class TourController {
    internal val targets = mutableStateMapOf<String, Rect>()
    internal var step by mutableIntStateOf(-1)
    /** Set by the main screen: goes back to the Entry tab (list view) so that the targets are visible. */
    var prepare: () -> Unit = {}

    val active get() = step >= 0
    fun start() { prepare(); step = 0 }
    internal fun finish() { step = -1 }

    /** Steps whose button is not on screen (e.g. no trip card on an empty day) are left out. */
    internal fun steps() = STEPS.filter { it.target == null || targets.containsKey(it.target) }
}

val LocalTour = staticCompositionLocalOf<TourController?> { null }

/** Marks a composable as something the tour can point at. */
fun Modifier.tourTarget(id: String): Modifier = composed {
    val tour = LocalTour.current
    DisposableEffect(tour, id) { onDispose { tour?.targets?.remove(id) } }
    if (tour == null) this else onGloballyPositioned { tour.targets[id] = it.boundsInRoot() }
}

/** Dark layer with a hole around the current target, and a bubble explaining it. */
@Composable
fun TourOverlay(tour: TourController) {
    if (!tour.active) return
    val steps = tour.steps()
    val index = tour.step.coerceAtMost(steps.lastIndex)
    val step = steps[index]
    val rect = step.target?.let { tour.targets[it] }
    var size by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val pad = with(density) { 6.dp.toPx() }
    val last = index == steps.lastIndex

    Box(
        Modifier.fillMaxSize().onSizeChanged { size = it }
            // swallow every touch so the app below cannot be used during the tour
            .pointerInput(Unit) { detectTapGestures { } }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawBehind {
                drawRect(Color.Black.copy(alpha = 0.72f))
                if (rect != null) {
                    drawRoundRect(
                        Color.Transparent,
                        topLeft = rect.topLeft.copy(x = rect.left - pad, y = rect.top - pad),
                        size = Size(rect.width + 2 * pad, rect.height + 2 * pad),
                        cornerRadius = CornerRadius(with(density) { 16.dp.toPx() }),
                        blendMode = BlendMode.Clear,
                    )
                }
            },
    ) {
        // bubble below the target when it is in the top half, above it otherwise (centred for the welcome step)
        val belowTarget = rect != null && rect.center.y < size.height / 2f
        val align = when {
            rect == null -> Alignment.Center
            belowTarget -> Alignment.TopCenter
            else -> Alignment.BottomCenter
        }
        val topPad = if (rect != null && belowTarget) with(density) { (rect.bottom + pad).toDp() } + 12.dp else 0.dp
        val bottomPad = if (rect != null && !belowTarget) with(density) { (size.height - rect.top + pad).toDp() } + 12.dp else 0.dp
        Card(Modifier.align(align).padding(start = 16.dp, end = 16.dp, top = topPad, bottom = bottomPad).fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(step.title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(step.text), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    if (last) Text("${index + 1}/${steps.size}", style = MaterialTheme.typography.labelMedium)
                    else TextButton(onClick = { tour.finish() }) { Text(stringResource(R.string.tour_skip)) }
                    if (!last) Text("${index + 1}/${steps.size}", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { if (last) tour.finish() else tour.step = index + 1 }) {
                        Text(stringResource(if (last) R.string.tour_done else R.string.tour_next))
                    }
                }
            }
        }
    }
}
