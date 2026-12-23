package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai_verification.AiAnalysisScreen
import com.example.ai_verification.GeminiVerificationService
import com.example.ai_verification.VerificationResultScreen
import com.example.app_blocking.AppRulesScreen
import com.example.app_blocking.ScreenTimeScreen
import com.example.authentication.CreateAccountScreen
import com.example.authentication.LoginScreen
import com.example.authentication.SplashScreen
import com.example.authentication.WelcomeScreen
import com.example.authentication.attemptAutoSignIn
import com.example.authentication.signOutUser
import com.example.core.Routes
import com.example.core.UiState
import com.example.core.configureAppCheck
import com.example.core.mainBottomNavItems
import com.example.dashboard.DashboardScreen
import com.example.data.local.TaskLockLocalDb
import com.example.data.local.UserPreferences
import com.example.evidence_camera.EvidenceCameraScreen
import com.example.firebase.TaskLockRepository
import com.example.focus.FocusModeScreen
import com.example.rewards.AchievementsScreen
import com.example.settings.PermissionsScreen
import com.example.settings.SettingsScreen
import com.example.statistics.StatisticsScreen
import com.example.tasks.AddTaskScreen
import com.example.tasks.TaskDetailScreen
import com.example.tasks.TaskHistoryScreen
import com.example.ui.theme.TaskLockTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent BEFORE UI or ViewModels
        configureAppCheck(this, intent)

        // Step 2: Edge-to-edge OLED window
        enableEdgeToEdge()

        setContent {
            val prefs = remember { UserPreferences(applicationContext) }
            val localThemeMode by prefs.themeMode.collectAsState(initial = "DARK")
            TaskLockTheme(themeMode = localThemeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TaskLockRootApp(prefs = prefs)
                }
            }
        }
    }
}

