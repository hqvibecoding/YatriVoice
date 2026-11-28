package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.SessionPreferences
import com.example.core.configureAppCheck
import com.example.data.rail.AuthorizedBackendRailwayDataProvider
import com.example.data.rail.LocationProximityHelper
import com.example.data.remote.BackendNetworkClient
import com.example.data.repository.AudioPlayerManager
import com.example.data.repository.AudioRecorderManager
import com.example.data.repository.AuthRepository
import com.example.data.repository.CommunityRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.TranslatedTtsPlayer
import com.example.domain.model.CommunityPost
import com.example.ui.components.LikesBottomSheet
import com.example.ui.components.PublicProfileDialog
import com.example.ui.components.SharePreviewDialog
import com.example.ui.components.SkeletonFeedList
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CreatePostScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.JourneyOnboardingScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.ThreadSheet
import com.example.ui.theme.PacificoWordmarkFont
import com.example.ui.theme.YatriVoiceTheme
import com.example.ui.viewmodel.ComposerViewModel
import com.example.ui.viewmodel.FeedUiState
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.ThreadViewModel
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

enum class YatriTab(val label: String, val icon: ImageVector, val testTag: String) {
    HOME("Home", Icons.Default.Home, "nav_home"),
    SEARCH("Search", Icons.Default.Search, "nav_search"),
    CREATE("Post", Icons.Default.AddCircle, "nav_create"),
    NOTIFICATIONS("Alerts", Icons.Default.Notifications, "nav_notifications"),
    PROFILE("Profile", Icons.Default.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {

    private val deepLinkPostId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        extractDeepLinkPostId(intent)

        val sessionPreferences = SessionPreferences(applicationContext)
        val authRepository = AuthRepository(sessionPreferences)

        setContent {
            val isDarkTheme by sessionPreferences.isDarkTheme
                .collectAsStateWithLifecycle(initialValue = true)
            val currentUser by authRepository.observeAuthState()
                .collectAsStateWithLifecycle(initialValue = authRepository.currentUser)
            val pendingDeepLinkPostId by deepLinkPostId.collectAsStateWithLifecycle()

            var isSigningIn by remember { mutableStateOf(false) }
            var authError by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                if (authRepository.currentUser == null) {
                    isSigningIn = true
                    authRepository.attemptSilentAutoSignIn(this@MainActivity)
                    isSigningIn = false
                }
            }

            LaunchedEffect(currentUser?.uid) {
                if (currentUser != null) {
                    authError = null
                }
            }

            YatriVoiceTheme(darkTheme = isDarkTheme) {
                val user = currentUser
                if (user == null) {
                    AuthScreen(
                        isLoading = isSigningIn,
                        errorMessage = authError,
                        onClearError = { authError = null },
                        onGoogleSignInClick = {
                            scope.launch {
                                isSigningIn = true
                                authError = null
                                val res = authRepository.signInWithGoogleInteractive(this@MainActivity)
                                isSigningIn = false
                                res.onFailure { err ->
                                    authError = err.localizedMessage ?: "Google Sign-In failed"
                                }
                            }
                        },
                        onEmailSignInClick = { email, password ->
                            scope.launch {
                                isSigningIn = true
                                authError = null
                                val res = authRepository.signInWithEmail(email, password)
                                isSigningIn = false
                                res.onFailure { err ->
                                    authError = err.localizedMessage ?: "Email Sign-In failed"
                                }
                            }
                        },
                        onEmailSignUpClick = { name, email, password ->
                            scope.launch {
                                isSigningIn = true
                                authError = null
                                val res = authRepository.signUpWithEmail(name, email, password)
                                isSigningIn = false
                                res.onFailure { err ->
                                    authError = err.localizedMessage ?: "Account creation failed"
                                }
                            }
                        },
                        onPasswordResetRequest = { email, onResult ->
                            scope.launch {
                                val res = authRepository.sendPasswordReset(email)
                                onResult(
                                    res.isSuccess,
                                    if (res.isSuccess) "Password reset link sent to $email. Please check your inbox and spam folder."
                                    else res.exceptionOrNull()?.localizedMessage ?: "Reset failed"
                                )
                            }
                        }
                    )
                } else {
                    // Key authenticated subtree on uid so logout/switch cleanly resets all ViewModels, listeners, and caches
                    key(user.uid) {
                        AuthenticatedYatriShell(
                            activity = this@MainActivity,
                            firebaseUser = user,
                            authRepository = authRepository,
                            sessionPreferences = sessionPreferences,
                            isDarkTheme = isDarkTheme,
                            pendingDeepLinkPostId = pendingDeepLinkPostId,
                            onClearDeepLink = { deepLinkPostId.value = null }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkPostId(intent)
    }

    private fun extractDeepLinkPostId(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "yatrivoice" && data.host == "post") {
            val id = data.lastPathSegment
            if (!id.isNullOrBlank()) {
                deepLinkPostId.value = id
            }
        }
    }
}

@Composable
private fun AuthenticatedYatriShell(
    activity: ComponentActivity,
    firebaseUser: FirebaseUser,
    authRepository: AuthRepository,
    sessionPreferences: SessionPreferences,
    isDarkTheme: Boolean,
    pendingDeepLinkPostId: String?,
    onClearDeepLink: () -> Unit
) {
    val appContext = LocalContext.current.applicationContext
    val databaseId = remember(appContext) { appContext.getString(R.string.firestore_database_id) }
    val firestore = remember(databaseId) {
        FirebaseFirestore.getInstance(databaseId).also { instance ->
            runCatching {
                instance.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(40L * 1024L * 1024L)
                            .build()
                    )
                }
            }
        }
    }
    val communityRepository = remember(firestore) { CommunityRepository(firestore) }
    val aiRepository = remember { GeminiAiRepository() }
    val audioPlayer = remember(appContext) { AudioPlayerManager(appContext) }
    val audioRecorder = remember(appContext) { AudioRecorderManager(appContext) }
    val ttsPlayer = remember(appContext) { TranslatedTtsPlayer(appContext) }
    val proximityHelper = remember(appContext) { LocationProximityHelper(appContext) }
    val backendApi = remember { BackendNetworkClient.createBackendApi() }
    val railwayDataProvider = remember(backendApi) {
        AuthorizedBackendRailwayDataProvider(backendApi = backendApi)
    }

    val mainViewModel: MainViewModel = viewModel(
        key = "main_${firebaseUser.uid}",
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(
                    currentUserId = firebaseUser.uid,
                    firebaseUser = firebaseUser,
                    repository = communityRepository,
                    aiRepository = aiRepository,
                    sessionPreferences = sessionPreferences,
                    audioPlayerManager = audioPlayer,
                    ttsPlayer = ttsPlayer,
                    proximityHelper = proximityHelper,
                    railwayDataProvider = railwayDataProvider
                ) as T
            }
        }
    )

