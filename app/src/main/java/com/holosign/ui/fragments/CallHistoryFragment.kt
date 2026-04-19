package com.holosign.ui.fragments

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.auth.FirebaseAuth
import com.holosign.databinding.FragmentCallHistoryBinding
import com.holosign.db.CallHistoryManager
import com.holosign.ui.adapters.CallHistoryAdapter
import kotlinx.coroutines.launch

class CallHistoryFragment : Fragment() {

    private var _binding: FragmentCallHistoryBinding? = null
    private val binding get() = _binding!!

    private val auth = FirebaseAuth.getInstance()
    private val historyManager = CallHistoryManager()

    companion object {
        private const val TAG = "CallHistoryFragment"
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCallHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rvCallHistory.layoutManager = LinearLayoutManager(requireContext())

        loadHistory()
    }

    private fun loadHistory() {
        val uid = auth.currentUser?.uid ?: return
        lifecycleScope.launch {
            try {
                val history = historyManager.getCallHistory(uid)
                if (history.isEmpty()) {
                    binding.layoutEmpty.visibility = View.VISIBLE
                    binding.rvCallHistory.visibility = View.GONE
                } else {
                    binding.layoutEmpty.visibility = View.GONE
                    binding.rvCallHistory.visibility = View.VISIBLE
                    binding.rvCallHistory.adapter = CallHistoryAdapter(history)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load call history", e)
                binding.layoutEmpty.visibility = View.VISIBLE
                binding.rvCallHistory.visibility = View.GONE
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
