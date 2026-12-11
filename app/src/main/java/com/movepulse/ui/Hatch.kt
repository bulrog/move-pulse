package com.movepulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

/**
 * Diagonal stripes drawn over the content: marks a trip that could replace the car
 * but is switched off for the modal shift.
 */
fun Modifier.hatched(on: Boolean, stripe: Color, spacingDp: Float = 9f, widthDp: Float = 2.5f): Modifier =
    if (!on) this else drawWithContent {
        drawContent()
        val gap = spacingDp.dp.toPx()
        val w = widthDp.dp.toPx()
        clipRect {
            var x = -size.height
            while (x < size.width) {
                drawLine(stripe, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = w)
                x += gap
            }
        }
    }

/** Small legend swatch, same look as a hatched block. */
@Composable
fun HatchSwatch(color: Color, stripe: Color) {
    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color).hatched(true, stripe, 5f, 1.5f))
}
