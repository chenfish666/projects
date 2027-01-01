package io.github.chenfish666.podspanel.core

import kotlin.math.log10
import kotlin.math.pow

/** The equalizer's band layout and presets. Kept free of Android types so it can be unit tested. */
object EqMath {

    /** Centre frequency of each band, in Hz. */
    val CENTERS = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    const val BAND_COUNT = 10
    const val MAX_GAIN_DB = 12f

    /**
     * How long a stretch of sound the platform effect works on at a time. It divides the
     * spectrum into steps of one over this, 47 Hz at 20 ms (rounded up to 1024 samples). With
     * the platform's default of 10 ms the steps are 94 Hz and the lowest sliders blur into each
     * other; longer would delay the sound noticeably behind video.
     */
    const val FRAME_MS = 20f
    private const val STEP_HZ = 48_000f / 1024

    /**
     * The bands handed to the platform's DynamicsProcessing effect, three per octave, so that
     * the curve runs smoothly from slider to slider instead of in ten steps.
     */
    val FINE_CENTERS: FloatArray = FloatArray(28) { CENTERS.first() * 2f.pow(it / 3f) } + CENTERS.last().toFloat()

    /**
     * Upper edge of each fine band. The effect rounds an edge up to the next step, which moves
     * it up by half a step on average; starting half a step lower evens that out. The last
     * band has to reach the end of the spectrum, or what lies above it would skip the preamp.
     */
    val FINE_CUTOFFS: FloatArray = FloatArray(FINE_CENTERS.size) { i ->
        if (i == FINE_CENTERS.lastIndex) 24_000f
        else CENTERS.first() * 2f.pow(i / 3f + 1 / 6f) - STEP_HZ / 2
    }

    /** How much each slider's band adds to the loudness of typical music, as power. */
    private val LOUDNESS_WEIGHTS = floatArrayOf(0.02f, 0.56f, 0.89f, 0.71f, 0.5f, 0.33f, 0.32f, 0.22f, 0.1f, 0.025f)

    /** Kept free at all times, because loud music already fills the whole range. */
    private const val RESERVE_DB = 1.5f

    /** A boost standing out further than this from the overall change needs more room. */
    private const val STEEP_DB = 4f

    data class Preset(val id: String, val label: String, val gains: FloatArray)

    val PRESETS: List<Preset> = listOf(
        Preset("flat", "原音", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
        // Levels out what SoundGuys measured on the AirPods 5 against its preference curve:
        // +6.6 dB at 4 kHz, falling off below 50 Hz and above 10 kHz.
        Preset("airpods5", "AirPods 5 修正", floatArrayOf(3f, 0.5f, 0f, 0f, 0f, 0f, -2f, -5.5f, -0.5f, 3f)),
        // The others stay away from 4 kHz, where many earbuds are strong already.
        Preset("bass", "重低音", floatArrayOf(5f, 5f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f)),
        Preset("vocal", "人聲", floatArrayOf(-3f, -2.5f, -1.5f, 0f, 1.5f, 2.5f, 1.5f, 0.5f, 0f, 0f)),
        Preset("treble", "高音", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0.5f, 1.5f, 4f, 5f)),
        Preset("vshape", "流行", floatArrayOf(4f, 3.5f, 2f, 0f, -1f, -1f, 0f, 1f, 2.5f, 3.5f)),
        Preset("podcast", "Podcast", floatArrayOf(-6f, -5f, -2.5f, 0f, 1.5f, 2.5f, 2f, 0.5f, -0.5f, -2f)),
    )

    fun presetById(id: String?): Preset? = PRESETS.firstOrNull { it.id == id }

    fun clampGain(db: Float): Float = db.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)

    /** How much louder typical music sounds with this curve, in dB. */
    fun loudnessDb(gains: FloatArray): Float {
        var power = 0f
        for (i in 0 until BAND_COUNT) power += LOUDNESS_WEIGHTS[i] * 10f.pow(gains[i] / 10)
        return 10 * log10(power / LOUDNESS_WEIGHTS.sum())
    }

    /**
     * Gain to apply ahead of the equalizer, so that every curve sounds as loud as the flat one:
     * of two settings the louder one seems the better, whatever its sound.
     *
     * Lowering by the largest boost instead would rule out clipping altogether, but made every
     * preset 2 to 5 dB quieter than no equalizer. Music rarely peaks in all bands at once, so
     * the reserve, and some more for steep curves, keeps clipping below what can be heard.
     */
    fun preampDb(gains: FloatArray): Float {
        val loudness = loudnessDb(gains)
        val steep = (gains.max() - loudness - STEEP_DB).coerceAtLeast(0f)
        return -(loudness + RESERVE_DB + 0.6f * steep).coerceAtLeast(0f)
    }

    fun encode(gains: FloatArray): String = gains.joinToString(",")

    fun decode(text: String?): FloatArray {
        val parts = text?.split(',')?.mapNotNull { it.trim().toFloatOrNull() } ?: emptyList()
        return FloatArray(BAND_COUNT) { i -> clampGain(parts.getOrElse(i) { 0f }) }
    }

    fun formatFrequency(hz: Int): String = if (hz >= 1000) "${hz / 1000}k" else hz.toString()
}

/**
 * Gain of a ten-band curve at an arbitrary frequency, interpolated between band centres on a
 * logarithmic frequency axis. Used to fit the curve onto an effect with fewer, fixed bands.
 */
fun EqMath.gainAt(hz: Float, gains: FloatArray): Float {
    if (hz <= CENTERS.first()) return gains.first()
    if (hz >= CENTERS.last()) return gains.last()
    val upper = CENTERS.indexOfFirst { it >= hz }
    val lower = upper - 1
    val span = kotlin.math.ln(CENTERS[upper].toFloat() / CENTERS[lower])
    val t = kotlin.math.ln(hz / CENTERS[lower]) / span
    return gains[lower] + (gains[upper] - gains[lower]) * t
}
