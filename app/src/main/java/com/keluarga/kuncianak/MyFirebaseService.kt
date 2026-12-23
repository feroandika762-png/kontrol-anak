package com.keluarga.kuncianak

import android.content.Intent
import android.os.Build
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class MyFirebaseService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val perintah = message.data["perintah"] ?: return
        val serviceIntent = Intent(this, LockService::class.java)

        when (perintah) {
            "KUNCI" -> {
                serviceIntent.action = "ACTION_LOCK"
                startLockService(serviceIntent)
            }
            "BUKA" -> {
                serviceIntent.action = "ACTION_UNLOCK"
                startLockService(serviceIntent)
            }
            "GANTI_PIN" -> {
                val pinBaru = message.data["pin_baru"] ?: return
                serviceIntent.action = "ACTION_CHANGE_PIN"
                serviceIntent.putExtra("pin_baru", pinBaru)
                startLockService(serviceIntent)
            }
        }
    }

    private fun startLockService(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}
