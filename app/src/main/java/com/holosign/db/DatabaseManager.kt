package com.holosign.db

import android.util.Log
import com.google.firebase.database.FirebaseDatabase
import com.holosign.model.User
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class DatabaseManager {

    private val database by lazy { FirebaseDatabase.getInstance().reference }

    companion object {
        private const val TAG = "DatabaseManager"

        /**
         * Firebase keys cannot contain: . # $ [ ]
         * Phone numbers may contain + or spaces, so we replace them.
         */
        fun sanitizePhoneKey(phone: String): String =
            phone.replace(Regex("[.#\$\\[\\]+\\s]"), "_")
    }

    suspend fun saveUserProfile(user: User) {
        val uid = user.uid
            ?: throw IllegalArgumentException("User UID cannot be null")

        Log.d(TAG, "Attempting to save user profile for uid=$uid")
        try {
            database.child("users")
                .child(uid)
                .setValue(user)
                .await() // Ensure we wait for the write to finish
            Log.d(TAG, "saveUserProfile SUCCESS for uid=$uid")
        } catch (e: Exception) {
            Log.e(TAG, "saveUserProfile FAILED for uid=$uid", e)
            throw e
        }
    }

    /**
     * Ensures the phoneToUid mapping is correct for both sanitized
     * and raw keys. Call this on every profile load to self-heal.
     */
    suspend fun repairPhoneMapping(uid: String, phone: String) {
        val phoneKey = sanitizePhoneKey(phone)
        Log.d(TAG, "Repairing phone mapping: uid=$uid, phone=$phone, key=$phoneKey")
        try {
            database.child("phoneToUid").child(phoneKey).setValue(uid).await()
            // Also store raw phone mapping (best-effort)
            if (phoneKey != phone) {
                database.child("phoneToUid").child(phone).setValue(uid)
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Could not store raw phone key (expected if phone has illegal chars): ${e.message}")
                    }
            }
        } catch (e: Exception) {
            Log.e(TAG, "repairPhoneMapping failed", e)
        }
    }

    suspend fun getUidByPhone(phone: String): String? {
        val phoneKey = sanitizePhoneKey(phone)
        Log.d(TAG, "Looking up uid for phone=$phone, phoneKey=$phoneKey")

        return try {
            // Try sanitized key first
            var snapshot = database.child("phoneToUid").child(phoneKey).get().await()
            var uid = snapshot.getValue(String::class.java)

            // Fall back to raw phone (handles profiles saved before sanitization was added)
            if (uid == null && phoneKey != phone) {
                Log.d(TAG, "Sanitized key miss — trying raw phone key=$phone")
                snapshot = database.child("phoneToUid").child(phone).get().await()
                uid = snapshot.getValue(String::class.java)
            }

            Log.d(TAG, "Lookup result for $phone: uid=$uid")
            uid
        } catch (e: Exception) {
            Log.e(TAG, "getUidByPhone failed for $phone", e)
            null
        }
    }

    suspend fun getUserProfile(uid: String): User? {
        Log.d(TAG, "Fetching user profile for uid=$uid with 10s timeout")
        return try {
            withTimeoutOrNull(10000) {
                val snapshot = database.child("users")
                    .child(uid)
                    .get()
                    .await()
                
                if (snapshot.exists()) {
                    val user = snapshot.getValue(User::class.java)
                    Log.d(TAG, "Profile fetched successfully for $uid: $user")
                    user
                } else {
                    Log.w(TAG, "No profile found at path: users/$uid")
                    null
                }
            } ?: run {
                Log.e(TAG, "Timeout fetching profile for $uid")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching user profile for uid=$uid", e)
            null
        }
    }

    fun updateStatus(uid: String, status: String) {
        Log.d(TAG, "Updating status for uid=$uid to $status")
        database.child("users").child(uid).child("status").setValue(status)
            .addOnSuccessListener { Log.d(TAG, "Status updated to $status") }
            .addOnFailureListener { e -> Log.e(TAG, "Status update failed", e) }
    }

    fun updateProfileName(uid: String, name: String, onComplete: (Boolean) -> Unit) {
        Log.d(TAG, "Updating name for uid=$uid to $name")
        database.child("users").child(uid).child("name").setValue(name)
            .addOnSuccessListener { 
                Log.d(TAG, "Name updated successfully")
                onComplete(true)
            }
            .addOnFailureListener { e -> 
                Log.e(TAG, "Name update failed", e)
                onComplete(false)
            }
    }
}
