package com.movepulse.domain

import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset

/** What a mode was on a given day: the last version made on or before that day, else the values stored in the preset. */
object PresetVersions {
    private fun versionAt(preset: TransportPreset, history: List<PresetVersion>, date: String): PresetVersion? =
        history.filter { it.presetId == preset.id && it.validFrom <= date }.maxByOrNull { it.validFrom }

    fun emissionAt(preset: TransportPreset, history: List<PresetVersion>, date: String): Double =
        versionAt(preset, history, date)?.emissionGPerKm ?: preset.emissionGPerKm

    /** The preset with the name, factor, speed and options it had on [date]. */
    fun at(preset: TransportPreset, history: List<PresetVersion>, date: String): TransportPreset {
        val v = versionAt(preset, history, date) ?: return preset
        return preset.copy(
            name = v.name, emissionGPerKm = v.emissionGPerKm, typicalSpeedKmh = v.typicalSpeedKmh,
            perVehicle = v.perVehicle, usesPassengers = v.perVehicle, shiftByDefault = v.shiftByDefault,
        )
    }

    fun changes(preset: TransportPreset, history: List<PresetVersion>): List<PresetVersion> =
        history.filter { it.presetId == preset.id }.sortedBy { it.validFrom }

    /** A version holding the values of [p] from [validFrom]. */
    fun versionOf(p: TransportPreset, validFrom: String, changedAtMillis: Long) =
        PresetVersion(p.id, validFrom, p.name, p.emissionGPerKm, p.typicalSpeedKmh, p.perVehicle, p.shiftByDefault, changedAtMillis)

    /** Same editable values? (id and visibility are not versioned) */
    fun sameValues(a: TransportPreset, b: TransportPreset) =
        a.name == b.name && a.emissionGPerKm == b.emissionGPerKm && a.typicalSpeedKmh == b.typicalSpeedKmh &&
            a.perVehicle == b.perVehicle && a.shiftByDefault == b.shiftByDefault
}
