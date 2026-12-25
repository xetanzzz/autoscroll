package com.hacker.voicescroll

import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.*

object Words {
    val LIST = listOf("ganti", "lanjut", "next", "terus")
    const val TOTAL = 12
    private var cache: List<Array<FloatArray>>? = null

    private fun file(c: Context, i: Int) = File(c.filesDir, "kata_$i.pcm")
    fun count(c: Context) = (0 until TOTAL).count { file(c, it).exists() }

    fun add(c: Context, s: ShortArray) {
        val b = ByteBuffer.allocate(s.size * 2)
        b.asShortBuffer().put(s)
        file(c, count(c)).writeBytes(b.array())
        cache = null
    }

    fun clear(c: Context) {
        for (i in 0 until TOTAL) file(c, i).delete()
        cache = null
    }

    private fun load(c: Context) = cache ?: (0 until TOTAL).map { i ->
        val b = ByteBuffer.wrap(file(c, i).readBytes()).asShortBuffer()
        features(ShortArray(b.remaining()).also { b.get(it) })
    }.also { cache = it }

    fun match(c: Context, s: ShortArray): Pair<Boolean, String> {
        val n = count(c)
        if (n < TOTAL) return false to "Rekam kata dulu ($n/$TOTAL)"
        val t = load(c)
        val x = features(s)
        // Ambang dihitung dari selisih antar rekaman kata yang sama
        val same = (0 until 4).flatMap { w ->
            val a = w * 3
            listOf(dtw(t[a], t[a + 1]), dtw(t[a], t[a + 2]), dtw(t[a + 1], t[a + 2]))
        }
        val limit = same.average() * 1.2
        var best = Double.MAX_VALUE
        var word = 0
        for (i in t.indices) {
            val ratio = x.size.toDouble() / max(1, t[i].size)
            if (ratio < 0.6 || ratio > 1.6) continue
            val d = dtw(x, t[i])
            if (d < best) { best = d; word = i / 3 }
        }
        if (best > limit) return false to "❌ Bukan perintah"
        return true to "✅ ${LIST[word]}"
    }

    private fun features(s: ShortArray): Array<FloatArray> {
        val bins = IntArray(22) {
            val low = 2595 * log10(1 + 100 / 700.0)
            val high = 2595 * log10(1 + 7600 / 700.0)
            val mel = low + (high - low) * it / 21
            floor(513 * 700 * (10.0.pow(mel / 2595) - 1) / 16000).toInt()
        }
        val out = ArrayList<FloatArray>()
        var start = 0
        while (start + 400 <= s.size) {
            val re = DoubleArray(512)
            val im = DoubleArray(512)
            for (i in 0 until 400) {
                val p = start + i
                val v = s[p] - 0.97 * (if (p > 0) s[p - 1].toInt() else 0)
                re[i] = v * (0.54 - 0.46 * cos(2 * PI * i / 399))
            }
            fft(re, im)
            val e = DoubleArray(20) { m ->
                var sum = 0.0
                for (k in bins[m] until bins[m + 2]) {
                    val w = if (k < bins[m + 1])
                        (k - bins[m]).toDouble() / (bins[m + 1] - bins[m])
                    else (bins[m + 2] - k).toDouble() / (bins[m + 2] - bins[m + 1])
                    sum += w * (re[k] * re[k] + im[k] * im[k])
                }
                ln(sum + 1)
            }
            out.add(FloatArray(12) { k ->
                var v = 0.0
                for (m in 0 until 20) v += e[m] * cos(PI * (k + 1) * (m + 0.5) / 20)
                v.toFloat()
            })
            start += 160
        }
        for (k in 0 until 12) {
            val mean = out.sumOf { it[k].toDouble() } / max(1, out.size)
            out.forEach { it[k] -= mean.toFloat() }
        }
        return out.toTypedArray()
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var len = 2
        while (len <= n) {
            for (i in 0 until n step len) for (k in 0 until len / 2) {
                val a = -2 * PI * k / len
                val p = i + k
                val q = p + len / 2
                val vr = re[q] * cos(a) - im[q] * sin(a)
                val vi = re[q] * sin(a) + im[q] * cos(a)
                re[q] = re[p] - vr; im[q] = im[p] - vi
                re[p] += vr; im[p] += vi
            }
            len = len shl 1
        }
    }

    private fun dtw(a: Array<FloatArray>, b: Array<FloatArray>): Double {
        var prev = DoubleArray(b.size + 1) { Double.MAX_VALUE }
        var cur = DoubleArray(b.size + 1)
        prev[0] = 0.0
        for (x in a) {
            cur[0] = Double.MAX_VALUE
            for (j in b.indices) {
                var d = 0.0
                for (k in 0 until 12) d += (x[k] - b[j][k]).toDouble().pow(2)
                cur[j + 1] = sqrt(d) + minOf(prev[j], prev[j + 1], cur[j])
            }
            prev = cur.also { cur = prev }
        }
        return prev[b.size] / (a.size + b.size)
    }
}
