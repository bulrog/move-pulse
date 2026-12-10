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

private fun ver(p: com.movepulse.data.TransportPreset, from: String, emission: Double, name: String = p.name, speed: Double = p.typicalSpeedKmh) =
    com.movepulse.data.PresetVersion(p.id, from, name, emission, speed, p.perVehicle, p.shiftByDefault, 1L)

class PresetVersionHistoryTest {
    private val car = DefaultPresets.all.first { it.id == DefaultPresets.MY_CAR }
    private fun seg(day: String, km: Double = 10.0) = TripSegment(dayDate = day, startMillis = 0, endMillis = 1000, distanceKm = km, presetId = car.id)
    private val history = listOf(ver(car, "2026-12-10", 0.0))

    @Test fun beforeTheChangeTheOldFactorAppliesAfterTheNewOne() {
        assertEquals(120.0, PresetVersions.emissionAt(car, history, "2026-12-09"), 0.0)
        assertEquals(0.0, PresetVersions.emissionAt(car, history, "2026-12-10"), 0.0)
        assertEquals(0.0, PresetVersions.emissionAt(car, history, "2027-03-01"), 0.0)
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
        assertEquals(tgv.emissionGPerKm, PresetVersions.emissionAt(tgv, history, "2027-01-01"), 0.0)
    }

    @Test fun twoChangesAreOrderedByDate() {
        val h = history + ver(car, "2027-01-01", 50.0)
        assertEquals(0.0, PresetVersions.emissionAt(car, h, "2026-12-31"), 0.0)
        assertEquals(50.0, PresetVersions.emissionAt(car, h, "2027-01-01"), 0.0)
        assertEquals(listOf("2026-12-10", "2027-01-01"), PresetVersions.changes(car, h).map { it.validFrom })
    }

    @Test fun nameAndSpeedAreVersionedToo() {
        val h = listOf(ver(car, "2026-12-10", 0.0, name = "Electric car", speed = 70.0))
        val before = PresetVersions.at(car, h, "2026-12-09"); val after = PresetVersions.at(car, h, "2026-12-10")
        assertEquals("My car", before.name); assertEquals(60.0, before.typicalSpeedKmh, 0.0)
        assertEquals("Electric car", after.name); assertEquals(70.0, after.typicalSpeedKmh, 0.0)
        assertEquals(car.id, after.id)
    }

    @Test fun dayAndPeriodSummariesShowTheNameOfThatPeriod() {
        val h = listOf(ver(car, "2026-12-10", 0.0, name = "Electric car"))
        val old = TripSegment(dayDate = "2026-12-09", startMillis = 0, endMillis = 1000, distanceKm = 1.0, presetId = car.id)
        assertEquals("My car", DayValidation.summarize(listOf(old), DefaultPresets.all, h).byPreset.single().preset.name)
        assertEquals("Electric car", DayValidation.summarize(listOf(old.copy(dayDate = "2026-12-11")), DefaultPresets.all, h).byPreset.single().preset.name)
    }

    @Test fun sameValuesIgnoresVisibilityOnly() {
        assertTrue(PresetVersions.sameValues(car, car.copy(hidden = true)))
        assertTrue(!PresetVersions.sameValues(car, car.copy(name = "x")))
        assertTrue(!PresetVersions.sameValues(car, car.copy(typicalSpeedKmh = 61.0)))
    }
}
