package com.movepulse.domain

import com.movepulse.data.DayRecord
import com.movepulse.data.DefaultPresets
import com.movepulse.data.LocationPoint
import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset
import com.movepulse.data.TripSegment
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.OffsetDateTime

/** Reads back a JSON file made by [Exporter.json]. Everything is checked before anything is stored. */
object Importer {
    data class Imported(
        val presets: List<TransportPreset>,
        val versions: List<PresetVersion>,
        val days: List<DayRecord>,
        val segments: List<TripSegment>,
        val points: List<LocationPoint>,
        val reminderHour: Int,
        val reminderMinute: Int,
    )

    /** What is wrong with a file (the UI shows a message in the user's language; [message] is in English). */
    enum class Problem { NOT_MOVEPULSE, UNSUPPORTED_VERSION, UNKNOWN_MODE, NOT_VALID, BAD_DATE, BAD_VALUE, UNREADABLE }

    class ImportException(val problem: Problem, val detail: String = "", message: String) : Exception(message)

    private fun millis(s: String) = OffsetDateTime.parse(s).toInstant().toEpochMilli()
    private fun JSONObject.nullableBool(key: String): Boolean? = if (isNull(key)) null else getBoolean(key)
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    fun parse(text: String): Imported {
        try {
            val root = JSONObject(text)
            if (root.optString("app") != "MovePulse") throw ImportException(Problem.NOT_MOVEPULSE, "", "This file was not made by MovePulse.")
            val format = root.optInt("format", 0)
            if (format < 1 || format > Exporter.FORMAT) throw ImportException(Problem.UNSUPPORTED_VERSION, "$format", "Unsupported file version ($format). Update the app or export again.")

            val presets = mutableListOf<TransportPreset>()
            val versions = mutableListOf<PresetVersion>()
            for (m in root.getJSONArray("modes").objects()) {
                val id = m.getString("id")
                val perVehicle = m.getBoolean("perVehicle")
                presets += TransportPreset(
                    id, m.getString("name"), m.getDouble("gCo2PerKm"), perVehicle, perVehicle, m.getDouble("typicalSpeedKmh"),
                    hidden = m.optBoolean("hidden", false), shiftByDefault = m.getBoolean("countsInModalShiftByDefault"),
                )
                for (v in m.getJSONArray("versions").objects()) {
                    versions += PresetVersion(
                        id, v.getString("from"), v.getString("name"), v.getDouble("gCo2PerKm"), v.getDouble("typicalSpeedKmh"),
                        v.getBoolean("perVehicle"), v.getBoolean("countsInModalShiftByDefault"), millis(v.getString("editedAt")),
                    )
                }
            }
            // the built-in modes must always exist (a file never lacks them, but be safe)
            val known = presets.map { it.id }.toSet()
            presets += DefaultPresets.all.filter { it.id !in known }
            val ids = presets.map { it.id }.toSet()

            val days = mutableListOf<DayRecord>()
            val segments = mutableListOf<TripSegment>()
            for (day in root.getJSONArray("days").objects()) {
                val date = day.getString("date")
                java.time.LocalDate.parse(date)
                val validated = day.getBoolean("validated")
                days += DayRecord(date, validated, if (day.isNull("validatedAt")) null else millis(day.getString("validatedAt")))
                for (t in day.getJSONArray("trips").objects()) {
                    val mode = t.getString("modeId")
                    if (mode !in ids) throw ImportException(Problem.UNKNOWN_MODE, mode, "A trip uses an unknown mode ($mode).")
                    segments += TripSegment(
                        dayDate = date, startMillis = millis(t.getString("start")), endMillis = millis(t.getString("end")),
                        distanceKm = t.getDouble("km"), presetId = mode, passengers = t.getInt("passengers"),
                        manual = t.getBoolean("manual"), modalShiftOverride = t.nullableBool("modalShiftOverride"),
                        comment = if (t.isNull("comment")) null else t.getString("comment").ifBlank { null },
                    )
                }
            }
            val points = if (root.has("gpsPoints")) root.getJSONArray("gpsPoints").objects().map { p ->
                LocationPoint(
                    timestampMillis = millis(p.getString("time")), latitude = p.getDouble("lat"), longitude = p.getDouble("lon"),
                    accuracyMeters = if (p.isNull("accuracyM")) null else p.getDouble("accuracyM").toFloat(),
                )
            } else emptyList()
            val st = root.getJSONObject("settings")
            return Imported(presets, versions, days, segments, points, st.getInt("reminderHour"), st.getInt("reminderMinute"))
        } catch (e: ImportException) {
            throw e
        } catch (e: JSONException) {
            throw ImportException(Problem.NOT_VALID, "${e.message}", "The file is not a valid MovePulse export (${e.message}).")
        } catch (e: java.time.DateTimeException) {
            throw ImportException(Problem.BAD_DATE, "${e.message}", "A date in the file is not valid (${e.message}).")
        } catch (e: IllegalArgumentException) {
            throw ImportException(Problem.BAD_VALUE, "${e.message}", "A value in the file is not valid (${e.message}).")
        }
    }
}
