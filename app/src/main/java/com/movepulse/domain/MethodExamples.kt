package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import com.movepulse.data.LocationPoint
import com.movepulse.data.TripSegment
import kotlin.math.sin

/**
 * A worked example for the in-app "How detection works" page. The points are synthetic, but the segments and
 * speeds are produced by the real [AutoSegmenter] (so the page cannot drift away from the code).
 */
data class MethodExample(
    val title: String,
    val story: String,
    /** All the recorded points, including the unreliable ones. */
    val allPoints: List<LocationPoint>,
    val segments: List<TripSegment>,
    /** Raw speeds of all points (unreliable ones included). */
    val rawProfile: List<AutoSegmenter.SpeedSample>,
    /** Speeds of the reliable points, the ones the detector uses. */
    val usedProfile: List<AutoSegmenter.SpeedSample>,
    val lesson: String,
) {
    val startMillis get() = allPoints.first().timestampMillis
    val endMillis get() = allPoints.last().timestampMillis
}

object MethodExamples {
    private fun build(
        title: String, story: String, lesson: String, points: List<LocationPoint>,
    ): MethodExample {
        val sorted = points.sortedBy { it.timestampMillis }
        val used = usablePoints(sorted)
        return MethodExample(
            title, story, sorted,
            AutoSegmenter.segment(used, "example"),
            AutoSegmenter.speedProfile(sorted),
            AutoSegmenter.speedProfile(used),
            lesson,
        )
    }

    fun all(): List<MethodExample> = listOf(
        build(
            "A walk with a short stop",
            "5 min of walking, 3 min at a shop, 5 min of walking again.",
            "The 3-minute pause is shorter than 5 minutes, so it does not split the trip: one walking segment.",
            SyntheticTrack().move(5.0, 0.0, 4.5).still(3.0, 6.0).move(5.0, 90.0, 4.5).still(2.0, 6.0).build(),
        ),
        build(
            "Wandering at home",
            "20 minutes moving around inside a house, GPS noise included.",
            "The speeds look like walking, but the positions never leave a ~60 m area (less than 150 m): no segment.",
            SyntheticTrack().wander(20.0).build(),
        ),
        build(
            "A coarse position fix",
            "10 minutes at the office. Twice the phone returns a network position (accuracy ±400 m) 385 m away.",
            "Raw, the two jumps look like 25–45 km/h. Points with an accuracy above 100 m are ignored: no segment.",
            SyntheticTrack("11:30").still(10.0).build().let { base ->
                val a = base[5]; val b = base[14]
                val dLat = 385.0 / 111_190.0
                base + listOf(
                    a.copy(id = 0, timestampMillis = a.timestampMillis + 15_000, latitude = a.latitude + dLat, accuracyMeters = 400f),
                    b.copy(id = 0, timestampMillis = b.timestampMillis + 15_000, latitude = b.latitude + dLat, accuracyMeters = 400f),
                )
            },
        ),
        build(
            "A jog",
            "12 minutes at about 10 km/h.",
            "Fast (≥ 7 km/h) but steady: median under 13 km/h, p90 ≤ 16 km/h, max ≤ 20 km/h gives Running.",
            SyntheticTrack().move(12.0, 0.0, 5.0) { s -> 10 + 1.5 * sin(s / 50) }.still(2.0).build(),
        ),
        build(
            "A car in a traffic jam",
            "6 min of driving, 2 min creeping at 4 km/h, 6 min of driving.",
            "The crawl is shorter than 5 min and lies between two fast runs, so it stays inside the trip. " +
                "Over the whole trip the max is above 35 km/h: one car segment (without this rule the second part, " +
                "at 25–30 km/h without peaks, would look like a bike).",
            SyntheticTrack().move(6.0, 0.0, 5.0) { s -> 42 + 12 * sin(s / 30) }
                .move(2.0, 0.0, 4.0)
                .move(6.0, 0.0, 5.0) { s -> 28 + 8 * sin(s / 40) }.still(2.0).build(),
        ),
    )

    fun presetName(id: String): String = DefaultPresets.all.firstOrNull { it.id == id }?.name ?: id
}
