package com.movepulse.ui

import com.movepulse.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.snapshotFlow
import androidx.room.withTransaction
import com.movepulse.data.AppDatabase
import com.movepulse.data.DayRecord
import com.movepulse.data.LocationPoint
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import com.movepulse.data.DefaultPresets
import com.movepulse.domain.PeriodSummaries
import com.movepulse.data.MockData
import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset
import com.movepulse.domain.PresetVersions
import com.movepulse.data.TripSegment
import com.movepulse.domain.Calculations
import com.movepulse.data.AppSettings
import com.movepulse.domain.AutoSegmenter
import com.movepulse.domain.usablePoints
import com.movepulse.domain.fillFreeTime
import com.movepulse.reminder.ReminderScheduler
import androidx.compose.runtime.snapshots.Snapshot
import com.movepulse.domain.DayHistory
import com.movepulse.domain.DayListItem
import com.movepulse.domain.DaySummary
import com.movepulse.domain.DayValidation
import com.movepulse.domain.SegmentOps
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor

enum class ViewMode { LIST, TIMELINE }

class DayViewModel(application: Application) : AndroidViewModel(application) {
    /** A context in the language of the app (read each time: the language can change while the ViewModel lives). */
    private val text: android.content.Context get() = com.movepulse.AppLanguage.wrap(getApplication())

    /** The day being shown. Changed with [selectDate]. */
    var date by mutableStateOf(LocalDate.now())
        private set
    /** Every preset, including hidden ones (trips may still use them). */
    var allPresets by mutableStateOf(DefaultPresets.all)
        private set

    /** Every change of a CO₂ factor (see PresetVersion). */
    var versionHistory by mutableStateOf<List<PresetVersion>>(emptyList())
        private set

    /** The presets offered in the selectors, as they were on the shown day. */
    val presets get() = allPresets.filter { !it.hidden }.map { PresetVersions.at(it, versionHistory, date.toString()) }
    private val db = AppDatabase.get(application)
    private val dateKey get() = date.toString()
    private var points: List<LocationPoint> = emptyList()

    /** Every stored point of the day, including the imprecise ones (for the debug view). */
    var rawPoints by mutableStateOf<List<LocationPoint>>(emptyList())
        private set

    /** Debug view: GPS speed, accuracy and position charts next to the timeline. */
    var debug by mutableStateOf(false)
    private var nextId = 1000L
    private val dayStartMillis get() = MockData.epochMillis(date, "00:00")

    var segments by mutableStateOf<List<TripSegment>>(emptyList())
        private set

    /** False until the day has been loaded from the database. */
    var loaded by mutableStateOf(false)
        private set

    var mode by mutableStateOf(ViewMode.LIST)
    var selectedId by mutableStateOf<Long?>(null)

    /** Snapshot of the segments at the time the user validated the day (null = never). */
    private var validatedSnapshot by mutableStateOf<List<TripSegment>?>(null)
    val isValidated get() = validatedSnapshot == segments

    val summary: DaySummary get() = DayValidation.summarize(segments, allPresets, versionHistory)


    fun segmentCo2(seg: TripSegment) = DayValidation.segmentCo2(seg, preset(seg.presetId))

    /** Validates the day if it has no issue; returns whether it succeeded. */
    fun validateDay(): Boolean {
        val ok = summary.isValid
        if (ok) validatedSnapshot = segments
        return ok
    }

    // Timeline viewport, in minutes of the day.
    var viewStartMin by mutableFloatStateOf(0f)
        private set
    var visibleMin by mutableFloatStateOf(1440f)
        private set

