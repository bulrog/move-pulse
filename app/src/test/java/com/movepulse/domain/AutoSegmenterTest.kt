package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.MockData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AutoSegmenterTest {
    private val date = LocalDate.of(2026, 1, 15)
    private val points = MockData.build(date).first

    @Test fun findsTheMockLegsWithTheRightModes() {
        val segs = AutoSegmenter.segment(points, date.toString())
        assertEquals(5, segs.size)
        assertEquals(
            listOf(DefaultPresets.WALK, DefaultPresets.MY_CAR, DefaultPresets.WALK, DefaultPresets.MY_CAR, DefaultPresets.WALK),
            segs.map { it.presetId },
        )
    }

    @Test fun nothingIsCreatedAcrossTheGpsGap() {
        val segs = AutoSegmenter.segment(points, date.toString())
        val gapStart = MockData.epochMillis(date, "09:05")
        val gapEnd = MockData.epochMillis(date, "17:25")
        assertTrue(segs.none { it.endMillis > gapStart && it.startMillis < gapEnd })
    }

    @Test fun boundariesAreCloseToTheRealOnes() {
        val car = AutoSegmenter.segment(points, date.toString())[1]
        val tolerance = 3 * 60_000L
        assertTrue(kotlin.math.abs(car.startMillis - MockData.epochMillis(date, "08:10")) <= tolerance)
        assertTrue(kotlin.math.abs(car.endMillis - MockData.epochMillis(date, "08:55")) <= tolerance)
        assertEquals(30.0, car.distanceKm, 5.0)
    }

    @Test fun tooFewPointsGiveNothing() {
        assertTrue(AutoSegmenter.segment(points.take(1), date.toString()).isEmpty())
    }
}
