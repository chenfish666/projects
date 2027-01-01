package io.github.chenfish666.podspanel.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SenderLockTest {

    private val lock = SenderLock()

    private fun levels(left: Int?, right: Int?, case: Int? = 50, color: Int = 0) = PodsStatus(
        modelCode = 0x3020, left = left, right = right, case = case,
        leftCharging = false, rightCharging = false, caseCharging = false,
        leftInEar = true, rightInEar = true,
        lid = LidState.NOT_IN_CASE, connection = ConnectionState.UNKNOWN, colorCode = color,
    )

    private val mine = levels(90, 90)
    private val theirs = levels(60, 70)

    private fun hear(sender: String?, status: PodsStatus, rssi: Int, second: Int, locked: Boolean = true) =
        lock.accept(sender, status, rssi, second * 1_000L, locked)

    @Test
    fun `once locked, a closer pair of the same model stays out`() {
        assertTrue(hear("mine", mine, -50, 0))
        for (s in 1..15) assertTrue(hear("mine", mine, -50, s))
        for (s in 16..75) {
            assertFalse(hear("theirs", theirs, -30, s))
            assertTrue(hear("mine", mine, -75, s))
        }
    }

    @Test
    fun `a stranger heard first after connecting gives way even when locked`() {
        assertTrue(hear("theirs", theirs, -58, 0))
        assertTrue(hear("mine", mine, -40, 3))
        for (s in 16..30) assertFalse(hear("theirs", theirs, -58, s))
    }

    @Test
    fun `a stranger does not slip in when the own pair goes quiet`() {
        assertTrue(hear("mine", mine, -50, 0))
        for (s in 1..5) assertFalse(hear("theirs", theirs, -40, s))
        for (s in 6..3600 step 10) assertFalse(hear("theirs", theirs, -40, s))
        assertTrue(hear("mine", levels(70, 70), -60, 3600))
    }

    @Test
    fun `a stranger with nearly the same levels is recognised by having been there before`() {
        val similar = levels(90, 80)
        assertTrue(hear("mine", mine, -50, 0))
        for (s in 1..5) assertFalse(hear("theirs", similar, -40, s))
        assertFalse(hear("theirs", similar, -40, 60))
        assertTrue(hear("mine after its address changed", levels(90, 80), -55, 61))
    }

    @Test
    fun `the own pair is found again under a new address`() {
        assertTrue(hear("mine", mine, -50, 0))
        assertTrue(hear("mine 2", levels(90, 80), -58, 30))
        assertTrue(hear("mine 3", levels(80, 80, case = null), -58, 900))
        assertFalse(hear("theirs", levels(20, 30), -40, 960))
    }

    @Test
    fun `charging during a break is taken into account`() {
        assertTrue(hear("mine", levels(20, 20), -50, 0))
        assertTrue(hear("mine 2", levels(70, 70, case = 40), -50, 15 * 60))
    }

    @Test
    fun `another colour is never the same pair`() {
        assertTrue(hear("mine", mine, -50, 0))
        assertFalse(hear("theirs", levels(90, 90, color = 2), -40, 60))
    }

    @Test
    fun `before locking, a clearly closer pair takes over`() {
        assertTrue(hear("theirs", theirs, -58, 0, locked = false))
        assertFalse(hear("mine", mine, -50, 1, locked = false))
        assertTrue(hear("mine", mine, -35, 2, locked = false))
        assertFalse(hear("theirs", theirs, -58, 3, locked = false))
    }

    @Test
    fun `a pair the user rejects is not shown again`() {
        assertTrue(hear("theirs", theirs, -40, 0, locked = false))
        lock.reject()
        assertFalse(hear("theirs", theirs, -40, 1, locked = false))
        assertTrue(hear("mine", mine, -50, 2, locked = false))
    }

    @Test
    fun `from afar, the closest is taken after listening for a while`() {
        for (s in 0..14) {
            assertFalse(hear("theirs", theirs, -78, s))
            assertFalse(hear("mine", mine, -66, s))
        }
        assertFalse(hear("theirs", theirs, -78, 15))
        assertTrue(hear("mine", mine, -66, 15))
    }

    @Test
    fun `a system that hides the sender falls back to the model alone`() {
        assertTrue(hear(null, mine, -50, 0))
        assertTrue(hear(null, mine, -50, 1))
    }
}
