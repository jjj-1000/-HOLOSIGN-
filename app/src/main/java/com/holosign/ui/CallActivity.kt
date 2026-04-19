package com.holosign.ui

import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import android.content.pm.PackageManager
import android.Manifest
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.holosign.R
import com.holosign.databinding.ActivityCallBinding
import com.holosign.model.Call
import com.holosign.rtc.AgoraManager
import com.holosign.sign.AIGrammarService
import com.holosign.sign.SignLanguageManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class CallActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCallBinding
    private var exoPlayer: ExoPlayer? = null
    private var agoraManager: AgoraManager? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var recognizerIntent: Intent? = null
    private val db = FirebaseDatabase.getInstance().reference
    private lateinit var signManager: SignLanguageManager
    private val aiGrammarService = AIGrammarService()

    private var callId: String? = null
    private var isHearing: Boolean = true
    private var isCaller: Boolean = false
    private var vibrator: Vibrator? = null
    private var callUpdateListener: ValueEventListener? = null
    private var statusListener: ValueEventListener? = null
    private var hasJoinedAgora = false
    private var timerStarted = false
    private var timerJob: Job? = null
    private var secondsElapsed = 0
    private val handler = Handler(Looper.getMainLooper())
    private var isSttDestroyed = false
    private var lastPlayedText = ""
    private var remoteDisplayName = ""  // Resolved name for call history

    companion object {
        private const val TAG = "CallActivity"
        private const val STT_RESTART_DELAY = 500L
        private const val PERMISSION_REQUEST_CODE = 123
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCallBinding.inflate(layoutInflater)
        setContentView(binding.root)

        signManager = SignLanguageManager(this)
        vibrator = getSystemService(Vibrator::class.java)

        isCaller = intent.getBooleanExtra("IS_CALLER", false)
        
        // ★ FIX: Use DEAF_MODE boolean from Dialer
        val prefs = getSharedPreferences("HoloSign", 0)
        val isDeafMode = prefs.getBoolean("DEAF_MODE", false)
        isHearing = !isDeafMode
        Log.d(TAG, "isDeafMode=$isDeafMode -> isHearing=$isHearing")

        callId = intent.getStringExtra("CALL_ID")
        if (callId.isNullOrEmpty()) {
            val targetUid = intent.getStringExtra("TARGET_UID") ?: ""
            callId = if (isCaller) "${authUid()}_$targetUid" else "${targetUid}_${authUid()}"
            Log.w(TAG, "No CALL_ID in intent, constructed fallback: $callId")
        }

        Log.d(TAG, "CallActivity started: callId=$callId, isCaller=$isCaller, isHearing=$isHearing")
        Toast.makeText(this, if (isHearing) "Mode: Hearing" else "Mode: Deaf (Signs)", Toast.LENGTH_SHORT).show()

        val targetUid = intent.getStringExtra("TARGET_UID") ?: ""
        // ★ FETCH and SHOW remote profile info (Name and Phone)
        fetchRemoteProfile(targetUid)
        
        // ★ HIDE captions for Normal (Hearing) person
        if (isHearing) {
            binding.tvTranscribed.visibility = View.GONE
        }

        initExoPlayer()
        binding.fabEndCall.setOnClickListener { endCall() }

        // Set up initial UI based on role
        if (isCaller) {
            // Caller: wait for callee to accept
            updateStatus("Calling...")
            listenForCallStatusChanges()
        } else {
            // Callee: already accepted — connect immediately
            checkPermissionsAndConnect()
        }

        // Listen for text updates (for deaf user to show ISL)
        listenToCallUpdates()
    }

    private fun authUid() = FirebaseAuth.getInstance().currentUser?.uid ?: ""

    private fun updateStatus(text: String, isPermanent: Boolean = false) {
        runOnUiThread {
            try {
                if (isPermanent) {
                    binding.tvStatus.text = text
                } else {
                    // Show transient status as Toast or small log
                    Toast.makeText(this@CallActivity, text, Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {}
        }
    }

    private fun updateTranscription(text: String) {
        runOnUiThread {
            try {
                binding.tvTranscribed.text = text
            } catch (_: Exception) {}
        }
    }

    /**
     * Caller waits here until callee accepts (status → "connected") or rejects (→ "ended")
     */
    private fun listenForCallStatusChanges() {
        val id = callId ?: return
        statusListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val status = snapshot.getValue(String::class.java) ?: return
                Log.d(TAG, "Call status changed: $status")
                runOnUiThread {
                    when (status) {
                        "ringing" -> updateStatus("Ringing...")
                        "connected" -> {
                            // Don't toast here as Agora will toast when user actually joins
                            checkPermissionsAndConnect()
                        }
                        "ended" -> {
                            updateStatus("Call declined")
                            finish()
                        }
                    }
                }
            }
            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "Status listener cancelled: ${error.message}")
            }
        }
        db.child("calls").child(id).child("status").addValueEventListener(statusListener!!)
    }

    private fun checkPermissionsAndConnect() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION_REQUEST_CODE)
        } else {
            connectCall()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                connectCall()
            } else {
                updateStatus("Permission Denied")
                Toast.makeText(this, "Audio permission is required for calls", Toast.LENGTH_LONG).show()
                handler.postDelayed({ endCall() }, 2000)
            }
        }
    }

    /**
     * Called when both parties are ready — starts Agora and STT
     */
    private fun connectCall() {
        if (hasJoinedAgora) return
        hasJoinedAgora = true
        initAgora()
        // STT will be started in listenToCallUpdates once we know the other party's status
    }

    private fun initExoPlayer() {
        exoPlayer = ExoPlayer.Builder(this).build()
        binding.playerView.player = exoPlayer
        exoPlayer?.repeatMode = Player.REPEAT_MODE_OFF
        exoPlayer?.playWhenReady = true

        // Show player view only for deaf user
        if (!isHearing) {
            binding.playerView.visibility = View.VISIBLE
        } else {
            binding.playerView.visibility = View.GONE
        }
    }

    private fun initAgora() {
        val appId = "0e46110a2d764e3598bc01a32199b21e"
        if (appId.isEmpty()) {
            Log.e(TAG, "AGORA_APP_ID is empty! Agora will not work.")
            Toast.makeText(this, "Voice call unavailable: Agora not configured", Toast.LENGTH_LONG).show()
            return
        }

        try {
            agoraManager = AgoraManager(this, appId)

            // Set up event callbacks
            agoraManager?.callback = object : AgoraManager.AgoraCallback {
                override fun onUserJoined(uid: Int) {
                    Log.d(TAG, "Remote user joined Agora: uid=$uid")
                    runOnUiThread {
                        // ★ REPLACE text with Toast as requested
                        Toast.makeText(this@CallActivity, "Connected ✓", Toast.LENGTH_SHORT).show()
                        if (!timerStarted) {
                            timerStarted = true
                            startCallTimer()
                        }
                    }
                }

                override fun onUserOffline(uid: Int) {
                    Log.d(TAG, "Remote user left Agora: uid=$uid")
                    runOnUiThread {
                        updateStatus("Other party disconnected")
                        endCall()
                    }
                }

                override fun onJoinSuccess(channel: String?, uid: Int) {
                    Log.d(TAG, "Successfully joined Agora channel: $channel")
                    runOnUiThread {
                        updateStatus("Waiting for other party...")
                    }
                }

                override fun onError(err: Int) {
                    Log.e(TAG, "Agora error: $err")
                    runOnUiThread {
                        if (err == 110) {
                            updateStatus("Auth Error (110)")
                            Toast.makeText(this@CallActivity, 
                                "Invalid Token: Check Agora Console if 'App Certificate' is enabled", 
                                Toast.LENGTH_LONG).show()
                        } else {
                            updateStatus("Audio error ($err)")
                        }
                    }
                }
            }

            // Configure audio BEFORE joining
            agoraManager?.setHearingMode(isHearing)

            // Join the channel
            agoraManager?.joinChannel(callId!!, 0)
            Log.d(TAG, "Agora initialized and joining channel: $callId")

        } catch (e: Exception) {
            Log.e(TAG, "Agora init failed", e)
            Toast.makeText(this, "Voice call error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private var isSpeechRecognizerActive: Boolean? = null

    private fun initSpeechRecognizer() {
        if (isSpeechRecognizerActive == true) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.e(TAG, "Speech recognition not available on this device")
            Toast.makeText(this, "Speech recognition not available", Toast.LENGTH_SHORT).show()
            return
        }

        isSpeechRecognizerActive = true
        isSttDestroyed = false
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
        }

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    triggerHapticFeedback()
                    processAndSendText(matches[0])
                }
                // Restart with delay to prevent crash loops
                restartStt()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    val partial = matches[0]
                    updateTranscription("🎤 $partial...")
                    // Send role-specific partial text to Firebase
                    callId?.let { id ->
                        val field = if (isCaller) "callerPartialText" else "calleePartialText"
                        db.child("calls").child(id).child(field).setValue(partial)
                    }
                }
            }

            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "STT ready for speech")
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                Log.d(TAG, "STT end of speech")
            }
            override fun onError(error: Int) {
                Log.w(TAG, "SpeechRecognizer error: $error")
                // Restart with delay to prevent rapid-fire crash loops
                restartStt()
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer?.startListening(recognizerIntent)
        Log.d(TAG, "SpeechRecognizer started")
    }

    private fun stopSpeechRecognizer() {
        if (isSpeechRecognizerActive != true) return
        isSpeechRecognizerActive = false
        handler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
        Log.d(TAG, "SpeechRecognizer stopped")
    }

    private fun restartStt() {
        if (isSttDestroyed) return
        handler.postDelayed({
            if (!isSttDestroyed) {
                try {
                    speechRecognizer?.startListening(recognizerIntent)
                } catch (e: Exception) {
                    Log.e(TAG, "STT restart failed: ${e.message}")
                }
            }
        }, STT_RESTART_DELAY)
    }

    private fun triggerHapticFeedback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(50)
        }
    }

    private fun processAndSendText(text: String) {
        Log.d(TAG, "STT result: $text")
        updateTranscription("📝 $text")
        lifecycleScope.launch {
            try {
                val grammarText = aiGrammarService.translateToSignGrammar(text)
                updateCallText(grammarText)
            } catch (e: Exception) {
                Log.e(TAG, "AI grammar translation failed, sending raw text", e)
                updateCallText(text)
            }
        }
    }

    private fun updateCallText(text: String) {
        callId?.let { id ->
            Log.d(TAG, "Pushing text to Firebase: $text")
            val updates = HashMap<String, Any>()
            if (isCaller) {
                updates["callerText"] = text
                updates["callerPartialText"] = ""
            } else {
                updates["calleeText"] = text
                updates["calleePartialText"] = ""
            }
            // Also keep legacy field for safety during transition
            updates["text"] = text
            updates["partialText"] = ""

            db.child("calls").child(id).updateChildren(updates)
                .addOnFailureListener { e -> Log.e(TAG, "updateCallText failed", e) }
        }
    }

    /**
     * Listen to the full call document for text updates (deaf user plays ISL)
     * and for remote end-call detection
     */
    private fun listenToCallUpdates() {
        val id = callId ?: return
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val call = snapshot.getValue(Call::class.java) ?: return

                // Handle remote end-call
                if (call.status == "ended") {
                    Log.d(TAG, "Call ended by remote")
                    runOnUiThread {
                        updateStatus("Call ended")
                        finish()
                    }
                    return
                }

                // --- NEGOTIATION LOGIC: Resolve Mic Conflict ---
                val remoteIsDeaf = if (isCaller) call.calleeIsDeaf else call.callerIsDeaf
                val shouldProvideSigns = remoteIsDeaf // If they are deaf, we must provide signs

                // If remote needs signs, we MUST run STT.
                // STT needs exclusive mic, so we MUST disable Agora MIC on our side.
                if (shouldProvideSigns) {
                    if (isSpeechRecognizerActive != true) {
                        Log.d(TAG, "Remote is DEAF: Freeing Agora Mic and starting STT...")
                        runOnUiThread {
                            Toast.makeText(this@CallActivity, "Remote is Deaf: Activating Signs...", Toast.LENGTH_SHORT).show()
                        }
                        agoraManager?.setHearingMode(isHearing, publishMic = false)
                        handler.postDelayed({ 
                            if (!isSttDestroyed) initSpeechRecognizer() 
                        }, 1000) 
                    }
                } else {
                    if (isSpeechRecognizerActive != false) {
                        Log.d(TAG, "Remote is HEARING: Stopping STT and enabling Agora Mic...")
                        runOnUiThread {
                            Toast.makeText(this@CallActivity, "Remote is Hearing: Activating Audio...", Toast.LENGTH_SHORT).show()
                        }
                        stopSpeechRecognizer()
                        agoraManager?.setHearingMode(isHearing, publishMic = true)
                    }
                }

                // Identify remote text fields (what we should play as signs)
                val remoteText = if (isCaller) call.calleeText else call.callerText
                val remotePartial = if (isCaller) call.calleePartialText else call.callerPartialText

                // Show signs for remote user's speech if local user is in Deaf mode
                if (!isHearing && remoteText.isNotEmpty() && remoteText != lastPlayedText) {
                    Log.d(TAG, "Deaf user received NEW remote final text: $remoteText")
                    lastPlayedText = remoteText
                    runOnUiThread {
                        updateTranscription(remoteText)
                        triggerHapticFeedback()
                        playSignVideos(remoteText)
                    }
                }

                // Show partial remote text for deaf user
                if (!isHearing) {
                    runOnUiThread {
                        if (remotePartial.isNotEmpty()) {
                            updateTranscription("🎤 $remotePartial...")
                        } else if (remoteText.isEmpty()) {
                            updateTranscription("")
                        }
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e(TAG, "listenToCallUpdates cancelled: ${error.message}")
            }
        }
        db.child("calls").child(id).addValueEventListener(listener)
        callUpdateListener = listener
    }

    private fun playSignVideos(text: String) {
        if (isHearing) return // Should not happen for hearing user

        Log.d(TAG, "playSignVideos called for: \"$text\"")
        val mediaItems = signManager.processSentence(text)
        Log.d(TAG, "signManager found ${mediaItems.size} videos for: \"$text\"")

        if (mediaItems.isNotEmpty()) {
            runOnUiThread {
                binding.playerView.visibility = View.VISIBLE
                exoPlayer?.stop()
                exoPlayer?.setMediaItems(mediaItems)
                exoPlayer?.prepare()
                exoPlayer?.play()
            }
        } else {
            Log.w(TAG, "No ISL videos found for: \"$text\". Checking if signs exist in res/raw.")
        }
    }

    private fun startCallTimer() {
        runOnUiThread {
            try {
                binding.layoutDuration.visibility = View.VISIBLE
            } catch (_: Exception) {}
        }
        timerJob = lifecycleScope.launch {
            while (true) {
                delay(1000)
                secondsElapsed++
                val min = secondsElapsed / 60
                val sec = secondsElapsed % 60
                val formatted = "%02d:%02d".format(min, sec)
                runOnUiThread {
                    try { binding.tvCallDuration.text = formatted } catch (_: Exception) {}
                }
                Log.d(TAG, "Call duration: $formatted")
            }
        }
    }

    private fun endCall() {
        val id = callId ?: return
        Log.d(TAG, "Ending call: $id")

        val startTime = intent.getLongExtra("START_TIME", System.currentTimeMillis())
        val duration = (System.currentTimeMillis() - startTime) / 1000

        db.child("calls").child(id).child("status").setValue("ended")

        val historyManager = com.holosign.db.CallHistoryManager()
        val targetUid = intent.getStringExtra("TARGET_UID") ?: ""
        val historyRecord = com.holosign.model.CallHistory(
            otherParty = targetUid,
            callerName = remoteDisplayName,
            type = if (isCaller) "outgoing" else "incoming",
            timestamp = System.currentTimeMillis(),
            duration = duration
        )

        lifecycleScope.launch {
            try {
                historyManager.addCallRecord(authUid(), historyRecord)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save call history", e)
            }
            finish()
        }
    }

    private fun fetchRemoteProfile(uid: String) {
        if (uid.isEmpty()) {
            binding.tvCallerName.text = getString(R.string.unknown_user)
            return
        }

        db.child("users").child(uid).get().addOnSuccessListener { snapshot ->
            val user = snapshot.getValue(com.holosign.model.User::class.java)
            if (user != null) {
                remoteDisplayName = user.name ?: user.phone ?: uid
                runOnUiThread {
                    binding.tvCallerName.text = user.name ?: getString(R.string.holosign_user)
                    binding.tvStatus.text = user.phone ?: getString(R.string.no_phone_number)
                    binding.tvCallerName.visibility = View.VISIBLE
                }
            } else {
                remoteDisplayName = uid
                runOnUiThread {
                    binding.tvCallerName.text = getString(R.string.unknown)
                    binding.tvStatus.text = getString(R.string.participant)
                    binding.tvCallerName.visibility = View.VISIBLE
                }
            }
        }.addOnFailureListener {
            remoteDisplayName = uid
            runOnUiThread {
                binding.tvCallerName.text = getString(R.string.user_info_error)
                binding.tvCallerName.visibility = View.VISIBLE
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Clean up Firebase listeners
        callUpdateListener?.let { listener ->
            callId?.let { id ->
                db.child("calls").child(id).removeEventListener(listener)
            }
        }
        statusListener?.let { listener ->
            callId?.let { id ->
                db.child("calls").child(id).child("status").removeEventListener(listener)
            }
        }

        // Clean up STT
        isSttDestroyed = true
        handler.removeCallbacksAndMessages(null)
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null

        // Clean up Agora
        agoraManager?.destroy()
        agoraManager = null

        // Clean up ExoPlayer
        exoPlayer?.release()
        exoPlayer = null

        // Cancel timer
        timerJob?.cancel()
    }
}
