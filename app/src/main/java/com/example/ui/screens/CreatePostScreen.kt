package com.example.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.TimeUtils
import com.example.core.rememberDecodedBase64Bitmap
import com.example.domain.model.AudienceScope
import com.example.domain.model.PostCategories
import com.example.domain.model.UserAccount
import com.example.ui.components.LanguageSelectorSheet
import com.example.ui.viewmodel.ComposerMode
import com.example.ui.viewmodel.ComposerViewModel
import com.example.ui.viewmodel.RecordingPhase
import com.google.firebase.Timestamp
import java.util.Calendar
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatePostScreen(
    userAccount: UserAccount?,
    liveAssignment: com.example.domain.model.PlatformAssignment?,
    composerViewModel: ComposerViewModel,
    onPublished: () -> Unit
) {
    val context = LocalContext.current
    val uiState by composerViewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by composerViewModel.playbackState.collectAsStateWithLifecycle()
    var showComposerTranslateSheet by remember { mutableStateOf(false) }
    var composerTranslateInitialTab by remember { mutableStateOf(1) } // 1 = Indian Local, 2 = Global

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            composerViewModel.startRecording()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            composerViewModel.attachImages(context, uris)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Create Post",
                style = MaterialTheme.typography.headlineMedium
            )

            // Clean Switcher between Voice Post and Text Post
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("composer_mode_switcher")
            ) {
                SegmentedButton(
                    selected = uiState.composerMode == ComposerMode.VOICE,
                    onClick = { composerViewModel.selectComposerMode(ComposerMode.VOICE) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("composer_mode_voice")
                ) {
                    Text("Voice Post")
                }
                SegmentedButton(
                    selected = uiState.composerMode == ComposerMode.TEXT,
                    onClick = { composerViewModel.selectComposerMode(ComposerMode.TEXT) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("composer_mode_text")
                ) {
                    Text("Text Post")
                }
            }

            // Audience Scope Selector
            Text("Target Community Audience", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val hasConfirmedTap = userAccount?.hasActiveTrain() == true &&
                    liveAssignment != null && !liveAssignment.isExpiredOrUnavailable()

                AudienceScope.entries.forEach { scope ->
                    val available = when (scope) {
                        AudienceScope.TRAIN_JOURNEY -> userAccount?.hasActiveTrain() == true
                        AudienceScope.COACH -> userAccount?.hasActiveTrain() == true && !userAccount.activeCoach.isNullOrBlank()
                        AudienceScope.STATION_WIDE ->
                            userAccount?.hasActiveStationWide() == true || userAccount?.hasActivePlatform() == true
                        AudienceScope.STATION_PLATFORM -> userAccount?.hasActivePlatform() == true
                        AudienceScope.TRAIN_AT_PLATFORM -> hasConfirmedTap
                    }
                    FilterChip(
                        selected = uiState.audienceScope == scope,
                        onClick = { composerViewModel.selectAudienceScope(scope) },
                        enabled = available,
                        label = {
                            Text(
                                when (scope) {
                                    AudienceScope.TRAIN_JOURNEY ->
                                        "Train ${userAccount?.activeTrainId?.ifBlank { "—" } ?: "—"}"
                                    AudienceScope.COACH ->
                                        "Coach ${userAccount?.activeCoach?.ifBlank { "—" } ?: "—"}"
                                    AudienceScope.STATION_WIDE ->
                                        "${userAccount?.activeStationCode?.ifBlank { "Station" } ?: "Station"} Concourse"
                                    AudienceScope.STATION_PLATFORM ->
                                        "${userAccount?.activeStationCode?.ifBlank { "Station" } ?: "Station"} PF ${userAccount?.activePlatformNumber?.ifBlank { "—" } ?: "—"}"
                                    AudienceScope.TRAIN_AT_PLATFORM ->
                                        if (hasConfirmedTap && liveAssignment != null) {
                                            "${userAccount?.activeTrainId} @ ${liveAssignment.stationCode} PF ${liveAssignment.platformNumber}"
                                        } else {
                                            "Train at Platform (Requires Live PF)"
                                        }
                                }
                            )
                        },
                        modifier = Modifier.testTag("scope_chip_${scope.wireValue}")
                    )
                }
            }

            if (uiState.composerMode == ComposerMode.VOICE) {
                // Optional short text shown above the voice note on the feed
                OutlinedTextField(
                    value = uiState.textContent,
                    onValueChange = { composerViewModel.updateTextContent(it) },
                    label = { Text("Text above voice note (optional)") },
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("post_text_input")
                )

                // Voice Recorder Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Voice Recorder", style = MaterialTheme.typography.titleMedium)
                            Surface(
                                color = if (uiState.recordingPhase == RecordingPhase.RECORDING) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "${TimeUtils.formatDurationMs(uiState.elapsedMs)} / 00:45",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (uiState.recordingPhase) {
                                RecordingPhase.IDLE -> {
                                    Button(
                                        onClick = {
                                            val hasPerm = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasPerm) {
                                                composerViewModel.startRecording()
                                            } else {
                                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                            .testTag("record_voice_button")
                                    ) {
                                        Icon(Icons.Default.Mic, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Record Voice Note")
                                    }
                                }
                                RecordingPhase.RECORDING -> {
                                    OutlinedButton(
                                        onClick = { composerViewModel.pauseRecording() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Icon(Icons.Default.Pause, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Pause")
                                    }
                                    Button(
                                        onClick = { composerViewModel.stopAndPreparePreview() },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Icon(Icons.Default.Stop, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Finish")
                                    }
                                }
                                RecordingPhase.PAUSED -> {
                                    Button(
                                        onClick = { composerViewModel.resumeRecording() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Icon(Icons.Default.Mic, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Resume")
                                    }
                                    OutlinedButton(
                                        onClick = { composerViewModel.stopAndPreparePreview() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Icon(Icons.Default.Stop, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Done")
                                    }
                                }
                                RecordingPhase.READY -> {
                                    val previewPlaying = playbackState.playingId == "composer_preview" && playbackState.isPlaying
                                    Button(
                                        onClick = { composerViewModel.previewRecordedAudio() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Icon(
                                            if (previewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = null
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (previewPlaying) "Stop Preview" else "Preview Voice")
                                    }
                                    OutlinedButton(
                                        onClick = { composerViewModel.deleteRecording() },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete voice recording")
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Delete")
                                    }
                                }
                            }
                        }

                        if (uiState.isTranscribing) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Generating transcript for search & translation...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        if (uiState.recordingPhase == RecordingPhase.READY || uiState.transcript.isNotBlank()) {
                            OutlinedTextField(
                                value = uiState.transcript,
                                onValueChange = { composerViewModel.updateTranscript(it) },
                                label = { Text("Search & translation transcript (original audio intact)") },
                                minLines = 2,
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("transcript_edit_input")
                            )
                            if (uiState.recordingPhase == RecordingPhase.READY && !uiState.isTranscribing) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = { composerViewModel.retryTranscription() },
                                        modifier = Modifier.testTag("retry_transcript_btn")
                                    ) {
                                        Text("Retry AI Transcript")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Dedicated long-form Text Post editor (unlimited words)
                val wordCount = remember(uiState.textContent) {
                    uiState.textContent.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                }
                OutlinedTextField(
                    value = uiState.textContent,
                    onValueChange = { composerViewModel.updateTextContent(it) },
                    label = { Text("Write your post (any length, no word limit)") },
                    placeholder = { Text("Share coach updates, helpful railway tips, or detailed travel notes...") },
                    minLines = 6,
                    maxLines = 18,
                    supportingText = { Text("$wordCount words • ${uiState.textContent.length} characters") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("post_text_input")
                )
            }

            // Fast Indian Local & Global Language Translation before publishing
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Fast Translate & Post",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        if (uiState.isTranslatingDraft) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else if (!uiState.translatedTargetName.isNullOrBlank()) {
                            Text(
                                text = "Translated -> ${uiState.translatedTargetName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                composerTranslateInitialTab = 1
                                showComposerTranslateSheet = true
                            },
                            enabled = !uiState.isTranslatingDraft,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("composer_translate_indian_btn")
                        ) {
                            Text("Indian Languages", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                composerTranslateInitialTab = 2
                                showComposerTranslateSheet = true
                            },
                            enabled = !uiState.isTranslatingDraft,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("composer_translate_global_btn")
                        ) {
                            Text("Global Languages", maxLines = 1)
                        }
                    }
                }
            }

            // Photo Picker (Zero storage permissions needed!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = uiState.selectedImagesBase64.size < 3,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pick_photos_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Photos (${uiState.selectedImagesBase64.size}/3)")
                }
            }

            if (uiState.selectedImagesBase64.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    uiState.selectedImagesBase64.forEachIndexed { idx, b64 ->
                        val bmp = rememberDecodedBase64Bitmap(rawOrDataUri = b64, maxDimPx = 256)
                        if (bmp != null) {
                            Box {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "Selected photo ${idx + 1}",
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(MaterialTheme.shapes.small),
                                    contentScale = ContentScale.Crop
                                )
                                IconButton(
                                    onClick = { composerViewModel.removeImageAt(idx) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(28.dp)
                                ) {
                                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove photo", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Category Selection (includes Custom option with live input)
            Text("Category", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PostCategories.ALL.forEach { cat ->
                    FilterChip(
                        selected = !uiState.isCustomCategory && uiState.category == cat,
                        onClick = { composerViewModel.selectCategory(cat) },
                        label = { Text(cat) }
                    )
                }
                FilterChip(
                    selected = uiState.isCustomCategory,
                    onClick = { composerViewModel.selectCustomCategory() },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Custom") },
                    modifier = Modifier.testTag("category_chip_custom")
                )
            }
            if (uiState.isCustomCategory) {
                OutlinedTextField(
                    value = uiState.customCategoryText,
                    onValueChange = { composerViewModel.updateCustomCategoryText(it) },
                    label = { Text("Enter custom category (e.g., AC Issue, Luggage, Medical)") },
                    singleLine = true,
                    supportingText = { Text("${uiState.customCategoryText.length}/64 characters") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_category_input")
                )
            }

            // Event Time Selector ("When did this happen?")
            Text("When did this happen?", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0 to "Just now",
                    15 to "15m ago",
                    30 to "30m ago",
                    60 to "1h ago",
                    180 to "3h ago"
                ).forEach { (mins, label) ->
                    FilterChip(
                        selected = uiState.customEventTimestampMs == null && uiState.eventOffsetMinutes == mins,
                        onClick = { composerViewModel.setEventOffsetMinutes(mins) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("when_preset_$mins")
                    )
                }
                FilterChip(
                    selected = uiState.customEventTimestampMs != null,
                    onClick = {
                        val cal = Calendar.getInstance(TimeUtils.IST_TIMEZONE).apply {
                            timeInMillis = uiState.customEventTimestampMs
                                ?: (System.currentTimeMillis() - uiState.eventOffsetMinutes * 60_000L)
                        }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                val picked = Calendar.getInstance(TimeUtils.IST_TIMEZONE).apply {
                                    set(y, m, d, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), 0)
                                }
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        picked.set(Calendar.HOUR_OF_DAY, hour)
                                        picked.set(Calendar.MINUTE, minute)
                                        composerViewModel.setCustomEventTimestampMs(picked.timeInMillis)
                                    },
                                    cal.get(Calendar.HOUR_OF_DAY),
                                    cal.get(Calendar.MINUTE),
                                    true
                                ).show()
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).apply {
                            datePicker.maxDate = System.currentTimeMillis()
                        }.show()
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Pick Date & Time") },
                    modifier = Modifier.testTag("when_custom_time_chip")
                )
            }
            val effectiveIncidentMs = uiState.customEventTimestampMs
                ?: (System.currentTimeMillis() - uiState.eventOffsetMinutes * 60_000L)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = MaterialTheme.shapes.small
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Incident recorded at: ${TimeUtils.formatIstDateTime(Timestamp(Date(effectiveIncidentMs)))}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (uiState.isPublishing) {
                LinearProgressIndicator(
                    progress = { uiState.uploadProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                Text(
                    text = uiState.errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Button(
                onClick = {
                    val account = userAccount ?: return@Button
                    composerViewModel.publishPost(account, liveAssignment, onPublished)
                },
                enabled = !uiState.isPublishing && userAccount != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("publish_post_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (uiState.isPublishing) "Publishing..." else "Publish to Community")
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showComposerTranslateSheet) {
        LanguageSelectorSheet(
            selectedCode = uiState.detectedLanguage,
            initialTab = composerTranslateInitialTab,
            onSelectLanguage = { lang -> composerViewModel.translateComposerDraft(lang) },
            onDismiss = { showComposerTranslateSheet = false }
        )
    }
}
