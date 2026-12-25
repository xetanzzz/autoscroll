package com.hacker.voicescroll

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.max

// Membaca mikrofon langsung dan melaporkan kerasnya suara (0-100)
class Mic(private val onLevel: (Int) -> Unit) {
    @Volatile private var running = false

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val min = AudioRecord.getMinBufferSize(
            16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, 6400)
        )
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return false
        }
        rec.startRecording()
        running = true
        val main = Handler(Looper.getMainLooper())
        thread {
            val buf = ShortArray(1600)
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) break
                var peak = 0
                for (i in 0 until n) peak = max(peak, abs(buf[i].toInt()))
                val level = peak * 100 / 32768
                main.post { if (running) onLevel(level) }
            }
            rec.stop()
            rec.release()
        }
        return true
    }

    fun stop() { running = false }
}