    init {
        viewModelScope.launch {
            db.presetDao().insertAll(DefaultPresets.all)
            allPresets = db.presetDao().all()
            versionHistory = db.presetDao().versions()
            loadDay(date)
            val st = db.settingsDao().get() ?: AppSettings().also { db.settingsDao().save(it) }
            reminderHour = st.reminderHour
            reminderMinute = st.reminderMinute
            ReminderScheduler.schedule(getApplication(), st.reminderHour, st.reminderMinute)
            loaded = true

            // Write-through: persist every change of the segments or of the validation of the shown day.
            // Switching day is not an edit: it is skipped here (the previous day is saved by selectDate).
            var shownDate = date
            snapshotFlow { Triple(date, segments, validatedSnapshot) }.drop(1).collect { (d, segs, validated) ->
                if (d != shownDate) { shownDate = d; return@collect }
                save(d.toString(), segs, validated)
            }
        }
    }

    private suspend fun save(key: String, segs: List<TripSegment>, validated: List<TripSegment>?) {
        db.dayDao().upsert(DayRecord(key, validated == segs, if (validated == segs) System.currentTimeMillis() else null))
        db.segmentDao().replaceDay(key, segs)
    }

    /** Loads a day from the database and shows it. */
    private suspend fun loadDay(d: LocalDate) {
        val key = d.toString()
        val start = MockData.epochMillis(d, "00:00")
        val record = db.dayDao().get(key) ?: DayRecord(key).also { db.dayDao().upsert(it) }
        val raw = db.pointDao().between(start, start + 24 * 60 * SegmentOps.MINUTE)
        val pts = usablePoints(raw)
        val segs = db.segmentDao().forDay(key)
        rawPoints = raw
        points = pts
        // Ids are unique across ALL days (primary key): start after the highest one stored, not just this day's.
        nextId = maxOf(nextId, db.segmentDao().maxId() + 1, (segs.maxOfOrNull { it.id } ?: 0L) + 1)
        // One atomic change, so that the write-through never sees a new date with the old segments.
        Snapshot.withMutableSnapshot {
            date = d
            segments = segs
            validatedSnapshot = if (record.validated) segs else null
            selectedId = null
        }
        fitViewport()
    }

    /** Saves the shown day, then shows [target] (not in the future). */
    fun selectDate(target: LocalDate) {
        if (target == date || target.isAfter(LocalDate.now())) return
        viewModelScope.launch {
            save(dateKey, segments, validatedSnapshot)
            loadDay(target)
        }
    }

    /** Days that have data, for the day list. */
    var history by mutableStateOf<List<DayListItem>>(emptyList())
        private set

    fun refreshHistory() {
        viewModelScope.launch {
            save(dateKey, segments, validatedSnapshot)
            history = DayHistory.build(
                db.segmentDao().all(), db.dayDao().all(), db.pointDao().days(), allPresets, LocalDate.now(), versionHistory,
            )
        }
    }

    /** Every stored segment and the validated days, for the week / month summaries. */
    var allSegments by mutableStateOf<List<TripSegment>>(emptyList())
        private set
    var validatedDates by mutableStateOf<Set<String>>(emptySet())
        private set
    var summaryLoaded by mutableStateOf(false)
        private set

    fun refreshSummary() {
        viewModelScope.launch {
            save(dateKey, segments, validatedSnapshot)
            allSegments = db.segmentDao().all()
            validatedDates = db.dayDao().all().filter { it.validated }.map { it.date }.toSet()
            summaryLoaded = true
        }
    }

    var reminderHour by mutableStateOf(20)
        private set
    var reminderMinute by mutableStateOf(30)
        private set

    fun setReminder(hour: Int, minute: Int) {
        reminderHour = hour
        reminderMinute = minute
        viewModelScope.launch { db.settingsDao().save(AppSettings(1, hour, minute)) }
        ReminderScheduler.schedule(getApplication(), hour, minute)
    }

