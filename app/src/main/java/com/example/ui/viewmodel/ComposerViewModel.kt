package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.TimeUtils
import com.example.data.rail.IndianRailCatalog
import com.example.data.repository.AudioPlayerManager
import com.example.data.repository.AudioRecorderManager
import com.example.data.repository.CommunityRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.ImageCompressor
import com.example.data.repository.TranslationCapabilityRegistry
import com.example.data.repository.TranslationLanguage
import com.example.domain.model.AudienceScope
import com.example.domain.model.CommunityPost
import com.example.domain.model.PlatformAssignment
import com.example.domain.model.PostCategories
import com.example.domain.model.UserAccount
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date

enum class ComposerMode {
    VOICE,
    TEXT
}

enum class RecordingPhase {
    IDLE,
    RECORDING,
    PAUSED,
    READY
}

data class ComposerUiState(
    val composerMode: ComposerMode = ComposerMode.VOICE,
    val recordingPhase: RecordingPhase = RecordingPhase.IDLE,
    val elapsedMs: Long = 0L,
    val recordedFile: File? = null,
    val textContent: String = "",
    val transcript: String = "",
    val detectedLanguage: String = "en",
    val isTranslatingDraft: Boolean = false,
    val translatedTargetName: String? = null,
    val category: String = PostCategories.ALL.first(),
    val isCustomCategory: Boolean = false,
    val customCategoryText: String = "",
    val audienceScope: AudienceScope = AudienceScope.TRAIN_JOURNEY,
    val eventOffsetMinutes: Int = 0,
    val customEventTimestampMs: Long? = null,
    val selectedImagesBase64: List<String> = emptyList(),
    val isTranscribing: Boolean = false,
    val isPublishing: Boolean = false,
    val uploadProgress: Float = 0f,
    val errorMessage: String? = null,
    val publishedPostId: String? = null
)

