package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.TimeUtils
import com.example.core.rememberDecodedBase64Bitmap
import com.example.data.repository.PlaybackState
import com.example.data.repository.TranslationCapabilityRegistry
import com.example.domain.model.CommunityPost
import com.example.domain.model.PostLike
import com.example.ui.viewmodel.LikesSheetState
import com.example.ui.viewmodel.PublicProfileUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LikesBottomSheet(
    state: LikesSheetState,
    onLoadMore: () -> Unit,
    onUserClick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Passengers who liked this note",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            Text(
                text = "Tap any passenger to view their public railway profile.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        repeat(3) {
                            SkeletonCompactRow()
                        }
                    }
                }
                !state.error.isNullOrBlank() -> {
                    Text(
                        text = state.error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                state.items.isEmpty() -> {
                    Text(
                        text = "No likes yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 380.dp)
                            .testTag("likes_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.items, key = { it.userId }) { liker ->
                            LikerRow(liker = liker, onClick = { onUserClick(liker.userId) })
                        }
                        if (state.hasMore) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (state.isLoadingMore) {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                    } else {
                                        OutlinedButton(
                                            onClick = onLoadMore,
                                            modifier = Modifier.testTag("likes_load_more_btn")
                                        ) {
                                            Text("Load More")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LikerRow(
    liker: PostLike,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("liker_row_${liker.userId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarImage(
                photoUrl = liker.photoUrl,
                displayName = liker.displayName,
                size = 40.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = liker.displayName.ifBlank { "Rail Passenger" },
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Liked ${TimeUtils.formatIstDateTime(liker.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Open public profile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Full-screen Passenger Public Profile view showing avatar, name, preferred language,
 * and all accessible notes/voice posts published by that user (never exposing email).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicProfileDialog(
    state: PublicProfileUiState,
    playbackState: PlaybackState = PlaybackState(),
    onToggleAudio: (String, String) -> Unit = { _, _ -> },
    onOpenThread: (CommunityPost) -> Unit = {},
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Passenger Profile") },
                    navigationIcon = {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_public_profile_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (state) {
                    is PublicProfileUiState.Loading -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item { SkeletonProfileHeader() }
                            items(2) { SkeletonPostCard() }
                        }
                    }
                    is PublicProfileUiState.Unavailable -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(state.reason, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    is PublicProfileUiState.Ready -> {
                        val profile = state.profile
                        val allPosts = state.posts
                        val textPosts = remember(allPosts) { allPosts.filter { !it.isVoicePost() } }
                        val voicePosts = remember(allPosts) { allPosts.filter { it.isVoicePost() } }
                        val replies = state.replies
                        val savedPosts = state.savedPosts
                        val destinations = state.destinations
                        val lang = TranslationCapabilityRegistry.resolveOrFallback(profile.preferredLanguage)
                        var selectedTab by remember(profile.userId) { mutableIntStateOf(0) }
                        val visitorTabs = remember(
                            textPosts.size,
                            voicePosts.size,
                            replies.size,
                            savedPosts.size,
                            destinations.size
                        ) {
                            listOf(
                                "Posts (${textPosts.size})",
                                "Voice (${voicePosts.size})",
                                "Replies (${replies.size})",
                                "Saved (${savedPosts.size})",
                                "Destinations (${destinations.size})"
                            )
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Instagram-style Read-Only Visitor Profile Header (NO email, NO "Email hidden", NO edit/logout controls)
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = MaterialTheme.shapes.large
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AvatarImage(
                                                photoUrl = profile.photoUrl,
                                                displayName = profile.displayName,
                                                size = 82.dp,
                                                initialTextStyle = MaterialTheme.typography.headlineMedium
                                            )
                                            Spacer(modifier = Modifier.width(16.dp))
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.SpaceEvenly
                                            ) {
                                                VisitorStatColumn(
                                                    count = textPosts.size,
                                                    label = "Posts",
                                                    onClick = { selectedTab = 0 }
                                                )
                                                VisitorStatColumn(
                                                    count = voicePosts.size,
                                                    label = "Voice",
                                                    onClick = { selectedTab = 1 }
                                                )
                                                VisitorStatColumn(
                                                    count = replies.size,
                                                    label = "Replies",
                                                    onClick = { selectedTab = 2 }
                                                )
                                            }
                                        }

                                        Text(
                                            text = profile.displayName.ifBlank { "Rail Passenger" },
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                text = "${lang.displayName} (${lang.nativeLabel})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Column {
                                    ScrollableTabRow(
                                        selectedTabIndex = selectedTab,
                                        edgePadding = 0.dp
                                    ) {
                                        visitorTabs.forEachIndexed { idx, label ->
                                            Tab(
                                                selected = selectedTab == idx,
                                                onClick = { selectedTab = idx },
                                                text = { Text(label) },
                                                modifier = Modifier.testTag("visitor_profile_tab_$idx")
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                }
                            }

                            when (selectedTab) {
                                0, 1, 3 -> {
                                    val list = when (selectedTab) {
                                        0 -> textPosts
                                        1 -> voicePosts
                                        else -> savedPosts
                                    }
                                    if (selectedTab == 3 && profile.savedPostsPrivate) {
                                        item {
                                            VisitorEmptyCard("Saved posts are kept private by this passenger.")
                                        }
                                    } else if (list.isEmpty()) {
                                        item {
                                            val emptyMsg = when (selectedTab) {
                                                0 -> "No text posts from this passenger in your active community yet."
                                                1 -> "No voice notes from this passenger in your active community yet."
                                                else -> "No shared saved notes in your active community yet."
                                            }
                                            VisitorEmptyCard(emptyMsg)
                                        }
                                    } else {
                                        items(list, key = { "pub_${profile.userId}_${selectedTab}_${it.id}" }) { post ->
                                            VisitorPostCard(
                                                post = post,
                                                playbackState = playbackState,
                                                onToggleAudio = onToggleAudio,
                                                onOpen = {
                                                    onDismiss()
                                                    onOpenThread(post)
                                                }
                                            )
                                        }
                                    }
                                }
                                2 -> {
                                    if (replies.isEmpty()) {
                                        item {
                                            VisitorEmptyCard("No accessible replies from this passenger yet.")
                                        }
                                    } else {
                                        items(replies, key = { "pub_reply_${it.id}" }) { reply ->
                                            val isPlaying = playbackState.playingId == "pub_reply_${reply.id}" && playbackState.isPlaying
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                shape = MaterialTheme.shapes.medium
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = if (reply.audioBase64.isNotBlank()) "Voice Reply" else "Text Reply",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        Text(
                                                            text = TimeUtils.formatShortRelativeTime(reply.createdAt),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (reply.audioBase64.isNotBlank()) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            IconButton(
                                                                onClick = { onToggleAudio("pub_reply_${reply.id}", reply.audioBase64) },
                                                                modifier = Modifier.size(40.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                                    contentDescription = if (isPlaying) "Pause voice reply" else "Play voice reply",
                                                                    tint = MaterialTheme.colorScheme.primary
                                                                )
                                                            }
                                                            Text(
                                                                text = "Duration ${TimeUtils.formatDurationMs(reply.audioDurationMs)}",
                                                                style = MaterialTheme.typography.labelMedium
                                                            )
                                                        }
                                                    }
                                                    val body = reply.textContent.ifBlank { reply.transcript }
                                                    if (body.isNotBlank()) {
                                                        Text(
                                                            text = body,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    if (destinations.isEmpty()) {
                                        item {
                                            VisitorEmptyCard("No train or station destinations recorded yet.")
                                        }
                                    } else {
                                        items(destinations, key = { "dest_${it.hashCode()}" }) { dest ->
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                                shape = MaterialTheme.shapes.medium
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (dest.contains("→")) Icons.Default.Train else Icons.Default.LocationOn,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                    Text(
                                                        text = dest,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisitorStatColumn(
    count: Int,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "$count",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun VisitorEmptyCard(message: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun VisitorPostCard(
    post: CommunityPost,
    playbackState: PlaybackState,
    onToggleAudio: (String, String) -> Unit,
    onOpen: () -> Unit
) {
    val isPlaying = playbackState.playingId == "pub_${post.id}" && playbackState.isPlaying
    val progress = if (isPlaying && playbackState.durationMs > 0) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildShortContextDetail(post),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = TimeUtils.formatShortRelativeTime(post.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (post.repostCommentary.isNotBlank()) {
                Text(
                    text = post.repostCommentary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
            if (post.textContent.isNotBlank()) {
                Text(
                    text = post.textContent,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else if (!post.isVoicePost() && post.transcript.isNotBlank()) {
                Text(
                    text = post.transcript,
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            if (post.audioBase64.isNotBlank() || post.audioDurationMs > 0L) {
                val postLang = TranslationCapabilityRegistry.resolveOrFallback(post.detectedLanguage)
                VoiceNotePlayerPill(
                    seed = post.id,
                    durationMs = post.audioDurationMs,
                    isPlaying = isPlaying,
                    progress = progress,
                    enabled = post.audioBase64.isNotBlank(),
                    languageBadge = postLang.code,
                    onTogglePlay = { onToggleAudio("pub_${post.id}", post.audioBase64) }
                )
            }

            if (post.imagePayloads.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    post.imagePayloads.forEachIndexed { idx, imgB64 ->
                        val bmp = rememberDecodedBase64Bitmap(rawOrDataUri = imgB64, maxDimPx = 320)
                        if (bmp != null) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Passenger photo ${idx + 1}",
                                modifier = Modifier
                                    .size(110.dp)
                                    .clip(MaterialTheme.shapes.small),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                    }
                }
            }
        }
    }
}
