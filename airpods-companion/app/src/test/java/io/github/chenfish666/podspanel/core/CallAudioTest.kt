package io.github.chenfish666.podspanel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAudioTest {

    @Test
    fun `ordinary playback is not a call`() {
        assertFalse(CallAudio.isCall(0))
        // MODE_CURRENT and MODE_INVALID are not modes the phone is ever in.
        assertFalse(CallAudio.isCall(-1))
        assertFalse(CallAudio.isCall(-2))
    }

    @Test
    fun `ringing, phone calls and app calls all count`() {
        for (mode in 1..6) assertTrue("mode $mode", CallAudio.isCall(mode))
        assertEquals("App 通話", CallAudio.modeLabel(3))
    }
}

class ChipTextTest {

    private fun status(model: Int, left: Int?, right: Int?) = PodsStatus(
        modelCode = model, left = left, right = right, case = 60,
        leftCharging = false, rightCharging = false, caseCharging = false,
        leftInEar = true, rightInEar = true, lid = LidState.NOT_IN_CASE,
        connection = ConnectionState.MUSIC, colorCode = 0,
    )

    @Test
    fun `both earbuds fit in a few characters`() {
        assertEquals("左90 右80", ChipText.of(status(0x3020, 90, 80)))
    }

    @Test
    fun `one earbud or a single headset`() {
        assertEquals("左90%", ChipText.of(status(0x3020, 90, null)))
        assertEquals("70%", ChipText.of(status(0x0A20, 70, null)))
    }

    @Test
    fun `nothing to show without a level`() {
        assertNull(ChipText.of(status(0x3020, null, null)))
    }
}
