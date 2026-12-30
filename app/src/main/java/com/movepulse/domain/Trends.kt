package com.movepulse.domain

import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset
import com.movepulse.data.TripSegment
import java.time.LocalDate

enum class TrendScale { DAYS_7, DAYS_30, MONTHS_12 }
enum class TrendMetric { CO2, KM }
enum class TrendGrouping { SHIFT, MODE }

/** One bar of the trend chart: a day (or a month) split into [parts] by series key. */
data class TrendBar(val start: LocalDate, val endInclusive: LocalDate, val parts: Map<String, Double>, val trips: Int) {
    val total get() = parts.values.sum()
    fun visibleTotal(hidden: Set<String>) = parts.filterKeys { it !in hidden }.values.sum()
}

data class Trend(val bars: List<TrendBar>, val series: List<String>)

/** Data of the trend chart: CO₂ or kilometres per day / month, split by "counted in modal shift or not" or by mode. */
object Trends {
    const val SHIFT_COUNTED = "shift"
    const val SHIFT_OTHER = "other"

    /** The (start, end) of every bar, oldest first, ending on [today]. */
    fun buckets(scale: TrendScale, today: LocalDate): List<Pair<LocalDate, LocalDate>> = when (scale) {
        TrendScale.DAYS_7 -> (6 downTo 0).map { today.minusDays(it.toLong()).let { d -> d to d } }
        TrendScale.DAYS_30 -> (29 downTo 0).map { today.minusDays(it.toLong()).let { d -> d to d } }
        TrendScale.MONTHS_12 -> (11 downTo 0).map {
            val first = today.withDayOfMonth(1).minusMonths(it.toLong())
            first to first.plusMonths(1).minusDays(1)
        }
    }

    fun build(
        segments: List<TripSegment>,
        presets: List<TransportPreset>,
        history: List<PresetVersion>,
        validatedDates: Set<String>,
        validatedOnly: Boolean,
        scale: TrendScale,
        today: LocalDate,
        metric: TrendMetric,
        grouping: TrendGrouping,
    ): Trend {
        val byId = presets.associateBy { it.id }
        val car = byId[PeriodSummaries.CAR_PRESET]
        val buckets = buckets(scale, today)
        val parts = List(buckets.size) { mutableMapOf<String, Double>() }
        val trips = IntArray(buckets.size)
        val first = buckets.first().first
        for (s in segments) {
            if (validatedOnly && s.dayDate !in validatedDates) continue
            val date = runCatching { LocalDate.parse(s.dayDate) }.getOrNull() ?: continue
            if (date < first || date > today) continue
            val index = buckets.indexOfFirst { date >= it.first && date <= it.second }.takeIf { it >= 0 } ?: continue
            val preset = byId[s.presetId]?.let { PresetVersions.at(it, history, s.dayDate) } ?: continue
            val value = if (metric == TrendMetric.KM) s.distanceKm else DayValidation.segmentCo2(s, preset)
            val key = when (grouping) {
                TrendGrouping.MODE -> s.presetId
                TrendGrouping.SHIFT ->
                    if (car != null && PeriodSummaries.counts(s, preset, PresetVersions.at(car, history, s.dayDate))) SHIFT_COUNTED else SHIFT_OTHER
            }
            parts[index].merge(key, value, Double::plus)
            trips[index]++
        }
        val bars = buckets.mapIndexed { i, (a, b) -> TrendBar(a, b, parts[i], trips[i]) }
        val used = bars.flatMap { it.parts.keys }.toSet()
        val series = when (grouping) {
            TrendGrouping.SHIFT -> listOf(SHIFT_COUNTED, SHIFT_OTHER)
            TrendGrouping.MODE -> presets.map { it.id }.filter { it in used }
        }
        return Trend(bars, series)
    }

    /** A rounded axis maximum (1, 2, 2.5, 5 × 10ⁿ) that is at least [value]. */
    fun niceMax(value: Double): Double {
        if (value <= 0.0) return 1.0
        val p = Math.pow(10.0, Math.floor(Math.log10(value)))
        return listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * p }.first { it >= value - 1e-9 }
    }
}
