package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.PlaybackState
import com.example.data.repository.PostEngagementCounters
import com.example.data.repository.TranslationCapabilityRegistry
import com.example.data.repository.TranslationLanguage
import com.example.domain.model.CommunityPost
import com.example.domain.model.IndianLanguage
import com.example.domain.model.PostCategories
import com.example.domain.model.PostReply
import com.example.domain.model.PublicProfile
import com.example.domain.model.ShareActionType
import com.example.domain.model.UserAccount
import com.example.ui.components.AvatarImage
import com.example.ui.components.PostCard
import com.example.ui.components.SkeletonCompactRow
import com.example.ui.components.SkeletonPostCard
import com.example.ui.viewmodel.TranslationUiState

@Composable
fun SearchScreen(
    userAccount: UserAccount?,
    isLoading: Boolean = false,
    accessiblePostsSnapshot: List<CommunityPost> = emptyList(),
    savedPostIds: Set<String>,
    likedPostIds: Set<String>,
    repostedPostIds: Set<String>,
    engagementCounters: Map<String, PostEngagementCounters>,
    referencedMediaPosts: Map<String, CommunityPost>,
    previewRepliesByPostId: Map<String, List<PostReply>> = emptyMap(),
    playbackState: PlaybackState,
    translationStates: Map<String, TranslationUiState>,
    activePostTranslationKey: Map<String, String>,
    onSearch: (query: String, category: String?, includePast: Boolean) -> List<CommunityPost>,
    onSearchAuthors: (query: String) -> List<PublicProfile> = { emptyList() },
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
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var includePast by remember { mutableStateOf(false) }

    val preferredLang = IndianLanguage.fromCode(userAccount?.preferredLanguage)
    val matchingAccounts = remember(query, userAccount, accessiblePostsSnapshot) {
        onSearchAuthors(query)
    }
    val results = remember(query, selectedCategory, includePast, userAccount, accessiblePostsSnapshot, savedPostIds) {
        onSearch(query, selectedCategory, includePast)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text(
                                text = "Search passengers, trains, notes...",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        maxLines = 1,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_query_input")
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Delay", "Platform", "Food", "Bathroom", "Lost Bag").forEach { suggestion ->
                        AssistChip(
                            onClick = { query = suggestion },
                            label = { Text(suggestion) },
                            modifier = Modifier.testTag("search_suggestion_${suggestion.lowercase().replace(' ', '_')}")
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = includePast,
                        onClick = { includePast = !includePast },
                        label = { Text("Past Notes") },
                        modifier = Modifier.testTag("search_include_past_switch")
                    )
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                    PostCategories.ALL.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = {
                                selectedCategory = if (selectedCategory == category) null else category
                            },
                            label = { Text(category) },
                            modifier = Modifier.testTag("search_cat_${category.take(8).lowercase().replace(' ', '_')}")
                        )
                    }
                }
            }

            if (matchingAccounts.isNotEmpty()) {
                item {
                    Text(
                        text = "Passenger Accounts",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(matchingAccounts.take(5), key = { "acct_${it.userId}" }) { profile ->
                    val lang = TranslationCapabilityRegistry.resolveOrFallback(profile.preferredLanguage)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPublicProfile(profile.userId) }
                            .testTag("search_account_${profile.userId}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarImage(
                                photoUrl = profile.photoUrl,
                                displayName = profile.displayName,
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.displayName.ifBlank { "Rail Passenger" },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${lang.displayName} (${lang.nativeLabel})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "View passenger profile",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isLoading && results.isEmpty()) {
                item { SkeletonCompactRow() }
                items(2) { SkeletonPostCard() }
            } else if (results.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No matching notes",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Try another keyword or toggle Past Notes.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(results, key = { "search_${it.id}" }) { post ->
                    val activeTrKey = activePostTranslationKey[post.id]
                    val trState = activeTrKey?.let { translationStates[it] }
                    val refMedia = post.mediaRefPostId.ifBlank { post.repostedFromPostId }
                        .takeIf { it.isNotBlank() }?.let { referencedMediaPosts[it] ?: results.firstOrNull { r -> r.id == it } }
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
    }
}
