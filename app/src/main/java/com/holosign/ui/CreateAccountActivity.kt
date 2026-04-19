package com.holosign.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.holosign.databinding.ActivityCreateAccountBinding
import com.holosign.model.User
import kotlinx.coroutines.launch

class CreateAccountActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCreateAccountBinding
    private val auth = FirebaseAuth.getInstance()

    companion object {
        private const val TAG = "CreateAccountActivity"
        private const val DB_URL = "https://holosign1-default-rtdb.asia-southeast1.firebasedatabase.app"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCreateAccountBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Back button
        binding.btnBack.setOnClickListener {
            finish()
        }

        // Sign Up button
        binding.btnSignUp.setOnClickListener {
            val fullName = binding.etFullName.text.toString().trim()
            val email = binding.etEmail.text.toString().trim()
            val mobile = binding.etMobile.text.toString().trim()
            val password = binding.etPassword.text.toString()
            val confirmPassword = binding.etConfirmPassword.text.toString()

            // Validation
            when {
                fullName.isEmpty() -> {
                    Toast.makeText(this, "Please enter your full name", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                email.isEmpty() -> {
                    Toast.makeText(this, "Please enter your email", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                mobile.isEmpty() -> {
                    Toast.makeText(this, "Please enter your mobile number", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                password.isEmpty() -> {
                    Toast.makeText(this, "Please enter a password", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                password.length < 6 -> {
                    Toast.makeText(this, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                password != confirmPassword -> {
                    Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
            }

            setLoading(true)

            auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener {
                    val currentUser = auth.currentUser
                    if (currentUser == null) {
                        Log.e(TAG, "currentUser is null after creation")
                        Toast.makeText(this, "Account created but session error. Please sign in.", Toast.LENGTH_LONG).show()
                        startActivity(Intent(this, SignInActivity::class.java))
                        finish()
                        return@addOnSuccessListener
                    }

                    val uid = currentUser.uid
                    Log.d(TAG, "Account created, saving profile for UID: $uid")

                    val userProfile = User(
                        uid = uid,
                        name = fullName,
                        email = email,
                        phone = mobile,
                        status = "online"
                    )

                    // Save user profile to Realtime Database
                    FirebaseDatabase.getInstance(DB_URL).reference
                        .child("users")
                        .child(uid)
                        .setValue(userProfile)
                        .addOnSuccessListener {
                            Log.d(TAG, "User profile saved successfully")

                            // Save phone-to-UID mapping
                            val dbManager = com.holosign.db.DatabaseManager()
                            lifecycleScope.launch {
                                dbManager.repairPhoneMapping(uid, mobile)
                                Log.d(TAG, "Phone mapping saved for: $mobile")
                                Toast.makeText(this@CreateAccountActivity, "Account created successfully!", Toast.LENGTH_SHORT).show()
                                startActivity(Intent(this@CreateAccountActivity, HomeActivity::class.java))
                                finishAffinity()
                            }
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Failed to save profile", e)
                            Toast.makeText(this, "Error saving profile: ${e.message}", Toast.LENGTH_LONG).show()
                            setLoading(false)
                        }
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Account creation failed", e)
                    Toast.makeText(this, "Registration failed: ${e.message}", Toast.LENGTH_LONG).show()
                    setLoading(false)
                }
        }

        // Navigate to Sign In
        binding.tvGoToSignIn.setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
            finish()
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.btnSignUp.isClickable = !loading
        binding.tvSignUpBtn.text = if (loading) "Creating account..." else "Sign Up"
    }
}
