package com.movepulse.domain

import com.movepulse.data.DayRecord
import com.movepulse.data.DefaultPresets
import com.movepulse.data.TripSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DayHistoryTest {
    private val presets = DefaultPresets.all
    private val today = LocalDate.of(2026, 12, 9)

    private fun seg(date: String, km: Double, preset: String = DefaultPresets.MY_CAR) =
        TripSegment(dayDate = date, startMillis = 1000, endMillis = 2000, distanceKm = km, presetId = preset)

    @Test
    fun listsDaysWithSegmentsOrPointsAndTodayNewestFirst() {
        val items = DayHistory.build(
            segments = listOf(seg("2026-12-07", 10.0), seg("2026-12-07", 2.0, DefaultPresets.WALK)),
            records = listOf(DayRecord("2026-12-07", validated = true), DayRecord("2026-12-05")),
            pointDates = listOf("2026-12-08"),
            presets = presets,
            today = today,
        )
        assertEquals(listOf("2026-12-09", "2026-12-08", "2026-12-07"), items.map { it.date.toString() })
        val d7 = items.last()
        assertEquals(2, d7.segmentCount)
        assertEquals(12.0, d7.km, 1e-9)
        assertTrue(d7.validated)
        assertTrue(d7.co2Grams > 0)
        val d8 = items[1]
        assertTrue(d8.hasPoints); assertEquals(0, d8.segmentCount); assertFalse(d8.validated)
    }

    @Test
    fun emptyDayRecordsAreNotListed() {
        val items = DayHistory.build(emptyList(), listOf(DayRecord("2026-11-01")), emptyList(), presets, today)
        assertEquals(listOf(today), items.map { it.date })
    }
}
