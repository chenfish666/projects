package io.github.chenfish666.podspanel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectTimingTest {

    private var now = 100_000L
    private val timing = ConnectTiming { now }

    @Test
    fun countsFromTheFirstSignOfTheConnection() {
        timing.onLinkUp("A")
        now += 800
        timing.onLinkUp("A")
        now += 400
        timing.onHeadphones()
        now += 100
        timing.onCard()
        now += 5_000
        timing.onLevels()
        now += 3_000
        timing.onCard()
        timing.onLevels()
        assertEquals("耳機就緒 +1.2 秒・彈窗 +1.3 秒・電量 +6.3 秒", timing.describe())
    }

    @Test
    fun saysWhenTheLinkWasNeverReported() {
        timing.onHeadphones()
        timing.onCard()
        assertEquals("沒收到藍牙連線通知・彈窗 +0.0 秒・電量 無", timing.describe())
    }

    @Test
    fun aNewConnectionStartsOver() {
        timing.onLinkUp("A")
        timing.onHeadphones()
        timing.onCard()
        timing.onLevels()
        now += 60_000
        timing.onLinkUp("A")
        now += 2_000
        timing.onHeadphones()
        assertEquals("耳機就緒 +2.0 秒・彈窗 無・電量 無", timing.describe())
    }

    @Test
    fun theCardMayComeBeforeTheSound() {
        timing.onLinkUp("A")
        now += 200
        timing.onCard()
        now += 1_300
        timing.onHeadphones()
        now += 2_000
        timing.onLevels()
        assertEquals("耳機就緒 +1.5 秒・彈窗 +0.2 秒・電量 +3.5 秒", timing.describe())
    }

    @Test
    fun anotherDeviceJustBeforeDoesNotCount() {
        timing.onLinkUp("watch")
        now += 10_000
        timing.onLinkUp("A")
        now += 1_000
        timing.onHeadphones()
        assertEquals("耳機就緒 +1.0 秒・彈窗 無・電量 無", timing.describe())
    }

    @Test
    fun levelsHeardBeforeAnythingConnectedDoNotCount() {
        timing.onLevels()
        assertEquals("", timing.describe())
    }

    @Test
    fun anUnreadPairShowsNoLevels() {
        val status = PodModel.unreadStatus(0x3020)
        assertEquals(PodModel.AIRPODS_5_WIRELESS, status.model)
        assertNull(status.left)
        assertNull(status.case)
        assertEquals(LidState.UNKNOWN, status.lid)
        assertTrue(PodModel.unreadStatus(-1).model.dual)
    }
}
