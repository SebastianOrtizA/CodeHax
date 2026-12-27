package codehax.design

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.pow
import kotlin.math.sin

/** A moment the phone answers with a sound, a vibration or both. */
enum class Cue {
    KEY,
    PASS,
    FAIL,
    SOLVED,
    UNLOCK,
    RESTORED,

    /** Lets the player hear what they have just turned on: sound only. */
    SAMPLE,

    /** The same for vibration. */
    NUDGE,
}

/** Samples a second of the sounds made here. */
const val TONE_RATE = 22_050

private class Note(
    val pitch: Int,
    val start: Int,
    val length: Int,
)

/** How a theme sounds: the shape of its wave, how loud, and how long a note rings on. */
private class Voice(
    val wave: (Double) -> Double,
    val gain: Double,
    val ring: Int,
)

private val PASSED = listOf(Note(660, 0, 80), Note(880, 90, 130))

private val TUNES =
    mapOf(
        Cue.PASS to PASSED,
        Cue.SAMPLE to PASSED,
        Cue.FAIL to listOf(Note(220, 0, 120), Note(165, 130, 190)),
        Cue.SOLVED to listOf(Note(523, 0, 90), Note(659, 90, 90), Note(784, 180, 90), Note(1047, 270, 280)),
        Cue.UNLOCK to listOf(Note(392, 0, 45), Note(392, 90, 45), Note(784, 200, 220)),
        Cue.RESTORED to
            listOf(
                Note(392, 0, 150),
                Note(523, 150, 150),
                Note(659, 300, 150),
                Note(784, 450, 150),
                Note(1047, 600, 600),
            ),
    )

private fun sine(turns: Double) = sin(2 * PI * turns)

private fun voice(theme: ThemeId) =
    when (theme) {
        ThemeId.TERMINAL -> Voice({ if (sine(it) >= 0) 1.0 else -1.0 }, gain = 0.12, ring = 0)
        ThemeId.RELAY -> Voice(::sine, gain = 0.4, ring = 180)
        ThemeId.STUDIO -> Voice({ 2 / PI * asin(sine(it)) }, gain = 0.2, ring = 40)
    }

private const val ATTACK_MS = 8

/** What [cue] sounds like in [theme], as 16-bit mono at [TONE_RATE]; null for a silent one. */
fun tone(
    cue: Cue,
    theme: ThemeId,
): ShortArray? {
    val notes = TUNES[cue] ?: return null
    val voice = voice(theme)

    fun samples(ms: Int) = ms * TONE_RATE / 1000
    val mix = DoubleArray(samples(notes.maxOf { it.start + it.length + voice.ring }))
    notes.forEach { note ->
        val from = samples(note.start)
        val count = samples(note.length + voice.ring)
        val attack = samples(ATTACK_MS)
        for (i in 0 until minOf(count, mix.size - from)) {
            // Up in a moment, so that it does not click, and then dying away to a thousandth.
            val loudness =
                if (i < attack) i / attack.toDouble() else 0.001.pow((i - attack) / (count - attack).toDouble())
            mix[from + i] += voice.wave(i * note.pitch / TONE_RATE.toDouble()) * loudness * voice.gain
        }
    }
    val peak = maxOf(mix.maxOf(::abs), 1.0)
    return ShortArray(mix.size) { (mix[it] / peak * Short.MAX_VALUE).toInt().toShort() }
}
