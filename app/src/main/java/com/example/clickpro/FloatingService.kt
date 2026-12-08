package com.example.clickpro

import android.app.Service
import android.content.Context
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
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.*
import java.util.*

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var panelView: View
    private val targetViews = mutableListOf<View>()
    
    private var isClicking = false
    private var clickJob: Job? = null
    private var timeOffset = 0L

    private fun parseTimeToMillis(timeStr: String): Long {
        val parts = timeStr.split(":", ".")
        if (parts.size < 4) return 0L
        val h = parts[0].toLongOrNull() ?: 0L
        val m = parts[1].toLongOrNull() ?: 0L
        val s = parts[2].toLongOrNull() ?: 0L
        val ms = parts[3].toLongOrNull() ?: 0L
        return h * 3600000L + m * 60000L + s * 1000L + ms
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        setupControlPanel()
    }

    private fun setupControlPanel() {
        panelView = LayoutInflater.from(this).inflate(R.layout.floating_layout, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 50
        params.y = 150
        windowManager.addView(panelView, params)

        val btnAdd = panelView.findViewById<Button>(R.id.btnFloatAdd)
        val btnRemove = panelView.findViewById<Button>(R.id.btnFloatRemove)
        val btnPlay = panelView.findViewById<Button>(R.id.btnFloatPlay)
        val btnStop = panelView.findViewById<Button>(R.id.btnFloatStop)
        val btnExit = panelView.findViewById<Button>(R.id.btnFloatExit)

        btnAdd.setOnClickListener { addTargetPoint() }
        btnRemove.setOnClickListener { removeTargetPoint() }

        btnPlay.setOnClickListener {
            if (isClicking) return@setOnClickListener
            if (targetViews.isEmpty()) {
                Toast.makeText(this, "ابتدا با دکمه + نقطه اضافه کنید", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (AutoClickService.instance == null) {
                Toast.makeText(this, "دسترسی کلیک خودکار قطع شده است. برنامه را باز کنید", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            startClicking()
        }

        btnStop.setOnClickListener { stopClicking() }
        btnExit.setOnClickListener {
            stopClicking()
            stopSelf()
        }

        makeViewDraggable(panelView, params)
    }

    private fun addTargetPoint() {
        val targetView = TextView(this)
        targetView.text = "+"
        targetView.setTextColor(android.graphics.Color.WHITE)
        targetView.textSize = 28f
        targetView.gravity = Gravity.CENTER
        targetView.setBackgroundResource(R.drawable.target_circle)

        val params = WindowManager.LayoutParams(
            120, 120,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 400
        params.y = 800

        windowManager.addView(targetView, params)
        targetViews.add(targetView)

        targetView.setOnTouchListener(object : View.OnTouchListener {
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
                        windowManager.updateViewLayout(targetView, params)
                        return true
                    }
                }
                return false
            }
        })
    }

    private fun removeTargetPoint() {
        if (targetViews.isNotEmpty()) {
            val lastView = targetViews.removeAt(targetViews.size - 1)
            windowManager.removeView(lastView)
        }
    }

    private fun startClicking() {
        val prefs = getSharedPreferences("ClickProPrefs", Context.MODE_PRIVATE)
        val interval = prefs.getLong("interval", 334L)
        val startTimeStr = prefs.getString("startTime", "00:00:00.000") ?: "00:00:00.000"
        val endTimeStr = prefs.getString("endTime", "23:59:59.999") ?: "23:59:59.999"
        timeOffset = prefs.getLong("timeOffset", 0L)

        val targetMillis = parseTimeToMillis(startTimeStr)
        val endMillis = parseTimeToMillis(endTimeStr)

        isClicking = true
        Toast.makeText(this, "در انتظار زمان شروع...", Toast.LENGTH_SHORT).show()

        // 🔥🔥 تغییر مهم: غیرفعال کردن لمس دایره‌ها هنگام کلیک تا کلیک به برنامه زیرین برود
        for (view in targetViews) {
            val params = view.layoutParams as WindowManager.LayoutParams
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            windowManager.updateViewLayout(view, params)
        }

        clickJob = CoroutineScope(Dispatchers.Default).launch {
            // ۱. انتظار برای زمان شروع
            while (isClicking) {
                val currentTime = System.currentTimeMillis() + timeOffset
                val cal = Calendar.getInstance()
                cal.timeInMillis = currentTime
                val currentMillis = cal.get(Calendar.HOUR_OF_DAY) * 3600000L + cal.get(Calendar.MINUTE) * 60000L + cal.get(Calendar.SECOND) * 1000L + cal.get(Calendar.MILLISECOND)

                if (currentMillis >= targetMillis) break
                delay(1)
            }

            if (!isClicking) return@launch
            withContext(Dispatchers.Main) {
                Toast.makeText(this@FloatingService, "شروع کلیک!", Toast.LENGTH_SHORT).show()
            }

            // ۲. حلقه کلیک روی تمام نقاط
            while (isClicking) {
                val currentTime = System.currentTimeMillis() + timeOffset
                val cal = Calendar.getInstance()
                cal.timeInMillis = currentTime
                val currentMillis = cal.get(Calendar.HOUR_OF_DAY) * 3600000L + cal.get(Calendar.MINUTE) * 60000L + cal.get(Calendar.SECOND) * 1000L + cal.get(Calendar.MILLISECOND)

                if (currentMillis > endMillis) {
                    withContext(Dispatchers.Main) { stopClicking() }
                    break
                }

                for (view in targetViews) {
                    if (!isClicking) break
                    
                    val location = IntArray(2)
                    view.getLocationOnScreen(location)
                    val centerX = location[0] + view.width / 2f
                    val centerY = location[1] + view.height / 2f
                    
                    AutoClickService.instance?.performClick(centerX, centerY)
                    delay(interval)
                }
            }
        }
    }

    private fun stopClicking() {
        if (isClicking) {
            isClicking = false
            clickJob?.cancel()
            Toast.makeText(this, "عملیات متوقف شد", Toast.LENGTH_SHORT).show()
            
            // 🔥🔥 تغییر مهم: دایره‌ها را دوباره قابل لمس کردن تا کاربر بتواند جابه‌جا کند
            for (view in targetViews) {
                val params = view.layoutParams as WindowManager.LayoutParams
                params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                windowManager.updateViewLayout(view, params)
            }
        }
    }

    private fun makeViewDraggable(view: View, params: WindowManager.LayoutParams) {
        view.setOnTouchListener(object : View.OnTouchListener {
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
                        windowManager.updateViewLayout(view, params)
                        return true
                    }
                }
                return false
            }
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        stopClicking()
        if (::panelView.isInitialized) windowManager.removeView(panelView)
        for (view in targetViews) {
            windowManager.removeView(view)
        }
    }
}
