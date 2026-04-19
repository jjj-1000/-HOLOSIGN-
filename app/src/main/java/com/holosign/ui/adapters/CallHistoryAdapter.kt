package com.holosign.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.holosign.databinding.ItemCallHistoryBinding
import com.holosign.model.CallHistory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class CallHistoryAdapter(private val items: List<CallHistory>) :
    RecyclerView.Adapter<CallHistoryAdapter.ViewHolder>() {

    inner class ViewHolder(val binding: ItemCallHistoryBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCallHistoryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val b = holder.binding

        // Caller name: use display name if available, else show UID trimmed
        b.tvCallerName.text = item.callerName.ifBlank {
            if (item.otherParty.length > 16) item.otherParty.take(16) + "…"
            else item.otherParty.ifBlank { "Unknown" }
        }

        // Call type icon + colour
        when (item.type.lowercase()) {
            "incoming" -> {
                b.tvCallTypeIcon.text = "↙"
                b.tvCallTypeIcon.setTextColor(0xFF2ECC71.toInt())
                b.tvCallType.text = "Incoming"
            }
            "outgoing" -> {
                b.tvCallTypeIcon.text = "↗"
                b.tvCallTypeIcon.setTextColor(0xFF00A896.toInt())
                b.tvCallType.text = "Outgoing"
            }
            "missed" -> {
                b.tvCallTypeIcon.text = "↙"
                b.tvCallTypeIcon.setTextColor(0xFFE74C3C.toInt())
                b.tvCallType.text = "Missed"
            }
            else -> {
                b.tvCallTypeIcon.text = "↔"
                b.tvCallTypeIcon.setTextColor(0xFF9EA5B5.toInt())
                b.tvCallType.text = item.type.replaceFirstChar { it.uppercase() }
            }
        }

        // Format timestamp
        b.tvCallTime.text = formatTimestamp(item.timestamp)

        // Format duration
        b.tvDuration.text = if (item.duration > 0) {
            val minutes = item.duration / 60
            val secs = item.duration % 60
            String.format("%d:%02d", minutes, secs)
        } else {
            if (item.type.lowercase() == "missed") "" else "0:00"
        }
    }

    override fun getItemCount() = items.size

    private fun formatTimestamp(millis: Long): String {
        if (millis == 0L) return ""
        val now = Calendar.getInstance()
        val callCal = Calendar.getInstance().apply { timeInMillis = millis }
        val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
        return when {
            now.get(Calendar.DATE) == callCal.get(Calendar.DATE) &&
            now.get(Calendar.MONTH) == callCal.get(Calendar.MONTH) &&
            now.get(Calendar.YEAR) == callCal.get(Calendar.YEAR) ->
                "Today ${timeFormat.format(Date(millis))}"
            now.get(Calendar.DATE) - callCal.get(Calendar.DATE) == 1 &&
            now.get(Calendar.MONTH) == callCal.get(Calendar.MONTH) ->
                "Yesterday ${timeFormat.format(Date(millis))}"
            else -> {
                val fmt = SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault())
                fmt.format(Date(millis))
            }
        }
    }
}
