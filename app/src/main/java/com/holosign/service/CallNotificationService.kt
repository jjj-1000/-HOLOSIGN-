package com.holosign.service

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.holosign.HolosignApp
import com.holosign.R
import com.holosign.model.Call
import com.holosign.ui.IncomingCallActivity

class CallNotificationService : Service() {

    private val auth = FirebaseAuth.getInstance()
    private var childListener: ChildEventListener? = null

    // Track which calls we've already notified about to prevent duplicates
    private val notifiedCallIds = mutableSetOf<String>()

    companion object {
        private const val TAG = "CallNotifService"
        const val PERSISTENT_NOTIFICATION_ID    = 101
        const val INCOMING_CALL_NOTIFICATION_ID = 202
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // ✅ Post the persistent foreground notification IMMEDIATELY (req for Android 14)
        val notification = NotificationCompat.Builder(this, HolosignApp.STATUS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Holosign is Active")
            .setContentText("Listening for incoming calls…")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this, PERSISTENT_NOTIFICATION_ID, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                )
            } else {
                startForeground(PERSISTENT_NOTIFICATION_ID, notification)
            }
            Log.d(TAG, "Service successfully transitioned to foreground")
        } catch (e: Exception) {
            Log.e(TAG, "CRITICAL: Foreground transition failed: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        val uid = auth.currentUser?.uid
        if (uid != null) {
            Log.d(TAG, "Starting call listener for uid=$uid")
            startListeningForCalls(uid)
        } else {
            Log.w(TAG, "No user logged in, stopping service")
            stopSelf()
        }

        return START_STICKY
    }

    /**
     * Uses ChildEventListener instead of ValueEventListener so we only get
     * notified about NEW or CHANGED calls, not the entire list every time.
     */
    private fun startListeningForCalls(myUid: String) {
        childListener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                handleCallSnapshot(snapshot)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                handleCallSnapshot(snapshot)
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Call listener cancelled: ${error.message}")
            }
        }

        FirebaseDatabase.getInstance().reference
            .child("calls")
            .orderByChild("callee")
            .equalTo(myUid)
            .addChildEventListener(childListener!!)
    }

    private fun handleCallSnapshot(snapshot: DataSnapshot) {
        val call = snapshot.getValue(Call::class.java) ?: return
        if (call.status == "ringing" && call.callId !in notifiedCallIds) {
            notifiedCallIds.add(call.callId)
            Log.d(TAG, "Incoming call detected: callId=${call.callId}, caller=${call.caller}")
            // Fetch caller name then show notification
            fetchCallerNameThenNotify(call)
        }
    }

    private fun fetchCallerNameThenNotify(call: Call) {
        if (call.caller.isEmpty()) {
            showIncomingCallNotification(call, "Unknown Caller")
            return
        }
        FirebaseDatabase.getInstance().reference
            .child("users").child(call.caller).get()
            .addOnSuccessListener { snapshot ->
                val name = snapshot.child("name").getValue(String::class.java)
                    ?: snapshot.child("phone").getValue(String::class.java)
                    ?: call.caller
                showIncomingCallNotification(call, name)
            }
            .addOnFailureListener {
                showIncomingCallNotification(call, call.caller)
            }
    }

    private fun showIncomingCallNotification(call: Call, callerName: String) {
        val activityIntent = Intent(this, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("CALL_ID",      call.callId)
            putExtra("CALLER_UID",   call.caller)
        }

        // DIRECTLY launch the activity for immediate visibility
        try {
            startActivity(activityIntent)
            Log.d(TAG, "Launched IncomingCallActivity directly")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch activity directly: ${e.message}")
        }

        // ALSO show notification as backup (for lock screen etc.)
        val pendingIntent = PendingIntent.getActivity(
            this,
            call.callId.hashCode(),  // Unique per call
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, HolosignApp.CALL_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Incoming Call")
            .setContentText("$callerName is calling…")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(pendingIntent, true)
            .setAutoCancel(true)
            .setOngoing(true)
            .setVibrate(longArrayOf(0, 500, 250, 500, 250, 500))
            .build()

        val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.notify(call.callId.hashCode(), notification)
    }

    override fun onDestroy() {
        childListener?.let {
            FirebaseDatabase.getInstance().reference.child("calls").removeEventListener(it)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
