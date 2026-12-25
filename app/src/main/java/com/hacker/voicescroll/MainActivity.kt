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
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var btnToggle: Button
    private lateinit var tvStatus: TextView
    private var isServiceRunning = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val status = intent?.getStringExtra("status") ?: return
            tvStatus.text = "Status: $status"
            updateButton(status == "MENDENGARKAN...")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_main)
            btnToggle = findViewById(R.id.btnToggle)
            tvStatus = findViewById(R.id.tvStatus)
            updateButton(false)

            ContextCompat.registerReceiver(
                this, statusReceiver, IntentFilter("VOICE_STATUS"),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )

            btnToggle.setOnClickListener {
                if (isServiceRunning) stopVoiceService() else checkPermissionsAndStart()
            }
        } catch (e: Throwable) {
            showError(e)
        }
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
        if (requestCode != 100) return
        // Cukup izin mikrofon; notifikasi boleh ditolak
        val micGranted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (micGranted) startVoiceService()
        else Toast.makeText(this, "Izin mikrofon wajib!", Toast.LENGTH_SHORT).show()
    }

    private fun startVoiceService() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, VoiceService::class.java))
            updateButton(true)
        } catch (e: Exception) {
            showError(e)
        }
    }

    private fun stopVoiceService() {
        stopService(Intent(this, VoiceService::class.java))
        updateButton(false)
        tvStatus.text = "Status: MATI"
    }

    private fun showError(e: Throwable) {
        val text = TextView(this).apply {
            text = e.stackTraceToString()
            setTextIsSelectable(true)
            setPadding(32, 96, 32, 96)
        }
        setContentView(ScrollView(this).apply { addView(text) })
    }

    override fun onDestroy() {
        try { unregisterReceiver(statusReceiver) } catch (e: Exception) {}
        super.onDestroy()
    }
}
