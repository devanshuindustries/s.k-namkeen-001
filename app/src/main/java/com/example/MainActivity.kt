package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.signOutGoogle
import com.example.data.local.AppSettings
import com.example.data.local.PreferencesManager
import com.example.data.remote.FirestoreRepository
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import com.example.ui.SkNamkeenViewModel
import com.example.ui.components.SkBrandTopBar
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OwnerDashboardScreen
import com.example.ui.screens.OwnerSettingsScreen
import com.example.ui.screens.ReportsAndAuditScreen
import com.example.ui.screens.StaffHomeScreen
import com.example.ui.screens.StaffManagementScreen
import com.example.ui.theme.SkNamkeenTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingDeepLinkPayload = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleDeepLinkIntent(intent)
        setContent {
            SkNamkeenTheme {
                val pendingLink by pendingDeepLinkPayload.collectAsStateWithLifecycle()
                AppNavigation(
                    pendingDeepLink = pendingLink,
                    onConsumeDeepLink = { pendingDeepLinkPayload.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val uriString = intent?.dataString ?: return
        if (uriString.contains("sknamkeen://connect", ignoreCase = true)) {
            pendingDeepLinkPayload.value = uriString
        }
    }
}

@Composable
fun AppNavigation(
    pendingDeepLink: String?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { PreferencesManager(context.applicationContext) }
    val localSettings by prefs.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(
            language = localSettings.language,
            onToggleLanguage = {
                val next = if (localSettings.language == AppLanguage.ENGLISH) AppLanguage.HINDI else AppLanguage.ENGLISH
                scope.launch { prefs.setLanguage(next) }
            },
            onAuthSuccess = { }
        )
    } else {
        key(user.uid) {
            val viewModel: SkNamkeenViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val firestoreDb = FirebaseFirestore.getInstance(databaseId)
                        SkNamkeenViewModel(
                            appContext = app.applicationContext,
                            firestoreRepo = FirestoreRepository(firestoreDb, auth),
                            currentUserId = user.uid,
                            userEmail = user.email.orEmpty(),
                            userDisplayName = user.displayName.orEmpty()
                        )
                    }
                }
            )
            val credentialManager = remember(context) { CredentialManager.create(context) }

            LaunchedEffect(pendingDeepLink) {
                if (!pendingDeepLink.isNullOrBlank()) {
                    val cur = viewModel.settings.value
                    if (cur.sessionRole != "OWNER" && cur.sheetsWebAppUrl.isBlank()) {
                        viewModel.connectViaCompanyPayload(pendingDeepLink, silentIfInvalid = true)
                    }
                    onConsumeDeepLink()
                }
            }

            SkNamkeenApp(
                viewModel = viewModel,
                googleEmail = user.email.orEmpty(),
                onSignOutGoogle = {
                    viewModel.detachFirestoreListeners()
                    signOutGoogle(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
fun SkNamkeenApp(
    viewModel: SkNamkeenViewModel,
    googleEmail: String = "",
    onSignOutGoogle: () -> Unit = {}
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allStaff by viewModel.allStaff.collectAsStateWithLifecycle()
    val activeStaff by viewModel.activeStaff.collectAsStateWithLifecycle()
    val allAttendance by viewModel.allAttendance.collectAsStateWithLifecycle()
    val allLeaves by viewModel.allLeaves.collectAsStateWithLifecycle()
    val recentAuditLogs by viewModel.recentAuditLogs.collectAsStateWithLifecycle()
    val dashboardStats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val syncInProgress by viewModel.syncInProgress.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val lockRemaining by viewModel.lockRemainingSeconds.collectAsStateWithLifecycle()
    val checkFeedback by viewModel.checkFeedback.collectAsStateWithLifecycle()

    val strings = stringsFor(settings.language)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { (msg, _) ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    when (settings.sessionRole) {
        "OWNER" -> {
            var ownerTab by remember { mutableIntStateOf(0) }
            var openAddSignal by remember { mutableIntStateOf(0) }
            BackHandler(enabled = ownerTab != 0) {
                ownerTab = 0
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        SkBrandTopBar(
                            title = strings.appTitle,
                            subtitle = strings.ownerLogin,
                            language = settings.language,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onLogout = viewModel::logout,
                            strings = strings
                        )
                    },
                    bottomBar = {
                        if (!useRail) {
                            Column {
                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp
                                ) {
                                    val navColors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    NavigationBarItem(
                                        selected = ownerTab == 0,
                                        onClick = { ownerTab = 0 },
                                        colors = navColors,
                                        icon = {
                                            Icon(
                                                if (ownerTab == 0) Icons.Filled.Dashboard else Icons.Outlined.Dashboard,
                                                contentDescription = strings.dashboard
                                            )
                                        },
                                        label = { Text(strings.dashboard) }
                                    )
                                    NavigationBarItem(
                                        selected = ownerTab == 1,
                                        onClick = { ownerTab = 1 },
                                        colors = navColors,
                                        icon = {
                                            Icon(
                                                if (ownerTab == 1) Icons.Filled.Groups else Icons.Outlined.Groups,
                                                contentDescription = strings.staffTab
                                            )
                                        },
                                        label = { Text(strings.staffTab) }
                                    )
                                    NavigationBarItem(
                                        selected = ownerTab == 2,
                                        onClick = { ownerTab = 2 },
                                        colors = navColors,
                                        icon = {
                                            Icon(
                                                if (ownerTab == 2) Icons.Filled.Assessment else Icons.Outlined.Assessment,
                                                contentDescription = strings.reportsTab
                                            )
                                        },
                                        label = { Text(strings.reportsTab) }
                                    )
                                    NavigationBarItem(
                                        selected = ownerTab == 3,
                                        onClick = { ownerTab = 3 },
                                        colors = navColors,
                                        icon = {
                                            Icon(
                                                if (ownerTab == 3) Icons.Filled.Settings else Icons.Outlined.Settings,
                                                contentDescription = strings.settingsTab
                                            )
                                        },
                                        label = { Text(strings.settingsTab) }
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
                            NavigationRail {
                                NavigationRailItem(
                                    selected = ownerTab == 0,
                                    onClick = { ownerTab = 0 },
                                    icon = { Icon(Icons.Default.Dashboard, contentDescription = strings.dashboard) },
                                    label = { Text(strings.dashboard) }
                                )
                                NavigationRailItem(
                                    selected = ownerTab == 1,
                                    onClick = { ownerTab = 1 },
                                    icon = { Icon(Icons.Default.Groups, contentDescription = strings.staffTab) },
                                    label = { Text(strings.staffTab) }
                                )
                                NavigationRailItem(
                                    selected = ownerTab == 2,
                                    onClick = { ownerTab = 2 },
                                    icon = { Icon(Icons.Default.Assessment, contentDescription = strings.reportsTab) },
                                    label = { Text(strings.reportsTab) }
                                )
                                NavigationRailItem(
                                    selected = ownerTab == 3,
                                    onClick = { ownerTab = 3 },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = strings.settingsTab) },
                                    label = { Text(strings.settingsTab) }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                                when (ownerTab) {
                                    0 -> OwnerDashboardScreen(
                                        stats = dashboardStats,
                                        settings = settings,
                                        activeStaff = activeStaff,
                                        allAttendance = allAttendance,
                                        syncInProgress = syncInProgress,
                                        strings = strings,
                                        onSyncNow = viewModel::syncNow,
                                        onQuickAddStaff = {
                                            ownerTab = 1
                                            openAddSignal++
                                        },
                                        onOpenStaffTab = { ownerTab = 1 },
                                        onOpenReportsTab = { ownerTab = 2 },
                                        onMarkStaffStatus = { empId, status, date ->
                                            viewModel.markOwnerAttendanceOverride(empId, status, date)
                                        },
                                        onSetStaffOvertime = { empId, otMins, date ->
                                            viewModel.setOwnerOvertimeMinutes(empId, otMins, date)
                                        }
                                    )
                                    1 -> StaffManagementScreen(
                                        staffList = allStaff,
                                        settings = settings,
                                        strings = strings,
                                        openAddSignal = openAddSignal,
                                        onSaveStaff = viewModel::addOrUpdateStaff,
                                        onRegisterFace = viewModel::registerStaffFace,
                                        onToggleActive = viewModel::toggleStaffActive
                                    )
                                    2 -> ReportsAndAuditScreen(
                                        staffList = allStaff,
                                        allAttendance = allAttendance,
                                        allLeaves = allLeaves,
                                        auditLogs = recentAuditLogs,
                                        strings = strings,
                                        onApproveRejectLeave = viewModel::updateLeaveApproval
                                    )
                                    3 -> OwnerSettingsScreen(
                                        settings = settings,
                                        strings = strings,
                                        syncInProgress = syncInProgress,
                                        userEmail = googleEmail,
                                        onSignOutGoogle = onSignOutGoogle,
                                        onSaveSheets = viewModel::saveSheetsSettings,
                                        onSyncNow = viewModel::syncNow,
                                        onPullFromSheets = viewModel::pullFromSheets,
                                        onCaptureCurrentGps = viewModel::captureCurrentGpsForWorkplace,
                                        onSaveWorkplaceRules = viewModel::saveWorkplaceAndRules,
                                        onChangeOwnerPin = viewModel::changeOwnerPin,
                                        onExportBackupJson = viewModel::exportBackupJson,
                                        onRestoreBackupJson = viewModel::restoreBackupJson
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        "STAFF" -> {
            val currentStaff = allStaff.firstOrNull { it.empId == settings.sessionEmpId }
            LaunchedEffect(currentStaff?.isActive) {
                if (currentStaff != null && !currentStaff.isActive) {
                    viewModel.logout()
                }
            }
            val myAttendance = remember(allAttendance, settings.sessionEmpId) {
                allAttendance.filter { it.empId == settings.sessionEmpId }
            }
            val myLeaves = remember(allLeaves, settings.sessionEmpId) {
                allLeaves.filter { it.empId == settings.sessionEmpId }
            }

            Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { _ ->
                StaffHomeScreen(
                    staff = currentStaff,
                    settings = settings,
                    strings = strings,
                    myAttendance = myAttendance,
                    myLeaves = myLeaves,
                    checkFeedback = checkFeedback,
                    onToggleLanguage = viewModel::toggleLanguage,
                    onLogout = viewModel::logout,
                    onPerformAttendance = viewModel::performStaffAttendanceAction,
                    onSelfRegisterFace = viewModel::selfRegisterStaffFace,
                    onUpdateOwnProfile = viewModel::updateOwnStaffProfile,
                    onSubmitLeave = viewModel::submitStaffLeave
                )
            }
        }

        else -> {
            Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { _ ->
                LoginScreen(
                    settings = settings,
                    strings = strings,
                    activeStaff = activeStaff,
                    loginError = loginError,
                    lockRemainingSeconds = lockRemaining,
                    syncInProgress = syncInProgress,
                    googleEmail = googleEmail,
                    onSignOutGoogle = onSignOutGoogle,
                    onToggleLanguage = viewModel::toggleLanguage,
                    onSetupOwnerPin = viewModel::setupOwnerPin,
                    onLoginOwner = viewModel::loginOwner,
                    onLoginStaff = viewModel::loginStaff,
                    onConnectCompanySheet = { payload -> viewModel.connectViaCompanyPayload(payload) },
                    onRefreshStaffList = { viewModel.refreshStaffFromSheets(silent = false) },
                    onClearError = viewModel::clearLoginError
                )
            }
        }
    }
}
