package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import org.junit.Assert.assertEquals
import org.junit.Test

/** The in-app documentation shows these outcomes: make sure they stay true when the rules change. */
class MethodExamplesTest {
    private val ex = MethodExamples.all().associateBy { it.id }

    private fun modes(title: String) = ex.getValue(title).segments.map { it.presetId }

    @Test fun walkWithShortStopIsOneWalk() = assertEquals(listOf(DefaultPresets.WALK), modes("walk_stop"))
    @Test fun wanderingAtHomeGivesNothing() = assertEquals(emptyList<String>(), modes("wander_home"))
    @Test fun coarseFixesGiveNothing() = assertEquals(emptyList<String>(), modes("coarse_fix"))
    @Test fun jogIsRunning() = assertEquals(listOf(DefaultPresets.RUNNING), modes("jog"))
    @Test fun trafficJamIsOneCar() = assertEquals(listOf(DefaultPresets.MY_CAR), modes("traffic_jam"))
}
