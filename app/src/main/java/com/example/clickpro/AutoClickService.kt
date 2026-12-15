package com.example.clickpro

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class AutoClickService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun performClick(x: Float, y: Float) {
        Handler(Looper.getMainLooper()).post {
            val path = Path()
            path.moveTo(x, y)
            path.lineTo(x, y)

            val gestureBuilder = GestureDescription.Builder()
            // مدت زمان لمس 10 میلی‌ثانیه شد
            gestureBuilder.addStroke(GestureDescription.StrokeDescription(path, 0, 10))

            val result = dispatchGesture(gestureBuilder.build(), object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {}
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(instance, "خطا: سیستم اجازه کلیک نداد!", Toast.LENGTH_SHORT).show()
                    }
                }
            }, null)

            if (!result) {
                Toast.makeText(instance, "خطا در ارسال دستور کلیک", Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        var instance: AutoClickService? = null
    }
}
