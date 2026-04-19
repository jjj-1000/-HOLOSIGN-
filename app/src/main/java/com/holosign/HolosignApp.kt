package com.holosign

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.google.firebase.database.FirebaseDatabase

class HolosignApp : Application() {

    companion object {
        const val CALL_CHANNEL_ID   = "incoming_call_channel"
        const val STATUS_CHANNEL_ID = "service_status_channel"
        private const val TAG = "HolosignApp"
    }

    override fun onCreate() {
        super.onCreate()

        // ✅ Initialize Firebase Persistence FIRST thing before any instance is retrieved
        try {
            val db = FirebaseDatabase.getInstance()
            db.setPersistenceEnabled(true)
            Log.d(TAG, "Firebase Persistence enabled successfully")
        } catch (e: Exception) {
            Log.w(TAG, "Firebase Persistence note: ${e.message}")
        }

        createNotificationChannels()
    }


    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

            // High-priority channel for incoming call heads-up / full-screen
            nm.createNotificationChannel(
                NotificationChannel(
                    CALL_CHANNEL_ID,
                    "Incoming Calls",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Used for incoming Holosign call notifications"
                    setShowBadge(true)
                }
            )

            // Low-priority channel for the persistent service notification
            nm.createNotificationChannel(
                NotificationChannel(
                    STATUS_CHANNEL_ID,
                    "Service Status",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows that Holosign is actively listening for calls"
                }
            )
        }
    }
}
