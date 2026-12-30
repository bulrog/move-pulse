package com.movepulse.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.movepulse.data.DefaultPresets

private val CUSTOM_COLORS = listOf(Color(0xFFD81B60), Color(0xFF00ACC1), Color(0xFF7CB342), Color(0xFF5E35B1), Color(0xFFF4511E), Color(0xFF8D6E63))

fun presetColor(presetId: String): Color = when (presetId) {
    DefaultPresets.MY_CAR -> Color(0xFF1E88E5)
    DefaultPresets.OTHER_CAR -> Color(0xFF8E24AA)
    DefaultPresets.TGV -> Color(0xFFE53935)
    DefaultPresets.DIESEL_TRAIN -> Color(0xFF6D4C41)
    DefaultPresets.BIKE -> Color(0xFF2E7D32)
    DefaultPresets.WALK -> Color(0xFFFFB300)
    DefaultPresets.RUNNING -> Color(0xFFEF6C00)
    DefaultPresets.PLANE -> Color(0xFF546E7A)
    DefaultPresets.BUS -> Color(0xFF00897B)
    DefaultPresets.METRO_TRAM -> Color(0xFF3949AB)
    // a mode added by the user: one stable colour from a small palette
    else -> CUSTOM_COLORS[Math.floorMod(presetId.hashCode(), CUSTOM_COLORS.size)]
}

fun onPresetColor(color: Color): Color = if (color.luminance() > 0.5f) Color.Black else Color.White
