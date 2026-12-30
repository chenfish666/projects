package io.github.chenfish666.podspanel.core

import io.github.chenfish666.podspanel.core.OwnPairFilter.Companion.UNKNOWN_MODEL
import io.github.chenfish666.podspanel.core.OwnPairFilter.Identity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnPairFilterTest {

    private val mine = 0x3020
    private val strangers = 0x2420

    private fun OwnPairFilter.hear(
        model: Int, rssi: Int, at: Long, connected: Boolean = true, identity: Identity = Identity.UNKNOWN,
    ) = accept(model, rssi, connected, identity, at)

    @Test
    fun `a stranger next to the user is not adopted during a gap in the broadcasts`() {
        val filter = OwnPairFilter(model = mine)
        assertTrue(filter.hear(mine, -45, at = 0))
        assertFalse(filter.hear(strangers, -56, at = 15_000))
        assertFalse(filter.hear(strangers, -35, at = 600_000))
        assertEquals(mine, filter.model)
    }

    @Test
    fun `the own pair is learnt in the crowd of the report that showed a stranger's`() {
        // Strongest signal per model, as reported from the POCO F5.
        val crowd = mapOf(
            0x1420 to -59, 0x1920 to -73, 0x2720 to -70, 0x2420 to -56, 0x3620 to -56, 0x0E20 to -80,
            0x1F20 to -57, mine to -31, 0x1B20 to -77, 0x1320 to -81, 0x0F20 to -83, 0x0A20 to -96,
        )
        val filter = OwnPairFilter()
        for (second in 0..20) {
            for ((model, rssi) in crowd) {
                val accepted = filter.hear(model, rssi, at = second * 1_000L)
                if (accepted) assertEquals(mine, model)
            }
        }
        assertEquals(mine, filter.model)
    }

    @Test
    fun `whoever is heard first is not taken for the closest`() {
        val filter = OwnPairFilter()
        for (i in 0..5) assertFalse(filter.hear(strangers, -56, at = i * 1_000L))
        for (i in 6..20) filter.hear(mine, -35, at = i * 1_000L)
        assertEquals(mine, filter.model)
    }

    @Test
    fun `nothing is learnt when two pairs are about equally close`() {
        val filter = OwnPairFilter()
        for (i in 0..60) {
            assertFalse(filter.hear(mine, -50, at = i * 1_000L))
            assertFalse(filter.hear(strangers, -52, at = i * 1_000L))
        }
        assertEquals(UNKNOWN_MODEL, filter.model)
    }

    @Test
    fun `nothing is learnt without connected AirPods, or from afar`() {
        val filter = OwnPairFilter()
        for (i in 0..60) assertFalse(filter.hear(strangers, -40, at = i * 1_000L, connected = false))
        for (i in 0..60) assertFalse(filter.hear(strangers, -75, at = i * 1_000L))
        assertEquals(UNKNOWN_MODEL, filter.model)
    }

    @Test
    fun `while disconnected the own model only counts right next to the phone`() {
        val filter = OwnPairFilter(model = mine)
        assertFalse(filter.hear(mine, -75, at = 0, connected = false))
        assertTrue(filter.hear(mine, -45, at = 0, connected = false))
        assertTrue(filter.hear(mine, -80, at = 0, connected = true))
    }

    @Test
    fun `an identified pair counts whatever was assumed before`() {
        val filter = OwnPairFilter(model = strangers)
        assertTrue(filter.hear(mine, -80, at = 0, identity = Identity.OWN))
        assertEquals(mine, filter.model)
        // Someone else's of the same model, unidentified, while the own one is being identified.
        assertFalse(filter.hear(mine, -40, at = 1_000))
    }

    @Test
    fun `a stranger ruled out by the key never counts`() {
        val filter = OwnPairFilter(model = mine)
        assertFalse(filter.hear(mine, -30, at = 0, identity = Identity.STRANGER))
    }
}
