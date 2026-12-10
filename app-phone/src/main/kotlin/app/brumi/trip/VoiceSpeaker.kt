package app.brumi.trip

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.brumi.core.navigation.Alert
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Speaks navigation prompts in Dutch with the platform text-to-speech. While speaking it asks for
 * transient audio focus with ducking, so music gets quieter instead of stopping.
 */
@Singleton
class VoiceSpeaker
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val audio = context.getSystemService(AudioManager::class.java)
        private val attributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        private val toneAttributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        private val focus =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .build()
        private var tts: TextToSpeech? = null
        private var ready = false
        private var pending: String? = null
        private var counter = 0

        fun speak(text: String) = say(text, TextToSpeech.QUEUE_FLUSH)

        private fun say(
            text: String,
            queue: Int,
        ) {
            val engine = tts ?: create()
            if (!ready) {
                pending = text
                return
            }
            audio.requestAudioFocus(focus)
            engine.speak(text, queue, Bundle(), "brumi-${counter++}")
        }

        private val main = Handler(Looper.getMainLooper())

        /**
         * A warning on the way: its own sound, then [alert]'s spoken line after the sound. The line is queued
         * behind an instruction that is being spoken, so neither cuts the other off.
         */
        fun alert(alert: Alert) {
            val samples = AlertTones.samples(alert.sound)
            val ms = AlertTones.millis(alert.sound)
            try {
                val track =
                    AudioTrack
                        .Builder()
                        .setAudioAttributes(toneAttributes)
                        .setAudioFormat(
                            AudioFormat
                                .Builder()
                                .setSampleRate(AlertTones.SAMPLE_RATE)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        ).setBufferSizeInBytes(samples.size * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                track.write(samples, 0, samples.size)
                audio.requestAudioFocus(focus)
                track.play()
                main.postDelayed({
                    track.release()
                    if (alert.speech == null && tts?.isSpeaking != true) audio.abandonAudioFocusRequest(focus)
                }, ms + 150)
            } catch (_: RuntimeException) {
                // No audio output available: the spoken line still follows.
            }
            alert.speech?.let { line -> main.postDelayed({ say(line, TextToSpeech.QUEUE_ADD) }, ms + 100) }
        }

        /** Short double tone, e.g. when driving over the speed limit. */
        fun beep() {
            try {
                ToneGenerator(AudioManager.STREAM_NOTIFICATION, BEEP_VOLUME).apply {
                    startTone(ToneGenerator.TONE_PROP_BEEP2, BEEP_MILLIS)
                    // Release after the tone has played.
                    main.postDelayed({ release() }, BEEP_MILLIS + 200L)
                }
            } catch (_: RuntimeException) {
                // No tone generator available (some emulators): stay silent.
            }
        }

        fun stop() {
            tts?.stop()
            audio.abandonAudioFocusRequest(focus)
        }

        private fun create(): TextToSpeech =
            TextToSpeech(context) { status ->
                val engine = tts ?: return@TextToSpeech
                if (status != TextToSpeech.SUCCESS) return@TextToSpeech
                engine.setLanguage(DUTCH)
                engine.setAudioAttributes(attributes)
                engine.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            if (!engine.isSpeaking) audio.abandonAudioFocusRequest(focus)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            audio.abandonAudioFocusRequest(focus)
                        }
                    },
                )
                ready = true
                pending?.let {
                    pending = null
                    speak(it)
                }
            }.also { tts = it }

        private companion object {
            val DUTCH: Locale = Locale.forLanguageTag("nl-NL")
            const val BEEP_VOLUME = 80
            const val BEEP_MILLIS = 300
        }
    }
