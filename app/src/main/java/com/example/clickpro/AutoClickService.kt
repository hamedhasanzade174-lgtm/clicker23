package com.example.clickpro

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.ConcurrentLinkedQueue

class AutoClickService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val clickQueue = ConcurrentLinkedQueue<Pair<Float, Float>>()
    private var isDispatching = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun performClick(x: Float, y: Float) {
        clickQueue.add(Pair(x, y))
        handler.post { processNextClick() }
    }

    private fun processNextClick() {
        if (isDispatching) return
        val next = clickQueue.poll() ?: return
        isDispatching = true

        val x = next.first
        val y = next.second

        val path = Path()
        path.moveTo(x, y)
        // طول مسیر بسیار کوچک (نیم پیکسل) تا مسیر خالی نباشد و کلیک دقیقاً روی مرکز ثبت شود
        path.lineTo(x + 0.5f, y + 0.5f)

        val gestureBuilder = GestureDescription.Builder()
        gestureBuilder.addStroke(GestureDescription.StrokeDescription(path, 0, 10))

        val dispatched = dispatchGesture(gestureBuilder.build(), object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                isDispatching = false
                processNextClick()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                isDispatching = false
                processNextClick()
            }
        }, handler)

        if (!dispatched) {
            isDispatching = false
            handler.postDelayed({ processNextClick() }, 10)
        }
    }

    companion object {
        var instance: AutoClickService? = null
    }
}
