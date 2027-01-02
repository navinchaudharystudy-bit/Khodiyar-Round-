package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.local.KhodiyarDatabase
import com.example.data.preferences.UserSessionPreferences
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.remote.GeminiLionBiometricAnalyzer
import com.example.data.remote.GeminiWildlifeAnalyzer
import com.example.data.repository.ForestRepository
import com.example.data.repository.LionRepository
import com.example.data.sync.NetworkMonitor
import com.example.ui.ai.NavinAiLogo
import com.example.ui.ai.NavinAiUnifiedHub
import com.example.ui.auth.AuthLoginScreen
import com.example.ui.auth.RoleSetupScreen
import com.example.ui.auth.performSignOut
import com.example.ui.components.CollapsibleScrollHeaderLayout
import com.example.ui.diary.DailyDiaryScreen
import com.example.ui.home.HomeDashboardScreen
import com.example.ui.map.PatrolAutoResumeDialog
import com.example.data.model.AccessLevel
import com.example.data.model.RbacPolicy
import com.example.data.model.SUPER_ADMIN_DISPLAY_NAME
import com.example.data.model.UserAccessRecord
import com.example.data.repository.RolePasswordRepository
import com.example.data.repository.UserAccessRepository
import com.example.ui.more.ManualRoleSelectionScreen
import com.example.ui.more.MoreHubScreen
import com.example.ui.more.MoreModule
import com.example.ui.more.PendingVerificationScreen
import com.example.ui.sos.SosEmergencyScreen
import com.example.ui.staff.StaffAttendanceScreen
import com.example.ui.theme.ForestDeepGreen
import com.example.ui.theme.ForestLeafGreen
import com.example.ui.theme.GirnarLionAmber
import com.example.ui.theme.GirnarLionGoldSoft
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderEnglishText
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeaderSosRed
import com.example.ui.theme.HeroPillGoldBg
import com.example.ui.theme.KhodiyarForestTheme
import com.example.ui.theme.NotoSansGujaratiFontFamily
import com.example.ui.theme.OfficialCharcoalGreen
import com.example.ui.theme.OfficialDeepForestGreen
import com.example.ui.theme.OfficialEmergencyRed
import com.example.ui.theme.OfficialNaturalGold
import com.example.ui.theme.OfficialNaturalGreen
import com.example.ui.theme.OfficialWarmIvory
import com.example.ui.theme.SosEmergencyRed
import com.example.ui.wildlife.WildlifeMonitoringScreen
import com.example.viewmodel.ForestFieldViewModel
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("હોમ", Icons.Filled.Home, Icons.Outlined.Home),
    ATTENDANCE("હાજરી", Icons.Filled.HowToReg, Icons.Outlined.HowToReg),
    NAVIN_AI("Navin AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    CAMERA("કેમેરો", Icons.Filled.PhotoCamera, Icons.Outlined.PhotoCamera),
    MORE("વધુ", Icons.Filled.GridView, Icons.Outlined.GridView),
    DIARY("ડાયરી", Icons.Filled.MenuBook, Icons.Outlined.MenuBook)
}

private val persistentBottomTabs = listOf(
    MainTab.HOME,
    MainTab.ATTENDANCE,
    MainTab.NAVIN_AI,
    MainTab.CAMERA,
    MainTab.MORE
)

