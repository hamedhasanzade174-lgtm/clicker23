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
        // اجرای کلیک در Main Thread
        Handler(Looper.getMainLooper()).post {
            val path = Path()
            path.moveTo(x, y)
            // برای اینکه کلیک حتماً ثبت شود، مسیر را کمی حرکت می‌دهیم
            path.lineTo(x, y) 
            
            val gestureBuilder = GestureDescription.Builder()
            // زمان 50 میلی‌ثانیه (کلیک واقعی)
            gestureBuilder.addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            
            val result = dispatchGesture(gestureBuilder.build(), object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    super.onCompleted(gestureDescription)
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    super.onCancelled(gestureDescription)
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(instance, "خطا: سیستم اجازه کلیک نداد! دسترسی را چک کنید", Toast.LENGTH_SHORT).show()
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
