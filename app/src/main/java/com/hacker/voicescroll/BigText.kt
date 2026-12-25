package com.hacker.voicescroll

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

private val bigHandler = Handler(Looper.getMainLooper())
private var bigView: TextView? = null
private var bigHide: Runnable? = null

fun bigText(service: AccessibilityService, message: String) {
    val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    bigHide?.let { bigHandler.removeCallbacks(it); it.run() }
    val view = TextView(service).apply {
        text = message
        textSize = 28f
        setTextColor(Color.BLACK)
        setBackgroundColor(Color.YELLOW)
        setPadding(40, 30, 40, 30)
        gravity = Gravity.CENTER
    }
    val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        y = 250
    }
    wm.addView(view, params)
    bigView = view
    val hide = Runnable {
        bigView?.let { wm.removeView(it) }
        bigView = null
        bigHide = null
    }
    bigHide = hide
    bigHandler.postDelayed(hide, 3000)
}
