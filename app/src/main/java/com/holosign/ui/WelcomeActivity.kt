package com.holosign.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.holosign.databinding.ActivityWelcomeBinding

class WelcomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityWelcomeBinding
    private val auth = FirebaseAuth.getInstance()

    companion object {
        private const val TAG = "WelcomeActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityWelcomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // If user is already authenticated, skip to Home
        if (auth.currentUser != null) {
            Log.d(TAG, "User already logged in, navigating to HomeActivity")
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
            return
        }

        binding.btnSignIn.setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
        }

        binding.btnCreateAccount.setOnClickListener {
            startActivity(Intent(this, CreateAccountActivity::class.java))
        }

        binding.btnGoogle.setOnClickListener {
            // Placeholder — navigate to sign in for now
            startActivity(Intent(this, SignInActivity::class.java))
        }

        binding.btnEmail.setOnClickListener {
            startActivity(Intent(this, SignInActivity::class.java))
        }
    }
}
