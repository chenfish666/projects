package io.github.chenfish666.podspanel.core

/**
 * Keeps other people's AirPods out.
 *
 * Status broadcasts do not openly say whose AirPods they come from, and on a train or in an
 * office a dozen pairs can be in range, several of them close. In order of certainty:
 *
 *  1. The sender is identified, by the pair's own key or by the system ([Identity]). Final.
 *  2. The model of the user's pair is known, chosen by the user or learnt here. Every other
 *     model is dropped. The model never changes by itself: a stranger sitting close while the
 *     own pair happens to be quiet, which on HyperOS it regularly is for more than ten seconds,
 *     looks exactly like a change of AirPods.
 *  3. The model is not known yet. It is learnt while AirPods are connected, from the pair that is
 *     by a clear margin the closest over a while. Until then nothing is accepted: no levels are
 *     better than a stranger's.
 *
 * Without identification, a stranger's pair of the same model can still get through while the
 * own one is connected.
 *
 * @param model model code known from before, or [UNKNOWN_MODEL]
 */
class OwnPairFilter(
    model: Int = UNKNOWN_MODEL,
    private val nearRssi: Int = -60,
    private val learnRssi: Int = -60,
    private val learnMargin: Int = 10,
    private val learnFrames: Int = 3,
    private val learnMs: Long = 15_000,
) {

    /** What is known about the sender of a broadcast, apart from what the broadcast says. */
    enum class Identity { OWN, STRANGER, UNKNOWN }

    var model: Int = model
        private set

    val learning: Boolean get() = model == UNKNOWN_MODEL

    private class Candidate(var frames: Int, var best: Int)

    private val candidates = HashMap<Int, Candidate>()
    private var learningSinceMs = 0L
    private var identifiedAtMs: Long? = null

    /**
     * @param connected whether AirPods are connected to this phone right now
     * @return true when the broadcast is to be taken as the user's own pair's
     */
    fun accept(modelCode: Int, rssi: Int, connected: Boolean, identity: Identity, nowMs: Long): Boolean {
        when (identity) {
            Identity.STRANGER -> return false
            Identity.OWN -> {
                model = modelCode
                identifiedAtMs = nowMs
                return true
            }
            // Once the own pair is being identified, an unidentified sender is someone else.
            Identity.UNKNOWN -> if (identifiedAtMs?.let { nowMs - it < IDENTIFIED_HOLD_MS } == true) return false
        }
        if (learning) {
            if (connected) learn(modelCode, rssi, nowMs) else candidates.clear()
        }
        // Unconnected, the own pair is only of interest right at the phone: its case being opened.
        return modelCode == model && (connected || rssi >= nearRssi)
    }

    private fun learn(modelCode: Int, rssi: Int, nowMs: Long) {
        if (candidates.isEmpty()) learningSinceMs = nowMs
        val seen = candidates.getOrPut(modelCode) { Candidate(0, rssi) }
        seen.frames++
        seen.best = maxOf(seen.best, rssi)

        // Broadcasts come in batches, so whoever is heard first need not be the closest.
        if (nowMs - learningSinceMs < learnMs) return
        val closest = candidates.maxBy { it.value.best }
        val runnerUp = candidates.filterKeys { it != closest.key }.values.maxOfOrNull { it.best }
        if (closest.value.best >= learnRssi && closest.value.frames >= learnFrames &&
            (runnerUp == null || closest.value.best - runnerUp >= learnMargin)
        ) {
            model = closest.key
            candidates.clear()
        }
    }

    companion object {
        const val UNKNOWN_MODEL = -1
        private const val IDENTIFIED_HOLD_MS = 60_000L
    }
}
