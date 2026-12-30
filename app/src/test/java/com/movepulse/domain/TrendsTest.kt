package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.TripSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrendsTest {
    private val today = LocalDate.of(2026, 12, 30)
    private val presets = DefaultPresets.all

    private fun seg(date: String, preset: String, km: Double, override: Boolean? = null) = TripSegment(
        dayDate = date, startMillis = 0, endMillis = 60_000, distanceKm = km, presetId = preset, modalShiftOverride = override,
    )

    private fun build(segs: List<TripSegment>, scale: TrendScale = TrendScale.DAYS_30, metric: TrendMetric = TrendMetric.KM,
                      grouping: TrendGrouping = TrendGrouping.MODE, validated: Set<String> = emptySet(), validatedOnly: Boolean = false) =
        Trends.build(segs, presets, emptyList(), validated, validatedOnly, scale, today, metric, grouping)

    @Test fun bucketsEndTodayAndCoverTheScale() {
        assertEquals(7, Trends.buckets(TrendScale.DAYS_7, today).size)
        assertEquals(today, Trends.buckets(TrendScale.DAYS_7, today).last().first)
        val months = Trends.buckets(TrendScale.MONTHS_12, today)
        assertEquals(12, months.size)
        assertEquals(LocalDate.of(2026, 12, 1) to LocalDate.of(2026, 12, 31), months.last())
        assertEquals(LocalDate.of(2026, 1, 1), months.first().first)
    }

    @Test fun splitsADayByModeAndIgnoresDaysOutsideTheRange() {
        val t = build(listOf(
            seg("2026-12-30", DefaultPresets.WALK, 2.0), seg("2026-12-30", DefaultPresets.WALK, 1.0),
            seg("2026-12-30", DefaultPresets.PLANE, 2975.0), seg("2026-11-01", DefaultPresets.WALK, 9.0),
        ))
        assertEquals(3.0, t.bars.last().parts.getValue(DefaultPresets.WALK), 1e-9)
        assertEquals(2978.0, t.bars.last().total, 1e-9)
        assertEquals(3, t.bars.last().trips)
        assertEquals(listOf(DefaultPresets.WALK, DefaultPresets.PLANE).toSet(), t.series.toSet())
        assertEquals(2978.0, t.bars.sumOf { it.total }, 1e-9)
    }

    @Test fun monthBarsGatherTheWholeMonth() {
        val t = build(listOf(seg("2026-12-02", DefaultPresets.BIKE, 3.0), seg("2026-12-29", DefaultPresets.BIKE, 4.0), seg("2026-11-15", DefaultPresets.BIKE, 5.0)),
            scale = TrendScale.MONTHS_12)
        assertEquals(7.0, t.bars.last().total, 1e-9)
        assertEquals(5.0, t.bars[10].total, 1e-9)
    }

    @Test fun modalShiftSplitFollowsTheCountedFlag() {
        val t = build(listOf(
            seg("2026-12-30", DefaultPresets.BIKE, 5.0),                    // counts by default
            seg("2026-12-30", DefaultPresets.WALK, 1.0, override = false),  // switched off
            seg("2026-12-30", DefaultPresets.MY_CAR, 20.0),                 // a car never counts
        ), grouping = TrendGrouping.SHIFT)
        assertEquals(5.0, t.bars.last().parts.getValue(Trends.SHIFT_COUNTED), 1e-9)
        assertEquals(21.0, t.bars.last().parts.getValue(Trends.SHIFT_OTHER), 1e-9)
    }

    @Test fun co2MetricUsesTheEmissionFactor() {
        val t = build(listOf(seg("2026-12-30", DefaultPresets.PLANE, 100.0)), metric = TrendMetric.CO2)
        assertEquals(15_000.0, t.bars.last().total, 1e-6) // 150 g/km
    }

    @Test fun validatedOnlyDropsOtherDays() {
        val segs = listOf(seg("2026-12-29", DefaultPresets.WALK, 1.0), seg("2026-12-30", DefaultPresets.WALK, 2.0))
        val t = build(segs, validated = setOf("2026-12-30"), validatedOnly = true)
        assertEquals(2.0, t.bars.sumOf { it.total }, 1e-9)
    }

    @Test fun hiddenSeriesAreLeftOutOfTheVisibleTotal() {
        val bar = TrendBar(today, today, mapOf("a" to 1.0, "b" to 9.0), 2)
        assertEquals(1.0, bar.visibleTotal(setOf("b")), 1e-9)
    }

    @Test fun niceMaxRoundsUp() {
        assertEquals(1.0, Trends.niceMax(0.0), 1e-9)
        assertEquals(25.0, Trends.niceMax(21.0), 1e-9)
        assertEquals(5.0, Trends.niceMax(3.2), 1e-9)
        assertEquals(5000.0, Trends.niceMax(2978.0), 1e-9)
        assertTrue(Trends.niceMax(2978.0) >= 2978.0)
    }
}
