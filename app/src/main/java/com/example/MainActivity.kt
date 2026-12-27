package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.signOutVyro
import com.example.data.UiState
import com.example.data.UserPreferencesStore
import com.example.data.VyroPrefs
import com.example.data.VyroB2Uploader
import com.example.data.VyroMediaUploader
import com.example.data.VyroR2Uploader
import com.example.data.VyroRepository
import com.example.data.VyroStorageUploader
import com.example.ui.VyroViewModel
import com.example.ui.components.EmptyArtworkState
import com.example.ui.components.VyroWordmark
import com.example.ui.screens.AdminModerationScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChannelPageScreen
import com.example.ui.screens.CreatorStudioScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.InfrastructureAndAdsScreen
import com.example.ui.screens.LanguagePickerDialog
import com.example.ui.screens.LegalAndSafetyScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MonetizationScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.SavedVideosScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.ShortsScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.screens.VyroSplashScreen
import com.example.ui.theme.VyroTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private object VyroRoutes {
    const val HOME = "home"
    const val SHORTS = "shorts"
    const val UPLOAD = "upload"
    const val UPLOAD_SHORT = "upload_short"
    const val SUBS = "subscriptions"
    const val YOU = "you"
    const val SEARCH = "search"
    const val PLAYER = "player/{videoId}"
    const val CHANNEL = "channel/{channelId}"
    const val STUDIO = "studio"
    const val MONETIZATION = "monetization"
    const val PREMIUM = "premium"
    const val HISTORY = "history"
    const val WATCH_LATER = "watch_later"
    const val PLAYLISTS = "playlists"
    const val NOTIFICATIONS = "notifications"
    const val INFRASTRUCTURE = "infrastructure"
    const val LEGAL = "legal"
    const val ADMIN = "admin"

    fun player(videoId: String) = "player/$videoId"
    fun channel(channelId: String) = "channel/$channelId"
}

private data class NavDest(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val prefsStore = remember(context) { UserPreferencesStore(context) }
            val prefs by prefsStore.prefsFlow.collectAsStateWithLifecycle(initialValue = VyroPrefs())
            VyroTheme(darkTheme = prefs.darkTheme) {
                VyroRootApp(prefsStore = prefsStore, prefs = prefs)
            }
        }
    }
}

@Composable
private fun VyroRootApp(prefsStore: UserPreferencesStore, prefs: VyroPrefs) {
    val scope = rememberCoroutineScope()
    var splashDone by remember { mutableStateOf(false) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    when {
        !splashDone -> VyroSplashScreen(onFinished = { splashDone = true })
        !prefs.onboardingDone -> OnboardingScreen(
            onComplete = { scope.launch { prefsStore.setOnboardingDone(true) } }
        )
        currentUser == null -> AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        else -> {
            val user = currentUser!!
            key(user.uid) {
                val vm: VyroViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val dbId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(dbId)
                            val uploader: VyroMediaUploader = when {
                                VyroB2Uploader.isValidWorkerBaseUrl(BuildConfig.B2_API_BASE_URL) ->
                                    VyroB2Uploader(app, BuildConfig.B2_API_BASE_URL)
                                VyroR2Uploader.isValidWorkerBaseUrl(BuildConfig.R2_API_BASE_URL) ->
                                    VyroR2Uploader(app, BuildConfig.R2_API_BASE_URL)
                                else -> VyroStorageUploader(app)
                            }
                            VyroViewModel(
                                repository = VyroRepository(db),
                                storageUploader = uploader,
                                currentUserId = user.uid,
                                currentUserEmail = user.email,
                                currentUserDisplayName = user.displayName,
                                currentUserPhotoUrl = user.photoUrl?.toString(),
                            )
                        }
                    },
                )
                VyroAuthenticatedShell(
                    vm = vm,
                    prefsStore = prefsStore,
                    prefs = prefs,
                )
            }
        }
    }
}

