package com.example.clickpro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
    private val coroutineScope = CoroutineScope(Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tvTime = findViewById<TextView>(R.id.tvTime)
        val tvDiff = findViewById<TextView>(R.id.tvDiff)
        val btnSync = findViewById<Button>(R.id.btnSync)
        val btnConfirm = findViewById<Button>(R.id.btnConfirm)
        val btnSelectTarget = findViewById<Button>(R.id.btnSelectTarget)

        val etInterval = findViewById<EditText>(R.id.etInterval)
        val etHour1 = findViewById<EditText>(R.id.etHour1)
        val etMin1 = findViewById<EditText>(R.id.etMin1)
        val etSec1 = findViewById<EditText>(R.id.etSec1)
        val etMs1 = findViewById<EditText>(R.id.etMs1)
        val etEndHour = findViewById<EditText>(R.id.etEndHour)
        val etEndMin = findViewById<EditText>(R.id.etEndMin)
        val etEndSec = findViewById<EditText>(R.id.etEndSec)
        val etEndMs = findViewById<EditText>(R.id.etEndMs)

        coroutineScope.launch {
            while (true) {
                val currentTime = System.currentTimeMillis() + timeOffset
                val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
                tvTime.text = "زمان مرجع: " + sdf.format(Date(currentTime))
                delay(50)
            }
        }

        btnSync.setOnClickListener {
            btnSync.text = "در حال همگام‌سازی..."
            coroutineScope.launch(Dispatchers.IO) {
                try {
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
                        tvDiff.text = "خطا! اینترنت یا VPN را چک کنید"
                        tvDiff.setTextColor(android.graphics.Color.RED)
                        btnSync.text = "همگام‌سازی با ساعت اتمی"
                    }
                }
            }
        }

        btnConfirm.setOnClickListener {
            // اعتبارسنجی: همه فیلدها باید توسط کاربر پر شده باشند
            if (etInterval.text.isNullOrBlank() ||
                etHour1.text.isNullOrBlank() || etMin1.text.isNullOrBlank() ||
                etSec1.text.isNullOrBlank() || etMs1.text.isNullOrBlank() ||
                etEndHour.text.isNullOrBlank() || etEndMin.text.isNullOrBlank() ||
                etEndSec.text.isNullOrBlank() || etEndMs.text.isNullOrBlank()
            ) {
                Toast.makeText(this, "لطفاً همه زمان‌ها و فاصله را وارد کنید", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val interval = etInterval.text.toString().toLongOrNull() ?: 330L

            val s1h = etHour1.text.toString().toIntOrNull() ?: 0
            val s1m = etMin1.text.toString().toIntOrNull() ?: 0
            val s1s = etSec1.text.toString().toIntOrNull() ?: 0
            val s1ms = etMs1.text.toString().toIntOrNull() ?: 0
            val start1Str = String.format("%02d:%02d:%02d.%03d", s1h, s1m, s1s, s1ms)

            val eh = etEndHour.text.toString().toIntOrNull() ?: 0
            val em = etEndMin.text.toString().toIntOrNull() ?: 0
            val es = etEndSec.text.toString().toIntOrNull() ?: 0
            val ems = etEndMs.text.toString().toIntOrNull() ?: 0
            val endStr = String.format("%02d:%02d:%02d.%03d", eh, em, es, ems)

            val prefs = getSharedPreferences("ClickProPrefs", Context.MODE_PRIVATE)
            prefs.edit().apply {
                putLong("interval", interval)
                putString("startTime1", start1Str)
                putString("endTime", endStr)
                putLong("timeOffset", timeOffset)
                apply()
            }
            Toast.makeText(
                this,
                "ذخیره شد:\nشروع=$start1Str\nپایان=$endStr\nفاصله=${interval}ms",
                Toast.LENGTH_LONG
            ).show()
        }

        btnSelectTarget.setOnClickListener {
            if (AutoClickService.instance == null) {
                Toast.makeText(this, "ابتدا دسترسی کلیک خودکار را فعال کنید", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "لطفا دسترسی نمایش روی برنامه‌های دیگر را بدهید", Toast.LENGTH_LONG).show()
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(intent)
                return@setOnClickListener
            }

            startService(Intent(this, FloatingService::class.java))
            Toast.makeText(this, "کادر شناور فعال شد", Toast.LENGTH_LONG).show()
            moveTaskToBack(true)
        }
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
