package com.movepulse.domain

import com.movepulse.data.DayRecord
import com.movepulse.data.LocationPoint
import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset
import com.movepulse.data.TripSegment
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Builds the export files (JSON or CSV) from the stored data. No Android dependency, so it is unit-tested. */
object Exporter {
    /** What to export. GPS points are the exact positions: [points] must be empty unless the user asked for them. */
    data class Data(
        val segments: List<TripSegment>,
        val days: List<DayRecord>,
        val presets: List<TransportPreset>,
        val versions: List<PresetVersion>,
        val points: List<LocationPoint>,
        val exportedAtMillis: Long,
        val reminderHour: Int = 20,
        val reminderMinute: Int = 30,
        val zone: ZoneId = ZoneId.systemDefault(),
    )

    private fun iso(millis: Long, zone: ZoneId) = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(millis).atZone(zone))
    /** Shortest exact text of a number, so that an import gives back the very same value. */
    private fun exact(v: Double) = v.toString()
    private fun num(v: Double) = String.format(Locale.US, "%.3f", v)
    private fun coord(v: Double) = String.format(Locale.US, "%.6f", v)

    private class Row(val seg: TripSegment, val mode: TransportPreset, val co2: Double, val counts: Boolean)

    private fun rows(d: Data): List<Row> {
        val byId = d.presets.associateBy { it.id }
        val car = byId[PeriodSummaries.CAR_PRESET]
        return d.segments.sortedWith(compareBy({ it.dayDate }, { it.startMillis })).mapNotNull { s ->
            val raw = byId[s.presetId] ?: return@mapNotNull null
            val mode = PresetVersions.at(raw, d.versions, s.dayDate)
            val carDay = car?.let { PresetVersions.at(it, d.versions, s.dayDate) }
            Row(s, mode, DayValidation.segmentCo2(s, mode), carDay != null && PeriodSummaries.counts(s, mode, carDay))
        }
    }

    // ---- JSON ----

    private fun q(s: String): String = buildString {
        append('"')
        for (c in s) when {
            c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c == '\n' -> append("\\n"); c == '\r' -> append("\\r")
            c == '\t' -> append("\\t"); c < ' ' -> append(String.format("\\u%04x", c.code)); else -> append(c)
        }
        append('"')
    }

    /** Version of the JSON layout, checked by the import. */
    const val FORMAT = 1

    /** One JSON document: modes (with their versions), days with their trips and totals, and the GPS points if given. */
    fun json(d: Data): String {
        val rows = rows(d)
        val validated = d.days.filter { it.validated }.map { it.date }.toSet()
        val validatedAt = d.days.filter { it.validated && it.validatedAtMillis != null }.associate { it.date to it.validatedAtMillis!! }
        val sb = StringBuilder()
        sb.append("{\n  \"app\": \"MovePulse\",\n  \"format\": $FORMAT,\n  \"exportedAt\": ").append(q(iso(d.exportedAtMillis, d.zone)))
        sb.append(",\n  \"includesGpsPoints\": ").append(d.points.isNotEmpty())
        sb.append(",\n  \"settings\": {\"reminderHour\": ${d.reminderHour}, \"reminderMinute\": ${d.reminderMinute}}")
        sb.append(",\n  \"modes\": [")
        sb.append(d.presets.joinToString(",") { p ->
            val vs = PresetVersions.changes(p, d.versions)
            "\n    {\"id\": ${q(p.id)}, \"name\": ${q(p.name)}, \"gCo2PerKm\": ${exact(p.emissionGPerKm)}, \"typicalSpeedKmh\": ${exact(p.typicalSpeedKmh)}, " +
                "\"perVehicle\": ${p.perVehicle}, \"countsInModalShiftByDefault\": ${p.shiftByDefault}, \"hidden\": ${p.hidden}, \"versions\": [" +
                vs.joinToString(", ") { v ->
                    "{\"from\": ${q(v.validFrom)}, \"name\": ${q(v.name)}, \"gCo2PerKm\": ${exact(v.emissionGPerKm)}, \"typicalSpeedKmh\": ${exact(v.typicalSpeedKmh)}, " +
                        "\"perVehicle\": ${v.perVehicle}, \"countsInModalShiftByDefault\": ${v.shiftByDefault}, \"editedAt\": ${q(iso(v.changedAtMillis, d.zone))}}"
                } + "]}"
        })
        sb.append("\n  ],\n  \"days\": [")
        val byDay = rows.groupBy { it.seg.dayDate }
        sb.append(byDay.entries.joinToString(",") { (day, rs) ->
            "\n    {\"date\": ${q(day)}, \"validated\": ${day in validated}, \"validatedAt\": ${validatedAt[day]?.let { q(iso(it, d.zone)) } ?: "null"}, \"totalKm\": ${num(rs.sumOf { it.seg.distanceKm })}, " +
                "\"co2Grams\": ${num(rs.sumOf { it.co2 })}, \"trips\": [" + rs.joinToString(",") { r ->
                    "\n      {\"start\": ${q(iso(r.seg.startMillis, d.zone))}, \"end\": ${q(iso(r.seg.endMillis, d.zone))}, " +
                        "\"minutes\": ${(r.seg.endMillis - r.seg.startMillis) / 60_000}, \"km\": ${exact(r.seg.distanceKm)}, " +
                        "\"modeId\": ${q(r.mode.id)}, \"mode\": ${q(r.mode.name)}, \"passengers\": ${r.seg.passengers}, " +
                        "\"manual\": ${r.seg.manual}, \"countsInModalShift\": ${r.counts}, \"modalShiftOverride\": ${r.seg.modalShiftOverride?.toString() ?: "null"}, \"comment\": ${r.seg.comment?.let { q(it) } ?: "null"}, \"co2Grams\": ${num(r.co2)}}"
                } + "\n    ]}"
        })
        sb.append("\n  ]")
        if (d.points.isNotEmpty()) {
            sb.append(",\n  \"gpsPoints\": [")
            sb.append(d.points.joinToString(",") { p ->
                "\n    {\"time\": ${q(iso(p.timestampMillis, d.zone))}, \"lat\": ${coord(p.latitude)}, \"lon\": ${coord(p.longitude)}, \"accuracyM\": ${p.accuracyMeters?.toString() ?: "null"}}"
            })
            sb.append("\n  ]")
        }
        return sb.append("\n}\n").toString()
    }

    // ---- CSV ----

    private fun c(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** One line per trip. */
    fun tripsCsv(d: Data): String {
        val validated = d.days.filter { it.validated }.map { it.date }.toSet()
        return buildString {
            append("date,start,end,minutes,km,mode_id,mode,passengers,manual,counts_in_modal_shift,co2_grams,day_validated,comment\n")
            rows(d).forEach { r ->
                append(listOf(
                    r.seg.dayDate, iso(r.seg.startMillis, d.zone), iso(r.seg.endMillis, d.zone), ((r.seg.endMillis - r.seg.startMillis) / 60_000).toString(),
                    num(r.seg.distanceKm), r.mode.id, r.mode.name, r.seg.passengers.toString(), r.seg.manual.toString(), r.counts.toString(),
                    num(r.co2), (r.seg.dayDate in validated).toString(), r.seg.comment ?: "",
                ).joinToString(",") { c(it) }).append('\n')
            }
        }
    }

    /** One line per GPS point. */
    fun pointsCsv(d: Data): String = buildString {
        append("time,lat,lon,accuracy_m\n")
        d.points.forEach { p -> append(iso(p.timestampMillis, d.zone)).append(',').append(coord(p.latitude)).append(',').append(coord(p.longitude)).append(',').append(p.accuracyMeters?.toString() ?: "").append('\n') }
    }

    // ---- Check of what was written ----

    /**
     * Reads the JSON back with the importer and compares it with the data it was made from.
     * Returns null when identical (GPS coordinates to 6 decimals, about 0.1 m), or what differs.
     */
    fun verifyJson(d: Data, json: String): String? {
        val r = try { Importer.parse(json) } catch (e: Importer.ImportException) { return "the file cannot be read back (${e.message})" }
        val expected = rows(d).map { it.seg.copy(id = 0) }
        if (r.segments.sortedWith(compareBy({ it.dayDate }, { it.startMillis })) != expected) return "the trips read back differ from the stored ones"
        val tripDays = d.segments.map { it.dayDate }.toSet()
        if (r.days.sortedBy { it.date } != d.days.filter { it.date in tripDays }.sortedBy { it.date }) return "the validated days read back differ"
        if (r.presets.toSet() != d.presets.toSet()) return "the transport modes read back differ"
        if (r.versions.toSet() != d.versions.toSet()) return "the history of the modes read back differs"
        if (r.reminderHour != d.reminderHour || r.reminderMinute != d.reminderMinute) return "the reminder time read back differs"
        if (r.points.size != d.points.size) return "${r.points.size} GPS points read back instead of ${d.points.size}"
        d.points.zip(r.points).forEachIndexed { i, (a, b) ->
            if (a.timestampMillis != b.timestampMillis || Math.abs(a.latitude - b.latitude) > 1e-6 || Math.abs(a.longitude - b.longitude) > 1e-6 || a.accuracyMeters != b.accuracyMeters)
                return "GPS point ${i + 1} read back differs"
        }
        return null
    }

    /** The CSV files must have a header and one line per trip / point. */
    fun verifyCsv(d: Data, trips: String, points: String?): String? {
        val t = trips.trim().lines().size - 1
        if (t != rows(d).size) return "$t trip lines written instead of ${rows(d).size}"
        if (points != null) { val p = points.trim().lines().size - 1; if (p != d.points.size) return "$p GPS lines written instead of ${d.points.size}" }
        return null
    }
}