@Composable
fun KhodiyarRoundRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { UserSessionPreferences(context.applicationContext) }
    val globalSessionOrNull by prefs.sessionFlow.collectAsStateWithLifecycle(initialValue = null)

    val firebaseAuth = remember(context) { FirebaseSafeAccess.authOrNull(context) }
    var currentUser by remember(firebaseAuth) { mutableStateOf(firebaseAuth?.currentUser) }
    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    val loadedSession = globalSessionOrNull
    KhodiyarForestTheme(darkTheme = loadedSession?.darkMode ?: false) {
        val user = currentUser
        when {
            loadedSession == null && user == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ForestDeepGreen),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = GirnarLionGoldSoft)
                }
            }
            user != null -> {
                val uid = user.uid
                key(uid) {
                    AuthenticatedFieldShell(
                        currentUserId = uid,
                        userEmail = user.email.orEmpty(),
                        userDisplayName = user.displayName.orEmpty(),
                        isLocalMode = false,
                        onSignedOut = { currentUser = null }
                    )
                }
            }
            loadedSession != null && loadedSession.localMode -> {
                key(UserSessionPreferences.LOCAL_MODE_UID) {
                    AuthenticatedFieldShell(
                        currentUserId = UserSessionPreferences.LOCAL_MODE_UID,
                        userEmail = "",
                        userDisplayName = loadedSession.displayName,
                        isLocalMode = true,
                        onSignedOut = {
                            scope.launch { prefs.clearSessionOnSignOut() }
                        }
                    )
                }
            }
            else -> {
                AuthLoginScreen(
                    savedSession = loadedSession ?: com.example.data.preferences.OfficerSession(),
                    onAuthSuccess = {
                        scope.launch {
                            prefs.setLocalMode(false)
                            com.example.data.remote.SafeFirestoreWrite.ensureUserProfileDocument(context)
                        }
                        currentUser = FirebaseSafeAccess.authOrNull(context)?.currentUser
                    },
                    onContinueLocalMode = {
                        scope.launch { prefs.enterInstantLocalMode() }
                    },
                    onPinLoginSuccess = { newPinHash, displayName, role, forceResetPin ->
                        scope.launch {
                            prefs.enterLocalModeWithSavedProfile(
                                newPinHash = newPinHash,
                                displayName = displayName,
                                role = role,
                                forceResetPin = forceResetPin
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedFieldShell(
    currentUserId: String,
    userEmail: String,
    userDisplayName: String,
    isLocalMode: Boolean,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ForestFieldViewModel = viewModel(
        key = "${currentUserId}_$isLocalMode",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val firestore = if (isLocalMode) null else FirebaseSafeAccess.firestoreOrNull(app)
                val roomDb = KhodiyarDatabase.getInstance(app)
                val prefs = UserSessionPreferences(app)
                val repo = ForestRepository(app, roomDb.forestDao(), firestore, prefs)
                val netMonitor = NetworkMonitor(app)
                val aiAnalyzer = GeminiWildlifeAnalyzer(
                    context = app,
                    prefs = prefs,
                    firestoreKeyFetcher = { repo.fetchRemoteGeminiApiKey() }
                )
                val lionRepo = LionRepository(roomDb.lionDao(), roomDb.forestDao())
                val lionAiAnalyzer = GeminiLionBiometricAnalyzer(aiAnalyzer)
                ForestFieldViewModel(
                    appContext = app,
                    repository = repo,
                    prefs = prefs,
                    networkMonitor = netMonitor,
                    wildlifeAnalyzer = aiAnalyzer,
                    currentUserId = currentUserId,
                    isLocalMode = isLocalMode,
                    lionRepository = lionRepo,
                    lionBiometricAnalyzer = lionAiAnalyzer
                )
            }
        }
    )

    val session by viewModel.session.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val lastSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncProgress by viewModel.syncProgress.collectAsStateWithLifecycle()
    val realtimeSyncActive by viewModel.realtimeSyncActive.collectAsStateWithLifecycle()
    val cloudStaffCount by viewModel.cloudStaffCount.collectAsStateWithLifecycle()
    val realtimeSyncError by viewModel.realtimeSyncError.collectAsStateWithLifecycle()
    val employees by viewModel.employees.collectAsStateWithLifecycle()
    val attendance by viewModel.attendance.collectAsStateWithLifecycle()
    val diaries by viewModel.diaries.collectAsStateWithLifecycle()
    val digitalDiaries by viewModel.digitalDiaries.collectAsStateWithLifecycle()
    val patrols by viewModel.patrols.collectAsStateWithLifecycle()
    val wildlife by viewModel.wildlife.collectAsStateWithLifecycle()
    val floraProfiles by viewModel.floraProfiles.collectAsStateWithLifecycle()
    val floraPhotos by viewModel.floraPhotos.collectAsStateWithLifecycle()
    val floraObservations by viewModel.floraObservations.collectAsStateWithLifecycle()
    val isFloraResearchLoading by viewModel.isFloraResearchLoading.collectAsStateWithLifecycle()
    val floraResearchError by viewModel.floraResearchError.collectAsStateWithLifecycle()
    val waterPoints by viewModel.waterPoints.collectAsStateWithLifecycle()
    val waterInspections by viewModel.waterInspections.collectAsStateWithLifecycle()
    val nakaRecords by viewModel.nakaRecords.collectAsStateWithLifecycle()
    val incidents by viewModel.incidents.collectAsStateWithLifecycle()
    val sosAlerts by viewModel.sosAlerts.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val vaultFolders by viewModel.vaultFolders.collectAsStateWithLifecycle()
    val mapFolders by viewModel.mapFolders.collectAsStateWithLifecycle()
    val mapLayers by viewModel.mapLayers.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val beatBoundaries by viewModel.beatBoundaries.collectAsStateWithLifecycle()
    val lionProfiles by viewModel.lionProfiles.collectAsStateWithLifecycle()
    val lionSightings by viewModel.lionSightings.collectAsStateWithLifecycle()
    val lionPendingAiQueue by viewModel.lionPendingAiQueue.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val navinAiMessages by viewModel.navinAiMessages.collectAsStateWithLifecycle()
    val isNavinAiSending by viewModel.isNavinAiSending.collectAsStateWithLifecycle()
    val activePatrol by viewModel.activePatrol.collectAsStateWithLifecycle()
    val pendingResumePatrol by viewModel.pendingResumePatrol.collectAsStateWithLifecycle()
    val activeSosCount = remember(sosAlerts) { sosAlerts.count { it.status != "RESOLVED" } }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.snackbarMessage.collect { msg ->
            val duration = if (msg.contains("[") || msg.contains("નિષ્ફળ") || msg.length > 70) {
                SnackbarDuration.Long
            } else {
                SnackbarDuration.Short
            }
            snackbarHostState.showSnackbar(msg, duration = duration)
        }
    }

    fun handleSignOut() {
        if (isLocalMode) {
            scope.launch {
                viewModel.clearSessionBeforeSignOut()
                onSignedOut()
            }
        } else {
            performSignOut(
                credentialManager = credentialManager,
                scope = scope,
                onBeforeSignOut = { viewModel.clearSessionBeforeSignOut() },
                onSignOutComplete = onSignedOut
            )
        }
    }

    val sessionPrefs = remember(context) { UserSessionPreferences(context.applicationContext) }
    val accessRepo = remember(context, sessionPrefs) { UserAccessRepository(context.applicationContext, sessionPrefs) }
    val rolePasswordRepo = remember(context) { RolePasswordRepository(context.applicationContext) }
    val isSuperAdminEmail = remember(userEmail) { RbacPolicy.isSuperAdminEmail(userEmail) }
    var myAccessRecord by remember(currentUserId) { mutableStateOf<UserAccessRecord?>(null) }
    var isSubmittingAccess by remember { mutableStateOf(false) }
    var isRefreshingAccess by remember { mutableStateOf(false) }
    var showChangeRoleOverride by remember { mutableStateOf(false) }
    var allAccessUsers by remember { mutableStateOf<List<UserAccessRecord>>(emptyList()) }
    var dynamicRoleConfig by remember(rolePasswordRepo) {
        mutableStateOf(rolePasswordRepo.loadCachedRoleConfig())
    }

    // Keep SHA-256 role password hashes synced in real time across devices
    LaunchedEffect(currentUserId, isLocalMode) {
        if (!isLocalMode) {
            rolePasswordRepo.observeHashes().collect { /* cached inside repository */ }
        }
    }

    // Keep dynamic sub-role options & હોદો dropdown synced in real time from Firestore
    LaunchedEffect(currentUserId, isLocalMode) {
        if (!isLocalMode) {
            rolePasswordRepo.observeRoleConfig().collect { cfg ->
                dynamicRoleConfig = cfg
            }
        }
    }

    val effectiveAccessLevel = remember(userEmail, session.accessLevel, session.verificationStatus, session.role, isLocalMode, myAccessRecord) {
        val localApprovedLevel = if (
            session.verificationStatus == UserAccessRecord.STATUS_APPROVED &&
            session.accessLevel.isNotBlank() &&
            AccessLevel.fromWireKey(session.accessLevel) != AccessLevel.PENDING
        ) {
            session.accessLevel
        } else null
        val cloudLevel = when {
            myAccessRecord?.isRemovedOrBlocked == true && !isSuperAdminEmail -> AccessLevel.PENDING.wireKey
            myAccessRecord?.verificationStatus == UserAccessRecord.STATUS_APPROVED -> myAccessRecord?.accessLevel?.wireKey
            localApprovedLevel != null -> localApprovedLevel
            else -> session.accessLevel
        }
        val cloudStatus = when {
            myAccessRecord?.isRemovedOrBlocked == true && !isSuperAdminEmail -> myAccessRecord?.verificationStatus ?: UserAccessRecord.STATUS_REMOVED
            myAccessRecord?.verificationStatus == UserAccessRecord.STATUS_APPROVED -> UserAccessRecord.STATUS_APPROVED
            myAccessRecord?.verificationStatus == UserAccessRecord.STATUS_REJECTED -> UserAccessRecord.STATUS_REJECTED
            localApprovedLevel != null -> UserAccessRecord.STATUS_APPROVED
            else -> myAccessRecord?.verificationStatus ?: session.verificationStatus
        }
        RbacPolicy.resolveEffectiveLevel(
            email = userEmail,
            storedAccessLevel = cloudLevel,
            verificationStatus = cloudStatus,
            legacyRole = session.role,
            isLocalMode = isLocalMode
        )
    }

    // Seed default SHA-256 role password hashes in Firestore when Super Admin logs in
    LaunchedEffect(effectiveAccessLevel, isLocalMode) {
        if (!isLocalMode && effectiveAccessLevel == AccessLevel.SUPER_ADMIN) {
            rolePasswordRepo.seedDefaultsIfMissing(AccessLevel.SUPER_ADMIN)
        }
    }

    // Listen to current user's approval record in real time (auto-logout immediately if removed/blocked)
    LaunchedEffect(currentUserId, isLocalMode) {
        if (!isLocalMode && currentUserId.isNotBlank()) {
            accessRepo.observeMyAccessRecord(currentUserId).collect { rec ->
                if (rec != null) {
                    myAccessRecord = rec
                    if (rec.isRemovedOrBlocked && !isSuperAdminEmail) {
                        sessionPrefs.updateAccessStatus(AccessLevel.PENDING, rec.verificationStatus)
                        viewModel.showMessage("તમારું એકાઉન્ટ સુપર એડમિન દ્વારા દૂર / બ્લોક કરવામાં આવ્યું છે.")
                        handleSignOut()
                    } else if (rec.verificationStatus == UserAccessRecord.STATUS_APPROVED) {
                        sessionPrefs.updateAccessStatus(rec.accessLevel, rec.verificationStatus)
                    } else if (rec.verificationStatus == UserAccessRecord.STATUS_REJECTED && !isSuperAdminEmail) {
                        sessionPrefs.updateAccessStatus(AccessLevel.PENDING, rec.verificationStatus)
                    }
                }
            }
        }
    }

    // Listen to all access requests for Super Admin User Management panel
    LaunchedEffect(effectiveAccessLevel, isLocalMode) {
        if (effectiveAccessLevel == AccessLevel.SUPER_ADMIN && !isLocalMode) {
            accessRepo.observeAllAccessRecords().collect { list ->
                allAccessUsers = list
                accessRepo.cacheAccessList(list)
            }
        }
    }

    // Force manual ordered role selection WITH mandatory PIN verification (NO auto-select)
    if (!session.roleConfigured || showChangeRoleOverride) {
        ManualRoleSelectionScreen(
            email = userEmail,
            initialDisplayName = session.displayName.ifBlank { userDisplayName },
            initialMobile = session.mobileNumber,
            initialBeat = session.assignedBeat,
            isSubmitting = isSubmittingAccess,
            roleConfig = dynamicRoleConfig,
            onVerifyRolePin = { role, pin -> rolePasswordRepo.verifyPin(role, pin) },
            onVerifySubOptionPin = { parent, optionId, pin ->
                rolePasswordRepo.verifySubOptionPin(parent, optionId, pin)
            },
            onSubmitRequest = { name, mobile, beat, chosenLevel ->
                isSubmittingAccess = true
                scope.launch {
                    val lockedName = if (chosenLevel == AccessLevel.SUPER_ADMIN) SUPER_ADMIN_DISPLAY_NAME else name
                    val mappedRole = RbacPolicy.mapAccessLevelToUserRole(chosenLevel, beat)
                    val targetLevel = chosenLevel
                    val targetStatus = UserAccessRecord.STATUS_APPROVED
                    val rec = UserAccessRecord(
                        uid = currentUserId,
                        email = userEmail,
                        displayName = lockedName,
                        requestedRole = chosenLevel,
                        accessLevel = targetLevel,
                        verificationStatus = targetStatus,
                        mobileNumber = mobile,
                        assignedBeat = beat,
                        designation = mappedRole.gujaratiTitle,
                        lastLoginAtMillis = System.currentTimeMillis(),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    // Persist access profile locally first (PIN already verified!)
                    sessionPrefs.saveAccessProfile(
                        email = userEmail,
                        displayName = lockedName,
                        role = mappedRole,
                        assignedBeat = beat,
                        mobileNumber = mobile,
                        requestedLevel = chosenLevel,
                        accessLevel = targetLevel,
                        verificationStatus = targetStatus
                    )
                    // Update Firestore access queue safely without blocking PIN-verified login
                    runCatching { accessRepo.submitAccessRequest(rec) }
                    myAccessRecord = rec.copy(
                        accessLevel = targetLevel,
                        verificationStatus = targetStatus
                    )
                    viewModel.saveOfficerProfile(
                        displayName = lockedName,
                        role = mappedRole,
                        assignedBeat = beat,
                        mobileNumber = mobile,
                        foresterPhone = session.foresterPhone,
                        rfoPhone = session.rfoPhone
                    )
                    showChangeRoleOverride = false
                    isSubmittingAccess = false
                }
            },
            onSignOut = {
                showChangeRoleOverride = false
                handleSignOut()
            }
        )
        return
    }

    if (!session.roleConfigured) {
        RoleSetupScreen(
            initialEmail = userEmail,
            initialDisplayName = userDisplayName,
            isLocalMode = isLocalMode,
            currentSession = session,
            savedEmployees = employees,
            onSaveRolePin = { isForester, pin -> viewModel.saveRolePin(isForester, pin) },
            onSaveProfile = { name, role, beat, mobile, foresterPh, rfoPh ->
                viewModel.saveOfficerProfile(name, role, beat, mobile, foresterPh, rfoPh)
            },
            onSignOut = { handleSignOut() }
        )
        return
    }

    // Strict zero-data lock screen for unverified / pending / rejected Gmail users
    if (!isLocalMode && effectiveAccessLevel == AccessLevel.PENDING) {
        val requestedLvl = myAccessRecord?.requestedRole
            ?: AccessLevel.fromWireKey(session.requestedAccessLevel).takeIf { it != AccessLevel.PENDING }
            ?: AccessLevel.STAFF
        val currentStatus = myAccessRecord?.verificationStatus
            ?: session.verificationStatus.ifBlank { UserAccessRecord.STATUS_PENDING }
        PendingVerificationScreen(
            email = userEmail,
            displayName = session.displayName.ifBlank { userDisplayName },
            requestedRole = requestedLvl,
            verificationStatus = currentStatus,
            remarks = myAccessRecord?.remarks.orEmpty(),
            isRefreshing = isRefreshingAccess,
            onRefreshStatus = {
                isRefreshingAccess = true
                scope.launch {
                    val fresh = accessRepo.fetchAccessRecord(currentUserId)
                    if (fresh != null) {
                        myAccessRecord = fresh
                        sessionPrefs.updateAccessStatus(
                            if (fresh.verificationStatus == UserAccessRecord.STATUS_APPROVED) fresh.accessLevel else AccessLevel.PENDING,
                            fresh.verificationStatus
                        )
                        if (fresh.verificationStatus == UserAccessRecord.STATUS_APPROVED) {
                            viewModel.showMessage("અભિનંદન! તમારું ખાતું મંજૂર થયું છે.")
                        } else {
                            viewModel.showMessage("હજી સુપર એડમિનની મંજૂરી બાકી છે.")
                        }
                    } else {
                        viewModel.showMessage("હજી સુપર એડમિનની મંજૂરી બાકી છે.")
                    }
                    isRefreshingAccess = false
                }
            },
            onChangeRoleRequest = { showChangeRoleOverride = true },
            onSignOut = { handleSignOut() }
        )
        return
    }

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var showSosOverlay by remember { mutableStateOf(false) }
    var showPbrOverlay by remember { mutableStateOf(false) }
    var showLionIdOverlay by remember { mutableStateOf(false) }
    var showStaffGpsOverlay by remember { mutableStateOf(false) }
    var smartGpsInitialTab by remember { mutableStateOf(com.example.ui.smartgps.SmartGpsTab.LIVE_3D_MAP) }
    var showHierarchyOverlay by remember { mutableStateOf(false) }
    var showStaffTreeOverlay by remember { mutableStateOf(false) }
    var showSmartMeasureOverlay by remember { mutableStateOf(false) }
    var showGpsCameraOverlay by remember { mutableStateOf(false) }
    var showDigitalFootprintOverlay by remember { mutableStateOf(false) }
    var showRegistersOverlay by remember { mutableStateOf(false) }
    var activeMoreModule by remember { mutableStateOf<MoreModule?>(null) }

    fun switchToMainTab(tab: MainTab) {
        if (tab == MainTab.CAMERA) {
            // Open existing full-screen GPS & Watermark Camera without replacing currentTab
            // so pressing BACK inside the camera returns cleanly to the previously active tab.
            showSosOverlay = false
            showPbrOverlay = false
            showLionIdOverlay = false
            showStaffGpsOverlay = false
            showHierarchyOverlay = false
            showStaffTreeOverlay = false
            showSmartMeasureOverlay = false
            showDigitalFootprintOverlay = false
            showRegistersOverlay = false
            showGpsCameraOverlay = true
            return
        }
        showSosOverlay = false
        showPbrOverlay = false
        showLionIdOverlay = false
        showStaffGpsOverlay = false
        showHierarchyOverlay = false
        showStaffTreeOverlay = false
        showSmartMeasureOverlay = false
        showGpsCameraOverlay = false
        showDigitalFootprintOverlay = false
        showRegistersOverlay = false
        activeMoreModule = null
        currentTab = tab
    }

    when {
        showSosOverlay -> BackHandler { showSosOverlay = false }
        showPbrOverlay -> BackHandler { showPbrOverlay = false }
        showLionIdOverlay -> BackHandler { showLionIdOverlay = false }
        showStaffGpsOverlay -> BackHandler { showStaffGpsOverlay = false }
        showHierarchyOverlay -> BackHandler { showHierarchyOverlay = false }
        showStaffTreeOverlay -> BackHandler { showStaffTreeOverlay = false }
        showSmartMeasureOverlay -> BackHandler { showSmartMeasureOverlay = false }
        showGpsCameraOverlay -> BackHandler { showGpsCameraOverlay = false }
        showDigitalFootprintOverlay -> BackHandler { showDigitalFootprintOverlay = false }
        showRegistersOverlay -> BackHandler { showRegistersOverlay = false }
        currentTab == MainTab.MORE && activeMoreModule != null -> BackHandler { activeMoreModule = null }
        currentTab != MainTab.HOME -> BackHandler { switchToMainTab(MainTab.HOME) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        val screenResetKey = remember(
            currentTab,
            activeMoreModule,
            showPbrOverlay,
            showLionIdOverlay,
            showStaffGpsOverlay,
            showHierarchyOverlay,
            showStaffTreeOverlay
        ) {
            listOf(
                currentTab.name,
                activeMoreModule?.name.orEmpty(),
                showPbrOverlay,
                showLionIdOverlay,
                showStaffGpsOverlay,
                showHierarchyOverlay,
                showStaffTreeOverlay
            )
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
            ),
            topBar = {},
            bottomBar = {
                if (!useNavigationRail && !showSosOverlay && !showGpsCameraOverlay && !showStaffGpsOverlay && !showDigitalFootprintOverlay && !showRegistersOverlay) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = Color(0xFFE6EAE2)
                        )
                        NavigationBar(
                            containerColor = Color.White,
                            tonalElevation = 0.dp,
                            windowInsets = NavigationBarDefaults.windowInsets
                        ) {
                            persistentBottomTabs.forEach { tab ->
                                val selected = if (tab == MainTab.CAMERA) {
                                    showGpsCameraOverlay
                                } else {
                                    !showGpsCameraOverlay && currentTab == tab
                                }
                                val isCenterAi = tab == MainTab.NAVIN_AI
                                val tabLabel = tab.label
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { switchToMainTab(tab) },
                                    icon = {
                                        if (isCenterAi) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(
                                                        if (selected) Color(0xFFE8F0E5) else Color.Transparent
                                                    )
                                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                NavinAiLogo(
                                                    size = 24.dp,
                                                    primaryColor = Color(0xFF00441B),
                                                    contentDescription = tabLabel
                                                )
                                            }
                                        } else {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tabLabel
                                                )
                                                if (selected && tab == MainTab.ATTENDANCE) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(5.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFFB58D31))
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = tabLabel,
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected || isCenterAi) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = if (isCenterAi) {
                                        NavigationBarItemDefaults.colors(
                                            indicatorColor = Color.Transparent,
                                            selectedTextColor = Color(0xFF00441B),
                                            unselectedTextColor = Color(0xFF00441B).copy(alpha = 0.85f)
                                        )
                                    } else {
                                        NavigationBarItemDefaults.colors(
                                            selectedIconColor = Color(0xFF00441B),
                                            selectedTextColor = Color(0xFF00441B),
                                            indicatorColor = Color(0xFFE8F0E5),
                                            unselectedIconColor = OfficialCharcoalGreen.copy(alpha = 0.72f),
                                            unselectedTextColor = OfficialCharcoalGreen.copy(alpha = 0.78f)
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Status bar safe area background strip so clock/battery never collide with scrolled cards
                if (!showGpsCameraOverlay && !showStaffGpsOverlay && !showDigitalFootprintOverlay && !showRegistersOverlay) {
                    val hasTopOverlay = showSosOverlay || showPbrOverlay || showLionIdOverlay ||
                        showHierarchyOverlay || showStaffTreeOverlay || showSmartMeasureOverlay
                    val useVanSamparkStatusBar = currentTab == MainTab.MORE &&
                        (activeMoreModule == MoreModule.VAN_SAMPARK ||
                            activeMoreModule == MoreModule.REPORTS_EXPORT) && !hasTopOverlay
                    val useLightForestStatusBar = (currentTab == MainTab.NAVIN_AI ||
                        (currentTab == MainTab.MORE &&
                            (activeMoreModule == MoreModule.TASK_MANAGEMENT ||
                                activeMoreModule == MoreModule.NIGHT_DUTY_EAGLE ||
                                activeMoreModule == MoreModule.INCIDENT_POR))) && !hasTopOverlay
                    val statusBarColor = when {
                        useVanSamparkStatusBar -> Color(0xFF143627)
                        useLightForestStatusBar -> Color(0xFF3E7A5D)
                        else -> HeaderDeepGreen
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(statusBarColor)
                            .windowInsetsTopHeight(WindowInsets.statusBars)
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                if (useNavigationRail && !showSosOverlay && !showGpsCameraOverlay && !showStaffGpsOverlay && !showDigitalFootprintOverlay && !showRegistersOverlay) {
                    NavigationRail(containerColor = Color.White) {
                        persistentBottomTabs.forEach { tab ->
                            val selected = if (tab == MainTab.CAMERA) {
                                showGpsCameraOverlay
                            } else {
                                !showGpsCameraOverlay && currentTab == tab
                            }
                            val isCenterAi = tab == MainTab.NAVIN_AI
                            val tabLabel = tab.label
                            NavigationRailItem(
                                selected = selected,
                                onClick = { switchToMainTab(tab) },
                                icon = {
                                    if (isCenterAi) {
                                        NavinAiLogo(
                                            size = 28.dp,
                                            contentDescription = tabLabel
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tabLabel
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tabLabel,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isCenterAi || selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color(0xFF3E7A5D),
                                    selectedTextColor = Color(0xFF3E7A5D),
                                    indicatorColor = Color(0xFF3E7A5D).copy(alpha = 0.12f),
                                    unselectedIconColor = OfficialCharcoalGreen.copy(alpha = 0.65f),
                                    unselectedTextColor = OfficialCharcoalGreen.copy(alpha = 0.72f)
                                ),
                                modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                val mainContentBox: @Composable () -> Unit = {
                val activeEagleAlarm by com.example.service.EagleCallAudioPlayer.activeAlarm.collectAsStateWithLifecycle()
                val activeNightDutyAlarm by com.example.service.NightDutyAudioPlayer.activeAlarm.collectAsStateWithLifecycle()
                val vanSamparkUnread by remember(currentUserId) {
                    com.example.data.vansampark.VanSamparkRepository.observeTotalUnread(context, currentUserId)
                }.collectAsStateWithLifecycle(initialValue = 0)
                val incomingVsCall by remember(currentUserId) {
                    com.example.data.vansampark.VanSamparkRepository.observeIncomingCalls(context, currentUserId)
                }.collectAsStateWithLifecycle(initialValue = null)
                var activeVsCall by remember { mutableStateOf<com.example.data.vansampark.VanSamparkCall?>(null) }
                val liveVsCall by remember(activeVsCall?.id) {
                    val cid = activeVsCall?.id.orEmpty()
                    if (cid.isNotBlank()) com.example.data.vansampark.VanSamparkRepository.observeCall(context, cid)
                    else kotlinx.coroutines.flow.flowOf(null)
                }.collectAsStateWithLifecycle(initialValue = activeVsCall)

                LaunchedEffect(liveVsCall?.status) {
                    if (liveVsCall?.status == com.example.data.vansampark.VanSamparkCall.STATUS_ENDED) {
                        activeVsCall = null
                    }
                }
                val displayedCall = liveVsCall ?: activeVsCall ?: incomingVsCall
                val vsScope = rememberCoroutineScope()
                var showEagleSummaryFromAlarm by remember { mutableStateOf(false) }

                displayedCall?.let { call ->
                    com.example.ui.vansampark.ActiveVanSamparkCallOverlay(
                        call = call,
                        currentUid = currentUserId,
                        onAccept = {
                            activeVsCall = call.copy(status = com.example.data.vansampark.VanSamparkCall.STATUS_ACCEPTED)
                            vsScope.launch {
                                com.example.data.vansampark.VanSamparkRepository.updateCallStatus(
                                    context, call.id, com.example.data.vansampark.VanSamparkCall.STATUS_ACCEPTED
                                )
                            }
                        },
                        onEnd = {
                            activeVsCall = null
                            vsScope.launch {
                                com.example.data.vansampark.VanSamparkRepository.updateCallStatus(
                                    context, call.id, com.example.data.vansampark.VanSamparkCall.STATUS_ENDED
                                )
                            }
                        },
                        onShowMessage = { viewModel.showMessage(it) }
                    )
                }

                activeNightDutyAlarm?.let { ndAlarm ->
                    com.example.ui.tasks.ActiveNightDutyAlarmDialog(
                        alarm = ndAlarm,
                        onDismiss = {
                            com.example.service.NightDutyAlarmScheduler.dismissActive(context)
                        }
                    )
                }

                activeEagleAlarm?.let { alarm ->
                    com.example.ui.eaglecall.ActiveEagleCallAlarmDialog(
                        alarm = alarm,
                        onSnooze = {
                            com.example.service.EagleCallAlarmScheduler.scheduleSnooze(
                                context = context,
                                snoozeMinutes = alarm.snoozeMinutes,
                                ringEnabled = true,
                                timeLabel = alarm.reminderTimeLabel
                            )
                            viewModel.showMessage("ઇગલ કોલ રિમાઈન્ડર ${alarm.snoozeMinutes} મિનિટ માટે સ્નૂઝ થયું.")
                        },
                        onOpenSummary = {
                            com.example.service.EagleCallAlarmScheduler.dismissActive(context)
                            showEagleSummaryFromAlarm = true
                        },
                        onDismiss = {
                            com.example.service.EagleCallAlarmScheduler.dismissActive(context)
                        }
                    )
                }

                if (showEagleSummaryFromAlarm) {
                    com.example.ui.eaglecall.EagleCallLiveSummaryDialog(
                        attendance = attendance,
                        onDismiss = { showEagleSummaryFromAlarm = false },
                        onShowMessage = { viewModel.showMessage(it) }
                    )
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (showSosOverlay) {
                        SosEmergencyScreen(
                            session = session,
                            isOnline = isOnline,
                            sosAlerts = sosAlerts,
                            onClose = { showSosOverlay = false },
                            onUpdateEmergencyContacts = { foresterPh, rfoPh, controlPh ->
                                viewModel.updateEmergencyContacts(foresterPh, rfoPh, controlPh)
                            },
                            onCreateOrUpdateSos = { viewModel.createOrUpdateSos(it) },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    } else if (showPbrOverlay) {
                        CollapsibleScrollHeaderLayout(
                            resetKey = "pbr_overlay",
                            modifier = Modifier.fillMaxSize(),
                            header = {
                                Surface(
                                    color = ForestDeepGreen,
                                    tonalElevation = 2.dp
                                ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { showPbrOverlay = false }) {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowBack,
                                            contentDescription = "પાછા જાઓ",
                                            tint = Color.White
                                        )
                                    }
                                    Text(
                                        text = "જૈવવિવિધતા (PBR) રજીસ્ટર",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                            },
                            content = {
                            WildlifeMonitoringScreen(
                                session = session,
                                sightings = wildlife,
                                beatBoundaries = beatBoundaries,
                                aiState = aiState,
                                onSaveSighting = { viewModel.saveWildlife(it) },
                                onToggleVerify = { item, verified -> viewModel.toggleWildlifeVerification(item, verified) },
                                onDeleteSighting = { viewModel.deleteWildlife(it) },
                                onAnalyzePhoto = { bmp, note, catHint ->
                                    viewModel.analyzeWildlifePhoto(bmp, note, catHint)
                                },
                                onIdentifySpecies = { bmp, catHint, note ->
                                    viewModel.identifyBiodiversitySpecies(bmp, catHint, note)
                                },
                                onSaveGeminiApiKey = { viewModel.saveGeminiApiKey(it) },
                                onResetAi = { viewModel.resetAiState() },
                                onShowMessage = { viewModel.showMessage(it) },
                                floraProfiles = floraProfiles,
                                floraPhotos = floraPhotos,
                                floraObservations = floraObservations,
                                isFloraResearchLoading = isFloraResearchLoading,
                                floraResearchError = floraResearchError,
                                onEnsureFloraProfile = { viewModel.ensureFloraProfileForSighting(it) },
                                onRunFloraDeepResearch = { viewModel.runFloraDeepResearch(it) },
                                onVerifyFloraProfile = { p, v -> viewModel.verifyFloraProfile(p, v) },
                                onAddFloraPhoto = { viewModel.addFloraPhoto(it) },
                                onDeleteFloraPhoto = { viewModel.deleteFloraPhoto(it) },
                                onAddFloraObservation = { viewModel.addFloraObservation(it) },
                                onDeleteFloraObservation = { viewModel.deleteFloraObservation(it) },
                                onClearFloraResearchError = { viewModel.clearFloraResearchError() },
                                onAddToDailyDiary = { date, beat, wildlifeObs, otherNotes, photoPath ->
                                    viewModel.addManualNoteToDailyDiary(
                                        date = date,
                                        beat = beat,
                                        wildlifeObservation = wildlifeObs,
                                        otherNotes = otherNotes,
                                        photoPath = photoPath
                                    )
                                },
                                accessLevel = effectiveAccessLevel
                            )
                            }
                        )
                    } else if (showLionIdOverlay) {
                        CollapsibleScrollHeaderLayout(
                            resetKey = "lion_overlay",
                            modifier = Modifier.fillMaxSize(),
                            header = {
                                Surface(
                                    color = ForestDeepGreen,
                                    tonalElevation = 2.dp
                                ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { showLionIdOverlay = false }) {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowBack,
                                            contentDescription = "પાછા જાઓ",
                                            tint = Color.White
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "સિંહ અવલોકન અને ID",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "વ્યક્તિગત બાયોમેટ્રિક ઓળખ અને દર્શન રજીસ્ટર",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GirnarLionGoldSoft
                                        )
                                    }
                                }
                            }
                            },
                            content = {
                            com.example.ui.lion.LionBiometricHomeScreen(
                                session = session,
                                isOnline = isOnline,
                                profiles = lionProfiles,
                                sightings = lionSightings,
                                pendingAiQueue = lionPendingAiQueue,
                                beatBoundaries = beatBoundaries,
                                onSaveProfile = { viewModel.saveLionProfile(it) },
                                onDeleteProfile = { viewModel.deleteLionProfile(it) },
                                onLogConfirmedSighting = { sighting, name ->
                                    viewModel.logConfirmedLionSighting(sighting, name)
                                },
                                onAnalyzeLionPhoto = { bmp, notes ->
                                    viewModel.analyzeLionPhotoWithAi(bmp, notes)
                                },
                                onEnqueuePendingAi = { viewModel.enqueuePendingLionAi(it) },
                                onMarkQueueDone = { viewModel.markPendingLionAiDone(it) },
                                onMarkQueueFailed = { item, reason -> viewModel.markPendingLionAiFailed(item, reason) },
                                onRemoveQueueItem = { viewModel.removePendingLionAi(it) },
                                onShowMessage = { viewModel.showMessage(it) },
                                onAddToDailyDiary = { beat, wildlifeObs, otherNotes, photoPath ->
                                    viewModel.addManualNoteToDailyDiary(
                                        beat = beat,
                                        wildlifeObservation = wildlifeObs,
                                        otherNotes = otherNotes,
                                        photoPath = photoPath
                                    )
                                }
                            )
                            }
                        )
                    } else if (showStaffGpsOverlay) {
                        val isAdminGps = session.role == com.example.data.model.UserRole.OFFICER || session.role == com.example.data.model.UserRole.FORESTER || session.role.canManageAllBeats
                        val staffGpsVm: com.example.viewmodel.StaffGpsViewModel = viewModel(
                            key = "staff_gps_${currentUserId}_$isLocalMode",
                            factory = com.example.viewmodel.StaffGpsViewModel.Factory(
                                app = context.applicationContext as android.app.Application,
                                currentUserId = currentUserId,
                                staffName = session.displayName.ifBlank { userDisplayName.ifBlank { "વન સ્ટાફ" } },
                                designation = session.role.gujaratiTitle,
                                assignedBeat = session.assignedBeat.ifBlank { session.role.defaultBeat },
                                isAdminOrForester = isAdminGps
                            )
                        )
                        com.example.ui.smartgps.SmartGpsPatrolScreen(
                            staffGpsViewModel = staffGpsVm,
                            beatName = session.assignedBeat.ifBlank { session.role.defaultBeat },
                            officerName = session.displayName.ifBlank { userDisplayName.ifBlank { "N.K. Chaudhari" } },
                            activePatrol = activePatrol,
                            patrols = patrols,
                            beatBoundaries = beatBoundaries,
                            initialTab = smartGpsInitialTab,
                            onBack = { showStaffGpsOverlay = false },
                            onStartPatrol = { beat -> viewModel.startPatrol(beat) },
                            onPausePatrol = { viewModel.pausePatrol() },
                            onResumePatrol = { viewModel.resumePatrol() },
                            onEndPatrol = { notes, addToDiary -> viewModel.endAndSavePatrol(notes, addToDiary) },
                            onAddQuickObservation = { cat, note, photoPath ->
                                viewModel.addQuickPatrolObservation(cat, note, photoPath)
                            },
                            onAddRouteToDiary = { patrol ->
                                viewModel.addManualNoteToDailyDiary(
                                    date = patrol.date,
                                    beat = patrol.beat,
                                    dayWork = "પેટ્રોલિંગ રૂટ: ${String.format(java.util.Locale.US, "%.2f km", patrol.distanceKm)} (${patrol.startTime}–${patrol.endTime})",
                                    otherNotes = patrol.notes.ifBlank { "GPS પેટ્રોલિંગમાંથી જોડેલ" }
                                )
                            },
                            onOpenGpsCamera = {
                                showStaffGpsOverlay = false
                                showGpsCameraOverlay = true
                            },
                            onOpenSos = {
                                showStaffGpsOverlay = false
                                showSosOverlay = true
                            },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    } else if (showHierarchyOverlay) {
                        val isAdminHierarchy = session.role == com.example.data.model.UserRole.OFFICER ||
                            session.role == com.example.data.model.UserRole.FORESTER ||
                            session.role.canManageAllBeats
                        val hierarchyVm: com.example.viewmodel.HierarchyViewModel = viewModel(
                            key = "hierarchy_${currentUserId}_$isLocalMode",
                            factory = com.example.viewmodel.HierarchyViewModel.Factory(
                                app = context.applicationContext as android.app.Application,
                                currentUserId = currentUserId,
                                currentOfficerName = session.displayName.ifBlank { userDisplayName.ifBlank { "વનપાલશ્રી" } },
                                isAdminOrForester = isAdminHierarchy
                            )
                        )
                        com.example.ui.hierarchy.DepartmentHierarchyScreen(
                            viewModel = hierarchyVm,
                            onBack = { showHierarchyOverlay = false },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    } else if (showStaffTreeOverlay) {
                        val isAdminStaffTree = session.role == com.example.data.model.UserRole.OFFICER ||
                            session.role == com.example.data.model.UserRole.FORESTER ||
                            session.role.canManageAllBeats
                        val staffTreeVm: com.example.viewmodel.ForestTreeViewModel = viewModel(
                            key = "staff_tree_${currentUserId}_$isLocalMode",
                            factory = com.example.viewmodel.ForestTreeViewModel.Factory(
                                app = context.applicationContext as android.app.Application,
                                currentUserId = currentUserId,
                                isAdminOrForester = isAdminStaffTree
                            )
                        )
                        com.example.ui.tree.StaffTreeScreen(
                            viewModel = staffTreeVm,
                            onBack = { showStaffTreeOverlay = false },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    } else if (showSmartMeasureOverlay) {
                        val measureAnalyzer = remember(context) {
                            GeminiWildlifeAnalyzer(
                                context = context.applicationContext,
                                prefs = sessionPrefs
                            )
                        }
                        com.example.ui.measure.SmartMeasureAndCountScreen(
                            analyzer = measureAnalyzer,
                            onBack = { showSmartMeasureOverlay = false },
                            onSaveToDiary = { noteText ->
                                viewModel.addManualNoteToDailyDiary(
                                    dayWork = noteText.take(1900),
                                    otherNotes = "AI માપન અને ગણતરી"
                                )
                            },
                            onShowMessage = { viewModel.showMessage(it) },
                            officerName = session.displayName.ifBlank { userDisplayName.ifBlank { "" } },
                            beatName = session.assignedBeat.ifBlank { session.role.defaultBeat },
                            rangeName = "ડુંગર દક્ષિણ રેન્જ",
                            roundName = "ખોડિયાર રાઉન્ડ",
                            onSendToRegister = {
                                showSmartMeasureOverlay = false
                                showRegistersOverlay = true
                            }
                        )
                    } else if (showGpsCameraOverlay) {
                        com.example.ui.gpscamera.GpsCameraScreen(
                            beatName = session.assignedBeat.ifBlank { session.role.defaultBeat },
                            officerName = session.displayName.ifBlank { userDisplayName.ifBlank { "N.K. Chaudhari" } },
                            onBack = { showGpsCameraOverlay = false },
                            onAttachEvidence = { item, target ->
                                val caption = com.example.ui.gpscamera.GpsCameraStore.buildEvidenceCaption(item)
                                when (target) {
                                    com.example.ui.gpscamera.GpsAttachTarget.DAILY_DIARY -> {
                                        viewModel.addManualNoteToDailyDiary(
                                            beat = item.beatName,
                                            dayWork = "[GPS કેમેરા - ${item.categoryTag.labelGu}] ${item.note.ifBlank { "પુરાવો જોડેલ" }} (ID: ${item.proofCode})",
                                            otherNotes = caption.take(900),
                                            photoPath = if (item.mediaType == com.example.ui.gpscamera.GpsMediaType.PHOTO) item.filePath else item.thumbnailPath
                                        )
                                    }
                                    com.example.ui.gpscamera.GpsAttachTarget.DIGITAL_DIARY -> {
                                        val attJson = org.json.JSONArray().put(
                                            org.json.JSONObject().apply {
                                                put("id", item.proofCode)
                                                put("kind", "PHOTO")
                                                put("name", "${item.proofCode}.${if (item.mediaType == com.example.ui.gpscamera.GpsMediaType.VIDEO) "mp4" else "jpg"}")
                                                put("localPath", item.filePath)
                                                put("downloadUrl", "")
                                                put("sizeBytes", item.fileSizeBytes)
                                            }
                                        ).toString()
                                        viewModel.saveDigitalDiary(
                                            com.example.data.local.DigitalDiaryEntity(
                                                id = com.example.util.DigitalDiaryHelper.buildSyncedGpsId(item.proofCode),
                                                ownerUid = currentUserId,
                                                date = com.example.util.DateTimeHelper.todayIso(),
                                                time = com.example.util.DateTimeHelper.currentTime(),
                                                title = "GPS પુરાવો: ${item.categoryTag.labelGu} (${item.proofCode})",
                                                beatOrLocation = item.beatName,
                                                content = caption,
                                                attachmentsJson = attJson,
                                                authorName = item.officerName
                                            )
                                        )
                                    }
                                    com.example.ui.gpscamera.GpsAttachTarget.INCIDENT_POR -> {
                                        viewModel.saveIncident(
                                            com.example.data.local.IncidentEntity(
                                                id = "",
                                                ownerUid = currentUserId,
                                                incidentType = item.categoryTag.labelGu,
                                                dateTime = item.dateTimeDisplay,
                                                location = "${item.beatName} (${item.formatLatLng(7)})",
                                                latitude = item.latitude,
                                                longitude = item.longitude,
                                                details = caption,
                                                photoPath = if (item.mediaType == com.example.ui.gpscamera.GpsMediaType.PHOTO) item.filePath else item.thumbnailPath,
                                                preliminaryAction = "GPS કેમેરાથી પુરાવો ID ${item.proofCode} નોંધાયેલ",
                                                reportingStaff = item.officerName,
                                                recordCategory = "PRELIMINARY"
                                            )
                                        )
                                    }
                                    com.example.ui.gpscamera.GpsAttachTarget.PBR_WILDLIFE -> {
                                        viewModel.saveWildlife(
                                            com.example.data.local.WildlifeSightingEntity(
                                                id = "",
                                                ownerUid = currentUserId,
                                                species = item.note.ifBlank { item.categoryTag.labelGu },
                                                totalCount = 1,
                                                date = com.example.util.DateTimeHelper.todayIso(),
                                                time = com.example.util.DateTimeHelper.currentTime(),
                                                location = item.beatName,
                                                beat = item.beatName,
                                                latitude = item.latitude,
                                                longitude = item.longitude,
                                                observerName = item.officerName,
                                                photoPath = if (item.mediaType == com.example.ui.gpscamera.GpsMediaType.PHOTO) item.filePath else item.thumbnailPath,
                                                videoPath = if (item.mediaType == com.example.ui.gpscamera.GpsMediaType.VIDEO) item.filePath else "",
                                                notes = caption,
                                                entryCategory = "ANIMALS"
                                            )
                                        )
                                    }
                                }
                            },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    } else if (showDigitalFootprintOverlay) {
                        com.example.ui.footprint.DigitalFootprintHubScreen(
                            session = session,
                            accessLevel = effectiveAccessLevel,
                            currentUserId = currentUserId,
                            digitalDiaries = digitalDiaries,
                            dailyDiaries = diaries,
                            attendance = attendance,
                            patrols = patrols,
                            wildlife = wildlife,
                            waterPoints = waterPoints,
                            nakaRecords = nakaRecords,
                            incidents = incidents,
                            documents = documents,
                            onRequestBackfillSync = { viewModel.syncDigitalFootprintBackfill() },
                            onSaveDigitalDiary = { viewModel.saveDigitalDiary(it) },
                            onTogglePinDigitalDiary = { viewModel.togglePinDigitalDiary(it) },
                            onDeleteDigitalDiary = { viewModel.deleteDigitalDiary(it) },
                            onBack = { showDigitalFootprintOverlay = false },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    } else if (showRegistersOverlay) {
                        com.example.ui.register.RegisterHubScreen(
                            session = session,
                            currentUserId = currentUserId,
                            onBack = { showRegistersOverlay = false },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    } else {
                        when (currentTab) {
                            MainTab.HOME -> HomeDashboardScreen(
                                session = session,
                                syncState = syncState,
                                pendingSyncCount = pendingSyncCount,
                                employees = employees,
                                attendance = attendance,
                                diaries = diaries,
                                patrols = patrols,
                                wildlife = wildlife,
                                waterPoints = waterPoints,
                                nakaRecords = nakaRecords,
                                sosAlerts = sosAlerts,
                                beatBoundaries = beatBoundaries,
                                onSyncTap = { viewModel.triggerManualSync() },
                                onQuickAttendance = { currentTab = MainTab.ATTENDANCE },
                                onQuickDiary = { currentTab = MainTab.DIARY },
                                onQuickDigitalDiary = {
                                    showDigitalFootprintOverlay = true
                                },
                                onQuickLionLocation = { showLionIdOverlay = true },
                                onQuickPbrRegister = { showPbrOverlay = true },
                                onQuickPatrol = {
                                    smartGpsInitialTab = com.example.ui.smartgps.SmartGpsTab.LIVE_3D_MAP
                                    showStaffGpsOverlay = true
                                },
                                onQuickWaterPoint = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.WATER_POINTS
                                },
                                onQuickNaka = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.NAKA_REGISTER
                                },
                                onQuickPor = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.INCIDENT_POR
                                },
                                onQuickEarthView = {
                                    smartGpsInitialTab = com.example.ui.smartgps.SmartGpsTab.LIVE_3D_MAP
                                    showStaffGpsOverlay = true
                                },
                                onQuickTaskManager = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.TASK_MANAGEMENT
                                },
                                onQuickDigitalMap = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.DIGITAL_MAP
                                },
                                onQuickStaffGps = {
                                    smartGpsInitialTab = com.example.ui.smartgps.SmartGpsTab.TRACKING_24X7
                                    showStaffGpsOverlay = true
                                },
                                onQuickHierarchy = { showHierarchyOverlay = true },
                                onQuickStaffTree = { showStaffTreeOverlay = true },
                                onQuickDocuments = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.DOCUMENTS
                                },
                                onQuickNotifications = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.NOTIFICATIONS
                                },
                                unreadNotificationsCount = notifications.count { !it.read },
                                onQuickGpsCamera = { showGpsCameraOverlay = true },
                                onQuickRegisters = { showRegistersOverlay = true },
                                onQuickPatrolSchedule = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.PATROL_SCHEDULE
                                },
                                onQuickNightPatrak = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.NIGHT_DUTY_EAGLE
                                },
                                onQuickVanSampark = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.VAN_SAMPARK
                                },
                                vanSamparkUnreadCount = vanSamparkUnread,
                                onQuickSettings = {
                                    currentTab = MainTab.MORE
                                    activeMoreModule = MoreModule.SETTINGS
                                },
                                onQuickSmartMeasure = { showSmartMeasureOverlay = true },
                                onQuickSos = { showSosOverlay = true },
                                onShowMessage = { viewModel.showMessage(it) },
                                lionProfiles = lionProfiles,
                                lionSightings = lionSightings,
                                fallbackDisplayName = myAccessRecord?.displayName?.takeIf { it.isNotBlank() } ?: userDisplayName,
                                fallbackAssignedArea = myAccessRecord?.assignedBeat?.takeIf { it.isNotBlank() } ?: session.assignedBeat
                            )

                            MainTab.ATTENDANCE -> com.example.ui.staff.KarmyogiAttendanceScreen(
                                session = session,
                                currentUserId = currentUserId,
                                canViewLiveAdmin = effectiveAccessLevel == AccessLevel.SUPER_ADMIN ||
                                    effectiveAccessLevel == AccessLevel.ADMIN ||
                                    effectiveAccessLevel == AccessLevel.OFFICER,
                                employees = employees,
                                attendance = attendance,
                                onBack = { switchToMainTab(MainTab.HOME) },
                                onMarkAttendance = { emp, date, status, duty, notes ->
                                    viewModel.markAttendance(emp, date, status, duty, notes)
                                },
                                onShowMessage = { viewModel.showMessage(it) }
                            )

                            MainTab.CAMERA -> Unit

                            MainTab.DIARY -> DailyDiaryScreen(
                                session = session,
                                diaries = diaries,
                                attendance = attendance,
                                wildlife = wildlife,
                                waterPoints = waterPoints,
                                nakaRecords = nakaRecords,
                                sosAlerts = sosAlerts,
                                onSaveDiary = { viewModel.saveDiary(it) },
                                onDeleteDiary = { viewModel.deleteDiary(it) },
                                onShowMessage = { viewModel.showMessage(it) },
                                patrols = patrols,
                                beatBoundaries = beatBoundaries,
                                accessLevel = effectiveAccessLevel,
                                currentUserId = currentUserId,
                                onOpenDigitalFootprint = { showDigitalFootprintOverlay = true }
                            )

                            MainTab.NAVIN_AI -> {
                                val todayIso = com.example.util.DateTimeHelper.todayIso()
                                val todayAttCount = attendance.count { it.date == todayIso && (it.status == "P" || it.status == "OD") }
                                val lowWaterCount = waterPoints.count { it.waterLevel == "DRY" || it.waterLevel == "LOW" }
                                NavinAiUnifiedHub(
                                    currentUserId = currentUserId,
                                    isLocalMode = isLocalMode,
                                    session = session,
                                    navinAiMessages = navinAiMessages,
                                    isNavinAiSending = isNavinAiSending,
                                    todayStatsHint = "લાઈવ ડેટા: હાજર $todayAttCount • વન્યજીવ ${wildlife.size} • કુંડ $lowWaterCount",
                                    fieldSummaryHint = "User beat: ${session.assignedBeat.ifBlank { "Khodiyar Round" }}, Today present: $todayAttCount, Wildlife entries: ${wildlife.size}",
                                    onBackToHome = { switchToMainTab(MainTab.HOME) },
                                    onSendMessage = { text, photoPath, bitmap, pdfBase64, pdfName ->
                                        viewModel.sendNavinAiMessage(text, photoPath, bitmap, pdfBase64, pdfName)
                                    },
                                    onClearChat = { viewModel.clearNavinAiChat() },
                                    onRestoreMessages = { msgs -> viewModel.restoreNavinAiChat(msgs) },
                                    onAgentExchange = { cmd, reply ->
                                        viewModel.appendNavinAiAgentExchange(cmd, reply)
                                    },
                                    onNavigateFromAgent = { routeKey ->
                                        showSosOverlay = false
                                        showPbrOverlay = false
                                        showLionIdOverlay = false
                                        showStaffGpsOverlay = false
                                        showHierarchyOverlay = false
                                        showStaffTreeOverlay = false
                                        showSmartMeasureOverlay = false
                                        showGpsCameraOverlay = false
                                        showDigitalFootprintOverlay = false
                                        showRegistersOverlay = false
                                        when (routeKey) {
                                            "TAB_HOME" -> { currentTab = MainTab.HOME; activeMoreModule = null }
                                            "TAB_ATTENDANCE" -> { currentTab = MainTab.ATTENDANCE; activeMoreModule = null }
                                            "TAB_DIARY" -> { currentTab = MainTab.DIARY; activeMoreModule = null }
                                            "GPS_CAMERA_OVERLAY" -> showGpsCameraOverlay = true
                                            "REGISTERS_OVERLAY" -> showRegistersOverlay = true
                                            "STAFF_GPS_OVERLAY" -> showStaffGpsOverlay = true
                                            "DIGITAL_FOOTPRINT_OVERLAY" -> showDigitalFootprintOverlay = true
                                            "SMART_MEASURE_OVERLAY" -> showSmartMeasureOverlay = true
                                            "HIERARCHY_OVERLAY" -> showHierarchyOverlay = true
                                            "STAFF_TREE_OVERLAY" -> showStaffTreeOverlay = true
                                            "PBR_OVERLAY" -> showPbrOverlay = true
                                            "LION_OVERLAY" -> showLionIdOverlay = true
                                            "SOS_OVERLAY" -> showSosOverlay = true
                                            "SETTINGS" -> {
                                                currentTab = MainTab.MORE
                                                activeMoreModule = MoreModule.PROFILE_SETTINGS
                                            }
                                            else -> {
                                                val module = runCatching { MoreModule.valueOf(routeKey) }.getOrNull()
                                                if (module != null) {
                                                    currentTab = MainTab.MORE
                                                    activeMoreModule = module
                                                }
                                            }
                                        }
                                    },
                                    onSaveReplyToDiary = { note ->
                                        viewModel.addManualNoteToDailyDiary(
                                            dayWork = note.take(1900),
                                            otherNotes = "Navin AIમાંથી સેવ કરેલ"
                                        )
                                    },
                                    onAddTaskFromAgent = { taskTitle ->
                                        viewModel.addQuickTaskFromAgent(taskTitle)
                                    },
                                    onShowMessage = { viewModel.showMessage(it) },
                                    onOpenSettings = {
                                        currentTab = MainTab.MORE
                                        activeMoreModule = MoreModule.PROFILE_SETTINGS
                                    },
                                    actionContext = com.example.ui.ai.NavinAiActionContext(
                                        session = session,
                                        currentUserId = currentUserId,
                                        employees = employees,
                                        attendance = attendance,
                                        accessUsers = allAccessUsers
                                    )
                                )
                            }

                            MainTab.MORE -> MoreHubScreen(
                                initialModule = activeMoreModule,
                                onModuleOpened = { activeMoreModule = it },
                                onOpenDailyDiaryModule = {
                                    activeMoreModule = null
                                    currentTab = MainTab.DIARY
                                },
                                onOpenDigitalFootprintModule = {
                                    activeMoreModule = null
                                    showDigitalFootprintOverlay = true
                                },
                                onOpenRegistersModule = {
                                    activeMoreModule = null
                                    showRegistersOverlay = true
                                },
                                digitalDiaries = digitalDiaries,
                                onSaveDigitalDiary = { viewModel.saveDigitalDiary(it) },
                                onTogglePinDigitalDiary = { viewModel.togglePinDigitalDiary(it) },
                                onDeleteDigitalDiary = { viewModel.deleteDigitalDiary(it) },
                                session = session,
                                syncState = syncState,
                                pendingSyncCount = pendingSyncCount,
                                lastSyncError = lastSyncError,
                                isSyncing = isSyncing,
                                syncProgress = syncProgress,
                                realtimeSyncActive = realtimeSyncActive,
                                cloudStaffCount = cloudStaffCount,
                                realtimeSyncError = realtimeSyncError,
                                activePatrol = activePatrol,
                                employees = employees,
                                attendance = attendance,
                                diaries = diaries,
                                patrols = patrols,
                                wildlife = wildlife,
                                waterPoints = waterPoints,
                                waterInspections = waterInspections,
                                nakaRecords = nakaRecords,
                                incidents = incidents,
                                sosAlerts = sosAlerts,
                                tasks = tasks,
                                documents = documents,
                                vaultFolders = vaultFolders,
                                mapFolders = mapFolders,
                                mapLayers = mapLayers,
                                notifications = notifications,
                                auditLogs = auditLogs,
                                beatBoundaries = beatBoundaries,
                                onStartPatrol = { viewModel.startPatrol(it) },
                                onPausePatrol = { viewModel.pausePatrol() },
                                onResumePatrol = { viewModel.resumePatrol() },
                                onEndPatrol = { notes, addToDailyDiary -> viewModel.endAndSavePatrol(notes, addToDailyDiary) },
                                onSaveWaterPoint = { viewModel.saveWaterPoint(it) },
                                onSaveNakaRecord = { viewModel.saveNakaRecord(it) },
                                onSaveIncident = { viewModel.saveIncident(it) },
                                onSaveTask = { viewModel.saveTask(it) },
                                onDeleteTask = { viewModel.deleteTask(it) },
                                onOpenGpsCamera = { showGpsCameraOverlay = true },
                                vanSamparkUnreadCount = vanSamparkUnread,
                                onStartInAppCall = { activeVsCall = it },
                                onSaveDocument = { viewModel.saveDocument(it) },
                                onDeleteDocument = { viewModel.deleteDocument(it) },
                                onSaveVaultFolder = { name, parentId -> viewModel.saveVaultFolder(name, parentId) },
                                onRenameVaultFolder = { folder, newName -> viewModel.renameVaultFolder(folder, newName) },
                                onMoveVaultFolder = { folder, newParentId -> viewModel.moveVaultFolder(folder, newParentId) },
                                onDeleteVaultFolder = { folder -> viewModel.deleteVaultFolder(folder) },
                                onEnsureDocumentAssetsLocal = { doc, dir ->
                                    viewModel.ensureDocumentAssetsLocal(doc, dir)
                                },
                                onMarkNotificationRead = { viewModel.markNotificationRead(it) },
                                onMarkAllNotificationsRead = { viewModel.markAllNotificationsRead() },
                                onUploadBeatBoundary = { beat, color, src, pts ->
                                    viewModel.saveBeatBoundaryFromPoints(beat, color, src, pts)
                                },
                                onMarkBoundaryPoint = { beat, color, pt ->
                                    viewModel.appendGpsBoundaryPoint(beat, color, pt)
                                },
                                onUndoLastBoundaryPoint = { viewModel.removeLastGpsBoundaryPoint(it) },
                                onClearBeatBoundary = { viewModel.clearBeatBoundary(it) },
                                onToggleOfflineMapCaching = { viewModel.setOfflineMapCaching(it) },
                                onEnsureDefaultMapFolders = { viewModel.ensureDefaultMapFoldersSeeded() },
                                onCreateMapFolder = { name, parentId, color -> viewModel.saveMapFolder(name, parentId, color) },
                                onUpdateMapFolder = { fld, name, color -> viewModel.updateMapFolder(fld, name, color) },
                                onToggleMapFolderExpanded = { viewModel.toggleMapFolderExpanded(it) },
                                onToggleMapFolderVisible = { viewModel.toggleMapFolderVisible(it) },
                                onDeleteMapFolder = { viewModel.deleteMapFolder(it) },
                                onSaveMapLayer = { viewModel.saveMapLayer(it) },
                                onUpdateMapLayer = { lyr, name, color -> viewModel.updateMapLayer(lyr, name, color) },
                                onToggleMapLayerVisible = { viewModel.toggleMapLayerVisible(it) },
                                onDeleteMapLayer = { viewModel.deleteMapLayer(it) },
                                onManualSync = { viewModel.triggerManualSync() },
                                onRestoreCloud = { viewModel.restoreFromCloud() },
                                onBuildBackupJson = { viewModel.buildBackupJson() },
                                onRestoreBackupJson = { viewModel.restoreBackupJson(it) },
                                onSaveRolePin = { isForester, pin -> viewModel.saveRolePin(isForester, pin) },
                                onSaveProfile = { name, role, beat, mob, forPh, rfoPh ->
                                    viewModel.saveOfficerProfile(name, role, beat, mob, forPh, rfoPh)
                                },
                                onToggleDarkMode = { viewModel.setDarkMode(it) },
                                onSaveGeminiApiKey = { viewModel.saveGeminiApiKey(it) },
                                onTestGeminiApiKey = { keyInput, cb ->
                                    viewModel.testGeminiApiKey(keyInput, cb)
                                },
                                onSaveEmployee = { viewModel.saveEmployee(it) },
                                onToggleEmployeeActive = { viewModel.toggleEmployeeActive(it) },
                                onMarkAttendance = { emp, date, status, duty, notes ->
                                    viewModel.markAttendance(emp, date, status, duty, notes)
                                },
                                onMarkAllPresent = { emps, date ->
                                    viewModel.markAllPresent(emps, date)
                                },
                                onSignOut = { handleSignOut() },
                                onShowMessage = { viewModel.showMessage(it) },
                                onToggleLowPowerMode = { viewModel.toggleLowPowerPatrolMode(it) },
                                onAddQuickObservation = { cat, note, photoPath ->
                                    viewModel.addQuickPatrolObservation(cat, note, photoPath)
                                },
                                onUploadParsedLayer = { beat, color, layer ->
                                    viewModel.saveParsedBoundaryLayer(beat, color, layer)
                                },
                                onGenerate2x2Grid = { beat ->
                                    viewModel.generate2x2GridForBeat(beat)
                                },
                                onCancelSync = { viewModel.cancelActiveSync() },
                                onCancelAndRetrySync = { viewModel.cancelAndRetrySync() },
                                onOpenPbrModule = { showPbrOverlay = true },
                                onOpenLionIdModule = { showLionIdOverlay = true },
                                onOpenStaffGpsModule = { showStaffGpsOverlay = true },
                                onOpenHierarchyModule = { showHierarchyOverlay = true },
                                onOpenStaffTreeModule = { showStaffTreeOverlay = true },
                                onAddToDailyDiary = { beat, dayWork, waterStatus, otherNotes, photoPath ->
                                    viewModel.addManualNoteToDailyDiary(
                                        beat = beat,
                                        dayWork = dayWork,
                                        waterPointStatus = waterStatus,
                                        otherNotes = otherNotes,
                                        photoPath = photoPath
                                    )
                                },
                                accessLevel = effectiveAccessLevel,
                                currentUserId = currentUserId,
                                accessUsers = allAccessUsers,
                                onApproveUser = { uid, level, remarks ->
                                    scope.launch {
                                        val actorName = session.displayName.ifBlank { effectiveAccessLevel.gujaratiTitle }
                                        val res = accessRepo.updateUserAccess(
                                            targetUid = uid,
                                            newLevel = level,
                                            newStatus = UserAccessRecord.STATUS_APPROVED,
                                            remarks = remarks,
                                            actorLevel = effectiveAccessLevel,
                                            changedBy = actorName
                                        )
                                        if (res.isSuccess) viewModel.showMessage("યુઝર મંજૂર કરીને રોલ અપડેટ કર્યો છે.")
                                        else viewModel.showMessage("અપડેટમાં ભૂલ: ${res.exceptionOrNull()?.localizedMessage ?: "ઓફલાઈન"}")
                                    }
                                },
                                onRejectUser = { uid, remarks ->
                                    scope.launch {
                                        val actorName = session.displayName.ifBlank { effectiveAccessLevel.gujaratiTitle }
                                        val res = accessRepo.updateUserAccess(
                                            targetUid = uid,
                                            newLevel = AccessLevel.PENDING,
                                            newStatus = UserAccessRecord.STATUS_REJECTED,
                                            remarks = remarks,
                                            actorLevel = effectiveAccessLevel,
                                            changedBy = actorName
                                        )
                                        if (res.isSuccess) viewModel.showMessage("યુઝર અરજી નામંજૂર કરવામાં આવી છે.")
                                        else viewModel.showMessage("અપડેટમાં ભૂલ: ${res.exceptionOrNull()?.localizedMessage ?: "ઓફલાઈન"}")
                                    }
                                },
                                onRemoveUser = { uid, email, name, remarks ->
                                    scope.launch {
                                        val actorName = session.displayName.ifBlank { effectiveAccessLevel.gujaratiTitle }
                                        val res = accessRepo.removeUserAccount(
                                            actorLevel = effectiveAccessLevel,
                                            targetUid = uid,
                                            targetEmail = email,
                                            targetName = name,
                                            changedBy = actorName,
                                            remarks = remarks
                                        )
                                        if (res.isSuccess) viewModel.showMessage("✓ એકાઉન્ટ દૂર (Remove/Block) કરી દેવામાં આવ્યું છે.")
                                        else viewModel.showMessage(res.exceptionOrNull()?.localizedMessage ?: "એકાઉન્ટ દૂર કરવામાં ભૂલ.")
                                    }
                                },
                                onSaveCreatorContact = { email, phone ->
                                    scope.launch {
                                        sessionPrefs.saveCreatorContact(email, phone)
                                        viewModel.showMessage("સંપર્ક માહિતી સફળતાપૂર્વક અપડેટ થઈ.")
                                    }
                                },
                                onOpenSmartMeasureModule = { showSmartMeasureOverlay = true },
                                roleConfig = dynamicRoleConfig,
                                onUpdateRolePassword = { targetLevel, newPin ->
                                    rolePasswordRepo.updateRolePassword(
                                        actorLevel = effectiveAccessLevel,
                                        targetLevel = targetLevel,
                                        newPin = newPin,
                                        changedBy = session.displayName.ifBlank { effectiveAccessLevel.gujaratiTitle }
                                    )
                                },
                                onUpsertSubOption = { parentLevel, optionId, label, pin ->
                                    rolePasswordRepo.upsertSubOption(
                                        actorLevel = effectiveAccessLevel,
                                        parentLevel = parentLevel,
                                        optionId = optionId,
                                        label = label,
                                        pin = pin,
                                        changedBy = session.displayName.ifBlank { effectiveAccessLevel.gujaratiTitle }
                                    ).also { res -> res.onSuccess { dynamicRoleConfig = it } }
                                },
                                onDeleteSubOption = { parentLevel, optionId ->
                                    rolePasswordRepo.deleteSubOption(
                                        actorLevel = effectiveAccessLevel,
                                        parentLevel = parentLevel,
                                        optionId = optionId,
                                        changedBy = session.displayName.ifBlank { effectiveAccessLevel.gujaratiTitle }
                                    ).also { res -> res.onSuccess { dynamicRoleConfig = it } }
                                },
                                onUpdateHodoOptions = { options ->
                                    rolePasswordRepo.updateHodoOptions(
                                        actorLevel = effectiveAccessLevel,
                                        options = options,
                                        changedBy = session.displayName.ifBlank { effectiveAccessLevel.gujaratiTitle }
                                    ).also { res -> res.onSuccess { dynamicRoleConfig = it } }
                                }
                            )
                        }
                    }
                }
                }

                // Show official dark-green global header ONLY on Home screen (no overlays active)
                val showGlobalForestHeader = currentTab == MainTab.HOME &&
                    !showSosOverlay &&
                    !showPbrOverlay &&
                    !showLionIdOverlay &&
                    !showStaffGpsOverlay &&
                    !showHierarchyOverlay &&
                    !showStaffTreeOverlay &&
                    !showSmartMeasureOverlay &&
                    !showGpsCameraOverlay &&
                    !showDigitalFootprintOverlay &&
                    !showRegistersOverlay
                if (!showGlobalForestHeader) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        mainContentBox()
                    }
                } else {
                    CollapsibleScrollHeaderLayout(
                        resetKey = screenResetKey,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        header = {
                            OfficialForestTopHeader(
                                activeSosCount = activeSosCount,
                                onSosClick = { showSosOverlay = true },
                                syncState = syncState,
                                pendingSyncCount = pendingSyncCount,
                                isSyncing = isSyncing,
                                onSyncClick = { viewModel.triggerManualSync() },
                                includeStatusBarPadding = false
                            )
                        },
                        content = mainContentBox
                    )
                }
                }
            }
        }

        // Crash-proof Auto-Resume Patrol Popup
        pendingResumePatrol?.let { recovered ->
            PatrolAutoResumeDialog(
                recovery = recovered,
                onResume = {
                    viewModel.resumeRecoveredPatrol()
                    currentTab = MainTab.MORE
                    activeMoreModule = MoreModule.DIGITAL_MAP
                },
                onDiscard = { viewModel.discardRecoveredPatrol() }
            )
        }
    }
}

@Composable
internal fun OfficialForestTopHeader(
    activeSosCount: Int,
    onSosClick: () -> Unit,
    syncState: com.example.data.model.SyncState = com.example.data.model.SyncState.SYNC_COMPLETED,
    pendingSyncCount: Int = 0,
    isSyncing: Boolean = false,
    onSyncClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    includeStatusBarPadding: Boolean = true
) {
    val previewForestEmblem = if (LocalInspectionMode.current) {
        painterResource(id = R.drawable.img_gfd_official_logo)
    } else {
        null
    }
    Surface(
        color = HeaderDeepGreen,
        shadowElevation = 3.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (includeStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Official White Ashoka Stambh + Golden Vertical Divider + Title block
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_ashoka_white),
                        contentDescription = "ભારતનું રાષ્ટ્રીય પ્રતીક - અશોક સ્તંભ અને सत्यमेव जयते",
                        modifier = Modifier
                            .height(36.dp)
                            .width(24.dp),
                        contentScale = ContentScale.Fit
                    )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(32.dp)
                            .background(HeaderRoyalGold.copy(alpha = 0.60f))
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                    ) {
                        Text(
                            text = "GUJARAT FOREST DEPARTMENT",
                            fontFamily = HeaderEnglishSansFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            letterSpacing = 0.5.sp,
                            color = Color(0xFFFACC15),
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("top_header_title")
                        )
                        Text(
                            text = "GOVERNMENT OF GUJARAT",
                            fontFamily = HeaderEnglishSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 8.5.sp,
                            lineHeight = 11.sp,
                            letterSpacing = 0.6.sp,
                            color = Color.White.copy(alpha = 0.92f),
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Right: Equal-size Sync Pill (left) + SOS Pill (right)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isOfflineOrPending = !isSyncing && (
                        syncState == com.example.data.model.SyncState.OFFLINE ||
                            syncState == com.example.data.model.SyncState.SYNC_PENDING ||
                            syncState == com.example.data.model.SyncState.SYNC_FAILED ||
                            pendingSyncCount > 0
                        )
                    val syncBg = if (isOfflineOrPending) Color(0xE6D97706) else Color(0xFF0E4B32)
                    val syncBorder = Color.White.copy(alpha = 0.80f)
                    val syncFg = if (isOfflineOrPending) Color.White else HeroPillGoldBg
                    val syncLabel = when {
                        isSyncing -> "સિંક..."
                        syncState == com.example.data.model.SyncState.OFFLINE && pendingSyncCount > 0 -> "ઓફલાઈન"
                        syncState == com.example.data.model.SyncState.OFFLINE -> "ઓફલાઈન"
                        pendingSyncCount > 0 -> "સિંક ($pendingSyncCount)"
                        syncState == com.example.data.model.SyncState.SYNC_FAILED -> "બાકી"
                        else -> "સિંક"
                    }

                    val spinTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "sync_spin")
                    val spinAngle by spinTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing)
                        ),
                        label = "sync_angle"
                    )

                    Button(
                        onClick = onSyncClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = syncBg,
                            contentColor = syncFg
                        ),
                        border = BorderStroke(1.dp, syncBorder),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .width(78.dp)
                            .height(34.dp)
                            .defaultMinSize(minWidth = 78.dp, minHeight = 34.dp)
                            .testTag("header_sync_pill_button")
                    ) {
                        Icon(
                            imageVector = when {
                                isSyncing -> Icons.Filled.Sync
                                syncState == com.example.data.model.SyncState.OFFLINE -> Icons.Filled.CloudOff
                                isOfflineOrPending -> Icons.Filled.CloudUpload
                                else -> Icons.Filled.CheckCircle
                            },
                            contentDescription = "સિંક સ્થિતિ",
                            modifier = Modifier
                                .requiredSize(13.dp)
                                .then(if (isSyncing) Modifier.graphicsLayer { rotationZ = spinAngle } else Modifier)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = syncLabel,
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                        )
                    }

                    Button(
                        onClick = onSosClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeaderSosRed,
                            contentColor = Color.White
                        ),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.80f)),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .width(78.dp)
                            .height(34.dp)
                            .defaultMinSize(minWidth = 78.dp, minHeight = 34.dp)
                            .testTag("header_compact_sos_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "SOS ઇમરજન્સી",
                            modifier = Modifier.requiredSize(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (activeSosCount > 0) "SOS ($activeSosCount)" else "SOS",
                            fontFamily = HeaderEnglishSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 2dp Royal Golden Border Line along bottom edge above Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(HeaderRoyalGold)
            )
        }
    }
}
