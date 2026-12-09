package com.movepulse.domain

import com.movepulse.data.LocationPoint
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

/**
 * Builds deterministic synthetic GPS recordings (one point every 30 s by default) with GPS noise,
 * so the detection rules can be tested without real data, and so the in-app "How detection works" examples
 * are produced by the real detector. Positions are in metres from an origin.
 */
class SyntheticTrack(startTime: String = "09:00", seed: Long = 42, private val stepS: Int = 30) {
    private val rng = Random(seed)
    private val lat0 = 50.0
    private val lon0 = 2.0
    private val mPerDegLat = 111_190.0
    private val mPerDegLon = 111_190.0 * cos(Math.toRadians(lat0))

    var tMillis: Long = LocalDate.of(2026, 1, 15).atTime(LocalTime.parse(startTime))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        private set
    private var x = 0.0
    private var y = 0.0
    val points = mutableListOf<LocationPoint>()

    private fun record(px: Double, py: Double, noiseM: Double) {
        points += LocationPoint(
            timestampMillis = tMillis,
            latitude = lat0 + (py + rng.nextGaussian() * noiseM) / mPerDegLat,
            longitude = lon0 + (px + rng.nextGaussian() * noiseM) / mPerDegLon,
            accuracyMeters = (noiseM * 2).toFloat(),
        )
    }

    /** Straight movement; [speed] gives the speed in km/h from the number of seconds since the start of the leg. */
    fun move(minutes: Double, bearingDeg: Double, noiseM: Double = 5.0, speed: (Double) -> Double): SyntheticTrack {
        val rad = Math.toRadians(bearingDeg)
        var s = 0.0
        while (s <= minutes * 60) {
            record(x, y, noiseM)
            val v = speed(s) / 3.6
            x += v * stepS * sin(rad)
            y += v * stepS * cos(rad)
            s += stepS
            tMillis += stepS * 1000L
        }
        return this
    }

    fun move(minutes: Double, bearingDeg: Double, kmh: Double, noiseM: Double = 5.0) =
        move(minutes, bearingDeg, noiseM) { kmh }

    /** Circular movement of the given radius at a constant speed. */
    fun loop(minutes: Double, radiusM: Double, kmh: Double, noiseM: Double = 5.0): SyntheticTrack {
        val cx = x + radiusM
        val cy = y
        var s = 0.0
        while (s <= minutes * 60) {
            val a = Math.PI + kmh / 3.6 * s / radiusM
            record(cx + radiusM * cos(a), cy + radiusM * sin(a), noiseM)
            s += stepS
            tMillis += stepS * 1000L
        }
        x = cx + radiusM * cos(Math.PI + kmh / 3.6 * minutes * 60 / radiusM)
        y = cy + radiusM * sin(Math.PI + kmh / 3.6 * minutes * 60 / radiusM)
        return this
    }

    /** Standing still: only GPS noise, no real movement. */
    fun still(minutes: Double, noiseM: Double = 14.0): SyntheticTrack {
        var s = 0.0
        while (s <= minutes * 60) { record(x, y, noiseM); s += stepS; tMillis += stepS * 1000L }
        return this
    }

    /** Wandering inside a small area (house, shop): slow movement within a ~40 x 30 m box. */
    fun wander(minutes: Double, noiseM: Double = 14.0): SyntheticTrack {
        var s = 0.0
        while (s <= minutes * 60) {
            record(x + 15 * sin(s / 37), y + 10 * cos(s / 23), noiseM)
            s += stepS; tMillis += stepS * 1000L
        }
        return this
    }

    /** No point recorded for [minutes] (the phone did not move or tracking was off). */
    fun gap(minutes: Double): SyntheticTrack { tMillis += (minutes * 60_000).toLong(); return this }

    fun build(): List<LocationPoint> = points.toList()
}
