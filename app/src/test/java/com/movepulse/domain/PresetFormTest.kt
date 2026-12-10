package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.TripSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetFormTest {
    private val base = DefaultPresets.all.first { it.id == DefaultPresets.BIKE }

    @Test fun validValuesBuildAPreset() {
        val r = PresetForm.build(base, " E-scooter ", "4,5", "20", perVehicle = false, shiftByDefault = true) as PresetForm.Result.Ok
        assertEquals("E-scooter", r.preset.name); assertEquals(4.5, r.preset.emissionGPerKm, 0.0)
        assertEquals(20.0, r.preset.typicalSpeedKmh, 0.0); assertTrue(r.preset.shiftByDefault)
        assertEquals(base.id, r.preset.id)
    }

    @Test fun badValuesAreRefused() {
        fun err(n: String, e: String, s: String) = PresetForm.build(base, n, e, s, false, false) is PresetForm.Result.Error
        assertTrue(err("", "1", "10")); assertTrue(err("x", "-1", "10")); assertTrue(err("x", "abc", "10")); assertTrue(err("x", "1", "0"))
    }

    @Test fun passengersFollowThePerVehicleChoice() {
        val r = PresetForm.build(base, "x", "100", "50", perVehicle = true, shiftByDefault = false) as PresetForm.Result.Ok
        assertTrue(r.preset.usesPassengers)
    }

    @Test fun onlyBuiltInModesAreProtectedFromDeletion() {
        assertTrue(DefaultPresets.all.all { DefaultPresets.isBuiltIn(it.id) })
        assertTrue(!DefaultPresets.isBuiltIn("custom_123"))
    }

    @Test fun anEditedFactorChangesTheCo2OfExistingTrips() {
        val car = DefaultPresets.all.first { it.id == DefaultPresets.MY_CAR }
        val seg = TripSegment(dayDate = "2026-12-08", startMillis = 0, endMillis = 1000, distanceKm = 10.0, presetId = car.id)
        assertEquals(1200.0, DayValidation.segmentCo2(seg, car), 1e-9)
        assertEquals(900.0, DayValidation.segmentCo2(seg, car.copy(emissionGPerKm = 90.0)), 1e-9)
    }

    @Test fun aNewModeCountsByDefaultOnlyIfAsked() {
        val car = DefaultPresets.all.first { it.id == DefaultPresets.MY_CAR }
        val scooter = base.copy(id = "custom_1", name = "Scooter", emissionGPerKm = 5.0, shiftByDefault = true)
        val seg = TripSegment(dayDate = "2026-12-08", startMillis = 0, endMillis = 1000, distanceKm = 4.0, presetId = "custom_1")
        val s = PeriodSummaries.build(listOf(seg), DefaultPresets.all + scooter, emptySet(), null)
        assertEquals(4.0, s.shift.km, 1e-9)
        assertEquals(480.0 - 20.0, s.shift.avoidedGrams, 1e-9)
        val off = PeriodSummaries.build(listOf(seg), DefaultPresets.all + scooter.copy(shiftByDefault = false), emptySet(), null)
        assertEquals(0.0, off.shift.km, 0.0)
        assertTrue(car.emissionGPerKm > scooter.emissionGPerKm)
    }
}

class PresetFactorHistoryTest {
    private val car = DefaultPresets.all.first { it.id == DefaultPresets.MY_CAR }
    private fun seg(day: String, km: Double = 10.0) = TripSegment(dayDate = day, startMillis = 0, endMillis = 1000, distanceKm = km, presetId = car.id)
    private val history = listOf(com.movepulse.data.PresetFactor(car.id, "2026-12-10", 0.0, 1L))

    @Test fun beforeTheChangeTheOldFactorAppliesAfterTheNewOne() {
        assertEquals(120.0, PresetFactors.emissionAt(car, history, "2026-12-09"), 0.0)
        assertEquals(0.0, PresetFactors.emissionAt(car, history, "2026-12-10"), 0.0)
        assertEquals(0.0, PresetFactors.emissionAt(car, history, "2027-03-01"), 0.0)
    }

    @Test fun summariesUseTheFactorOfEachDay() {
        val segs = listOf(seg("2026-12-09"), seg("2026-12-11"))
        val s = DayValidation.summarize(segs.take(1), DefaultPresets.all, history)
        assertEquals(1200.0, s.totalCo2Grams, 1e-9)
        val p = PeriodSummaries.build(segs, DefaultPresets.all, emptySet(), null, history)
        assertEquals(1200.0, p.co2Grams, 1e-9)   // only the first trip emits
    }

    @Test fun theModalShiftReferenceFollowsTheCarFactorOfThatDay() {
        val walk = TripSegment(dayDate = "2026-12-09", startMillis = 0, endMillis = 1000, distanceKm = 1.0, presetId = DefaultPresets.WALK)
        val walkLater = walk.copy(dayDate = "2026-12-11")
        val p = PeriodSummaries.build(listOf(walk, walkLater), DefaultPresets.all, emptySet(), null, history)
        assertEquals(120.0, p.shift.carCo2Grams, 1e-9)   // before: 120 g; after: the car emits 0, nothing to avoid
    }

    @Test fun otherModesAreNotAffected() {
        val tgv = DefaultPresets.all.first { it.id == DefaultPresets.TGV }
        assertEquals(tgv.emissionGPerKm, PresetFactors.emissionAt(tgv, history, "2027-01-01"), 0.0)
    }

    @Test fun twoChangesAreOrderedByDate() {
        val h = history + com.movepulse.data.PresetFactor(car.id, "2027-01-01", 50.0, 2L)
        assertEquals(0.0, PresetFactors.emissionAt(car, h, "2026-12-31"), 0.0)
        assertEquals(50.0, PresetFactors.emissionAt(car, h, "2027-01-01"), 0.0)
        assertEquals(listOf("2026-12-10", "2027-01-01"), PresetFactors.changes(car, h).map { it.validFrom })
    }
}
