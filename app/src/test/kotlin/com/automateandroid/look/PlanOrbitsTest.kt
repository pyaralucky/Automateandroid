package com.automateandroid.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanOrbitsTest {
    @Test fun `a plan comes closer to the sun as its time comes`() {
        val orbits = listOf(12f, 6f, 1f, 0f).map { planOrbits(listOf(it)).single() }
        assertEquals(orbits.sortedDescending().distinct(), orbits)
    }

    @Test fun `two plans never share an orbit`() {
        listOf(0f to 0f, 0f to 12f, 12f to 12f, 23f to 24f, 3f to 3.1f).forEach { (first, second) ->
            val (near, far) = planOrbits(listOf(first, second))
            assertTrue("$first and $second hours", far - near > 0.41f)
            assertTrue("$first and $second hours", far < 2.29f)
        }
    }

    @Test fun `no plans need no orbits`() = assertEquals(emptyList<Float>(), planOrbits(emptyList()))
}
