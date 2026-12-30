package com.movepulse.domain

import com.movepulse.data.MockData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SegmentOpsTest {
    private val date = LocalDate.of(2026, 1, 15)
    private val built = MockData.build(date)
    private val points = built.first
    private val segments = built.second
    private val m = SegmentOps.MINUTE

    @Test fun movingBoundaryKeepsTotalDistanceAndContiguity() {
        val before = segments.take(2).sumOf { it.distanceKm }
        val moved = SegmentOps.moveBoundary(segments, 0, segments[0].endMillis + 5 * m, points)
        assertEquals(segments[0].endMillis + 5 * m, moved[0].endMillis)
        assertEquals(moved[0].endMillis, moved[1].startMillis)
        assertEquals(before, moved.take(2).sumOf { it.distanceKm }, 0.2)
        assertTrue(moved[0].distanceKm > segments[0].distanceKm)
    }

    @Test fun manualTripKeepsItsDistanceEvenWithGpsPointsInRange() {
        val first = segments[0]
        val manual = first.copy(manual = true, distanceKm = 2975.0)
        val longer = SegmentOps.withRange(manual, first.startMillis, first.endMillis + 10 * m, points)
        val ratio = (first.endMillis + 10 * m - first.startMillis).toDouble() / (first.endMillis - first.startMillis)
        assertEquals(2975.0 * ratio, longer.distanceKm, 0.01)
        // a detected trip is still measured from GPS
        assertTrue(SegmentOps.withRange(first, first.startMillis, first.endMillis + 10 * m, points).distanceKm < 2975.0)
    }

    @Test fun boundaryIsClampedToOneMinute() {
        val moved = SegmentOps.moveBoundary(segments, 0, 0L, points)
        assertEquals(segments[0].startMillis + m, moved[0].endMillis)
    }

    @Test fun gapIsNotContiguousAndHasNoGps() {
        assertTrue(SegmentOps.isContiguous(segments, 0))
        assertTrue(!SegmentOps.isContiguous(segments, 2))
        val lunchStart = MockData.epochMillis(date, "12:00")
        assertNull(SegmentOps.gpsDistanceKm(points, lunchStart, lunchStart + 60 * m))
    }

    @Test fun overlapAndOrderValidation() {
        val s = segments[1]
        assertEquals(SegmentOps.RangeError.OVERLAP, SegmentOps.validateRange(segments, s.startMillis + m, s.endMillis + m))
        assertEquals(SegmentOps.RangeError.START_NOT_BEFORE_END, SegmentOps.validateRange(segments, 10, 10))
        val lunch = MockData.epochMillis(date, "12:00")
        assertNull(SegmentOps.validateRange(segments, lunch, lunch + 60 * m))
    }

    @Test fun splitThenMergeRestoresRange() {
        val split = SegmentOps.split(segments, 1, 99, points)
        assertEquals(segments.size + 1, split.size)
        val merged = SegmentOps.mergeWithNext(split, 1, points)
        assertEquals(segments[1].startMillis, merged[1].startMillis)
        assertEquals(segments[1].endMillis, merged[1].endMillis)
        assertEquals(segments[1].distanceKm, merged[1].distanceKm, 1e-6)
    }

    @Test fun commentStaysOnTheFirstHalfWhenSplittingAndIsJoinedWhenMerging() {
        val commented = segments.toMutableList().also { it[0] = it[0].copy(comment = "A") }
        val split = SegmentOps.split(commented, 0, 999L, points)
        assertEquals("A", split[0].comment); assertNull(split[1].comment)
        val second = split.toMutableList().also { it[1] = it[1].copy(comment = "B") }
        assertEquals("A · B", SegmentOps.mergeWithNext(second, 0, points)[0].comment)
        assertEquals("A", SegmentOps.mergeWithNext(split, 0, points)[0].comment)
    }

    @Test fun tapOnEmptySpotCreatesCellAtZoomStep() {
        val dayStart = MockData.epochMillis(date, "00:00")
        val dayEnd = dayStart + 1440 * m
        fun cell(time: String, step: Int) =
            SegmentOps.cellAround(segments, MockData.epochMillis(date, time), step, dayStart, dayEnd)
        fun t(time: String) = MockData.epochMillis(date, time)
        assertEquals(t("12:00") to t("13:00"), cell("12:20", 60))
        assertEquals(t("12:20") to t("12:30"), cell("12:25", 10))
        assertEquals(t("17:00") to t("17:30"), cell("17:10", 60)) // clipped by next segment
        assertEquals(t("07:00") to t("07:50"), cell("07:30", 60)) // before first segment
        assertEquals(t("19:00") to t("20:00"), cell("19:30", 60)) // after last segment
        assertNull(cell("08:30", 60)) // on a segment
    }

    @Test fun edgesNextToNoDataZonesCanBeMoved() {
        val dayStart = MockData.epochMillis(date, "00:00")
        val dayEnd = dayStart + 1440 * m
        fun t(time: String) = MockData.epochMillis(date, time)
        assertTrue(SegmentOps.isFreeEdge(segments, 2, true)) // 09:00, before the lunch gap
        assertTrue(!SegmentOps.isFreeEdge(segments, 2, false))
        val grown = SegmentOps.moveEdge(segments, 2, true, t("10:00"), dayStart, dayEnd, points)
        assertEquals(t("10:00"), grown[2].endMillis)
        val clamped = SegmentOps.moveEdge(segments, 2, true, t("23:00"), dayStart, dayEnd, points)
        assertEquals(segments[3].startMillis, clamped[2].endMillis)
        val first = SegmentOps.moveEdge(segments, 0, false, -1L, dayStart, dayEnd, points)
        assertEquals(dayStart, first[0].startMillis)
    }
}
