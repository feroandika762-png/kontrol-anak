package com.keluarga.kuncianak

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat

class LockService : Service() {
    private var windowManager: WindowManager? = null
    private var lockView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        when (intent?.action) {
            "ACTION_LOCK" -> showLockScreen()
            "ACTION_UNLOCK" -> removeLockScreen()
            "ACTION_CHANGE_PIN" -> {
                val pinBaru = intent.getStringExtra("pin_baru")
                if (!pinBaru.isNullOrEmpty() && pinBaru.length == 6) {
                    val prefs = getSharedPreferences("KunciPrefs", Context.MODE_PRIVATE)
                    prefs.edit().putString("pin_darurat", pinBaru).apply()
                }
            }
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val channelId = "kontrol_keluarga_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Layanan Perlindungan Keluarga",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Kontrol Keluarga Aktif")
            .setContentText("Terhubung dengan perangkat orang tua")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    private fun getSavedPin(): String {
        val prefs = getSharedPreferences("KunciPrefs", Context.MODE_PRIVATE)
        return prefs.getString("pin_darurat", "123456") ?: "123456"
    }

    private fun buatBgMembulat(warnaHex: String, radius: Float, strokeWarna: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(warnaHex))
            cornerRadius = radius
            if (strokeWarna != null) {
                setStroke(3, Color.parseColor(strokeWarna))
            }
        }
    }

    private fun showLockScreen() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KunciAnak:LockWake")
        wl.acquire(5000L)

        if (lockView != null) return

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(56, 56, 56, 56)
        }

        val cardLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = buatBgMembulat("#1E293B", 48f, "#334155")
            setPadding(64, 72, 64, 72)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val iconLock = TextView(this).apply {
            text = "🔒"
            textSize = 54f
            gravity = Gravity.CENTER
        }

        val title = TextView(this).apply {
            text = "Perangkat Dikunci"
            setTextColor(Color.WHITE)
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 12)
        }

        val subtitle = TextView(this).apply {
            text = "Waktunya istirahat, belajar, atau berkumpul bersama keluarga.\nPerangkat akan dibuka kembali oleh Orang Tua."
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 48)
        }

        val pinInput = EditText(this).apply {
            hint = "Masukkan 6 Digit PIN Darurat"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 18f
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(6))
            gravity = Gravity.CENTER
            background = buatBgMembulat("#0F172A", 28f, "#475569")
            setPadding(36, 32, 36, 32)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 32
            }
        }

        val unlockBtn = Button(this).apply {
            text = "BUKA KUNCI MANUAL"
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            background = buatBgMembulat("#3B82F6", 28f)
            setPadding(36, 32, 36, 32)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                if (pinInput.text.toString() == getSavedPin()) {
                    removeLockScreen()
                } else {
                    Toast.makeText(this@LockService, "❌ PIN Darurat Salah!", Toast.LENGTH_SHORT).show()
                }
            }
        }

        cardLayout.addView(iconLock)
        cardLayout.addView(title)
        cardLayout.addView(subtitle)
        cardLayout.addView(pinInput)
        cardLayout.addView(unlockBtn)
        rootLayout.addView(cardLayout)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.TRANSLUCENT
        )

        lockView = rootLayout
        windowManager?.addView(lockView, params)
    }

    private fun removeLockScreen() {
        if (lockView != null) {
            windowManager?.removeView(lockView)
            lockView = null
        }
    }
}
