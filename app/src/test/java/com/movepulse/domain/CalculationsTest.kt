package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculationsTest {
    private val myCar = DefaultPresets.all.first { it.id == DefaultPresets.MY_CAR }
    private val bike = DefaultPresets.all.first { it.id == DefaultPresets.BIKE }

    @Test fun carCo2IsSplitAmongPassengers() {
        assertEquals(1200.0, Calculations.co2Grams(myCar, 10.0, 1), 1e-9)
        assertEquals(400.0, Calculations.co2Grams(myCar, 10.0, 3), 1e-9)
    }

    @Test fun bikeHasZeroCo2() = assertEquals(0.0, Calculations.co2Grams(bike, 12.0), 0.0)

    @Test fun averageSpeed() = assertEquals(30.0, Calculations.averageSpeedKmh(15.0, 0, 1_800_000), 1e-9)

    @Test fun haversineParisLyonIsAbout392Km() =
        assertEquals(392.0, Calculations.haversineKm(48.8566, 2.3522, 45.7640, 4.8357), 3.0)

    @Test fun overlapDetection() {
        assertTrue(Calculations.overlaps(0, 10, 5, 15))
        assertFalse(Calculations.overlaps(0, 10, 10, 20))
    }
}
