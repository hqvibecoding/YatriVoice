package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.TimeUtils
import com.example.core.rememberDecodedBase64Bitmap
import com.example.data.repository.PlaybackState
import com.example.data.repository.PostEngagementCounters
import com.example.data.repository.ShareMetricsSummary
import com.example.data.repository.TranslationCapabilityRegistry
import com.example.data.repository.TranslationLanguage
import com.example.domain.model.AudienceScope
import com.example.domain.model.CommunityPost
import com.example.domain.model.IndianLanguage
import com.example.domain.model.PostReply
import com.example.domain.model.ShareActionType
import com.example.ui.viewmodel.TranslationUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostCard(
    post: CommunityPost,
    currentUserId: String,
    preferredLanguage: IndianLanguage,
    playbackState: PlaybackState,
    isLiked: Boolean,
    isSaved: Boolean,
    isReposted: Boolean,
    counters: PostEngagementCounters?,
    referencedMediaPost: CommunityPost? = null,
    translationState: TranslationUiState?,
    previewReplies: List<PostReply> = emptyList(),
    isHistoricalView: Boolean = false,
    showDetailedMetrics: Boolean = false,
    onToggleAudio: (String, String) -> Unit,
    onLike: (CommunityPost) -> Unit,
    onOpenLikesList: (CommunityPost) -> Unit,
    onOpenPublicProfile: (String) -> Unit,
    onOpenThread: (CommunityPost) -> Unit,
    onRepost: (CommunityPost, String) -> Unit,
    onRemoveRepost: (String) -> Unit,
    onTrackShare: (CommunityPost, ShareActionType) -> Unit,
    onToggleSave: (CommunityPost) -> Unit,
    onTranslate: (CommunityPost, TranslationLanguage) -> Unit,
    onPlayTranslatedTts: (String, TranslationLanguage) -> Unit,
    onConfirmStatus: (String, String) -> Unit = { _, _ -> },
    onDeletePost: (String) -> Unit = {},
    onReport: (String, String) -> Unit,
    onBlockAuthor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showOverflow by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showRepostDialog by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val effectiveAudioBase64 = if (post.isRepost && post.audioBase64.isBlank()) {
        referencedMediaPost?.audioBase64.orEmpty()
    } else {
        post.audioBase64
    }
    val effectiveImages = if (post.isRepost && post.imagePayloads.isEmpty()) {
        referencedMediaPost?.imagePayloads.orEmpty()
    } else {
        post.imagePayloads
    }
    val likesCount = counters?.likes ?: post.likesCount
    val repostsCount = counters?.reposts ?: post.repostsCount
    val shareMetrics = remember(counters, post) {
        ShareMetricsSummary(
            initiations = counters?.shareInitiations ?: post.shareInitiationsCount,
            copies = counters?.shareCopies ?: 0L,
            linkOpens = counters?.shareLinkOpens ?: post.shareLinkOpensCount
        )
    }

    val isThisPlaying = playbackState.playingId == post.id && playbackState.isPlaying
    val progress = if (isThisPlaying && playbackState.durationMs > 0) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenThread(post) }
            .testTag("post_card_${post.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isHistoricalView || post.isExpired()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ARCHIVED PAST NOTE • Not a current live report",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (post.isRepost) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Repeat,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reposted by ${post.authorName} • Original by ${post.repostedFromAuthorName.ifBlank { "Passenger" }} (${TimeUtils.formatIstDateTime(post.repostedFromCreatedAt ?: post.createdAt)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Header: Avatar, Author Name + Short Relative Time, 3-Dot Overflow Menu (Delete at top + Report Dialog)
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
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = post.authorName.ifBlank { "Rail Passenger" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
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

                Box {
                    IconButton(
                        onClick = { showOverflow = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("post_more_btn_${post.id}")
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Post options")
                    }
                    DropdownMenu(
                        expanded = showOverflow,
                        onDismissRequest = { showOverflow = false }
                    ) {
                        if (post.authorId == currentUserId) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                text = {
                                    Text(
                                        text = "Delete post",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                onClick = {
                                    showOverflow = false
                                    showDeleteConfirm = true
                                },
                                modifier = Modifier.testTag("delete_post_btn_${post.id}")
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Flag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            text = { Text("Report post") },
                            onClick = {
                                showOverflow = false
                                showReportDialog = true
                            },
                            modifier = Modifier.testTag("report_post_menu_btn_${post.id}")
                        )
                        if (post.authorId != currentUserId) {
                            DropdownMenuItem(
                                text = { Text("Block passenger") },
                                onClick = {
                                    showOverflow = false
                                    onBlockAuthor(post.authorId)
                                }
                            )
                        }
                    }
                }
            }

            // Quote commentary when present
            if (post.isRepost && post.repostCommentary.isNotBlank()) {
                Text(
                    text = post.repostCommentary,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // User-written text sits ABOVE the voice note (never below).
            // For pure text posts with legacy transcript fallback, keep body readable.
            val hasVoiceAudio = effectiveAudioBase64.isNotBlank() || post.audioDurationMs > 0L
            val captionAbove = when {
                post.textContent.isNotBlank() -> post.textContent
                !hasVoiceAudio && post.transcript.isNotBlank() -> post.transcript
                else -> ""
            }
            if (captionAbove.isNotBlank()) {
                Text(
                    text = captionAbove,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Voice Note Pill Player (clean card — no raw transcript or train clutter below it)
            if (hasVoiceAudio) {
                val origLang = TranslationCapabilityRegistry.resolveOrFallback(post.detectedLanguage)
                VoiceNotePlayerPill(
                    seed = post.id,
                    durationMs = post.audioDurationMs,
                    isPlaying = isThisPlaying,
                    progress = progress,
                    enabled = effectiveAudioBase64.isNotBlank(),
                    languageBadge = origLang.code,
                    playButtonTestTag = "play_audio_${post.id}",
                    onTogglePlay = { onToggleAudio(post.id, effectiveAudioBase64) }
                )
            }

            // Attached Images (supports referenced original images on reposts)
            if (effectiveImages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    effectiveImages.forEachIndexed { idx, b64 ->
                        val bitmap = rememberDecodedBase64Bitmap(rawOrDataUri = b64, maxDimPx = 420)
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = "Passenger photo ${idx + 1}",
                                modifier = Modifier
                                    .size(140.dp)
                                    .clip(MaterialTheme.shapes.small),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(140.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                    }
                }
            }

            // On-Demand Machine Translation Panel (Processing, Success, Unsupported, Retryable Error)
            AnimatedVisibility(visible = translationState != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when (translationState) {
                            is TranslationUiState.Processing -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Translating on demand...", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            is TranslationUiState.Success -> {
                                val tr = translationState.translation
                                val targetLang = TranslationCapabilityRegistry.resolveOrFallback(tr.targetLanguage)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "MACHINE-GENERATED TRANSLATION • ${targetLang.displayName.uppercase()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (tr.sourceLanguage.isNotBlank()) {
                                            Text(
                                                text = "Detected: ${tr.sourceLanguage} • ${tr.providerVersion}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { onPlayTranslatedTts(tr.translatedText, targetLang) },
                                        modifier = Modifier.testTag("tts_play_${post.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Play translated audio",
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Listen")
                                    }
                                }
                                Text(
                                    text = tr.translatedText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            is TranslationUiState.Unsupported -> {
                                Text(
                                    text = "UNSUPPORTED LANGUAGE • ${translationState.language.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = translationState.message,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            is TranslationUiState.Error -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = translationState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { onTranslate(post, translationState.language) }) {
                                        Text("Retry")
                                    }
                                }
                            }
                            null -> Unit
                        }
                    }
                }
            }

            val totalReplyCount = maxOf(post.repliesCount, previewReplies.size.toLong())

            // Single Reply trigger right below note content with arrow icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onOpenThread(post) }
                        .testTag("note_inline_reply_${post.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (totalReplyCount > 0L) "Reply ($totalReplyCount)" else "Reply",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Open replies",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            // Engagement Action Bar: Polished Like + Clickable Count, Repost/Quote, Translate, Save, Share (no duplicate Reply)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Polished Like pill toggle + clickable likers count
                Surface(
                    color = if (isLiked) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        IconButton(
                            onClick = { onLike(post) },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("like_btn_${post.id}")
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isLiked) "Unlike post" else "Like post",
                                tint = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "$likesCount",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isLiked) FontWeight.Bold else FontWeight.Medium,
                            color = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenLikesList(post) }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("likes_count_btn_${post.id}")
                        )
                    }
                }

                // Repost / Quote Repost
                TextButton(
                    onClick = { showRepostDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("repost_btn_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = "Repost or quote repost",
                        tint = if (isReposted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$repostsCount",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isReposted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Translate
                IconButton(
                    onClick = { showLanguageSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("translate_btn_${post.id}")
                ) {
                    Icon(
                        Icons.Default.Translate,
                        contentDescription = "Translate post",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Save
                IconButton(
                    onClick = { onToggleSave(post) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("save_btn_${post.id}")
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (isSaved) "Remove bookmark" else "Save post",
                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Share
                IconButton(
                    onClick = { showShareSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("share_btn_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share post",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Twitter-style inline preview of up to 2 replies + total reply count link
            if (previewReplies.isNotEmpty() || totalReplyCount > 0L) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenThread(post) }
                        .padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    previewReplies.take(2).forEach { reply ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onOpenPublicProfile(reply.authorId) }
                                    .testTag("preview_reply_avatar_${reply.id}")
                            ) {
                                AvatarImage(
                                    photoUrl = reply.authorPhotoUrl,
                                    displayName = reply.authorName,
                                    size = 28.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .clickable { onOpenPublicProfile(reply.authorId) }
                                            .testTag("preview_reply_author_${reply.id}")
                                    ) {
                                        Text(
                                            text = reply.authorName.ifBlank { "Passenger" },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = TimeUtils.formatShortRelativeTime(reply.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.ThumbUp,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "${reply.likesCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                val previewText = reply.textContent.ifBlank { reply.transcript }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (reply.audioBase64.isNotBlank() || reply.audioDurationMs > 0L) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text(
                                                text = "Voice ${TimeUtils.formatDurationMs(reply.audioDurationMs)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (reply.imagePayloads.isNotEmpty()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text(
                                                text = "${reply.imagePayloads.size} photo${if (reply.imagePayloads.size > 1) "s" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (previewText.isNotBlank() && previewText != "Voice reply") {
                                    Text(
                                        text = previewText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = if (totalReplyCount == 1L) "— Show 1 reply" else "— Show all $totalReplyCount replies",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .padding(start = 36.dp, top = 2.dp)
                            .testTag("show_all_replies_${post.id}")
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Post?") },
            text = { Text("This permanently removes your post and its voice note from the community feed.") },
            confirmButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteConfirm = false
                        onDeletePost(post.id)
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showRepostDialog) {
        RepostQuoteDialog(
            post = post,
            alreadyReposted = isReposted,
            onRepost = { commentary -> onRepost(post, commentary) },
            onRemoveRepost = { onRemoveRepost(post.id) },
            onDismiss = { showRepostDialog = false }
        )
    }

    if (showShareSheet) {
        ShareOptionsSheet(
            post = post,
            referencedMediaPost = referencedMediaPost,
            metrics = shareMetrics,
            onTrackShare = { actionType -> onTrackShare(post, actionType) },
            onDismiss = { showShareSheet = false }
        )
    }

    if (showLanguageSheet) {
        LanguageSelectorSheet(
            selectedCode = preferredLanguage.code,
            onSelectLanguage = { lang -> onTranslate(post, lang) },
            onDismiss = { showLanguageSheet = false }
        )
    }

    if (showReportDialog) {
        ReportPostDialog(
            onSubmitReason = { reason ->
                showReportDialog = false
                onReport(post.id, reason)
            },
            onDismiss = { showReportDialog = false }
        )
    }
}

fun buildShortContextDetail(post: CommunityPost): String {
    val scopePart = when (AudienceScope.fromWire(post.audienceScope)) {
        AudienceScope.STATION_PLATFORM ->
            "${post.stationCode} PF ${post.platformNumber}"
        AudienceScope.COACH ->
            "Train ${post.trainId} · Coach ${post.coach}"
        AudienceScope.TRAIN_JOURNEY ->
            if (post.coach.isNotBlank()) "Train ${post.trainId} · ${post.coach}" else "Train ${post.trainId}"
        AudienceScope.STATION_WIDE ->
            "${post.stationCode.ifBlank { "Station" }} Concourse"
        AudienceScope.TRAIN_AT_PLATFORM ->
            "${post.trainId} @ ${post.stationCode} PF ${post.platformNumber}"
    }
    val categoryPart = post.category.takeIf { it.isNotBlank() }
    return listOfNotNull(scopePart, categoryPart).joinToString(" · ")
}