class ComposerViewModel(
    private val repository: CommunityRepository,
    private val aiRepository: GeminiAiRepository,
    private val recorderManager: AudioRecorderManager,
    private val playerManager: AudioPlayerManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ComposerUiState())
    val uiState: StateFlow<ComposerUiState> = _uiState.asStateFlow()

    val playbackState = playerManager.playbackState
    private var timerJob: Job? = null

    fun selectComposerMode(mode: ComposerMode) {
        if (_uiState.value.composerMode == mode) return
        playerManager.stop()
        _uiState.update { it.copy(composerMode = mode, errorMessage = null) }
    }

    fun translateComposerDraft(targetLanguage: TranslationLanguage) {
        val state = _uiState.value
        val source = when {
            state.textContent.isNotBlank() -> state.textContent
            state.composerMode == ComposerMode.VOICE && state.transcript.isNotBlank() -> state.transcript
            else -> ""
        }
        val audioFile = if (source.isBlank() && state.composerMode == ComposerMode.VOICE) state.recordedFile else null
        if ((source.isBlank() && audioFile == null) || state.isTranslatingDraft) {
            if (source.isBlank() && audioFile == null) {
                _uiState.update { it.copy(errorMessage = "Write text or record a voice note before translating.") }
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isTranslatingDraft = true, errorMessage = null) }
            val result = if (source.isNotBlank()) {
                aiRepository.translatePostText(
                    originalText = source,
                    sourceLanguage = state.detectedLanguage.ifBlank { "auto" },
                    targetLanguage = targetLanguage
                )
            } else {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { recorderManager.readBytes(audioFile!!) }.getOrNull()
                }
                if (bytes == null || bytes.isEmpty()) {
                    Result.failure(IllegalStateException("Recorded audio could not be read."))
                } else {
                    aiRepository.translateAudio(bytes, targetLanguage)
                }
            }
            result.onSuccess { tr ->
                _uiState.update { st ->
                    if (st.composerMode == ComposerMode.TEXT || st.textContent.isNotBlank()) {
                        st.copy(
                            isTranslatingDraft = false,
                            textContent = tr.translatedText,
                            detectedLanguage = targetLanguage.code,
                            translatedTargetName = targetLanguage.displayName
                        )
                    } else {
                        st.copy(
                            isTranslatingDraft = false,
                            transcript = tr.translatedText,
                            detectedLanguage = targetLanguage.code,
                            translatedTargetName = targetLanguage.displayName
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTranslatingDraft = false,
                        errorMessage = err.localizedMessage ?: "Fast translation failed. Try again."
                    )
                }
            }
        }
    }

    fun updateTextContent(text: String) {
        _uiState.update { it.copy(textContent = text, errorMessage = null) }
    }

    fun updateTranscript(text: String) {
        _uiState.update { it.copy(transcript = text, errorMessage = null) }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(category = category, isCustomCategory = false, errorMessage = null) }
    }

    fun selectCustomCategory() {
        _uiState.update { it.copy(isCustomCategory = true, errorMessage = null) }
    }

    fun updateCustomCategoryText(text: String) {
        _uiState.update { it.copy(customCategoryText = text.take(64), errorMessage = null) }
    }

    fun selectAudienceScope(scope: AudienceScope) {
        _uiState.update { it.copy(audienceScope = scope, errorMessage = null) }
    }

    fun setEventOffsetMinutes(minutes: Int) {
        _uiState.update { it.copy(eventOffsetMinutes = minutes, customEventTimestampMs = null) }
    }

    fun setCustomEventTimestampMs(epochMs: Long) {
        val clamped = epochMs.coerceAtMost(System.currentTimeMillis())
        _uiState.update { it.copy(customEventTimestampMs = clamped) }
    }

    fun startRecording() {
        try {
            playerManager.stop()
            val file = recorderManager.startRecording()
            _uiState.update {
                it.copy(
                    recordingPhase = RecordingPhase.RECORDING,
                    elapsedMs = 0L,
                    recordedFile = file,
                    errorMessage = null
                )
            }
            startTimer()
        } catch (e: Exception) {
            _uiState.update {
                it.copy(errorMessage = e.localizedMessage ?: "Unable to start microphone recording")
            }
        }
    }

    fun pauseRecording() {
        if (_uiState.value.recordingPhase != RecordingPhase.RECORDING) return
        recorderManager.pauseRecording()
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                recordingPhase = RecordingPhase.PAUSED,
                elapsedMs = recorderManager.currentElapsedMs(isPaused = true)
            )
        }
    }

    fun resumeRecording() {
        if (_uiState.value.recordingPhase != RecordingPhase.PAUSED) return
        recorderManager.resumeRecording()
        _uiState.update { it.copy(recordingPhase = RecordingPhase.RECORDING) }
        startTimer()
    }

    fun stopAndPreparePreview() {
        val wasPaused = _uiState.value.recordingPhase == RecordingPhase.PAUSED
        timerJob?.cancel()
        val (file, duration) = recorderManager.stopRecording(wasPaused)
        _uiState.update {
            it.copy(
                recordingPhase = if (file != null) RecordingPhase.READY else RecordingPhase.IDLE,
                recordedFile = file,
                elapsedMs = duration
            )
        }
        if (file != null) {
            transcribeRecordedAudio(file)
        }
    }

    fun previewRecordedAudio() {
        val file = _uiState.value.recordedFile ?: return
        playerManager.togglePlayFile("composer_preview", file)
    }

    fun deleteRecording() {
        timerJob?.cancel()
        playerManager.stop()
        recorderManager.discard()
        _uiState.update {
            it.copy(
                recordingPhase = RecordingPhase.IDLE,
                elapsedMs = 0L,
                recordedFile = null,
                transcript = "",
                isTranscribing = false
            )
        }
    }

    fun retryTranscription() {
        val file = _uiState.value.recordedFile ?: return
        if (_uiState.value.isTranscribing) return
        transcribeRecordedAudio(file)
    }

    private fun transcribeRecordedAudio(file: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTranscribing = true, errorMessage = null) }
            val bytes = withContext(Dispatchers.IO) {
                runCatching { recorderManager.readBytes(file) }.getOrNull()
            }
            if (bytes == null || bytes.isEmpty()) {
                _uiState.update { it.copy(isTranscribing = false) }
                return@launch
            }
            val result = aiRepository.transcribeAudio(bytes)
            result.onSuccess { tr ->
                _uiState.update {
                    it.copy(
                        isTranscribing = false,
                        transcript = tr.transcript,
                        detectedLanguage = tr.detectedLanguageCode
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTranscribing = false,
                        errorMessage = "Voice saved, auto-transcript unavailable: ${err.localizedMessage}. Tap Retry AI Transcript or type a summary below."
                    )
                }
            }
        }
    }

    fun attachImages(context: Context, uris: List<Uri>) {
        viewModelScope.launch {
            val existing = _uiState.value.selectedImagesBase64.toMutableList()
            for (uri in uris) {
                if (existing.size >= 3) break
                val compressed = ImageCompressor.compressUriToBase64(context, uri)
                if (compressed != null) existing.add(compressed)
            }
            _uiState.update { it.copy(selectedImagesBase64 = existing.take(3)) }
        }
    }

    fun removeImageAt(index: Int) {
        _uiState.update { state ->
            state.copy(selectedImagesBase64 = state.selectedImagesBase64.filterIndexed { i, _ -> i != index })
        }
    }

    fun publishPost(
        userAccount: UserAccount,
        confirmedAssignment: PlatformAssignment? = null,
        onPublished: () -> Unit
    ) {
        val state = _uiState.value
        val isVoiceMode = state.composerMode == ComposerMode.VOICE
        val hasAudio = isVoiceMode && state.recordedFile != null && state.elapsedMs > 400L
        val hasText = state.textContent.isNotBlank() || (isVoiceMode && state.transcript.isNotBlank())
        val resolvedCategory = if (state.isCustomCategory) {
            state.customCategoryText.trim().take(64)
        } else {
            state.category
        }
        if (state.isCustomCategory && resolvedCategory.length < 2) {
            _uiState.update { it.copy(errorMessage = "Enter a custom category (at least 2 characters).") }
            return
        }
        if (isVoiceMode && !hasAudio) {
            _uiState.update {
                it.copy(errorMessage = "Record a voice note first, or switch to Text Post.")
            }
            return
        }
        if (!isVoiceMode && state.textContent.isBlank() && state.selectedImagesBase64.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Write your post or attach a photo first.") }
            return
        }
        if (!hasAudio && !hasText && state.selectedImagesBase64.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Record a voice note, write text, or attach a photo first.") }
            return
        }

        val scope = state.audienceScope
        val train = IndianRailCatalog.findTrain(userAccount.activeTrainId)
        val resolvedTrainRunId = userAccount.activeTrainRunId.ifBlank {
            if (userAccount.activeTrainId.isNotBlank() && userAccount.activeServiceDate.isNotBlank()) {
                com.example.domain.model.TrainRun.buildId(
                    userAccount.activeTrainId,
                    userAccount.activeServiceDate,
                    userAccount.activeDirectionCode.ifBlank { train?.directionCode ?: "UP" }
                )
            } else ""
        }

        val resolvedPfStationCode = confirmedAssignment?.stationCode
            ?.takeIf { it.isNotBlank() }
            ?: userAccount.activeStationCode
        val resolvedPfNumber = confirmedAssignment?.platformNumber
            ?.takeIf { !it.isNullOrBlank() && !confirmedAssignment.isExpiredOrUnavailable() }
            ?: userAccount.activePlatformNumber
        val resolvedPlatformKey = if (resolvedPfStationCode.isNotBlank() && resolvedPfNumber.isNotBlank()) {
            com.example.domain.model.platformPartitionKey(resolvedPfStationCode, resolvedPfNumber)
        } else {
            userAccount.activePlatformKey
        }

        val resolvedSwStationCode = userAccount.activeStationCode.trim().uppercase()
        val partitionKey = when (scope) {
            AudienceScope.TRAIN_JOURNEY, AudienceScope.COACH -> {
                if (!userAccount.hasActiveTrain()) {
                    _uiState.update { it.copy(errorMessage = "Check into a train journey first to post here.") }
                    return
                }
                if (scope == AudienceScope.COACH && userAccount.activeCoach.isBlank()) {
                    _uiState.update { it.copy(errorMessage = "Add a coach number to your journey to post coach-only updates.") }
                    return
                }
                userAccount.activeTrainKey
            }
            AudienceScope.STATION_WIDE -> {
                if (!userAccount.hasActiveStationWide() && !userAccount.hasActivePlatform()) {
                    _uiState.update { it.copy(errorMessage = "Check into a railway station first to post Station-Wide updates.") }
                    return
                }
                userAccount.activeStationWideKey.ifBlank {
                    com.example.domain.model.stationWidePartitionKey(resolvedSwStationCode)
                }
            }
            AudienceScope.STATION_PLATFORM -> {
                if (!userAccount.hasActivePlatform()) {
                    _uiState.update { it.copy(errorMessage = "Check into a station platform first to post here.") }
                    return
                }
                userAccount.activePlatformKey
            }
            AudienceScope.TRAIN_AT_PLATFORM -> {
                val hasConfirmedAssignment = confirmedAssignment != null &&
                    !confirmedAssignment.isExpiredOrUnavailable()
                if (!userAccount.hasActiveTrain() || resolvedTrainRunId.isBlank()) {
                    _uiState.update {
                        it.copy(errorMessage = "Check into an active train journey first for Train-at-Platform updates.")
                    }
                    return
                }
                if (!hasConfirmedAssignment || resolvedPlatformKey.isBlank()) {
                    _uiState.update {
                        it.copy(errorMessage = "Train-at-Platform requires a confirmed live platform assignment at this stop.")
                    }
                    return
                }
                com.example.domain.model.trainAtPlatformPartitionKey(resolvedTrainRunId, resolvedPlatformKey)
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isPublishing = true, uploadProgress = 0.25f, errorMessage = null) }
            try {
                val audioBytes = if (isVoiceMode) {
                    state.recordedFile?.let { file ->
                        withContext(Dispatchers.IO) { recorderManager.readBytes(file) }
                    }
                } else null
                if (isVoiceMode && (audioBytes == null || audioBytes.size > 260_000)) {
                    _uiState.update {
                        it.copy(
                            isPublishing = false,
                            uploadProgress = 0f,
                            errorMessage = if (audioBytes == null) {
                                "Voice recording unavailable. Please record again."
                            } else {
                                "Voice clip exceeds 260 KB limit. Please record a slightly shorter clip."
                            }
                        )
                    }
                    return@launch
                }
                val audioB64 = audioBytes?.let { bytes ->
                    recorderManager.encodeBase64(bytes)
                }.orEmpty()
                val totalImagesChars = state.selectedImagesBase64.sumOf { it.length }
                if (audioB64.length + totalImagesChars > 650_000) {
                    _uiState.update {
                        it.copy(
                            isPublishing = false,
                            uploadProgress = 0f,
                            errorMessage = "Voice note + photos are too large together. Remove one photo or record a shorter clip."
                        )
                    }
                    return@launch
                }
                _uiState.update { it.copy(uploadProgress = 0.6f) }

                val mediaAssets = buildList {
                    if (isVoiceMode && audioB64.isNotBlank() && audioBytes != null) {
                        add(
                            com.example.domain.model.MediaAsset(
                                id = java.util.UUID.randomUUID().toString(),
                                mimeType = "audio/mp4",
                                durationMs = state.elapsedMs,
                                sizeBytes = audioBytes.size.toLong(),
                                processingStatus = "READY"
                            )
                        )
                    }
                    state.selectedImagesBase64.forEach { img ->
                        add(
                            com.example.domain.model.MediaAsset(
                                id = java.util.UUID.randomUUID().toString(),
                                mimeType = "image/jpeg",
                                durationMs = 0L,
                                sizeBytes = img.length.toLong(),
                                processingStatus = "READY"
                            )
                        )
                    }
                }

                val station = IndianRailCatalog.findStation(
                    if (scope == AudienceScope.TRAIN_AT_PLATFORM) resolvedPfStationCode else userAccount.activeStationCode
                )
                val eventMillis = state.customEventTimestampMs
                    ?: (System.currentTimeMillis() - state.eventOffsetMinutes * 60_000L)
                val eventAt = Timestamp(Date(eventMillis))
                val defaultExpiryMs = System.currentTimeMillis() + TimeUtils.expiryMillisForCategory(resolvedCategory)
                val finalExpiryMs = if (scope == AudienceScope.TRAIN_AT_PLATFORM && confirmedAssignment != null) {
                    minOf(defaultExpiryMs, confirmedAssignment.expiresAtMillis)
                } else {
                    defaultExpiryMs
                }
                val expiresAt = Timestamp(Date(finalExpiryMs))

                val tapStopSeq = if (scope == AudienceScope.TRAIN_AT_PLATFORM) {
                    train?.stops?.firstOrNull {
                        it.stationCode.equals(resolvedPfStationCode, ignoreCase = true)
                    }?.stopSequence ?: userAccount.activeBoardingSeq
                } else 0

                val isTrainScoped = scope == AudienceScope.TRAIN_JOURNEY ||
                    scope == AudienceScope.COACH ||
                    scope == AudienceScope.TRAIN_AT_PLATFORM

                val post = CommunityPost(
                    authorId = userAccount.userId,
                    authorName = userAccount.displayName.ifBlank { "Passenger" },
                    authorPhotoUrl = userAccount.photoUrl,
                    audienceScope = scope.wireValue,
                    audiencePartitionKey = partitionKey,
                    trainKey = if (isTrainScoped) userAccount.activeTrainKey else "",
                    trainRunId = if (isTrainScoped) resolvedTrainRunId else "",
                    platformKey = when (scope) {
                        AudienceScope.STATION_PLATFORM -> userAccount.activePlatformKey
                        AudienceScope.TRAIN_AT_PLATFORM -> resolvedPlatformKey
                        else -> ""
                    },
                    platformConfirmed = scope == AudienceScope.TRAIN_AT_PLATFORM,
                    trainId = if (isTrainScoped) userAccount.activeTrainId else "",
                    trainName = if (isTrainScoped) train?.name.orEmpty() else "",
                    serviceDate = if (isTrainScoped) userAccount.activeServiceDate else "",
                    boardingSeq = when (scope) {
                        AudienceScope.STATION_PLATFORM, AudienceScope.STATION_WIDE -> 0
                        AudienceScope.TRAIN_AT_PLATFORM -> tapStopSeq
                        else -> userAccount.activeBoardingSeq
                    },
                    destinationSeq = when (scope) {
                        AudienceScope.STATION_PLATFORM, AudienceScope.STATION_WIDE -> 0
                        AudienceScope.TRAIN_AT_PLATFORM -> tapStopSeq
                        else -> userAccount.activeDestinationSeq
                    },
                    legIds = if (scope == AudienceScope.TRAIN_JOURNEY || scope == AudienceScope.COACH) {
                        com.example.domain.model.computeRouteLegs(
                            userAccount.activeBoardingSeq,
                            userAccount.activeDestinationSeq
                        )
                    } else {
                        emptyList()
                    },
                    coach = if (scope == AudienceScope.COACH) userAccount.activeCoach else "",
                    stationCode = when (scope) {
                        AudienceScope.STATION_PLATFORM, AudienceScope.STATION_WIDE -> resolvedSwStationCode
                        AudienceScope.TRAIN_AT_PLATFORM -> resolvedPfStationCode
                        else -> ""
                    },
                    stationName = when (scope) {
                        AudienceScope.STATION_PLATFORM, AudienceScope.STATION_WIDE, AudienceScope.TRAIN_AT_PLATFORM ->
                            station?.name.orEmpty()
                        else -> ""
                    },
                    platformNumber = when (scope) {
                        AudienceScope.STATION_PLATFORM -> userAccount.activePlatformNumber
                        AudienceScope.TRAIN_AT_PLATFORM -> resolvedPfNumber
                        else -> ""
                    },
                    category = resolvedCategory,
                    textContent = state.textContent.trim(),
                    transcript = if (isVoiceMode) state.transcript.trim() else "",
                    detectedLanguage = state.detectedLanguage,
                    audioBase64 = audioB64,
                    audioDurationMs = if (isVoiceMode) state.elapsedMs else 0L,
                    imagePayloads = state.selectedImagesBase64,
                    mediaAssets = mediaAssets,
                    eventAt = eventAt,
                    expiresAt = expiresAt
                )

                val postId = repository.publishPost(post)
                _uiState.update { it.copy(uploadProgress = 1f) }
                deleteRecording()
                _uiState.value = ComposerUiState(composerMode = state.composerMode, publishedPostId = postId)
                onPublished()
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isPublishing = false,
                        uploadProgress = 0f,
                        errorMessage = e.localizedMessage ?: "Failed to publish post"
                    )
                }
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val elapsed = recorderManager.currentElapsedMs(isPaused = false)
                _uiState.update { it.copy(elapsedMs = elapsed) }
                if (elapsed >= 44_000L) {
                    stopAndPreparePreview()
                    break
                }
                delay(200L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        recorderManager.discard()
    }
}
