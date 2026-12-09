package com.movepulse.domain

import com.movepulse.data.DefaultPresets.BIKE
import com.movepulse.data.DefaultPresets.MY_CAR
import com.movepulse.data.DefaultPresets.RUNNING
import com.movepulse.data.DefaultPresets.WALK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/** Mode detection on synthetic recordings. Thresholds are provisional: tune them when real data is available. */
class AutoSegmenterModesTest {
    private fun modes(t: SyntheticTrack) = AutoSegmenter.segment(t.build(), "2026-01-15").map { it.presetId }

    // ---- walking and false positives ----

    @Test fun walkOneKilometre() {
        assertEquals(listOf(WALK), modes(SyntheticTrack().move(13.0, 0.0, 4.5)))
    }

    @Test fun roundTripToTheBakerWithAStopUnderFiveMinutesIsOneWalk() {
        val t = SyntheticTrack().move(2.7, 0.0, 4.5).still(4.0, 6.0).move(2.7, 180.0, 4.5).still(5.0, 6.0)
        assertEquals(listOf(WALK), modes(t))
    }

    @Test fun stopOverFiveMinutesGivesOutboundAndReturnWalks() {
        val t = SyntheticTrack().move(2.7, 0.0, 4.5).still(7.0, 6.0).move(2.7, 180.0, 4.5).still(5.0, 6.0)
        assertEquals(listOf(WALK, WALK), modes(t))
    }

    @Test fun walkingLoopIsKeptEvenIfItEndsWhereItStarted() {
        assertEquals(listOf(WALK), modes(SyntheticTrack().loop(13.0, 150.0, 4.5)))
    }

    @Test fun wanderingInAHouseOrShopIsIgnored() {
        assertTrue(modes(SyntheticTrack().wander(20.0)).isEmpty())
    }

    @Test fun gpsDriftWhileStandingStillIsIgnored() {
        assertTrue(modes(SyntheticTrack().still(60.0)).isEmpty())
    }

    @Test fun veryShortWalkIsIgnored() {
        assertTrue(modes(SyntheticTrack().move(1.0, 0.0, 5.0).still(5.0, 5.0)).isEmpty())
    }

    // ---- running ----

    @Test fun jogAtTenKmhIsRunning() {
        val t = SyntheticTrack().move(20.0, 90.0) { s -> 10 + 1.5 * sin(s / 60) }
        assertEquals(listOf(RUNNING), modes(t))
    }

    @Test fun joggingLoopIsRunning() {
        assertEquals(listOf(RUNNING), modes(SyntheticTrack().loop(15.0, 400.0, 10.0)))
    }

    // ---- cycling ----

    @Test fun bikeRideIsCycling() {
        val t = SyntheticTrack().move(30.0, 45.0) { s -> 19 + 5 * sin(s / 90) }
        assertEquals(listOf(BIKE), modes(t))
    }

    @Test fun shortStopAtATrafficLightDoesNotSplitTheRide() {
        val t = SyntheticTrack().move(15.0, 45.0, 18.0, 3.0).still(1.5, 3.0).move(15.0, 45.0, 18.0, 3.0)
        assertEquals(listOf(BIKE), modes(t))
    }

    @Test fun longStopSplitsTheRide() {
        val t = SyntheticTrack().move(15.0, 45.0, 18.0, 3.0).still(6.0, 3.0).move(15.0, 45.0, 18.0, 3.0)
        assertEquals(listOf(BIKE, BIKE), modes(t))
    }

    // ---- car ----

    @Test fun carOnTheRoadIsCar() {
        val t = SyntheticTrack().move(20.0, 10.0) { s -> 50 + 10 * sin(s / 120) }
        assertEquals(listOf(MY_CAR), modes(t))
    }

    @Test fun carInTownWithStopsIsOneCarTrip() {
        // 2 min at ~35 km/h then a 60 s stop at a light, repeated
        val t = SyntheticTrack()
        repeat(6) { t.move(2.0, 10.0, 5.0) { s -> 30 + 10 * sin(s / 40) }.still(1.0, 5.0) }
        val m = modes(t)
        assertTrue(m.isNotEmpty() && m.all { it == MY_CAR })
    }

    @Test fun walkThenCarGivesTwoSegments() {
        val t = SyntheticTrack().move(5.0, 0.0, 5.0).move(20.0, 0.0, 50.0)
        assertEquals(listOf(WALK, MY_CAR), modes(t))
    }

    @Test fun recordingGapSplitsATrip() {
        val t = SyntheticTrack().move(10.0, 0.0, 50.0).gap(15.0).move(10.0, 0.0, 50.0)
        assertEquals(listOf(MY_CAR, MY_CAR), modes(t))
    }

    // ---- known limitations (documented, expected to change with real data / activity recognition) ----

    @Test fun knownLimitation_carInDenseTrafficLooksLikeRunning() {
        val t = SyntheticTrack().move(20.0, 0.0) { s -> 11 + 3 * sin(s / 90) }
        assertEquals(listOf(RUNNING), modes(t))
    }

    @Test fun thresholdsCanBeTuned() {
        val t = SyntheticTrack().move(13.0, 0.0, 4.5).build()
        val strict = Thresholds(minExtentM = 5000.0)
        assertTrue(AutoSegmenter.segment(t, "2026-01-15", strict).isEmpty())
    }
}

