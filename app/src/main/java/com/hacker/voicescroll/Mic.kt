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

class Mic(
    private val limit: Int = 30,
    private val onWord: ((ShortArray) -> Unit)? = null,
    private val onLevel: (Int) -> Unit
) {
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
            val word = ArrayList<ShortArray>()
            var prev: ShortArray? = null
            var quiet = 0
            var voiced = 0
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n <= 0) break
                var peak = 0
                for (i in 0 until n) peak = max(peak, abs(buf[i].toInt()))
                val level = peak * 100 / 32768
                main.post { if (running) onLevel(level) }

                val chunk = buf.copyOf(n)
                if (level >= limit || (word.isNotEmpty() && level >= limit * 7 / 10)) {
                    if (word.isEmpty()) prev?.let { word.add(it) }
                    word.add(chunk)
                    voiced++
                    quiet = 0
                } else if (word.isNotEmpty()) {
                    word.add(chunk)
                    if (++quiet >= 3) {
                        if (voiced in 2..15) {
                            val parts = word.dropLast(2)
                            val all = ShortArray(parts.sumOf { it.size })
                            var at = 0
                            for (p in parts) { p.copyInto(all, at); at += p.size }
                            main.post { if (running) onWord?.invoke(all) }
                        }
                        word.clear()
                        voiced = 0
                        quiet = 0
                    }
                }
                prev = chunk
            }
            rec.stop()
            rec.release()
        }
        return true
    }

    fun stop() { running = false }
}
