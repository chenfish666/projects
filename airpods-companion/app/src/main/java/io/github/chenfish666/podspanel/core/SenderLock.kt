package io.github.chenfish666.podspanel.core

import kotlin.math.abs

/**
 * Stays with one pair among several of the same model.
 *
 * A broadcast carries the Bluetooth address it was sent from. It says nothing about the owner and
 * is replaced every quarter of an hour or so, but between two changes it is one pair's alone:
 *
 *  - While the followed sender is being heard, every other sender is someone else.
 *  - When it goes quiet, a new address is taken for the same pair only if its levels continue
 *    where the old ones left off and it was not heard next to the followed one with other levels.
 *  - Which sender to follow in the first place is decided by distance. At first, and until the user
 *    confirms the choice by locking it, a sender that is clearly closer takes over.
 */
class SenderLock(
    private val nearRssi: Int = -60,
    private val settleMs: Long = 15_000,
    private val takeoverMargin: Int = 12,
    private val quietMs: Long = 20_000,
) {

    private class Followed(var sender: String, var status: PodsStatus, var rssi: Double, var seenAtMs: Long)

    private var followed: Followed? = null
    private var startedAtMs = 0L

    /** How often a sender contradicted the followed one while both were heard. */
    private val contradictions = HashMap<String, Int>()
    private val rejected = HashSet<String>()

    /** Senders too faint to be taken at once, while none is followed. */
    private val faint = HashMap<String, Int>()
    private var faintSinceMs = 0L

    /**
     * @param status a broadcast of the own pair's model
     * @param locked the user confirmed that the pair followed is theirs
     * @return true when the broadcast comes from the followed pair
     */
    fun accept(sender: String?, status: PodsStatus, rssi: Int, nowMs: Long, locked: Boolean): Boolean {
        if (sender == null) return followed == null
        if (sender in rejected) return false
        val own = followed ?: return start(sender, status, rssi, nowMs)

        if (sender == own.sender) {
            own.status = status
            own.rssi = own.rssi * 0.7 + rssi * 0.3
            own.seenAtMs = nowMs
            return true
        }

        val quietFor = nowMs - own.seenAtMs
        if (quietFor <= quietMs) {
            // Both earbuds of a pair can be sending; those agree, apart from the odd moment in
            // which only one of them has noticed that a level changed.
            if (sameLevels(own.status, status)) contradictions.remove(sender) else contradictions.merge(sender, 1, Int::plus)
            // Whoever is heard first need not be the closest, so even a lock takes hold after a while.
            val settled = locked && nowMs - startedAtMs > settleMs
            if (settled || rssi < own.rssi + takeoverMargin) return false
            follow(sender, status, rssi, nowMs)
            return true
        }

        if (locked) {
            if ((contradictions[sender] ?: 0) >= STRANGER_AFTER || !continues(own.status, status, quietFor)) return false
        } else if (rssi < own.rssi - takeoverMargin && !continues(own.status, status, quietFor)) {
            return false
        }
        follow(sender, status, rssi, nowMs)
        return true
    }

    /** The user says the pair followed is not theirs: looks for another one. */
    fun reject() {
        followed?.let { rejected += it.sender }
        followed = null
        faint.clear()
        contradictions.clear()
    }

    /** Follows [sender], known to be the own pair by other means. */
    fun follow(sender: String, status: PodsStatus, rssi: Int, nowMs: Long) {
        followed = Followed(sender, status, rssi.toDouble(), nowMs)
        contradictions.remove(sender)
        rejected.remove(sender)
        faint.clear()
    }

    private fun start(sender: String, status: PodsStatus, rssi: Int, nowMs: Long): Boolean {
        if (rssi < nearRssi) {
            // Not close, as when the phone is in a bag: compare for a while, then take the closest.
            if (faint.isEmpty()) faintSinceMs = nowMs
            faint.merge(sender, rssi, ::maxOf)
            if (nowMs - faintSinceMs < settleMs || faint.values.max() > faint.getValue(sender)) return false
        }
        startedAtMs = nowMs
        follow(sender, status, rssi, nowMs)
        return true
    }

    private fun sameLevels(a: PodsStatus, b: PodsStatus): Boolean =
        listOf(a.left to b.left, a.right to b.right, a.case to b.case).all { (x, y) -> x == null || y == null || x == y }

    /** Whether the levels can have gone from [before] to [after] in [elapsedMs]. */
    private fun continues(before: PodsStatus, after: PodsStatus, elapsedMs: Long): Boolean {
        if (before.colorCode != after.colorCode) return false
        val minutes = (elapsedMs / 60_000).toInt()
        fun fits(x: Int?, y: Int?): Boolean {
            if (x == null || y == null) return true
            val limit = 10 + minutes * if (y > x) CHARGED_PER_MINUTE else USED_PER_MINUTE
            return abs(y - x) <= limit
        }
        return fits(before.left, after.left) && fits(before.right, after.right) && fits(before.case, after.case)
    }

    private companion object {
        const val STRANGER_AFTER = 3
        const val CHARGED_PER_MINUTE = 5
        const val USED_PER_MINUTE = 1
    }
}
