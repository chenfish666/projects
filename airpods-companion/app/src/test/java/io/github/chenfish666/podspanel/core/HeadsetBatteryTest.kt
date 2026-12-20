package io.github.chenfish666.podspanel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HeadsetBatteryTest {

    @Test
    fun `apple accessory command maps the ten steps to percentages like the system does`() {
        // AT+IPHONEACCEV=1,1,8: one pair, battery at step 8.
        assertEquals(90, HeadsetBattery.fromVendorEvent("+IPHONEACCEV", listOf(1, 1, 8)))
        assertEquals(10, HeadsetBattery.fromAppleAccessoryEvent(listOf(1, 1, 0)))
        assertEquals(100, HeadsetBattery.fromAppleAccessoryEvent(listOf(1, 1, 9)))
    }

    @Test
    fun `apple accessory command finds the battery among other keys`() {
        // Key 2 is the docking state; the battery comes second here.
        assertEquals(50, HeadsetBattery.fromAppleAccessoryEvent(listOf(2, 2, 0, 1, 4)))
        assertEquals(50, HeadsetBattery.fromAppleAccessoryEvent(listOf("2", "2", "0", "1", "4")))
    }

    @Test
    fun `apple accessory command without a usable level gives nothing`() {
        assertNull(HeadsetBattery.fromAppleAccessoryEvent(emptyList()))
        assertNull(HeadsetBattery.fromAppleAccessoryEvent(listOf(1, 2, 0)))
        assertNull(HeadsetBattery.fromAppleAccessoryEvent(listOf(1, 1, 10)))
        assertNull(HeadsetBattery.fromAppleAccessoryEvent(listOf(2, 1, 5)))
        assertNull(HeadsetBattery.fromAppleAccessoryEvent(listOf(0)))
    }

    @Test
    fun `xevent scales the level by the number of levels`() {
        assertEquals(50, HeadsetBattery.fromVendorEvent("+XEVENT", listOf("BATTERY", 2, 5, 0, 0)))
        assertEquals(100, HeadsetBattery.fromXEvent(listOf("BATTERY", 4, 5, 0, 0)))
        assertEquals(100, HeadsetBattery.fromXEvent(listOf("BATTERY", 5, 5, 0, 0)))
        assertNull(HeadsetBattery.fromXEvent(listOf("BATTERY", 6, 5, 0, 0)))
        assertNull(HeadsetBattery.fromXEvent(listOf("USER-AGENT", 1, 5, 0, 0)))
        assertNull(HeadsetBattery.fromXEvent(listOf("BATTERY", 1, 5)))
    }

    @Test
    fun `other commands and system placeholders give nothing`() {
        assertNull(HeadsetBattery.fromVendorEvent("+ANDROID", listOf(1, 1, 8)))
        assertNull(HeadsetBattery.fromVendorEvent(null, listOf(1, 1, 8)))
        assertNull(HeadsetBattery.fromSystem(-1))
        assertNull(HeadsetBattery.fromSystem(-100))
        assertEquals(0, HeadsetBattery.fromSystem(0))
        assertEquals(90, HeadsetBattery.fromSystem(90))
    }

    @Test
    fun `headset status is a single level that no broadcast can produce`() {
        val status = PodModel.headsetStatus(70)
        assertEquals(PodModel.HEADSET, status.model)
        assertFalse(status.model.dual)
        assertEquals(70, status.single)
        assertEquals(70, status.lowestPod)
        assertFalse(status.anyInEar)
        assertEquals(PodModel.UNKNOWN, PodModel.fromCode(0xFFFF))
        assertEquals(PodModel.UNKNOWN, PodModel.fromCode(0x0000))
    }
}

class LowBatteryAlertTest {

    @Test
    fun `warns once at each threshold while discharging`() {
        val alert = LowBatteryAlert()
        assertNull(alert.onLevel(60))
        assertNull(alert.onLevel(30))
        assertEquals(20, alert.onLevel(20))
        assertNull(alert.onLevel(20))
        assertNull(alert.onLevel(15))
        assertEquals(10, alert.onLevel(10))
        assertNull(alert.onLevel(0))
    }

    @Test
    fun `a first reading below both thresholds warns about the lower one only`() {
        val alert = LowBatteryAlert()
        assertEquals(10, alert.onLevel(10))
        assertNull(alert.onLevel(20))
    }

    @Test
    fun `charging starts over, a level bouncing back a step does not`() {
        val alert = LowBatteryAlert()
        assertEquals(20, alert.onLevel(20))
        assertNull(alert.onLevel(25))
        assertNull(alert.onLevel(20))
        assertNull(alert.onLevel(LowBatteryAlert.RECHARGED))
        assertEquals(20, alert.onLevel(20))
    }

    @Test
    fun `remembers a warning given before the service restarted`() {
        assertNull(LowBatteryAlert(warnedAt = 20).onLevel(20))
        assertEquals(10, LowBatteryAlert(warnedAt = 20).onLevel(10))
    }
}
