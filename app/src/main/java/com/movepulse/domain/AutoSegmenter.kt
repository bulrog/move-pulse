package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.LocationPoint
import com.movepulse.data.TripSegment

/** All the tunable thresholds of the detection, in one place (provisional: to be tuned on real recordings). */
data class Thresholds(
    val stillKmh: Double = 1.5,
    val walkMaxKmh: Double = 7.0,
    val walkMinMeanKmh: Double = 2.5,
    val runMedianMaxKmh: Double = 13.0,
    val runP90MaxKmh: Double = 16.0,
    val runMaxKmh: Double = 20.0,
    val bikeMedianMinKmh: Double = 12.0,
    val bikeP90MaxKmh: Double = 35.0,
    val carMaxKmh: Double = 35.0,
    val carMedianKmh: Double = 25.0,
    val maxPointGapMs: Long = 10 * 60_000L,
    val mergeStopMs: Long = 5 * 60_000L,
    val minSegmentMs: Long = 2 * 60_000L,
    val minSegmentKm: Double = 0.1,
    val minExtentM: Double = 150.0,
    val smoothing: Int = 5,
)

/**
 * Proposes a first segmentation of a day from raw GPS points: periods of movement, each classified as
 * walking, running, cycling or car from statistics of its smoothed speeds. The user then adjusts everything by hand.
 */
/**
 * Reported accuracy (metres) from which a point is not trusted. Coarse network fixes (200–600 m) jump around while
 * stationary, and an accuracy of exactly 100 m turned out to be a placeholder for such fixes: in the first two days
 * all 5 points with exactly 100 m were out-and-back spikes of 167–722 m. So 100 m itself is excluded.
 */
const val MAX_ACCURACY_M = 100f

/** Drops imprecise points (accuracy of [maxAccuracyM] or worse). Points without accuracy information are kept. */
fun usablePoints(points: List<LocationPoint>, maxAccuracyM: Float = MAX_ACCURACY_M): List<LocationPoint> =
    points.filter { (it.accuracyMeters ?: 0f) < maxAccuracyM }

object AutoSegmenter {
    private enum class Cls { SLOW, FAST }
    private enum class Mode { WALK, RUN, BIKE, CAR }

    private fun presetOf(m: Mode) = when (m) {
        Mode.WALK -> DefaultPresets.WALK
        Mode.RUN -> DefaultPresets.RUNNING
        Mode.BIKE -> DefaultPresets.BIKE
        Mode.CAR -> DefaultPresets.MY_CAR
    }

    private fun percentile(sorted: List<Double>, p: Double) = sorted[((sorted.size - 1) * p).toInt()]

    /** Largest distance between two points of [run], in metres (subsampled for very long runs). */
    internal fun extentM(run: List<LocationPoint>): Double {
        val step = (run.size / 250).coerceAtLeast(1)
        val sample = run.filterIndexed { i, _ -> i % step == 0 }
        var best = 0.0
        for (i in sample.indices) for (j in i + 1 until sample.size) {
            best = maxOf(best, Calculations.haversineKm(sample[i].latitude, sample[i].longitude, sample[j].latitude, sample[j].longitude))
        }
        return best * 1000
    }

    /** Speed (km/h) between each pair of consecutive points; null when the pair is a recording gap. */
    private fun pairSpeeds(pts: List<LocationPoint>, th: Thresholds): List<Double?> = pts.zipWithNext { a, b ->
        val dt = b.timestampMillis - a.timestampMillis
        if (dt <= 0 || dt > th.maxPointGapMs) null
        else Calculations.haversineKm(a.latitude, a.longitude, b.latitude, b.longitude) / (dt / 3_600_000.0)
    }

    /** Median of the neighbouring speeds: removes isolated GPS spikes. */
    private fun smooth(speeds: List<Double?>, th: Thresholds): List<Double?> = speeds.indices.map { i ->
        if (speeds[i] == null) null
        else {
            val window = (i - th.smoothing / 2..i + th.smoothing / 2).mapNotNull { speeds.getOrNull(it) }.sorted()
            window[window.size / 2]
        }
    }

    /** One interval between two points: its end time, raw speed and smoothed speed (null = recording gap). */
    data class SpeedSample(val timeMillis: Long, val rawKmh: Double?, val smoothedKmh: Double?)

    /** The speeds the detector works on, for display (charts in the in-app documentation). */
    fun speedProfile(points: List<LocationPoint>, th: Thresholds = Thresholds()): List<SpeedSample> {
        val pts = points.sortedBy { it.timestampMillis }
        val raw = pairSpeeds(pts, th)
        val sm = smooth(raw, th)
        return raw.indices.map { SpeedSample(pts[it + 1].timestampMillis, raw[it], sm[it]) }
    }