    /** Reloads the day's GPS points and proposes segments for the time not covered yet. Returns how many were added. */
    fun recomputeFromGps(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            rawPoints = db.pointDao().between(dayStartMillis, dayStartMillis + 24 * 60 * SegmentOps.MINUTE)
            points = usablePoints(rawPoints)
            val before = segments.size
            val proposed = AutoSegmenter.segment(points, dateKey)
            segments = fillFreeTime(segments, proposed, points, { nextId++ })
            fitViewport()
            onDone(segments.size - before)
        }
    }

    /** Replaces today's segments by a fresh detection. GPS points are kept; manual edits are lost. */
    fun redetectFromGps(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            rawPoints = db.pointDao().between(dayStartMillis, dayStartMillis + 24 * 60 * SegmentOps.MINUTE)
            points = usablePoints(rawPoints)
            validatedSnapshot = null
            // The detector returns id = 0 for every segment: give each one a unique id (the list uses them as keys).
            segments = AutoSegmenter.segment(points, dateKey).map { it.copy(id = nextId++) }
            fitViewport()
            onDone(segments.size)
        }
    }

    /** Deletes the segments, the GPS points and the validation of the day. */
    fun resetDay() {
        viewModelScope.launch {
            db.pointDao().deleteBetween(dayStartMillis, dayStartMillis + 24 * 60 * SegmentOps.MINUTE)
            rawPoints = emptyList()
            points = emptyList()
            segments = emptyList()
            validatedSnapshot = null
        }
    }

    private fun fitViewport() {
        if (segments.isEmpty()) { viewStartMin = 0f; visibleMin = 1440f; return }
        val first = floor(minuteOfDay(segments.first().startMillis) / 60f - 1f).coerceAtLeast(0f) * 60f
        val last = ceil(minuteOfDay(segments.last().endMillis) / 60f + 1f).coerceAtMost(24f) * 60f
        viewStartMin = first
        visibleMin = (last - first).coerceAtLeast(MIN_VISIBLE)
    }

    fun minuteOfDay(millis: Long): Float = (millis - dayStartMillis) / SegmentOps.MINUTE.toFloat()

    fun millisOfMinute(minute: Float): Long = dayStartMillis + (minute * SegmentOps.MINUTE).toLong()

    /** Pinch-zoom + pan on the timeline, anchored on the gesture centroid. */
    fun transform(centroidX: Float, panX: Float, zoom: Float, widthPx: Float) {
        val oldPpm = widthPx / visibleMin
        val anchor = viewStartMin + centroidX / oldPpm
        val newVisible = (visibleMin / zoom).coerceIn(MIN_VISIBLE, 1440f)
        val newPpm = widthPx / newVisible
        visibleMin = newVisible
        viewStartMin = (anchor - centroidX / newPpm - panX / newPpm).coerceIn(0f, 1440f - newVisible)
    }

    /** A mode as it was on the shown day (name, factor, speed, options). */
    fun preset(id: String) = PresetVersions.at(allPresets.first { it.id == id }, versionHistory, date.toString())

    /** Saves a new or edited preset (CO₂ is computed from the preset when shown, so past trips follow the change). */
    fun savePreset(p: TransportPreset) {
        viewModelScope.launch {
            db.presetDao().upsert(p.copy(name = PresetNames.toStored(text, p.id, p.name)))
            allPresets = db.presetDao().all()
        }
    }

    /** Records that the mode [p] has these values from [validFrom] (yyyy-MM-dd); earlier days keep what they had. */
    fun changeVersion(p: TransportPreset, validFrom: String) {
        viewModelScope.launch {
            db.presetDao().upsertVersion(PresetVersions.versionOf(p.copy(name = PresetNames.toStored(text, p.id, p.name)), validFrom, System.currentTimeMillis()))
            versionHistory = db.presetDao().versions()
        }
    }

    fun removeVersion(presetId: String, validFrom: String) {
        viewModelScope.launch {
            db.presetDao().deleteVersion(presetId, validFrom)
            versionHistory = db.presetDao().versions()
        }
    }

    /** The days (yyyy-MM-dd, oldest first) that have trips using the mode, and how many trips. */
    fun presetUsage(id: String, onResult: (List<String>, Int) -> Unit) {
        viewModelScope.launch {
            save(dateKey, segments, validatedSnapshot)
            val used = db.segmentDao().all().filter { it.presetId == id }
            onResult(used.map { it.dayDate }.distinct().sorted(), used.size)
        }
    }

    /**
     * Deletes a mode the user added. Built-in modes and modes still used by a trip are refused
     * (the trips would lose their mode); [onDone] receives an error message, or null when deleted.
     */
    fun deletePreset(id: String, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            if (DefaultPresets.isBuiltIn(id)) { onDone(text.getString(R.string.vm_builtin_no_delete)); return@launch }
            save(dateKey, segments, validatedSnapshot)
            val used = db.segmentDao().all().count { it.presetId == id }
            if (used > 0) { onDone(text.getString(R.string.vm_still_used, used)); return@launch }
            db.presetDao().delete(id)
            allPresets = db.presetDao().all()
            versionHistory = db.presetDao().versions()
            onDone(null)
        }
    }

    /** Writes the export file(s) to the cache folder and returns them; GPS points only when [includeGps]. */
    fun export(asCsv: Boolean, includeGps: Boolean, onReady: (Result<Pair<List<java.io.File>, String>>) -> Unit) {
        viewModelScope.launch {
            save(dateKey, segments, validatedSnapshot)
            val result = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val data = com.movepulse.domain.Exporter.Data(
                    segments = db.segmentDao().all(), days = db.dayDao().all(), presets = db.presetDao().all(),
                    versions = db.presetDao().versions(), points = if (includeGps) db.pointDao().all() else emptyList(),
                    exportedAtMillis = System.currentTimeMillis(), reminderHour = reminderHour, reminderMinute = reminderMinute,
                )
                val dir = java.io.File(getApplication<Application>().cacheDir, "export").apply { deleteRecursively(); mkdirs() }
                val stamp = java.time.LocalDate.now().toString()
                // Check what was really written: read each file back from disk and compare it with the stored data.
                val files: List<java.io.File>
                val problem: String?
                if (asCsv) {
                    val trips = java.io.File(dir, "movepulse-trips-$stamp.csv").apply { writeText(com.movepulse.domain.Exporter.tripsCsv(data)) }
                    val gps = if (includeGps) java.io.File(dir, "movepulse-gps-$stamp.csv").apply { writeText(com.movepulse.domain.Exporter.pointsCsv(data)) } else null
                    files = listOfNotNull(trips, gps)
                    problem = com.movepulse.domain.Exporter.verifyCsv(data, trips.readText(), gps?.readText())
                } else {
                    val f = java.io.File(dir, "movepulse-export-$stamp.json").apply { writeText(com.movepulse.domain.Exporter.json(data)) }
                    files = listOf(f)
                    problem = com.movepulse.domain.Exporter.verifyJson(data, f.readText())
                }
                if (problem != null) { dir.deleteRecursively(); throw IllegalStateException(text.getString(R.string.export_check_failed, problem)) }
                val nTrips = data.segments.size
                files to (if (includeGps) text.getString(R.string.export_checked_gps, nTrips, data.points.size) else text.getString(R.string.export_checked, nTrips))
            } }
            onReady(result)
        }
    }

    /** What is stored on the phone, or in an import file. */
    data class Counts(val days: Int, val trips: Int, val points: Int, val addedModes: Int)

    /** Reads and checks an export file; [onResult] gets the parsed data with the counts of what is stored now, or an error message. */
    fun prepareImport(uri: android.net.Uri, onResult: (Result<Triple<com.movepulse.domain.Importer.Imported, Counts, Counts>>) -> Unit) {
        viewModelScope.launch {
            save(dateKey, segments, validatedSnapshot)
            val result = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw com.movepulse.domain.Importer.ImportException(com.movepulse.domain.Importer.Problem.UNREADABLE, "", "The file cannot be read.")
                    val imported = com.movepulse.domain.Importer.parse(text)
                    val segs = db.segmentDao().all()
                    val now = Counts(segs.map { it.dayDate }.distinct().size, segs.size, db.pointDao().count(), db.presetDao().all().count { !DefaultPresets.isBuiltIn(it.id) })
                    val inFile = Counts(imported.segments.map { it.dayDate }.distinct().size, imported.segments.size, imported.points.size, imported.presets.count { !DefaultPresets.isBuiltIn(it.id) })
                    Triple(imported, now, inFile)
                }
            }
            onResult(result)
        }
    }

    /** Replaces everything stored (trips, days, GPS points, modes and their history, reminder) by the imported data. */
    fun importData(r: com.movepulse.domain.Importer.Imported, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            val error = runCatching {
                db.withTransaction {
                    db.segmentDao().deleteAll(); db.dayDao().deleteAll(); db.pointDao().deleteAll()
                    db.presetDao().deleteAllVersions(); db.presetDao().deleteAll()
                    db.presetDao().insertAll(r.presets)
                    db.presetDao().insertAll(DefaultPresets.all) // built-in modes added since the file was exported (existing ones are kept)
                    r.versions.forEach { db.presetDao().upsertVersion(it) }
                    r.days.forEach { db.dayDao().upsert(it) }
                    r.segments.map { it.dayDate }.distinct().filter { d -> r.days.none { it.date == d } }.forEach { db.dayDao().upsert(DayRecord(it)) }
                    db.segmentDao().insertAll(r.segments)
                    r.points.chunked(500).forEach { db.pointDao().insertAll(it) }
                    db.settingsDao().save(AppSettings(reminderHour = r.reminderHour, reminderMinute = r.reminderMinute))
                }
            }.exceptionOrNull()
            if (error != null) { onDone(text.getString(R.string.vm_import_failed, (error as? com.movepulse.domain.Importer.ImportException)?.let { importMessage(text, it) } ?: error.message)); return@launch }
            allPresets = db.presetDao().all()
            versionHistory = db.presetDao().versions()
            reminderHour = r.reminderHour; reminderMinute = r.reminderMinute
            ReminderScheduler.schedule(getApplication(), r.reminderHour, r.reminderMinute)
            loadDay(date)
            onDone(null)
        }
    }

    fun newPresetId() = "custom_" + System.currentTimeMillis()

    fun moveBoundary(i: Int, millis: Long) {
        segments = SegmentOps.moveBoundary(segments, i, millis, points)
    }

    private val dayEndMillis get() = dayStartMillis + 24 * 60 * SegmentOps.MINUTE

    fun isFreeEdge(i: Int, isEnd: Boolean) = SegmentOps.isFreeEdge(segments, i, isEnd)

    fun edgeLimits(i: Int, isEnd: Boolean) = SegmentOps.edgeLimits(segments, i, isEnd, dayStartMillis, dayEndMillis)

    fun moveEdge(i: Int, isEnd: Boolean, millis: Long) {
        segments = SegmentOps.moveEdge(segments, i, isEnd, millis, dayStartMillis, dayEndMillis, points)
    }

    /** Allowed range for the start or end time of segment [i] (a time shared with a neighbouring trip moves that trip too). */
    fun timeLimits(i: Int, isEnd: Boolean): Pair<Long, Long> {
        if (isFreeEdge(i, isEnd)) return edgeLimits(i, isEnd)
        return if (isEnd) (segments[i].startMillis + SegmentOps.MINUTE) to (segments[i + 1].endMillis - SegmentOps.MINUTE)
        else (segments[i - 1].startMillis + SegmentOps.MINUTE) to (segments[i].endMillis - SegmentOps.MINUTE)
    }

    /** Moves the start or end of segment [i]; a boundary shared with the previous/next trip moves for both. */
    fun setTime(i: Int, isEnd: Boolean, millis: Long) {
        if (isFreeEdge(i, isEnd)) moveEdge(i, isEnd, millis) else moveBoundary(if (isEnd) i else i - 1, millis)
    }

    private var lastPresetId = DefaultPresets.MY_CAR

    /** Time step of the timeline grid for the current zoom (minutes). */
    fun axisStep(): Int = when {
        visibleMin > 480f -> 60
        visibleMin > 200f -> 30
        visibleMin > 90f -> 10
        else -> 5
    }

    /**
     * Tap on an empty spot of the timeline: creates a manual segment as long as the zoom step
     * (e.g. one hour when the grid shows hours) and selects it so its preset can be chosen.
     */
    fun createAt(tapMinute: Float) {
        val (start, end) = SegmentOps.cellAround(segments, millisOfMinute(tapMinute), axisStep(), dayStartMillis, dayEndMillis) ?: return
        val distance = gpsDistanceKm(start, end) ?: estimateKm(lastPresetId, start, end)
        val id = nextId++
        segments = SegmentOps.insertSorted(
            segments,
            TripSegment(id = id, dayDate = date.toString(), startMillis = start, endMillis = end,
                distanceKm = distance, presetId = lastPresetId, manual = true),
        )
        selectedId = id
    }

    fun setDistance(id: Long, km: Double) {
        segments = segments.map { if (it.id == id) it.copy(distanceKm = km.coerceAtLeast(0.0)) else it }
    }

    fun split(i: Int) { segments = SegmentOps.split(segments, i, nextId++, points) }

    fun mergeWithNext(i: Int) { segments = SegmentOps.mergeWithNext(segments, i, points) }

    fun delete(id: Long) { segments = segments.filterNot { it.id == id } }

    fun setPreset(id: Long, presetId: String) {
        lastPresetId = presetId
        val usesPassengers = preset(presetId).usesPassengers
        segments = segments.map {
            if (it.id == id) it.copy(presetId = presetId, passengers = if (usesPassengers) it.passengers else 1) else it
        }
    }

    fun setPassengers(id: Long, passengers: Int) {
        segments = segments.map { if (it.id == id) it.copy(passengers = passengers.coerceAtLeast(1)) else it }
    }

    /** True when the trip could replace the car but is switched off for the modal shift (shown hatched). */
    fun excludedFromShift(seg: TripSegment): Boolean {
        val preset = preset(seg.presetId)
        val car = preset(DefaultPresets.MY_CAR)
        return PeriodSummaries.replacesCar(preset, car) && !PeriodSummaries.counts(seg, preset, car)
    }

    /** Sets the optional note of a trip; blank clears it. */
    fun setComment(id: Long, text: String) {
        val c = text.replace(Regex("\\s+"), " ").trim().take(MAX_COMMENT).ifEmpty { null }
        segments = segments.map { if (it.id == id) it.copy(comment = c) else it }
    }

    fun setCountsAsModalShift(id: Long, on: Boolean) {
        segments = segments.map { if (it.id == id) it.copy(modalShiftOverride = on) else it }
    }

    fun validate(start: Long, end: Long) = SegmentOps.validateRange(segments, start, end)

    fun gpsDistanceKm(start: Long, end: Long) = SegmentOps.gpsDistanceKm(points, start, end)

    fun estimateKm(presetId: String, start: Long, end: Long) =
        Calculations.estimateDistanceKm(preset(presetId), start, end)

    /** First hole in the day between two segments, used to prefill the manual form. */
    fun firstGap(): Pair<Long, Long>? =
        segments.zipWithNext().firstOrNull { (a, b) -> a.endMillis < b.startMillis }
            ?.let { (a, b) -> a.endMillis to b.startMillis }

    fun addManual(start: Long, end: Long, presetId: String, passengers: Int, distanceKm: Double) {
        if (validate(start, end) != null) return
        val seg = TripSegment(
            id = nextId++, dayDate = date.toString(), startMillis = start, endMillis = end,
            distanceKm = distanceKm, presetId = presetId, passengers = passengers, manual = true,
        )
        segments = SegmentOps.insertSorted(segments, seg)
    }

    companion object {
        const val MIN_VISIBLE = 45f
        const val MAX_COMMENT = 200
    }
}
