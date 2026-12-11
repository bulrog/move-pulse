package com.movepulse.domain

import com.movepulse.data.TransportPreset

/** Validation of the preset edit form. */
object PresetForm {
    /** Which input is wrong (the UI shows a message in the user's language). */
    enum class Field { NAME, EMISSION, SPEED }

    sealed class Result {
        data class Ok(val preset: TransportPreset) : Result()
        data class Error(val field: Field, val message: String) : Result()
    }

    /** Builds [base] with the typed values, or says what is wrong. Decimal commas are accepted. */
    fun build(base: TransportPreset, name: String, emission: String, speed: String, perVehicle: Boolean, shiftByDefault: Boolean): Result {
        val n = name.trim()
        if (n.isEmpty()) return Result.Error(Field.NAME, "Enter a name.")
        val e = emission.trim().replace(',', '.').toDoubleOrNull()
        if (e == null || e < 0) return Result.Error(Field.EMISSION, "CO₂ must be a number of grams per km, 0 or more.")
        val v = speed.trim().replace(',', '.').toDoubleOrNull()
        if (v == null || v <= 0) return Result.Error(Field.SPEED, "Typical speed must be a number of km/h above 0.")
        return Result.Ok(base.copy(name = n, emissionGPerKm = e, typicalSpeedKmh = v, perVehicle = perVehicle, usesPassengers = perVehicle, shiftByDefault = shiftByDefault))
    }
}
