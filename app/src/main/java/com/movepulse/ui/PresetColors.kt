package com.movepulse.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.movepulse.data.DefaultPresets

fun presetColor(presetId: String): Color = when (presetId) {
    DefaultPresets.MY_CAR -> Color(0xFF1E88E5)
    DefaultPresets.OTHER_CAR -> Color(0xFF8E24AA)
    DefaultPresets.TGV -> Color(0xFFE53935)
    DefaultPresets.DIESEL_TRAIN -> Color(0xFF6D4C41)
    DefaultPresets.BIKE -> Color(0xFF2E7D32)
    DefaultPresets.WALK -> Color(0xFFFFB300)
    DefaultPresets.RUNNING -> Color(0xFFEF6C00)
    DefaultPresets.PLANE -> Color(0xFF546E7A)
    else -> Color.Gray
}

fun onPresetColor(color: Color): Color = if (color.luminance() > 0.5f) Color.Black else Color.White
