package com.holosign.model

data class CallHistory(
    val id: String = "",
    val otherParty: String = "", // UID or Phone
    val callerName: String = "",  // Display name resolved at call-end
    val type: String = "",        // "incoming", "outgoing", "missed"
    val timestamp: Long = 0L,
    val duration: Long = 0L
)
