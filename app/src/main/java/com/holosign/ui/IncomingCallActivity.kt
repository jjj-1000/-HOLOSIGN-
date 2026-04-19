package com.holosign.ui

import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.holosign.databinding.ActivityIncomingCallBinding
import com.holosign.db.CallHistoryManager
import com.holosign.model.CallHistory
import kotlinx.coroutines.launch

class IncomingCallActivity : AppCompatActivity() {

    private lateinit var binding: ActivityIncomingCallBinding
    private val db = FirebaseDatabase.getInstance().reference
    private val auth = FirebaseAuth.getInstance()
    private var callId: String? = null
    private var callerUid: String? = null
    private var callerDisplayName: String = ""
    private var ringtone: Ringtone? = null

    companion object {
        private const val TAG = "IncomingCallActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityIncomingCallBinding.inflate(layoutInflater)
        setContentView(binding.root)

        callId = intent.getStringExtra("CALL_ID")
        callerUid = intent.getStringExtra("CALLER_UID")

        Log.d(TAG, "Incoming call: callId=$callId, callerUid=$callerUid")

        // Fetch caller display name
        val uid = callerUid
        if (!uid.isNullOrEmpty()) {
            db.child("users").child(uid).get().addOnSuccessListener { snapshot ->
                val user = snapshot.getValue(com.holosign.model.User::class.java)
                callerDisplayName = user?.name ?: user?.phone ?: uid
                runOnUiThread {
                    binding.tvCallerId.text = callerDisplayName
                    binding.tvCallerNumber.text = user?.phone?.takeIf { it.isNotBlank() } ?: ""
                    binding.tvCallerNumber.visibility =
                        if (binding.tvCallerNumber.text.isNotEmpty()) View.VISIBLE else View.GONE
                }
            }.addOnFailureListener {
                callerDisplayName = uid
                runOnUiThread { binding.tvCallerId.text = uid }
            }
        } else {
            binding.tvCallerId.text = "Unknown Caller"
        }

        binding.fabAccept.setOnClickListener {
            stopRingtone()
            acceptCall()
        }
        binding.fabReject.setOnClickListener {
            stopRingtone()
            rejectCall()
        }

        playRingtone()
    }

    private fun playRingtone() {
        val prefs = getSharedPreferences("HoloSign", 0)
        val ringtoneUriStr = prefs.getString("RINGTONE_URI", null)
        val ringtoneUri = if (ringtoneUriStr != null) {
            Uri.parse(ringtoneUriStr)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        }

        try {
            ringtone = RingtoneManager.getRingtone(this, ringtoneUri)
            ringtone?.play()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play ringtone", e)
        }
    }

    private fun stopRingtone() {
        ringtone?.stop()
        ringtone = null
    }

    override fun onDestroy() {
        stopRingtone()
        super.onDestroy()
    }

    private fun acceptCall() {
        val id = callId ?: return
        Log.d(TAG, "Accepting call: $id")

        val prefs = getSharedPreferences("HoloSign", 0)
        val isDeafMode = prefs.getBoolean("DEAF_MODE", false)

        val updates = HashMap<String, Any>()
        updates["status"] = "connected"
        updates["calleeIsDeaf"] = isDeafMode

        db.child("calls").child(id).updateChildren(updates)
            .addOnSuccessListener {
                val intent = android.content.Intent(this, CallActivity::class.java)
                intent.putExtra("CALL_ID", id)
                intent.putExtra("TARGET_UID", callerUid)
                intent.putExtra("IS_CALLER", false)
                intent.putExtra("START_TIME", System.currentTimeMillis())
                startActivity(intent)
                finish()
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to accept call", e)
            }
    }

    private fun rejectCall() {
        val id = callId ?: return
        Log.d(TAG, "Rejecting call: $id")

        db.child("calls").child(id).child("status").setValue("ended")
            .addOnSuccessListener {
                // Record missed call in the callee's own history
                val myUid = auth.currentUser?.uid
                if (myUid != null) {
                    val record = CallHistory(
                        otherParty = callerUid ?: "",
                        callerName = callerDisplayName,
                        type = "missed",
                        timestamp = System.currentTimeMillis(),
                        duration = 0L
                    )
                    val mgr = CallHistoryManager()
                    lifecycleScope.launch {
                        try { mgr.addCallRecord(myUid, record) } catch (_: Exception) {}
                    }
                }
                finish()
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to reject call", e)
                finish()
            }
    }
}
