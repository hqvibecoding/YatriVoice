package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.unwrapFirestoreException
import com.example.data.repository.AudioPlayerManager
import com.example.data.repository.AudioRecorderManager
import com.example.data.repository.CommunityRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.ImageCompressor
import com.example.domain.model.CommunityPost
import com.example.domain.model.PostReply
import com.example.domain.model.UserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

enum class ReplyComposerMode {
    TEXT,
    VOICE
}

sealed interface VoiceReplyDraftState {
    data object Idle : VoiceReplyDraftState
    data class Recording(
        val elapsedMs: Long,
        val isPaused: Boolean
    ) : VoiceReplyDraftState
    data class Ready(
        val draftId: String,
        val file: File,
        val audioBytes: ByteArray,
        val durationMs: Long,
        val transcript: String,
        val isTranscribing: Boolean = false,
        val transcriptionError: String? = null
    ) : VoiceReplyDraftState
}

class ThreadViewModel(
    private val postId: String,
    private val repository: CommunityRepository,
    private val aiRepository: GeminiAiRepository,
    private val recorderManager: AudioRecorderManager,
    private val playerManager: AudioPlayerManager
) : ViewModel() {

    private val _isLoadingReplies = MutableStateFlow(true)
    val isLoadingReplies: StateFlow<Boolean> = _isLoadingReplies.asStateFlow()

    val replies: StateFlow<List<PostReply>> = repository.observeReplies(postId)
        .onEach { _isLoadingReplies.value = false }
        .catch { err ->
            _isLoadingReplies.value = false
            val fsErr = err.unwrapFirestoreException()
            if (fsErr == null && err is CancellationException) throw err
            _errorMessage.value = (fsErr ?: err).localizedMessage ?: "Failed to load replies"
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _replyMode = MutableStateFlow(ReplyComposerMode.TEXT)
    val replyMode: StateFlow<ReplyComposerMode> = _replyMode.asStateFlow()

    private val _voiceDraft = MutableStateFlow<VoiceReplyDraftState>(VoiceReplyDraftState.Idle)
    val voiceDraft: StateFlow<VoiceReplyDraftState> = _voiceDraft.asStateFlow()

    private val _replyingTo = MutableStateFlow<PostReply?>(null)
    val replyingTo: StateFlow<PostReply?> = _replyingTo.asStateFlow()

    private val _likedReplyIds = MutableStateFlow<Set<String>>(emptySet())
    val likedReplyIds: StateFlow<Set<String>> = _likedReplyIds.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _replyImagesBase64 = MutableStateFlow<List<String>>(emptyList())
    val replyImagesBase64: StateFlow<List<String>> = _replyImagesBase64.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            replies.collect { list ->
                if (list.isNotEmpty()) {
                    val liked = runCatching {
                        repository.fetchUserLikedReplyIds(postId, list.map { it.id })
                    }.getOrDefault(emptySet())
                    _likedReplyIds.value = liked
                } else {
                    _likedReplyIds.value = emptySet()
                }
            }
        }
    }

    fun setReplyMode(mode: ReplyComposerMode) {
        _replyMode.value = mode
    }

    fun setReplyingTo(reply: PostReply?) {
        _replyingTo.value = reply
    }

    fun attachReplyImages(context: Context, uris: List<Uri>) {
        viewModelScope.launch {
            val existing = _replyImagesBase64.value.toMutableList()
            for (uri in uris) {
                if (existing.size >= 3) break
                val compressed = ImageCompressor.compressUriToBase64(context, uri)
                if (compressed != null) existing.add(compressed)
            }
            _replyImagesBase64.value = existing.take(3)
        }
    }

    fun removeReplyImageAt(index: Int) {
        _replyImagesBase64.update { list -> list.filterIndexed { i, _ -> i != index } }
    }

    fun sendTextReply(post: CommunityPost, user: UserAccount, text: String) {
        val images = _replyImagesBase64.value
        if ((text.isBlank() && images.isEmpty()) || _isSending.value) return
        val parentId = _replyingTo.value?.id.orEmpty()
        viewModelScope.launch {
            _isSending.value = true
            _errorMessage.value = null
            try {
                repository.addReply(
                    postId = post.id,
                    authorName = user.displayName,
                    authorPhotoUrl = user.photoUrl,
                    textContent = text.trim(),
                    imagePayloads = images,
                    parentReplyId = parentId,
                    postAuthorId = post.authorId,
                    audiencePartitionKey = post.audiencePartitionKey
                )
                _replyImagesBase64.value = emptyList()
                _replyingTo.value = null
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage ?: "Failed to send reply"
            } finally {
                _isSending.value = false
            }
        }
    }

    fun startVoiceReply() {
        runCatching {
            playerManager.stop()
            recorderManager.startRecording()
            _replyMode.value = ReplyComposerMode.VOICE
            _voiceDraft.value = VoiceReplyDraftState.Recording(elapsedMs = 0L, isPaused = false)
            _errorMessage.value = null
            startTimerLoop()
        }.onFailure {
            _errorMessage.value = it.localizedMessage ?: "Unable to start recording"
            _voiceDraft.value = VoiceReplyDraftState.Idle
        }
    }

    fun pauseVoiceReply() {
        val current = _voiceDraft.value as? VoiceReplyDraftState.Recording ?: return
        if (current.isPaused) return
        recorderManager.pauseRecording()
        timerJob?.cancel()
        _voiceDraft.value = VoiceReplyDraftState.Recording(
            elapsedMs = recorderManager.currentElapsedMs(isPaused = true),
            isPaused = true
        )
    }

    fun resumeVoiceReply() {
        val current = _voiceDraft.value as? VoiceReplyDraftState.Recording ?: return
        if (!current.isPaused) return
        recorderManager.resumeRecording()
        _voiceDraft.value = VoiceReplyDraftState.Recording(
            elapsedMs = recorderManager.currentElapsedMs(isPaused = false),
            isPaused = false
        )
        startTimerLoop()
    }

    fun finishRecordingForPreview() {
        val current = _voiceDraft.value as? VoiceReplyDraftState.Recording ?: return
        timerJob?.cancel()
        val (file, duration) = recorderManager.stopRecording(wasPaused = current.isPaused)
        if (file == null || duration < 400L) {
            recorderManager.discard()
            _voiceDraft.value = VoiceReplyDraftState.Idle
            _errorMessage.value = "Voice reply too short. Hold at least 1 second."
            return
        }
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { recorderManager.readBytes(file) }.getOrNull()
            }
            if (bytes == null || bytes.isEmpty()) {
                _voiceDraft.value = VoiceReplyDraftState.Idle
                _errorMessage.value = "Could not read recorded audio"
                return@launch
            }
            val draftId = UUID.randomUUID().toString()
            _voiceDraft.value = VoiceReplyDraftState.Ready(
                draftId = draftId,
                file = file,
                audioBytes = bytes,
                durationMs = duration,
                transcript = "",
                isTranscribing = true
            )
            transcribeDraft(bytes)
        }
    }

    fun retryTranscription() {
        val ready = _voiceDraft.value as? VoiceReplyDraftState.Ready ?: return
        _voiceDraft.value = ready.copy(isTranscribing = true, transcriptionError = null)
        transcribeDraft(ready.audioBytes)
    }

    private fun transcribeDraft(bytes: ByteArray) {
        viewModelScope.launch {
            val res = aiRepository.transcribeAudio(bytes)
            _voiceDraft.update { st ->
                if (st !is VoiceReplyDraftState.Ready) return@update st
                res.fold(
                    onSuccess = { tr ->
                        st.copy(
                            transcript = tr.transcript,
                            isTranscribing = false,
                            transcriptionError = null
                        )
                    },
                    onFailure = { err ->
                        st.copy(
                            isTranscribing = false,
                            transcriptionError = err.localizedMessage ?: "Transcript unavailable — type manually if needed"
                        )
                    }
                )
            }
        }
    }

    fun updateDraftTranscript(newTranscript: String) {
        _voiceDraft.update { st ->
            if (st is VoiceReplyDraftState.Ready) {
                // Only transcript changes; original audio file and bytes remain completely intact
                st.copy(transcript = newTranscript)
            } else st
        }
    }

    fun togglePreviewPlayback() {
        val ready = _voiceDraft.value as? VoiceReplyDraftState.Ready ?: return
        playerManager.togglePlayFile(PREVIEW_PLAYER_ID, ready.file)
    }

    fun discardVoiceReply() {
        timerJob?.cancel()
        playerManager.stop()
        recorderManager.discard()
        val ready = _voiceDraft.value as? VoiceReplyDraftState.Ready
        ready?.file?.delete()
        _voiceDraft.value = VoiceReplyDraftState.Idle
    }

    fun sendVoiceReply(post: CommunityPost, user: UserAccount) {
        val ready = _voiceDraft.value as? VoiceReplyDraftState.Ready ?: return
        if (_isSending.value) return
        val parentId = _replyingTo.value?.id.orEmpty()
        viewModelScope.launch {
            _isSending.value = true
            _errorMessage.value = null
            try {
                playerManager.stop()
                val audioB64 = if (ready.audioBytes.size <= 220_000) {
                    recorderManager.encodeBase64(ready.audioBytes)
                } else ""
                if (audioB64.isBlank()) {
                    _errorMessage.value = "Voice clip exceeds 220 KB limit; please record a shorter reply."
                    _isSending.value = false
                    return@launch
                }
                val images = _replyImagesBase64.value
                repository.addReply(
                    postId = post.id,
                    authorName = user.displayName,
                    authorPhotoUrl = user.photoUrl,
                    textContent = "",
                    transcript = ready.transcript.trim().ifBlank { "Voice reply" },
                    audioBase64 = audioB64,
                    audioDurationMs = ready.durationMs,
                    imagePayloads = images,
                    parentReplyId = parentId,
                    postAuthorId = post.authorId,
                    audiencePartitionKey = post.audiencePartitionKey,
                    idempotencyReplyId = ready.draftId
                )
                ready.file.delete()
                recorderManager.discard()
                _voiceDraft.value = VoiceReplyDraftState.Idle
                _replyImagesBase64.value = emptyList()
                _replyingTo.value = null
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage ?: "Failed to send voice reply"
            } finally {
                _isSending.value = false
            }
        }
    }

    fun toggleReplyLike(reply: PostReply) {
        val wasLiked = reply.id in _likedReplyIds.value
        _likedReplyIds.update { if (wasLiked) it - reply.id else it + reply.id }
        viewModelScope.launch {
            runCatching { repository.toggleReplyLike(postId, reply.id) }
                .onFailure { err ->
                    _likedReplyIds.update { if (wasLiked) it + reply.id else it - reply.id }
                    _errorMessage.value = err.localizedMessage ?: "Could not update reply reaction"
                }
        }
    }

    fun deleteReply(replyId: String) {
        viewModelScope.launch {
            runCatching { repository.deleteReply(postId, replyId) }
                .onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Could not delete reply"
                }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val st = _voiceDraft.value as? VoiceReplyDraftState.Recording ?: break
                if (st.isPaused) break
                val elapsed = recorderManager.currentElapsedMs(isPaused = false)
                _voiceDraft.value = VoiceReplyDraftState.Recording(elapsedMs = elapsed, isPaused = false)
                if (elapsed >= 44_500L) {
                    finishRecordingForPreview()
                    break
                }
                delay(150L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        playerManager.stop()
        recorderManager.discard()
        (_voiceDraft.value as? VoiceReplyDraftState.Ready)?.file?.delete()
    }

    companion object {
        const val PREVIEW_PLAYER_ID = "reply_draft_preview"
    }
}
