package com.movepulse.domain

import com.movepulse.data.DayRecord
import com.movepulse.data.DefaultPresets
import com.movepulse.data.LocationPoint
import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset
import com.movepulse.data.TripSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneOffset

class ImporterTest {
    private val scooter = TransportPreset("custom_1", "E-scooter \"fast\"", 4.25, false, false, 17.5, hidden = true, shiftByDefault = true)
    private val version = PresetVersion(DefaultPresets.MY_CAR, "2026-12-10", "Electric car", 0.0, 70.0, true, false, 1_760_000_000_123)
    private val segs = listOf(
        TripSegment(dayDate = "2026-12-09", startMillis = 1_000_123, endMillis = 1_600_123, distanceKm = 18.2839999, presetId = DefaultPresets.MY_CAR, passengers = 2, manual = false, modalShiftOverride = null, comment = "Départ tôt, \"covoiturage\" avec Léa"),
        TripSegment(dayDate = "2026-12-09", startMillis = 2_000_000, endMillis = 2_600_000, distanceKm = 1.5, presetId = "custom_1", manual = true, modalShiftOverride = false),
        TripSegment(dayDate = "2026-12-10", startMillis = 3_000_000, endMillis = 3_600_000, distanceKm = 2.0, presetId = DefaultPresets.WALK, modalShiftOverride = true),
    )
    private val days = listOf(DayRecord("2026-12-09", true, 1_700_000_000_000), DayRecord("2026-12-10", false, null))
    private val points = listOf(LocationPoint(timestampMillis = 1_000_123, latitude = 50.123456, longitude = 3.654321, accuracyMeters = 12.5f), LocationPoint(timestampMillis = 1_015_000, latitude = 50.2, longitude = 3.7))
    private val data = Exporter.Data(segs, days, DefaultPresets.all + scooter, listOf(version), points, 5L, 7, 45, ZoneOffset.ofHours(1))

    @Test fun everythingComesBackAsExported() {
        val r = Importer.parse(Exporter.json(data))
        assertEquals(DefaultPresets.all.size + 1, r.presets.size)
        assertEquals(scooter, r.presets.first { it.id == "custom_1" })           // name with quotes, hidden, options, exact factor
        assertEquals(DefaultPresets.all.first { it.id == DefaultPresets.BIKE }, r.presets.first { it.id == DefaultPresets.BIKE })
        assertEquals(listOf(version), r.versions)
        assertEquals(days, r.days.sortedBy { it.date })
        assertEquals(segs.map { it.copy(id = 0) }, r.segments)                   // times to the ms, km exact, passengers, manual, override
        assertEquals(points, r.points)
        assertEquals(7, r.reminderHour); assertEquals(45, r.reminderMinute)
    }

    @Test fun theManualModalShiftChoiceIsKeptApartFromTheDefault() {
        val r = Importer.parse(Exporter.json(data))
        assertNull(r.segments[0].modalShiftOverride); assertEquals(false, r.segments[1].modalShiftOverride); assertEquals(true, r.segments[2].modalShiftOverride)
    }

    @Test fun aTripCommentSurvivesExportAndImportAndOldFilesHaveNone() {
        val r = Importer.parse(Exporter.json(data))
        assertEquals("Départ tôt, \"covoiturage\" avec Léa", r.segments[0].comment)
        assertNull(r.segments[1].comment)
        val old = Exporter.json(data).replace(", \"comment\": null", "").replace(", \"comment\": \"Départ tôt, \\\"covoiturage\\\" avec Léa\"", "")
        assertTrue(!old.contains("\"comment\""))
        assertTrue(Importer.parse(old).segments.all { it.comment == null })
        assertTrue(Exporter.tripsCsv(data).lines().first().endsWith(",comment"))
        assertTrue(Exporter.tripsCsv(data).contains("\"Départ tôt, \"\"covoiturage\"\" avec Léa\""))
    }

    @Test fun anExportWithoutGpsImportsWithoutPoints() {
        assertTrue(Importer.parse(Exporter.json(data.copy(points = emptyList()))).points.isEmpty())
    }

    private fun refused(text: String): String = try { Importer.parse(text); fail("should be refused"); "" } catch (e: Importer.ImportException) { e.message!! }

    @Test fun badFilesAreRefusedWithAMessage() {
        assertTrue(refused("not json").contains("not a valid"))
        assertTrue(refused("{\"app\": \"Other\"}").contains("not made by MovePulse"))
        assertTrue(refused("{\"app\": \"MovePulse\", \"format\": 99}").contains("Unsupported"))
        val unknown = Exporter.json(data).replace("\"modeId\": \"walk\"", "\"modeId\": \"nope\"")
        assertTrue(refused(unknown).contains("unknown mode"))
        val backwards = Exporter.json(data).replace("\"end\": \"1970-01-01T01:26:40", "\"end\": \"1970-01-01T01:00:00")
        assertTrue(refused(backwards).isNotEmpty())
    }
}
