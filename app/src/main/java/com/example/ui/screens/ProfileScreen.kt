package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.TimeUtils
import com.example.core.rememberDecodedBase64Bitmap
import com.example.data.repository.PlaybackState
import com.example.data.repository.PostEngagementCounters
import com.example.data.repository.TranslationLanguage
import com.example.domain.model.CommunityPost
import com.example.domain.model.IndianLanguage
import com.example.domain.model.JourneyCheckIn
import com.example.domain.model.PostReply
import com.example.domain.model.ShareActionType
import com.example.domain.model.UserAccount
import com.example.ui.components.AvatarImage
import com.example.ui.components.PostCard
import com.example.ui.components.SkeletonPostCard
import com.example.ui.components.SkeletonProfileHeader
import com.example.ui.viewmodel.TranslationUiState

private data class PhotoGridEntry(
    val post: CommunityPost,
    val imagePayload: String
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    userAccount: UserAccount?,
    isDarkTheme: Boolean,
    authorPosts: List<CommunityPost>,
    userReplies: List<PostReply>,
    likedPosts: List<CommunityPost>,
    savedPostIds: Set<String>,
    likedPostIds: Set<String>,
    repostedPostIds: Set<String>,
    engagementCounters: Map<String, PostEngagementCounters>,
    referencedMediaPosts: Map<String, CommunityPost>,
    previewRepliesByPostId: Map<String, List<PostReply>> = emptyMap(),
    allAccessiblePosts: List<CommunityPost>,
    pastJourneys: List<JourneyCheckIn>,
    playbackState: PlaybackState,
    translationStates: Map<String, TranslationUiState>,
    activePostTranslationKey: Map<String, String>,
    onRefreshActivity: () -> Unit,
    onToggleTheme: (Boolean) -> Unit,
    onUploadProfilePhoto: (Uri) -> Unit = {},
    onUpdateProfile: (
        displayName: String,
        preferredLanguage: String,
        notificationsOptIn: Boolean,
        shareLocation: Boolean,
        likedPostsPrivate: Boolean,
        savedPostsPrivate: Boolean
    ) -> Unit,
    onPasswordReset: (String, (String) -> Unit) -> Unit,
    hasEmailPasswordLinked: Boolean = false,
    onLinkEmailPassword: (String, String, (Boolean, String) -> Unit) -> Unit = { _, _, cb -> cb(false, "Unavailable") },
    onSignOut: () -> Unit,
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
    onPlayTts: (String, TranslationLanguage) -> Unit,
    onDeletePost: (String) -> Unit = {},
    onConfirmStatus: (String, String) -> Unit = { _, _ -> },
    onReport: (String, String) -> Unit,
    onBlockAuthor: (String) -> Unit,
    onChangeLocation: () -> Unit = {},
    isLoadingProfile: Boolean = false
) {
    // 0=Posts, 1=Voice Notes, 2=Replies, 3=Reposts, 4=Photos, 5=Liked, 6=Saved, 7=Activity
    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditPage by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadProfilePhoto(uri)
        }
    }

    LaunchedEffect(Unit) {
        onRefreshActivity()
    }

    val preferredLang = IndianLanguage.fromCode(userAccount?.preferredLanguage)
    val ownOriginals = remember(authorPosts) {
        authorPosts.filter { !it.isRepost && !it.isVoicePost() }
    }
    val voiceNotes = remember(authorPosts) {
        authorPosts.filter { it.isVoicePost() }
    }
    val reposts = remember(authorPosts) { authorPosts.filter { it.isRepost } }
    val photoPosts = remember(authorPosts) { authorPosts.filter { it.imagePayloads.isNotEmpty() } }
    val photoGridRows = remember(photoPosts) {
        photoPosts
            .flatMap { post -> post.imagePayloads.map { payload -> PhotoGridEntry(post, payload) } }
            .chunked(3)
    }
    val savedPosts = remember(allAccessiblePosts, savedPostIds) {
        allAccessiblePosts.filter { it.id in savedPostIds }
    }

    val tabLabels = remember(
        ownOriginals.size,
        voiceNotes.size,
        userReplies.size,
        reposts.size,
        photoPosts.size,
        likedPosts.size,
        savedPosts.size,
        pastJourneys.size
    ) {
        listOf(
            "Posts (${ownOriginals.size})",
            "Voice (${voiceNotes.size})",
            "Replies (${userReplies.size})",
            "Reposts (${reposts.size})",
            "Photos (${photoPosts.size})",
            "Liked (${likedPosts.size})",
            "Saved (${savedPosts.size})",
            "Activity (${pastJourneys.size})"
        )
    }

    val displayName = userAccount?.displayName?.ifBlank { "Rail Passenger" } ?: "Rail Passenger"
    val photoUrl = userAccount?.photoUrl.orEmpty()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isLoadingProfile && userAccount == null) {
                item { SkeletonProfileHeader() }
                items(2) { SkeletonPostCard() }
            } else {
            // Instagram-Style Profile Header Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Instagram Row: 88.dp Circular Avatar on Left + 3 Clickable Stat Columns on Right
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        avatarPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .testTag("profile_photo_upload_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        .padding(3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AvatarImage(
                                        photoUrl = photoUrl,
                                        displayName = displayName,
                                        size = 82.dp,
                                        initialTextStyle = MaterialTheme.typography.headlineMedium
                                    )
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .align(Alignment.BottomEnd)
                                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.CameraAlt,
                                            contentDescription = "Upload profile photo",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                InstagramStatColumn(
                                    count = ownOriginals.size,
                                    label = "Posts",
                                    onClick = { selectedTab = 0 }
                                )
                                InstagramStatColumn(
                                    count = voiceNotes.size,
                                    label = "Voice",
                                    onClick = { selectedTab = 1 }
                                )
                                InstagramStatColumn(
                                    count = userReplies.size,
                                    label = "Replies",
                                    onClick = { selectedTab = 2 }
                                )
                            }
                        }

                        // Compact Instagram Bio Block
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "${preferredLang.displayName} (${preferredLang.nativeLabel})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (!userAccount?.email.isNullOrBlank()) {
                                Text(
                                    text = userAccount?.email.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PrivacyMiniBadge(
                                    label = if (userAccount?.likedPostsPrivate != false) "Likes Private" else "Likes Visible"
                                )
                                PrivacyMiniBadge(
                                    label = if (userAccount?.savedPostsPrivate != false) "Saved Private" else "Saved Visible"
                                )
                            }
                        }

                        // Side-by-Side Instagram-Style Action Row (Edit Profile + Logout — NO delete button)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showEditPage = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit Profile", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { showLogoutConfirm = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Logout", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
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
                        tabLabels.forEachIndexed { idx, label ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = { Text(label) },
                                modifier = Modifier.testTag("profile_tab_$idx")
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
            }

            when (selectedTab) {
                0, 1, 3, 5, 6 -> {
                    val list = when (selectedTab) {
                        0 -> ownOriginals
                        1 -> voiceNotes
                        3 -> reposts
                        5 -> likedPosts
                        else -> savedPosts
                    }
                    val emptyMsg = when (selectedTab) {
                        0 -> "You haven't published any posts yet."
                        1 -> "Your recorded voice notes will appear here."
                        3 -> "Your reposts and quote reposts will appear here."
                        5 -> "Posts you've liked remain private to your account and appear here."
                        else -> "Bookmark helpful coach, food, or safety posts to revisit them privately here."
                    }
                    if (list.isEmpty()) {
                        item { EmptyProfileNote(emptyMsg) }
                    } else {
                        items(list, key = { "prof_${selectedTab}_${it.id}" }) { post ->
                            val activeTrKey = activePostTranslationKey[post.id]
                            val trState = activeTrKey?.let { translationStates[it] }
                            val refMedia = post.mediaRefPostId.ifBlank { post.repostedFromPostId }
                                .takeIf { it.isNotBlank() }
                                ?.let { referencedMediaPosts[it] ?: allAccessiblePosts.firstOrNull { p -> p.id == it } }
                            PostCard(
                                post = post,
                                currentUserId = userAccount?.userId.orEmpty(),
                                preferredLanguage = preferredLang,
                                playbackState = playbackState,
                                isLiked = post.id in likedPostIds,
                                isSaved = post.id in savedPostIds,
                                isReposted = post.id in repostedPostIds,
                                counters = engagementCounters[post.id],
                                referencedMediaPost = refMedia,
                                translationState = trState,
                                previewReplies = previewRepliesByPostId[post.id].orEmpty(),
                                isHistoricalView = post.isExpired(),
                                onToggleAudio = onToggleAudio,
                                onLike = onLike,
                                onOpenLikesList = onOpenLikesList,
                                onOpenPublicProfile = onOpenPublicProfile,
                                onOpenThread = onOpenThread,
                                onRepost = onRepost,
                                onRemoveRepost = onRemoveRepost,
                                onTrackShare = onTrackShare,
                                onToggleSave = onToggleSave,
                                onTranslate = onTranslate,
                                onPlayTranslatedTts = onPlayTts,
                                onConfirmStatus = onConfirmStatus,
                                onDeletePost = onDeletePost,
                                onReport = onReport,
                                onBlockAuthor = onBlockAuthor
                            )
                        }
                    }
                }
                4 -> {
                    // Instagram-style 3-column square photo grid
                    if (photoGridRows.isEmpty()) {
                        item { EmptyProfileNote("Posts with uploaded passenger photos will appear here.") }
                    } else {
                        items(
                            items = photoGridRows,
                            key = { row -> "photo_row_${row.first().post.id}_${row.first().imagePayload.hashCode()}" }
                        ) { rowEntries ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                rowEntries.forEach { entry ->
                                    val bmp = rememberDecodedBase64Bitmap(
                                        rawOrDataUri = entry.imagePayload,
                                        maxDimPx = 320
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable { onOpenThread(entry.post) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp,
                                                contentDescription = "Passenger photo",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                                repeat(3 - rowEntries.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (userReplies.isEmpty()) {
                        item { EmptyProfileNote("Your text and voice replies on accessible threads will appear here.") }
                    } else {
                        items(userReplies, key = { "my_reply_${it.id}" }) { reply ->
                            val isPlaying = playbackState.playingId == "prof_reply_${reply.id}" && playbackState.isPlaying
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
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
                                                onClick = { onToggleAudio("prof_reply_${reply.id}", reply.audioBase64) },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = "Play voice reply",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Text(
                                                text = "Duration ${TimeUtils.formatDurationMs(reply.audioDurationMs)}",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                    Text(
                                        text = reply.textContent.ifBlank { reply.transcript },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Engagement Summary", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Posts: ${ownOriginals.size} • Voice Notes: ${voiceNotes.size} • Replies: ${userReplies.size} • Reposts: ${reposts.size} • Likes Given: ${likedPostIds.size} • Saved: ${savedPostIds.size}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                    if (pastJourneys.isEmpty()) {
                        item {
                            EmptyProfileNote("Your train journey check-ins will appear here.")
                        }
                    } else {
                        items(pastJourneys, key = { it.id }) { journey ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Train,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${journey.trainId} • ${journey.trainName}",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "${journey.boardingStationCode} → ${journey.destinationStationCode} • ${journey.serviceDate}" +
                                                if (journey.coach.isNotBlank()) " • Coach ${journey.coach}" else "",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Checked in ${TimeUtils.formatIstDateTime(journey.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Log out?") },
            text = {
                Text(
                    "Are you sure you want to log out of YatriVoice? You will be returned to the sign-in screen."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirm = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("confirm_logout_ok_btn")
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLogoutConfirm = false },
                    modifier = Modifier.testTag("cancel_logout_btn")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showEditPage && userAccount != null) {
        var nameInput by remember(userAccount.userId, showEditPage) { mutableStateOf(userAccount.displayName) }
        var langSelected by remember(userAccount.userId, showEditPage) {
            mutableStateOf(IndianLanguage.fromCode(userAccount.preferredLanguage))
        }
        var notifOptIn by remember(userAccount.userId, showEditPage) { mutableStateOf(userAccount.notificationsOptIn) }
        var shareLocation by remember(userAccount.userId, showEditPage) { mutableStateOf(userAccount.shareLocationProximity) }
        var likedPrivate by remember(userAccount.userId, showEditPage) { mutableStateOf(userAccount.likedPostsPrivate) }
        var savedPrivate by remember(userAccount.userId, showEditPage) { mutableStateOf(userAccount.savedPostsPrivate) }
        var linkPasswordInput by remember { mutableStateOf("") }
        var isEmailLinkedLocally by remember(hasEmailPasswordLinked) { mutableStateOf(hasEmailPasswordLinked) }
        var resetFeedback by remember { mutableStateOf<String?>(null) }

        val saveEdits: () -> Unit = {
            onUpdateProfile(
                nameInput.trim().ifBlank { userAccount.displayName.ifBlank { "Rail Passenger" } },
                langSelected.code,
                notifOptIn,
                shareLocation,
                likedPrivate,
                savedPrivate
            )
            showEditPage = false
        }

        Dialog(
            onDismissRequest = { showEditPage = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            BackHandler { showEditPage = false }
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Edit Profile", fontWeight = FontWeight.SemiBold) },
                        navigationIcon = {
                            IconButton(
                                onClick = { showEditPage = false },
                                modifier = Modifier.testTag("edit_profile_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to profile"
                                )
                            }
                        },
                        actions = {
                            TextButton(
                                onClick = saveEdits,
                                modifier = Modifier.testTag("edit_profile_save_top_btn")
                            ) {
                                Text("Save", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Profile Avatar Editor Card
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AvatarImage(
                                    photoUrl = userAccount.photoUrl,
                                    displayName = nameInput.ifBlank { displayName },
                                    size = 92.dp,
                                    initialTextStyle = MaterialTheme.typography.headlineLarge
                                )
                                OutlinedButton(
                                    onClick = {
                                        avatarPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("edit_profile_photo_btn")
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Change Profile Photo")
                                }
                            }
                        }

                        // Identity & Language Controls
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Account & Language",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = { nameInput = it },
                                    label = { Text("Display Name") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("edit_display_name_input")
                                )
                                if (userAccount.email.isNotBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Private Account Email (hidden from other passengers)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = userAccount.email,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                                // Railway Station / Train Change Option
                                val journeySummary = buildString {
                                    if (userAccount.hasActiveTrain()) {
                                        append("Train ${userAccount.activeTrainId}")
                                        if (userAccount.activeServiceDate.isNotBlank()) {
                                            append(" • ${userAccount.activeServiceDate}")
                                        }
                                        if (userAccount.activeCoach.isNotBlank()) {
                                            append(" • Coach ${userAccount.activeCoach}")
                                        }
                                    }
                                    if (userAccount.hasActivePlatform()) {
                                        if (isNotEmpty()) append(" • ")
                                        append("${userAccount.activeStationCode} PF ${userAccount.activePlatformNumber}")
                                    }
                                }.ifBlank { "No active railway station or train selected" }
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Current Railway Station / Train",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = journeySummary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                showEditPage = false
                                                onChangeLocation()
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("edit_change_location_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.EditLocationAlt,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Change Station / Train")
                                        }
                                    }
                                }
                                Text(
                                    text = "Preferred Language",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IndianLanguage.entries.forEach { lang ->
                                        FilterChip(
                                            selected = langSelected == lang,
                                            onClick = { langSelected = lang },
                                            label = { Text("${lang.displayName} (${lang.nativeLabel})") }
                                        )
                                    }
                                }
                            }
                        }

                        // Privacy & Notification Controls
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Privacy & Alerts",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                EditProfileToggleRow(
                                    title = "Keep liked posts private",
                                    subtitle = "Hide posts you liked from other passengers",
                                    checked = likedPrivate,
                                    onCheckedChange = { likedPrivate = it },
                                    testTag = "privacy_liked_switch"
                                )
                                EditProfileToggleRow(
                                    title = "Keep saved posts private",
                                    subtitle = "Keep your bookmarked notes private",
                                    checked = savedPrivate,
                                    onCheckedChange = { savedPrivate = it },
                                    testTag = "privacy_saved_switch"
                                )
                                EditProfileToggleRow(
                                    title = "Optional GPS check-in",
                                    subtitle = "Allow one-time station proximity check",
                                    checked = shareLocation,
                                    onCheckedChange = { shareLocation = it }
                                )
                                EditProfileToggleRow(
                                    title = "Community alerts",
                                    subtitle = "Receive reply and thread notifications",
                                    checked = notifOptIn,
                                    onCheckedChange = { notifOptIn = it }
                                )
                            }
                        }

                        // Security & Password Management
                        if (userAccount.email.isNotBlank()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = MaterialTheme.shapes.large,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Security & Password",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            onPasswordReset(userAccount.email) { msg -> resetFeedback = msg }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Send Password Reset Email")
                                    }
                                    if (!isEmailLinkedLocally) {
                                        OutlinedTextField(
                                            value = linkPasswordInput,
                                            onValueChange = { linkPasswordInput = it },
                                            label = { Text("Set password for ${userAccount.email}") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedButton(
                                            onClick = {
                                                onLinkEmailPassword(userAccount.email, linkPasswordInput) { ok, msg ->
                                                    if (ok) {
                                                        isEmailLinkedLocally = true
                                                        linkPasswordInput = ""
                                                    }
                                                    resetFeedback = msg
                                                }
                                            },
                                            enabled = linkPasswordInput.length >= 6,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("link_email_password_btn")
                                        ) {
                                            Text("Link Email & Password to Account")
                                        }
                                    }
                                    if (!resetFeedback.isNullOrBlank()) {
                                        Text(
                                            text = resetFeedback!!,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        // Appearance Settings (Last settings section before Save Changes)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Appearance",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                EditProfileToggleRow(
                                    title = "Dark Mode",
                                    subtitle = if (isDarkTheme) "Dark rail theme active" else "Light daytime theme active",
                                    checked = isDarkTheme,
                                    onCheckedChange = onToggleTheme,
                                    testTag = "edit_theme_mode_switch"
                                )
                            }
                        }

                        Button(
                            onClick = saveEdits,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("edit_profile_save_btn")
                        ) {
                            Text("Save Changes", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditProfileToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
private fun InstagramStatColumn(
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
private fun PrivacyMiniBadge(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyProfileNote(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}
