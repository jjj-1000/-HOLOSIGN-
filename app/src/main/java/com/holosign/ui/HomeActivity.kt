package com.holosign.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.holosign.R
import com.holosign.databinding.ActivityHomeBinding
import com.holosign.model.Call
import com.holosign.service.CallNotificationService
import com.holosign.ui.fragments.CallHistoryFragment
import com.holosign.ui.fragments.ContactsFragment
import com.holosign.ui.fragments.DialerFragment
import com.holosign.ui.fragments.SettingsFragment

class HomeActivity : androidx.appcompat.app.AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private val auth = FirebaseAuth.getInstance()
    private val handledCallIds = mutableSetOf<String>()

    companion object {
        private const val TAG = "HomeActivity"
        private const val PERMISSION_REQUEST_CODE = 456
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val currentUser = auth.currentUser
        if (currentUser == null) {
            Log.e(TAG, "No authenticated user — redirecting to SignInActivity")
            startActivity(Intent(this, SignInActivity::class.java))
            finish()
            return
        }

        // Start background notification service if permissions granted
        checkPermissionAndStartService()

        // Set default fragment
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, DialerFragment())
                .commit()
        }

        // Bottom navigation
        binding.bottomNav.setOnItemSelectedListener { item ->
            val currentFragment = supportFragmentManager.findFragmentById(R.id.fragmentContainer)
            
            val isSameFragment = when (item.itemId) {
                R.id.nav_dialer   -> currentFragment is DialerFragment
                R.id.nav_contacts -> currentFragment is ContactsFragment
                R.id.nav_history  -> currentFragment is CallHistoryFragment
                R.id.nav_settings -> currentFragment is SettingsFragment
                else              -> false
            }

            if (!isSameFragment) {
                val fragment = when (item.itemId) {
                    R.id.nav_dialer   -> DialerFragment()
                    R.id.nav_contacts -> ContactsFragment()
                    R.id.nav_history  -> CallHistoryFragment()
                    R.id.nav_settings -> SettingsFragment()
                    else              -> DialerFragment()
                }
                supportFragmentManager.beginTransaction()
                    .replace(R.id.fragmentContainer, fragment)
                    .commit()
            }
            true
        }

        // Listen for incoming calls (foreground path)
        startListeningForCalls(currentUser.uid)
    }

    private fun startListeningForCalls(uid: String) {
        val childListener = object : ChildEventListener {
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
            .equalTo(uid)
            .addChildEventListener(childListener)
    }

    private fun checkPermissionAndStartService() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.d(TAG, "Requesting RECORD_AUDIO permission for background service")
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION_REQUEST_CODE)
        } else {
            startBackgroundService()
        }
    }

    private fun startBackgroundService() {
        val serviceIntent = Intent(this, CallNotificationService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            Log.d(TAG, "CallNotificationService started successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start CallNotificationService: ${e.message}")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "RECORD_AUDIO permission granted — starting service")
                startBackgroundService()
            } else {
                Log.w(TAG, "RECORD_AUDIO permission denied — foreground service won't start properly")
                Toast.makeText(this, "Audio permission needed for incoming calls", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun handleCallSnapshot(snapshot: DataSnapshot) {
        val call = snapshot.getValue(Call::class.java) ?: return
        if (call.status == "ringing" && call.callId !in handledCallIds) {
            handledCallIds.add(call.callId)
            Log.d(TAG, "Incoming call from: ${call.caller}, callId: ${call.callId}")
            val intent = Intent(this, IncomingCallActivity::class.java)
            intent.putExtra("CALL_ID", call.callId)
            intent.putExtra("CALLER_UID", call.caller)
            startActivity(intent)
        }
    }
}
