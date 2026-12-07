package com.example.clickpro

import android.content.Intent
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
    private var targetX = 500f
    private var targetY = 1000f
    private var isClicking = false
    private val coroutineScope = CoroutineScope(Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tvTime = findViewById<TextView>(R.id.tvTime)
        val tvDiff = findViewById<TextView>(R.id.tvDiff)
        val tvTarget = findViewById<TextView>(R.id.tvTarget)
        val btnSync = findViewById<Button>(R.id.btnSync)
        val btnSelectTarget = findViewById<Button>(R.id.btnSelectTarget)
        val btnStart = findViewById<Button>(R.id.btnStart)
        val etInterval = findViewById<EditText>(R.id.etInterval)
        val etHour = findViewById<EditText>(R.id.etHour)
        val etMin = findViewById<EditText>(R.id.etMin)
        val etSec = findViewById<EditText>(R.id.etSec)
        val etMs = findViewById<EditText>(R.id.etMs)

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
                    val ntpTime = getNtpTime()
                    if (ntpTime > 0) {
                        timeOffset = ntpTime - System.currentTimeMillis()
                        withContext(Dispatchers.Main) {
                            tvDiff.text = "اختلاف: $timeOffset میلی‌ثانیه (همگام شد)"
                            tvDiff.setTextColor(android.graphics.Color.GREEN)
                            btnSync.text = "همگام‌سازی مجدد"
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        tvDiff.text = "خطا در همگام‌سازی!"
                        tvDiff.setTextColor(android.graphics.Color.RED)
                        btnSync.text = "همگام‌سازی با ساعت اتمی"
                    }
                }
            }
        }

        btnSelectTarget.setOnClickListener {
            if (AutoClickService.instance == null) {
                Toast.makeText(this, "ابتدا دسترسی کلیک خودکار را فعال کنید", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }
            tvTarget.text = "هدف: X=$targetX, Y=$targetY"
        }

        btnStart.setOnClickListener {
            if (AutoClickService.instance == null) {
                Toast.makeText(this, "ابتدا در تنظیمات گوشی، دسترسی برنامه را فعال کنید", Toast.LENGTH_LONG).show()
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

                while (isClicking) {
                    val currentTime = System.currentTimeMillis() + timeOffset
                    val currentStr = sdf.format(Date(currentTime))
                    if (currentStr >= targetTimeStr) {
                        break
                    }
                    delay(1)
                }

                if (!isClicking) return@launch

                for (i in 1..50) {
                    if (!isClicking) break
                    AutoClickService.instance?.performClick(targetX, targetY)
                    delay(interval)
                }

                withContext(Dispatchers.Main) {
                    isClicking = false
                    btnStart.text = "شروع عملیات"
                    btnStart.isEnabled = true
                }
            }
        }
    }

    private fun getNtpTime(): Long {
        val ntpServer = "pool.ntp.org"
        val socket = DatagramSocket()
        socket.soTimeout = 5000
        val address = InetAddress.getByName(ntpServer)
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