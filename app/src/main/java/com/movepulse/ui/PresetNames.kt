package com.movepulse.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.movepulse.R
import com.movepulse.data.DefaultPresets
import com.movepulse.data.TransportPreset

/**
 * Names of the built-in modes. The database keeps the English name; as long as a built-in mode still has that name
 * it is shown in the language of the app. A name the user typed is shown as typed.
 */
object PresetNames {
    private val resources = mapOf(
        DefaultPresets.MY_CAR to R.string.mode_my_car,
        DefaultPresets.OTHER_CAR to R.string.mode_other_car,
        DefaultPresets.TGV to R.string.mode_tgv,
        DefaultPresets.DIESEL_TRAIN to R.string.mode_diesel_train,
        DefaultPresets.BUS to R.string.mode_bus,
        DefaultPresets.METRO_TRAM to R.string.mode_metro_tram,
        DefaultPresets.BIKE to R.string.mode_bike,
        DefaultPresets.WALK to R.string.mode_walk,
        DefaultPresets.RUNNING to R.string.mode_running,
        DefaultPresets.PLANE to R.string.mode_plane,
    )

    fun display(context: Context, id: String, name: String): String {
        val res = resources[id] ?: return name
        return if (name == DefaultPresets.all.firstOrNull { it.id == id }?.name) context.getString(res) else name
    }

    fun display(context: Context, p: TransportPreset) = display(context, p.id, p.name)

    /** The name to store: a built-in name typed back unchanged in the current language goes back to the English default. */
    fun toStored(context: Context, id: String, typed: String): String {
        val res = resources[id] ?: return typed
        val english = DefaultPresets.all.firstOrNull { it.id == id }?.name ?: return typed
        return if (typed == context.getString(res)) english else typed
    }
}

@Composable
fun TransportPreset.displayName(): String = PresetNames.display(LocalContext.current, this)

@Composable
fun presetDisplayName(id: String, name: String): String = PresetNames.display(LocalContext.current, id, name)
