package com.example.clickpro

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class AutoClickService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun performClick(x: Float, y: Float) {
        // اجرای کلیک در Main Thread (بسیار مهم برای کار کردن روی برنامه‌های دیگر)
        Handler(Looper.getMainLooper()).post {
            val path = Path()
            path.moveTo(x, y)
            val gestureBuilder = GestureDescription.Builder()
            // زمان 50 میلی‌ثانیه طول می‌کشد (شبیه‌سازی لمس واقعی)
            gestureBuilder.addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            dispatchGesture(gestureBuilder.build(), null, null)
        }
    }

    companion object {
        var instance: AutoClickService? = null
    }
}
