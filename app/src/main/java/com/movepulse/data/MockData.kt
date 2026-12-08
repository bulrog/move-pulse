package com.movepulse.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** Simulated day used until real collection is wired in (step 4). Contains a GPS gap at lunchtime. */
object MockData {
    private data class Leg(val from: String, val to: String, val speedKmh: Double, val bearingDeg: Double, val preset: String)

    private val legs = listOf(
        Leg("07:50", "08:10", 5.0, 20.0, DefaultPresets.WALK),
        Leg("08:10", "08:55", 40.0, 70.0, DefaultPresets.MY_CAR),
        Leg("08:55", "09:00", 5.0, 70.0, DefaultPresets.WALK),
        // 12:00-13:00: GPS gap (no points, no segment)
        Leg("17:30", "18:15", 40.0, 250.0, DefaultPresets.MY_CAR),
        Leg("18:15", "18:25", 5.0, 200.0, DefaultPresets.WALK),
    )

    fun epochMillis(date: LocalDate, time: String): Long =
        date.atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun build(date: LocalDate): Pair<List<LocationPoint>, List<TripSegment>> {
        val points = mutableListOf<LocationPoint>()
        val segments = mutableListOf<TripSegment>()
        var lat = 50.7289 // near Cassel, FR
        var lon = 2.4885
        legs.forEachIndexed { index, leg ->
            val start = epochMillis(date, leg.from)
            val end = epochMillis(date, leg.to)
            val stepKm = leg.speedKmh / 60.0
            val rad = Math.toRadians(leg.bearingDeg)
            var t = start
            while (t <= end) {
                points += LocationPoint(timestampMillis = t, latitude = lat, longitude = lon, accuracyMeters = 10f)
                lat += stepKm * cos(rad) / 111.19
                lon += stepKm * sin(rad) / (111.19 * cos(Math.toRadians(lat)))
                t += 60_000L
            }
            // the last step overshoots by one minute; fine for mock data
            segments += TripSegment(
                id = index + 1L, dayDate = date.toString(), startMillis = start, endMillis = end,
                distanceKm = 0.0, presetId = leg.preset,
            )
        }
        val withDistance = segments.map {
            it.copy(
                distanceKm = com.movepulse.domain.SegmentOps.gpsDistanceKm(points, it.startMillis, it.endMillis) ?: 0.0,
            )
        }
        return points to withDistance
    }
}
