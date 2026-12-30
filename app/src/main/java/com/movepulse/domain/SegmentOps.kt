package com.movepulse.domain

import com.movepulse.data.LocationPoint
import com.movepulse.data.TripSegment
import kotlin.math.roundToLong

/** Pure operations on a day's list of segments (sorted by start time). */
object SegmentOps {
    const val MINUTE = 60_000L

    enum class RangeError { START_NOT_BEFORE_END, OVERLAP }

    /** GPS distance over [start, end], or null when fewer than 2 points exist in the range. */
    fun gpsDistanceKm(points: List<LocationPoint>, start: Long, end: Long): Double? {
        val inRange = points.filter { it.timestampMillis in start..end }
        return if (inRange.size >= 2) Calculations.pathDistanceKm(inRange) else null
    }

    /**
     * Returns [seg] with a new time range and recomputed distance: from GPS when available,
     * otherwise (manual segments) the old distance scaled by the duration ratio.
     */
    fun withRange(seg: TripSegment, start: Long, end: Long, points: List<LocationPoint>): TripSegment {
        val scaled = seg.distanceKm * (end - start) / (seg.endMillis - seg.startMillis)
        // A manual trip keeps its own distance (scaled by the duration ratio) even if GPS points fall in the range
        // (a flight has points at the airports only); otherwise GPS, or the scaled distance when there is none.
        val distance = if (seg.manual) scaled else gpsDistanceKm(points, start, end) ?: scaled
        return seg.copy(startMillis = start, endMillis = end, distanceKm = distance)
    }

    fun validateRange(segments: List<TripSegment>, start: Long, end: Long, ignoreId: Long? = null): RangeError? = when {
        start >= end -> RangeError.START_NOT_BEFORE_END
        segments.any { it.id != ignoreId && Calculations.overlaps(start, end, it.startMillis, it.endMillis) } ->
            RangeError.OVERLAP
        else -> null
    }

    /** Whether a boundary slider makes sense between segment [i] and [i + 1]. */
    fun isContiguous(segments: List<TripSegment>, i: Int): Boolean =
        i in 0 until segments.size - 1 && segments[i].endMillis == segments[i + 1].startMillis

    /** Moves the boundary between [i] and [i + 1], keeping at least one minute in each. */
    fun moveBoundary(segments: List<TripSegment>, i: Int, newMillis: Long, points: List<LocationPoint>): List<TripSegment> {
        if (!isContiguous(segments, i)) return segments
        val a = segments[i]
        val b = segments[i + 1]
        val t = ((newMillis.toDouble() / MINUTE).roundToLong() * MINUTE)
            .coerceIn(a.startMillis + MINUTE, b.endMillis - MINUTE)
        if (t == a.endMillis) return segments
        return segments.toMutableList().also {
            it[i] = withRange(a, a.startMillis, t, points)
            it[i + 1] = withRange(b, t, b.endMillis, points)
        }
    }

    /**
     * Cell created by tapping an empty spot at [tapMillis]: a [stepMinutes]-long cell aligned on the
     * step grid, clipped to the surrounding segments / day bounds. Null if the tap is on a segment.
     */
    fun cellAround(segments: List<TripSegment>, tapMillis: Long, stepMinutes: Int, dayStart: Long, dayEnd: Long): Pair<Long, Long>? {
        val tap = tapMillis.coerceIn(dayStart, dayEnd - 1)
        if (segments.any { tap >= it.startMillis && tap < it.endMillis }) return null
        val stepMs = stepMinutes * MINUTE
        val cellStart = dayStart + Math.floorDiv(tap - dayStart, stepMs) * stepMs
        val prevEnd = segments.filter { it.endMillis <= tap }.maxOfOrNull { it.endMillis } ?: dayStart
        val nextStart = segments.filter { it.startMillis > tap }.minOfOrNull { it.startMillis } ?: dayEnd
        val start = maxOf(cellStart, prevEnd)
        val end = minOf(cellStart + stepMs, nextStart)
        return if (end - start >= MINUTE) start to end else null
    }

    /** Is the start (or end) edge of segment [i] next to a no-data zone (gap or day bound)? */
    fun isFreeEdge(segments: List<TripSegment>, i: Int, isEnd: Boolean): Boolean {
        val s = segments[i]
        return if (isEnd) segments.getOrNull(i + 1)?.let { it.startMillis > s.endMillis } ?: true
        else segments.getOrNull(i - 1)?.let { it.endMillis < s.startMillis } ?: true
    }

    /** Allowed range for a free edge: up to the neighbour (or day bounds), keeping at least one minute. */
    fun edgeLimits(segments: List<TripSegment>, i: Int, isEnd: Boolean, dayStart: Long, dayEnd: Long): Pair<Long, Long> {
        val s = segments[i]
        return if (isEnd) (s.startMillis + MINUTE) to (segments.getOrNull(i + 1)?.startMillis ?: dayEnd)
        else (segments.getOrNull(i - 1)?.endMillis ?: dayStart) to (s.endMillis - MINUTE)
    }

    /** Moves a free edge of segment [i] into the neighbouring no-data zone (or shrinks the segment). */
    fun moveEdge(
        segments: List<TripSegment>, i: Int, isEnd: Boolean, newMillis: Long,
        dayStart: Long, dayEnd: Long, points: List<LocationPoint>,
    ): List<TripSegment> {
        if (!isFreeEdge(segments, i, isEnd)) return segments
        val (lo, hi) = edgeLimits(segments, i, isEnd, dayStart, dayEnd)
        val t = ((newMillis.toDouble() / MINUTE).roundToLong() * MINUTE).coerceIn(lo, hi)
        val s = segments[i]
        val updated = if (isEnd) withRange(s, s.startMillis, t, points) else withRange(s, t, s.endMillis, points)
        return segments.toMutableList().also { it[i] = updated }
    }

    /** Splits segment [i] in two at its (minute-rounded) midpoint; [newId] is the second half's id. */
    fun split(segments: List<TripSegment>, i: Int, newId: Long, points: List<LocationPoint>): List<TripSegment> {
        val s = segments[i]
        if (s.endMillis - s.startMillis < 2 * MINUTE) return segments
        val mid = ((s.startMillis + s.endMillis) / 2 / MINUTE) * MINUTE
        val first = withRange(s, s.startMillis, mid, points)
        val second = withRange(s.copy(id = newId, comment = null), mid, s.endMillis, points)
        return segments.toMutableList().also {
            it[i] = first
            it.add(i + 1, second)
        }
    }

    /** Merges segment [i + 1] into [i] (keeps the first one's preset). */
    fun mergeWithNext(segments: List<TripSegment>, i: Int, points: List<LocationPoint>): List<TripSegment> {
        if (i !in 0 until segments.size - 1) return segments
        val a = segments[i]
        val b = segments[i + 1]
        val gps = gpsDistanceKm(points, a.startMillis, b.endMillis)
        val merged = a.copy(
            endMillis = b.endMillis,
            distanceKm = gps ?: (a.distanceKm + b.distanceKm),
            manual = a.manual && b.manual,
            comment = listOfNotNull(a.comment, b.comment).joinToString(" · ").ifEmpty { null },
        )
        return segments.toMutableList().also {
            it[i] = merged
            it.removeAt(i + 1)
        }
    }

    fun insertSorted(segments: List<TripSegment>, seg: TripSegment): List<TripSegment> =
        (segments + seg).sortedBy { it.startMillis }
}