    val composerViewModel: ComposerViewModel = viewModel(
        key = "composer_${firebaseUser.uid}",
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ComposerViewModel(
                    repository = communityRepository,
                    aiRepository = aiRepository,
                    recorderManager = audioRecorder,
                    playerManager = audioPlayer
                ) as T
            }
        }
    )

    val userAccount by mainViewModel.userAccount.collectAsStateWithLifecycle()
    val trainFeedState by mainViewModel.trainFeedState.collectAsStateWithLifecycle()
    val platformFeedState by mainViewModel.platformFeedState.collectAsStateWithLifecycle()
    val stationWideFeedState by mainViewModel.stationWideFeedState.collectAsStateWithLifecycle()
    val scheduledArrivalAdvisory by mainViewModel.scheduledArrivalAdvisory.collectAsStateWithLifecycle()
    val authorPosts by mainViewModel.authorPosts.collectAsStateWithLifecycle()
    val savedPostIds by mainViewModel.savedPostIds.collectAsStateWithLifecycle()
    val likedPostIds by mainViewModel.likedPostIds.collectAsStateWithLifecycle()
    val likedPosts by mainViewModel.likedPosts.collectAsStateWithLifecycle()
    val userReplies by mainViewModel.userReplies.collectAsStateWithLifecycle()
    val previewReplies by mainViewModel.previewReplies.collectAsStateWithLifecycle()
    val repostedPostIds by mainViewModel.repostedPostIds.collectAsStateWithLifecycle()
    val engagementCounters by mainViewModel.engagementCounters.collectAsStateWithLifecycle()
    val referencedMediaPosts by mainViewModel.referencedMediaPosts.collectAsStateWithLifecycle()
    val notifications by mainViewModel.notifications.collectAsStateWithLifecycle()
    val coachOnlyMode by mainViewModel.coachOnlyMode.collectAsStateWithLifecycle()
    val liveAssignment by mainViewModel.livePlatformAssignment.collectAsStateWithLifecycle()
    val liveRunningStatus by mainViewModel.liveRunningStatus.collectAsStateWithLifecycle()
    val stationBoard by mainViewModel.stationBoard.collectAsStateWithLifecycle()
    val playbackState by mainViewModel.playbackState.collectAsStateWithLifecycle()
    val translationStates by mainViewModel.translationStates.collectAsStateWithLifecycle()
    val activePostTranslationKey by mainViewModel.activePostTranslationKey.collectAsStateWithLifecycle()
    val proximityResult by mainViewModel.proximityResult.collectAsStateWithLifecycle()
    val pastJourneys by mainViewModel.pastJourneys.collectAsStateWithLifecycle()
    val statusBanner by mainViewModel.statusBanner.collectAsStateWithLifecycle()
    val sharedPreviewResult by mainViewModel.sharedPreviewPost.collectAsStateWithLifecycle()
    val likesSheetState by mainViewModel.likesSheetState.collectAsStateWithLifecycle()
    val publicProfileState by mainViewModel.publicProfileState.collectAsStateWithLifecycle()
    val isRefreshingHome by mainViewModel.isRefreshingHome.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(YatriTab.HOME) }
    var showOnboarding by rememberSaveable { mutableStateOf(false) }
    var activeThreadPost by remember { mutableStateOf<CommunityPost?>(null) }
    var activeSharePostId by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val currentAcctSnapshot = userAccount
    val requiresMandatoryLocation = currentAcctSnapshot != null &&
        !currentAcctSnapshot.hasActiveTrain() &&
        !currentAcctSnapshot.hasActivePlatform() &&
        !currentAcctSnapshot.hasActiveStationWide()
    val isOnboardingOpen = showOnboarding || requiresMandatoryLocation
    val isChromeHidden = currentAcctSnapshot == null || isOnboardingOpen

    LaunchedEffect(requiresMandatoryLocation) {
        if (requiresMandatoryLocation) {
            showOnboarding = true
        }
    }

    LaunchedEffect(pendingDeepLinkPostId) {
        val postId = pendingDeepLinkPostId
        if (!postId.isNullOrBlank()) {
            activeSharePostId = postId
            mainViewModel.loadControlledSharePreview(postId)
            onClearDeepLink()
        }
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            mainViewModel.clearBanner()
        }
    }

    BackHandler(
        enabled = (isOnboardingOpen && !requiresMandatoryLocation) ||
            (!isChromeHidden && currentTab != YatriTab.HOME)
    ) {
        if (isOnboardingOpen && !requiresMandatoryLocation) {
            showOnboarding = false
        } else if (!isChromeHidden) {
            currentTab = YatriTab.HOME
        }
    }

    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val allAccessiblePosts = remember(trainFeedState, platformFeedState, stationWideFeedState, authorPosts, likedPosts) {
        buildList {
            (trainFeedState as? FeedUiState.Ready)?.let {
                addAll(it.todayPosts)
                addAll(it.pastPosts)
            }
            (platformFeedState as? FeedUiState.Ready)?.let {
                addAll(it.todayPosts)
                addAll(it.pastPosts)
            }
            (stationWideFeedState as? FeedUiState.Ready)?.let {
                addAll(it.todayPosts)
                addAll(it.pastPosts)
            }
            addAll(authorPosts)
            addAll(likedPosts)
        }.distinctBy { it.id }
    }

    val navigateToProfile: (String) -> Unit = { targetUid ->
        if (targetUid == firebaseUser.uid) {
            activeThreadPost = null
            activeSharePostId = null
            mainViewModel.closeLikesList()
            mainViewModel.closePublicProfile()
            currentTab = YatriTab.PROFILE
        } else if (targetUid.isNotBlank()) {
            mainViewModel.openPublicProfile(targetUid)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 840.dp

        val shortRailBadge = remember(userAccount) {
            val acctSnapshot = userAccount
            when {
                acctSnapshot?.hasActiveTrain() == true -> {
                    val coachPart = acctSnapshot.activeCoach.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    "Train ${acctSnapshot.activeTrainId}$coachPart"
                }
                acctSnapshot?.hasActivePlatform() == true ->
                    "${acctSnapshot.activeStationCode} · PF ${acctSnapshot.activePlatformNumber}"
                acctSnapshot?.hasActiveStationWide() == true ->
                    "${acctSnapshot.activeStationCode} · Concourse"
                else -> "Select Train"
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.navigationBars,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isChromeHidden) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Train,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "YatriVoice",
                                        fontFamily = PacificoWordmarkFont,
                                        fontSize = 25.sp,
                                        lineHeight = 30.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { showOnboarding = true }
                                        .testTag("change_journey_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = shortRailBadge,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Icon(
                                            imageVector = Icons.Default.EditLocationAlt,
                                            contentDescription = "Change train or platform",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            },
            bottomBar = {
                if (!useNavRail && !isChromeHidden) {
                    NavigationBar {
                        YatriTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == YatriTab.NOTIFICATIONS && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadCount") } }) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && !isChromeHidden) {
                    NavigationRail {
                        YatriTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == YatriTab.NOTIFICATIONS && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadCount") } }) {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    if (currentAcctSnapshot == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Checking your railway station & journey...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SkeletonFeedList(count = 3)
                        }
                    } else if (isOnboardingOpen) {
                        JourneyOnboardingScreen(
                            initialLanguageCode = userAccount?.preferredLanguage ?: "en",
                            proximityResult = proximityResult,
                            isMandatorySelection = requiresMandatoryLocation,
                            onRequestProximity = { station -> mainViewModel.verifyStationProximity(station) },
                            onCompleteTrainCheckIn = { trainId, trainName, serviceDate, direction, bCode, dCode, bSeq, dSeq, coach, pnr4, lang ->
                                mainViewModel.checkInTrainJourney(
                                    trainId = trainId,
                                    trainName = trainName,
                                    serviceDate = serviceDate,
                                    direction = direction,
                                    boardingStationCode = bCode,
                                    destinationStationCode = dCode,
                                    boardingSeq = bSeq,
                                    destinationSeq = dSeq,
                                    coach = coach,
                                    pnrLast4 = pnr4,
                                    preferredLanguage = lang,
                                    onComplete = {
                                        showOnboarding = false
                                        currentTab = YatriTab.HOME
                                    }
                                )
                            },
                            onCompletePlatformCheckIn = { stCode, stName, pf ->
                                mainViewModel.checkInPlatform(
                                    stationCode = stCode,
                                    stationName = stName,
                                    platformNumber = pf,
                                    onComplete = {
                                        showOnboarding = false
                                        currentTab = YatriTab.HOME
                                    }
                                )
                            },
                            onCompleteStationWideCheckIn = { stCode, stName ->
                                mainViewModel.checkInStationWide(
                                    stationCode = stCode,
                                    stationName = stName,
                                    onComplete = {
                                        showOnboarding = false
                                        currentTab = YatriTab.HOME
                                    }
                                )
                            },
                            onDismiss = if (requiresMandatoryLocation) null else ({ showOnboarding = false })
                        )
                    } else {
                        when (currentTab) {
                            YatriTab.HOME -> HomeScreen(
                                userAccount = userAccount,
                                trainFeedState = trainFeedState,
                                platformFeedState = platformFeedState,
                                stationWideFeedState = stationWideFeedState,
                                authorPosts = authorPosts,
                                savedPostIds = savedPostIds,
                                likedPostIds = likedPostIds,
                                repostedPostIds = repostedPostIds,
                                engagementCounters = engagementCounters,
                                referencedMediaPosts = referencedMediaPosts,
                                previewRepliesByPostId = previewReplies,
                                coachOnlyMode = coachOnlyMode,
                                liveAssignment = liveAssignment,
                                liveRunningStatus = liveRunningStatus,
                                stationBoard = stationBoard,
                                scheduledArrivalAdvisory = scheduledArrivalAdvisory,
                                playbackState = playbackState,
                                translationStates = translationStates,
                                activePostTranslationKey = activePostTranslationKey,
                                isRefreshing = isRefreshingHome,
                                onRefreshHome = { mainViewModel.refreshHomeFeed() },
                                onToggleCoachOnly = { mainViewModel.setCoachOnlyMode(it) },
                                onRefreshLiveStatus = { mainViewModel.refreshLiveRailData() },
                                onOpenOnboarding = { showOnboarding = true },
                                onOpenComposer = { currentTab = YatriTab.CREATE },
                                onEndTrainJourney = { mainViewModel.endTrainJourney() },
                                onLeavePlatform = { mainViewModel.leavePlatform() },
                                onLeaveStationWide = { mainViewModel.leaveStationWide() },
                                onToggleAudio = { id, b64 -> mainViewModel.toggleAudioPlayback(id, b64) },
                                onLike = { mainViewModel.toggleLike(it) },
                                onOpenLikesList = { mainViewModel.openLikesList(it) },
                                onOpenPublicProfile = navigateToProfile,
                                onOpenThread = { activeThreadPost = it },
                                onRepost = { post, commentary -> mainViewModel.createRepost(post, commentary) },
                                onRemoveRepost = { mainViewModel.removeRepost(it) },
                                onTrackShare = { post, action -> mainViewModel.recordShareAction(post, action) },
                                onToggleSave = { mainViewModel.toggleSave(it) },
                                onTranslate = { post, lang -> mainViewModel.translatePostOnDemand(post, lang) },
                                onPlayTts = { text, lang -> mainViewModel.playTranslatedTts(text, lang) },
                                onDeletePost = { mainViewModel.deletePost(it) },
                                onConfirmStatus = { postId, vote -> mainViewModel.submitConfirmation(postId, vote) },
                                onReport = { postId, reason -> mainViewModel.reportPost(postId, reason) },
                                onBlockAuthor = { mainViewModel.blockAuthor(it) }
                            )
                            YatriTab.SEARCH -> SearchScreen(
                                userAccount = userAccount,
                                isLoading = trainFeedState is FeedUiState.Loading || platformFeedState is FeedUiState.Loading,
                                accessiblePostsSnapshot = allAccessiblePosts,
                                savedPostIds = savedPostIds,
                                likedPostIds = likedPostIds,
                                repostedPostIds = repostedPostIds,
                                engagementCounters = engagementCounters,
                                referencedMediaPosts = referencedMediaPosts,
                                previewRepliesByPostId = previewReplies,
                                playbackState = playbackState,
                                translationStates = translationStates,
                                activePostTranslationKey = activePostTranslationKey,
                                onSearch = { q, cat, past -> mainViewModel.filterAccessibleSearch(q, cat, past) },
                                onSearchAuthors = { q -> mainViewModel.searchAccessibleAuthors(q) },
                                onToggleAudio = { id, b64 -> mainViewModel.toggleAudioPlayback(id, b64) },
                                onLike = { mainViewModel.toggleLike(it) },
                                onOpenLikesList = { mainViewModel.openLikesList(it) },
                                onOpenPublicProfile = navigateToProfile,
                                onOpenThread = { activeThreadPost = it },
                                onRepost = { post, commentary -> mainViewModel.createRepost(post, commentary) },
                                onRemoveRepost = { mainViewModel.removeRepost(it) },
                                onTrackShare = { post, action -> mainViewModel.recordShareAction(post, action) },
                                onToggleSave = { mainViewModel.toggleSave(it) },
                                onTranslate = { post, lang -> mainViewModel.translatePostOnDemand(post, lang) },
                                onPlayTts = { text, lang -> mainViewModel.playTranslatedTts(text, lang) },
                                onDeletePost = { mainViewModel.deletePost(it) },
                                onConfirmStatus = { postId, vote -> mainViewModel.submitConfirmation(postId, vote) },
                                onReport = { postId, reason -> mainViewModel.reportPost(postId, reason) },
                                onBlockAuthor = { mainViewModel.blockAuthor(it) }
                            )
                            YatriTab.CREATE -> CreatePostScreen(
                                userAccount = userAccount,
                                liveAssignment = liveAssignment,
                                composerViewModel = composerViewModel,
                                onPublished = { currentTab = YatriTab.HOME }
                            )
                            YatriTab.NOTIFICATIONS -> NotificationsScreen(
                                notifications = notifications,
                                notificationsOptIn = userAccount?.notificationsOptIn ?: true,
                                isLoading = userAccount == null,
                                onToggleOptIn = { enabled ->
                                    val acct = userAccount ?: return@NotificationsScreen
                                    mainViewModel.updateProfile(
                                        displayName = acct.displayName,
                                        preferredLanguage = acct.preferredLanguage,
                                        notificationsOptIn = enabled,
                                        shareLocation = acct.shareLocationProximity
                                    )
                                },
                                onNotificationClick = { notif ->
                                    mainViewModel.markNotificationRead(notif.id)
                                    if (notif.postId.isNotBlank()) {
                                        activeSharePostId = notif.postId
                                        mainViewModel.loadControlledSharePreview(notif.postId)
                                    }
                                }
                            )
                            YatriTab.PROFILE -> ProfileScreen(
                                userAccount = userAccount,
                                isDarkTheme = isDarkTheme,
                                authorPosts = authorPosts,
                                userReplies = userReplies,
                                likedPosts = likedPosts,
                                savedPostIds = savedPostIds,
                                likedPostIds = likedPostIds,
                                repostedPostIds = repostedPostIds,
                                engagementCounters = engagementCounters,
                                referencedMediaPosts = referencedMediaPosts,
                                previewRepliesByPostId = previewReplies,
                                allAccessiblePosts = allAccessiblePosts,
                                pastJourneys = pastJourneys,
                                playbackState = playbackState,
                                translationStates = translationStates,
                                activePostTranslationKey = activePostTranslationKey,
                                onRefreshActivity = { mainViewModel.refreshProfileActivity() },
                                onToggleTheme = { mainViewModel.toggleTheme(it) },
                                onUploadProfilePhoto = { uri -> mainViewModel.uploadProfilePhoto(appContext, uri) },
                                onUpdateProfile = { name, lang, notif, loc, likedPriv, savedPriv ->
                                    mainViewModel.updateProfile(
                                        displayName = name,
                                        preferredLanguage = lang,
                                        notificationsOptIn = notif,
                                        shareLocation = loc,
                                        likedPostsPrivate = likedPriv,
                                        savedPostsPrivate = savedPriv
                                    )
                                },
                                onPasswordReset = { email, cb ->
                                    scope.launch {
                                        val res = authRepository.sendPasswordReset(email)
                                        cb(
                                            if (res.isSuccess) "Password reset email sent"
                                            else res.exceptionOrNull()?.localizedMessage ?: "Failed to send reset email"
                                        )
                                    }
                                },
                                hasEmailPasswordLinked = authRepository.hasEmailPasswordLinked(),
                                onLinkEmailPassword = { email, password, cb ->
                                    scope.launch {
                                        val res = authRepository.linkEmailPasswordToCurrentUser(email, password)
                                        cb(
                                            res.isSuccess,
                                            if (res.isSuccess) "Email & Password linked to your account without creating duplicates."
                                            else res.exceptionOrNull()?.localizedMessage ?: "Could not link password"
                                        )
                                    }
                                },
                                onSignOut = {
                                    scope.launch {
                                        mainViewModel.clearSessionCachesOnSignOut()
                                        authRepository.signOut(activity)
                                    }
                                },
                                onToggleAudio = { id, b64 -> mainViewModel.toggleAudioPlayback(id, b64) },
                                onLike = { mainViewModel.toggleLike(it) },
                                onOpenLikesList = { mainViewModel.openLikesList(it) },
                                onOpenPublicProfile = navigateToProfile,
                                onOpenThread = { activeThreadPost = it },
                                onRepost = { post, commentary -> mainViewModel.createRepost(post, commentary) },
                                onRemoveRepost = { mainViewModel.removeRepost(it) },
                                onTrackShare = { post, action -> mainViewModel.recordShareAction(post, action) },
                                onToggleSave = { mainViewModel.toggleSave(it) },
                                onTranslate = { post, lang -> mainViewModel.translatePostOnDemand(post, lang) },
                                onPlayTts = { text, lang -> mainViewModel.playTranslatedTts(text, lang) },
                                onDeletePost = { mainViewModel.deletePost(it) },
                                onConfirmStatus = { postId, vote -> mainViewModel.submitConfirmation(postId, vote) },
                                onReport = { postId, reason -> mainViewModel.reportPost(postId, reason) },
                                onBlockAuthor = { mainViewModel.blockAuthor(it) },
                                onChangeLocation = { showOnboarding = true },
                                isLoadingProfile = userAccount == null
                            )
                        }
                    }
                }
            }
        }
    }

    val threadPost = activeThreadPost
    val acct = userAccount
    if (threadPost != null && acct != null) {
        val threadViewModel: ThreadViewModel = viewModel(
            key = "thread_${firebaseUser.uid}_${threadPost.id}",
            factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ThreadViewModel(
                        postId = threadPost.id,
                        repository = communityRepository,
                        aiRepository = aiRepository,
                        recorderManager = audioRecorder,
                        playerManager = audioPlayer
                    ) as T
                }
            }
        )
        ThreadSheet(
            post = threadPost,
            userAccount = acct,
            threadViewModel = threadViewModel,
            playbackState = playbackState,
            onToggleAudio = { id, b64 -> mainViewModel.toggleAudioPlayback(id, b64) },
            onOpenPublicProfile = navigateToProfile,
            onDeletePost = { mainViewModel.deletePost(it) },
            onDismiss = {
                val closedPostId = threadPost.id
                activeThreadPost = null
                mainViewModel.refreshPostRepliesPreview(closedPostId)
            }
        )
    }

    val likesSheet = likesSheetState
    if (likesSheet != null) {
        LikesBottomSheet(
            state = likesSheet,
            onLoadMore = { mainViewModel.loadMoreLikes() },
            onUserClick = navigateToProfile,
            onDismiss = { mainViewModel.closeLikesList() }
        )
    }

    val pubProfile = publicProfileState
    if (pubProfile != null) {
        PublicProfileDialog(
            state = pubProfile,
            playbackState = playbackState,
            onToggleAudio = { id, b64 -> mainViewModel.toggleAudioPlayback(id, b64) },
            onOpenThread = { activeThreadPost = it },
            onDismiss = { mainViewModel.closePublicProfile() }
        )
    }

    val shareId = activeSharePostId
    if (shareId != null) {
        SharePreviewDialog(
            postId = shareId,
            result = sharedPreviewResult,
            onOpenThread = { post -> activeThreadPost = post },
            onDismiss = {
                activeSharePostId = null
                mainViewModel.clearSharePreview()
            }
        )
    }
}
