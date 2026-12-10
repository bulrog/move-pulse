package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.TripSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeriodSummaryTest {
    private val presets = DefaultPresets.all
    private fun seg(day: String, preset: String, km: Double, passengers: Int = 1, shift: Boolean? = null) =
        TripSegment(dayDate = day, startMillis = 0, endMillis = 600_000, distanceKm = km, presetId = preset, passengers = passengers, modalShiftOverride = shift)

    @Test fun weekStartsOnMondayAndMonthIsCalendar() {
        val w = PeriodSummaries.range(PeriodKind.WEEK, LocalDate.of(2026, 12, 9))!! // Wednesday
        assertEquals(LocalDate.of(2026, 12, 7), w.start); assertEquals(LocalDate.of(2026, 12, 13), w.endInclusive)
        val m = PeriodSummaries.range(PeriodKind.MONTH, LocalDate.of(2026, 2, 10))!!
        assertEquals(LocalDate.of(2026, 2, 1), m.start); assertEquals(LocalDate.of(2026, 2, 28), m.endInclusive)
        assertNull(PeriodSummaries.range(PeriodKind.ALL, LocalDate.of(2026, 1, 1)))
    }

    @Test fun walkingAndBikingAvoidTheCarEmissionsOfTheSameDistance() {
        val segs = listOf(seg("2026-12-08", "my_car", 10.0), seg("2026-12-08", "walk", 1.0), seg("2026-12-09", "bike", 4.0))
        val s = PeriodSummaries.build(segs, presets, emptySet(), null)
        assertEquals(15.0, s.totalKm, 1e-9)
        assertEquals(1200.0, s.co2Grams, 1e-9)           // only the car emits
        assertEquals(5.0, s.shift.km, 1e-9)
        assertEquals(600.0, s.shift.carCo2Grams, 1e-9)   // 5 km x 120 g
        assertEquals(600.0, s.shift.avoidedGrams, 1e-9)
        assertEquals(50.0, s.extraPercentIfCar!!, 1e-9)  // 1200 g emitted, 600 g more with the car
        assertEquals(600.0 / 1800.0 * 100, s.reductionPercent!!, 1e-9)
    }

    @Test fun carsAndPlanesDoNotCountAsShift() {
        val segs = listOf(seg("2026-12-08", "my_car", 10.0), seg("2026-12-08", "other_car", 5.0), seg("2026-12-08", "plane", 500.0))
        assertEquals(0.0, PeriodSummaries.build(segs, presets, emptySet(), null).shift.km, 0.0)
    }

    @Test fun trainsCountOnlyWhenTheUserSaysSo() {
        assertEquals(0.0, PeriodSummaries.build(listOf(seg("2026-12-08", "tgv", 100.0)), presets, emptySet(), null).shift.km, 0.0)
        val s = PeriodSummaries.build(listOf(seg("2026-12-08", "tgv", 100.0, shift = true)), presets, emptySet(), null)
        assertEquals(12000.0, s.shift.carCo2Grams, 1e-9)
        assertEquals(240.0, s.shift.actualCo2Grams, 1e-9)
        assertEquals(11760.0, s.shift.avoidedGrams, 1e-9)
    }

    @Test fun runningIsOffByDefaultButCanBeTurnedOn() {
        assertEquals(0.0, PeriodSummaries.build(listOf(seg("2026-12-08", "running", 5.0)), presets, emptySet(), null).shift.km, 0.0)
        assertEquals(5.0, PeriodSummaries.build(listOf(seg("2026-12-08", "running", 5.0, shift = true)), presets, emptySet(), null).shift.km, 0.0)
    }

    @Test fun walkingAndBikeCountByDefaultAndCanBeTurnedOff() {
        val s = PeriodSummaries.build(listOf(seg("2026-12-08", "walk", 2.0), seg("2026-12-08", "bike", 3.0, shift = false)), presets, emptySet(), null)
        assertEquals(2.0, s.shift.km, 1e-9)
        assertEquals(5.0, s.totalKm, 1e-9)   // still in the totals
    }

    @Test fun noEmissionsMeansNoPercentage() {
        val s = PeriodSummaries.build(listOf(seg("2026-12-08", "walk", 2.0)), presets, emptySet(), null)
        assertNull(s.extraPercentIfCar)
        assertEquals(100.0, s.reductionPercent!!, 1e-9)
    }

    @Test fun onlyDaysInTheRangeCountAndValidatedDaysAreCounted() {
        val segs = listOf(seg("2026-12-06", "walk", 1.0), seg("2026-12-08", "walk", 2.0), seg("2026-12-09", "walk", 3.0))
        val r = PeriodSummaries.range(PeriodKind.WEEK, LocalDate.of(2026, 12, 9))
        val s = PeriodSummaries.build(segs, presets, setOf("2026-12-08"), r)
        assertEquals(5.0, s.totalKm, 1e-9)
        assertEquals(2, s.days); assertEquals(1, s.validatedDays)
    }

    @Test fun passengersLowerTheCarEmissionsButNotTheReference() {
        val segs = listOf(seg("2026-12-08", "my_car", 10.0, passengers = 2), seg("2026-12-08", "walk", 1.0))
        val s = PeriodSummaries.build(segs, presets, emptySet(), null)
        assertEquals(600.0, s.co2Grams, 1e-9)
        assertTrue(s.shift.carCo2Grams == 120.0)
    }

    @Test fun validatedOnlyKeepsTheValidatedDaysOnly() {
        val segs = listOf(seg("2026-12-08", "walk", 2.0), seg("2026-12-09", "walk", 3.0), seg("2026-12-09", "my_car", 10.0))
        val all = PeriodSummaries.build(segs, presets, setOf("2026-12-09"), null)
        val only = PeriodSummaries.build(segs, presets, setOf("2026-12-09"), null, validatedOnly = true)
        assertEquals(15.0, all.totalKm, 1e-9); assertEquals(2, all.days)
        assertEquals(13.0, only.totalKm, 1e-9); assertEquals(1, only.days); assertEquals(1, only.validatedDays)
        assertEquals(3.0, only.shift.km, 1e-9)
        assertEquals(0, PeriodSummaries.build(segs, presets, emptySet(), null, validatedOnly = true).days)
    }

    @Test fun validatedOnlyStillRespectsThePeriod() {
        val segs = listOf(seg("2026-12-01", "walk", 1.0), seg("2026-12-09", "walk", 3.0))
        val r = PeriodSummaries.range(PeriodKind.WEEK, LocalDate.of(2026, 12, 9))
        assertEquals(3.0, PeriodSummaries.build(segs, presets, setOf("2026-12-01", "2026-12-09"), r, validatedOnly = true).totalKm, 1e-9)
    }
}
