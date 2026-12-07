package com.example.clickpro

import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private var timeOffset = 0L
    private var targetX = 500f
    private var targetY = 1000f
    private var isClicking = false
    private val coroutineScope = CoroutineScope(Dispatchers.Main)
    private var overlayView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tvTime = findViewById<TextView>(R.id.tvTime)
        val tvDiff = findViewById<TextView>(R.id.tvDiff)
        val tvTarget = findViewById<TextView>(R.id.tvTarget)
        val btnSync = findViewById<Button>(R.id.btnSync)
        val btnSelectTarget = findViewById<Button>(R.id.btnSelectTarget)
        val btnStart = findViewById<Button>(R.id.btnStart)
        val btnStop = findViewById<Button>(R.id.btnStop)
        val etInterval = findViewById<EditText>(R.id.etInterval)
        val etHour = findViewById<EditText>(R.id.etHour)
        val etMin = findViewById<EditText>(R.id.etMin)
        val etSec = findViewById<EditText>(R.id.etSec)
        val etMs = findViewById<EditText>(R.id.etMs)

        // آپدیت زنده ساعت
        coroutineScope.launch {
            while (true) {
                val currentTime = System.currentTimeMillis() + timeOffset
                val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
                tvTime.text = "زمان مرجع: " + sdf.format(Date(currentTime))
                delay(50)
            }
        }

        // همگام‌سازی NTP
        btnSync.setOnClickListener {
            btnSync.text = "در حال همگام‌سازی..."
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    // استفاده از سرورهای جایگزین که در ایران کمتر مشکل دارند
                    val ntpTime = getNtpTime("time.google.com") 
                    if (ntpTime > 0) {
                        timeOffset = ntpTime - System.currentTimeMillis()
                        withContext(Dispatchers.Main) {
                            tvDiff.text = "اختلاف: $timeOffset ms (همگام شد)"
                            tvDiff.setTextColor(android.graphics.Color.GREEN)
                            btnSync.text = "همگام‌سازی مجدد"
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        tvDiff.text = "خطا! اینترنت را چک کنید (یا VPN)"
                        tvDiff.setTextColor(android.graphics.Color.RED)
                        btnSync.text = "همگام‌سازی با ساعت اتمی"
                    }
                }
            }
        }

        // انتخاب نقطه هدف با لمس صفحه (Overlay)
        btnSelectTarget.setOnClickListener {
            if (AutoClickService.instance == null) {
                Toast.makeText(this, "ابتدا در تنظیمات دسترسی‌پذیری، برنامه را فعال کنید", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }

            // درخواست دسترسی نمایش پنجره روی برنامه‌های دیگر
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "برای انتخاب هدف، به برنامه اجازه دهید روی برنامه‌های دیگر نمایش داده شود", Toast.LENGTH_LONG).show()
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(intent)
            } else {
                showOverlayToSelectTarget(tvTarget)
            }
        }

        // شروع عملیات
        btnStart.setOnClickListener {
            if (AutoClickService.instance == null) {
                Toast.makeText(this, "ابتدا دسترسی کلیک خودکار را فعال کنید", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }
            if (isClicking) return@setOnClickListener

            isClicking = true
            btnStart.text = "در حال اجرا..."
            btnStart.isEnabled = false

            coroutineScope.launch(Dispatchers.Default) {
                val interval = etInterval.text.toString().toLongOrNull() ?: 334L
                val h = etHour.text.toString().toIntOrNull() ?: 0
                val m = etMin.text.toString().toIntOrNull() ?: 0
                val s = etSec.text.toString().toIntOrNull() ?: 0
                val ms = etMs.text.toString().toIntOrNull() ?: 0

                val targetTimeStr = String.format("%02d:%02d:%02d.%03d", h, m, s, ms)
                val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

                // انتظار برای زمان شروع
                while (isClicking) {
                    val currentTime = System.currentTimeMillis() + timeOffset
                    val currentStr = sdf.format(Date(currentTime))
                    if (currentStr >= targetTimeStr) {
                        break
                    }
                    delay(1) // دقت 1 میلی ثانیه
                }

                if (!isClicking) return@launch

                // حلقه کلیک (بی‌نهایت تا زمانی که دکمه توقف زده شود)
                while (isClicking) {
                    AutoClickService.instance?.performClick(targetX, targetY)
                    delay(interval) // فاصله بین کلیک‌ها
                }

                withContext(Dispatchers.Main) {
                    btnStart.text = "شروع عملیات"
                    btnStart.isEnabled = true
                }
            }
        }

        // دکمه توقف
        btnStop.setOnClickListener {
            isClicking = false
            btnStart.text = "شروع عملیات"
            btnStart.isEnabled = true
            Toast.makeText(this, "عملیات متوقف شد", Toast.LENGTH_SHORT).show()
        }
    }

    // تابع ساخت لایه شفاف برای انتخاب مختصات
    private fun showOverlayToSelectTarget(tvTarget: TextView) {
        if (overlayView != null) return
        
        Toast.makeText(this, "روی نقطه مورد نظر در هر جای صفحه کلیک کنید", Toast.LENGTH_LONG).show()
        this.moveTaskToBack(true) // برنامه را به پس‌زمینه می‌فرستد

        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        overlayView = View(this)
        
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        
        overlayView?.setBackgroundColor(android.graphics.Color.argb(50, 0, 0, 0)) // کمی تاریک می‌کند تا معلوم باشد

        overlayView?.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                targetX = event.rawX
                targetY = event.rawY
                
                tvTarget.text = "هدف: X=${targetX.toInt()}, Y=${targetY.toInt()}"
                
                // حذف لایه شفاف
                windowManager.removeView(overlayView)
                overlayView = null
                
                // بازگرداندن برنامه به جلو
                val intent = Intent(this, MainActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                startActivity(intent)
                
                Toast.makeText(this, "مختصات ثبت شد", Toast.LENGTH_SHORT).show()
                true
            } else {
                true
            }
        }

        windowManager.addView(overlayView, params)
    }

    private fun getNtpTime(server: String): Long {
        val socket = DatagramSocket()
        socket.soTimeout = 5000
        val address = InetAddress.getByName(server)
        val buffer = ByteArray(48)
        buffer[0] = 0x1B.toByte()
        val packet = DatagramPacket(buffer, buffer.size, address, 123)
        socket.send(packet)
        socket.receive(packet)
        socket.close()
        val time = (buffer[40].toLong() and 0xFF) shl 24 or
                (buffer[41].toLong() and 0xFF) shl 16 or
                (buffer[42].toLong() and 0xFF) shl 8 or
                (buffer[43].toLong() and 0xFF)
        return (time - 2208988800L) * 1000
    }
}
