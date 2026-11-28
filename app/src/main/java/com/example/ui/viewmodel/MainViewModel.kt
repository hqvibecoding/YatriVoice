package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.Base64BitmapCache
import com.example.core.SessionPreferences
import com.example.core.TimeUtils
import com.example.core.unwrapFirestoreException
import com.example.data.rail.AuthorizedBackendRailwayDataProvider
import com.example.data.rail.IndianRailCatalog
import com.example.data.rail.LocationProximityHelper
import com.example.data.rail.ProximityCheckResult
import com.example.data.rail.RailwayDataProvider
import com.example.data.repository.AudioPlayerManager
import com.example.data.repository.CommunityRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.ImageCompressor
import com.example.data.repository.PlaybackState
import com.example.data.repository.PostEngagementCounters
import com.example.data.repository.TranslatedTtsPlayer
import com.example.data.repository.TranslationCapabilityRegistry
import com.example.data.repository.TranslationLanguage
import com.example.data.repository.UnsupportedLanguageException
import com.example.domain.model.CommunityPost
import com.example.domain.model.JourneyCheckIn
import com.example.domain.model.PlatformAssignment
import com.example.domain.model.PostLike
import com.example.domain.model.PostReply
import com.example.domain.model.PostTranslation
import com.example.domain.model.PublicProfile
import com.example.domain.model.ShareActionType
import com.example.domain.model.Station
import com.example.domain.model.StationBoardSnapshot
import com.example.domain.model.TrainRun
import com.example.domain.model.TrainRunningStatus
import com.example.domain.model.UserAccount
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException

sealed interface FeedUiState {
    data object Loading : FeedUiState
    data object NotCheckedIn : FeedUiState
    data class Ready(
        val todayPosts: List<CommunityPost>,
        val pastPosts: List<CommunityPost>
    ) : FeedUiState
    data class Error(val message: String) : FeedUiState
}

sealed interface TranslationUiState {
    data object Processing : TranslationUiState
    data class Success(val translation: PostTranslation) : TranslationUiState
    data class Unsupported(val language: TranslationLanguage, val message: String) : TranslationUiState
    data class Error(val language: TranslationLanguage, val message: String) : TranslationUiState
}

data class LikesSheetState(
    val post: CommunityPost,
    val items: List<PostLike> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val nextCursor: DocumentSnapshot? = null,
    val error: String? = null
)

