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

    @Test fun gapWithoutPositionInfoIsNoData() {
        val s = DayValidation.summarize(segments, presets)
        assertEquals(1, s.issues.count { it is DayIssue.Gap })
        assertTrue(!s.isValid)
    }

    @Test fun gapInTheSamePlaceIsStationaryAndDoesNotBlockValidation() {
        // in the mock data the phone is at the same place before and after the 09:00-17:30 gap
        val s = DayValidation.summarize(segments, presets, points)
        assertEquals(0, s.issues.count { it is DayIssue.Gap })
    }

    @Test fun gapWithMovementIsStillNoData() {
        val a = segments[0]
        val farPoints = points.filter { it.timestampMillis <= a.endMillis } +
            points.filter { it.timestampMillis >= segments[1].endMillis }
        // gap between segment 0 and 1 is not a gap here; build one explicitly
        val shifted = listOf(a, segments[1].copy(startMillis = a.endMillis + 20 * 60_000L))
        assertTrue(!DayValidation.isStationary(farPoints, a.endMillis, shifted[1].startMillis))
    }

    @Test fun noPointsAroundTheGapMeansNoData() {
        assertTrue(!DayValidation.isStationary(emptyList(), 0L, 1000L))
    }

    @Test fun contiguousDayWithDistancesIsValid() {
        val day = segments.take(3)
        assertTrue(DayValidation.summarize(day, presets).isValid)
    }

    @Test fun emptyDayIsInvalid() {
        assertEquals(listOf(DayIssue.Empty), DayValidation.summarize(emptyList<TripSegment>(), presets).issues)
    }
}
