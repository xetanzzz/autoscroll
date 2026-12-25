package com.hacker.voicescroll

import android.Manifest
import android.content.pm.PackageManager
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class Trainer(private val app: AppCompatActivity, private val beforeStart: () -> Unit) {
    private var mic: Mic? = null
    private lateinit var info: TextView

    fun attach(anchor: View) {
        val parent = anchor.parent as ViewGroup
        var at = parent.indexOfChild(anchor) + 1
        fun add(v: View) = parent.addView(v, at++)
        add(Button(app).apply {
            text = "⏺ REKAM KATA / TES KATA"
            setOnClickListener { toggle() }
        })
        add(Button(app).apply {
            text = "HAPUS REKAMAN"
            setOnClickListener { stop(); Words.clear(app); info.text = "Rekaman dihapus" }
        })
        info = TextView(app).apply { textSize = 20f }
        add(info)
    }

    private fun prompt(): String {
        val n = Words.count(app)
        return if (n < Words.TOTAL) "Ucapkan \"${Words.LIST[n / 3]}\" (${n % 3 + 1}/3)"
        else "Tes: ucapkan kata apa saja"
    }

    private fun toggle() {
        if (mic != null) { stop(); return }
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            info.text = "Tekan TES MIC dulu untuk memberi izin"
            return
        }
        beforeStart()
        val limit = app.getSharedPreferences("mic", 0).getInt("limit", 30)
        val m = Mic(limit, { sound ->
            if (Words.count(app) < Words.TOTAL) {
                Words.add(app, sound)
                info.text = prompt()
            } else {
                info.text = Words.match(app, sound).second + "\n" + prompt()
            }
        }) { }
        if (m.start()) { mic = m; info.text = prompt() } else info.text = "Mikrofon gagal dibuka"
    }

    fun stop() {
        mic?.stop()
        mic = null
        info.text = ""
    }
}
