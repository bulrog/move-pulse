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
    /** Identifies the example; its texts are the string resources `example_<id>_title`, `_story` and `_lesson`. */
    val id: String,
    /** All the recorded points, including the unreliable ones. */
    val allPoints: List<LocationPoint>,
    val segments: List<TripSegment>,
    /** Raw speeds of all points (unreliable ones included). */
    val rawProfile: List<AutoSegmenter.SpeedSample>,
    /** Speeds of the reliable points, the ones the detector uses. */
    val usedProfile: List<AutoSegmenter.SpeedSample>,
) {
    val startMillis get() = allPoints.first().timestampMillis
    val endMillis get() = allPoints.last().timestampMillis
}

object MethodExamples {
    private fun build(
        id: String, points: List<LocationPoint>,
    ): MethodExample {
        val sorted = points.sortedBy { it.timestampMillis }
        val used = usablePoints(sorted)
        return MethodExample(
            id, sorted,
            AutoSegmenter.segment(used, "example"),
            AutoSegmenter.speedProfile(sorted),
            AutoSegmenter.speedProfile(used),
        )
    }

    fun all(): List<MethodExample> = listOf(
        build(
            "walk_stop",
            SyntheticTrack().move(5.0, 0.0, 4.5).still(3.0, 6.0).move(5.0, 90.0, 4.5).still(2.0, 6.0).build(),
        ),
        build(
            "wander_home",
            SyntheticTrack().wander(20.0).build(),
        ),
        build(
            "coarse_fix",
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
            "jog",
            SyntheticTrack().move(12.0, 0.0, 5.0) { s -> 10 + 1.5 * sin(s / 50) }.still(2.0).build(),
        ),
        build(
            "traffic_jam",
            SyntheticTrack().move(6.0, 0.0, 5.0) { s -> 42 + 12 * sin(s / 30) }
                .move(2.0, 0.0, 4.0)
                .move(6.0, 0.0, 5.0) { s -> 28 + 8 * sin(s / 40) }.still(2.0).build(),
        ),
    )
}
