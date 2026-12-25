package com.hacker.voicescroll

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat

class VoiceService : Service() {
    private val CHANNEL_ID = "voice_scroll_channel"
    private var mic: Mic? = null
    private var lastTrigger = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Voice Scroll Service", NotificationManager.IMPORTANCE_LOW)
            )
        }
        startForeground(1, notification("Buat suara untuk menggeser"))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (mic == null) {
            val limit = getSharedPreferences("mic", MODE_PRIVATE).getInt("limit", 30)
            val m = Mic(limit, { s -> if (Words.match(this, s).first) onSound(100) }) { }
            if (m.start()) {
                mic = m
                lastTrigger = SystemClock.elapsedRealtime() // abaikan 2 detik pertama
                broadcastStatus("MENDENGARKAN...")
            } else {
                broadcastStatus("Mikrofon gagal dibuka")
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun onSound(level: Int) {
        val limit = getSharedPreferences("mic", MODE_PRIVATE).getInt("limit", 30)
        val now = SystemClock.elapsedRealtime()
        if (level < limit || now - lastTrigger < 2000) return
        lastTrigger = now
        val target = ScrollAccessibilityService.instance
        target?.performSwipeUp()
        val info = if (target == null) "aksesibilitas MATI" else "menggeser"
        getSystemService(NotificationManager::class.java)
            .notify(1, notification("Suara $level: $info"))
    }

    private fun notification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🎙️ Voice Scroll Shorts")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

    private fun broadcastStatus(status: String) {
        sendBroadcast(Intent("VOICE_STATUS").apply {
            putExtra("status", status)
            setPackage(packageName)
        })
    }

    override fun onDestroy() {
        mic?.stop()
        mic = null
        super.onDestroy()
    }
}
