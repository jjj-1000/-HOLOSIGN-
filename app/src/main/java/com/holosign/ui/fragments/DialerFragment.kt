package com.holosign.ui.fragments

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.holosign.databinding.FragmentDialerBinding
import com.holosign.db.DatabaseManager
import com.holosign.model.Call
import com.holosign.ui.CallActivity
import kotlinx.coroutines.launch

class DialerFragment : Fragment() {

    private var _binding: FragmentDialerBinding? = null
    private val binding get() = _binding!!

    private val auth = FirebaseAuth.getInstance()
    private val dbManager = DatabaseManager()

    companion object {
        private const val TAG = "DialerFragment"
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDialerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadUserProfile()

        // Initial mode state
        val prefs = requireContext().getSharedPreferences("HoloSign", 0)
        val isDeafModeOn = prefs.getBoolean("DEAF_MODE", false)
        binding.switchMode.isChecked = isDeafModeOn
        binding.tvModeLabel.text = if (isDeafModeOn) "Hard Of Hearing Mode" else "Normal Mode"

        binding.switchMode.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("DEAF_MODE", isChecked).apply()
            binding.tvModeLabel.text = if (isChecked) "Hard Of Hearing Mode" else "Normal Mode"
            val modeText = if (isChecked) "Hard Of Hearing Mode ON" else "Normal Mode"
            Toast.makeText(context, modeText, Toast.LENGTH_SHORT).show()
        }

        binding.btnCall.setOnClickListener {
            val phone = binding.etDialPhone.text.toString().trim()
            if (phone.isEmpty()) {
                Toast.makeText(context, "Enter a phone number", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            initiateCall(phone)
        }

    }

    private fun loadUserProfile() {
        val currentUser = auth.currentUser
        if (currentUser == null) {
            binding.tvPhone.text = "Not signed in"
            return
        }
        val uid = currentUser.uid

        lifecycleScope.launch {
            try {
                val profile = dbManager.getUserProfile(uid)
                val phone = profile?.phone

                if (!phone.isNullOrEmpty()) {
                    binding.tvPhone.text = phone
                    dbManager.updateStatus(uid, "online")
                    // Ensure phone→UID mapping is reliable
                    dbManager.repairPhoneMapping(uid, phone)
                } else {
                    // Profile exists but phone field is missing — use email as fallback
                    val fallback = currentUser.email ?: uid
                    Log.w(TAG, "Phone field is empty or profile not found, falling back to: $fallback")
                    binding.tvPhone.text = fallback
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load profile", e)
                binding.tvPhone.text = "Error loading ID"
                binding.tvPhone.setOnClickListener {
                    binding.tvPhone.text = "Loading..."
                    binding.tvPhone.setOnClickListener(null)
                    loadUserProfile()
                }
            }
        }
    }

    private fun initiateCall(phone: String) {
        binding.btnCall.isEnabled = false

        lifecycleScope.launch {
            try {
                val targetUid = dbManager.getUidByPhone(phone)
                val currentUser = auth.currentUser

                if (targetUid == null) {
                    Toast.makeText(context, "User not found", Toast.LENGTH_SHORT).show()
                    binding.btnCall.isEnabled = true
                    return@launch
                }

                if (currentUser == null) {
                    binding.btnCall.isEnabled = true
                    return@launch
                }

                val callRef = FirebaseDatabase.getInstance().reference.child("calls").push()
                val callId = callRef.key ?: run {
                    binding.btnCall.isEnabled = true
                    return@launch
                }

                val prefs = requireContext().getSharedPreferences("HoloSign", 0)
                val isDeafMode = prefs.getBoolean("DEAF_MODE", false)

                val call = Call(
                    callId = callId,
                    caller = currentUser.uid,
                    callee = targetUid,
                    status = "ringing",
                    timestamp = System.currentTimeMillis(),
                    callerIsDeaf = isDeafMode
                )

                callRef.setValue(call).addOnSuccessListener {
                    val intent = Intent(requireContext(), CallActivity::class.java).apply {
                        putExtra("CALL_ID", callId)
                        putExtra("TARGET_UID", targetUid)
                        putExtra("IS_CALLER", true)
                        putExtra("START_TIME", System.currentTimeMillis())
                    }
                    startActivity(intent)
                    binding.btnCall.isEnabled = true
                }.addOnFailureListener { e ->
                    Toast.makeText(context, "Call failed: ${e.message}", Toast.LENGTH_LONG).show()
                    binding.btnCall.isEnabled = true
                }
            } catch (e: Exception) {
                Log.e(TAG, "initiateCall failed", e)
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                binding.btnCall.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
