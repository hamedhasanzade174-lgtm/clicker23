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

        val etHour2 = findViewById<EditText>(R.id.etHour2)
        val etMin2 = findViewById<EditText>(R.id.etMin2)
        val etSec2 = findViewById<EditText>(R.id.etSec2)
        val etMs2 = findViewById<EditText>(R.id.etMs2)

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
            val interval = etInterval.text.toString().toLongOrNull() ?: 330L

            val s1h = etHour1.text.toString().toIntOrNull() ?: 8
            val s1m = etMin1.text.toString().toIntOrNull() ?: 44
            val s1s = etSec1.text.toString().toIntOrNull() ?: 57
            val s1ms = etMs1.text.toString().toIntOrNull() ?: 0
            val start1Str = String.format("%02d:%02d:%02d.%03d", s1h, s1m, s1s, s1ms)

            val s2h = etHour2.text.toString().toIntOrNull() ?: 8
            val s2m = etMin2.text.toString().toIntOrNull() ?: 44
            val s2s = etSec2.text.toString().toIntOrNull() ?: 57
            val s2ms = etMs2.text.toString().toIntOrNull() ?: 200
            val start2Str = String.format("%02d:%02d:%02d.%03d", s2h, s2m, s2s, s2ms)

            val eh = etEndHour.text.toString().toIntOrNull() ?: 8
            val em = etEndMin.text.toString().toIntOrNull() ?: 45
            val es = etEndSec.text.toString().toIntOrNull() ?: 5
            val ems = etEndMs.text.toString().toIntOrNull() ?: 0
            val endStr = String.format("%02d:%02d:%02d.%03d", eh, em, es, ems)

            val prefs = getSharedPreferences("ClickProPrefs", Context.MODE_PRIVATE)
            prefs.edit().apply {
                putLong("interval", interval)
                putString("startTime1", start1Str)
                putString("startTime2", start2Str)
                putString("endTime", endStr)
                putLong("timeOffset", timeOffset)
                apply()
            }
            Toast.makeText(
                this,
                "ذخیره شد:\nشروع۱=$start1Str\nشروع۲=$start2Str\nپایان=$endStr\nفاصله=${interval}ms",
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
