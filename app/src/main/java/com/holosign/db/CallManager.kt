package com.holosign.db

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.holosign.model.Call

class CallManager {

    private val db = FirebaseDatabase.getInstance().getReference("calls")
    private val phoneToUid = FirebaseDatabase.getInstance().getReference("phoneToUid")

    companion object {
        private const val TAG = "CallManager"
    }

    // ── Lookup ───────────────────────────────────────────────────────────────

    fun findUidByPhone(phone: String, onResult: (String?) -> Unit) {
        val key = DatabaseManager.sanitizePhoneKey(phone)
        Log.d(TAG, "findUidByPhone: phone=$phone, key=$key")
        phoneToUid.child(key).get()
            .addOnSuccessListener { snapshot ->
                val uid = snapshot.getValue(String::class.java)
                Log.d(TAG, "findUidByPhone result: uid=$uid")
                onResult(uid)
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "findUidByPhone failed", e)
                onResult(null)
            }
    }

    // ── Outgoing call ────────────────────────────────────────────────────────

    fun makeCall(callerUid: String, calleeUid: String, onSuccess: (String) -> Unit, onFailure: (Exception) -> Unit = {}) {
        val callId = db.push().key
        if (callId == null) {
            Log.e(TAG, "makeCall: push().key returned null")
            onFailure(Exception("Failed to generate call ID"))
            return
        }
        val call = Call(
            callId    = callId,
            caller    = callerUid,
            callee    = calleeUid,
            status    = "ringing",
            timestamp = System.currentTimeMillis()
        )
        Log.d(TAG, "makeCall: creating call $callId ($callerUid → $calleeUid)")
        db.child(callId).setValue(call)
            .addOnSuccessListener {
                Log.d(TAG, "makeCall: success $callId")
                onSuccess(callId)
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "makeCall: failed", e)
                onFailure(e)
            }
    }

    // ── Incoming call listener ───────────────────────────────────────────────

    fun startListening(myUid: String, onIncomingCall: (Call) -> Unit): com.google.firebase.database.ChildEventListener {
        Log.d(TAG, "startListening for calls to uid=$myUid")
        val notifiedCalls = mutableSetOf<String>()

        val listener = object : com.google.firebase.database.ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                checkCall(snapshot, notifiedCalls, onIncomingCall)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                checkCall(snapshot, notifiedCalls, onIncomingCall)
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "startListening cancelled: ${error.message}")
            }
        }
        db.orderByChild("callee").equalTo(myUid).limitToLast(5)
            .addChildEventListener(listener)
        return listener
    }

    private fun checkCall(
        snapshot: DataSnapshot,
        notifiedCalls: MutableSet<String>,
        onIncomingCall: (Call) -> Unit
    ) {
        val call = snapshot.getValue(Call::class.java) ?: return
        if (call.status == "ringing" && call.callId !in notifiedCalls) {
            notifiedCalls.add(call.callId)
            Log.d(TAG, "Incoming call detected: ${call.callId}")
            onIncomingCall(call)
        }
    }

    fun stopListening(listener: com.google.firebase.database.ChildEventListener) {
        db.removeEventListener(listener)
    }

    // ── Status updates ───────────────────────────────────────────────────────

    fun updateStatus(
        callId: String,
        status: String,
        onSuccess: () -> Unit = {},
        onFailure: (Exception) -> Unit = {}
    ) {
        Log.d(TAG, "updateStatus: $callId → $status")
        db.child(callId).child("status").setValue(status)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    // ── Listeners for active call ────────────────────────────────────────────

    fun listenToCallStatus(callId: String, onStatusChange: (String) -> Unit): ValueEventListener {
        val listener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                s.getValue(String::class.java)?.let { onStatusChange(it) }
            }
            override fun onCancelled(e: DatabaseError) {
                Log.e(TAG, "listenToCallStatus cancelled: ${e.message}")
            }
        }
        db.child(callId).child("status").addValueEventListener(listener)
        return listener
    }

    fun sendText(callId: String, text: String) {
        db.child(callId).child("text").setValue(text)
    }

    fun sendPartialText(callId: String, text: String) {
        db.child(callId).child("partialText").setValue(text)
    }

    fun listenToText(callId: String, onTextReceived: (String) -> Unit): ValueEventListener {
        val listener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                s.getValue(String::class.java)?.takeIf { it.isNotEmpty() }?.let { onTextReceived(it) }
            }
            override fun onCancelled(e: DatabaseError) {
                Log.e(TAG, "listenToText cancelled: ${e.message}")
            }
        }
        db.child(callId).child("text").addValueEventListener(listener)
        return listener
    }

    fun listenToPartialText(callId: String, onPartialText: (String) -> Unit): ValueEventListener {
        val listener = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                s.getValue(String::class.java)?.let { onPartialText(it) }
            }
            override fun onCancelled(e: DatabaseError) {
                Log.e(TAG, "listenToPartialText cancelled: ${e.message}")
            }
        }
        db.child(callId).child("partialText").addValueEventListener(listener)
        return listener
    }
}
