package com.holosign.model

data class Call(
    val callId            : String = "",
    val caller            : String = "",
    val callee            : String = "",
    val status            : String = "",   // "ringing" | "connected" | "ended"
    val timestamp         : Long   = 0L,
    val text              : String = "",
    val partialText       : String = "",
    val callerText        : String = "",
    val calleeText        : String = "",
    val callerPartialText : String = "",
    val calleePartialText : String = "",
    val callerIsDeaf      : Boolean = false,
    val calleeIsDeaf      : Boolean = false
)
