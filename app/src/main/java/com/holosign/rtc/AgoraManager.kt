package com.holosign.rtc

import android.content.Context
import android.util.Log
import com.holosign.BuildConfig
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig

class AgoraManager(private val context: Context, private val appId: String) {

    private var rtcEngine: RtcEngine? = null
    private var lastIsHearing: Boolean = true
    private var lastPublishMic: Boolean = true

    companion object {
        private const val TAG = "AgoraManager"
    }

    interface AgoraCallback {
        fun onUserJoined(uid: Int)
        fun onUserOffline(uid: Int)
        fun onJoinSuccess(channel: String?, uid: Int)
        fun onError(err: Int)
    }

    private val mRtcEventHandler = object : IRtcEngineEventHandler() {
        override fun onUserJoined(uid: Int, elapsed: Int) {
            Log.d(TAG, "onUserJoined: uid=$uid")
            // Re-apply hearing mode when a user joins to be super safe
            setHearingMode(lastIsHearing, lastPublishMic)
            callback?.onUserJoined(uid)
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            Log.d(TAG, "onUserOffline: uid=$uid, reason=$reason")
            callback?.onUserOffline(uid)
        }

        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            Log.d(TAG, "onJoinChannelSuccess: channel=$channel, uid=$uid")
            // Re-apply hearing mode settings after joining to ensure they stick
            setHearingMode(lastIsHearing, lastPublishMic)
            callback?.onJoinSuccess(channel, uid)
        }

        override fun onConnectionStateChanged(state: Int, reason: Int) {
            Log.d(TAG, "onConnectionStateChanged: state=$state, reason=$reason")
            if (state == Constants.CONNECTION_STATE_FAILED) {
                Log.e(TAG, "Agora connection FAILED (reason=$reason)")
            }
        }

        override fun onError(err: Int) {
            Log.e(TAG, "Agora onError: code=$err")
            callback?.onError(err)
        }
    }

    var callback: AgoraCallback? = null

    init {
        if (appId.isEmpty()) {
            Log.e(TAG, "AGORA_APP_ID is empty — RtcEngine will NOT be initialized")
        } else {
            try {
                val config = RtcEngineConfig()
                config.mContext = context
                config.mAppId = appId
                config.mEventHandler = mRtcEventHandler
                rtcEngine = RtcEngine.create(config)

                // ★ CRITICAL: Enable the audio module — without this NO audio works
                rtcEngine?.enableAudio()

                // Set communication profile
                rtcEngine?.setChannelProfile(Constants.CHANNEL_PROFILE_COMMUNICATION)

                // Set audio profile for clear voice
                rtcEngine?.setAudioProfile(
                    Constants.AUDIO_PROFILE_SPEECH_STANDARD,
                    Constants.AUDIO_SCENARIO_CHATROOM
                )

                // Route audio to speakerphone by default
                rtcEngine?.setDefaultAudioRoutetoSpeakerphone(true)
                rtcEngine?.setEnableSpeakerphone(true)

                Log.d(TAG, "RtcEngine initialized successfully with audio enabled")
            } catch (e: Exception) {
                Log.e(TAG, "RtcEngine.create failed", e)
                rtcEngine = null
            }
        }
    }

    fun joinChannel(channelName: String, uid: Int) {
        if (rtcEngine == null) {
            Log.e(TAG, "Cannot joinChannel: rtcEngine is null (check AGORA_APP_ID)")
            return
        }

        // ★ Read token from BuildConfig — REQUIRED when App Certificate is enabled
        // Error 110 = "Invalid Token" means token is missing or expired
        val token = BuildConfig.AGORA_TOKEN.ifEmpty { null }
        Log.d(TAG, "Joining channel: $channelName, uid=$uid, hasToken=${token != null}")

        // Use ChannelMediaOptions for proper Agora 4.x behavior
        val options = ChannelMediaOptions().apply {
            channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
            clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
            autoSubscribeAudio = lastIsHearing   // ★ Only subscribe if in Hearing Mode
            publishMicrophoneTrack = true         // ★ ALWAYS publish local mic
        }

        val result = rtcEngine?.joinChannel(token, channelName, uid, options)
        Log.d(TAG, "joinChannel result: $result (0 = success)")
        if (result != 0) {
            if (result == 110) {
                Log.e(TAG, "joinChannel FAILED (110): Invalid Token. " +
                        "This happens if your Agora project has an 'App Certificate' enabled " +
                        "but you provided a null or expired token. " +
                        "Either add a token to secrets.properties OR disable 'App Certificate' in Agora Console.")
            } else {
                Log.e(TAG, "joinChannel FAILED with code $result")
            }
        }
    }

    fun leaveChannel() {
        rtcEngine?.leaveChannel()
        Log.d(TAG, "Left channel")
    }

    /**
     * Configure audio routing based on user mode.
     *
     * Previously this was broken:
     * - Hearing mode called muteLocalAudioStream(true) → mic was OFF → no audio sent to deaf user
     * - Deaf mode called setEnableSpeakerphone(false) → no sound output
     *
     * Now:
     * - BOTH modes keep mic and speaker ON
     * - Deaf mode mutes REMOTE audio (deaf user reads sign language instead of hearing audio)
     * - Hearing mode keeps everything ON (sends mic through Agora AND uses STT)
     */
    fun setHearingMode(isHearing: Boolean, publishMic: Boolean = true) {
        this.lastIsHearing = isHearing
        this.lastPublishMic = publishMic
        // ★ Dynamically control the microphone recording
        if (publishMic) {
            rtcEngine?.enableLocalAudio(true)
            rtcEngine?.muteLocalAudioStream(false)
        } else {
            rtcEngine?.muteLocalAudioStream(true)
            rtcEngine?.enableLocalAudio(false) // ★ Frees the mic for STT!
        }

        // ★ ALWAYS keep speaker ON
        rtcEngine?.setEnableSpeakerphone(true)

        if (isHearing) {
            // Hearing user: speaker ON, remote audio UNMUTED
            rtcEngine?.muteAllRemoteAudioStreams(false)
            rtcEngine?.adjustPlaybackSignalVolume(100)
            Log.d(TAG, "HEARING mode: mic=$publishMic, speaker=ON, remote=UNMUTED")
        } else {
            // Deaf user: remote audio MUTED
            rtcEngine?.muteAllRemoteAudioStreams(true)
            rtcEngine?.adjustPlaybackSignalVolume(0)
            Log.d(TAG, "DEAF mode: mic=$publishMic, speaker=ON, remote=MUTED")
        }
    }

    fun destroy() {
        try {
            rtcEngine?.leaveChannel()
        } catch (_: Exception) {}
        RtcEngine.destroy()
        rtcEngine = null
        Log.d(TAG, "RtcEngine destroyed")
    }
}
