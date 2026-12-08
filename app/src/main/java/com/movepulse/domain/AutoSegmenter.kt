package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.LocationPoint
import com.movepulse.data.TripSegment

/**
 * Proposes a first segmentation of a day from raw GPS points: periods of movement, classified as
 * walking or vehicle from the (smoothed) speed. The user then adjusts everything by hand.
 */
object AutoSegmenter {
    private const val STILL_KMH = 1.5
    private const val WALK_MAX_KMH = 7.0
    private const val MAX_POINT_GAP_MS = 10 * 60_000L
    private const val MIN_SEGMENT_MS = 2 * 60_000L
    private const val MIN_SEGMENT_KM = 0.1
    private const val SMOOTHING = 5

    private enum class Mode { STILL, WALK, VEHICLE }

    private fun modeOf(kmh: Double) = when {
        kmh < STILL_KMH -> Mode.STILL
        kmh < WALK_MAX_KMH -> Mode.WALK
        else -> Mode.VEHICLE
    }

    private fun presetOf(mode: Mode) = if (mode == Mode.WALK) DefaultPresets.WALK else DefaultPresets.MY_CAR

    /** Segments (with id 0 and manual = false) for the day [dayDate]. */
    fun segment(points: List<LocationPoint>, dayDate: String): List<TripSegment> {
        val pts = points.sortedBy { it.timestampMillis }
        if (pts.size < 2) return emptyList()

        // One entry per consecutive pair of points; null speed = recording gap.
        val speeds = pts.zipWithNext { a, b ->
            val dt = b.timestampMillis - a.timestampMillis
            if (dt <= 0 || dt > MAX_POINT_GAP_MS) null
            else Calculations.haversineKm(a.latitude, a.longitude, b.latitude, b.longitude) / (dt / 3_600_000.0)
        }
        val smoothed = speeds.indices.map { i ->
            if (speeds[i] == null) null
            else {
                val window = (i - SMOOTHING / 2..i + SMOOTHING / 2).mapNotNull { speeds.getOrNull(it) }.sorted()
                window[window.size / 2]
            }
        }
        val modes = smoothed.map { it?.let(::modeOf) }

        val result = mutableListOf<TripSegment>()
        var i = 0
        while (i < modes.size) {
            val mode = modes[i]
            if (mode == null || mode == Mode.STILL) { i++; continue }
            var j = i
            while (j + 1 < modes.size && modes[j + 1] == mode) j++
            // pairs i..j  <=> points i..j+1
            val run = pts.subList(i, j + 2)
            val start = run.first().timestampMillis
            val end = run.last().timestampMillis
            val km = Calculations.pathDistanceKm(run)
            if (end - start >= MIN_SEGMENT_MS && km >= MIN_SEGMENT_KM) {
                result += TripSegment(
                    dayDate = dayDate, startMillis = start, endMillis = end,
                    distanceKm = km, presetId = presetOf(mode),
                )
            }
            i = j + 1
        }
        return result
    }
}

/** Adds the [proposed] segments to [existing], keeping only the parts that fall in free time. */
fun fillFreeTime(
    existing: List<TripSegment>,
    proposed: List<TripSegment>,
    points: List<LocationPoint>,
    nextId: () -> Long,
    minMillis: Long = SegmentOps.MINUTE,
): List<TripSegment> {
    val busy = existing.sortedBy { it.startMillis }
    val added = mutableListOf<TripSegment>()
    for (p in proposed) {
        var pieces = listOf(p.startMillis to p.endMillis)
        for (e in busy) {
            pieces = pieces.flatMap { (s, t) ->
                if (e.endMillis <= s || e.startMillis >= t) listOf(s to t)
                else listOfNotNull(
                    (s to e.startMillis).takeIf { e.startMillis > s },
                    (e.endMillis to t).takeIf { t > e.endMillis },
                )
            }
        }
        for ((s, t) in pieces) {
            if (t - s < minMillis) continue
            val whole = s == p.startMillis && t == p.endMillis
            added += p.copy(
                id = nextId(), startMillis = s, endMillis = t,
                distanceKm = if (whole) p.distanceKm else SegmentOps.gpsDistanceKm(points, s, t) ?: 0.0,
            )
        }
    }
    return (existing + added).sortedBy { it.startMillis }
}
