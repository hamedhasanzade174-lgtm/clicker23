package com.example.clickpro

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.Toast
import kotlinx.coroutines.*

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: View
    private var isClicking = false
    private var targetX = 500f
    private var targetY = 1000f
    private var clickJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        floatingView = LayoutInflater.from(this).inflate(R.layout.floating_layout, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 100
        params.y = 200

        windowManager.addView(floatingView, params)

        val btnSelect = floatingView.findViewById<Button>(R.id.btnFloatSelect)
        val btnPlay = floatingView.findViewById<Button>(R.id.btnFloatPlay)
        val btnStop = floatingView.findViewById<Button>(R.id.btnFloatStop)

        // دکمه انتخاب نقطه (فعلاً مقدار تست)
        btnSelect.setOnClickListener {
            Toast.makeText(this, "نقطه هدف تنظیم شد", Toast.LENGTH_SHORT).show()
            targetX = 540f
            targetY = 1200f
        }

        // دکمه شروع
        btnPlay.setOnClickListener {
            if (isClicking) return@setOnClickListener
            isClicking = true
            Toast.makeText(this, "شروع عملیات کلیک", Toast.LENGTH_SHORT).show()
            
            clickJob = CoroutineScope(Dispatchers.Default).launch {
                while (isClicking) {
                    AutoClickService.instance?.performClick(targetX, targetY)
                    delay(334) // فاصله کلیک‌ها
                }
            }
        }

        // دکمه توقف
        btnStop.setOnClickListener {
            isClicking = false
            clickJob?.cancel()
            Toast.makeText(this, "توقف عملیات", Toast.LENGTH_SHORT).show()
        }

        // منطق جابه‌جایی کادر با انگشت
        floatingView.setOnTouchListener(object : View.OnTouchListener {
            private var initialX = 0
            private var initialY = 0
            private var initialTouchX = 0f
            private var initialTouchY = 0f

            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - initialTouchX).toInt()
                        params.y = initialY + (event.rawY - initialTouchY).toInt()
                        windowManager.updateViewLayout(floatingView, params)
                        return true
                    }
                }
                return false
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        if (floatingView != null) windowManager.removeView(floatingView)
        isClicking = false
        clickJob?.cancel()
    }
}
