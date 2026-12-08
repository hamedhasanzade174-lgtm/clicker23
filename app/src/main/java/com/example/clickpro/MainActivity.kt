package com.example.clickpro

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val btnSync = findViewById<Button>(R.id.btnSync)
        val btnSelectTarget = findViewById<Button>(R.id.btnSelectTarget)
        val btnStart = findViewById<Button>(R.id.btnStart)
        val btnStop = findViewById<Button>(R.id.btnStop)

        // تغییر نام دکمه‌ها برای این نسخه
        btnSelectTarget.text = "نمایش کادر شناور (Floating Panel)"
        btnStart.visibility = android.view.View.GONE
        btnStop.visibility = android.view.View.GONE
        btnSync.visibility = android.view.View.GONE
        
        // دکمه برای باز کردن پنل شناور
        btnSelectTarget.setOnClickListener {
            // ۱. چک کردن دسترسی کلیک خودکار (Accessibility)
            if (AutoClickService.instance == null) {
                Toast.makeText(this, "ابتدا در تنظیمات، دسترسی کلیک خودکار را فعال کنید", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }
            
            // ۲. چک کردن دسترسی نمایش روی برنامه‌های دیگر
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "لطفا دسترسی نمایش روی برنامه‌های دیگر را بدهید", Toast.LENGTH_LONG).show()
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                startActivity(intent)
            } else {
                // استارت سرویس شناور
                startService(Intent(this, FloatingService::class.java))
                Toast.makeText(this, "کادر شناور فعال شد. حالا برنامه کارگزاری را باز کنید", Toast.LENGTH_LONG).show()
                moveTaskToBack(true) // برنامه به پس‌زمینه می‌رود
            }
        }
    }
}
