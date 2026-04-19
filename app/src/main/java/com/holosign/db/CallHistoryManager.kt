package com.holosign.db

import com.google.firebase.database.FirebaseDatabase
import com.holosign.model.CallHistory
import kotlinx.coroutines.tasks.await

class CallHistoryManager {
    private val db = FirebaseDatabase.getInstance().reference

    suspend fun addCallRecord(userId: String, record: CallHistory) {
        val key = db.child("user_history").child(userId).push().key ?: return
        val recordWithId = record.copy(id = key)
        db.child("user_history").child(userId).child(key).setValue(recordWithId).await()
    }

    suspend fun getCallHistory(userId: String): List<CallHistory> {
        val snapshot = db.child("user_history").child(userId).get().await()
        val history = mutableListOf<CallHistory>()
        for (child in snapshot.children) {
            child.getValue(CallHistory::class.java)?.let { history.add(it) }
        }
        return history.sortedByDescending { it.timestamp }
    }
}
