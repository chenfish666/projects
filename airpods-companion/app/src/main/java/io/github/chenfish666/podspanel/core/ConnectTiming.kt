package io.github.chenfish666.podspanel.core

/**
 * Keeps how long each step took the last time headphones connected, for the copied report: a
 * popup that comes late can be late for several reasons, which look the same from outside.
 */
class ConnectTiming(private val clock: () -> Long) {

    private var device: String? = null
    private var linkUp: Long? = null
    private var headphones: Long? = null
    private var card: Long? = null
    private var levels: Long? = null

    private val underway get() = linkUp != null || headphones != null

    /** The Bluetooth link came up; the headphones cannot play yet. */
    fun onLinkUp(address: String?) {
        // Reported more than once per connection, by the link itself and then by its audio part.
        val now = clock()
        if (address == device && headphones == null && linkUp?.let { now - it < SAME_CONNECTION_MS } == true) return
        device = address
        linkUp = now
        headphones = null
        card = null
        levels = null
    }

    /** The system offers the headphones as a place to play sound. */
    fun onHeadphones() {
        val now = clock()
        if (headphones != null || linkUp?.let { now - it < SAME_CONNECTION_MS } != true) {
            linkUp = null
            card = null
            levels = null
        }
        headphones = now
    }

    fun onCard() {
        if (underway && card == null) card = clock()
    }

    fun onLevels() {
        if (underway && levels == null) levels = clock()
    }

    /** E.g. "耳機就緒 +1.2 秒・彈窗 +1.3 秒・電量 +6.0 秒", counted from the first sign of the connection. */
    fun describe(): String {
        val start = linkUp ?: headphones ?: return ""
        fun step(label: String, at: Long?) =
            label + if (at == null) " 無" else " +%d.%d 秒".format((at - start) / 1000, (at - start) % 1000 / 100)
        return listOf(
            if (linkUp == null) "沒收到藍牙連線通知" else step("耳機就緒", headphones),
            step("彈窗", card),
            step("電量", levels),
        ).joinToString("・")
    }

    private companion object {
        const val SAME_CONNECTION_MS = 30_000L
    }
}