    /** Segments (with id 0 and manual = false) for the day [dayDate]. */
    fun segment(points: List<LocationPoint>, dayDate: String, th: Thresholds = Thresholds()): List<TripSegment> {
        val pts = points.sortedBy { it.timestampMillis }
        if (pts.size < 2) return emptyList()

        // One entry per consecutive pair of points; null speed = recording gap.
        val speeds = pairSpeeds(pts, th)
        val smoothed = smooth(speeds, th)
        // null = gap, STILL = null class marker below
        val classes: List<Cls?> = smoothed.map { v ->
            when {
                v == null || v < th.stillKmh -> null
                v < th.walkMaxKmh -> Cls.SLOW
                else -> Cls.FAST
            }
        }

        // Runs of movement: (class, first pair, last pair)
        data class Run(val cls: Cls, var from: Int, var to: Int)
        val runs = mutableListOf<Run>()
        var i = 0
        while (i < classes.size) {
            val c = classes[i]
            if (c == null) { i++; continue }
            var j = i
            while (j + 1 < classes.size && classes[j + 1] == c) j++
            runs += Run(c, i, j)
            i = j + 1
        }
        // Tiny blips of "movement" (a GPS jitter lasting under a minute) are not movement: dropping them keeps
        // them from bridging two real runs and restarting the stop timer below.
        val blipMs = 60_000L
        runs.removeAll { it.cls == Cls.SLOW && pts[it.to + 1].timestampMillis - pts[it.from].timestampMillis < blipMs }

        // Short stops (not recording gaps) do not split a trip of the same class.
        val merged = mutableListOf<Run>()
        for (r in runs) {
            // A crawl (slow movement, e.g. creeping in a traffic jam) of at most mergeStopMs between two fast runs
            // belongs to the same trip: drop the slow runs after the last fast one and bridge to it.
            if (r.cls == Cls.FAST) {
                var k = merged.size - 1
                while (k >= 0 && merged[k].cls == Cls.SLOW) k--
                if (k >= 0 && k < merged.size - 1) {
                    val pf = merged[k]
                    val gapFree = (pf.to + 1 until r.from).all { smoothed[it] != null }
                    val spanMs = pts[r.from].timestampMillis - pts[pf.to + 1].timestampMillis
                    if (gapFree && spanMs <= th.mergeStopMs) {
                        pf.to = r.to
                        while (merged.size > k + 1) merged.removeAt(merged.size - 1)
                        continue
                    }
                }
            }
            val prev = merged.lastOrNull()
            val between = if (prev != null) (prev.to + 1 until r.from) else IntRange.EMPTY
            val onlyStill = between.all { smoothed[it] != null }
            val stopMs = if (prev != null) pts[r.from].timestampMillis - pts[prev.to + 1].timestampMillis else Long.MAX_VALUE
            if (prev != null && prev.cls == r.cls && onlyStill && stopMs <= th.mergeStopMs) prev.to = r.to
            else merged += r.copy()
        }

        // The smoothing can label a long stop next to a fast run as "fast" (it is averaged with the fast neighbours).
        // Trim the ends of a fast run while the raw speed between two points is below the still threshold.
        for (r in merged) {
            if (r.cls != Cls.FAST) continue
            while (r.from < r.to && (speeds[r.from] ?: Double.MAX_VALUE) < th.stillKmh) r.from++
            while (r.to > r.from && (speeds[r.to] ?: Double.MAX_VALUE) < th.stillKmh) r.to--
        }

        val result = mutableListOf<TripSegment>()
        for (r in merged) {
            val run = pts.subList(r.from, r.to + 2)
            val start = run.first().timestampMillis
            val end = run.last().timestampMillis
            val km = Calculations.pathDistanceKm(run)
            if (end - start < th.minSegmentMs || km < th.minSegmentKm) continue
            if (extentM(run) < th.minExtentM) continue

            val moving = (r.from..r.to).mapNotNull { smoothed[it] }.filter { it >= th.stillKmh }.sorted()
            val median = moving[moving.size / 2]
            val p90 = percentile(moving, 0.9)
            val max = moving.last()
            val meanKmh = km / ((end - start) / 3_600_000.0)

            val mode = if (r.cls == Cls.SLOW) {
                if (meanKmh < th.walkMinMeanKmh) continue
                Mode.WALK
            } else when {
                max > th.carMaxKmh || median > th.carMedianKmh -> Mode.CAR
                median < th.runMedianMaxKmh && p90 <= th.runP90MaxKmh && max <= th.runMaxKmh -> Mode.RUN
                median >= th.bikeMedianMinKmh && p90 <= th.bikeP90MaxKmh -> Mode.BIKE
                else -> Mode.CAR
            }
            result += TripSegment(
                dayDate = dayDate, startMillis = start, endMillis = end,
                distanceKm = km, presetId = presetOf(mode),
            )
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
