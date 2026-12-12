package app.brumi.trip

import app.brumi.core.navigation.AlertSound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The warning sounds, made in code: short, friendly chimes of a few notes, one pattern per kind of warning, so
 * they are told apart without looking. Every note is round: it swells in softly (no click, no hard strike), has a
 * warm body of two slightly detuned tones with a quiet octave, and rings out slowly into the next one, like a
 * soft vibraphone. Cameras and sections rise, danger falls, roadwork and jams are low and soft, the section
 * warning repeats quickly.
 */
object AlertTones {
    const val SAMPLE_RATE = 44_100

    /** A note: frequency in Hz and the time until the next note in milliseconds. */
    private data class Note(val hz: Double, val ms: Int)

    private fun n(
        hz: Double,
        ms: Int,
    ) = Note(hz, ms)

    private val patterns: Map<AlertSound, List<Note>> =
        mapOf(
            AlertSound.CAMERA to listOf(n(G5, 140), n(G5, 140), n(C6, 220)),
            AlertSound.SECTION to listOf(n(C5, 140), n(E5, 140), n(G5, 240)),
            // The section's own rising notes, falling back: done.
            AlertSound.SECTION_END to listOf(n(G5, 140), n(E5, 140), n(C5, 260)),
            AlertSound.SECTION_OVER to List(3) { listOf(n(A5, 100), n(E5, 100)) }.flatten(),
            AlertSound.POLICE to listOf(n(B5, 160), n(G5, 160), n(B5, 160), n(G5, 160)),
            AlertSound.ACCIDENT to listOf(n(E6, 150), n(E6, 150), n(B5, 240)),
            // A falling minor third, twice: "pay attention", calm but not cheerful.
            AlertSound.HAZARD to listOf(n(A5, 160), n(F5, 200), n(A5, 160), n(F5, 280)),
            AlertSound.ROADWORK to listOf(n(E5, 180), n(E5, 180)),
            AlertSound.JAM to listOf(n(G5, 190), n(E5, 260)),
            AlertSound.CLOSED to listOf(n(C5, 160), n(G4, 160), n(E4, 260)),
            AlertSound.NOTICE to listOf(n(A5, 180)),
            // Two quick notes and one that rings: the matrix sign over the road.
            AlertSound.MATRIX to listOf(n(D6, 110), n(D6, 110), n(G6, 200)),
            // A soft rising pair: a nudge, not an alarm.
            AlertSound.OVERSPEED to listOf(n(E5, 130), n(A5, 220)),
        )

    /** 16-bit mono samples of [sound]: its notes, then the last one ringing out. */
    fun samples(sound: AlertSound): ShortArray {
        val notes = patterns.getValue(sound)
        val total = (millis(sound) * SAMPLE_RATE / 1000).toInt()
        val mix = DoubleArray(total)
        var start = 0
        for (note in notes) {
            sound(mix, start, note.hz)
            start += note.ms * SAMPLE_RATE / 1000
        }
        // Let the end die away smoothly, so a ringing note never stops short.
        val fade = min(total, SAMPLE_RATE * END_FADE_MS / 1000)
        for (i in 0 until fade) mix[total - 1 - i] *= smooth(i.toDouble() / fade)
        val peak = mix.maxOf { abs(it) }.takeIf { it > 0 } ?: 1.0
        return ShortArray(total) { i -> (mix[i] / peak * LOUDNESS * Short.MAX_VALUE).toInt().toShort() }
    }

    /**
     * Adds one round note from [start]: it swells in over [SWELL_MS] along an S-curve and then decays slowly. Two
     * tones a few hertz apart beat gently, which makes it warm instead of a pure test tone; the octave is quiet
     * and fades first. Lower notes ring a little longer.
     */
    private fun sound(
        mix: DoubleArray,
        start: Int,
        hz: Double,
    ) {
        val ring = RING_S * (C6 / hz).coerceIn(0.8, 1.5)
        val swell = SAMPLE_RATE * SWELL_MS / 1000
        for (i in 0 until mix.size - start) {
            val t = i.toDouble() / SAMPLE_RATE
            val onset = if (i < swell) smooth(i.toDouble() / swell) else 1.0
            val body = (sin(2 * PI * hz * t) + 0.6 * sin(2 * PI * (hz + DETUNE_HZ) * t)) / 1.6
            val octave = 0.12 * sin(4 * PI * hz * t) * exp(-t / (ring * 0.5))
            mix[start + i] += onset * exp(-t / ring) * (body + octave)
        }
    }

    /** An S-curve from 0 to 1: no corner at either end, so nothing clicks. */
    private fun smooth(x: Double): Double = 0.5 - 0.5 * kotlin.math.cos(PI * x.coerceIn(0.0, 1.0))

    /** Length of [sound] in milliseconds, the last note's ring included. */
    fun millis(sound: AlertSound): Long = patterns.getValue(sound).sumOf { it.ms }.toLong() + TAIL_MS

    /** How softly a note comes in; how long the last note rings after the pattern. */
    const val SWELL_MS = 22
    private const val TAIL_MS = 360
    private const val END_FADE_MS = 140
    private const val DETUNE_HZ = 2.5

    /** Time for a note to fall to about a third, around C6. */
    private const val RING_S = 0.24
    private const val LOUDNESS = 0.75

    private const val E4 = 329.63
    private const val G4 = 392.0
    private const val C5 = 523.25
    private const val E5 = 659.25
    private const val F5 = 698.46
    private const val G5 = 783.99
    private const val A5 = 880.0
    private const val B5 = 987.77
    private const val C6 = 1046.5
    private const val D6 = 1174.66
    private const val E6 = 1318.51
    private const val G6 = 1567.98
}
