package com.example.clickpro

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class AutoClickService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    // کلیک روی یک یا دو نقطه: نقطه اول در 0ms و نقطه دوم دقیقاً 20ms بعد
    fun performClicks(points: List<Pair<Float, Float>>) {
        if (points.isEmpty()) return
        handler.post {
            val gestureBuilder = GestureDescription.Builder()
            val duration = 10L

            if (points.size == 1) {
                val path1 = Path().apply { moveTo(points[0].first, points[0].second) }
                gestureBuilder.addStroke(GestureDescription.StrokeDescription(path1, 0, duration))
            } else {
                val path1 = Path().apply { moveTo(points[0].first, points[0].second) }
                val path2 = Path().apply { moveTo(points[1].first, points[1].second) }
                gestureBuilder.addStroke(GestureDescription.StrokeDescription(path1, 0, duration))
                // هدف دوم دقیقاً 20 میلی‌ثانیه بعد از شروع هدف اول
                gestureBuilder.addStroke(GestureDescription.StrokeDescription(path2, 20L, duration))
            }

            dispatchGesture(gestureBuilder.build(), null, null)
        }
    }

    companion object {
        var instance: AutoClickService? = null
    }
}
