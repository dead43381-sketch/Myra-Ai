package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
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
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.MyraAiRepository
import com.example.data.LocalPreferencesRepository
import com.example.data.MyraFirestoreRepository
import com.example.firebase.configureAppCheck
import com.example.phone.PhoneActionExecutor
import com.example.ui.MyraViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.signOutUser
import com.example.ui.screens.CompanionScreen
import com.example.ui.screens.PhoneControlScreen
import com.example.ui.screens.SoulMemoryScreen
import com.example.ui.screens.StudioSettingsScreen
import com.example.ui.theme.MyraTheme
import com.example.ui.theme.VelvetSurface
import com.example.model.UiState
import com.example.voice.MyraVoiceEngine
import com.example.voice.MyraWakeBus
import com.example.voice.MyraWakeService
import com.example.voice.WakeCommandEvent
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private object MyraRoutes {
    const val COMPANION = "companion"
    const val CONTROL = "control"
    const val SOUL = "soul"
    const val STUDIO = "studio"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {

    private var voiceEngine: MyraVoiceEngine? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory Firebase App Check wiring before Compose UI / ViewModels
        configureAppCheck(this, intent)

        handleLockScreenFlags(intent)
        enableEdgeToEdge()

        val engine = MyraVoiceEngine(applicationContext)
        voiceEngine = engine

        setContent {
            MyraTheme {
                MyraAppRoot(voiceEngine = engine)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLockScreenFlags(intent)
    }

    private fun handleLockScreenFlags(intent: Intent?) {
        val wakeTriggered = intent?.getBooleanExtra(MyraWakeService.EXTRA_WAKE_TRIGGERED, false) == true
        if (wakeTriggered && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        val wakeCommand = intent?.getStringExtra(MyraWakeService.EXTRA_WAKE_COMMAND)
        if (wakeTriggered && wakeCommand != null) {
            intent.removeExtra(MyraWakeService.EXTRA_WAKE_COMMAND)
            MyraWakeBus.emitWakeEvent(
                WakeCommandEvent(
                    commandText = wakeCommand,
                    fromLockScreenOrBackground = true
                )
            )
        }
    }

    override fun onDestroy() {
        voiceEngine?.shutdown()
        voiceEngine = null
        super.onDestroy()
    }
}

@Composable
fun MyraAppRoot(voiceEngine: MyraVoiceEngine) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedMyraShell(
                currentUserId = uid,
                displayName = user.displayName,
                voiceEngine = voiceEngine,
                onSignOut = {
                    MyraWakeService.stop(context)
                    signOutUser(credentialManager, scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedMyraShell(
    currentUserId: String,
    displayName: String?,
    voiceEngine: MyraVoiceEngine,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: MyraViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                MyraViewModel(
                    firestoreRepo = MyraFirestoreRepository(db),
                    aiRepo = MyraAiRepository(),
                    voiceEngine = voiceEngine,
                    phoneExecutor = PhoneActionExecutor(app),
                    localPrefs = LocalPreferencesRepository(app),
                    currentUserId = currentUserId,
                    initialDisplayName = displayName
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val emotionalSnapshot by viewModel.emotionalSnapshot.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val memoriesState by viewModel.memoriesState.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val activeVoiceLabel by viewModel.activeVoiceEngineLabel.collectAsStateWithLifecycle()
    val isWakeRunning by viewModel.isWakeServiceRunning.collectAsStateWithLifecycle()
    val isWakeListening by viewModel.isWakeListening.collectAsStateWithLifecycle()
    val lastTranscript by viewModel.lastWakeTranscript.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val safFolderUri by viewModel.safFolderUri.collectAsStateWithLifecycle()
    val autoSpeak by viewModel.autoSpeakReplies.collectAsStateWithLifecycle()
    val lockScreenWakeUi by viewModel.lockScreenWakeUi.collectAsStateWithLifecycle()
    val inventory by viewModel.deviceInventory.collectAsStateWithLifecycle()

    LaunchedEffect(profileState) {
        val profile = (profileState as? UiState.Success)?.data
        if (profile?.wakeWordEnabled == true && !isWakeRunning) {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                MyraWakeService.start(context)
            }
        }
    }

    val toggleWakeService: (Boolean) -> Unit = { enable ->
        if (enable) {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                MyraWakeService.start(context)
                viewModel.updateWakePreference(true)
            }
        } else {
            MyraWakeService.stop(context)
            viewModel.updateWakePreference(false)
        }
    }

    val tabs = remember {
        listOf(
            NavTab(MyraRoutes.COMPANION, "Myra", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
            NavTab(MyraRoutes.CONTROL, "Phone", Icons.Rounded.PhoneAndroid, Icons.Outlined.PhoneAndroid),
            NavTab(MyraRoutes.SOUL, "Soul", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
            NavTab(MyraRoutes.STUDIO, "Studio", Icons.Rounded.Tune, Icons.Outlined.Tune)
        )
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val phoneExecutor = remember(context) { PhoneActionExecutor(context) }

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = VelvetSurface) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("nav_${tab.route}")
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
                if (useRail) {
                    NavigationRail(containerColor = VelvetSurface) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = MyraRoutes.COMPANION
                    ) {
                        composable(MyraRoutes.COMPANION) {
                            CompanionScreen(
                                profileState = profileState,
                                emotionalSnapshot = emotionalSnapshot,
                                messagesState = messagesState,
                                isThinking = isThinking,
                                isSpeaking = isSpeaking,
                                isWakeRunning = isWakeRunning,
                                isWakeListening = isWakeListening,
                                activeVoiceLabel = activeVoiceLabel,
                                statusBanner = statusBanner,
                                onSendMessage = viewModel::sendMessage,
                                onSpeakMessage = viewModel::speakMessage,
                                onStopSpeaking = viewModel::stopSpeaking,
                                onLanguageSelected = viewModel::updateLanguagePreference,
                                onToggleWakeService = toggleWakeService,
                                onDismissBanner = viewModel::dismissBanner
                            )
                        }
                        composable(MyraRoutes.CONTROL) {
                            PhoneControlScreen(
                                isWakeRunning = isWakeRunning,
                                isWakeListening = isWakeListening,
                                lastTranscript = lastTranscript,
                                safFolderUri = safFolderUri,
                                inventory = inventory,
                                onToggleWakeService = toggleWakeService,
                                onSafFolderPicked = viewModel::setSafFolderUri,
                                onRunAction = { req -> viewModel.runQuickAction(req) },
                                onOpenFile = { uri, mime -> phoneExecutor.openDocumentUri(uri, mime) },
                                onRefreshInventory = viewModel::refreshDeviceInventory
                            )
                        }
                        composable(MyraRoutes.SOUL) {
                            SoulMemoryScreen(
                                profileState = profileState,
                                emotionalSnapshot = emotionalSnapshot,
                                memoriesState = memoriesState,
                                onAddMemory = viewModel::addMemory,
                                onDeleteMemory = viewModel::deleteMemory
                            )
                        }
                        composable(MyraRoutes.STUDIO) {
                            StudioSettingsScreen(
                                profileState = profileState,
                                activeVoiceLabel = activeVoiceLabel,
                                autoSpeakReplies = autoSpeak,
                                lockScreenWakeUi = lockScreenWakeUi,
                                onUpdateDisplayName = viewModel::updateDisplayName,
                                onSelectModel = viewModel::updateActiveModel,
                                onSelectLanguage = viewModel::updateLanguagePreference,
                                onUpdateVoiceSettings = viewModel::updateVoiceSettings,
                                onSetAutoSpeak = viewModel::setAutoSpeak,
                                onSetLockScreenWakeUi = viewModel::setLockScreenWakeUi,
                                onClearChat = viewModel::clearChatHistory,
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }
}