@Composable
private fun TaskLockRootApp(prefs: UserPreferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var splashDone by remember { mutableStateOf(false) }
    var unauthScreen by remember { mutableStateOf(Routes.WELCOME) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {}
        )
    }

    if (!splashDone) {
        SplashScreen(onFinished = { splashDone = true })
        return
    }

    val user = currentUser
    if (user == null) {
        when (unauthScreen) {
            Routes.LOGIN -> LoginScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onSwitchToCreateAccount = { unauthScreen = Routes.CREATE_ACCOUNT },
                onBackToWelcome = { unauthScreen = Routes.WELCOME }
            )
            Routes.CREATE_ACCOUNT -> CreateAccountScreen(
                isAlreadySignedIn = false,
                initialName = "",
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onCompleteSetup = {},
                onBackToLogin = { unauthScreen = Routes.LOGIN }
            )
            else -> WelcomeScreen(
                onGetStarted = { unauthScreen = Routes.LOGIN },
                onCreateAccount = { unauthScreen = Routes.CREATE_ACCOUNT }
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            val vm: MainViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        MainViewModel(
                            appContext = app.applicationContext,
                            repository = TaskLockRepository(db),
                            localDb = TaskLockLocalDb.getInstance(app.applicationContext),
                            prefs = prefs,
                            aiService = GeminiVerificationService(),
                            currentUserId = uid,
                            initialDisplayName = user.displayName.orEmpty(),
                            initialEmail = user.email.orEmpty()
                        )
                    }
                }
            )
            AuthenticatedAppShell(
                viewModel = vm,
                onSignOut = {
                    signOutUser(credentialManager, scope) {
                        unauthScreen = Routes.LOGIN
                    }
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    viewModel: MainViewModel,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val appRulesState by viewModel.appRulesState.collectAsStateWithLifecycle()
    val verificationsState by viewModel.verificationsState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.focusSessionsState.collectAsStateWithLifecycle()
    val activeFocus by viewModel.activeFocus.collectAsStateWithLifecycle()
    val evidencePhotos by viewModel.evidencePhotos.collectAsStateWithLifecycle()
    val verificationState by viewModel.verificationState.collectAsStateWithLifecycle()
    val tutorState by viewModel.tutorState.collectAsStateWithLifecycle()
    val consentPhotoAi by viewModel.consentPhotoAi.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val appRules = (appRulesState as? UiState.Success)?.data.orEmpty()
    val verifications = (verificationsState as? UiState.Success)?.data.orEmpty()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(toastMessage, actionError) {
        val msg = actionError ?: toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessages()
    }

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = currentRoute in mainBottomNavItems.map { it.route }

    // If profile exists and onboarding not yet finished, show gentle setup step once
    if (profile != null && !profile.onboardingComplete) {
        CreateAccountScreen(
            isAlreadySignedIn = true,
            initialName = profile.displayName,
            onAuthSuccess = {},
            onCompleteSetup = { name -> viewModel.completeOnboarding(name) },
            onBackToLogin = {}
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    mainBottomNavItems.forEach { item ->
                        val selected = currentRoute == item.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                indicatorColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = Routes.DASHBOARD
            ) {
                composable(Routes.DASHBOARD) {
                    DashboardScreen(
                        profileState = profileState,
                        tasksState = tasksState,
                        activeFocus = activeFocus,
                        onAddTask = { navController.navigate(Routes.ADD_TASK) },
                        onOpenTask = { id ->
                            viewModel.selectTask(id)
                            navController.navigate(Routes.taskDetail(id))
                        },
                        onStartTask = { task ->
                            viewModel.startFocusSession(task) {
                                navController.navigate(Routes.focusMode(task.id))
                            }
                        },
                        onResumeFocus = { id ->
                            viewModel.selectTask(id)
                            navController.navigate(Routes.focusMode(id))
                        },
                        onOpenHistory = { navController.navigate(Routes.TASK_HISTORY) },
                        onOpenScreenTime = { navController.navigate(Routes.SCREEN_TIME) }
                    )
                }

                composable(Routes.ADD_TASK) {
                    AddTaskScreen(
                        userId = viewModel.currentUserId,
                        onBack = { navController.popBackStack() },
                        onSaveTask = { newTask ->
                            viewModel.createTask(newTask) { id ->
                                navController.navigate(Routes.taskDetail(id)) {
                                    popUpTo(Routes.ADD_TASK) { inclusive = true }
                                }
                            }
                        }
                    )
                }

                composable(
                    route = Routes.TASK_DETAIL,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType })
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    LaunchedEffect(taskId) { viewModel.selectTask(taskId) }
                    val task = tasks.firstOrNull { it.id == taskId }
                    TaskDetailScreen(
                        task = task,
                        evidenceCount = evidencePhotos.count { it.taskId == taskId },
                        onBack = { navController.popBackStack() },
                        onStartFocus = { t ->
                            viewModel.startFocusSession(t) {
                                navController.navigate(Routes.focusMode(t.id))
                            }
                        },
                        onOpenCamera = { id -> navController.navigate(Routes.evidenceCamera(id)) },
                        onOpenResult = { id -> navController.navigate(Routes.verificationResult(id)) },
                        onToggleSubtask = { t, idx -> viewModel.toggleSubtask(t, idx) },
                        onDeleteTask = { id ->
                            viewModel.deleteTask(id) { navController.popBackStack() }
                        }
                    )
                }

                composable(
                    route = Routes.FOCUS_MODE,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType })
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    LaunchedEffect(taskId) { viewModel.selectTask(taskId) }
                    val task = tasks.firstOrNull { it.id == taskId }
                    FocusModeScreen(
                        task = task,
                        activeFocus = activeFocus,
                        hasEmergencyPin = !profile?.emergencyPinHash.isNullOrEmpty(),
                        tutorState = tutorState,
                        onAskTutor = { q ->
                            val ctx = "${task?.title.orEmpty()} - ${task?.subject.orEmpty()} - ${task?.requiredContent.orEmpty()}"
                            viewModel.askAiTutor(ctx, q)
                        },
                        onOpenEvidenceCamera = { id -> navController.navigate(Routes.evidenceCamera(id)) },
                        onBackToTask = { id ->
                            navController.navigate(Routes.taskDetail(id)) {
                                launchSingleTop = true
                            }
                        },
                        onEmergencyExit = { reason, pin ->
                            viewModel.emergencyExitFocus(reason, pin) {
                                navController.navigate(Routes.DASHBOARD) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    )
                }

                composable(Routes.APP_RULES) {
                    AppRulesScreen(
                        userId = viewModel.currentUserId,
                        rules = appRules,
                        onTogglePolicy = { rule, next ->
                            viewModel.upsertAppRule(rule.copy(policy = next.name))
                        },
                        onAddRule = { viewModel.upsertAppRule(it) },
                        onDeleteRule = { viewModel.deleteAppRule(it) },
                        onOpenScreenTime = { navController.navigate(Routes.SCREEN_TIME) }
                    )
                }

                composable(
                    route = Routes.EVIDENCE_CAMERA,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType })
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    LaunchedEffect(taskId) { viewModel.selectTask(taskId) }
                    val task = tasks.firstOrNull { it.id == taskId }
                    EvidenceCameraScreen(
                        task = task,
                        photos = evidencePhotos.filter { it.taskId == taskId },
                        consentAccepted = consentPhotoAi,
                        onAcceptConsent = { viewModel.acceptAiPhotoConsent() },
                        onBack = { navController.popBackStack() },
                        onCapturedBitmap = { bmp -> task?.let { viewModel.addEvidenceFromBitmap(it, bmp) } },
                        onImportedUris = { uris -> task?.let { viewModel.addEvidenceFromUris(it, uris) } },
                        onRotate = { viewModel.rotateEvidence(it) },
                        onToggleEnhance = { viewModel.toggleEnhanceEvidence(it) },
                        onMoveOrder = { p, up -> viewModel.moveEvidenceOrder(p, up) },
                        onDelete = { viewModel.deleteEvidence(it) },
                        onProceedToVerify = {
                            viewModel.resetVerificationState()
                            navController.navigate(Routes.aiAnalysis(taskId))
                        }
                    )
                }

                composable(
                    route = Routes.AI_ANALYSIS,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType })
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    val task = tasks.firstOrNull { it.id == taskId }
                    AiAnalysisScreen(
                        taskTitle = task?.title ?: "مهمة",
                        evidenceCount = evidencePhotos.count { it.taskId == taskId },
                        state = verificationState,
                        onStartAnalysis = {
                            if (task != null) {
                                viewModel.runAiVerification(task) {
                                    navController.navigate(Routes.verificationResult(taskId)) {
                                        popUpTo(Routes.aiAnalysis(taskId)) { inclusive = true }
                                    }
                                }
                            }
                        },
                        onRetry = {
                            if (task != null) {
                                viewModel.runAiVerification(task) {
                                    navController.navigate(Routes.verificationResult(taskId)) {
                                        popUpTo(Routes.aiAnalysis(taskId)) { inclusive = true }
                                    }
                                }
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = Routes.VERIFICATION_RESULT,
                    arguments = listOf(navArgument("taskId") { type = NavType.StringType })
                ) { entry ->
                    val taskId = entry.arguments?.getString("taskId").orEmpty()
                    val task = tasks.firstOrNull { it.id == taskId }
                    val completedState = verificationState as? AiVerificationUiState.Completed
                    val latest = if (completedState?.taskId == taskId) {
                        completedState.record
                    } else {
                        verifications.filter { it.taskId == taskId }
                            .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
                    }
                    VerificationResultScreen(
                        task = task,
                        latestVerification = latest,
                        xpAwarded = completedState?.takeIf { it.taskId == taskId }?.xpAwarded ?: latest?.xpAwarded ?: 0L,
                        onDoneToDashboard = {
                            viewModel.resetVerificationState()
                            navController.navigate(Routes.DASHBOARD) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                        onRetakeEvidence = { id ->
                            viewModel.resetVerificationState()
                            navController.navigate(Routes.evidenceCamera(id))
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.TASK_HISTORY) {
                    TaskHistoryScreen(
                        tasks = tasks,
                        onBack = { navController.popBackStack() },
                        onOpenTask = { id -> navController.navigate(Routes.taskDetail(id)) }
                    )
                }

                composable(Routes.ACHIEVEMENTS) {
                    AchievementsScreen(profile = profile)
                }

                composable(Routes.STATISTICS) {
                    StatisticsScreen(
                        profile = profile,
                        tasks = tasks,
                        sessions = sessions,
                        verifications = verifications
                    )
                }

                composable(Routes.SCREEN_TIME) {
                    ScreenTimeScreen(
                        rules = appRules,
                        dailyBudgetMinutes = profile?.dailyDistractingLimitMinutes ?: 60L,
                        onUpdateDailyBudget = { viewModel.updateDailyDistractingLimit(it) },
                        onUpdateAppLimit = { rule, mins -> viewModel.upsertAppRule(rule.copy(dailyLimitMinutes = mins)) },
                        onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        profile = profile,
                        currentThemeMode = profile?.themeMode ?: "DARK",
                        onChangeTheme = { viewModel.setThemeMode(it) },
                        onToggleStrictLock = { viewModel.updateStrictLock(it) },
                        onSetEmergencyPin = { viewModel.setEmergencyPin(it) },
                        onUpdateName = { viewModel.updateDisplayName(it) },
                        onOpenPermissions = { navController.navigate(Routes.PERMISSIONS) },
                        onOpenScreenTime = { navController.navigate(Routes.SCREEN_TIME) },
                        onSignOut = {
                            scope.launch { onSignOut() }
                        }
                    )
                }

                composable(Routes.PERMISSIONS) {
                    PermissionsScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}
