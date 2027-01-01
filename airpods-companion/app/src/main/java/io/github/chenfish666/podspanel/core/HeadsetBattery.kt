package io.github.chenfish666.podspanel.core

/**
 * Battery levels of ordinary Bluetooth headphones, such as the Audio-Technica ATH-SR30BT.
 *
 * Headphones that are not AirPods have no private channel and send no status broadcasts. What
 * most of them do is report their level over the hands-free (HFP) link, with one of two vendor
 * commands that the phone's Bluetooth system passes on to apps:
 *
 * - `+IPHONEACCEV`, Apple's accessory command, used by most headphones: a count of key/value
 *   pairs, then the pairs. Key 1 is the battery, in ten steps from 0 to 9.
 * - `+XEVENT`, Plantronics' command: `BATTERY`, the level, the number of levels, and two more
 *   values.
 *
 * The conversions follow what Android's own Bluetooth system does with the same reports, so the
 * app shows the same percentage as the system's Bluetooth settings.
 */
object HeadsetBattery {

    const val CMD_APPLE = "+IPHONEACCEV"
    const val CMD_XEVENT = "+XEVENT"

    private const val APPLE_KEY_BATTERY = 1

    /** Percentage from the arguments of a vendor command, or null when they carry no level. */
    fun fromVendorEvent(command: String?, args: List<Any?>): Int? = when (command?.uppercase()) {
        CMD_APPLE -> fromAppleAccessoryEvent(args)
        CMD_XEVENT -> fromXEvent(args)
        else -> null
    }

    fun fromAppleAccessoryEvent(args: List<Any?>): Int? {
        val count = number(args.firstOrNull()) ?: return null
        if (count < 1 || args.size != count * 2 + 1) return null
        for (i in 0 until count) {
            if (number(args[i * 2 + 1]) != APPLE_KEY_BATTERY) continue
            val value = number(args[i * 2 + 2]) ?: return null
            return if (value in 0..9) (value + 1) * 10 else null
        }
        return null
    }

    fun fromXEvent(args: List<Any?>): Int? {
        if (args.size != 5) return null
        if ((args[0] as? String)?.trim()?.equals("BATTERY", ignoreCase = true) != true) return null
        val level = number(args[1]) ?: return null
        val levels = number(args[2]) ?: return null
        if (level < 0 || levels <= 1 || level > levels) return null
        return (level * 100 / (levels - 1)).coerceAtMost(100)
    }

    /**
     * A level as the system reports it: 0 to 100, or a negative value for "unknown" (-1) and
     * "Bluetooth is off" (-100).
     */
    fun fromSystem(level: Int): Int? = level.takeIf { it in 0..100 }

    /** The Bluetooth system hands numbers over as Integer, anything else as String. */
    private fun number(value: Any?): Int? = when (value) {
        is Int -> value
        is Number -> value.toInt()
        is String -> value.trim().toIntOrNull()
        else -> null
    }
}

/**
 * Decides when to say that the headphones are running low: once at 20% and once more at 10%,
 * and again only after they were charged. Headphones such as the ATH-SR30BT last about 70
 * hours, so running flat comes as a surprise; they cannot be worn while charging, so the
 * reminder comes while they are still in use.
 *
 * @param warnedAt the lowest threshold already warned about in this discharge, or null
 */
class LowBatteryAlert(warnedAt: Int? = null) {

    var warnedAt: Int? = warnedAt
        private set

    /** @return the threshold to warn about now, or null when no warning is due */
    fun onLevel(level: Int): Int? {
        if (level >= RECHARGED) {
            warnedAt = null
            return null
        }
        val due = THRESHOLDS.filter { level <= it }.minOrNull() ?: return null
        val last = warnedAt
        if (last != null && due >= last) return null
        warnedAt = due
        return due
    }

    companion object {
        val THRESHOLDS = listOf(20, 10)

        /** Above this the headphones count as charged since the last warning. */
        const val RECHARGED = 30
    }
}
