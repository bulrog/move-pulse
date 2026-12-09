package com.movepulse.domain

import com.movepulse.data.LocationPoint
import com.movepulse.data.TransportPreset
import com.movepulse.data.TripSegment

/** Totals for one preset. */
data class PresetTotal(val preset: TransportPreset, val km: Double, val minutes: Long, val co2Grams: Double)

/** A problem found while validating a day. */
sealed class DayIssue {
    data class Gap(val startMillis: Long, val endMillis: Long) : DayIssue()
    data class Overlap(val firstIndex: Int) : DayIssue()
    data class ZeroDistance(val segmentId: Long) : DayIssue()
    data object Empty : DayIssue()
}

data class DaySummary(
    val totalKm: Double,
    val totalCo2Grams: Double,
    val byPreset: List<PresetTotal>,
    val issues: List<DayIssue>,
) {
    val isValid get() = issues.isEmpty()
}

object DayValidation {
    fun segmentCo2(seg: TripSegment, preset: TransportPreset) =
        Calculations.co2Grams(preset, seg.distanceKm, seg.passengers)

    /** Gaps shorter than this displacement are considered time spent in one place (see [isStationary]). */
    const val STATIONARY_RADIUS_M = 150.0

    /**
     * Was the phone in the same place during [startMillis]..[endMillis]? True when the last point recorded
     * at or before the start and the first one at or after the end are less than [STATIONARY_RADIUS_M] apart.
     * No recorded points around the gap means we cannot tell: it stays "no data".
     */
    fun isStationary(points: List<LocationPoint>, startMillis: Long, endMillis: Long): Boolean {
        val before = points.filter { it.timestampMillis <= startMillis }.maxByOrNull { it.timestampMillis } ?: return false
        val after = points.filter { it.timestampMillis >= endMillis }.minByOrNull { it.timestampMillis } ?: return false
        val m = Calculations.haversineKm(before.latitude, before.longitude, after.latitude, after.longitude) * 1000
        return m < STATIONARY_RADIUS_M
    }

    fun summarize(
        segments: List<TripSegment>,
        presets: List<TransportPreset>,
        points: List<LocationPoint> = emptyList(),
    ): DaySummary {
        val sorted = segments.sortedBy { it.startMillis }
        val byId = presets.associateBy { it.id }
        val totals = sorted.groupBy { it.presetId }.mapNotNull { (id, segs) ->
            val p = byId[id] ?: return@mapNotNull null
            PresetTotal(
                p, segs.sumOf { it.distanceKm },
                segs.sumOf { (it.endMillis - it.startMillis) / 60_000 },
                segs.sumOf { segmentCo2(it, p) },
            )
        }.sortedByDescending { it.co2Grams }

        val issues = mutableListOf<DayIssue>()
        if (sorted.isEmpty()) issues += DayIssue.Empty
        sorted.zipWithNext().forEachIndexed { i, (a, b) ->
            when {
                b.startMillis < a.endMillis -> issues += DayIssue.Overlap(i)
                b.startMillis > a.endMillis && !isStationary(points, a.endMillis, b.startMillis) ->
                    issues += DayIssue.Gap(a.endMillis, b.startMillis)
            }
        }
        sorted.filter { it.distanceKm <= 0.0 && (byId[it.presetId]?.typicalSpeedKmh ?: 0.0) > 0.0 }
            .forEach { issues += DayIssue.ZeroDistance(it.id) }
        return DaySummary(totals.sumOf { it.km }, totals.sumOf { it.co2Grams }, totals, issues)
    }
}
