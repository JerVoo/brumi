package app.brumi.trip

import app.brumi.core.navigation.AlertSound
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * The warning sounds, made in code: short chimes of a few notes, one pattern per kind of warning, so they are
 * told apart without looking. Cameras and sections rise and are bright, danger falls, roadwork and jams are
 * low and soft, the section warning alternates like an alarm.
 */
object AlertTones {
    const val SAMPLE_RATE = 44_100

    /** A note: frequency in Hz (0 is a rest) and length in milliseconds. */
    private data class Note(val hz: Double, val ms: Int)

    private fun n(
        hz: Double,
        ms: Int,
    ) = Note(hz, ms)

    private fun rest(ms: Int) = Note(0.0, ms)

    private val patterns: Map<AlertSound, List<Note>> =
        mapOf(
            AlertSound.CAMERA to listOf(n(G6, 90), rest(40), n(G6, 90), rest(40), n(C7, 180)),
            AlertSound.SECTION to listOf(n(C6, 110), rest(20), n(E6, 110), rest(20), n(G6, 200)),
            AlertSound.SECTION_OVER to List(4) { listOf(n(A5, 90), n(E5, 90)) }.flatten(),
            AlertSound.POLICE to listOf(n(B5, 140), n(G5, 140), n(B5, 140), n(G5, 140)),
            AlertSound.ACCIDENT to listOf(n(E6, 110), rest(40), n(E6, 110), rest(40), n(B5, 240)),
            AlertSound.HAZARD to listOf(n(D6, 150), rest(30), n(A5, 220)),
            AlertSound.ROADWORK to listOf(n(E5, 110), rest(60), n(E5, 110)),
            AlertSound.JAM to listOf(n(G5, 160), rest(20), n(E5, 240)),
            AlertSound.CLOSED to listOf(n(C5, 140), n(G4, 140), n(E4, 260)),
            AlertSound.NOTICE to listOf(n(A5, 140)),
            // Two quick high notes and one held: the matrix sign over the road.
            AlertSound.MATRIX to listOf(n(D6, 70), rest(25), n(D6, 70), rest(25), n(G6, 160)),
        )

    /** 16-bit mono samples of [sound]. */
    fun samples(sound: AlertSound): ShortArray {
        val notes = patterns.getValue(sound)
        val total = notes.sumOf { it.ms } * SAMPLE_RATE / 1000
        val out = ShortArray(total)
        var at = 0
        for (note in notes) {
            val count = note.ms * SAMPLE_RATE / 1000
            if (note.hz > 0) {
                val fade = min(count / 4, SAMPLE_RATE * FADE_MS / 1000)
                for (i in 0 until count) {
                    val t = i.toDouble() / SAMPLE_RATE
                    // A little second and third harmonic makes it a chime instead of a test tone.
                    val wave =
                        sin(2 * PI * note.hz * t) + 0.3 * sin(4 * PI * note.hz * t) + 0.12 * sin(6 * PI * note.hz * t)
                    val envelope =
                        when {
                            i < fade -> i.toDouble() / fade
                            i > count - fade * 3 -> (count - i).toDouble() / (fade * 3)
                            else -> 1.0
                        }.coerceIn(0.0, 1.0)
                    out[at + i] = (wave / 1.42 * envelope * LOUDNESS * Short.MAX_VALUE).toInt().toShort()
                }
            }
            at += count
        }
        return out
    }

    /** Length of [sound] in milliseconds. */
    fun millis(sound: AlertSound): Long = patterns.getValue(sound).sumOf { it.ms }.toLong()

    private const val FADE_MS = 8
    private const val LOUDNESS = 0.8

    private const val E4 = 329.63
    private const val G4 = 392.0
    private const val C5 = 523.25
    private const val E5 = 659.25
    private const val G5 = 783.99
    private const val A5 = 880.0
    private const val B5 = 987.77
    private const val C6 = 1046.5
    private const val D6 = 1174.66
    private const val E6 = 1318.51
    private const val G6 = 1567.98
    private const val C7 = 2093.0
}
