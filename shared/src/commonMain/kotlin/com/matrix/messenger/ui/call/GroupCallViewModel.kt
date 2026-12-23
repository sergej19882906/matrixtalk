package com.matrix.messenger.ui.call

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.GroupCallStatus
import com.matrix.messenger.data.repository.GroupCallRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The state of the group call the user is in.
 *
 * The call itself lives in [GroupCallRepository]; this only turns its state into what
 * the screen shows.
 */
class GroupCallViewModel(
    private val groupCallRepository: GroupCallRepository
) : ViewModel() {

    val status: StateFlow<GroupCallStatus> = groupCallRepository.status
    val participants = groupCallRepository.participants
    val videoTiles = groupCallRepository.videoTiles
    val isMuted: StateFlow<Boolean> = groupCallRepository.isMuted
    val isCameraEnabled: StateFlow<Boolean> = groupCallRepository.isCameraEnabled
    val isScreenSharing: StateFlow<Boolean> = groupCallRepository.isScreenSharing
    val isSpeakerOn: StateFlow<Boolean> = groupCallRepository.isSpeakerOn
    val error: StateFlow<String?> = groupCallRepository.error

    /** The room the call runs in. */
    val roomId: String? get() = groupCallRepository.roomId

    /** The EGL context the video views need; null where the platform renders without one. */
    val eglContext: Any? get() = groupCallRepository.eglContext

    private val _durationSeconds = MutableStateFlow(0L)
    val durationSeconds: StateFlow<Long> = _durationSeconds.asStateFlow()

    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            status.collect { state ->
                when (state) {
                    GroupCallStatus.CONNECTED -> startTimer()
                    GroupCallStatus.IDLE, GroupCallStatus.FAILED -> stopTimer()
                    else -> Unit
                }
            }
        }
    }

    /** Starts the call in [roomId]. */
    fun start(roomId: String, isVideo: Boolean = false) {
        viewModelScope.launch {
            groupCallRepository.startCall(roomId, isVideo)
        }
    }

    /** Leaves the call. */
    fun end() {
        viewModelScope.launch {
            groupCallRepository.endCall()
        }
    }

    fun toggleMute() {
        viewModelScope.launch {
            groupCallRepository.setMicrophoneEnabled(isMuted.value)
        }
    }

    fun toggleCamera() {
        viewModelScope.launch {
            groupCallRepository.setCameraEnabled(!isCameraEnabled.value)
        }
    }

    fun toggleScreenShare() {
        viewModelScope.launch {
            groupCallRepository.setScreenSharing(!isScreenSharing.value)
        }
    }

    /** Stops the screen share, e.g. when the app leaves the foreground or the call ends. */
    fun stopScreenShare() {
        if (!isScreenSharing.value) return
        viewModelScope.launch {
            groupCallRepository.setScreenSharing(false)
        }
    }

    /** The user refused the system screen capture dialog, or the platform cannot capture. */
    fun reportScreenShareDenied() {
        groupCallRepository.setError(com.matrix.messenger.i18n.Localization.strings.value.screenShareDenied)
    }

    fun reportScreenShareUnavailable() {
        groupCallRepository.setError(com.matrix.messenger.i18n.Localization.strings.value.screenShareUnavailable)
    }

    fun toggleSpeaker() {
        groupCallRepository.setSpeakerOn(!isSpeakerOn.value)
    }

    fun switchCamera() {
        groupCallRepository.switchCamera()
    }

    private fun startTimer() {
        if (timerJob?.isActive == true) return
        val startedAt = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
        timerJob = viewModelScope.launch {
            while (true) {
                _durationSeconds.value =
                    (kotlinx.datetime.Clock.System.now().toEpochMilliseconds() - startedAt) / 1000
                delay(1000)
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
        _durationSeconds.value = 0L
    }

    /** The duration of the call as it is shown. */
    fun formatDuration(seconds: Long): String {
        val minutes = seconds / 60
        val rest = seconds % 60
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes, rest)
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }
}