@Composable
private fun VyroAuthenticatedShell(
    vm: VyroViewModel,
    prefsStore: UserPreferencesStore,
    prefs: VyroPrefs,
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showLanguageDialog by remember { mutableStateOf(false) }

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val publicVideosState by vm.publicVideos.collectAsStateWithLifecycle()
    val myVideosState by vm.myVideos.collectAsStateWithLifecycle()
    val publicChannelsState by vm.publicChannels.collectAsStateWithLifecycle()
    val myChannelState by vm.myChannel.collectAsStateWithLifecycle()
    val reactions by vm.reactions.collectAsStateWithLifecycle()
    val subscriptions by vm.subscriptions.collectAsStateWithLifecycle()
    val watchHistory by vm.watchHistory.collectAsStateWithLifecycle()
    val watchLater by vm.watchLater.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val searchHistory by vm.searchHistory.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val blockedUsers by vm.blockedUsers.collectAsStateWithLifecycle()
    val myReports by vm.myReports.collectAsStateWithLifecycle()
    val monetizationApp by vm.monetizationApp.collectAsStateWithLifecycle()
    val payoutProfile by vm.payoutProfile.collectAsStateWithLifecycle()
    val isAdmin by vm.isAdmin.collectAsStateWithLifecycle()
    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()
    val uploadState by vm.uploadState.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeBanner()
        }
    }

    val allPublicVideos = (publicVideosState as? UiState.Success)?.data ?: emptyList()
    val myVideos = (myVideosState as? UiState.Success)?.data ?: emptyList()
    val blockedIds = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }
    val combinedVideos = remember(allPublicVideos, myVideos) {
        (allPublicVideos + myVideos).distinctBy { it.id }
    }

    val bottomItems = remember {
        listOf(
            NavDest(VyroRoutes.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
            NavDest(VyroRoutes.SHORTS, R.string.nav_shorts, Icons.Rounded.Bolt, Icons.Outlined.Bolt, "nav_shorts"),
            NavDest(VyroRoutes.UPLOAD, R.string.nav_upload, Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline, "nav_upload"),
            NavDest(VyroRoutes.SUBS, R.string.nav_subscriptions, Icons.Rounded.Subscriptions, Icons.Outlined.Subscriptions, "nav_subs"),
            NavDest(VyroRoutes.YOU, R.string.nav_you, Icons.Rounded.Person, Icons.Outlined.PersonOutline, "nav_you"),
        )
    }

    val showChrome = currentRoute in bottomItems.map { it.route }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = showChrome,
        drawerContent = {
            ModalDrawerSheet {
                Box(modifier = Modifier.padding(20.dp)) {
                    VyroWordmark(iconSize = 36.dp, showSubtitle = true)
                }
                HorizontalDivider()
                val navigateFromDrawer: (String) -> Unit = { route ->
                    scope.launch { drawerState.close() }
                    navController.navigate(route) { launchSingleTop = true }
                }
                NavigationDrawerItem(label = { Text("Creator Studio") }, selected = currentRoute == VyroRoutes.STUDIO, onClick = { navigateFromDrawer(VyroRoutes.STUDIO) }, icon = { Icon(Icons.Rounded.Dashboard, null) })
                NavigationDrawerItem(label = { Text("Monetization (70/30)") }, selected = currentRoute == VyroRoutes.MONETIZATION, onClick = { navigateFromDrawer(VyroRoutes.MONETIZATION) }, icon = { Icon(Icons.Rounded.MonetizationOn, null) })
                NavigationDrawerItem(label = { Text("VYRO Premium") }, selected = currentRoute == VyroRoutes.PREMIUM, onClick = { navigateFromDrawer(VyroRoutes.PREMIUM) }, icon = { Icon(Icons.Rounded.WorkspacePremium, null) })
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                NavigationDrawerItem(label = { Text("Watch History") }, selected = currentRoute == VyroRoutes.HISTORY, onClick = { navigateFromDrawer(VyroRoutes.HISTORY) }, icon = { Icon(Icons.Rounded.History, null) })
                NavigationDrawerItem(label = { Text("Watch Later") }, selected = currentRoute == VyroRoutes.WATCH_LATER, onClick = { navigateFromDrawer(VyroRoutes.WATCH_LATER) }, icon = { Icon(Icons.Rounded.WatchLater, null) })
                NavigationDrawerItem(label = { Text("Playlists") }, selected = currentRoute == VyroRoutes.PLAYLISTS, onClick = { navigateFromDrawer(VyroRoutes.PLAYLISTS) }, icon = { Icon(Icons.Rounded.PlaylistPlay, null) })
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                NavigationDrawerItem(label = { Text("Streaming & Ads Setup") }, selected = currentRoute == VyroRoutes.INFRASTRUCTURE, onClick = { navigateFromDrawer(VyroRoutes.INFRASTRUCTURE) }, icon = { Icon(Icons.Rounded.Architecture, null) })
                NavigationDrawerItem(label = { Text("Legal & Safety") }, selected = currentRoute == VyroRoutes.LEGAL, onClick = { navigateFromDrawer(VyroRoutes.LEGAL) }, icon = { Icon(Icons.Rounded.Gavel, null) })
                NavigationDrawerItem(label = { Text("Admin & Moderation") }, selected = currentRoute == VyroRoutes.ADMIN, onClick = { navigateFromDrawer(VyroRoutes.ADMIN) }, icon = { Icon(Icons.Rounded.AdminPanelSettings, null) })
            }
        },
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showChrome && !isExpanded) {
                        NavigationBar {
                            bottomItems.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(VyroRoutes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(if (selected) dest.selectedIcon else dest.unselectedIcon, contentDescription = stringResource(dest.labelRes)) },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (showChrome && isExpanded) {
                        NavigationRail(modifier = Modifier.width(84.dp)) {
                            Spacer(modifier = Modifier.weight(0.2f))
                            bottomItems.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(VyroRoutes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(if (selected) dest.selectedIcon else dest.unselectedIcon, contentDescription = stringResource(dest.labelRes)) },
                                    label = { Text(stringResource(dest.labelRes)) },
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = VyroRoutes.HOME,
                        modifier = Modifier.weight(1f),
                    ) {
                        composable(VyroRoutes.HOME) {
                            HomeFeedScreen(
                                videosState = publicVideosState,
                                blockedUserIds = blockedIds,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onSearchClick = { navController.navigate(VyroRoutes.SEARCH) },
                                onNotificationsClick = { navController.navigate(VyroRoutes.NOTIFICATIONS) },
                                onVideoClick = { v -> navController.navigate(VyroRoutes.player(v.id)) },
                                onShortClick = { navController.navigate(VyroRoutes.SHORTS) },
                                onChannelClick = { chId -> navController.navigate(VyroRoutes.channel(chId)) },
                                onUploadClick = { navController.navigate(VyroRoutes.UPLOAD) },
                            )
                        }
                        composable(VyroRoutes.SHORTS) {
                            val shorts = remember(allPublicVideos, blockedIds) {
                                allPublicVideos.filter { it.videoFormat == "SHORT" && it.ownerId !in blockedIds }
                                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                            }
                            ShortsScreen(
                                shorts = shorts,
                                reactions = reactions,
                                onWatchRecorded = { vm.onVideoWatched(it) },
                                onLikeShort = { vm.toggleReaction(it, "LIKE") },
                                onOpenComments = { navController.navigate(VyroRoutes.player(it.id)) },
                                onChannelClick = { navController.navigate(VyroRoutes.channel(it)) },
                                onReportShort = { v, reason, details -> vm.submitReport("VIDEO", v.id, reason, details) },
                                onUploadShortClick = { navController.navigate(VyroRoutes.UPLOAD_SHORT) },
                                resolvePlaybackMedia = { vm.resolvePlaybackMedia(it) },
                            )
                        }
                        composable(VyroRoutes.UPLOAD) {
                            UploadScreen(
                                initialFormat = "LONG",
                                uploadState = uploadState,
                                onStartUpload = { req, onPub -> vm.startUploadAndPublish(req, onPub) },
                                onCancelUpload = { vm.cancelUpload() },
                                onResetUploadState = { vm.resetUploadState() },
                                onSaveDraft = { req, cb -> vm.saveAsLocalDraft(req, cb) },
                                onUploadSuccess = { newId -> navController.navigate(VyroRoutes.player(newId)) },
                            )
                        }
                        composable(VyroRoutes.UPLOAD_SHORT) {
                            UploadScreen(
                                initialFormat = "SHORT",
                                uploadState = uploadState,
                                onStartUpload = { req, onPub -> vm.startUploadAndPublish(req, onPub) },
                                onCancelUpload = { vm.cancelUpload() },
                                onResetUploadState = { vm.resetUploadState() },
                                onSaveDraft = { req, cb -> vm.saveAsLocalDraft(req, cb) },
                                onUploadSuccess = { newId -> navController.navigate(VyroRoutes.player(newId)) },
                            )
                        }
                        composable(VyroRoutes.SUBS) {
                            SubscriptionsScreen(
                                subscriptions = subscriptions,
                                publicVideos = allPublicVideos,
                                onChannelClick = { navController.navigate(VyroRoutes.channel(it)) },
                                onVideoClick = { navController.navigate(VyroRoutes.player(it.id)) },
                                onExploreClick = { navController.navigate(VyroRoutes.HOME) },
                            )
                        }
                        composable(VyroRoutes.YOU) {
                            LibraryScreen(
                                displayName = vm.currentUserDisplayName ?: "VYRO Creator",
                                email = vm.currentUserEmail,
                                photoUrl = vm.currentUserPhotoUrl,
                                darkTheme = prefs.darkTheme,
                                languageCode = prefs.languageCode,
                                onToggleTheme = { enabled ->
                                    scope.launch { prefsStore.setDarkTheme(enabled) }
                                    vm.syncPreferences(enabled, prefs.languageCode, prefs.restrictedMode)
                                },
                                onOpenLanguage = { showLanguageDialog = true },
                                onOpenMyChannel = { navController.navigate(VyroRoutes.channel(vm.currentUserId)) },
                                onOpenStudio = { navController.navigate(VyroRoutes.STUDIO) },
                                onOpenMonetization = { navController.navigate(VyroRoutes.MONETIZATION) },
                                onOpenPremium = { navController.navigate(VyroRoutes.PREMIUM) },
                                onOpenHistory = { navController.navigate(VyroRoutes.HISTORY) },
                                onOpenWatchLater = { navController.navigate(VyroRoutes.WATCH_LATER) },
                                onOpenPlaylists = { navController.navigate(VyroRoutes.PLAYLISTS) },
                                onOpenNotifications = { navController.navigate(VyroRoutes.NOTIFICATIONS) },
                                onOpenInfrastructure = { navController.navigate(VyroRoutes.INFRASTRUCTURE) },
                                onOpenLegal = { navController.navigate(VyroRoutes.LEGAL) },
                                onOpenAdmin = { navController.navigate(VyroRoutes.ADMIN) },
                                onSignOut = { signOutVyro(credentialManager, scope) },
                            )
                        }
                        composable(VyroRoutes.SEARCH) {
                            SearchScreen(
                                videosState = publicVideosState,
                                channelsState = publicChannelsState,
                                searchHistory = searchHistory,
                                onBack = { navController.popBackStack() },
                                onSubmitQuery = { vm.saveSearchQuery(it) },
                                onClearHistory = { vm.clearSearchHistory() },
                                onVideoClick = { navController.navigate(VyroRoutes.player(it.id)) },
                                onChannelClick = { navController.navigate(VyroRoutes.channel(it)) },
                            )
                        }
                        composable(
                            route = VyroRoutes.PLAYER,
                            arguments = listOf(navArgument("videoId") { type = NavType.StringType }),
                        ) { entry ->
                            val videoId = entry.arguments?.getString("videoId") ?: ""
                            val video = combinedVideos.firstOrNull { it.id == videoId }
                            if (video == null) {
                                EmptyArtworkState(
                                    title = "Video unavailable",
                                    body = "This video may have been deleted or set to private.",
                                    ctaLabel = "Back to Home",
                                    onCtaClick = { navController.popBackStack() },
                                )
                            } else {
                                val channel by remember(video.ownerId) {
                                    vm.observeChannelById(video.ownerId)
                                }.collectAsStateWithLifecycle(initialValue = null)
                                val comments by remember(video.id, video.visibility) {
                                    vm.observeCommentsFor(video)
                                }.collectAsStateWithLifecycle(initialValue = emptyList())
                                val related = remember(allPublicVideos, video.id, video.category) {
                                    allPublicVideos.filter { it.id != video.id && it.ownerId !in blockedIds }
                                        .sortedByDescending { if (it.category == video.category) 1 else 0 }
                                        .take(10)
                                }
                                VideoPlayerScreen(
                                    video = video,
                                    channel = channel,
                                    relatedVideos = related,
                                    comments = comments,
                                    currentUserId = vm.currentUserId,
                                    currentReaction = reactions[video.id],
                                    subscribed = subscriptions.any { it.channelId == video.ownerId },
                                    savedWatchLater = watchLater.any { it.videoId == video.id || it.id == video.id },
                                    playlists = playlists,
                                    onBack = { navController.popBackStack() },
                                    onWatchRecorded = { vm.onVideoWatched(video) },
                                    onToggleReaction = { vm.toggleReaction(video, it) },
                                    onToggleSubscribe = { vm.toggleSubscribe(it) },
                                    onToggleWatchLater = { vm.toggleWatchLater(video) },
                                    onCreatePlaylist = { t, d -> vm.createPlaylist(t, d) },
                                    onAddToPlaylist = { plId -> vm.addVideoToPlaylist(plId, video) },
                                    onAddComment = { text, parentId -> vm.addComment(video, text, parentId) },
                                    onDeleteComment = { cId -> vm.deleteComment(video, cId) },
                                    onReport = { reason, details -> vm.submitReport("VIDEO", video.id, reason, details) },
                                    onBlockCreator = { uid, name -> vm.blockUser(uid, name) },
                                    onChannelClick = { navController.navigate(VyroRoutes.channel(it)) },
                                    onRelatedVideoClick = { navController.navigate(VyroRoutes.player(it.id)) },
                                    resolvePlaybackMedia = { vm.resolvePlaybackMedia(it) },
                                )
                            }
                        }
                        composable(
                            route = VyroRoutes.CHANNEL,
                            arguments = listOf(navArgument("channelId") { type = NavType.StringType }),
                        ) { entry ->
                            val channelId = entry.arguments?.getString("channelId") ?: vm.currentUserId
                            val isOwn = channelId == vm.currentUserId
                            val ch by remember(channelId) {
                                vm.observeChannelById(channelId)
                            }.collectAsStateWithLifecycle(initialValue = (myChannelState as? UiState.Success)?.data?.takeIf { isOwn })
                            val videos = remember(combinedVideos, channelId, isOwn) {
                                combinedVideos.filter { it.ownerId == channelId && (isOwn || it.visibility == "PUBLIC") }
                            }
                            ChannelPageScreen(
                                channel = ch,
                                isOwnChannel = isOwn,
                                defaultDisplayName = vm.currentUserDisplayName ?: "VYRO Creator",
                                channelVideos = videos,
                                subscribed = subscriptions.any { it.channelId == channelId },
                                onBack = { navController.popBackStack() },
                                onToggleSubscribe = { vm.toggleSubscribe(it) },
                                onSaveChannel = { n, h, d, a, b, l, p -> vm.saveChannel(n, h, d, a, b, l, p) },
                                onVideoClick = { navController.navigate(VyroRoutes.player(it.id)) },
                                onUploadClick = { navController.navigate(VyroRoutes.UPLOAD) },
                            )
                        }
                        composable(VyroRoutes.STUDIO) {
                            CreatorStudioScreen(
                                channel = (myChannelState as? UiState.Success)?.data,
                                myVideos = myVideos,
                                onBack = { navController.popBackStack() },
                                onUploadClick = { navController.navigate(VyroRoutes.UPLOAD) },
                                onMonetizationClick = { navController.navigate(VyroRoutes.MONETIZATION) },
                                onVideoClick = { navController.navigate(VyroRoutes.player(it.id)) },
                                onDeleteVideo = { vm.deleteVideo(it) },
                            )
                        }
                        composable(VyroRoutes.MONETIZATION) {
                            MonetizationScreen(
                                channel = (myChannelState as? UiState.Success)?.data,
                                application = monetizationApp,
                                payoutProfile = payoutProfile,
                                onBack = { navController.popBackStack() },
                                onSubmitApplication = { pt, h, upi, bank, last4, ifsc, country ->
                                    vm.submitMonetizationApplication(pt, h, upi, bank, last4, ifsc, country)
                                },
                            )
                        }
                        composable(VyroRoutes.PREMIUM) {
                            PremiumScreen(onBack = { navController.popBackStack() })
                        }
                        composable(VyroRoutes.HISTORY) {
                            SavedVideosScreen(
                                title = "Watch History",
                                items = watchHistory,
                                showClear = true,
                                onBack = { navController.popBackStack() },
                                onClearAll = { vm.clearWatchHistory() },
                                onVideoIdClick = { navController.navigate(VyroRoutes.player(it)) },
                            )
                        }
                        composable(VyroRoutes.WATCH_LATER) {
                            SavedVideosScreen(
                                title = "Watch Later",
                                items = watchLater,
                                onBack = { navController.popBackStack() },
                                onVideoIdClick = { navController.navigate(VyroRoutes.player(it)) },
                            )
                        }
                        composable(VyroRoutes.PLAYLISTS) {
                            PlaylistsScreen(
                                playlists = playlists,
                                onBack = { navController.popBackStack() },
                                onCreatePlaylist = { t, d -> vm.createPlaylist(t, d) },
                            )
                        }
                        composable(VyroRoutes.NOTIFICATIONS) {
                            NotificationsScreen(notifications = notifications, onBack = { navController.popBackStack() })
                        }
                        composable(VyroRoutes.INFRASTRUCTURE) {
                            InfrastructureAndAdsScreen(onBack = { navController.popBackStack() })
                        }
                        composable(VyroRoutes.LEGAL) {
                            LegalAndSafetyScreen(
                                restrictedMode = prefs.restrictedMode,
                                blockedUsers = blockedUsers,
                                onBack = { navController.popBackStack() },
                                onToggleRestricted = { enabled ->
                                    scope.launch { prefsStore.setRestrictedMode(enabled) }
                                    vm.syncPreferences(prefs.darkTheme, prefs.languageCode, enabled)
                                },
                                onUnblockUser = { vm.unblockUser(it) },
                                onSubmitCopyright = { target, reason, details ->
                                    vm.submitReport("COPYRIGHT", target, reason, details)
                                },
                                onDeleteAccount = {
                                    vm.deleteAccountData { res ->
                                        if (res.isSuccess) signOutVyro(credentialManager, scope)
                                    }
                                },
                            )
                        }
                        composable(VyroRoutes.ADMIN) {
                            AdminModerationScreen(
                                isAdmin = isAdmin,
                                reports = myReports,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            selectedCode = prefs.languageCode,
            onDismiss = { showLanguageDialog = false },
            onSelect = { code ->
                scope.launch { prefsStore.setLanguageCode(code) }
                vm.syncPreferences(prefs.darkTheme, code, prefs.restrictedMode)
                showLanguageDialog = false
            },
        )
    }
}
