package com.hacker.voicescroll

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.util.Locale

class VoiceService : Service(), RecognitionListener {
    private val TAG = "VoiceService"
    private val CHANNEL_ID = "voice_scroll_channel"
    private val NOTIFICATION_ID = 1

    private var recognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isListening = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification("Siap mendengarkan..."))
        
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(this)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal membuat SpeechRecognizer", e)
            Toast.makeText(this, "HP tidak mendukung SpeechRecognizer", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startSmartLoop()
        return START_STICKY
    }

    private fun startSmartLoop() {
        if (isListening || recognizer == null) return
        isListening = true
        broadcastStatus("MENDENGARKAN...")
        updateNotification("Mendengarkan perintah...")

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("id", "ID"))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        recognizer?.startListening(intent)
    }

    private fun restartLoop() {
        isListening = false
        try { recognizer?.cancel() } catch (e: Exception) {}
        handler.postDelayed({ startSmartLoop() }, 2000)
    }

    private fun performCommandNext() {
        Log.d(TAG, "COMMAND: NEXT")
        ScrollAccessibilityService.instance?.performSwipeUp()
        restartLoop()
    }

    private fun performCommandStop() {
        Log.d(TAG, "COMMAND: STOP")
        broadcastStatus("MATI")
        try { recognizer?.cancel() } catch (e: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onReadyForSpeech(params: android.os.Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() { restartLoop() }
    override fun onError(error: Int) {
        Log.e(TAG, "Google error: $error")
        restartLoop()
    }

    override fun onResults(results: android.os.Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        matches.forEach { text ->
            val lower = text.lowercase()
            Log.d(TAG, "Heard: $lower")
            when {
                lower.contains("next") || lower.contains("nek") || lower.contains("lanjut") -> performCommandNext()
                lower.contains("stop") || lower.contains("setop") || lower.contains("berhenti") -> performCommandStop()
                else -> restartLoop()
            }
            return
        }
        restartLoop()
    }

    override fun onPartialResults(partialResults: android.os.Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        matches.forEach { text ->
            val lower = text.lowercase()
            when {
                lower.contains("next") || lower.contains("nek") || lower.contains("lanjut") -> performCommandNext()
                lower.contains("stop") || lower.contains("setop") -> performCommandStop()
            }
        }
    }

    override fun onEvent(eventType: Int, params: android.os.Bundle?) {}

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Voice Scroll Service", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun createNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🎙️ Voice Scroll Shorts")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, createNotification(text))
    }

    private fun broadcastStatus(status: String) {
        sendBroadcast(Intent("VOICE_STATUS").apply {
            putExtra("status", status)
            setPackage(packageName)
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        isListening = false
        try { recognizer?.destroy() } catch (e: Exception) {}
        handler.removeCallbacksAndMessages(null)
    }
}
