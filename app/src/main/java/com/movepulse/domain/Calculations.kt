package com.movepulse.domain

import com.movepulse.data.LocationPoint
import com.movepulse.data.TransportPreset
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Calculations {
    private const val EARTH_RADIUS_KM = 6371.0088

    /** Haversine distance between two points, in km. */
    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_KM * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Length of a path (points sorted by timestamp), in km. */
    fun pathDistanceKm(points: List<LocationPoint>): Double =
        points.sortedBy { it.timestampMillis }
            .zipWithNext { a, b -> haversineKm(a.latitude, a.longitude, b.latitude, b.longitude) }
            .sum()

    /** Average speed in km/h; 0 if the duration is zero. */
    fun averageSpeedKmh(distanceKm: Double, startMillis: Long, endMillis: Long): Double {
        val hours = (endMillis - startMillis) / 3_600_000.0
        return if (hours <= 0) 0.0 else distanceKm / hours
    }

    /** Quick distance estimate (km) for a manual segment without GPS. */
    fun estimateDistanceKm(preset: TransportPreset, startMillis: Long, endMillis: Long): Double =
        preset.typicalSpeedKmh * (endMillis - startMillis) / 3_600_000.0

    /** CO₂ emissions in grams for a segment. */
    fun co2Grams(preset: TransportPreset, distanceKm: Double, passengers: Int = 1): Double {
        val total = distanceKm * preset.emissionGPerKm
        val divisor = if (preset.perVehicle && preset.usesPassengers) passengers.coerceAtLeast(1) else 1
        return total / divisor
    }

    /** Do two time ranges [start, end) overlap? */
    fun overlaps(aStart: Long, aEnd: Long, bStart: Long, bEnd: Long): Boolean =
        aStart < bEnd && bStart < aEnd
}
