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
