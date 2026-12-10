package com.movepulse.domain

import com.movepulse.data.DayRecord
import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset
import com.movepulse.data.TripSegment
import java.time.LocalDate

/** One line of the day list. */
data class DayListItem(
    val date: LocalDate,
    val segmentCount: Int,
    val km: Double,
    val co2Grams: Double,
    val validated: Boolean,
    val hasPoints: Boolean,
)

object DayHistory {
    /**
     * Days that have segments or recorded points, plus [today], newest first.
     * A day with points but no segment has not been analysed yet.
     */
    fun build(
        segments: List<TripSegment>,
        records: List<DayRecord>,
        pointDates: Collection<String>,
        presets: List<TransportPreset>,
        today: LocalDate,
        factors: List<PresetVersion> = emptyList(),
    ): List<DayListItem> {
        val byId = presets.associateBy { it.id }
        val segsByDay = segments.groupBy { it.dayDate }
        val validated = records.filter { it.validated }.map { it.date }.toSet()
        val points = pointDates.toSet()
        val keys = (segsByDay.keys + points + today.toString())
        return keys.mapNotNull { key ->
            val date = runCatching { LocalDate.parse(key) }.getOrNull() ?: return@mapNotNull null
            val segs = segsByDay[key].orEmpty()
            DayListItem(
                date = date,
                segmentCount = segs.size,
                km = segs.sumOf { it.distanceKm },
                co2Grams = segs.sumOf { s -> byId[s.presetId]?.let { DayValidation.segmentCo2(s, PresetVersions.at(it, factors, s.dayDate)) } ?: 0.0 },
                validated = key in validated,
                hasPoints = key in points,
            )
        }.sortedByDescending { it.date }
    }
}
