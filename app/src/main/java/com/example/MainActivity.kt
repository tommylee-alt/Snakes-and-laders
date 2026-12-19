package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppDatabase
import com.example.data.local.LocalProgressRepository
import com.example.data.local.SettingsPreferences
import com.example.data.remote.AuthHelper
import com.example.data.remote.CloudProfileRepository
import com.example.data.remote.OnlineMultiplayerRepository
import com.example.data.remote.SocialRepository
import com.example.data.remote.UiState
import com.example.data.remote.authStateFlow
import com.example.game.audio.SoundEngine
import com.example.game.engine.AiDifficulty
import com.example.game.engine.BoardSize
import com.example.game.engine.GameMode
import com.example.ui.screens.AchievementsScreen
import com.example.ui.screens.BluetoothMultiplayerScreen
import com.example.ui.screens.CustomMatchCreatorScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.GamePlayScreen
import com.example.ui.screens.HomeMenuScreen
import com.example.ui.screens.HowToPlayScreen
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.LocalMultiplayerSetupScreen
import com.example.ui.screens.ModesHubScreen
import com.example.ui.screens.OfflineAiSetupScreen
import com.example.ui.screens.OnlineMultiplayerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SnakesLaddersTheme
import com.example.ui.viewmodel.CloudSessionViewModel
import com.example.ui.viewmodel.OfflineAppViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object AppRoutes {
    const val HOME = "home"
    const val GAMEPLAY = "gameplay"
    const val OFFLINE_AI = "offline_ai"
    const val LOCAL_MULTI = "local_multi"
    const val BLUETOOTH_MULTI = "bluetooth_multi"
    const val ONLINE_MULTI = "online_multi"
    const val CUSTOM_MATCH = "custom_match"
    const val MODES_HUB = "modes_hub"
    const val PROFILE = "profile"
    const val LEADERBOARD = "leaderboard"
    const val ACHIEVEMENTS = "achievements"
    const val FRIENDS = "friends"
    const val HOW_TO_PLAY = "how_to_play"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SnakesLaddersTheme {
                SnakesLaddersApp()
            }
        }
    }
}

