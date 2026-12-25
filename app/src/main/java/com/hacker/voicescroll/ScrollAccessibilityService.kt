package com.hacker.voicescroll

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class ScrollAccessibilityService : AccessibilityService() {
    companion object { var instance: ScrollAccessibilityService? = null }
    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        bigText(this, "Tes usap 8 detik lagi, buka Shorts")
        handler.postDelayed({ performSwipeUp() }, 8000)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        instance = null
        super.onDestroy()
    }

    fun performSwipeUp() {
        val m = resources.displayMetrics
        val x = m.widthPixels * 0.5f
        val path = Path().apply {
            moveTo(x, m.heightPixels * 0.7f)
            lineTo(x, m.heightPixels * 0.25f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 150))
            .build()
        val sent = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) =
                bigText(this@ScrollAccessibilityService, "Usapan selesai")
            override fun onCancelled(g: GestureDescription?) =
                bigText(this@ScrollAccessibilityService, "Usapan dibatalkan")
        }, null)
        if (!sent) bigText(this, "Usapan ditolak sistem")
    }
}
