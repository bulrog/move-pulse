package com.movepulse.domain

import com.movepulse.data.DayRecord
import com.movepulse.data.DefaultPresets
import com.movepulse.data.LocationPoint
import com.movepulse.data.TripSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class ExporterTest {
    private val seg = TripSegment(id = 1, dayDate = "2026-12-09", startMillis = 1_000_000, endMillis = 1_000_000 + 600_000, distanceKm = 10.0, presetId = DefaultPresets.MY_CAR)
    private val walk = TripSegment(id = 2, dayDate = "2026-12-09", startMillis = 2_000_000, endMillis = 2_000_000 + 600_000, distanceKm = 1.0, presetId = DefaultPresets.WALK)
    private val pt = LocationPoint(timestampMillis = 1_000_000, latitude = 50.123456, longitude = 3.654321, accuracyMeters = 12f)
    private fun data(points: List<LocationPoint>, segs: List<TripSegment> = listOf(seg, walk)) = Exporter.Data(
        segs, listOf(DayRecord("2026-12-09", validated = true)), DefaultPresets.all, emptyList(), points, 0L, zone = ZoneOffset.UTC,
    )

    @Test fun jsonHasTripsTotalsAndModalShiftFlag() {
        val j = Exporter.json(data(emptyList()))
        assertTrue(j.contains("\"date\": \"2026-12-09\"")); assertTrue(j.contains("\"validated\": true"))
        assertTrue(j.contains("\"co2Grams\": 1200.000"))                       // 10 km x 120 g
        assertTrue(j.contains("\"mode\": \"Walking\", \"passengers\": 1, \"manual\": false, \"countsInModalShift\": true"))
        assertTrue(j.contains("\"mode\": \"My car\", \"passengers\": 1, \"manual\": false, \"countsInModalShift\": false"))
        assertTrue(j.contains("1970-01-01T00:16:40Z"))                          // ISO time with offset
    }

    @Test fun withoutGpsThereIsNoCoordinateAnywhere() {
        val j = Exporter.json(data(emptyList()))
        assertFalse(j.contains("gpsPoints")); assertFalse(j.contains("50.123456")); assertTrue(j.contains("\"includesGpsPoints\": false"))
        assertFalse(Exporter.tripsCsv(data(emptyList())).contains("50.12"))
    }

    @Test fun withGpsThePointsAreIncluded() {
        val j = Exporter.json(data(listOf(pt)))
        assertTrue(j.contains("\"includesGpsPoints\": true")); assertTrue(j.contains("\"lat\": 50.123456, \"lon\": 3.654321, \"accuracyM\": 12.0"))
        assertEquals("time,lat,lon,accuracy_m\n1970-01-01T00:16:40Z,50.123456,3.654321,12.0\n", Exporter.pointsCsv(data(listOf(pt))))
    }

    @Test fun csvHasOneLinePerTripAndQuotesSpecialCharacters() {
        val renamed = DefaultPresets.all.map { if (it.id == DefaultPresets.WALK) it.copy(name = "Walk, \"slow\"") else it }
        val csv = Exporter.tripsCsv(data(emptyList()).copy(presets = renamed))
        val lines = csv.trim().lines()
        assertEquals(3, lines.size)
        assertTrue(lines[0].startsWith("date,start,end,minutes,km"))
        assertTrue(lines[2].contains("\"Walk, \"\"slow\"\"\""))
    }

    @Test fun jsonEscapesQuotesAndBackslashes() {
        val renamed = DefaultPresets.all.map { if (it.id == DefaultPresets.WALK) it.copy(name = "a\"b\\c") else it }
        assertTrue(Exporter.json(data(emptyList()).copy(presets = renamed)).contains("\"name\": \"a\\\"b\\\\c\""))
    }

    @Test fun tripsUseTheModeVersionOfTheirDay() {
        val v = com.movepulse.data.PresetVersion(DefaultPresets.MY_CAR, "2026-12-10", "Electric", 0.0, 60.0, true, false, 5L)
        val before = Exporter.tripsCsv(data(emptyList(), listOf(seg)).copy(versions = listOf(v)))
        val after = Exporter.tripsCsv(data(emptyList(), listOf(seg.copy(dayDate = "2026-12-11"))).copy(versions = listOf(v)))
        assertTrue(before.contains(",My car,")); assertTrue(before.contains(",1200.000,"))
        assertTrue(after.contains(",Electric,")); assertTrue(after.contains(",0.000,"))
    }
}

class ExportCheckTest {
    private val seg = TripSegment(id = 1, dayDate = "2026-12-09", startMillis = 1_000_000, endMillis = 1_600_000, distanceKm = 10.0, presetId = DefaultPresets.MY_CAR)
    private val pts = listOf(LocationPoint(timestampMillis = 1_000_000, latitude = 50.123456, longitude = 3.654321, accuracyMeters = 12f), LocationPoint(timestampMillis = 1_020_000, latitude = 50.2, longitude = 3.7))
    private val d = Exporter.Data(listOf(seg), listOf(DayRecord("2026-12-09", true, 5L)), DefaultPresets.all, emptyList(), pts, 0L, zone = ZoneOffset.UTC)

    @Test fun aGoodExportPassesTheCheck() {
        assertEquals(null, Exporter.verifyJson(d, Exporter.json(d)))
        assertEquals(null, Exporter.verifyCsv(d, Exporter.tripsCsv(d), Exporter.pointsCsv(d)))
    }

    @Test fun aTruncatedOrAlteredFileFailsTheCheck() {
        val json = Exporter.json(d)
        assertTrue(Exporter.verifyJson(d, json.take(json.length / 2))!!.contains("cannot be read back"))
        assertTrue(Exporter.verifyJson(d, json.replace("\"km\": 10.0", "\"km\": 11.0"))!!.contains("trips"))
        assertTrue(Exporter.verifyJson(d, json.replace("3.654321", "3.654999"))!!.contains("GPS point 1"))
        assertTrue(Exporter.verifyJson(d, json.replace("\"gCo2PerKm\": 120.0", "\"gCo2PerKm\": 121.0"))!!.contains("modes"))
    }

    @Test fun aMissingGpsPointFailsTheCheck() {
        val json = Exporter.json(d.copy(points = pts.take(1)))
        assertTrue(Exporter.verifyJson(d, json)!!.contains("GPS points read back"))
        assertTrue(Exporter.verifyCsv(d, Exporter.tripsCsv(d), Exporter.pointsCsv(d.copy(points = pts.take(1))))!!.contains("GPS lines"))
    }
}
