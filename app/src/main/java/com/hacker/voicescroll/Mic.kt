package com.hacker.voicescroll

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import java.util.ArrayDeque
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Perekam kata dengan peredam bising perangkat (jika tersedia) dan gerbang suara adaptif.
 * Format callback tetap ShortArray 16 kHz mono PCM-16 agar kompatibel dengan Words.kt.
 */
class Mic(
    private val limit: Int = 30,
    private val onWord: ((ShortArray) -> Unit)? = null,
    private val onLevel: (Int) -> Unit
) {
    @Volatile private var running = false

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true

        val sampleRate = 16_000
        val frameSamples = 320 // 20 ms pada 16 kHz
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return false

        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            max(minBuffer, frameSamples * 10)
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }

        var noiseSuppressor: NoiseSuppressor? = null
        try {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(rec.audioSessionId)
                noiseSuppressor?.enabled = true
            }
        } catch (_: Exception) {
            // Beberapa perangkat melaporkan dukungan tetapi gagal membuat efek.
            noiseSuppressor?.release()
            noiseSuppressor = null
        }

        try {
            rec.startRecording()
        } catch (_: Exception) {
            noiseSuppressor?.release()
            rec.release()
            return false
        }

        running = true
        val main = Handler(Looper.getMainLooper())
        val suppressor = noiseSuppressor

        thread(name = "voice-word-recorder") {
            val frame = ShortArray(frameSamples)
            val preRoll = ArrayDeque<ShortArray>()
            val wordFrames = ArrayList<ShortArray>()
            var noiseRms = 120.0
            var speaking = false
            var quietFrames = 0
            var voicedFrames = 0

            // `limit` (0-100) tetap dapat diatur dari preferensi aplikasi,
            // tetapi kini hanya menjadi batas minimum RMS, bukan ambang peak yang kaku.
            val minimumRms = max(140.0, limit.coerceIn(0, 100) * 8.0)

            fun resetWord() {
                speaking = false
                quietFrames = 0
                voicedFrames = 0
                wordFrames.clear()
            }

            try {
                while (running) {
                    val n = rec.read(frame, 0, frame.size)
                    if (n <= 0) {
                        if (!running) break
                        continue
                    }

                    var sumSquares = 0.0
                    var peak = 0
                    for (i in 0 until n) {
                        val value = frame[i].toInt()
                        val magnitude = kotlin.math.abs(value)
                        if (magnitude > peak) peak = magnitude
                        sumSquares += value.toDouble() * value
                    }
                    val rms = sqrt(sumSquares / n)
                    val level = (rms * 100.0 / 32768.0).toInt().coerceIn(0, 100)
                    main.post { if (running) onLevel(level) }

                    val threshold = max(minimumRms, noiseRms * 2.2)
                    val startsSpeech = rms >= threshold && peak >= max(300, (threshold * 1.25).toInt())
                    val continuesSpeech = speaking && rms >= threshold * 0.62
                    val samples = frame.copyOf(n)

                    if (!speaking) {
                        // Pelajari tingkat kebisingan hanya ketika belum ada suara yang terdeteksi.
                        if (!startsSpeech) {
                            noiseRms = noiseRms * 0.96 + rms * 0.04
                            preRoll.addLast(samples)
                            while (preRoll.size > 5) preRoll.removeFirst()
                        } else {
                            speaking = true
                            wordFrames.clear()
                            wordFrames.addAll(preRoll)
                            wordFrames.add(samples)
                            preRoll.clear()
                            voicedFrames = 1
                            quietFrames = 0
                        }
                    } else {
                        wordFrames.add(samples)
                        if (continuesSpeech) {
                            voicedFrames++
                            quietFrames = 0
                        } else {
                            quietFrames++
                        }

                        // Tutup segmen setelah sekitar 200 ms hening, tanpa menyertakan ekor hening.
                        if (quietFrames >= 10) {
                            val keep = (wordFrames.size - quietFrames).coerceAtLeast(0)
                            if (voicedFrames in 3..75 && keep > 0) {
                                val used = wordFrames.take(keep)
                                val total = used.sumOf { it.size }
                                val audio = ShortArray(total)
                                var offset = 0
                                for (part in used) {
                                    part.copyInto(audio, offset)
                                    offset += part.size
                                }
                                main.post { if (running) onWord?.invoke(audio) }
                            }
                            resetWord()
                        } else if (wordFrames.size > 90) {
                            // Abaikan segmen terlalu panjang (mis. dengung terus-menerus).
                            resetWord()
                        }
                    }
                }
            } finally {
                running = false
                try { rec.stop() } catch (_: Exception) { }
                try { suppressor?.release() } catch (_: Exception) { }
                try { rec.release() } catch (_: Exception) { }
            }
        }
        return true
    }

    fun stop() {
        running = false
    }
}
