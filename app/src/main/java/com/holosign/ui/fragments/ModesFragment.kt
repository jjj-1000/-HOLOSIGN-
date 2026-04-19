package com.holosign.ui.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.holosign.databinding.FragmentModesBinding

class ModesFragment : Fragment() {

    private var _binding: FragmentModesBinding? = null
    private val binding get() = _binding!!

    private var currentMode = "deaf"  // default mode

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentModesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Load saved mode
        val prefs = requireContext().getSharedPreferences("HoloSign", 0)
        currentMode = prefs.getString("USER_MODE", "deaf") ?: "deaf"
        updateModeUI()

        binding.cardDeafMode.setOnClickListener { selectMode("deaf") }
        binding.cardVoiceMode.setOnClickListener { selectMode("voice") }
        binding.cardTextMode.setOnClickListener { selectMode("text") }
    }

    private fun selectMode(mode: String) {
        currentMode = mode
        requireContext().getSharedPreferences("HoloSign", 0)
            .edit().putString("USER_MODE", mode).apply()
        updateModeUI()
        Toast.makeText(context, "${mode.replaceFirstChar { it.uppercase() }} mode activated", Toast.LENGTH_SHORT).show()
    }

    private fun updateModeUI() {
        // Reset all
        binding.tvDeafStatus.text = "○ Inactive"
        binding.tvDeafStatus.setTextColor(resources.getColor(com.holosign.R.color.text_hint, null))
        binding.tvVoiceStatus.text = "○ Inactive"
        binding.tvVoiceStatus.setTextColor(resources.getColor(com.holosign.R.color.text_hint, null))
        binding.tvTextStatus.text = "○ Inactive"
        binding.tvTextStatus.setTextColor(resources.getColor(com.holosign.R.color.text_hint, null))

        // Activate selected
        when (currentMode) {
            "deaf" -> {
                binding.tvDeafStatus.text = "● Active"
                binding.tvDeafStatus.setTextColor(resources.getColor(com.holosign.R.color.success, null))
            }
            "voice" -> {
                binding.tvVoiceStatus.text = "● Active"
                binding.tvVoiceStatus.setTextColor(resources.getColor(com.holosign.R.color.success, null))
            }
            "text" -> {
                binding.tvTextStatus.text = "● Active"
                binding.tvTextStatus.setTextColor(resources.getColor(com.holosign.R.color.success, null))
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