sealed interface PublicProfileUiState {
    data object Loading : PublicProfileUiState
    data class Ready(
        val profile: PublicProfile,
        val posts: List<CommunityPost> = emptyList(),
        val replies: List<PostReply> = emptyList(),
        val savedPosts: List<CommunityPost> = emptyList(),
        val destinations: List<String> = emptyList()
    ) : PublicProfileUiState
    data class Unavailable(val reason: String) : PublicProfileUiState
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MainViewModel(
    private val currentUserId: String,
    firebaseUser: FirebaseUser,
    private val repository: CommunityRepository,
    private val aiRepository: GeminiAiRepository,
    private val sessionPreferences: SessionPreferences,
    private val audioPlayerManager: AudioPlayerManager,
    private val ttsPlayer: TranslatedTtsPlayer,
    private val proximityHelper: LocationProximityHelper,
    private val railwayDataProvider: RailwayDataProvider = AuthorizedBackendRailwayDataProvider()
) : ViewModel() {

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _coachOnlyMode = MutableStateFlow(false)
    val coachOnlyMode: StateFlow<Boolean> = _coachOnlyMode.asStateFlow()

    private val _translationStates = MutableStateFlow<Map<String, TranslationUiState>>(emptyMap())
    val translationStates: StateFlow<Map<String, TranslationUiState>> = _translationStates.asStateFlow()

    private val _activePostTranslationKey = MutableStateFlow<Map<String, String>>(emptyMap())
    val activePostTranslationKey: StateFlow<Map<String, String>> = _activePostTranslationKey.asStateFlow()

    private val _proximityResult = MutableStateFlow<ProximityCheckResult?>(null)
    val proximityResult: StateFlow<ProximityCheckResult?> = _proximityResult.asStateFlow()

    private val _pastJourneys = MutableStateFlow<List<JourneyCheckIn>>(emptyList())
    val pastJourneys: StateFlow<List<JourneyCheckIn>> = _pastJourneys.asStateFlow()

    private val _sharedPreviewPost = MutableStateFlow<Result<CommunityPost?>?>(null)
    val sharedPreviewPost: StateFlow<Result<CommunityPost?>?> = _sharedPreviewPost.asStateFlow()

    private val _liveRunningStatus = MutableStateFlow<TrainRunningStatus?>(null)
    val liveRunningStatus: StateFlow<TrainRunningStatus?> = _liveRunningStatus.asStateFlow()

    private val _stationBoard = MutableStateFlow<StationBoardSnapshot?>(null)
    val stationBoard: StateFlow<StationBoardSnapshot?> = _stationBoard.asStateFlow()

    private val _livePlatformAssignment = MutableStateFlow<PlatformAssignment?>(null)
    val livePlatformAssignment: StateFlow<PlatformAssignment?> = _livePlatformAssignment.asStateFlow()

    private val _scheduledArrivalAdvisory = MutableStateFlow<String?>(null)
    val scheduledArrivalAdvisory: StateFlow<String?> = _scheduledArrivalAdvisory.asStateFlow()

    private val _railRefreshTick = MutableStateFlow(0L)
    private var lastAutomaticRailFetchMs: Long = 0L
    private val _rotatedOutOwnPostIds = MutableStateFlow<Set<String>>(emptySet())
    private val _homeRefreshSeed = MutableStateFlow(0L)
    private val _isRefreshingHome = MutableStateFlow(false)
    val isRefreshingHome: StateFlow<Boolean> = _isRefreshingHome.asStateFlow()

    // Sharded counters & optimistic interaction state
    private val _serverCounters = MutableStateFlow<Map<String, PostEngagementCounters>>(emptyMap())
    private val _optimisticLikeOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _optimisticRepostOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _serverRepostedOriginals = MutableStateFlow<Set<String>>(emptySet())
    private val _referencedMediaPosts = MutableStateFlow<Map<String, CommunityPost>>(emptyMap())
    val referencedMediaPosts: StateFlow<Map<String, CommunityPost>> = _referencedMediaPosts.asStateFlow()

    private val _likesSheetState = MutableStateFlow<LikesSheetState?>(null)
    val likesSheetState: StateFlow<LikesSheetState?> = _likesSheetState.asStateFlow()

    private val _publicProfileState = MutableStateFlow<PublicProfileUiState?>(null)
    val publicProfileState: StateFlow<PublicProfileUiState?> = _publicProfileState.asStateFlow()

    private val _likedPostsHydrated = MutableStateFlow<List<CommunityPost>>(emptyList())
    val likedPosts: StateFlow<List<CommunityPost>> = _likedPostsHydrated.asStateFlow()

    private val _userReplies = MutableStateFlow<List<PostReply>>(emptyList())
    val userReplies: StateFlow<List<PostReply>> = _userReplies.asStateFlow()

    private val _previewReplies = MutableStateFlow<Map<String, List<PostReply>>>(emptyMap())
    val previewReplies: StateFlow<Map<String, List<PostReply>>> = _previewReplies.asStateFlow()

    // Track already-hydrated post signatures + TTL to prevent redundant Firestore fan-out reads at 20M scale
    private val hydratedCounterAtMs = ConcurrentHashMap<String, Long>()
    private val hydratedReplySig = ConcurrentHashMap<String, Long>()
    private val checkedRepostIds = ConcurrentHashMap.newKeySet<String>()
    private val autoCompletedTrainKeys = ConcurrentHashMap.newKeySet<String>()

    val playbackState: StateFlow<PlaybackState> = audioPlayerManager.playbackState

    val isDarkTheme: StateFlow<Boolean> = sessionPreferences.isDarkTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val userAccount: StateFlow<UserAccount?> = repository.observeUserAccount(currentUserId)
        .catch { err ->
            val fsErr = err.unwrapFirestoreException()
            if (fsErr == null && err is CancellationException) throw err
            Log.w(TAG, "Error observing user account", fsErr ?: err)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val trainFeedState: StateFlow<FeedUiState> = combine(userAccount, _coachOnlyMode) { account, coachOnly ->
        account to coachOnly
    }.flatMapLatest { (account, coachOnly) ->
        if (account == null || !account.hasActiveTrain()) {
            flowOf(FeedUiState.NotCheckedIn)
        } else {
            val coachFilter = if (coachOnly && account.activeCoach.isNotBlank()) {
                account.activeCoach
            } else {
                null
            }
            val trainStream = repository.observeTrainFeed(
                trainKey = account.activeTrainKey,
                userBoardSeq = account.activeBoardingSeq,
                userDestSeq = account.activeDestinationSeq,
                coachFilter = coachFilter
            )
            val tapStream = if (!coachOnly && account.activeTrainRunId.isNotBlank()) {
                repository.observeTrainAtPlatformFeedForTrain(
                    trainRunId = account.activeTrainRunId,
                    userBoardSeq = account.activeBoardingSeq,
                    userDestSeq = account.activeDestinationSeq
                ).catch { emit(emptyList()) }
            } else {
                flowOf(emptyList())
            }

            combine(
                trainStream,
                tapStream,
                _rotatedOutOwnPostIds,
                _homeRefreshSeed
            ) { trainPosts, tapPosts, rotatedOwnIds, refreshSeed ->
                val merged = (trainPosts + tapPosts)
                    .distinctBy { it.id }
                    .filter { it.authorId !in account.blockedUserIds }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                val now = System.currentTimeMillis()
                val liveVisible = merged.filter { !it.isArchivedOrPreviousDay(now) && it.id !in rotatedOwnIds }
                val orderedToday = orderForHomeDiscovery(liveVisible, refreshSeed)
                FeedUiState.Ready(
                    todayPosts = orderedToday,
                    pastPosts = merged.filter { it.isArchivedOrPreviousDay(now) }
                ) as FeedUiState
            }.catch { err ->
                val fsErr = err.unwrapFirestoreException()
                if (fsErr == null && err is CancellationException) throw err
                Log.w(TAG, "Train feed stream error", fsErr ?: err)
                emit(FeedUiState.Error((fsErr ?: err).localizedMessage ?: "Failed to load train feed"))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FeedUiState.Loading)

    val platformFeedState: StateFlow<FeedUiState> = userAccount
        .flatMapLatest { account ->
            if (account == null || !account.hasActivePlatform()) {
                flowOf(FeedUiState.NotCheckedIn)
            } else {
                val pfStream = repository.observePlatformFeed(account.activePlatformKey)
                val tapStream = repository.observeTrainAtPlatformFeedForPlatform(account.activePlatformKey)
                    .catch { emit(emptyList()) }

                combine(
                    pfStream,
                    tapStream,
                    _rotatedOutOwnPostIds,
                    _homeRefreshSeed
                ) { pfPosts, tapPosts, rotatedOwnIds, refreshSeed ->
                    val merged = (pfPosts + tapPosts)
                        .distinctBy { it.id }
                        .filter { it.authorId !in account.blockedUserIds }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    val now = System.currentTimeMillis()
                    val liveVisible = merged.filter { !it.isArchivedOrPreviousDay(now) && it.id !in rotatedOwnIds }
                    val orderedToday = orderForHomeDiscovery(liveVisible, refreshSeed)
                    FeedUiState.Ready(
                        todayPosts = orderedToday,
                        pastPosts = merged.filter { it.isArchivedOrPreviousDay(now) }
                    ) as FeedUiState
                }.catch { err ->
                    val fsErr = err.unwrapFirestoreException()
                    if (fsErr == null && err is CancellationException) throw err
                    Log.w(TAG, "Platform feed stream error", fsErr ?: err)
                    emit(FeedUiState.Error((fsErr ?: err).localizedMessage ?: "Failed to load platform feed"))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FeedUiState.Loading)

    val stationWideFeedState: StateFlow<FeedUiState> = userAccount
        .flatMapLatest { account ->
            if (account == null || !account.hasActiveStationWide()) {
                flowOf(FeedUiState.NotCheckedIn)
            } else {
                val swKey = account.activeStationWideKey.ifBlank {
                    com.example.domain.model.stationWidePartitionKey(account.activeStationCode)
                }
                combine(
                    repository.observeStationWideFeed(swKey),
                    _rotatedOutOwnPostIds,
                    _homeRefreshSeed
                ) { swPosts, rotatedOwnIds, refreshSeed ->
                    val filtered = swPosts
                        .filter { it.authorId !in account.blockedUserIds }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    val now = System.currentTimeMillis()
                    val liveVisible = filtered.filter { !it.isArchivedOrPreviousDay(now) && it.id !in rotatedOwnIds }
                    FeedUiState.Ready(
                        todayPosts = orderForHomeDiscovery(liveVisible, refreshSeed),
                        pastPosts = filtered.filter { it.isArchivedOrPreviousDay(now) }
                    ) as FeedUiState
                }.catch { err ->
                    val fsErr = err.unwrapFirestoreException()
                    if (fsErr == null && err is CancellationException) throw err
                    Log.w(TAG, "Station-wide feed stream error", fsErr ?: err)
                    emit(FeedUiState.Error((fsErr ?: err).localizedMessage ?: "Failed to load station concourse feed"))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FeedUiState.Loading)

    val authorPosts: StateFlow<List<CommunityPost>> = userAccount
        .flatMapLatest { account ->
            if (account == null) flowOf(emptyList())
            else repository.observeAuthorPosts(currentUserId)
                .catch { err ->
                    val fsErr = err.unwrapFirestoreException()
                    if (fsErr == null && err is CancellationException) throw err
                    Log.w(TAG, "Author posts error", fsErr ?: err)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val savedPostIds: StateFlow<Set<String>> = userAccount
        .flatMapLatest { account ->
            if (account == null) flowOf(emptySet())
            else repository.observeSavedPosts(currentUserId)
                .map { list -> list.map { it.postId }.toSet() }
                .catch { err ->
                    val fsErr = err.unwrapFirestoreException()
                    if (fsErr == null && err is CancellationException) throw err
                    emit(emptySet())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    private val serverLikedPostIds: StateFlow<Set<String>> = userAccount
        .flatMapLatest { account ->
            if (account == null) flowOf(emptySet())
            else repository.observeUserLikedPosts(currentUserId)
                .map { list -> list.map { it.postId }.toSet() }
                .catch { err ->
                    val fsErr = err.unwrapFirestoreException()
                    if (fsErr == null && err is CancellationException) throw err
                    emit(emptySet())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val likedPostIds: StateFlow<Set<String>> = combine(
        serverLikedPostIds,
        _optimisticLikeOverrides
    ) { serverSet, overrides ->
        val result = serverSet.toMutableSet()
        overrides.forEach { (postId, liked) ->
            if (liked) result.add(postId) else result.remove(postId)
        }
        result
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val repostedPostIds: StateFlow<Set<String>> = combine(
        _serverRepostedOriginals,
        _optimisticRepostOverrides
    ) { serverSet, overrides ->
        val result = serverSet.toMutableSet()
        overrides.forEach { (postId, reposted) ->
            if (reposted) result.add(postId) else result.remove(postId)
        }
        result
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val engagementCounters: StateFlow<Map<String, PostEngagementCounters>> = combine(
        _serverCounters,
        serverLikedPostIds,
        _optimisticLikeOverrides,
        _serverRepostedOriginals,
        _optimisticRepostOverrides
    ) { counters, serverLikes, likeOverrides, serverReposts, repostOverrides ->
        val allIds = counters.keys + likeOverrides.keys + repostOverrides.keys
        allIds.associateWith { id ->
            val base = counters[id] ?: PostEngagementCounters()
            val likeDelta = when (likeOverrides[id]) {
                true -> if (id in serverLikes) 0L else 1L
                false -> if (id in serverLikes) -1L else 0L
                null -> 0L
            }
            val repostDelta = when (repostOverrides[id]) {
                true -> if (id in serverReposts) 0L else 1L
                false -> if (id in serverReposts) -1L else 0L
                null -> 0L
            }
            base.copy(
                likes = (base.likes + likeDelta).coerceAtLeast(0L),
                reposts = (base.reposts + repostDelta).coerceAtLeast(0L)
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val notifications: StateFlow<List<com.example.domain.model.UserNotification>> = userAccount
        .flatMapLatest { account ->
            if (account == null) flowOf(emptyList())
            else repository.observeNotifications(currentUserId)
                .map { list ->
                    list.filterNot { notif ->
                        notif.eventType == "POST_PUBLISHED" ||
                            (notif.actorId == currentUserId &&
                                notif.eventType in setOf("REPLY_POSTED", "VOICE_REPLY_POSTED"))
                    }
                }
                .catch { err ->
                    val fsErr = err.unwrapFirestoreException()
                    if (fsErr == null && err is CancellationException) throw err
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            try {
                val pendingName = sessionPreferences.pendingDisplayName.firstOrNull().orEmpty().trim()
                val resolvedName = firebaseUser.displayName?.trim()?.takeIf { it.isNotBlank() }
                    ?: pendingName.takeIf { it.isNotBlank() }
                    ?: firebaseUser.email?.substringBefore("@")?.trim()?.takeIf { it.isNotBlank() }
                    ?: "Rail Passenger"
                repository.ensureUserAccount(
                    uid = currentUserId,
                    displayName = resolvedName,
                    photoUrl = firebaseUser.photoUrl?.toString().orEmpty(),
                    email = firebaseUser.email.orEmpty()
                )
                if (pendingName.isNotBlank()) {
                    sessionPreferences.clearPendingDisplayName()
                }
                _pastJourneys.value = repository.observeUserJourneys(currentUserId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to ensure user account", e)
                _statusBanner.value = e.localizedMessage ?: "Failed to initialize profile"
            }
        }

        viewModelScope.launch {
            audioPlayerManager.playbackError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _statusBanner.value = err
                    audioPlayerManager.clearPlaybackError()
                }
            }
        }

        // Debounced, incremental batch hydration of counters, reply previews, repost state & referenced repost media
        viewModelScope.launch {
            combine(trainFeedState, platformFeedState, stationWideFeedState, authorPosts) { tState, pState, swState, mine ->
                buildList {
                    (tState as? FeedUiState.Ready)?.let {
                        addAll(it.todayPosts)
                        addAll(it.pastPosts)
                    }
                    (pState as? FeedUiState.Ready)?.let {
                        addAll(it.todayPosts)
                        addAll(it.pastPosts)
                    }
                    (swState as? FeedUiState.Ready)?.let {
                        addAll(it.todayPosts)
                        addAll(it.pastPosts)
                    }
                    addAll(mine)
                }.distinctBy { it.id }
            }
                .debounce(250L)
                .collect { allPosts ->
                    if (allPosts.isEmpty()) return@collect
                    val now = System.currentTimeMillis()

                    val staleCounterIds = allPosts
                        .filter { post ->
                            val last = hydratedCounterAtMs[post.id] ?: 0L
                            now - last > 30_000L
                        }
                        .map { it.id }
                    if (staleCounterIds.isNotEmpty()) {
                        val fetchedCounters = runCatching { repository.fetchEngagementForPosts(staleCounterIds) }
                            .getOrDefault(emptyMap())
                        if (fetchedCounters.isNotEmpty()) {
                            fetchedCounters.keys.forEach { hydratedCounterAtMs[it] = now }
                            _serverCounters.update { it + fetchedCounters }
                        }
                    }

                    val postsNeedingReplyPreviews = allPosts
                        .filter { post ->
                            post.repliesCount > 0L && hydratedReplySig[post.id] != post.repliesCount
                        }
                        .map { it.id }
                    if (postsNeedingReplyPreviews.isNotEmpty()) {
                        val fetchedPreviews = runCatching {
                            repository.fetchReplyPreviewsForPosts(postsNeedingReplyPreviews, perPostLimit = 3L)
                        }.getOrDefault(emptyMap())
                        if (fetchedPreviews.isNotEmpty()) {
                            allPosts.filter { it.id in fetchedPreviews.keys }.forEach {
                                hydratedReplySig[it.id] = it.repliesCount
                            }
                            _previewReplies.update { it + fetchedPreviews }
                        }
                    }

                    val uncheckedRepostIds = allPosts
                        .map { it.id }
                        .filter { checkedRepostIds.add(it) }
                    if (uncheckedRepostIds.isNotEmpty()) {
                        val reposted = runCatching { repository.fetchUserRepostedOriginalIds(uncheckedRepostIds) }
                            .getOrDefault(emptySet())
                        if (reposted.isNotEmpty()) {
                            _serverRepostedOriginals.update { it + reposted }
                        }
                    }

                    // Hydrate referenced original media for reposts without duplicating media files
                    val missingRefIds = allPosts
                        .filter { it.isRepost }
                        .mapNotNull { it.mediaRefPostId.ifBlank { it.repostedFromPostId }.takeIf(String::isNotBlank) }
                        .filter { refId -> allPosts.none { it.id == refId } && !_referencedMediaPosts.value.containsKey(refId) }
                        .distinct()
                    if (missingRefIds.isNotEmpty()) {
                        val refs = runCatching { repository.fetchAccessiblePostsByIds(missingRefIds) }
                            .getOrDefault(emptyList())
                        if (refs.isNotEmpty()) {
                            _referencedMediaPosts.update { current -> current + refs.associateBy { it.id } }
                        }
                    }
                }
        }

        // Hydrate liked posts list for the Profile Liked tab
        viewModelScope.launch {
            serverLikedPostIds.collect { ids ->
                if (ids.isEmpty()) {
                    _likedPostsHydrated.value = emptyList()
                } else {
                    val fetched = runCatching { repository.fetchAccessiblePostsByIds(ids.toList()) }
                        .getOrDefault(emptyList())
                    _likedPostsHydrated.value = fetched
                }
            }
        }

        // Keep Profile Replies live-synced whenever accessible posts/feeds change
        viewModelScope.launch {
            combine(trainFeedState, platformFeedState, stationWideFeedState, authorPosts, _likedPostsHydrated) { tState, pState, swState, mine, liked ->
                buildSet {
                    (tState as? FeedUiState.Ready)?.let { r ->
                        r.todayPosts.forEach { add(it.id) }
                        r.pastPosts.forEach { add(it.id) }
                    }
                    (pState as? FeedUiState.Ready)?.let { r ->
                        r.todayPosts.forEach { add(it.id) }
                        r.pastPosts.forEach { add(it.id) }
                    }
                    (swState as? FeedUiState.Ready)?.let { r ->
                        r.todayPosts.forEach { add(it.id) }
                        r.pastPosts.forEach { add(it.id) }
                    }
                    mine.forEach { add(it.id) }
                    liked.forEach { add(it.id) }
                }.toList()
            }
                .distinctUntilChanged()
                .debounce(450L)
                .collect { candidateIds ->
                    if (candidateIds.isNotEmpty()) {
                        _userReplies.value = runCatching {
                            repository.fetchUserRepliesAcrossPosts(currentUserId, candidateIds)
                        }.getOrDefault(_userReplies.value)
                    }
                }
        }

        viewModelScope.launch {
            combine(userAccount, _railRefreshTick) { account, _ -> account }
                .collect { account ->
                    refreshLiveRailDataForAccount(account)
                }
        }

        viewModelScope.launch {
            while (true) {
                delay(90_000L)
                _railRefreshTick.update { it + 1L }
            }
        }

        // Reactive playback progress ticker: runs ONLY while audio is actively playing (zero idle battery drain)
        viewModelScope.launch {
            audioPlayerManager.playbackState
                .map { it.isPlaying }
                .distinctUntilChanged()
                .flatMapLatest { playing ->
                    if (!playing) flowOf(Unit)
                    else flow {
                        while (true) {
                            audioPlayerManager.refreshProgress()
                            delay(200L)
                            emit(Unit)
                        }
                    }
                }
                .collect()
        }
    }

    fun refreshProfileActivity() {
        viewModelScope.launch {
            val candidateIds = buildSet {
                (trainFeedState.value as? FeedUiState.Ready)?.let {
                    it.todayPosts.forEach { p -> add(p.id) }
                    it.pastPosts.forEach { p -> add(p.id) }
                }
                (platformFeedState.value as? FeedUiState.Ready)?.let {
                    it.todayPosts.forEach { p -> add(p.id) }
                    it.pastPosts.forEach { p -> add(p.id) }
                }
                (stationWideFeedState.value as? FeedUiState.Ready)?.let {
                    it.todayPosts.forEach { p -> add(p.id) }
                    it.pastPosts.forEach { p -> add(p.id) }
                }
                authorPosts.value.forEach { add(it.id) }
                _likedPostsHydrated.value.forEach { add(it.id) }
            }.toList()
            _userReplies.value = runCatching {
                repository.fetchUserRepliesAcrossPosts(currentUserId, candidateIds)
            }.getOrDefault(emptyList())
            _pastJourneys.value = runCatching {
                repository.observeUserJourneys(currentUserId)
            }.getOrDefault(_pastJourneys.value)
        }
    }

    private fun orderForHomeDiscovery(
        posts: List<CommunityPost>,
        refreshSeed: Long
    ): List<CommunityPost> {
        if (refreshSeed == 0L || posts.size <= 1) return posts
        val peerPosts = posts.filter { it.authorId != currentUserId }
        val otherPosts = posts.filter { it.authorId == currentUserId }
        if (peerPosts.isEmpty()) return otherPosts
        val shift = (refreshSeed % peerPosts.size).toInt()
        val rotatedPeers = if (shift == 0) peerPosts else peerPosts.drop(shift) + peerPosts.take(shift)
        return rotatedPeers + otherPosts
    }

    fun refreshHomeFeed() {
        viewModelScope.launch {
            _isRefreshingHome.value = true
            val seenOwnIds = buildSet {
                (trainFeedState.value as? FeedUiState.Ready)?.todayPosts
                    ?.filter { it.authorId == currentUserId }
                    ?.forEach { add(it.id) }
                (platformFeedState.value as? FeedUiState.Ready)?.todayPosts
                    ?.filter { it.authorId == currentUserId }
                    ?.forEach { add(it.id) }
                (stationWideFeedState.value as? FeedUiState.Ready)?.todayPosts
                    ?.filter { it.authorId == currentUserId }
                    ?.forEach { add(it.id) }
            }
            if (seenOwnIds.isNotEmpty()) {
                _rotatedOutOwnPostIds.update { it + seenOwnIds }
            }
            _homeRefreshSeed.update { it + 1L }
            lastAutomaticRailFetchMs = 0L
            _railRefreshTick.update { it + 1L }
            delay(350L)
            _isRefreshingHome.value = false
        }
    }

    fun refreshLiveRailData() {
        lastAutomaticRailFetchMs = 0L
        _railRefreshTick.update { it + 1L }
    }

    private suspend fun refreshLiveRailDataForAccount(account: UserAccount?) {
        if (account == null) {
            _liveRunningStatus.value = null
            _livePlatformAssignment.value = null
            _stationBoard.value = null
            _scheduledArrivalAdvisory.value = null
            return
        }

        if (account.activePlatformKey.isNotBlank() && !account.hasActivePlatform()) {
            runCatching { repository.expirePlatformCheckIn() }
                .onSuccess {
                    _statusBanner.value = "Platform check-in ended. Select your station or train to continue."
                }
        }

        val now = System.currentTimeMillis()
        if (lastAutomaticRailFetchMs > 0L && (now - lastAutomaticRailFetchMs) < 30_000L) {
            return
        }
        lastAutomaticRailFetchMs = now

        if (account.hasActiveTrain()) {
            val train = IndianRailCatalog.findTrain(account.activeTrainId)
            val serviceDate = account.activeServiceDate.ifBlank { TimeUtils.todayIstServiceDate() }
            val dirCode = account.activeDirectionCode.ifBlank { train?.directionCode ?: "UP" }
            val trainRun = TrainRun(
                trainRunId = account.activeTrainRunId.ifBlank {
                    TrainRun.buildId(account.activeTrainId, serviceDate, dirCode)
                },
                trainId = account.activeTrainId,
                trainNumber = train?.number ?: account.activeTrainId,
                trainName = train?.name ?: "Train ${account.activeTrainId}",
                serviceDate = serviceDate,
                directionCode = dirCode,
                directionLabel = train?.directionLabel ?: dirCode
            )
            val stationCode = train?.stops
                ?.firstOrNull { it.stopSequence == account.activeBoardingSeq }
                ?.stationCode
                ?: account.activeStationCode.ifBlank { "NDLS" }

            val runningStatus = railwayDataProvider.getTrainRunningStatus(trainRun)
            val pfAssignment = railwayDataProvider.getPlatformAssignment(stationCode, trainRun)
            _liveRunningStatus.value = runningStatus
            _livePlatformAssignment.value = pfAssignment

            // Auto-complete ONLY upon authoritative verified live arrival at passenger destination.
            if (IndianRailCatalog.isConfirmedArrivalForJourney(account, runningStatus)) {
                if (autoCompletedTrainKeys.add(account.activeTrainKey)) {
                    runCatching { repository.completeActiveTrainJourney() }
                        .onSuccess {
                            _scheduledArrivalAdvisory.value = null
                            _pastJourneys.value = runCatching {
                                repository.observeUserJourneys(currentUserId)
                            }.getOrDefault(_pastJourneys.value)
                            _statusBanner.value = "Verified arrival for Train ${account.activeTrainId}. All your notes & media remain preserved."
                        }
                }
                _liveRunningStatus.value = runningStatus
                return
            }

            _scheduledArrivalAdvisory.value = if (IndianRailCatalog.isScheduledArrivalPassed(account, now)) {
                "Scheduled arrival time has passed, but live arrival is not confirmed (train may be delayed). Your journey remains active until confirmed arrival or manual checkout."
            } else {
                null
            }
        } else {
            _liveRunningStatus.value = null
            _livePlatformAssignment.value = null
            _scheduledArrivalAdvisory.value = null
        }

        if (account.activeStationCode.isNotBlank()) {
            _stationBoard.value = railwayDataProvider.getStationBoard(
                stationCode = account.activeStationCode,
                serviceDate = TimeUtils.todayIstServiceDate()
            )
        } else {
            _stationBoard.value = null
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun toggleTheme(dark: Boolean) {
        viewModelScope.launch {
            sessionPreferences.setDarkTheme(dark)
            runCatching { repository.updateProfilePreferences(darkTheme = dark) }
        }
    }

    fun setCoachOnlyMode(enabled: Boolean) {
        _coachOnlyMode.value = enabled
    }

    fun toggleAudioPlayback(postId: String, audioBase64: String) {
        audioPlayerManager.togglePlayBase64(postId, audioBase64)
    }

    fun verifyStationProximity(station: Station) {
        viewModelScope.launch {
            val result = proximityHelper.checkSingleShotProximity(station)
            result.onSuccess { check ->
                _proximityResult.value = check
                _statusBanner.value = if (check.isWithinStationPerimeter) {
                    "Station proximity confirmed (${check.distanceMeters.toInt()}m from ${check.stationCode})"
                } else {
                    "Location signal recorded (${(check.distanceMeters / 1000).toInt()} km from ${check.stationCode})"
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Location unavailable — continuing without GPS"
            }
        }
    }

    fun checkInTrainJourney(
        trainId: String,
        trainName: String,
        serviceDate: String,
        direction: String,
        boardingStationCode: String,
        destinationStationCode: String,
        boardingSeq: Int,
        destinationSeq: Int,
        coach: String,
        pnrLast4: String,
        preferredLanguage: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val prox = _proximityResult.value?.isWithinStationPerimeter == true
                val dirCode = IndianRailCatalog.findTrain(trainId)?.directionCode
                    ?: if (direction.contains("Down", ignoreCase = true)) "DN" else "UP"
                repository.checkInTrainJourney(
                    trainId = trainId,
                    trainName = trainName,
                    serviceDate = serviceDate,
                    direction = direction,
                    boardingStationCode = boardingStationCode,
                    destinationStationCode = destinationStationCode,
                    boardingSeq = boardingSeq,
                    destinationSeq = destinationSeq,
                    coach = coach,
                    pnrLast4 = pnrLast4,
                    proximityVerified = prox,
                    preferredLanguage = preferredLanguage,
                    directionCode = dirCode
                )
                autoCompletedTrainKeys.remove(com.example.domain.model.trainPartitionKey(trainId, serviceDate))
                sessionPreferences.setPreferredLanguage(preferredLanguage)
                _pastJourneys.value = repository.observeUserJourneys(currentUserId)
                _statusBanner.value = "Checked into Train $trainId ($boardingStationCode → $destinationStationCode)"
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Failed to save journey check-in"
            }
        }
    }

    fun endTrainJourney() {
        viewModelScope.launch {
            runCatching { repository.completeActiveTrainJourney() }
                .onSuccess {
                    _pastJourneys.value = runCatching {
                        repository.observeUserJourneys(currentUserId)
                    }.getOrDefault(_pastJourneys.value)
                    _statusBanner.value = "Train journey ended. Your notes stay saved — select a new train anytime."
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to end journey" }
        }
    }

    fun checkInPlatform(
        stationCode: String,
        stationName: String,
        platformNumber: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val prox = _proximityResult.value?.let {
                    it.stationCode == stationCode && it.isWithinStationPerimeter
                } ?: false
                repository.checkInPlatform(
                    stationCode = stationCode,
                    stationName = stationName,
                    platformNumber = platformNumber,
                    proximityVerified = prox
                )
                _statusBanner.value = "Checked into $stationCode Platform $platformNumber (expires in 3h)"
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Platform check-in failed"
            }
        }
    }

    fun leavePlatform() {
        viewModelScope.launch {
            runCatching { repository.expirePlatformCheckIn() }
                .onSuccess { _statusBanner.value = "Platform check-in ended" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun checkInStationWide(
        stationCode: String,
        stationName: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val prox = _proximityResult.value?.let {
                    it.stationCode == stationCode && it.isWithinStationPerimeter
                } ?: false
                repository.checkInStationWide(
                    stationCode = stationCode,
                    stationName = stationName,
                    proximityVerified = prox
                )
                _statusBanner.value = "Joined $stationCode Station Concourse community"
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Station concourse check-in failed"
            }
        }
    }

    fun leaveStationWide() {
        viewModelScope.launch {
            runCatching { repository.leaveStationWide() }
                .onSuccess { _statusBanner.value = "Left station concourse feed" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // --- Optimistic Sharded Live Like System ---

    fun toggleLike(post: CommunityPost) {
        val acct = userAccount.value ?: return
        val currentlyLiked = post.id in likedPostIds.value
        val nextLiked = !currentlyLiked

        // Immediate optimistic UI update
        _optimisticLikeOverrides.update { it + (post.id to nextLiked) }

        viewModelScope.launch {
            runCatching {
                repository.toggleLike(
                    postId = post.id,
                    displayName = acct.displayName,
                    photoUrl = acct.photoUrl,
                    audiencePartitionKey = post.audiencePartitionKey
                )
            }.onSuccess { serverLiked ->
                val freshCounters = runCatching { repository.fetchPostEngagementCounters(post.id) }.getOrNull()
                if (freshCounters != null) {
                    _serverCounters.update { it + (post.id to freshCounters) }
                }
                _optimisticLikeOverrides.update { it - post.id }
                if (serverLiked != nextLiked) {
                    _optimisticLikeOverrides.update { it + (post.id to serverLiked) }
                }
            }.onFailure { err ->
                // Roll back optimistic state on server rejection or failure
                _optimisticLikeOverrides.update { it - post.id }
                _statusBanner.value = err.localizedMessage ?: "Could not update like"
            }
        }
    }

    fun openLikesList(post: CommunityPost) {
        _likesSheetState.value = LikesSheetState(post = post, isLoading = true)
        viewModelScope.launch {
            runCatching { repository.fetchPostLikesPage(post.id, cursor = null, pageSize = 20) }
                .onSuccess { page ->
                    _likesSheetState.update { state ->
                        if (state?.post?.id != post.id) state
                        else state.copy(
                            items = page.items,
                            nextCursor = page.nextCursor,
                            hasMore = page.hasMore,
                            isLoading = false,
                            error = null
                        )
                    }
                }
                .onFailure { err ->
                    _likesSheetState.update { state ->
                        if (state?.post?.id != post.id) state
                        else state.copy(
                            isLoading = false,
                            error = err.localizedMessage ?: "Unable to load likes list"
                        )
                    }
                }
        }
    }

    fun loadMoreLikes() {
        val current = _likesSheetState.value ?: return
        if (!current.hasMore || current.isLoadingMore || current.nextCursor == null) return
        _likesSheetState.value = current.copy(isLoadingMore = true)
        viewModelScope.launch {
            runCatching {
                repository.fetchPostLikesPage(current.post.id, cursor = current.nextCursor, pageSize = 20)
            }.onSuccess { page ->
                _likesSheetState.update { state ->
                    if (state?.post?.id != current.post.id) state
                    else state.copy(
                        items = (state.items + page.items).distinctBy { it.userId },
                        nextCursor = page.nextCursor,
                        hasMore = page.hasMore,
                        isLoadingMore = false
                    )
                }
            }.onFailure { err ->
                _likesSheetState.update { state ->
                    if (state?.post?.id != current.post.id) state
                    else state.copy(isLoadingMore = false, error = err.localizedMessage)
                }
            }
        }
    }

    fun closeLikesList() {
        _likesSheetState.value = null
    }

    fun openPublicProfile(userId: String) {
        val blocked = userAccount.value?.blockedUserIds.orEmpty()
        if (userId in blocked) {
            _publicProfileState.value = PublicProfileUiState.Unavailable("You have blocked this passenger.")
            return
        }
        _publicProfileState.value = PublicProfileUiState.Loading
        viewModelScope.launch {
            val profile = repository.getPublicProfile(userId)
            if (profile == null) {
                _publicProfileState.value = PublicProfileUiState.Unavailable(
                    "This passenger profile has been deleted or is no longer available."
                )
                return@launch
            }
            val allInMemoryAccessible = buildList {
                (trainFeedState.value as? FeedUiState.Ready)?.let {
                    addAll(it.todayPosts)
                    addAll(it.pastPosts)
                }
                (platformFeedState.value as? FeedUiState.Ready)?.let {
                    addAll(it.todayPosts)
                    addAll(it.pastPosts)
                }
                (stationWideFeedState.value as? FeedUiState.Ready)?.let {
                    addAll(it.todayPosts)
                    addAll(it.pastPosts)
                }
                addAll(authorPosts.value)
                addAll(_likedPostsHydrated.value)
                addAll(_referencedMediaPosts.value.values)
            }.distinctBy { it.id }

            val remotePosts = userAccount.value?.let { acct ->
                runCatching { repository.fetchAccessibleAuthorPosts(userId, acct) }.getOrDefault(emptyList())
            }.orEmpty()

            val mergedAuthorPosts = (allInMemoryAccessible.filter { it.authorId == userId } + remotePosts)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }

            val candidatePostIds = (allInMemoryAccessible.map { it.id } + mergedAuthorPosts.map { it.id }).distinct()
            val authorReplies = if (candidatePostIds.isNotEmpty()) {
                runCatching { repository.fetchUserRepliesAcrossPosts(userId, candidatePostIds) }
                    .getOrDefault(emptyList())
            } else {
                emptyList()
            }

            val visibleSavedPosts = if (!profile.savedPostsPrivate && profile.publicSavedPostIds.isNotEmpty()) {
                runCatching { repository.fetchAccessiblePostsByIds(profile.publicSavedPostIds) }
                    .getOrDefault(emptyList())
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            } else {
                emptyList()
            }

            val derivedDestinations = mergedAuthorPosts.mapNotNull { post ->
                when {
                    post.trainId.isNotBlank() -> {
                        val train = IndianRailCatalog.findTrain(post.trainId)
                        val fromCode = train?.stops?.firstOrNull { it.stopSequence == post.boardingSeq }?.stationCode
                        val toCode = train?.stops?.firstOrNull { it.stopSequence == post.destinationSeq }?.stationCode
                        when {
                            !fromCode.isNullOrBlank() && !toCode.isNullOrBlank() ->
                                "${post.trainId} • $fromCode → $toCode"
                            post.stationCode.isNotBlank() ->
                                "${post.trainId} • ${post.stationCode}"
                            post.trainName.isNotBlank() ->
                                "${post.trainId} • ${post.trainName}"
                            else -> "Train ${post.trainId}"
                        }
                    }
                    post.stationCode.isNotBlank() ->
                        if (post.platformNumber.isNotBlank()) "${post.stationCode} Platform ${post.platformNumber}"
                        else post.stationCode
                    else -> null
                }
            }
            val allDestinations = (profile.visitedDestinations + derivedDestinations)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()

            _publicProfileState.value = PublicProfileUiState.Ready(
                profile = profile,
                posts = mergedAuthorPosts,
                replies = authorReplies,
                savedPosts = visibleSavedPosts,
                destinations = allDestinations
            )
        }
    }

    fun closePublicProfile() {
        _publicProfileState.value = null
    }

    // --- Repost & Quote Repost System ---

    fun createRepost(originalPost: CommunityPost, commentary: String) {
        val acct = userAccount.value ?: return
        if (originalPost.id in repostedPostIds.value) {
            _statusBanner.value = "You have already reposted this update"
            return
        }
        _optimisticRepostOverrides.update { it + (originalPost.id to true) }
        viewModelScope.launch {
            runCatching {
                repository.createRepost(
                    originalPost = originalPost,
                    userDisplayName = acct.displayName,
                    userPhotoUrl = acct.photoUrl,
                    commentary = commentary
                )
            }.onSuccess {
                _serverRepostedOriginals.update { it + originalPost.id }
                _optimisticRepostOverrides.update { it - originalPost.id }
                val fresh = runCatching { repository.fetchPostEngagementCounters(originalPost.id) }.getOrNull()
                if (fresh != null) _serverCounters.update { it + (originalPost.id to fresh) }
                _statusBanner.value = if (commentary.isBlank()) {
                    "Reposted within same community audience"
                } else {
                    "Quote repost published within same audience"
                }
            }.onFailure { err ->
                _optimisticRepostOverrides.update { it - originalPost.id }
                _statusBanner.value = err.localizedMessage ?: "Unable to repost"
            }
        }
    }

    fun removeRepost(originalPostId: String) {
        _optimisticRepostOverrides.update { it + (originalPostId to false) }
        viewModelScope.launch {
            runCatching { repository.removeRepost(originalPostId) }
                .onSuccess {
                    _serverRepostedOriginals.update { it - originalPostId }
                    _optimisticRepostOverrides.update { it - originalPostId }
                    val fresh = runCatching { repository.fetchPostEngagementCounters(originalPostId) }.getOrNull()
                    if (fresh != null) _serverCounters.update { it + (originalPostId to fresh) }
                    _statusBanner.value = "Repost removed"
                }
                .onFailure { err ->
                    _optimisticRepostOverrides.update { it - originalPostId }
                    _statusBanner.value = err.localizedMessage ?: "Failed to remove repost"
                }
        }
    }

    // --- Controlled Share Tracking ---

    fun recordShareAction(post: CommunityPost, actionType: ShareActionType) {
        viewModelScope.launch {
            runCatching {
                repository.recordShareEvent(
                    postId = post.id,
                    audiencePartitionKey = post.audiencePartitionKey,
                    actionType = actionType
                )
            }.onSuccess {
                val fresh = runCatching { repository.fetchPostEngagementCounters(post.id) }.getOrNull()
                if (fresh != null) {
                    _serverCounters.update { it + (post.id to fresh) }
                }
            }
        }
    }

    fun submitConfirmation(postId: String, vote: String) {
        viewModelScope.launch {
            runCatching { repository.submitConfirmation(postId, vote) }
                .onSuccess {
                    _statusBanner.value = if (vote == "STILL_ACTIVE") {
                        "Confirmed: still happening"
                    } else {
                        "Marked as resolved"
                    }
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Confirmation failed" }
        }
    }

    fun toggleSave(post: CommunityPost) {
        viewModelScope.launch {
            runCatching { repository.toggleSavePost(post.id, post.audiencePartitionKey) }
                .onSuccess { saved ->
                    _statusBanner.value = if (saved) "Saved to your profile (private)" else "Removed from saved"
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save post" }
        }
    }

    // --- Multilingual Translation System ---

    fun translatePostOnDemand(post: CommunityPost, targetLanguage: TranslationLanguage) {
        val providerVersion = TranslationCapabilityRegistry.currentCapability().providerVersion
        val cacheKey = TranslationCapabilityRegistry.buildCacheId(
            postId = post.id,
            postVersion = post.postVersion,
            targetLangCode = targetLanguage.code,
            providerVersion = providerVersion
        )
        _activePostTranslationKey.update { it + (post.id to cacheKey) }

        val existing = _translationStates.value[cacheKey]
        if (existing is TranslationUiState.Success || existing is TranslationUiState.Processing) return

        val mediaPost = if (post.audioBase64.isNotBlank()) {
            post
        } else {
            _referencedMediaPosts.value[post.mediaRefPostId.ifBlank { post.repostedFromPostId }]
        }
        val sourceText = listOf(post.transcript, post.textContent, post.repostCommentary)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val fallbackAudioB64 = mediaPost?.audioBase64.orEmpty()
        if (sourceText.isBlank() && fallbackAudioB64.isBlank()) {
            _statusBanner.value = "This post has no text or voice note to translate"
            return
        }

        if (!TranslationCapabilityRegistry.isLanguageSupported(targetLanguage.code)) {
            _translationStates.update {
                it + (cacheKey to TranslationUiState.Unsupported(
                    language = targetLanguage,
                    message = "${targetLanguage.displayName} is not currently supported by provider $providerVersion."
                ))
            }
            return
        }

        viewModelScope.launch {
            _translationStates.update { it + (cacheKey to TranslationUiState.Processing) }
            val cached = runCatching {
                repository.getCachedTranslation(
                    postId = post.id,
                    targetLangCode = targetLanguage.code,
                    postVersion = post.postVersion,
                    providerVersion = providerVersion
                )
            }.getOrNull()
            if (cached != null) {
                _translationStates.update { it + (cacheKey to TranslationUiState.Success(cached)) }
                return@launch
            }

            val result = if (sourceText.isNotBlank()) {
                aiRepository.translatePostText(
                    originalText = sourceText,
                    sourceLanguage = post.detectedLanguage.ifBlank { "auto" },
                    targetLanguage = targetLanguage
                )
            } else {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching {
                        val clean = fallbackAudioB64.substringAfter("base64,", fallbackAudioB64).trim()
                        Base64.decode(clean, Base64.DEFAULT)
                    }.getOrNull()
                }
                if (bytes == null || bytes.isEmpty()) {
                    Result.failure(IllegalStateException("Audio data unavailable for translation"))
                } else {
                    aiRepository.translateAudio(bytes, targetLanguage)
                }
            }
            result.onSuccess { tr ->
                val model = PostTranslation(
                    postId = post.id,
                    postVersion = post.postVersion,
                    targetLanguage = targetLanguage.code,
                    sourceLanguage = tr.detectedSourceLanguage,
                    translatedText = tr.translatedText,
                    translatedAudioRef = tr.translatedAudioRef,
                    providerVersion = tr.providerVersion,
                    machineGenerated = true
                )
                _translationStates.update { it + (cacheKey to TranslationUiState.Success(model)) }
                repository.saveCachedTranslation(
                    postId = post.id,
                    sourceLanguage = tr.detectedSourceLanguage,
                    targetLangCode = targetLanguage.code,
                    translatedText = tr.translatedText,
                    postVersion = post.postVersion,
                    providerVersion = tr.providerVersion,
                    translatedAudioRef = tr.translatedAudioRef
                )
            }.onFailure { err ->
                val state = if (err is UnsupportedLanguageException) {
                    TranslationUiState.Unsupported(targetLanguage, err.localizedMessage ?: "Unsupported language")
                } else {
                    TranslationUiState.Error(targetLanguage, err.localizedMessage ?: "Translation failed. Tap Retry.")
                }
                _translationStates.update { it + (cacheKey to state) }
            }
        }
    }

    fun playTranslatedTts(text: String, targetLanguage: TranslationLanguage) {
        if (text.isBlank()) return
        audioPlayerManager.stop()
        val ok = ttsPlayer.speak(text, targetLanguage)
        if (!ok) {
            viewModelScope.launch {
                _statusBanner.value = "Preparing spoken audio in ${targetLanguage.displayName}..."
                val synth = aiRepository.synthesizeSpeechAudio(text, targetLanguage)
                synth.onSuccess { audio ->
                    _statusBanner.value = null
                    audioPlayerManager.playAudioBytes(
                        id = "tts_${targetLanguage.code}_${text.hashCode()}",
                        bytes = audio.bytes,
                        mimeType = audio.mimeType
                    )
                }.onFailure {
                    _statusBanner.value = "Voice playback in ${targetLanguage.displayName} is unavailable right now."
                }
            }
        }
    }

    fun stopTranslatedTts() {
        ttsPlayer.stop()
        audioPlayerManager.stop()
    }

    fun reportPost(postId: String, reason: String) {
        viewModelScope.launch {
            runCatching { repository.submitReport(postId, reason) }
                .onSuccess { _statusBanner.value = "Report submitted for moderation review" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to submit report" }
        }
    }

    fun blockAuthor(authorId: String) {
        viewModelScope.launch {
            runCatching { repository.blockUser(authorId) }
                .onSuccess { _statusBanner.value = "Passenger blocked from your feeds" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to block user" }
        }
    }

    fun updateProfile(
        displayName: String,
        preferredLanguage: String,
        notificationsOptIn: Boolean,
        shareLocation: Boolean,
        likedPostsPrivate: Boolean? = null,
        savedPostsPrivate: Boolean? = null
    ) {
        viewModelScope.launch {
            runCatching {
                repository.updateProfilePreferences(
                    displayName = displayName,
                    preferredLanguage = preferredLanguage,
                    notificationsOptIn = notificationsOptIn,
                    shareLocationProximity = shareLocation,
                    likedPostsPrivate = likedPostsPrivate,
                    savedPostsPrivate = savedPostsPrivate
                )
                sessionPreferences.setPreferredLanguage(preferredLanguage)
            }.onSuccess {
                _statusBanner.value = "Profile & privacy settings updated"
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to update settings"
            }
        }
    }

    fun uploadProfilePhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            val encoded = ImageCompressor.compressAvatarToDataUri(context, uri)
            if (encoded == null) {
                _statusBanner.value = "Could not process selected photo. Try a smaller image."
                return@launch
            }
            runCatching { repository.updateProfilePhoto(encoded) }
                .onSuccess { _statusBanner.value = "Profile photo updated" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to update profile photo" }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            runCatching { repository.deletePost(postId) }
                .onSuccess {
                    if (playbackState.value.playingId == postId) {
                        audioPlayerManager.stop()
                    }
                    hydratedCounterAtMs.remove(postId)
                    hydratedReplySig.remove(postId)
                    checkedRepostIds.remove(postId)
                    _likedPostsHydrated.update { list -> list.filterNot { it.id == postId } }
                    _userReplies.update { list -> list.filterNot { it.postId == postId } }
                    _referencedMediaPosts.update { it - postId }
                    _previewReplies.update { it - postId }
                    _serverCounters.update { it - postId }
                    _optimisticLikeOverrides.update { it - postId }
                    _optimisticRepostOverrides.update { it - postId }
                    _serverRepostedOriginals.update { it - postId }
                    _statusBanner.value = "Post deleted everywhere"
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Could not delete post"
                }
        }
    }

    fun refreshPostRepliesPreview(postId: String) {
        viewModelScope.launch {
            val refreshed = runCatching {
                repository.fetchReplyPreviewsForPosts(listOf(postId), perPostLimit = 3L)
            }.getOrDefault(emptyMap())
            if (refreshed.isNotEmpty()) {
                _previewReplies.update { it + refreshed }
            }
            refreshProfileActivity()
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun loadControlledSharePreview(postId: String) {
        viewModelScope.launch {
            _sharedPreviewPost.value = null
            val res = runCatching { repository.getAccessiblePost(postId) }
            res.getOrNull()?.let { post ->
                runCatching {
                    repository.recordShareEvent(
                        postId = post.id,
                        audiencePartitionKey = post.audiencePartitionKey,
                        actionType = ShareActionType.SHARE_LINK_OPENED
                    )
                }
            }
            _sharedPreviewPost.value = res
        }
    }

    fun clearSharePreview() {
        _sharedPreviewPost.value = null
    }

    fun clearSessionCachesOnSignOut() {
        audioPlayerManager.clearCachedAudio()
        ttsPlayer.stop()
        Base64BitmapCache.clear()
        hydratedCounterAtMs.clear()
        hydratedReplySig.clear()
        checkedRepostIds.clear()
        _translationStates.value = emptyMap()
        _activePostTranslationKey.value = emptyMap()
        _serverCounters.value = emptyMap()
        _optimisticLikeOverrides.value = emptyMap()
        _optimisticRepostOverrides.value = emptyMap()
        _serverRepostedOriginals.value = emptySet()
        _referencedMediaPosts.value = emptyMap()
        _likesSheetState.value = null
        _publicProfileState.value = null
        _likedPostsHydrated.value = emptyList()
        _userReplies.value = emptyList()
        _previewReplies.value = emptyMap()
        _sharedPreviewPost.value = null
    }

    /**
     * Audience-scoped search: searches strictly across posts already authorized for the user's
     * active train journey, active platform check-in, train-at-platform window, and personal authored history.
     */
    fun filterAccessibleSearch(
        query: String,
        selectedCategory: String?,
        includePast: Boolean
    ): List<CommunityPost> {
        val pool = mutableMapOf<String, CommunityPost>()
        val addFromState: (FeedUiState) -> Unit = { state ->
            if (state is FeedUiState.Ready) {
                state.todayPosts.forEach { pool[it.id] = it }
                if (includePast) state.pastPosts.forEach { pool[it.id] = it }
            }
        }
        addFromState(trainFeedState.value)
        addFromState(platformFeedState.value)
        addFromState(stationWideFeedState.value)
        authorPosts.value.forEach { post ->
            if (includePast || !post.isExpired()) {
                pool.putIfAbsent(post.id, post)
            }
        }

        val q = query.trim().lowercase()
        return pool.values
            .filter { post ->
                val matchesCat = selectedCategory.isNullOrBlank() || post.category == selectedCategory
                val matchesQuery = q.isBlank() ||
                    post.transcript.lowercase().contains(q) ||
                    post.textContent.lowercase().contains(q) ||
                    post.repostCommentary.lowercase().contains(q) ||
                    post.authorName.lowercase().contains(q) ||
                    post.category.lowercase().contains(q) ||
                    post.stationCode.lowercase().contains(q) ||
                    post.trainId.lowercase().contains(q)
                matchesCat && matchesQuery
            }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    fun searchAccessibleAuthors(query: String): List<PublicProfile> {
        val q = query.trim().lowercase()
        val accounts = linkedMapOf<String, PublicProfile>()
        userAccount.value?.let { me ->
            accounts[me.userId] = PublicProfile(
                id = me.userId,
                userId = me.userId,
                displayName = me.displayName,
                photoUrl = me.photoUrl,
                preferredLanguage = me.preferredLanguage
            )
        }
        val collectFrom: (FeedUiState) -> Unit = { state ->
            if (state is FeedUiState.Ready) {
                (state.todayPosts + state.pastPosts).forEach { post ->
                    if (post.authorId.isNotBlank() && !accounts.containsKey(post.authorId)) {
                        accounts[post.authorId] = PublicProfile(
                            id = post.authorId,
                            userId = post.authorId,
                            displayName = post.authorName.ifBlank { "Rail Passenger" },
                            photoUrl = post.authorPhotoUrl,
                            preferredLanguage = post.detectedLanguage.ifBlank { "en" }
                        )
                    }
                }
            }
        }
        collectFrom(trainFeedState.value)
        collectFrom(platformFeedState.value)
        collectFrom(stationWideFeedState.value)
        return accounts.values.filter { profile ->
            q.isBlank() || profile.displayName.lowercase().contains(q)
        }
    }

    suspend fun deleteUserFirestoreData() {
        repository.deleteUserDocuments(currentUserId)
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayerManager.stop()
        ttsPlayer.release()
    }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
