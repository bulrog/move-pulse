package com.movepulse.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A day (key = ISO date `yyyy-MM-dd`) and its validation state. */
@Entity(tableName = "day_record")
data class DayRecord(
    @PrimaryKey val date: String,
    val validated: Boolean = false,
    val validatedAtMillis: Long? = null,
)

/** Timestamped location point collected during a trip. */
@Entity(tableName = "location_point", indices = [Index("timestampMillis")])
data class LocationPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float? = null,
)

/**
 * Transport preset.
 *
 * Explicit factor convention: [emissionGPerKm] is expressed **per vehicle** if
 * [perVehicle] = true (then divided by the number of passengers), otherwise **per passenger**.
 */
@Entity(tableName = "transport_preset")
data class TransportPreset(
    @PrimaryKey val id: String,
    val name: String,
    val emissionGPerKm: Double,
    val perVehicle: Boolean,
    val usesPassengers: Boolean,
    val typicalSpeedKmh: Double,
    /** Hidden from the selectors; trips already using it keep showing it. */
    val hidden: Boolean = false,
    /** Trips of this mode count in the modal-shift summary unless the user turns them off. */
    val shiftByDefault: Boolean = false,
)

/**
 * A version of a mode: from [validFrom] (a local date, yyyy-MM-dd) it has this name, CO₂ factor, typical speed and options.
 * Before the first version, the values stored in the preset itself apply. Trips use the version of their day.
 */
@Entity(
    tableName = "preset_version",
    primaryKeys = ["presetId", "validFrom"],
    foreignKeys = [ForeignKey(TransportPreset::class, ["id"], ["presetId"], onDelete = ForeignKey.CASCADE)],
)
data class PresetVersion(
    val presetId: String,
    val validFrom: String,
    val name: String,
    val emissionGPerKm: Double,
    val typicalSpeedKmh: Double,
    val perVehicle: Boolean,
    val shiftByDefault: Boolean,
    /** When the edit was made (for the history view). */
    val changedAtMillis: Long,
)

/** Trip segment, either auto-detected or added manually. */
@Entity(
    tableName = "trip_segment",
    foreignKeys = [
        ForeignKey(DayRecord::class, ["date"], ["dayDate"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TransportPreset::class, ["id"], ["presetId"]),
    ],
    indices = [Index("dayDate"), Index("presetId")],
)
data class TripSegment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayDate: String,
    val startMillis: Long,
    val endMillis: Long,
    val distanceKm: Double,
    val presetId: String,
    val passengers: Int = 1,
    val manual: Boolean = false,
    /**
     * The user's choice to count this trip (or not) in the modal-shift summary; null = the default of its mode
     * (on for walking and bike, off for the others). See PeriodSummaries.counts.
     */
    val modalShiftOverride: Boolean? = null,
    /** Optional free note of the user about this trip (null = none). */
    val comment: String? = null,
) {
    init {
        require(startMillis < endMillis) { "start must be < end" }
        require(passengers >= 1) { "passengers must be >= 1" }
    }
}

/** Application settings (single row, id = 1). */
@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 30,
)
