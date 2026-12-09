package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.MockData
import com.movepulse.data.TripSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DaySummaryTest {
    private val built = MockData.build(LocalDate.of(2026, 1, 15))
    private val points = built.first
    private val segments = built.second
    private val presets = DefaultPresets.all

    @Test fun totalsMatchSumOfSegments() {
        val s = DayValidation.summarize(segments, presets)
        assertEquals(segments.sumOf { it.distanceKm }, s.totalKm, 1e-9)
        assertEquals(s.byPreset.sumOf { it.co2Grams }, s.totalCo2Grams, 1e-9)
    }

    @Test fun carCo2UsesPassengersDivision() {
        val car = segments.first { it.presetId == DefaultPresets.MY_CAR }
        val alone = DayValidation.segmentCo2(car, presets.first { it.id == DefaultPresets.MY_CAR })
        val two = DayValidation.segmentCo2(car.copy(passengers = 2), presets.first { it.id == DefaultPresets.MY_CAR })
        assertEquals(alone / 2, two, 1e-9)
    }

    @Test fun gapsBetweenSegmentsDoNotBlockValidation() {
        // the mock day has long gaps (e.g. 09:00-17:30): time spent not moving is not an issue
        val s = DayValidation.summarize(segments, presets)
        assertTrue(s.isValid)
    }

    @Test fun contiguousDayWithDistancesIsValid() {
        val day = segments.take(3)
        assertTrue(DayValidation.summarize(day, presets).isValid)
    }

    @Test fun emptyDayIsInvalid() {
        assertEquals(listOf(DayIssue.Empty), DayValidation.summarize(emptyList<TripSegment>(), presets).issues)
    }
}