@Composable
private fun SnakesLaddersApp() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val database = remember(appContext) { AppDatabase.getInstance(appContext) }
    val localRepo = remember(database) { LocalProgressRepository(database.appDao()) }
    val settingsPrefs = remember(appContext) { SettingsPreferences(appContext) }
    val soundEngine = remember(appContext) { SoundEngine(appContext) }

    val offlineVm: OfflineAppViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                OfflineAppViewModel(
                    localRepo = localRepo,
                    settingsPrefs = settingsPrefs,
                    soundEngine = soundEngine
                )
            }
        }
    )

    val settings by offlineVm.settings.collectAsStateWithLifecycle()
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(Unit) {
        AuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {},
            onUnauthenticated = {}
        )
    }

    LaunchedEffect(settings.musicEnabled) {
        if (settings.musicEnabled) {
            soundEngine.startAmbientMusic()
        } else {
            soundEngine.stopAmbientMusic()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            soundEngine.stopAmbientMusic()
        }
    }

    // Strict authentication guard: CloudSessionViewModel and Firestore repositories are ONLY
    // created when currentUser is non-null, keyed by uid to prevent cross-account cache leaks.
    val cloudVm: CloudSessionViewModel? = currentUser?.let { user ->
        key(user.uid) {
            viewModel(
                key = "cloud_${user.uid}",
                factory = viewModelFactory {
                    initializer {
                        val dbId = appContext.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        CloudSessionViewModel(
                            currentUserId = user.uid,
                            profileRepo = CloudProfileRepository(db),
                            multiplayerRepo = OnlineMultiplayerRepository(db),
                            socialRepo = SocialRepository(db),
                            localRepo = localRepo
                        )
                    }
                }
            )
        }
    }

    val cloudProfileState = cloudVm?.userProfile?.collectAsStateWithLifecycle()?.value
    val cloudProfile = (cloudProfileState as? UiState.Success)?.data
    val navController = rememberNavController()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, cloudVm) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    cloudVm?.setOnlinePresence(true)
                    soundEngine.onAppForeground()
                }
                Lifecycle.Event.ON_STOP -> {
                    cloudVm?.setOnlinePresence(false)
                    soundEngine.onAppBackground()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.HOME,
        enterTransition = {
            if (settings.reducedMotion) EnterTransition.None
            else fadeIn(tween(240)) + slideInHorizontally(tween(260)) { it / 8 }
        },
        exitTransition = {
            if (settings.reducedMotion) ExitTransition.None
            else fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { -it / 12 }
        },
        popEnterTransition = {
            if (settings.reducedMotion) EnterTransition.None
            else fadeIn(tween(220)) + slideInHorizontally(tween(240)) { -it / 10 }
        },
        popExitTransition = {
            if (settings.reducedMotion) ExitTransition.None
            else fadeOut(tween(200)) + slideOutHorizontally(tween(240)) { it / 8 }
        }
    ) {
        composable(AppRoutes.HOME) {
            HomeMenuScreen(
                offlineVm = offlineVm,
                cloudVm = cloudVm,
                cloudProfile = cloudProfile,
                isSignedIn = currentUser != null,
                reducedMotion = settings.reducedMotion,
                onQuickPlay = { boardSize, aiDiff, hiddenBoard ->
                    offlineVm.startOfflineAiMatch(
                        boardSize = boardSize,
                        gameMode = GameMode.OFFLINE_AI,
                        aiCount = 1,
                        aiDifficulty = aiDiff,
                        hiddenBoard = hiddenBoard
                    )
                    navController.navigate(AppRoutes.GAMEPLAY)
                },
                onContinueMatch = {
                    offlineVm.resumeUnfinishedMatch()
                    navController.navigate(AppRoutes.GAMEPLAY)
                },
                onOpenLocalMulti = { navController.navigate(AppRoutes.LOCAL_MULTI) },
                onOpenBluetooth = { navController.navigate(AppRoutes.BLUETOOTH_MULTI) },
                onOpenCustomMatch = { navController.navigate(AppRoutes.CUSTOM_MATCH) }
            )
        }

        composable(AppRoutes.GAMEPLAY) {
            GamePlayScreen(
                viewModel = offlineVm,
                onExitToMenu = {
                    navController.popBackStack(AppRoutes.HOME, inclusive = false)
                },
                onPauseToMenu = {
                    navController.popBackStack(AppRoutes.HOME, inclusive = false)
                },
                onViewStats = {
                    navController.navigate(AppRoutes.PROFILE)
                }
            )
        }

        composable(AppRoutes.OFFLINE_AI) {
            OfflineAiSetupScreen(
                onBack = { navController.popBackStack() },
                onStartMatch = { boardSize, gameMode, aiCount, difficulty, humanCount, hiddenBoard, aiPersonality ->
                    offlineVm.startOfflineAiMatch(
                        boardSize = boardSize,
                        gameMode = gameMode,
                        aiCount = aiCount,
                        aiDifficulty = difficulty,
                        humanCount = humanCount,
                        hiddenBoard = hiddenBoard,
                        aiPersonality = aiPersonality
                    )
                    navController.navigate(AppRoutes.GAMEPLAY)
                }
            )
        }

        composable(AppRoutes.LOCAL_MULTI) {
            LocalMultiplayerSetupScreen(
                onBack = { navController.popBackStack() },
                onStartMatch = { seats, boardSize, mode, hiddenBoard, randomizeOrder ->
                    offlineVm.startPassAndPlay(seats, boardSize, mode, hiddenBoard, randomizeOrder)
                    navController.navigate(AppRoutes.GAMEPLAY)
                }
            )
        }

        composable(AppRoutes.BLUETOOTH_MULTI) {
            BluetoothMultiplayerScreen(
                offlineVm = offlineVm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.ONLINE_MULTI) {
            OnlineMultiplayerScreen(
                cloudVm = cloudVm,
                reducedMotion = settings.reducedMotion,
                onDiceRollAudio = { rolled -> offlineVm.playOnlineDiceSequence(rolled, settings.reducedMotion) },
                onTurnReadyAudio = { offlineVm.playOnlineTurnNotification() },
                onUiClick = { offlineVm.playUiClick() },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.CUSTOM_MATCH) {
            CustomMatchCreatorScreen(
                onBack = { navController.popBackStack() },
                onStartCustom = { config, aiCount, aiDiff ->
                    offlineVm.startOfflineAiMatch(
                        boardSize = config.boardSize,
                        gameMode = config.gameMode,
                        aiCount = aiCount,
                        aiDifficulty = aiDiff,
                        customConfig = config
                    )
                    navController.navigate(AppRoutes.GAMEPLAY)
                }
            )
        }

        composable(AppRoutes.MODES_HUB) {
            ModesHubScreen(
                onBack = { navController.popBackStack() },
                onStartMode = { boardSize, mode, aiCount, aiDiff, isTournament ->
                    offlineVm.startOfflineAiMatch(
                        boardSize = boardSize,
                        gameMode = mode,
                        aiCount = aiCount,
                        aiDifficulty = aiDiff,
                        isTournament = isTournament
                    )
                    navController.navigate(AppRoutes.GAMEPLAY)
                }
            )
        }

        composable(AppRoutes.PROFILE) {
            ProfileScreen(
                offlineVm = offlineVm,
                cloudVm = cloudVm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.LEADERBOARD) {
            LeaderboardScreen(
                offlineVm = offlineVm,
                cloudVm = cloudVm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.ACHIEVEMENTS) {
            AchievementsScreen(
                offlineVm = offlineVm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.FRIENDS) {
            FriendsScreen(
                cloudVm = cloudVm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.HOW_TO_PLAY) {
            HowToPlayScreen(
                onBack = { navController.popBackStack() },
                onTutorialComplete = {
                    offlineVm.updateSettings { it.copy(tutorialCompleted = true) }
                }
            )
        }

        composable(AppRoutes.SETTINGS) {
            SettingsScreen(
                offlineVm = offlineVm,
                cloudVm = cloudVm,
                onBack = { navController.popBackStack() },
                onOpenTutorial = { navController.navigate(AppRoutes.HOW_TO_PLAY) }
            )
        }
    }
}
