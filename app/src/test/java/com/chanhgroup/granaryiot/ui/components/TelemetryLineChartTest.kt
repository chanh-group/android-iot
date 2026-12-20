package com.chanhgroup.granaryiot.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TelemetryLineChartTest {
    @Test
    fun `chart bounds pad negative positive and mixed readings outward`() {
        listOf(
            Triple(-20.0, -10.0, -21.2 to -9.4),
            Triple(-10.0, -10.0, -10.6 to -9.4),
            Triple(10.0, 20.0, 9.4 to 21.2),
            Triple(-10.0, 20.0, -10.6 to 21.2),
            Triple(0.0, 0.0, -0.5 to 0.5),
            Triple(-0.0001, 0.0001, -0.5001 to 0.5001),
        ).forEach { (min, max, expected) ->
            val (lower, upper) = chartYBounds(min, max)
            assertEquals(expected.first, lower, 1e-9)
            assertEquals(expected.second, upper, 1e-9)
        }
    }

    @Test
    fun `nearest sorted position handles boundaries ties and duplicates`() {
        val positions = listOf(0f, 0.25f, 0.25f, 0.75f, 1f)
        assertEquals(0, nearestSortedPosition(positions, -1f))
        assertEquals(1, nearestSortedPosition(positions, 0.25f))
        assertEquals(1, nearestSortedPosition(positions, 0.5f))
        assertEquals(3, nearestSortedPosition(positions, 0.6f))
        assertEquals(4, nearestSortedPosition(positions, 2f))
        assertEquals(0, nearestSortedPosition(listOf(0.5f, 0.5f), 1f))
    }

    @Test
    fun `gas line only connects adjacent source samples`() {
        assertEquals(true, gasPointsConnect(2, 3))
        assertEquals(false, gasPointsConnect(2, 4))
    }
}
