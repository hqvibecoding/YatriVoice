package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.TimeUtils
import com.example.core.rememberDecodedBase64Bitmap
import com.example.data.repository.PlaybackState
import com.example.data.repository.TranslationCapabilityRegistry
import com.example.domain.model.CommunityPost
import com.example.domain.model.PostReply
import com.example.domain.model.UserAccount
import com.example.ui.components.AvatarImage
import com.example.ui.components.SkeletonCompactRow
import com.example.ui.components.VoiceNotePlayerPill
import com.example.ui.components.WaveformBarStrip
import com.example.ui.viewmodel.ReplyComposerMode
import com.example.ui.viewmodel.ThreadViewModel
import com.example.ui.viewmodel.VoiceReplyDraftState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadSheet(
    post: CommunityPost,
    userAccount: UserAccount,
    threadViewModel: ThreadViewModel,
    playbackState: PlaybackState,
    onToggleAudio: (String, String) -> Unit,
    onOpenPublicProfile: (String) -> Unit,
    onDeletePost: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val replies by threadViewModel.replies.collectAsStateWithLifecycle()
    val isLoadingReplies by threadViewModel.isLoadingReplies.collectAsStateWithLifecycle()
    val replyMode by threadViewModel.replyMode.collectAsStateWithLifecycle()
    val voiceDraft by threadViewModel.voiceDraft.collectAsStateWithLifecycle()
    val replyingTo by threadViewModel.replyingTo.collectAsStateWithLifecycle()
    val likedReplyIds by threadViewModel.likedReplyIds.collectAsStateWithLifecycle()
    val replyImages by threadViewModel.replyImagesBase64.collectAsStateWithLifecycle()
    val isSending by threadViewModel.isSending.collectAsStateWithLifecycle()
    val errorMsg by threadViewModel.errorMessage.collectAsStateWithLifecycle()

    var replyText by remember { mutableStateOf("") }
    var showDeletePostConfirm by remember { mutableStateOf(false) }
    val expandedParents = remember { mutableStateMapOf<String, Boolean>() }

    val allReplyIds = remember(replies) { replies.map { it.id }.toSet() }
    val topLevelReplies = remember(replies, allReplyIds) {
        replies.filter { it.parentReplyId.isBlank() || it.parentReplyId !in allReplyIds }
    }
    val childrenByParent = remember(replies, allReplyIds) {
        replies.filter { it.parentReplyId.isNotBlank() && it.parentReplyId in allReplyIds }
            .groupBy { it.parentReplyId }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) threadViewModel.startVoiceReply()
    }

    val replyPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            threadViewModel.attachReplyImages(context, uris)
        }
    }

    val isPostPlaying = playbackState.playingId == post.id && playbackState.isPlaying
    val postProgress = if (isPostPlaying && playbackState.durationMs > 0) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Original Post Header: Profile Photo, Name + Short Time, Concise Detail, Voice Note
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenPublicProfile(post.authorId) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarImage(
                        photoUrl = post.authorPhotoUrl,
                        displayName = post.authorName,
                        size = 42.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = post.authorName.ifBlank { "Rail Passenger" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = "• ${TimeUtils.formatShortRelativeTime(post.createdAt)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (post.textContent.isNotBlank()) {
                Text(
                    text = post.textContent,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (post.audioBase64.isNotBlank() || post.audioDurationMs > 0L) {
                val origLang = TranslationCapabilityRegistry.resolveOrFallback(post.detectedLanguage)
                VoiceNotePlayerPill(
                    seed = post.id,
                    durationMs = post.audioDurationMs,
                    isPlaying = isPostPlaying,
                    progress = postProgress,
                    enabled = post.audioBase64.isNotBlank(),
                    languageBadge = origLang.code,
                    onTogglePlay = { onToggleAudio(post.id, post.audioBase64) }
                )
            }

            if (post.repostCommentary.isNotBlank()) {
                Text(
                    text = post.repostCommentary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "Replies (${replies.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 330.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isLoadingReplies && topLevelReplies.isEmpty()) {
                    items(2) {
                        SkeletonCompactRow()
                    }
                } else if (topLevelReplies.isEmpty()) {
                    item {
                        Text(
                            text = "No replies yet. Start the conversation with a text or voice reply.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                } else {
                    items(topLevelReplies, key = { it.id }) { reply ->
                        val childList = childrenByParent[reply.id].orEmpty()
                        val isExpanded = expandedParents[reply.id] ?: true
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThreadedReplyItem(
                                reply = reply,
                                currentUserId = userAccount.userId,
                                playbackState = playbackState,
                                isLiked = reply.id in likedReplyIds,
                                childCount = childList.size,
                                childrenExpanded = isExpanded,
                                onToggleExpandChildren = {
                                    expandedParents[reply.id] = !isExpanded
                                },
                                onToggleAudio = {
                                    onToggleAudio("reply_${reply.id}", reply.audioBase64)
                                },
                                onReplyClick = { threadViewModel.setReplyingTo(reply) },
                                onLikeClick = { threadViewModel.toggleReplyLike(reply) },
                                onDeleteClick = { threadViewModel.deleteReply(reply.id) },
                                onAuthorClick = { onOpenPublicProfile(reply.authorId) }
                            )

                            if (isExpanded && childList.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.padding(start = 38.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    childList.forEach { child ->
                                        ThreadedReplyItem(
                                            reply = child,
                                            currentUserId = userAccount.userId,
                                            playbackState = playbackState,
                                            isLiked = child.id in likedReplyIds,
                                            childCount = 0,
                                            childrenExpanded = false,
                                            onToggleExpandChildren = {},
                                            onToggleAudio = {
                                                onToggleAudio("reply_${child.id}", child.audioBase64)
                                            },
                                            onReplyClick = { threadViewModel.setReplyingTo(reply) },
                                            onLikeClick = { threadViewModel.toggleReplyLike(child) },
                                            onDeleteClick = { threadViewModel.deleteReply(child.id) },
                                            onAuthorClick = { onOpenPublicProfile(child.authorId) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            HorizontalDivider()

            if (replyingTo != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Replying to ${replyingTo?.authorName}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        IconButton(
                            onClick = { threadViewModel.setReplyingTo(null) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel reply target", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Text vs Voice Reply Mode Switcher
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = replyMode == ReplyComposerMode.TEXT,
                    onClick = { threadViewModel.setReplyMode(ReplyComposerMode.TEXT) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("reply_mode_text")
                ) {
                    Text("Text Reply")
                }
                SegmentedButton(
                    selected = replyMode == ReplyComposerMode.VOICE,
                    onClick = { threadViewModel.setReplyMode(ReplyComposerMode.VOICE) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("reply_mode_voice")
                ) {
                    Text("Voice Reply")
                }
            }

            // Selected Reply Photos Preview Strip (shared for both Text Reply and Voice Reply)
            if (replyImages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    replyImages.forEachIndexed { idx, b64 ->
                        val bmp = rememberDecodedBase64Bitmap(rawOrDataUri = b64, maxDimPx = 192)
                        if (bmp != null) {
                            Box {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "Reply photo ${idx + 1}",
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(MaterialTheme.shapes.small),
                                    contentScale = ContentScale.Crop
                                )
                                IconButton(
                                    onClick = { threadViewModel.removeReplyImageAt(idx) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(22.dp)
                                ) {
                                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove photo", modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (replyMode == ReplyComposerMode.TEXT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            replyPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = replyImages.size < 3 && !isSending,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("reply_pick_photo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = "Attach photos to reply",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text("Write a reply...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reply_text_input")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            val toSend = replyText
                            replyText = ""
                            threadViewModel.sendTextReply(post, userAccount, toSend)
                        },
                        enabled = (replyText.isNotBlank() || replyImages.isNotEmpty()) && !isSending,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_reply_button")
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send text reply",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else {
                VoiceReplyComposerControls(
                    draftState = voiceDraft,
                    playbackState = playbackState,
                    isSending = isSending,
                    attachedPhotosCount = replyImages.size,
                    onPickPhotos = {
                        replyPhotoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onStartRecord = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) threadViewModel.startVoiceReply()
                        else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onPause = { threadViewModel.pauseVoiceReply() },
                    onResume = { threadViewModel.resumeVoiceReply() },
                    onFinishToPreview = { threadViewModel.finishRecordingForPreview() },
                    onTogglePreview = { threadViewModel.togglePreviewPlayback() },
                    onUpdateTranscript = { threadViewModel.updateDraftTranscript(it) },
                    onRetryTranscribe = { threadViewModel.retryTranscription() },
                    onDiscard = { threadViewModel.discardVoiceReply() },
                    onSend = { threadViewModel.sendVoiceReply(post, userAccount) }
                )
            }
        }
    }

    if (showDeletePostConfirm) {
        AlertDialog(
            onDismissRequest = { showDeletePostConfirm = false },
            title = { Text("Delete Post?") },
            text = { Text("This permanently removes your post and its voice note everywhere.") },
            confirmButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeletePostConfirm = false
                        onDeletePost(post.id)
                        onDismiss()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeletePostConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun VoiceReplyComposerControls(
    draftState: VoiceReplyDraftState,
    playbackState: PlaybackState,
    isSending: Boolean,
    attachedPhotosCount: Int,
    onPickPhotos: () -> Unit,
    onStartRecord: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinishToPreview: () -> Unit,
    onTogglePreview: () -> Unit,
    onUpdateTranscript: (String) -> Unit,
    onRetryTranscribe: () -> Unit,
    onDiscard: () -> Unit,
    onSend: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (draftState) {
                is VoiceReplyDraftState.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onStartRecord,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("voice_reply_record_btn")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Record Voice Reply (45s)")
                        }
                        OutlinedButton(
                            onClick = onPickPhotos,
                            enabled = attachedPhotosCount < 3,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_reply_pick_photo_btn")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Attach photo to voice reply", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("$attachedPhotosCount/3")
                        }
                    }
                }
                is VoiceReplyDraftState.Recording -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (draftState.isPaused) {
                                "Paused • ${TimeUtils.formatDurationMs(draftState.elapsedMs)}"
                            } else {
                                "Recording • ${TimeUtils.formatDurationMs(draftState.elapsedMs)}"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (draftState.isPaused) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = if (draftState.isPaused) onResume else onPause,
                                modifier = Modifier.testTag("voice_reply_pause_resume_btn")
                            ) {
                                Icon(
                                    imageVector = if (draftState.isPaused) Icons.Default.Mic else Icons.Default.Pause,
                                    contentDescription = if (draftState.isPaused) "Resume" else "Pause",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (draftState.isPaused) "Resume" else "Pause")
                            }
                            Button(
                                onClick = onFinishToPreview,
                                modifier = Modifier.testTag("voice_reply_stop_btn")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Finish recording", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Preview")
                            }
                            IconButton(
                                onClick = onDiscard,
                                modifier = Modifier.testTag("voice_reply_delete_recording_btn")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete recording", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                is VoiceReplyDraftState.Ready -> {
                    val isPreviewPlaying = playbackState.playingId == ThreadViewModel.PREVIEW_PLAYER_ID && playbackState.isPlaying
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onTogglePreview,
                                modifier = Modifier.testTag("voice_reply_preview_play_btn")
                            ) {
                                Icon(
                                    imageVector = if (isPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPreviewPlaying) "Pause preview" else "Preview recording",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column {
                                Text(
                                    text = "Ready to send • ${TimeUtils.formatDurationMs(draftState.durationMs)}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Original audio preserved",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onDiscard,
                            modifier = Modifier.testTag("voice_reply_discard_btn")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete voice draft", tint = MaterialTheme.colorScheme.error)
                        }
                    }

                    if (draftState.isTranscribing) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generating editable transcript...", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (!draftState.transcriptionError.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = draftState.transcriptionError,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRetryTranscribe) { Text("Retry") }
                        }
                    }

                    OutlinedTextField(
                        value = draftState.transcript,
                        onValueChange = onUpdateTranscript,
                        label = { Text("Editable transcript (does not alter audio)") },
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_reply_transcript_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onPickPhotos,
                            enabled = attachedPhotosCount < 3 && !isSending,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_reply_pick_photo_ready_btn")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Attach photo to voice reply", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("$attachedPhotosCount/3")
                        }
                        Button(
                            onClick = onSend,
                            enabled = !isSending,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("voice_reply_send_btn")
                        ) {
                            if (isSending) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Send Voice Reply")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadedReplyItem(
    reply: PostReply,
    currentUserId: String,
    playbackState: PlaybackState,
    isLiked: Boolean,
    childCount: Int,
    childrenExpanded: Boolean,
    onToggleExpandChildren: () -> Unit,
    onToggleAudio: () -> Unit,
    onReplyClick: () -> Unit,
    onLikeClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onAuthorClick: () -> Unit
) {
    val isOwnReply = reply.authorId == currentUserId
    val isPlaying = playbackState.playingId == "reply_${reply.id}" && playbackState.isPlaying
    val progress = if (isPlaying && playbackState.durationMs > 0) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reply_item_${reply.id}"),
        verticalAlignment = Alignment.Top
    ) {
        // Circular avatar
        Box(modifier = Modifier.clickable(onClick = onAuthorClick)) {
            AvatarImage(
                photoUrl = reply.authorPhotoUrl,
                displayName = reply.authorName,
                size = 34.dp,
                initialTextStyle = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Author + Time + Helpful Thumbs-Up counter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable(onClick = onAuthorClick)
                ) {
                    Text(
                        text = reply.authorName.ifBlank { "Rail Passenger" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isOwnReply) {
                        Text(
                            text = "(You)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = TimeUtils.formatIstTime(reply.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable(onClick = onLikeClick)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("reply_like_btn_${reply.id}")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                        contentDescription = "Like reply",
                        tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${reply.likesCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Rounded Voice Pill Bubble with Play Button + Waveform + Duration (when audio present)
            if (reply.audioBase64.isNotBlank() || reply.audioDurationMs > 0L) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleAudio,
                            enabled = reply.audioBase64.isNotBlank(),
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("reply_play_btn_${reply.id}")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause voice reply" else "Play voice reply",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        WaveformBarStrip(
                            seed = reply.id,
                            progress = progress,
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .padding(horizontal = 4.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = TimeUtils.formatDurationMs(reply.audioDurationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
            }

            // Text or Transcript body
            val body = reply.textContent.ifBlank { reply.transcript }
            if (body.isNotBlank()) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Attached Photos inside Reply
            if (reply.imagePayloads.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reply.imagePayloads.forEachIndexed { idx, imgB64 ->
                        val bmp = rememberDecodedBase64Bitmap(rawOrDataUri = imgB64, maxDimPx = 320)
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Reply photo ${idx + 1}",
                                modifier = Modifier
                                    .size(104.dp)
                                    .clip(MaterialTheme.shapes.small),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(104.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                    }
                }
            }

            // Reply action + Own-reply Delete icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = onReplyClick,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("nested_reply_btn_${reply.id}")
                    ) {
                        Text(
                            text = "Reply",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (childCount > 0) {
                        TextButton(
                            onClick = onToggleExpandChildren,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("toggle_children_btn_${reply.id}")
                        ) {
                            Text(
                                text = if (childrenExpanded) "— Hide $childCount replies" else "— Show $childCount replies",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (isOwnReply) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("delete_reply_btn_${reply.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete your reply",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
