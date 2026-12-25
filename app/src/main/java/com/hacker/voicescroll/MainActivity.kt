package com.hacker.voicescroll

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var btnToggle: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvMic: TextView
    private lateinit var barMic: ProgressBar
    private var isServiceRunning = false
    private var tester: Mic? = null
    private var limit = 30
    private var trainer: Trainer? = null

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val status = intent?.getStringExtra("status") ?: return
            tvStatus.text = "Status: $status"
            updateButton(status == "MENDENGARKAN...")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        btnToggle = findViewById(R.id.btnToggle)
        tvStatus = findViewById(R.id.tvStatus)
        tvMic = findViewById(R.id.tvMic)
        barMic = findViewById(R.id.barMic)
        val tvLimit = findViewById<TextView>(R.id.tvLimit)
        val seek = findViewById<SeekBar>(R.id.seekLimit)
        val prefs = getSharedPreferences("mic", MODE_PRIVATE)
        limit = prefs.getInt("limit", 30)
        seek.progress = limit - 5
        tvLimit.text = "Batas suara: $limit (kecil = lebih peka)"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, value: Int, fromUser: Boolean) {
                limit = value + 5
                prefs.edit().putInt("limit", limit).apply()
                tvLimit.text = "Batas suara: $limit (kecil = lebih peka)"
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        updateButton(false)

        ContextCompat.registerReceiver(
            this, statusReceiver, IntentFilter("VOICE_STATUS"),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        btnToggle.setOnClickListener {
            if (isServiceRunning) stopVoiceService() else checkPermissionsAndStart()
        }
        findViewById<Button>(R.id.btnMic).setOnClickListener { testMic() }
        trainer = Trainer(this) { stopTest(); if (isServiceRunning) stopVoiceService() }
            .also { it.attach(findViewById(R.id.btnMic)) }
    }

    private fun hasMic() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    private fun testMic() {
        if (tester != null) { stopTest(); return }
        if (!hasMic()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }
        if (isServiceRunning) stopVoiceService()
        val m = Mic { level ->
            barMic.progress = level
            tvMic.text = "Level: $level" + if (level >= limit) " ✅ memicu scroll" else ""
        }
        if (m.start()) tester = m else tvMic.text = "Mikrofon gagal dibuka"
    }

    private fun stopTest() {
        tester?.stop()
        tester = null
        barMic.progress = 0
        tvMic.text = ""
    }

    private fun updateButton(active: Boolean) {
        isServiceRunning = active
        btnToggle.text = if (active) "ACTIVE - TAP TO STOP" else "TAP TO START"
        val color = if (active) 0xFF4CAF50.toInt() else 0xFF1976D2.toInt()
        btnToggle.backgroundTintList = ColorStateList.valueOf(color)
    }

    private fun checkPermissionsAndStart() {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val needed = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
        if (needed.isEmpty()) startVoiceService()
        else ActivityCompat.requestPermissions(this, needed, 100)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (!hasMic()) Toast.makeText(this, "Izin mikrofon wajib!", Toast.LENGTH_SHORT).show()
        else if (requestCode == 100) startVoiceService()
        else if (requestCode == 101) testMic()
    }

    private fun startVoiceService() {
        stopTest()
        trainer?.stop(); ContextCompat.startForegroundService(this, Intent(this, VoiceService::class.java))
        updateButton(true)
    }

    private fun stopVoiceService() {
        stopService(Intent(this, VoiceService::class.java))
        updateButton(false)
        tvStatus.text = "Status: MATI"
    }

    override fun onStop() {
        stopTest()
        trainer?.stop(); super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(statusReceiver)
        super.onDestroy()
    }
}