class AccuracyFilterTest {
    @Test
    fun coarseNetworkFixesWhileStationaryAreIgnored() {
        // At the office: precise points, then two coarse (400 m) fixes 385 m away that alternate with precise ones.
        val t = SyntheticTrack("11:30")
        t.still(7.0)
        val base = t.points.toMutableList()
        val last = base.last()
        val jumpLat = last.latitude + 385.0 / 111_190.0
        val noisy = base + listOf(
            last.copy(timestampMillis = last.timestampMillis + 40_000, latitude = jumpLat, accuracyMeters = 400f),
            last.copy(timestampMillis = last.timestampMillis + 100_000, accuracyMeters = 13f),
            last.copy(timestampMillis = last.timestampMillis + 130_000, latitude = jumpLat, accuracyMeters = 400f),
            last.copy(timestampMillis = last.timestampMillis + 160_000, accuracyMeters = 13f),
        )
        assertTrue(AutoSegmenter.segment(usablePoints(noisy), "2026-01-15").isEmpty())
        assertEquals(base.size + 4 - 2, usablePoints(noisy).size)
    }

    @Test
    fun stationaryGapIsNotBrokenByACoarseFix() {
        val t = SyntheticTrack("09:00")
        t.still(2.0)
        val before = t.points.last()
        val after = before.copy(timestampMillis = before.timestampMillis + 3_600_000, accuracyMeters = 10f)
        val coarse = before.copy(timestampMillis = after.timestampMillis - 1_000, latitude = before.latitude + 385.0 / 111_190.0, accuracyMeters = 400f)
        val pts = usablePoints(t.points + coarse + after)
        assertTrue(DayValidation.isStationary(pts, before.timestampMillis, after.timestampMillis))
    }
}

class TrafficJamTest {
    private fun modes(t: SyntheticTrack) = AutoSegmenter.segment(t.build(), "2026-01-15").map { it.presetId }
    private fun fast(t: SyntheticTrack, min: Double) = t.move(min, 0.0, 5.0) { s -> 42 + 12 * sin(s / 30) }

    @Test fun crawlingForTwoMinutesInsideACarTripKeepsOneCarSegment() {
        val t = SyntheticTrack()
        fast(t, 8.0).move(2.0, 0.0, 4.0).also { fast(it, 6.0) }.still(3.0)
        assertEquals(listOf(MY_CAR), modes(t))
    }

    @Test fun crawlingForMoreThanFiveMinutesSplitsTheTrip() {
        val t = SyntheticTrack()
        fast(t, 8.0).move(7.0, 0.0, 4.0).also { fast(it, 6.0) }.still(3.0)
        assertEquals(listOf(MY_CAR, MY_CAR), modes(t).filter { it == MY_CAR })
    }
}

/** Regression tests built from two real situations, reproduced with synthetic points (no real trips in the repo). */
class SpikeAndLongStopTest {
    private fun segs(points: List<com.movepulse.data.LocationPoint>) =
        AutoSegmenter.segment(usablePoints(points), "2026-01-15")

    @Test fun anAccuracyOfExactly100mIsNotTrusted() {
        val p = SyntheticTrack().still(1.0).build().first()
        assertEquals(1, usablePoints(listOf(p.copy(accuracyMeters = 99f))).size)
        assertEquals(0, usablePoints(listOf(p.copy(accuracyMeters = 100f))).size)
        assertEquals(1, usablePoints(listOf(p.copy(accuracyMeters = null))).size)
    }

    @Test fun aSpikeReportedAt100mWhileAtHomeDoesNotMakeAWalk() {
        // At home: few points, one of them 380 m away reported at exactly ±100 m, then back (the 18:36 case).
        val t = SyntheticTrack("18:35").still(1.0, 6.0)
        val home = t.points.last()
        val spike = home.copy(timestampMillis = home.timestampMillis + 231_000, latitude = home.latitude + 380.0 / 111_190.0, accuracyMeters = 100f)
        val back = home.copy(timestampMillis = spike.timestampMillis + 17_000, accuracyMeters = 25f)
        assertTrue(segs(t.points + spike + back).isEmpty())
    }

    @Test fun aLongStopBeforeTheCarIsNotPartOfTheTrip() {
        // One point, 7 minutes without any, then a drive (the 18:40 / 18:47 case).
        val t = SyntheticTrack("18:40").still(0.0, 5.0).gap(7.0)
        val driveStart = t.tMillis
        t.move(8.0, 0.0, 5.0) { s -> 42 + 12 * sin(s / 30) }.still(1.0, 5.0)
        val s = segs(t.build())
        assertEquals(listOf(MY_CAR), s.map { it.presetId })
        assertTrue("trip must start with the drive, not the stop", s.first().startMillis >= driveStart - 60_000)
    }

    @Test fun aLongStopAfterTheCarIsNotPartOfTheTrip() {
        val t = SyntheticTrack("18:40").move(8.0, 0.0, 5.0) { s -> 42 + 12 * sin(s / 30) }
        val last = t.points.last()
        // 7 minutes later the phone is still at the same place (a single point, as when it stays idle).
        val later = last.copy(timestampMillis = last.timestampMillis + 7 * 60_000L, accuracyMeters = 5f)
        val s = segs(t.points + later)
        assertEquals(listOf(MY_CAR), s.map { it.presetId })
        assertTrue("trip must end with the drive, not the stop", s.last().endMillis <= last.timestampMillis + 60_000)
    }
}
