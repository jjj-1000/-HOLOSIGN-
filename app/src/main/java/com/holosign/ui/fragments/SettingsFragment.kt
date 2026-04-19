package com.holosign.ui.fragments

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.FirebaseAuth
import com.holosign.databinding.FragmentSettingsBinding
import com.holosign.db.DatabaseManager
import com.holosign.ui.SignInActivity
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val auth = FirebaseAuth.getInstance()
    private val dbManager = DatabaseManager()

    companion object {
        private const val TAG = "SettingsFragment"
        private const val REQUEST_CODE_IMAGE_PICK = 1001
        private const val REQUEST_CODE_RINGTONE_PICK = 1002
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadUserProfile()

        // Tap the avatar image → show options (Upload, Change, Remove)
        binding.ivAvatar.setOnClickListener { showPhotoOptionsDialog() }

        // Tap "Edit Display Name" row → show name editor dialog
        binding.itemEditName.setOnClickListener { showEditNameDialog() }

        binding.itemRingtone.setOnClickListener {
            openRingtonePicker()
        }

        binding.itemSignOut.setOnClickListener { signOut() }
    }

    // ── Gallery ───────────────────────────────────────────────────────────────

    private fun showPhotoOptionsDialog() {
        val options = arrayOf("Upload Photo", "Change Photo", "Remove Photo", "Cancel")
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Profile Photo")
            .setItems(options) { dialog, which ->
                when (which) {
                    0, 1 -> openGallery() // Upload or Change
                    2 -> removePhoto()    // Remove
                    3 -> dialog.dismiss() // Cancel
                }
            }
            .show()
    }

    private fun removePhoto() {
        val path = getSavedProfilePhotoPath()
        if (path != null) {
            val file = File(path)
            if (file.exists()) file.delete()
        }
        saveProfilePhotoPath(null)
        binding.ivAvatar.setImageResource(android.R.drawable.ic_menu_gallery)
        Toast.makeText(requireContext(), "Photo removed", Toast.LENGTH_SHORT).show()
    }

    private fun openGallery() {
        val intent = Intent(Intent.ACTION_PICK).apply { type = "image/*" }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_CODE_IMAGE_PICK)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == Activity.RESULT_OK) {
            when (requestCode) {
                REQUEST_CODE_IMAGE_PICK -> {
                    val uri = data?.data ?: return
                    val localPath = copyUriToInternalStorage(uri)
                    if (localPath != null) {
                        saveProfilePhotoPath(localPath)
                        binding.ivAvatar.setImageURI(Uri.fromFile(File(localPath)))
                        Toast.makeText(requireContext(), "Profile photo updated", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(requireContext(), "Failed to save photo", Toast.LENGTH_SHORT).show()
                    }
                }
                REQUEST_CODE_RINGTONE_PICK -> {
                    val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                    saveRingtoneUri(uri)
                    Toast.makeText(requireContext(), "Ringtone updated", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun openRingtonePicker() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Ringtone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            val currentRingtone = getSavedRingtoneUri()
            if (currentRingtone != null) {
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(currentRingtone))
            }
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_CODE_RINGTONE_PICK)
    }

    private fun saveRingtoneUri(uri: Uri?) {
        val prefs = requireContext().getSharedPreferences("HoloSign", Activity.MODE_PRIVATE)
        prefs.edit().putString("RINGTONE_URI", uri?.toString()).apply()
    }

    private fun getSavedRingtoneUri(): String? {
        val prefs = requireContext().getSharedPreferences("HoloSign", Activity.MODE_PRIVATE)
        return prefs.getString("RINGTONE_URI", null)
    }

    private fun saveProfilePhotoPath(path: String?) {
        val prefs = requireContext().getSharedPreferences("HoloSign", Activity.MODE_PRIVATE)
        prefs.edit().putString("PROFILE_PHOTO_PATH", path).apply()
    }

    private fun getSavedProfilePhotoPath(): String? {
        val prefs = requireContext().getSharedPreferences("HoloSign", Activity.MODE_PRIVATE)
        return prefs.getString("PROFILE_PHOTO_PATH", null)
    }

    private fun copyUriToInternalStorage(uri: Uri): String? {
        val context = requireContext()
        val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
        val fileName = "profile_photo.jpg"
        val file = File(context.filesDir, fileName)
        
        return try {
            val outputStream = FileOutputStream(file)
            inputStream?.use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }
            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy image", e)
            null
        }
    }

    // ── Profile ───────────────────────────────────────────────────────────────

    private fun loadUserProfile() {
        val uid = auth.currentUser?.uid ?: return
        binding.tvEmail.text = auth.currentUser?.email ?: "No email"

        // Load profile photo from local storage
        val photoPath = getSavedProfilePhotoPath()
        if (photoPath != null) {
            val file = File(photoPath)
            if (file.exists()) {
                binding.ivAvatar.setImageURI(Uri.fromFile(file))
            }
        }

        lifecycleScope.launch {
            try {
                val profile = dbManager.getUserProfile(uid)
                binding.tvUserName.text = profile?.name ?: "HoloSign User"
            } catch (e: Exception) {
                Log.e(TAG, "Profile load failed", e)
            }
        }
    }

    private fun showEditNameDialog() {
        val uid = auth.currentUser?.uid ?: return
        val editText = android.widget.EditText(requireContext()).apply {
            hint = "Enter new name"
            setText(binding.tvUserName.text)
        }

        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle("Edit Display Name")
            .setView(editText)
            .setPositiveButton("Save") { _, _ ->
                val newName = editText.text.toString().trim()
                if (newName.isNotEmpty()) updateName(uid, newName)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateName(uid: String, name: String) {
        dbManager.updateProfileName(uid, name) { success ->
            if (success) {
                binding.tvUserName.text = name
                Toast.makeText(context, "Name updated", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Update failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ── Sign out ──────────────────────────────────────────────────────────────

    private fun signOut() {
        val uid = auth.currentUser?.uid
        if (uid != null) dbManager.updateStatus(uid, "offline")
        auth.signOut()
        startActivity(Intent(requireContext(), SignInActivity::class.java))
        requireActivity().finish()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
