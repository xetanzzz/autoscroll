package com.hacker.voicescroll

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat

class VoiceService : Service(), RecognitionListener {
    private val CHANNEL_ID = "voice_scroll_channel"
    private val NOTIFICATION_ID = 1

    private var recognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var handled = false
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification("Siap mendengarkan..."))
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer?.setRecognitionListener(this)
        } else {
            broadcastStatus("Pengenal suara Google tidak tersedia")
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!started && recognizer != null) {
            started = true
            listen()
        }
        return START_NOT_STICKY
    }

    private fun listen() {
        handled = false
        broadcastStatus("MENDENGARKAN...")
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        recognizer?.startListening(intent)
    }

    private fun restart() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            recognizer?.cancel()
            listen()
        }, 700)
    }

    private fun handle(bundle: Bundle?) {
        if (handled) return
        val text = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()?.lowercase() ?: return
        if (text.isBlank()) return
        updateNotification("Terdengar: $text"); ScrollAccessibilityService.instance?.let { bigText(it, "Terdengar: $text") }

        if (listOf("next", "nek", "lanjut").any { it in text }) {
            handled = true
            ScrollAccessibilityService.instance?.performSwipeUp()
            restart()
        } else if (listOf("stop", "setop", "berhenti").any { it in text }) {
            handled = true
            broadcastStatus("MATI")
            stopSelf()
        }
    }

    override fun onPartialResults(partialResults: Bundle?) = handle(partialResults)

    override fun onResults(results: Bundle?) {
        handle(results)
        restart()
    }

    override fun onError(error: Int) {
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            broadcastStatus("Izin mikrofon ditolak")
            stopSelf()
        } else {
            updateNotification("Kode error suara: $error")
            restart()
        }
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Voice Scroll Service", NotificationManager.IMPORTANCE_LOW
            )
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
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, createNotification(text))
    }

    private fun broadcastStatus(status: String) {
        sendBroadcast(Intent("VOICE_STATUS").apply {
            putExtra("status", status)
            setPackage(packageName)
        })
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }
}
