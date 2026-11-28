package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.TimeUtils
import com.example.data.rail.IndianRailCatalog
import com.example.data.repository.PlaybackState
import com.example.data.repository.PostEngagementCounters
import com.example.data.repository.TranslationLanguage
import com.example.domain.model.CommunityPost
import com.example.domain.model.IndianLanguage
import com.example.domain.model.LiveDataState
import com.example.domain.model.PlatformAssignment
import com.example.domain.model.PostReply
import com.example.domain.model.ShareActionType
import com.example.domain.model.StationBoardSnapshot
import com.example.domain.model.TrainRunningStatus
import com.example.domain.model.UserAccount
import com.example.ui.components.PostCard
import com.example.ui.components.SkeletonPostCard
import com.example.ui.viewmodel.FeedUiState
import com.example.ui.viewmodel.TranslationUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    userAccount: UserAccount?,
    trainFeedState: FeedUiState,
    platformFeedState: FeedUiState,
    stationWideFeedState: FeedUiState = FeedUiState.NotCheckedIn,
    authorPosts: List<CommunityPost>,
    savedPostIds: Set<String>,
    likedPostIds: Set<String>,
    repostedPostIds: Set<String>,
    engagementCounters: Map<String, PostEngagementCounters>,
    referencedMediaPosts: Map<String, CommunityPost>,
    previewRepliesByPostId: Map<String, List<PostReply>> = emptyMap(),
    coachOnlyMode: Boolean,
    liveAssignment: PlatformAssignment?,
    liveRunningStatus: TrainRunningStatus?,
    stationBoard: StationBoardSnapshot?,
    scheduledArrivalAdvisory: String? = null,
    playbackState: PlaybackState,
    translationStates: Map<String, TranslationUiState>,
    activePostTranslationKey: Map<String, String>,
    isRefreshing: Boolean = false,
    onRefreshHome: () -> Unit = {},
    onToggleCoachOnly: (Boolean) -> Unit,
    onRefreshLiveStatus: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenComposer: () -> Unit,
    onEndTrainJourney: () -> Unit = {},
    onLeavePlatform: () -> Unit,
    onLeaveStationWide: () -> Unit = {},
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
    onBlockAuthor: (String) -> Unit
) {
    var feedSegment by remember { mutableIntStateOf(0) } // 0 = Train Feed, 1 = Platform Feed, 2 = Station Wide
    var timeHorizonTab by remember { mutableIntStateOf(0) } // 0 = Today, 1 = Past Notes
    val preferredLang = IndianLanguage.fromCode(userAccount?.preferredLanguage)

    LaunchedEffect(userAccount?.activeTrainKey, userAccount?.activePlatformKey, userAccount?.activeStationWideKey) {
        val hasTrain = userAccount?.hasActiveTrain() == true
        val hasPlatform = userAccount?.hasActivePlatform() == true
        val hasStationWide = userAccount?.hasActiveStationWide() == true
        if (feedSegment == 0 && !hasTrain) {
            feedSegment = when {
                hasPlatform -> 1
                hasStationWide -> 2
                else -> 0
            }
        } else if (feedSegment == 1 && !hasPlatform) {
            feedSegment = when {
                hasTrain -> 0
                hasStationWide -> 2
                else -> 1
            }
        } else if (feedSegment == 2 && !hasStationWide) {
            feedSegment = when {
                hasTrain -> 0
                hasPlatform -> 1
                else -> 2
            }
        }
    }

    val activeState = when (feedSegment) {
        0 -> trainFeedState
        1 -> platformFeedState
        else -> stationWideFeedState
    }

    val allKnownPosts = remember(trainFeedState, platformFeedState, stationWideFeedState, authorPosts, referencedMediaPosts) {
        buildMap<String, CommunityPost> {
            (trainFeedState as? FeedUiState.Ready)?.let { r ->
                r.todayPosts.forEach { put(it.id, it) }
                r.pastPosts.forEach { put(it.id, it) }
            }
            (platformFeedState as? FeedUiState.Ready)?.let { r ->
                r.todayPosts.forEach { put(it.id, it) }
                r.pastPosts.forEach { put(it.id, it) }
            }
            (stationWideFeedState as? FeedUiState.Ready)?.let { r ->
                r.todayPosts.forEach { put(it.id, it) }
                r.pastPosts.forEach { put(it.id, it) }
            }
            authorPosts.forEach { put(it.id, it) }
            putAll(referencedMediaPosts)
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefreshHome,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Today (Live) & Past Notes placed first under persistent app bar
                item {
                    TabRow(
                        selectedTabIndex = timeHorizonTab,
                        containerColor = MaterialTheme.colorScheme.background
                    ) {
                        Tab(
                            selected = timeHorizonTab == 0,
                            onClick = { timeHorizonTab = 0 },
                            text = { Text("Today (Live)", fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("today_tab")
                        )
                        Tab(
                            selected = timeHorizonTab == 1,
                            onClick = { timeHorizonTab = 1 },
                            text = { Text("Past Notes", fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("past_notes_tab")
                        )
                    }
                }

                // 2. Train Feed vs Platform vs Station Wide Channel Selector + Coach Filter / Leave PF / Leave Concourse
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = feedSegment == 0,
                                onClick = { feedSegment = 0 },
                                shape = SegmentedButtonDefaults.itemShape(0, 3),
                                modifier = Modifier.testTag("home_train_feed_tab")
                            ) {
                                Text("Train Feed", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            SegmentedButton(
                                selected = feedSegment == 1,
                                onClick = { feedSegment = 1 },
                                shape = SegmentedButtonDefaults.itemShape(1, 3),
                                modifier = Modifier.testTag("home_platform_feed_tab")
                            ) {
                                Text("Platform", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            SegmentedButton(
                                selected = feedSegment == 2,
                                onClick = { feedSegment = 2 },
                                shape = SegmentedButtonDefaults.itemShape(2, 3),
                                modifier = Modifier.testTag("home_station_wide_feed_tab")
                            ) {
                                Text("Station Wide", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        if (feedSegment == 0 && userAccount?.hasActiveTrain() == true && userAccount.activeCoach.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !coachOnlyMode,
                                    onClick = { onToggleCoachOnly(false) },
                                    label = { Text("All Coaches") }
                                )
                                FilterChip(
                                    selected = coachOnlyMode,
                                    onClick = { onToggleCoachOnly(true) },
                                    label = { Text("Coach ${userAccount.activeCoach} Only") }
                                )
                            }
                        } else if (feedSegment == 1 && userAccount?.hasActivePlatform() == true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val proxBadge = if (userAccount.activePlatformProximityVerified) " • GPS Verified" else ""
                                Text(
                                    text = "${userAccount.activeStationCode} PF ${userAccount.activePlatformNumber}$proxBadge • until ${TimeUtils.formatIstTime(userAccount.activePlatformExpiresAt)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = onLeavePlatform,
                                    label = { Text("End Check-In") }
                                )
                            }
                        } else if (feedSegment == 2 && userAccount?.hasActiveStationWide() == true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${userAccount.activeStationCode} Concourse • General Station Updates",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = onLeaveStationWide,
                                    label = { Text("Leave Concourse") }
                                )
                            }
                        }

                        if (feedSegment == 0 && userAccount?.hasActiveTrain() == true && !scheduledArrivalAdvisory.isNullOrBlank()) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                                ),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = scheduledArrivalAdvisory,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(
                                        onClick = onEndTrainJourney,
                                        modifier = Modifier.testTag("advisory_end_journey_btn")
                                    ) {
                                        Text("End Journey")
                                    }
                                }
                            }
                        }
                    }
                }

                if (timeHorizonTab == 1) {
                    if (isRefreshing || activeState is FeedUiState.Loading) {
                        items(3) { SkeletonPostCard() }
                    } else when (activeState) {
                        is FeedUiState.Loading -> Unit
                        is FeedUiState.NotCheckedIn -> {
                            item {
                                EmptyFeedCard(
                                    title = when (feedSegment) {
                                        0 -> "Select a Train to View Past Notes"
                                        1 -> "Select a Station Platform to View Past Notes"
                                        else -> "Select a Station Concourse to View Past Notes"
                                    },
                                    subtitle = "Yesterday's and completed updates stay strictly isolated to the railway station, platform, or overlapping train segment you select.",
                                    ctaLabel = "Select Location",
                                    onCta = onOpenOnboarding
                                )
                            }
                        }
                        is FeedUiState.Error -> {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer
                                    )
                                ) {
                                    Text(
                                        text = activeState.message,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        }
                        is FeedUiState.Ready -> {
                            if (activeState.pastPosts.isEmpty()) {
                                item {
                                    EmptyFeedCard(
                                        title = "No past notes for this location yet",
                                        subtitle = "Previous-day updates and expired notes posted at this specific station/train appear here.",
                                        ctaLabel = "Record a Voice Note",
                                        onCta = onOpenComposer
                                    )
                                }
                            } else {
                                items(activeState.pastPosts, key = { "past_${it.id}" }, contentType = { "post" }) { post ->
                                    val activeTrKey = activePostTranslationKey[post.id]
                                    val trState = activeTrKey?.let { translationStates[it] }
                                    val refMedia = post.mediaRefPostId.ifBlank { post.repostedFromPostId }
                                        .takeIf { it.isNotBlank() }?.let { allKnownPosts[it] }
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
                                        isHistoricalView = true,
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
                    }
                } else {
                    // 3. Compact Collapsible Live Rail Provenance Strip (only shown on Today tab)
                    if (feedSegment == 0 && (liveAssignment != null || liveRunningStatus != null)) {
                        item {
                            LiveStatusProvenanceCard(
                                assignment = liveAssignment,
                                runningStatus = liveRunningStatus,
                                onRefresh = onRefreshLiveStatus
                            )
                        }
                    } else if ((feedSegment == 1 || feedSegment == 2) && stationBoard != null) {
                        item {
                            StationBoardProvenanceCard(
                                board = stationBoard,
                                onRefresh = onRefreshLiveStatus
                            )
                        }
                    }
                if (isRefreshing || activeState is FeedUiState.Loading) {
                    items(3) { SkeletonPostCard() }
                } else when (activeState) {
                    is FeedUiState.Loading -> Unit
                    is FeedUiState.NotCheckedIn -> {
                        item {
                            EmptyFeedCard(
                                title = when (feedSegment) {
                                    0 -> "Check into a Train Journey"
                                    1 -> "Check into a Station Platform"
                                    else -> "Join a Station Concourse"
                                },
                                subtitle = when (feedSegment) {
                                    0 -> "Select your train, route stops, and service date to view and post updates with fellow passengers sharing an overlapping route segment."
                                    1 -> "Select your station and platform number to connect with passengers currently waiting on the same platform."
                                    else -> "Select any Indian railway station to share concourse, cloakroom, or entrance updates across the station."
                                },
                                ctaLabel = "Check In Now",
                                onCta = onOpenOnboarding
                            )
                        }
                    }
                    is FeedUiState.Error -> {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Text(
                                    text = activeState.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                    is FeedUiState.Ready -> {
                        if (activeState.todayPosts.isEmpty()) {
                            item {
                                EmptyFeedCard(
                                    title = "Quiet in this community right now",
                                    subtitle = "Be the first to share a voice note about coach cleanliness, catering, delays, or platform updates.",
                                    ctaLabel = "Record Voice Update",
                                    onCta = onOpenComposer
                                )
                            }
                        } else {
                            items(activeState.todayPosts, key = { it.id }, contentType = { "post" }) { post ->
                                val activeTrKey = activePostTranslationKey[post.id]
                                val trState = activeTrKey?.let { translationStates[it] }
                                val refMedia = post.mediaRefPostId.ifBlank { post.repostedFromPostId }
                                    .takeIf { it.isNotBlank() }?.let { allKnownPosts[it] }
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
                                    isHistoricalView = false,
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
                }
                }
            }
        }
    }
}

@Composable
private fun LiveStatusProvenanceCard(
    assignment: PlatformAssignment?,
    runningStatus: TrainRunningStatus?,
    onRefresh: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val pfState = assignment?.effectiveLiveState() ?: LiveDataState.UNAVAILABLE
    val runState = runningStatus?.effectiveState() ?: LiveDataState.UNAVAILABLE
    val overallState = when {
        runState == LiveDataState.CANCELLED || pfState == LiveDataState.CANCELLED -> LiveDataState.CANCELLED
        runState == LiveDataState.DIVERTED || pfState == LiveDataState.DIVERTED -> LiveDataState.DIVERTED
        runState == LiveDataState.COMPLETED || pfState == LiveDataState.COMPLETED -> LiveDataState.COMPLETED
        pfState == LiveDataState.LIVE || runState == LiveDataState.LIVE -> LiveDataState.LIVE
        pfState == LiveDataState.STALE || runState == LiveDataState.STALE -> LiveDataState.STALE
        runState == LiveDataState.SCHEDULED_ONLY || pfState == LiveDataState.SCHEDULED_ONLY -> LiveDataState.SCHEDULED_ONLY
        pfState == LiveDataState.UNCONFIRMED || runState == LiveDataState.UNCONFIRMED -> LiveDataState.UNCONFIRMED
        else -> LiveDataState.UNAVAILABLE
    }
    val classificationText = runningStatus?.dataClassification?.label
        ?: assignment?.dataClassification?.label
        ?: "No Authorized Feed Configured"

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (overallState == LiveDataState.CANCELLED) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            }
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .clickable { expanded = !expanded }
            .testTag("live_status_provenance_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Train,
                        contentDescription = null,
                        tint = when (overallState) {
                            LiveDataState.LIVE, LiveDataState.COMPLETED -> MaterialTheme.colorScheme.secondary
                            LiveDataState.CANCELLED -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            overallState == LiveDataState.CANCELLED || overallState == LiveDataState.DIVERTED ->
                                runningStatus?.summary ?: overallState.displayTitle
                            assignment != null && pfState == LiveDataState.LIVE ->
                                "${assignment.stationCode} PF ${assignment.platformNumber} • ${runningStatus?.summary ?: overallState.badgeLabel}"
                            runningStatus != null ->
                                runningStatus.summary
                            assignment != null ->
                                "${assignment.stationCode} PF: ${pfState.badgeLabel}"
                            else ->
                                "Rail Status: ${overallState.badgeLabel}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = when (overallState) {
                            LiveDataState.LIVE, LiveDataState.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer
                            LiveDataState.CANCELLED -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surface
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = overallState.badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (overallState) {
                                LiveDataState.LIVE, LiveDataState.COMPLETED -> MaterialTheme.colorScheme.onSecondaryContainer
                                LiveDataState.CANCELLED -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh live rail status",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Hide live details" else "Show live details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Classification: $classificationText",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (runningStatus != null) {
                        Text(
                            text = runningStatus.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (assignment != null) {
                        Text(
                            text = assignment.runningSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val sourceText = runningStatus?.source ?: assignment?.dataSource ?: "Curated Static Timetable"
                    val observedIst = runningStatus?.observedAtIst ?: assignment?.observedAtIst ?: "--:-- IST"
                    val updatedIst = runningStatus?.lastUpdatedIst ?: assignment?.lastUpdatedIst ?: "--:-- IST"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Source: $sourceText • Observed $observedIst • Updated $updatedIst",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StationBoardProvenanceCard(
    board: StationBoardSnapshot,
    onRefresh: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val state = board.effectiveState()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.clickable { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${board.stationCode} Station Board",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = if (state == LiveDataState.LIVE) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = state.badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh station board", modifier = Modifier.size(16.dp))
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Hide board details" else "Show board details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${board.dataClassification.label} • ${state.displayTitle}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (board.arrivalsDepartures.isEmpty()) {
                        Text(
                            text = "No curated train schedule rows available for ${board.stationCode} yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        board.arrivalsDepartures.take(8).forEach { entry ->
                            val pfText = entry.expectedPlatform?.let { "PF $it" } ?: "PF Unconfirmed"
                            val timingHint = IndianRailCatalog.scheduleCountdownLabel(
                                scheduledArrivalIst = entry.scheduledArrivalIst,
                                scheduledDepartureIst = entry.scheduledDepartureIst,
                                originServiceDate = entry.originServiceDate.ifBlank { board.serviceDate },
                                dayOffset = entry.dayOffset
                            )
                            Text(
                                text = "${entry.trainNumber} ${entry.trainName} • $timingHint • $pfText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = "Source: ${board.source} • Observed ${board.observedAtIst} • Updated ${board.lastUpdatedIst}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyFeedCard(
    title: String,
    subtitle: String,
    ctaLabel: String,
    onCta: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_coach),
                contentDescription = "Empty train coach window illustration",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(MaterialTheme.shapes.medium),
                contentScale = ContentScale.Crop
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onCta,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(ctaLabel)
            }
        }
    }
}
