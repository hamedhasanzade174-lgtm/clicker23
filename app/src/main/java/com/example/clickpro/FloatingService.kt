package com.example.clickpro

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var panelView: View
    private lateinit var tvFloatingClock: TextView
    private val targetViews = mutableListOf<View>()

    private var isClicking = false
    private var clickJob: Job? = null
    private var clockJob: Job? = null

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
        startFloatingClock()
    }

    private fun startFloatingClock() {
        clockJob = CoroutineScope(Dispatchers.Main).launch {
            val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
            while (isActive) {
                val prefs = getSharedPreferences("ClickProPrefs", Context.MODE_PRIVATE)
                val offset = prefs.getLong("timeOffset", 0L)
                val now = System.currentTimeMillis() + offset
                tvFloatingClock.text = "مرجع: " + sdf.format(Date(now))
                delay(50)
            }
        }
    }

    private fun setupControlPanel() {
        panelView = LayoutInflater.from(this).inflate(R.layout.floating_layout, null)
        tvFloatingClock = panelView.findViewById(R.id.tvFloatingClock)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 40
        params.y = 150
        windowManager.addView(panelView, params)

        val btnAdd = panelView.findViewById<Button>(R.id.btnFloatAdd)
        val btnPlay = panelView.findViewById<Button>(R.id.btnFloatPlay)
        val btnExit = panelView.findViewById<Button>(R.id.btnFloatExit)

        btnAdd.setOnClickListener { addTargetPoint() }

        btnPlay.setOnClickListener {
            if (isClicking) {
                stopClicking()
                return@setOnClickListener
            }
            if (targetViews.isEmpty()) {
                Toast.makeText(this, "ابتدا با دکمه + نقطه اضافه کنید", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (AutoClickService.instance == null) {
                Toast.makeText(this, "دسترسی کلیک خودکار قطع شده است", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            startClicking()
        }

        btnExit.setOnClickListener {
            stopClicking()
            stopSelf()
        }

        makeViewDraggable(panelView, params)
    }

    private fun addTargetPoint() {
        if (targetViews.size >= 2) {
            Toast.makeText(this, "حداکثر ۲ هدف مجاز است", Toast.LENGTH_SHORT).show()
            return
        }

        // دایره ساده بدون علامت +
        val targetView = View(this)
        targetView.setBackgroundResource(R.drawable.target_circle)

        // تبدیل 32dp به پیکسل (قطر حدود 5 میلی‌متر)
        val sizePx = (32 * resources.displayMetrics.density).toInt()

        val params = WindowManager.LayoutParams(
            sizePx, sizePx,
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
                if (isClicking) return false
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

    private fun startClicking() {
        val prefs = getSharedPreferences("ClickProPrefs", Context.MODE_PRIVATE)
        val interval = prefs.getLong("interval", 330L)
        val start1Str = prefs.getString("startTime1", "08:44:57.000") ?: "08:44:57.000"
        val start2Str = prefs.getString("startTime2", "08:44:57.200") ?: "08:44:57.200"
        val endStr = prefs.getString("endTime", "08:45:05.000") ?: "08:45:05.000"
        val timeOffset = prefs.getLong("timeOffset", 0L)

        val start1Millis = parseTimeToMillis(start1Str)
        val start2Millis = parseTimeToMillis(start2Str)
        val endMillis = parseTimeToMillis(endStr)

        isClicking = true
        val btnPlay = panelView.findViewById<Button>(R.id.btnFloatPlay)
        btnPlay.text = "⏹"

        val clickPoints = mutableListOf<Pair<Float, Float>>()
        for (view in targetViews) {
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            clickPoints.add(Pair(location[0] + view.width / 2f, location[1] + view.height / 2f))
            view.visibility = View.INVISIBLE
        }

        Toast.makeText(this, "در انتظار زمان شروع...", Toast.LENGTH_SHORT).show()

        clickJob = CoroutineScope(Dispatchers.Default).launch {
            val nextClickTimes = LongArray(clickPoints.size) { i ->
                if (i == 0) start1Millis else start2Millis
            }
            var startToastShown = false

            while (isClicking) {
                val cal = Calendar.getInstance()
                cal.timeInMillis = System.currentTimeMillis() + timeOffset
                val nowMillis = cal.get(Calendar.HOUR_OF_DAY) * 3600000L +
                        cal.get(Calendar.MINUTE) * 60000L +
                        cal.get(Calendar.SECOND) * 1000L +
                        cal.get(Calendar.MILLISECOND)

                if (nowMillis > endMillis) {
                    withContext(Dispatchers.Main) { stopClicking() }
                    break
                }

                // نمایش متن دعا یک ثانیه قبل از شروع، به صورت غیرمسدودکننده (بدون تاخیر در کلیک)
                if (!startToastShown && nowMillis >= start1Millis - 1000L) {
                    startToastShown = true
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(applicationContext, "شروع کلیک إن شأء الله", Toast.LENGTH_SHORT).show()
                    }
                }

                var clickedSomething = false
                for (i in clickPoints.indices) {
                    if (!isClicking) break
                    if (nowMillis >= nextClickTimes[i]) {
                        val point = clickPoints[i]
                        AutoClickService.instance?.performClick(point.first, point.second)
                        clickedSomething = true

                        nextClickTimes[i] += interval
                        if (nextClickTimes[i] <= nowMillis) {
                            nextClickTimes[i] = nowMillis + interval
                        }
                    }
                }

                if (!clickedSomething) {
                    delay(1)
                }
            }
        }
    }

    private fun stopClicking() {
        if (isClicking) {
            isClicking = false
            clickJob?.cancel()
            val btnPlay = panelView.findViewById<Button>(R.id.btnFloatPlay)
            btnPlay.text = "▶"
            Toast.makeText(this, "عملیات متوقف شد", Toast.LENGTH_SHORT).show()

            for (view in targetViews) {
                view.visibility = View.VISIBLE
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
        clockJob?.cancel()
        if (::panelView.isInitialized) windowManager.removeView(panelView)
        for (view in targetViews) {
            windowManager.removeView(view)
        }
    }
}
