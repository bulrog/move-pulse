package com.movepulse.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Une journée (clé = date ISO `yyyy-MM-dd`) et son état de validation. */
@Entity(tableName = "day_record")
data class DayRecord(
    @PrimaryKey val date: String,
    val validated: Boolean = false,
    val validatedAtMillis: Long? = null,
)

/** Point de localisation horodaté collecté pendant un déplacement. */
@Entity(tableName = "location_point", indices = [Index("timestampMillis")])
data class LocationPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float? = null,
)

/**
 * Préréglage de transport.
 *
 * Convention explicite des facteurs : [emissionGPerKm] est exprimé **par véhicule** si
 * [perVehicle] = true (divisé ensuite par le nombre de passagers), sinon **par passager**.
 */
@Entity(tableName = "transport_preset")
data class TransportPreset(
    @PrimaryKey val id: String,
    val name: String,
    val emissionGPerKm: Double,
    val perVehicle: Boolean,
    val usesPassengers: Boolean,
    val typicalSpeedKmh: Double,
)

/** Segment de déplacement, détecté automatiquement ou ajouté manuellement. */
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
) {
    init {
        require(startMillis < endMillis) { "début doit être < fin" }
        require(passengers >= 1) { "passengers doit être >= 1" }
    }
}

/** Réglages de l'application (ligne unique, id = 1). */
@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 30,
)
