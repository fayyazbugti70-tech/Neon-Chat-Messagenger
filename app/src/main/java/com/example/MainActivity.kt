package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.auth.signOut
import com.example.data.ChatRepository
import com.example.data.NeonNotifications
import com.example.data.NetworkMonitor
import com.example.data.UiState
import com.example.data.UserProfileCache
import com.example.data.configureAppCheck
import com.example.data.isSoleAdmin
import com.example.ui.NeonChatViewModel
import com.example.ui.components.NeonIcons
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AnnouncementsScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.ProfileOnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SignInScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StoriesScreen
import com.example.ui.theme.DangerRed
import com.example.ui.theme.NeonChatTheme
import com.example.ui.theme.NeonCyan
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private object Routes {
    const val CHATS = "chats"
    const val STORIES = "stories"
    const val UPDATES = "updates"
    const val SETTINGS = "settings"
    const val PRIVACY_SETTINGS = "privacy_settings"
    const val ADMIN = "admin"
    const val CHAT_ROOM = "chat/{chatId}"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

class MainActivity : ComponentActivity() {
    private val pendingDeepLink = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        window.setBackgroundDrawableResource(R.color.splash_brand_blue)
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        pendingDeepLink.value = intent?.getStringExtra("deep_link_route")

        val dbId = getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(dbId)
        try {
            firestore.firestoreSettings = firestoreSettings {
                setLocalCacheSettings(persistentCacheSettings {})
            }
        } catch (_: Exception) {
            // Settings already applied for this process instance
        }
        val projectId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
        val credentialManager = CredentialManager.create(this)
        val repository = ChatRepository(firestore)

        setContent {
            val deepLink by pendingDeepLink
            NeonChatRoot(
                repository = repository,
                credentialManager = credentialManager,
                databaseId = dbId,
                projectId = projectId,
                deepLinkRoute = deepLink,
                onDeepLinkConsumed = { pendingDeepLink.value = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingDeepLink.value = intent.getStringExtra("deep_link_route")
    }
}

@Composable
private fun NeonChatRoot(
    repository: ChatRepository,
    credentialManager: CredentialManager,
    databaseId: String,
    projectId: String,
    deepLinkRoute: String?,
    onDeepLinkConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { Firebase.auth }

    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }
    var showSplash by remember { mutableStateOf(true) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        // Hard 1s cap on splash overlay so launch never stalls 3-4s on network/sync
        val fallbackTimer = launch {
            delay(1_000L)
            showSplash = false
        }
        val existing = auth.currentUser
        if (existing != null) {
            currentUser = existing
            delay(400L)
            fallbackTimer.cancel()
            showSplash = false
            return@LaunchedEffect
        }
        val startMs = SystemClock.elapsedRealtime()
        val signedIn = withTimeoutOrNull(900L) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
            )
        } ?: false
        if (signedIn || auth.currentUser != null) {
            currentUser = auth.currentUser
        }
        val elapsedMs = SystemClock.elapsedRealtime() - startMs
        val minDisplayRemaining = (400L - elapsedMs).coerceAtLeast(0L)
        if (minDisplayRemaining > 0L) delay(minDisplayRemaining)
        fallbackTimer.cancel()
        showSplash = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val user = currentUser
        if (user == null) {
            NeonChatTheme(darkTheme = false) {
                SignInScreen(
                    isSigningIn = isSigningIn,
                    errorMessage = authError,
                    onGoogleSignIn = {
                        if (isSigningIn) return@SignInScreen
                        authError = null
                        isSigningIn = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                val signedUser = auth.currentUser
                                if (signedUser == null) {
                                    isSigningIn = false
                                    currentUser = null
                                    return@onGoogleSignInClicked
                                }
                                scope.launch {
                                    val serverCheck = repository.fetchMyProfileFromServer(signedUser.uid)
                                    val serverProf = serverCheck.getOrNull()
                                    val adminUser = isSoleAdmin(signedUser.email, signedUser.isEmailVerified)
                                    if (serverProf?.isBanned == true && !adminUser) {
                                        val reason = serverProf.banReason.trim()
                                            .ifBlank { "Account is banned until unbanned by admin." }
                                        signOut(credentialManager = credentialManager, scope = scope) {
                                            currentUser = null
                                            isSigningIn = false
                                            authError = "Account banned: $reason"
                                        }
                                    } else {
                                        isSigningIn = false
                                        authError = null
                                        currentUser = signedUser
                                    }
                                }
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                authError = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isSigningIn = false
                                authError = null
                            },
                        )
                    },
                    onDismissError = { authError = null },
                )
            }
        } else {
        // Authenticated session keyed strictly by UID so switching accounts resets all streams/caches cleanly
        key(user.uid) {
        val appContext = context.applicationContext
        val vm: NeonChatViewModel = viewModel(
            key = user.uid,
            factory = viewModelFactory {
                initializer {
                    val networkMonitor = NetworkMonitor(appContext)
                    val profileCache = UserProfileCache(repository.db)
                    NeonChatViewModel(
                        repository = repository,
                        profileCache = profileCache,
                        networkMonitor = networkMonitor,
                        currentUserId = user.uid,
                        currentUserEmail = user.email.orEmpty(),
                        currentEmailVerified = user.isEmailVerified,
                        initialDisplayName = user.displayName.orEmpty(),
                        appContext = appContext,
                        databaseId = databaseId,
                        projectId = projectId,
                    )
                }
            },
        )

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, vm) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> vm.onLifecycleResume()
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> vm.onLifecyclePause()
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        // Request POST_NOTIFICATIONS cleanly on Android 13+ after sign-in
        val notifLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) {}
        LaunchedEffect(user.uid, showSplash) {
            if (!showSplash &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !NeonNotifications.hasNotificationPermission(context)
            ) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val myProfileState by vm.myProfileState.collectAsStateWithLifecycle()
        val bannedReason by vm.bannedState.collectAsStateWithLifecycle()
        val uploadProgress by vm.uploadProgress.collectAsStateWithLifecycle()
        val chatPrefsState by vm.chatPrefsState.collectAsStateWithLifecycle()
        val myProfile = (myProfileState as? UiState.Success)?.data
        val darkTheme = myProfile?.darkModeEnabled ?: false

        LaunchedEffect(user.uid) {
            vm.verifyServerBanAndSetupStatus(silent = true)
        }

        val hasCompletedProfileOnServer = myProfile != null && (
            myProfile.profileCompleted ||
                myProfile.displayName.trim().length >= 2 ||
                myProfile.username.isNotBlank()
        )
        LaunchedEffect(myProfile?.id, myProfile?.username, myProfile?.displayName, myProfile?.profileCompleted) {
            if (hasCompletedProfileOnServer) {
                vm.chatPrefs.markProfileCompleted(true)
            }
        }

        val handleSignOut: () -> Unit = {
            repository.setPresenceFireAndForget(false)
            signOut(credentialManager = credentialManager, scope = scope) {
                currentUser = null
                authError = null
            }
        }

        NeonChatTheme(darkTheme = darkTheme) {
            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(vm) {
                vm.toastEvents.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            val activeBanMessage = bannedReason ?: myProfile?.takeIf { it.isBanned && !vm.isAdmin }?.let {
                it.banReason.trim().ifBlank { "Account is banned until unbanned by admin." }
            }
            if (activeBanMessage != null && !vm.isAdmin) {
                LaunchedEffect(activeBanMessage) {
                    repository.setPresenceFireAndForget(false)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .systemBarsPadding()
                        .padding(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Filled.Block,
                            contentDescription = "Account suspended",
                            tint = DangerRed,
                            modifier = Modifier.size(56.dp),
                        )
                        Text("Your ID is banned", style = MaterialTheme.typography.headlineMedium, color = DangerRed)
                        Text(
                            com.example.data.stripModeratorEmail(activeBanMessage),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { vm.verifyServerBanAndSetupStatus(silent = false) },
                            modifier = Modifier.testTag("ban_check_status_button"),
                        ) { Text("Check Status") }
                        Button(
                            onClick = handleSignOut,
                            modifier = Modifier.testTag("ban_sign_out_button"),
                        ) { Text("Sign Out") }
                    }
                }
            } else {
                when (val pState = myProfileState) {
                    is UiState.Loading -> {
                        if (chatPrefsState.hasCompletedProfile) {
                            NeonChatMainShell(
                                viewModel = vm,
                                darkThemeEnabled = darkTheme,
                                snackbarHostState = snackbarHostState,
                                deepLinkRoute = deepLinkRoute,
                                onDeepLinkConsumed = onDeepLinkConsumed,
                                onSignOut = handleSignOut,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = NeonCyan)
                            }
                        }
                    }
                    is UiState.Error -> {
                        if (chatPrefsState.hasCompletedProfile) {
                            NeonChatMainShell(
                                viewModel = vm,
                                darkThemeEnabled = darkTheme,
                                snackbarHostState = snackbarHostState,
                                deepLinkRoute = deepLinkRoute,
                                onDeepLinkConsumed = onDeepLinkConsumed,
                                onSignOut = handleSignOut,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background)
                                    .systemBarsPadding()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(pState.message, color = DangerRed, textAlign = TextAlign.Center)
                                    Button(onClick = { vm.verifyServerBanAndSetupStatus(silent = false) }) { Text("Retry") }
                                    Button(onClick = handleSignOut) { Text("Sign Out") }
                                }
                            }
                        }
                    }
                    is UiState.Success -> {
                        val profile = pState.data
                        val needsSetup = !chatPrefsState.hasCompletedProfile &&
                            (profile == null || (!profile.profileCompleted && profile.displayName.trim().length < 2 && profile.username.isBlank()))
                        if (needsSetup) {
                            Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { _ ->
                                ProfileOnboardingScreen(
                                    viewModel = vm,
                                    uploadProgress = uploadProgress,
                                    onSignOut = handleSignOut,
                                )
                            }
                        } else {
                            NeonChatMainShell(
                                viewModel = vm,
                                darkThemeEnabled = darkTheme,
                                snackbarHostState = snackbarHostState,
                                deepLinkRoute = deepLinkRoute,
                                onDeepLinkConsumed = onDeepLinkConsumed,
                                onSignOut = handleSignOut,
                            )
                        }
                    }
                }
            }
        }
        }
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = EnterTransition.None,
            exit = fadeOut(animationSpec = tween(durationMillis = 180)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(100f),
        ) {
            NeonChatTheme(darkTheme = false) {
                SplashScreen()
            }
        }
    }
}

