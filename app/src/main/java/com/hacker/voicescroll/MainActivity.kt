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
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity(), RecognitionListener {
    private lateinit var btnToggle: Button
    private lateinit var btnMic: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvMic: TextView
    private lateinit var barMic: ProgressBar
    private var isServiceRunning = false
    private var tester: SpeechRecognizer? = null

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
        btnMic = findViewById(R.id.btnMic)
        tvStatus = findViewById(R.id.tvStatus)
        tvMic = findViewById(R.id.tvMic)
        barMic = findViewById(R.id.barMic)
        updateButton(false)

        ContextCompat.registerReceiver(
            this, statusReceiver, IntentFilter("VOICE_STATUS"),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        btnToggle.setOnClickListener {
            if (isServiceRunning) stopVoiceService() else checkPermissionsAndStart()
        }
        btnMic.setOnClickListener { testMic() }
    }

    private fun hasMic() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    private fun testMic() {
        if (!hasMic()) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            tvMic.text = "Pengenal suara Google tidak tersedia"
            return
        }
        if (isServiceRunning) stopVoiceService()
        tester?.destroy()
        tester = SpeechRecognizer.createSpeechRecognizer(this).also {
            it.setRecognitionListener(this)
        }
        btnMic.isEnabled = false
        tvMic.text = "Menyiapkan..."
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        btnMic.postDelayed({ tester?.startListening(intent) }, 500)
    }

    private fun showHeard(bundle: Bundle?) {
        val text = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()?.lowercase() ?: return
        if (text.isBlank()) return
        val match = listOf("lanjut", "ganti", "next", "berhenti", "stop").any { it in text }
        tvMic.text = "Terdengar: $text\n" + if (match) "✅ Perintah cocok" else "Bukan perintah"
    }

    private fun finishTest() {
        btnMic.isEnabled = true
        barMic.progress = 0
    }

    override fun onReadyForSpeech(params: Bundle?) { tvMic.text = "Bicara sekarang..." }
    override fun onRmsChanged(rmsdB: Float) { barMic.progress = rmsdB.toInt().coerceIn(0, 12) }
    override fun onPartialResults(partialResults: Bundle?) = showHeard(partialResults)
    override fun onResults(results: Bundle?) {
        showHeard(results)
        finishTest()
    }
    override fun onError(error: Int) {
        tvMic.text = when (error) {
            6, 7 -> "Tidak ada kata yang dikenali (kode $error)"
            1, 2 -> "Masalah internet (kode $error)"
            3 -> "Mikrofon bermasalah (kode 3)"
            9 -> "Izin mikrofon kurang (kode 9)"
            else -> "Kode error: $error"
        }
        finishTest()
    }
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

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
        tester?.destroy()
        tester = null
        finishTest()
        ContextCompat.startForegroundService(this, Intent(this, VoiceService::class.java))
        updateButton(true)
    }

    private fun stopVoiceService() {
        stopService(Intent(this, VoiceService::class.java))
        updateButton(false)
        tvStatus.text = "Status: MATI"
    }

    override fun onDestroy() {
        tester?.destroy()
        unregisterReceiver(statusReceiver)
        super.onDestroy()
    }
}
