package com.holosign.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.holosign.databinding.ActivityRegistrationBinding
import com.holosign.model.User
import kotlinx.coroutines.launch

class RegistrationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegistrationBinding
    private val auth = FirebaseAuth.getInstance()

    companion object {
        private const val TAG = "RegistrationActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegistrationBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnSavePhone.setOnClickListener {
            val name = binding.etName.text.toString().trim()
            val phone = binding.etPhone.text.toString().trim()
            val currentUser = auth.currentUser

            // STEP 1 — Temporary Firebase Test Write
            FirebaseDatabase.getInstance("https://holosign1-default-rtdb.asia-southeast1.firebasedatabase.app").reference
                .child("test_connection")
                .setValue("Hello Firebase")
                .addOnSuccessListener {
                    Log.d("TEST_DEBUG", "Test write SUCCESS")
                    Toast.makeText(this, "Test write SUCCESS", Toast.LENGTH_SHORT).show()
                }
                .addOnFailureListener { e ->
                    Log.e("TEST_DEBUG", "Test write FAILED", e)
                    Toast.makeText(this, "Test write FAILED: ${e.message}", Toast.LENGTH_LONG).show()
                }

            when {
                currentUser == null -> {
                    Log.e(TAG, "currentUser is null — session expired")
                    Toast.makeText(
                        this,
                        "Session expired. Please login again.",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(Intent(this, SignInActivity::class.java))
                    finish()
                }

                name.isEmpty() -> {
                    Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show()
                }

                phone.isEmpty() -> {
                    Toast.makeText(
                        this,
                        "Please enter a valid phone number",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                else -> {
                    binding.btnSavePhone.isEnabled = false
                    binding.btnSavePhone.text = "Saving..."
                    val uid = currentUser.uid

                    val userProfile = User(
                        uid = uid,
                        name = name,
                        email = currentUser.email ?: "",
                        phone = phone,
                        status = "online"
                    )

                    val dbUrl = "https://holosign1-default-rtdb.asia-southeast1.firebasedatabase.app"
                    Log.d("REGISTER_DEBUG", "Attempting to save user under UID: $uid")
                    Log.d("REGISTER_DEBUG", "Database URL: $dbUrl")

                    // STEP 5 — Correct UID-based structure
                    FirebaseDatabase.getInstance(dbUrl).reference
                        .child("users")
                        .child(uid)
                        .setValue(userProfile)
                        .addOnSuccessListener {
                            Log.d("REGISTER_DEBUG", "User saved under UID: $uid")
                            
                            // Save phone-to-UID mapping
                            val dbManager = com.holosign.db.DatabaseManager()
                            lifecycleScope.launch {
                                dbManager.repairPhoneMapping(uid, phone)
                                Log.d("REGISTER_DEBUG", "Phone mapping repaired for: $phone")
                                Toast.makeText(this@RegistrationActivity, "Registration successful", Toast.LENGTH_SHORT).show()
                                startActivity(Intent(this@RegistrationActivity, HomeActivity::class.java))
                                finish()
                            }
                        }
                        .addOnFailureListener { e ->
                            Log.e("REGISTER_DEBUG", "Save failed", e)
                            Toast.makeText(this, "Error saving profile: ${e.message}", Toast.LENGTH_LONG).show()
                            binding.btnSavePhone.isEnabled = true
                            binding.btnSavePhone.text = "Complete Setup"
                        }
                }
            }
        }
    }
}