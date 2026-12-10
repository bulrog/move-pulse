package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.PresetVersion
import com.movepulse.data.TransportPreset
import com.movepulse.data.TripSegment
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class PeriodKind { WEEK, MONTH, ALL }

/** Totals of one mode over a period. */
data class ModeTotal(val preset: TransportPreset, val km: Double, val minutes: Long, val co2Grams: Double)

/**
 * What modal shift saved: for every trip counted as replacing the car ([PeriodSummaries.counts]), the CO₂ the same distance would have emitted
 * in [CAR_PRESET] (with the factor it had that day) with one person ([carCo2Grams]) compared with what was really emitted ([actualCo2Grams]).
 */
data class ModalShift(val km: Double, val carCo2Grams: Double, val actualCo2Grams: Double) {
    val avoidedGrams get() = carCo2Grams - actualCo2Grams
}

data class PeriodSummary(
    val days: Int,
    val validatedDays: Int,
    val totalKm: Double,
    val co2Grams: Double,
    val byMode: List<ModeTotal>,
    val shift: ModalShift,
) {
    /** Extra CO₂ (in % of what was emitted) if the shifted trips had been made by car; null when nothing was emitted. */
    val extraPercentIfCar: Double? get() = if (co2Grams > 0) shift.avoidedGrams / co2Grams * 100 else null

    /** Reduction (in %) compared with doing the whole period the way the shifted trips would have been done by car. */
    val reductionPercent: Double? get() {
        val allByCar = co2Grams - shift.actualCo2Grams + shift.carCo2Grams
        return if (allByCar > 0) shift.avoidedGrams / allByCar * 100 else null
    }
}

object PeriodSummaries {
    /** The car used as reference: yours, alone. */
    const val CAR_PRESET = DefaultPresets.MY_CAR

    /** Can a trip in this mode count as replacing the car (and so offer the switch)? Not cars themselves, not the plane, and cleaner than the car. */
    fun replacesCar(preset: TransportPreset, car: TransportPreset): Boolean =
        preset.id != DefaultPresets.MY_CAR && preset.id != DefaultPresets.OTHER_CAR && preset.id != DefaultPresets.PLANE &&
            preset.emissionGPerKm < car.emissionGPerKm

    /** Does this trip count in the modal shift? The user's choice if any, else the default of its mode. */
    fun counts(seg: TripSegment, preset: TransportPreset, car: TransportPreset): Boolean =
        replacesCar(preset, car) && (seg.modalShiftOverride ?: preset.shiftByDefault)

    /** First and last day (inclusive) of the period containing [anchor]; null for [PeriodKind.ALL]. */
    fun range(kind: PeriodKind, anchor: LocalDate): ClosedRange<LocalDate>? = when (kind) {
        PeriodKind.WEEK -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it..it.plusDays(6) }
        PeriodKind.MONTH -> anchor.withDayOfMonth(1).let { it..it.with(TemporalAdjusters.lastDayOfMonth()) }
        PeriodKind.ALL -> null
    }

    fun build(
        segments: List<TripSegment>,
        presets: List<TransportPreset>,
        validatedDates: Set<String>,
        range: ClosedRange<LocalDate>?,
        history: List<PresetVersion> = emptyList(),
        validatedOnly: Boolean = false,
    ): PeriodSummary {
        val byId = presets.associateBy { it.id }
        val car = byId.getValue(CAR_PRESET)
        val inRange = segments.filter { s ->
            (!validatedOnly || s.dayDate in validatedDates) &&
                (range == null || runCatching { LocalDate.parse(s.dayDate) }.getOrNull()?.let { it in range } == true)
        }
        val byMode = inRange.groupBy { it.presetId }.mapNotNull { (id, segs) ->
            val p = byId[id] ?: return@mapNotNull null
            ModeTotal(PresetVersions.at(p, history, segs.maxOf { it.dayDate }), segs.sumOf { it.distanceKm }, segs.sumOf { (it.endMillis - it.startMillis) / 60_000 },
                segs.sumOf { DayValidation.segmentCo2(it, PresetVersions.at(p, history, it.dayDate)) })
        }.sortedByDescending { it.co2Grams }
        val shifted = inRange.filter { s -> byId[s.presetId]?.let { counts(s, PresetVersions.at(it, history, s.dayDate), PresetVersions.at(car, history, s.dayDate)) } == true }
        val shiftKm = shifted.sumOf { it.distanceKm }
        val shift = ModalShift(
            km = shiftKm,
            carCo2Grams = shifted.sumOf { s -> Calculations.co2Grams(PresetVersions.at(car, history, s.dayDate), s.distanceKm, 1) },
            actualCo2Grams = shifted.sumOf { s -> DayValidation.segmentCo2(s, PresetVersions.at(byId.getValue(s.presetId), history, s.dayDate)) },
        )
        val days = inRange.map { it.dayDate }.toSet()
        return PeriodSummary(
            days = days.size, validatedDays = days.count { it in validatedDates },
            totalKm = byMode.sumOf { it.km }, co2Grams = byMode.sumOf { it.co2Grams }, byMode = byMode, shift = shift,
        )
    }
}
