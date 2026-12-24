package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.firebase.SightlineRepository
import com.example.data.firebase.signOutUser
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.preferences.SettingsRepository
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.BannedScreen
import com.example.ui.screens.GameHudScreen
import com.example.ui.screens.GunStoreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MatchResultScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SafetyScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TextMuted
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    ARMORY("armory", "Armory", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    PROFILE("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
}

private enum class OverlayRoute {
    NONE,
    SAFETY_PRACTICE,
    SAFETY_MULTIPLAYER,
    SAFETY_REVIEW,
    LOBBY,
    GAME_PRACTICE,
    GAME_MULTIPLAYER,
    RESULT,
    ADMIN,
}

@Composable
fun AppNavigation() {
    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    when {
        showSplash -> SplashScreen(onFinished = { showSplash = false })
        currentUser == null -> LoginScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        else -> {
            val user = currentUser!!
            key(user.uid) {
                AuthenticatedApp(user = user)
            }
        }
    }
}

@Composable
private fun AuthenticatedApp(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                MainViewModel(
                    repository = SightlineRepository(db),
                    settingsRepository = SettingsRepository(app),
                    currentUserId = user.uid,
                    firebaseUser = user,
                )
            }
        },
    )

    val userState by viewModel.userState.collectAsStateWithLifecycle()
    val guns by viewModel.gunsState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val matches by viewModel.userMatches.collectAsStateWithLifecycle()
    val rejoinableRooms by viewModel.rejoinableRooms.collectAsStateWithLifecycle()
    val currentRoom by viewModel.currentRoom.collectAsStateWithLifecycle()
    val lastResult by viewModel.lastMatchResult.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminUsers by viewModel.adminUsers.collectAsStateWithLifecycle()
    val adminMatches by viewModel.adminMatches.collectAsStateWithLifecycle()
    val adminRooms by viewModel.adminRooms.collectAsStateWithLifecycle()
    val adminLogs by viewModel.adminLogs.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    var activeTab by remember { mutableStateOf(MainTab.HOME) }
    var overlay by remember { mutableStateOf(OverlayRoute.NONE) }

    val performSignOut: () -> Unit = {
        signOutUser(credentialManager, scope)
    }

    when (val state = userState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = OpticalCyan)
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        is UiState.Success -> {
            val profile: UserProfile = state.data ?: UserProfile(
                id = user.uid,
                name = user.displayName ?: "Agent",
                email = user.email ?: "",
                photo = user.photoUrl?.toString() ?: "",
            )

            // Instant ban enforcement even when user is already signed in
            if (profile.isCurrentlyBanned) {
                BannedScreen(profile = profile, onSignOut = performSignOut)
                return
            }

            // Full-screen overlay destinations
            when (overlay) {
                OverlayRoute.SAFETY_PRACTICE -> {
                    BackHandler { overlay = OverlayRoute.NONE }
                    SafetyScreen(
                        onConfirm = {
                            viewModel.acceptSafetyGuidelines()
                            overlay = OverlayRoute.GAME_PRACTICE
                        },
                        onBack = { overlay = OverlayRoute.NONE },
                    )
                    return
                }
                OverlayRoute.SAFETY_MULTIPLAYER -> {
                    BackHandler { overlay = OverlayRoute.NONE }
                    SafetyScreen(
                        onConfirm = {
                            viewModel.acceptSafetyGuidelines()
                            overlay = OverlayRoute.LOBBY
                        },
                        onBack = { overlay = OverlayRoute.NONE },
                    )
                    return
                }
                OverlayRoute.SAFETY_REVIEW -> {
                    BackHandler { overlay = OverlayRoute.NONE }
                    SafetyScreen(
                        onConfirm = {
                            viewModel.acceptSafetyGuidelines()
                            overlay = OverlayRoute.NONE
                        },
                        onBack = { overlay = OverlayRoute.NONE },
                    )
                    return
                }
                OverlayRoute.LOBBY -> {
                    LobbyScreen(
                        profile = profile,
                        currentRoom = currentRoom,
                        isBusy = isBusy,
                        onCreateRoom = { viewModel.createRoom { } },
                        onJoinRoom = { code -> viewModel.joinRoom(code) { } },
                        onToggleReady = { room -> viewModel.toggleReady(room, profile.selectedGun) },
                        onStartMatch = { room -> viewModel.startMultiplayerMatch(room) },
                        onLeaveRoom = { room -> viewModel.leaveRoom(room) {} },
                        onEnterLiveMatch = { overlay = OverlayRoute.GAME_MULTIPLAYER },
                        onBack = { overlay = OverlayRoute.NONE },
                    )
                    return
                }
                OverlayRoute.GAME_PRACTICE -> {
                    GameHudScreen(
                        isMultiplayer = false,
                        room = null,
                        profile = profile,
                        guns = guns,
                        settings = settings,
                        onSelectGun = viewModel::selectGun,
                        onReportMultiplayerShot = { _, _, _, _, _ -> },
                        onFinishPractice = { kills, deaths, shots, hits, gunId, duration ->
                            viewModel.completePracticeMatch(kills, deaths, shots, hits, gunId, duration) {
                                overlay = OverlayRoute.RESULT
                            }
                        },
                        onFinishMultiplayer = {},
                        onExit = { overlay = OverlayRoute.NONE },
                    )
                    return
                }
                OverlayRoute.GAME_MULTIPLAYER -> {
                    GameHudScreen(
                        isMultiplayer = true,
                        room = currentRoom,
                        profile = profile,
                        guns = guns,
                        settings = settings,
                        onSelectGun = viewModel::selectGun,
                        onReportMultiplayerShot = { dmg, note, gunId, shots, hits ->
                            currentRoom?.code?.let { code ->
                                viewModel.reportMultiplayerShot(code, dmg, note, gunId, shots, hits)
                            }
                        },
                        onFinishPractice = { _, _, _, _, _, _ -> },
                        onFinishMultiplayer = { room ->
                            viewModel.completeMultiplayerMatch(room) {
                                overlay = OverlayRoute.RESULT
                            }
                        },
                        onExit = {
                            currentRoom?.let { viewModel.setConnectionStatus(it, false) }
                            overlay = OverlayRoute.NONE
                        },
                    )
                    return
                }
                OverlayRoute.RESULT -> {
                    val res = lastResult
                    if (res != null) {
                        BackHandler { overlay = OverlayRoute.NONE }
                        MatchResultScreen(
                            result = res,
                            onDone = { overlay = OverlayRoute.NONE },
                            onPlayAgain = {
                                overlay = if (res.mode == "practice") OverlayRoute.GAME_PRACTICE else OverlayRoute.LOBBY
                            },
                        )
                        return
                    } else {
                        overlay = OverlayRoute.NONE
                    }
                }
                OverlayRoute.ADMIN -> {
                    AdminPanelScreen(
                        isAdmin = isAdmin,
                        users = adminUsers,
                        rooms = adminRooms,
                        matches = adminMatches,
                        guns = guns,
                        logs = adminLogs,
                        onBanUser = viewModel::adminBanUser,
                        onUnbanUser = viewModel::adminUnbanUser,
                        onToggleUserGun = viewModel::adminToggleUserGun,
                        onSaveGunConfig = viewModel::adminSaveGunConfig,
                        onBack = { overlay = OverlayRoute.NONE },
                    )
                    return
                }
                OverlayRoute.NONE -> Unit
            }

            // Adaptive shell: NavigationRail on expanded screens, NavigationBar on compact phones
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = ObsidianVoid,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(
                                containerColor = SlateCard,
                                windowInsets = WindowInsets.navigationBars,
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = OpticalCyan,
                                            selectedTextColor = OpticalCyan,
                                            indicatorColor = OpticalCyan.copy(alpha = 0.16f),
                                            unselectedIconColor = TextMuted,
                                            unselectedTextColor = TextMuted,
                                        ),
                                        modifier = Modifier.testTag("nav_${tab.route}"),
                                    )
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        if (useRail) {
                            NavigationRail(
                                containerColor = SlateCard,
                                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        },
                                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = OpticalCyan,
                                            selectedTextColor = OpticalCyan,
                                            indicatorColor = OpticalCyan.copy(alpha = 0.16f),
                                            unselectedIconColor = TextMuted,
                                            unselectedTextColor = TextMuted,
                                        ),
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (activeTab) {
                                MainTab.HOME -> {
                                    val cutoff = System.currentTimeMillis() - 5L * 60L * 1000L
                                    val onlineCnt = adminUsers.count { (it.lastSeen?.toDate()?.time ?: 0L) >= cutoff }
                                    HomeScreen(
                                        profile = profile,
                                        isAdmin = isAdmin,
                                        onlineCount = onlineCnt,
                                        activeRoomsCount = adminRooms.size,
                                        guns = guns,
                                        rejoinableRooms = rejoinableRooms,
                                        onStartPractice = {
                                            overlay = if (settings.safetyAccepted) {
                                                OverlayRoute.GAME_PRACTICE
                                            } else {
                                                OverlayRoute.SAFETY_PRACTICE
                                            }
                                        },
                                        onOpenLobby = {
                                            overlay = if (settings.safetyAccepted) {
                                                OverlayRoute.LOBBY
                                            } else {
                                                OverlayRoute.SAFETY_MULTIPLAYER
                                            }
                                        },
                                        onRejoinRoom = { room ->
                                            viewModel.setActiveRoomCode(room.code)
                                            viewModel.setConnectionStatus(room, true)
                                            overlay = if (room.status == "active") OverlayRoute.GAME_MULTIPLAYER else OverlayRoute.LOBBY
                                        },
                                        onOpenArmory = { activeTab = MainTab.ARMORY },
                                        onOpenSettings = { activeTab = MainTab.SETTINGS },
                                        onOpenAdmin = {
                                            if (isAdmin) overlay = OverlayRoute.ADMIN
                                        },
                                    )
                                }
                                MainTab.ARMORY -> GunStoreScreen(
                                    profile = profile,
                                    guns = guns,
                                    isBusy = isBusy,
                                    onEquipGun = viewModel::selectGun,
                                    onBuyGun = viewModel::buyGun,
                                )
                                MainTab.PROFILE -> ProfileScreen(
                                    profile = profile,
                                    matches = matches,
                                    onUpdateCallsign = viewModel::updateCallsign,
                                    onSignOut = performSignOut,
                                )
                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    onToggleBlood = viewModel::setBloodEffects,
                                    onToggleSound = viewModel::setSoundEnabled,
                                    onToggleHaptics = viewModel::setHapticsEnabled,
                                    onToggleSkeleton = viewModel::setSkeletonOverlay,
                                    onShowSafetyAgain = { overlay = OverlayRoute.SAFETY_REVIEW },
                                    onSignOut = performSignOut,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
