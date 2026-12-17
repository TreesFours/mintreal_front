package com.example.mistreal_mini.ui.liveavatar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mistreal_mini.data.Resource
import com.example.mistreal_mini.data.repository.AvatarSession
import com.example.mistreal_mini.data.repository.LiveAvatarRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Owns the HeyGen session lifecycle (start/turn/end) for the Live AI Video Avatar feature. The actual listen/chat loop lives in ChatViewModel (startAvatarMode/pendingAvatarReply) — LiveAvatarScreen wires the two together. */
@HiltViewModel
class LiveAvatarViewModel @Inject constructor(
    private val repository: LiveAvatarRepository
) : ViewModel() {

    private val _session = MutableStateFlow<AvatarSession?>(null)
    val session = _session.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking = _isSpeaking.asStateFlow()

    private val _errorEvent = MutableSharedFlow<String>()
    val errorEvent = _errorEvent.asSharedFlow()

    fun start() {
        viewModelScope.launch {
            when (val result = repository.startSession()) {
                is Resource.Success -> _session.value = result.data
                is Resource.Error -> _errorEvent.emit(result.message ?: "Failed to start Live Avatar")
                else -> {}
            }
        }
    }

    /** Sends a turn and waits out HeyGen's own reported speaking duration before calling [onSpeechFinished] -- an estimate, not a precise "avatar stopped speaking" event (HeyGen doesn't expose one over this API), honestly approximate. */
    fun sendTurn(text: String, onSpeechFinished: () -> Unit) {
        val sessionId = _session.value?.sessionId
        if (sessionId == null) {
            onSpeechFinished()
            return
        }
        viewModelScope.launch {
            _isSpeaking.value = true
            when (val result = repository.sendTurn(sessionId, text)) {
                is Resource.Success -> delay((result.data ?: 800L).coerceAtLeast(800))
                is Resource.Error -> _errorEvent.emit(result.message ?: "Failed to send turn")
                else -> {}
            }
            _isSpeaking.value = false
            onSpeechFinished()
        }
    }

    fun end() {
        val sessionId = _session.value?.sessionId
        _session.value = null
        if (sessionId != null) {
            viewModelScope.launch { repository.endSession(sessionId) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        end()
    }
}