@Composable
private fun NeonChatMainShell(
    viewModel: NeonChatViewModel,
    darkThemeEnabled: Boolean,
    snackbarHostState: SnackbarHostState,
    deepLinkRoute: String?,
    onDeepLinkConsumed: () -> Unit,
    onSignOut: () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val adminInboxState by viewModel.adminInboxState.collectAsStateWithLifecycle()
    val unresolvedAdminCount = if (viewModel.isAdmin) {
        (adminInboxState as? UiState.Success)?.data?.count { !it.resolved } ?: 0
    } else 0

    val tabs = remember(viewModel.isAdmin) {
        buildList {
            add(BottomTab(Routes.CHATS, "Chats", Icons.Filled.ChatBubble))
            add(BottomTab(Routes.STORIES, "Story", NeonIcons.StoryFilled))
            if (viewModel.isAdmin) {
                add(BottomTab(Routes.ADMIN, "Admin", NeonIcons.AdminShieldFilled))
                add(BottomTab(Routes.UPDATES, "Notices", Icons.Filled.Campaign))
            } else {
                add(BottomTab(Routes.UPDATES, "Notices", Icons.Filled.Campaign))
            }
            add(BottomTab(Routes.SETTINGS, "Settings", Icons.Filled.Settings))
        }
    }

    var triggerNewChat by remember { mutableStateOf(false) }
    val showBottomBar = currentRoute in tabs.map { it.route }

    val openChatGuarded: (String) -> Unit = { chatId ->
        val access = viewModel.canOpenChatById(chatId)
        if (!access.allowed) {
            viewModel.showToast(access.message)
        } else {
            navController.navigate("chat/$chatId") { launchSingleTop = true }
        }
    }

    LaunchedEffect(deepLinkRoute) {
        val route = deepLinkRoute ?: return@LaunchedEffect
        if (route.startsWith("chat/")) {
            val targetChatId = route.removePrefix("chat/").trim()
            if (targetChatId.isNotBlank()) openChatGuarded(targetChatId)
        } else if (route in tabs.map { it.route }) {
            navController.navigate(route) { launchSingleTop = true }
        }
        onDeepLinkConsumed()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && showBottomBar
        val navigateToTab: (String) -> Unit = { route ->
            if (currentRoute != route) {
                navController.navigate(route) {
                    popUpTo(Routes.CHATS) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }

        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f

        Box(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${tab.route}"),
                            )
                        }
                    }
                }
                NavHost(
                    navController = navController,
                    startDestination = Routes.CHATS,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(Routes.CHATS) {
                        ChatsScreen(
                            viewModel = viewModel,
                            onOpenChat = openChatGuarded,
                            onOpenStories = { navigateToTab(Routes.STORIES) },
                            onOpenUpdates = { navigateToTab(Routes.UPDATES) },
                            onOpenSettings = { navigateToTab(Routes.SETTINGS) },
                            onOpenAdmin = { navigateToTab(Routes.ADMIN) },
                            showNewChatTrigger = triggerNewChat,
                            onNewChatTriggerHandled = { triggerNewChat = false },
                        )
                    }
                    composable(Routes.STORIES) {
                        StoriesScreen(
                            viewModel = viewModel,
                            onOpenAnnouncements = { navigateToTab(Routes.UPDATES) },
                        )
                    }
                    composable(Routes.UPDATES) {
                        AnnouncementsScreen(viewModel = viewModel)
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            darkThemeEnabled = darkThemeEnabled,
                            onSignOut = onSignOut,
                            onBack = { navigateToTab(Routes.CHATS) },
                            onOpenAdmin = { navigateToTab(Routes.ADMIN) },
                            onOpenPrivacy = { navController.navigate(Routes.PRIVACY_SETTINGS) { launchSingleTop = true } },
                        )
                    }
                    composable(Routes.PRIVACY_SETTINGS) {
                        PrivacySettingsScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenChat = openChatGuarded,
                        )
                    }
                    composable(Routes.ADMIN) {
                        AdminPanelScreen(
                            viewModel = viewModel,
                            onOpenChat = openChatGuarded,
                            onClose = { navigateToTab(Routes.CHATS) },
                        )
                    }
                    composable(
                        route = Routes.CHAT_ROOM,
                        arguments = listOf(navArgument("chatId") { type = NavType.StringType }),
                    ) { entry ->
                        val chatId = entry.arguments?.getString("chatId").orEmpty()
                        ChatRoomScreen(
                            chatId = chatId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }

            // Snackbar host positioned above floating glass nav bar
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (showBottomBar && !useRail) 88.dp else 16.dp),
            )

            // Floating translucent frosted glass pill navigation bar
            if (showBottomBar && !useRail) {
                val pillBg = if (isDark) Color(0xE0111C33) else Color(0xE6FFFFFF)
                val pillBorder = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.92f)
                val dividerColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = pillBg,
                    border = BorderStroke(1.dp, pillBorder),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                        .height(68.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassNavItem(
                            label = "Chats",
                            icon = if (currentRoute == Routes.CHATS) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                            iconTint = if (currentRoute == Routes.CHATS) Color(0xFF0066FF) else MaterialTheme.colorScheme.onSurface,
                            selected = currentRoute == Routes.CHATS,
                            onClick = { navigateToTab(Routes.CHATS) },
                            tag = "nav_${Routes.CHATS}",
                            modifier = Modifier.weight(1f),
                        )
                        GlassVerticalDivider(color = dividerColor)
                        GlassNavItem(
                            label = "Story",
                            icon = if (currentRoute == Routes.STORIES) NeonIcons.StoryFilled else NeonIcons.Story,
                            iconTint = Color(0xFF0066FF),
                            selected = currentRoute == Routes.STORIES,
                            onClick = { navigateToTab(Routes.STORIES) },
                            tag = "nav_${Routes.STORIES}",
                            modifier = Modifier.weight(1f),
                        )
                        GlassVerticalDivider(color = dividerColor)
                        if (viewModel.isAdmin) {
                            GlassNavItem(
                                label = "Admin",
                                icon = if (currentRoute == Routes.ADMIN) NeonIcons.AdminShieldFilled else NeonIcons.AdminShield,
                                iconTint = Color(0xFF0066FF),
                                selected = currentRoute == Routes.ADMIN,
                                badgeCount = unresolvedAdminCount,
                                onClick = { navigateToTab(Routes.ADMIN) },
                                tag = "nav_${Routes.ADMIN}",
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            GlassNavItem(
                                label = "Notices",
                                icon = if (currentRoute == Routes.UPDATES) Icons.Filled.Campaign else Icons.Outlined.Campaign,
                                iconTint = if (currentRoute == Routes.UPDATES) Color(0xFF0066FF) else if (isDark) MaterialTheme.colorScheme.onSurface else Color(0xFF0D1B3E),
                                selected = currentRoute == Routes.UPDATES,
                                onClick = { navigateToTab(Routes.UPDATES) },
                                tag = "nav_${Routes.UPDATES}",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        GlassVerticalDivider(color = dividerColor)
                        GlassNavItem(
                            label = "Settings",
                            icon = if (currentRoute == Routes.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                            iconTint = if (currentRoute == Routes.SETTINGS) Color(0xFF0066FF) else if (isDark) MaterialTheme.colorScheme.onSurface else Color(0xFF0D1B3E),
                            selected = currentRoute == Routes.SETTINGS,
                            onClick = { navigateToTab(Routes.SETTINGS) },
                            tag = "nav_${Routes.SETTINGS}",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassVerticalDivider(color: Color) {
    Box(
        modifier = Modifier
            .size(width = 1.dp, height = 34.dp)
            .background(color),
    )
}

@Composable
private fun GlassNavItem(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    val labelColor = if (selected) Color(0xFF0066FF) else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(23.dp),
                )
                if (badgeCount > 0) {
                    val pillShape = RoundedCornerShape(999.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 8.dp, y = (-6).dp)
                            .zIndex(10f)
                            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                            .clip(pillShape)
                            .background(Color(0xFF0088FF))
                            .border(width = 2.dp, color = Color.White, shape = pillShape)
                            .padding(horizontal = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 11.sp,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = labelColor,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 3.5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) Color(0xFF0066FF) else Color.Transparent),
            )
        }
    }
}
