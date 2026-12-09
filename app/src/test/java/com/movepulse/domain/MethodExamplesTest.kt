package com.movepulse.domain

import com.movepulse.data.DefaultPresets
import org.junit.Assert.assertEquals
import org.junit.Test

/** The in-app documentation shows these outcomes: make sure they stay true when the rules change. */
class MethodExamplesTest {
    private val ex = MethodExamples.all().associateBy { it.title }

    private fun modes(title: String) = ex.getValue(title).segments.map { it.presetId }

    @Test fun walkWithShortStopIsOneWalk() = assertEquals(listOf(DefaultPresets.WALK), modes("A walk with a short stop"))
    @Test fun wanderingAtHomeGivesNothing() = assertEquals(emptyList<String>(), modes("Wandering at home"))
    @Test fun coarseFixesGiveNothing() = assertEquals(emptyList<String>(), modes("A coarse position fix"))
    @Test fun jogIsRunning() = assertEquals(listOf(DefaultPresets.RUNNING), modes("A jog"))
    @Test fun trafficJamIsOneCar() = assertEquals(listOf(DefaultPresets.MY_CAR), modes("A car in a traffic jam"))
}
