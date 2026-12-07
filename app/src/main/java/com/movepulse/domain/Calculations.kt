package com.movepulse.domain

import com.movepulse.data.LocationPoint
import com.movepulse.data.TransportPreset
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Calculations {
    private const val EARTH_RADIUS_KM = 6371.0088

    /** Distance haversine entre deux points, en km. */
    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_KM * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Longueur d'un tracé (points triés par horodatage), en km. */
    fun pathDistanceKm(points: List<LocationPoint>): Double =
        points.sortedBy { it.timestampMillis }
            .zipWithNext { a, b -> haversineKm(a.latitude, a.longitude, b.latitude, b.longitude) }
            .sum()

    /** Vitesse moyenne en km/h ; 0 si la durée est nulle. */
    fun averageSpeedKmh(distanceKm: Double, startMillis: Long, endMillis: Long): Double {
        val hours = (endMillis - startMillis) / 3_600_000.0
        return if (hours <= 0) 0.0 else distanceKm / hours
    }

    /** Estimation rapide de la distance (km) d'un segment manuel sans GPS. */
    fun estimateDistanceKm(preset: TransportPreset, startMillis: Long, endMillis: Long): Double =
        preset.typicalSpeedKmh * (endMillis - startMillis) / 3_600_000.0

    /** Émissions en grammes de CO₂ pour un segment. */
    fun co2Grams(preset: TransportPreset, distanceKm: Double, passengers: Int = 1): Double {
        val total = distanceKm * preset.emissionGPerKm
        val divisor = if (preset.perVehicle && preset.usesPassengers) passengers.coerceAtLeast(1) else 1
        return total / divisor
    }

    /** Deux plages horaires [start, end) se chevauchent-elles ? */
    fun overlaps(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean =
        aStart < bEnd && bStart < aEnd
}
