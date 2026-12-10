package com.movepulse.domain

import com.movepulse.data.PresetFactor
import com.movepulse.data.TransportPreset

/** The CO₂ factor of a mode on a given day: the last change made on or before that day, else the factor stored in the preset. */
object PresetFactors {
    fun emissionAt(preset: TransportPreset, history: List<PresetFactor>, date: String): Double =
        history.filter { it.presetId == preset.id && it.validFrom <= date }.maxByOrNull { it.validFrom }?.emissionGPerKm
            ?: preset.emissionGPerKm

    /** The preset with the factor it had on [date]. */
    fun at(preset: TransportPreset, history: List<PresetFactor>, date: String): TransportPreset =
        if (history.none { it.presetId == preset.id }) preset else preset.copy(emissionGPerKm = emissionAt(preset, history, date))

    fun changes(preset: TransportPreset, history: List<PresetFactor>): List<PresetFactor> =
        history.filter { it.presetId == preset.id }.sortedBy { it.validFrom }
}
