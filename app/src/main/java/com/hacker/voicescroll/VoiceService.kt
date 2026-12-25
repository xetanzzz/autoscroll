package com.hacker.voicescroll

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

class VoiceService : Service(), RecognitionListener {
    private val TAG = "VoiceService"
    private val CHANNEL_ID = "voice_scroll_channel"
    private val NOTIFICATION_ID = 1

    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var speechService: SpeechService? = null
    private var isLoading = false
    private var isDestroyed = false
    private var lastCommandTime = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification("Memuat model suara..."))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (speechService != null) broadcastStatus("MENDENGARKAN...")
        else if (!isLoading) loadModel()
        return START_NOT_STICKY
    }

    private fun loadModel() {
        isLoading = true
        StorageService.unpack(this, "model-en-us", "model",
            { loaded ->
                isLoading = false
                if (isDestroyed) loaded.close()
                else {
                    model = loaded
                    startListening(loaded)
                }
            },
            { e ->
                isLoading = false
                fail(e)
            })
    }

    private fun startListening(m: Model) {
        try {
            // Hanya kata-kata ini yang dikenali
            val rec = Recognizer(m, 16000.0f, "[\"next\", \"stop\", \"[unk]\"]")
            recognizer = rec
            speechService = SpeechService(rec, 16000.0f).also { it.startListening(this) }
            broadcastStatus("MENDENGARKAN...")
            updateNotification("Ucapkan \"next\" atau \"stop\"")
        } catch (e: Exception) {
            fail(e)
        }
    }

    private fun handle(json: String?, key: String) {
        val text = try { JSONObject(json ?: return).optString(key) } catch (e: Exception) { return }
        val words = text.split(" ")
        val now = SystemClock.elapsedRealtime()
        if (now - lastCommandTime < 1500) return

        if ("next" in words) {
            lastCommandTime = now
            Log.d(TAG, "COMMAND: NEXT")
            android.widget.Toast.makeText(this, if (ScrollAccessibilityService.instance == null) "NEXT terdengar, aksesibilitas MATI" else "NEXT terdengar, menggeser", android.widget.Toast.LENGTH_SHORT).show(); ScrollAccessibilityService.instance?.performSwipeUp()
            speechService?.reset()
        } else if (text == "stop") {
            lastCommandTime = now
            Log.d(TAG, "COMMAND: STOP")
            broadcastStatus("MATI")
            stopSelf()
        }
    }

    override fun onPartialResult(hypothesis: String?) = handle(hypothesis, "partial")
    override fun onResult(hypothesis: String?) = handle(hypothesis, "text")
    override fun onFinalResult(hypothesis: String?) {}
    override fun onTimeout() {}
    override fun onError(exception: Exception?) = fail(exception)

    private fun fail(e: Exception?) {
        Log.e(TAG, "Vosk error", e)
        broadcastStatus("ERROR: ${e?.message}")
        stopSelf()
    }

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
        isDestroyed = true
        speechService?.stop()
        speechService?.shutdown()
        speechService = null
        recognizer?.close()
        model?.close()
        super.onDestroy()
    }
}
