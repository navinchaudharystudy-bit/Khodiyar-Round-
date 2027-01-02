package com.example.ui.more

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import com.example.data.local.*
import com.example.data.model.ForestCatalogs
import com.example.data.model.SyncState
import com.example.data.model.UserRole
import com.example.data.model.WaterLevel
import com.example.data.preferences.OfficerSession
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.repository.SyncProgress
import com.example.ui.components.CollapsibleScrollHeaderLayout
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.GujaratiDropdown
import com.example.ui.components.SyncStatusPill
import com.example.ui.map.DigitalForestMapScreen
import com.example.ui.map.PatrolControlScreen
import com.example.ui.staff.StaffAttendanceScreen
import com.example.ui.theme.*
import com.example.ui.diary.DigitalDiaryScreen
import com.example.ui.earth.EarthViewScreen
import com.example.ui.waternaka.IncidentPorScreen
import com.example.ui.waternaka.NakaRegisterScreen
import com.example.ui.waternaka.WaterPointsScreen
import com.example.util.BoundaryPoint
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.ParsedBoundaryLayer
import com.example.util.PinSecurityHelper
import com.example.util.ReportAndExportEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolRecord
import com.example.viewmodel.ActivePatrolUiState
import kotlinx.coroutines.launch
import java.util.Locale

enum class MoreModule(val title: String, val subtitle: String, val icon: ImageVector) {
    PBR_REGISTER("જૈવવિવિધતા (PBR) રજીસ્ટર", "ડિજિટલ ફ્લોરા-ફૌના એન્સાયક્લોપીડિયા, AI ઓળખ અને શીખવાનો મોડ", Icons.Filled.Park),
    LION_ID("સિંહ અવલોકન અને ID", "વ્યક્તિગત બાયોમેટ્રિક ઓળખ, સ્લાઇડર સરખામણી અને દર્શન લોગ", Icons.Filled.Pets),
    ATTENDANCE("હાજરી અને સ્ટાફ", "દૈનિક હાજરી, કર્મચારી વ્યવસ્થાપન અને માસિક રિપોર્ટ", Icons.Filled.HowToReg),
    DAILY_DIARY("દૈનિક ડાયરી", "દૈનિક ડાયરી, રિપોર્ટ અને ઓડિટ", Icons.Filled.MenuBook),
    DIGITAL_DIARY("ડિજિટલ ફૂટપ્રિન્ટ", "ડિજિટલ ડાયરી, ટાઈમલાઈન, GPS ટ્રેક, પુરાવા ગેલેરી અને A4 PDF", Icons.Filled.Fingerprint),
    FIELD_REGISTERS("રજિસ્ટર", "હદબાણ, રેસ્ક્યુ, મારણ, વન્યપ્રાણી અવલોકન અને કસ્ટમ રજિસ્ટર", Icons.Filled.FolderCopy),
    WATER_POINTS("વોટર પોઈન્ટ", "પાણીના કુંડ, સ્તર ચાર્ટ અને તપાસ ઇતિહાસ", Icons.Filled.WaterDrop),
    NAKA_REGISTER("નાકા નોંધ", "વાહન પ્રવેશ/બહાર, મુલાકાતી અને શંકાસ્પદ નોંધ", Icons.Filled.DirectionsCar),
    INCIDENT_POR("મંડળી અધિકૃત FOR", "પ્રાથમિક ઘટના અને મંડળી અધિકૃત FOR (સ્થળ પ્રત)", Icons.Filled.Gavel),
    GPS_PATROL("GPS પેટ્રોલિંગ", "ઓફલાઈન Geo-Tracker નકશો, ટ્રેકિંગ, આંકડા અને સેટિંગ્સ", Icons.Filled.Public),
    STAFF_GPS_TRACKING("24×7 સ્ટાફ GPS ટ્રેકિંગ", "લાઇવ ટીમ લોકેશન, પ્લેબેક, 24ક. રિપોર્ટ અને PDF/Excel/KML", Icons.Filled.MyLocation),
    DEPARTMENT_HIERARCHY("વિભાગ પદાનુક્રમ / Department Hierarchy", "7-લેવલ પદાનુક્રમ, સંપર્ક ડિરેક્ટરી અને PDF/WhatsApp", Icons.Filled.ManageAccounts),
    STAFF_TREE("કર્મચારી વૃક્ષ / Staff Tree", "ઝૂમ કરી શકાય તેવું વંશવૃક્ષ, ડિજિટલ પ્રોફાઈલ અને A3 PDF/PNG", Icons.Filled.AccountTree),
    EARTH_VIEW_3D("3D Map / Earth View", "સેટેલાઇટ, 3D ટેરેન, માપન, પિન અને GPX/KML", Icons.Filled.Public),
    DIGITAL_MAP("ડિજિટલ મેપ", "બીટ બોર્ડર, લાઈવ લોકેશન, અંતર માપન અને KML", Icons.Filled.Map),
    FIRE_MANAGEMENT("ફાયર મેનેજમેન્ટ", "ફાયર લાઇન, ફાયર વોચ અને આગ નિયંત્રણ કામગીરી", Icons.Filled.LocalFireDepartment),
    TASK_MANAGEMENT("ટાસ્ક મેનેજમેન્ટ", "બીટ કામગીરી, પેટ્રોલિંગ અને ટાસ્ક ટ્રેકિંગ", Icons.Filled.TaskAlt),
    DOCUMENTS("દસ્તાવેજ વ્યવસ્થાપન", "પરિપત્રો, ફાયર યોજના અને POR દસ્તાવેજો", Icons.Filled.Folder),
    NOTIFICATIONS("નોટિફિકેશન", "એલર્ટ, પેટ્રોલિંગ/POR/વેટ સૂચનાઓ અને ટાસ્ક રિમાઈન્ડર", Icons.Filled.Notifications),
    SECURITY_AUDIT("સુરક્ષા ઓડિટ", "લોગિન હિસ્ટ્રી, સિંક સ્ટેટસ, રોલ પરવાનગી અને ઓડિટ લોગ", Icons.Filled.VerifiedUser),
    REPORTS_EXPORT("માસિક રીપોર્ટ", "૧૮ અધિકૃત ફોર્મ, A4 PDF/PNG અને ઝેરોક્ષ પ્રિન્ટ", Icons.Filled.Assessment),
    BACKUP_SYNC("ડેટા બેકઅપ અને સિંક", "ક્લાઉડ સિંક, રિસ્ટોર અને JSON બેકઅપ", Icons.Filled.CloudSync),
    PROFILE_SETTINGS("સ્ટાફ પ્રોફાઇલ અને સેટિંગ્સ", "ભૂમિકા, 4-અંક PIN સુરક્ષા, ડાર્ક મોડ અને લોગઆઉટ", Icons.Filled.ManageAccounts),
    USER_MANAGEMENT("એકાઉન્ટ મેનેજમેન્ટ", "લોગિન એકાઉન્ટ્સ, દૂર (Remove) અને રોલ કંટ્રોલ (સુપર એડમિન)", Icons.Filled.AdminPanelSettings),
    PASSWORD_MANAGEMENT("પાસવર્ડ (PIN) મેનેજમેન્ટ", "ભૂમિકા મુજબ સુરક્ષિત PIN/પાસવર્ડ અપડેટ (સુપર એડમિન / વનપાલ)", Icons.Filled.Key),
    SMART_MEASURE("AI માપન અને ગણતરી", "ઓપ્ટિકલ કેલિબ્રેશન, વૃક્ષ ઊંચાઈ, લાકડા ઘનફળ અને AI કાઉન્ટ", Icons.Filled.Straighten),
    PATROL_SCHEDULE("પેટ્રોલિંગ શેડ્યૂલ", "માસિક PDF અપલોડ, રાઉન્ડ ફિલ્ટર અને 09:00 / 20:00 રિંગિંગ એલાર્મ", Icons.Filled.Alarm),
    NIGHT_DUTY_EAGLE("નાઈટપત્રક", "ઇગલ કોલ (5:30 PM) અને નાઈટ ડ્યુટી પત્રક એલાર્મ", Icons.Filled.NightsStay),
    VAN_SAMPARK("વન સંપર્ક", "સ્ટાફ ચેટ, ગ્રુપ સંદેશ અને ઓડિયો/વીડિયો કોલ", Icons.Filled.Forum),
    SETTINGS("સેટિંગ્સ", "પ્રોફાઈલ, એકાઉન્ટ, PIN, બેકઅપ, સિંક અને સુરક્ષા ઓડિટ", Icons.Filled.Settings),
    APP_CREATOR("એપ નિર્માતા • હેલ્પ સેન્ટર", "N.K. Chaudhari • સંપર્ક, સોશિયલ અને હેલ્પ સેન્ટર", Icons.Filled.WorkspacePremium)
}

@Composable
fun MoreHubScreen(
    initialModule: MoreModule?,
    onModuleOpened: (MoreModule?) -> Unit,
    session: OfficerSession,
    syncState: SyncState,
    pendingSyncCount: Int,
    lastSyncError: String? = null,
    isSyncing: Boolean = false,
    syncProgress: SyncProgress? = null,
    realtimeSyncActive: Boolean = false,
    cloudStaffCount: Int? = null,
    realtimeSyncError: String? = null,
    activePatrol: ActivePatrolUiState,
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    diaries: List<DailyDiaryEntity>,
    patrols: List<PatrolSessionEntity>,
    wildlife: List<WildlifeSightingEntity>,
    waterPoints: List<WaterPointEntity>,
    waterInspections: List<WaterInspectionEntity>,
    nakaRecords: List<NakaRecordEntity>,
    incidents: List<IncidentEntity>,
    sosAlerts: List<SosAlertEntity>,
    tasks: List<ForestTaskEntity>,
    documents: List<ForestDocumentEntity>,
    vaultFolders: List<VaultFolderEntity> = emptyList(),
    mapFolders: List<MapFolderEntity> = emptyList(),
    mapLayers: List<MapLayerEntity> = emptyList(),
    notifications: List<FieldNotificationEntity>,
    auditLogs: List<AuditLogEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    onStartPatrol: (String) -> Unit,
    onPausePatrol: () -> Unit,
    onResumePatrol: () -> Unit,
    onEndPatrol: (notes: String, addToDailyDiary: Boolean) -> Unit,
    onSaveWaterPoint: (WaterPointEntity) -> Unit,
    onSaveNakaRecord: (NakaRecordEntity) -> Unit,
    onSaveIncident: (IncidentEntity) -> Unit,
    onSaveTask: (ForestTaskEntity) -> Unit,
    onDeleteTask: (ForestTaskEntity) -> Unit = {},
    onOpenGpsCamera: () -> Unit = {},
    vanSamparkUnreadCount: Int = 0,
    onStartInAppCall: (com.example.data.vansampark.VanSamparkCall) -> Unit = {},
    onSaveDocument: (ForestDocumentEntity) -> Unit,
    onDeleteDocument: (ForestDocumentEntity) -> Unit = {},
    onSaveVaultFolder: (String, String?) -> Unit = { _, _ -> },
    onRenameVaultFolder: (VaultFolderEntity, String) -> Unit = { _, _ -> },
    onMoveVaultFolder: (VaultFolderEntity, String?) -> Unit = { _, _ -> },
    onDeleteVaultFolder: (VaultFolderEntity) -> Unit = {},
    onEnsureDocumentAssetsLocal: suspend (ForestDocumentEntity, java.io.File) -> ForestDocumentEntity = { doc, _ -> doc },
    onMarkNotificationRead: (FieldNotificationEntity) -> Unit,
    onMarkAllNotificationsRead: () -> Unit = {},
    onUploadBeatBoundary: (String, String, String, List<BoundaryPoint>) -> Unit,
    onMarkBoundaryPoint: (String, String, BoundaryPoint) -> Unit,
    onUndoLastBoundaryPoint: (String) -> Unit,
    onClearBeatBoundary: (String) -> Unit,
    onToggleOfflineMapCaching: (Boolean) -> Unit,
    onEnsureDefaultMapFolders: () -> Unit = {},
    onCreateMapFolder: (String, String?, String) -> Unit = { _, _, _ -> },
    onUpdateMapFolder: (MapFolderEntity, String, String) -> Unit = { _, _, _ -> },
    onToggleMapFolderExpanded: (MapFolderEntity) -> Unit = {},
    onToggleMapFolderVisible: (MapFolderEntity) -> Unit = {},
    onDeleteMapFolder: (MapFolderEntity) -> Unit = {},
    onSaveMapLayer: (MapLayerEntity) -> Unit = {},
    onUpdateMapLayer: (MapLayerEntity, String, String) -> Unit = { _, _, _ -> },
    onToggleMapLayerVisible: (MapLayerEntity) -> Unit = {},
    onDeleteMapLayer: (MapLayerEntity) -> Unit = {},
    onManualSync: () -> Unit,
    onRestoreCloud: () -> Unit,
    onBuildBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit,
    onSaveRolePin: (Boolean, String) -> Unit,
    onSaveProfile: (String, UserRole, String, String, String, String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit = {},
    onTestGeminiApiKey: (String, (Boolean, String) -> Unit) -> Unit = { _, cb -> cb(false, "પરીક્ષણ ઉપલબ્ધ નથી") },
    onSaveEmployee: (EmployeeEntity) -> Unit = {},
    onToggleEmployeeActive: (EmployeeEntity) -> Unit = {},
    onMarkAttendance: (EmployeeEntity, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onMarkAllPresent: (List<EmployeeEntity>, String) -> Unit = { _, _ -> },
    onSignOut: () -> Unit,
    onShowMessage: (String) -> Unit,
    onToggleLowPowerMode: (Boolean) -> Unit = {},
    onAddQuickObservation: (String, String, String) -> Unit = { _, _, _ -> },
    onUploadParsedLayer: (String, String, ParsedBoundaryLayer) -> Unit = { _, _, _ -> },
    onGenerate2x2Grid: (String) -> Unit = {},
    onCancelSync: () -> Unit = {},
    onCancelAndRetrySync: () -> Unit = {},
    onOpenPbrModule: () -> Unit = {},
    onOpenLionIdModule: () -> Unit = {},
    onOpenStaffGpsModule: () -> Unit = {},
    onOpenHierarchyModule: () -> Unit = {},
    onOpenStaffTreeModule: () -> Unit = {},
    onOpenDailyDiaryModule: () -> Unit = {},
    onOpenDigitalFootprintModule: () -> Unit = {},
    onOpenRegistersModule: () -> Unit = {},
    digitalDiaries: List<DigitalDiaryEntity> = emptyList(),
    onSaveDigitalDiary: (DigitalDiaryEntity) -> Unit = {},
    onTogglePinDigitalDiary: (DigitalDiaryEntity) -> Unit = {},
    onDeleteDigitalDiary: (String) -> Unit = {},
    onAddToDailyDiary: ((beat: String, dayWork: String, waterStatus: String, otherNotes: String, photoPath: String) -> Unit)? = null,
    accessLevel: com.example.data.model.AccessLevel = com.example.data.model.AccessLevel.ADMIN,
    currentUserId: String = "",
    accessUsers: List<com.example.data.model.UserAccessRecord> = emptyList(),
    onApproveUser: (uid: String, level: com.example.data.model.AccessLevel, remarks: String) -> Unit = { _, _, _ -> },
    onRejectUser: (uid: String, remarks: String) -> Unit = { _, _ -> },
    onRemoveUser: (uid: String, email: String, displayName: String, remarks: String) -> Unit = { _, _, _, _ -> },
    onSaveCreatorContact: (email: String, phone: String) -> Unit = { _, _ -> },
    onOpenSmartMeasureModule: () -> Unit = {},
    roleConfig: com.example.data.model.DynamicRoleConfig = com.example.data.model.DynamicRoleConfig(),
    onUpdateRolePassword: suspend (targetLevel: com.example.data.model.AccessLevel, newPin: String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onUpsertSubOption: suspend (parentLevel: com.example.data.model.AccessLevel, optionId: String?, label: String, pin: String?) -> Result<com.example.data.model.DynamicRoleConfig> = { _, _, _, _ -> Result.success(roleConfig) },
    onDeleteSubOption: suspend (parentLevel: com.example.data.model.AccessLevel, optionId: String) -> Result<com.example.data.model.DynamicRoleConfig> = { _, _ -> Result.success(roleConfig) },
    onUpdateHodoOptions: suspend (List<String>) -> Result<com.example.data.model.DynamicRoleConfig> = { Result.success(roleConfig) }
) {
    var showPasswordMgmtDialog by remember { mutableStateOf(false) }
    var showEagleCallDialog by remember { mutableStateOf(false) }
    var openedFromSettings by remember { mutableStateOf(false) }
    val isSuperAdmin = accessLevel == com.example.data.model.AccessLevel.SUPER_ADMIN
    val canManagePasswords = remember(accessLevel) {
        com.example.data.model.RolePasswordPolicy.canManagePasswords(accessLevel)
    }
    val pendingAccountRequestsCount = remember(isSuperAdmin, accessUsers) {
        if (isSuperAdmin) {
            accessUsers.count {
                it.verificationStatus == com.example.data.model.UserAccessRecord.STATUS_PENDING
            }
        } else 0
    }
    val isSettingsSubModule = initialModule == MoreModule.PROFILE_SETTINGS ||
        initialModule == MoreModule.USER_MANAGEMENT ||
        initialModule == MoreModule.PASSWORD_MANAGEMENT ||
        initialModule == MoreModule.BACKUP_SYNC ||
        initialModule == MoreModule.SECURITY_AUDIT
    val navigateBackFromModule: () -> Unit = {
        if (openedFromSettings && isSettingsSubModule) {
            onModuleOpened(MoreModule.SETTINGS)
            openedFromSettings = false
        } else {
            openedFromSettings = false
            onModuleOpened(null)
        }
    }
    if (initialModule != null) {
        BackHandler { navigateBackFromModule() }
        if (initialModule == MoreModule.DIGITAL_MAP) {
            DigitalForestMapScreen(
                session = session,
                waterPoints = waterPoints,
                wildlife = wildlife,
                nakaRecords = nakaRecords,
                sosAlerts = sosAlerts,
                patrols = patrols,
                beatBoundaries = beatBoundaries,
                onUploadBeatBoundary = onUploadBeatBoundary,
                onMarkBoundaryPoint = onMarkBoundaryPoint,
                onUndoLastBoundaryPoint = onUndoLastBoundaryPoint,
                onClearBeatBoundary = onClearBeatBoundary,
                onToggleOfflineMapCaching = onToggleOfflineMapCaching,
                onShowMessage = onShowMessage,
                activePatrol = activePatrol,
                onStartPatrol = onStartPatrol,
                onPausePatrol = onPausePatrol,
                onResumePatrol = onResumePatrol,
                onEndPatrol = onEndPatrol,
                onToggleLowPowerMode = onToggleLowPowerMode,
                onAddQuickObservation = onAddQuickObservation,
                onUploadParsedLayer = onUploadParsedLayer,
                onGenerate2x2Grid = onGenerate2x2Grid,
                onSaveWaterPoint = onSaveWaterPoint,
                onSaveNakaRecord = onSaveNakaRecord,
                documents = documents,
                onSaveDocument = onSaveDocument,
                mapFolders = mapFolders,
                mapLayers = mapLayers,
                onEnsureDefaultMapFolders = onEnsureDefaultMapFolders,
                onCreateMapFolder = onCreateMapFolder,
                onUpdateMapFolder = onUpdateMapFolder,
                onToggleMapFolderExpanded = onToggleMapFolderExpanded,
                onToggleMapFolderVisible = onToggleMapFolderVisible,
                onDeleteMapFolder = onDeleteMapFolder,
                onSaveMapLayer = onSaveMapLayer,
                onUpdateMapLayer = onUpdateMapLayer,
                onToggleMapLayerVisible = onToggleMapLayerVisible,
                onDeleteMapLayer = onDeleteMapLayer,
                onBack = { onModuleOpened(null) }
            )
            return
        }
        if (initialModule == MoreModule.PATROL_SCHEDULE) {
            com.example.ui.patrol.PatrolScheduleScreen(
                profileBeatOrRound = session.assignedBeat.ifBlank { com.example.data.patrol.DEFAULT_PATROL_ROUND },
                userName = session.displayName,
                onBack = { onModuleOpened(null) },
                onOpenGpsTracking = {
                    onModuleOpened(null)
                    onOpenStaffGpsModule()
                },
                onShowMessage = onShowMessage
            )
            return
        }
        if (initialModule == MoreModule.TASK_MANAGEMENT) {
            com.example.ui.tasks.TaskManagementScreen(
                session = session,
                tasks = tasks.filterNot { isFireTaskCategory(it.category) },
                employees = employees,
                accessLevel = accessLevel,
                currentUserId = currentUserId,
                onBack = navigateBackFromModule,
                onSaveTask = onSaveTask,
                onDeleteTask = onDeleteTask,
                onOpenGpsCamera = onOpenGpsCamera,
                onShowMessage = onShowMessage
            )
            return
        }
        if (initialModule == MoreModule.NIGHT_DUTY_EAGLE) {
            com.example.ui.tasks.NightDutyAndEagleScreen(
                session = session,
                attendance = attendance,
                currentUserId = currentUserId,
                onBack = navigateBackFromModule,
                onShowMessage = onShowMessage
            )
            return
        }
        if (initialModule == MoreModule.INCIDENT_POR) {
            com.example.ui.forreport.OfficialForHubScreen(
                session = session,
                incidents = incidents,
                accessLevel = accessLevel,
                currentUserId = currentUserId,
                onBack = navigateBackFromModule,
                onSaveIncident = onSaveIncident,
                onShowMessage = onShowMessage
            )
            return
        }
        if (initialModule == MoreModule.VAN_SAMPARK) {
            com.example.ui.vansampark.VanSamparkHubScreen(
                session = session,
                currentUserId = currentUserId,
                accessUsers = accessUsers,
                employees = employees,
                onBack = navigateBackFromModule,
                onOpenGpsCamera = onOpenGpsCamera,
                onStartInAppCall = onStartInAppCall,
                onShowMessage = onShowMessage
            )
            return
        }
        if (initialModule == MoreModule.REPORTS_EXPORT) {
            com.example.ui.monthlyreports.MonthlyReportsHubScreen(
                session = session,
                employees = employees,
                attendance = attendance,
                patrols = patrols,
                wildlife = wildlife,
                waterPoints = waterPoints,
                incidents = incidents,
                legacyExportContent = {
                    ReportCenterSubScreen(
                        employees = employees,
                        attendance = attendance,
                        diaries = diaries,
                        wildlife = wildlife,
                        waterPoints = waterPoints,
                        nakaRecords = nakaRecords,
                        incidents = incidents,
                        sosAlerts = sosAlerts,
                        onShowMessage = onShowMessage
                    )
                },
                onBack = navigateBackFromModule,
                onShowMessage = onShowMessage
            )
            return
        }
        CollapsibleScrollHeaderLayout(
            resetKey = initialModule,
            modifier = Modifier.fillMaxSize(),
            header = {
            if (initialModule == MoreModule.SETTINGS) {
                SettingsHubHeader(
                    isDark = session.darkMode,
                    onBack = navigateBackFromModule
                )
            } else if (
                initialModule == MoreModule.WATER_POINTS ||
                initialModule == MoreModule.NAKA_REGISTER ||
                initialModule == MoreModule.INCIDENT_POR ||
                initialModule == MoreModule.DIGITAL_DIARY ||
                initialModule == MoreModule.FIELD_REGISTERS ||
                initialModule == MoreModule.EARTH_VIEW_3D ||
                initialModule == MoreModule.FIRE_MANAGEMENT ||
                initialModule == MoreModule.NOTIFICATIONS ||
                initialModule == MoreModule.SECURITY_AUDIT ||
                initialModule == MoreModule.GPS_PATROL ||
                initialModule == MoreModule.APP_CREATOR ||
                initialModule == MoreModule.USER_MANAGEMENT
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HrmsExecBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = navigateBackFromModule,
                            modifier = Modifier.testTag("water_naka_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "પાછા જાઓ",
                                tint = HeaderDeepGreen
                            )
                        }
                        Text(
                            text = initialModule.title,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider(thickness = 1.dp, color = HrmsExecBorder)
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = navigateBackFromModule) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછા જાઓ")
                        }
                        Text(
                            text = initialModule.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            },
            content = {
            when (initialModule) {
                MoreModule.PBR_REGISTER -> {
                    LaunchedEffect(Unit) {
                        onModuleOpened(null)
                        onOpenPbrModule()
                    }
                }

                MoreModule.LION_ID -> {
                    LaunchedEffect(Unit) {
                        onModuleOpened(null)
                        onOpenLionIdModule()
                    }
                }

                MoreModule.STAFF_GPS_TRACKING -> {
                    LaunchedEffect(Unit) {
                        onModuleOpened(null)
                        onOpenStaffGpsModule()
                    }
                }

                MoreModule.DEPARTMENT_HIERARCHY -> {
                    LaunchedEffect(Unit) {
                        onModuleOpened(null)
                        onOpenHierarchyModule()
                    }
                }

                MoreModule.STAFF_TREE -> {
                    LaunchedEffect(Unit) {
                        onModuleOpened(null)
                        onOpenStaffTreeModule()
                    }
                }

                MoreModule.ATTENDANCE -> StaffAttendanceScreen(
                    session = session,
                    employees = employees,
                    attendance = attendance,
                    onSaveEmployee = onSaveEmployee,
                    onToggleEmployeeActive = onToggleEmployeeActive,
                    onMarkAttendance = onMarkAttendance,
                    onMarkAllPresent = onMarkAllPresent,
                    onShowMessage = onShowMessage
                )

                MoreModule.DAILY_DIARY -> {
                    LaunchedEffect(initialModule) {
                        onModuleOpened(null)
                        onOpenDailyDiaryModule()
                    }
                    Box(
                        modifier = Modifier.fillMaxSize().background(HrmsExecBg),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = HeaderDeepGreen)
                    }
                }

                MoreModule.DIGITAL_DIARY -> {
                    LaunchedEffect(initialModule) {
                        onModuleOpened(null)
                        onOpenDigitalFootprintModule()
                    }
                    Box(
                        modifier = Modifier.fillMaxSize().background(HrmsExecBg),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = HeaderDeepGreen)
                    }
                }

                MoreModule.FIELD_REGISTERS -> {
                    LaunchedEffect(initialModule) {
                        onModuleOpened(null)
                        onOpenRegistersModule()
                    }
                    Box(
                        modifier = Modifier.fillMaxSize().background(HrmsExecBg),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = HeaderDeepGreen)
                    }
                }

                MoreModule.WATER_POINTS -> WaterPointsScreen(
                    session = session,
                    waterPoints = waterPoints,
                    waterInspections = waterInspections,
                    onSaveWaterPoint = onSaveWaterPoint,
                    onAddToDailyDiary = onAddToDailyDiary,
                    onShowMessage = onShowMessage
                )

                MoreModule.NAKA_REGISTER -> NakaRegisterScreen(
                    session = session,
                    nakaRecords = nakaRecords,
                    onSaveNakaRecord = onSaveNakaRecord,
                    onAddToDailyDiary = onAddToDailyDiary
                )

                MoreModule.INCIDENT_POR -> IncidentPorScreen(
                    session = session,
                    incidents = incidents,
                    onSaveIncident = onSaveIncident,
                    onAddToDailyDiary = onAddToDailyDiary,
                    onShowMessage = onShowMessage
                )

                MoreModule.GPS_PATROL -> {
                    LaunchedEffect(Unit) {
                        onModuleOpened(null)
                        onOpenStaffGpsModule()
                    }
                }

                MoreModule.EARTH_VIEW_3D -> {
                    LaunchedEffect(Unit) {
                        onModuleOpened(null)
                        onOpenStaffGpsModule()
                    }
                }

                MoreModule.DIGITAL_MAP -> DigitalForestMapScreen(
                    session = session,
                    waterPoints = waterPoints,
                    wildlife = wildlife,
                    nakaRecords = nakaRecords,
                    sosAlerts = sosAlerts,
                    patrols = patrols,
                    beatBoundaries = beatBoundaries,
                    onUploadBeatBoundary = onUploadBeatBoundary,
                    onMarkBoundaryPoint = onMarkBoundaryPoint,
                    onUndoLastBoundaryPoint = onUndoLastBoundaryPoint,
                    onClearBeatBoundary = onClearBeatBoundary,
                    onToggleOfflineMapCaching = onToggleOfflineMapCaching,
                    onShowMessage = onShowMessage,
                    activePatrol = activePatrol,
                    onStartPatrol = onStartPatrol,
                    onPausePatrol = onPausePatrol,
                    onResumePatrol = onResumePatrol,
                    onEndPatrol = onEndPatrol,
                    onToggleLowPowerMode = onToggleLowPowerMode,
                    onAddQuickObservation = onAddQuickObservation,
                    onUploadParsedLayer = onUploadParsedLayer,
                    onGenerate2x2Grid = onGenerate2x2Grid,
                    onSaveWaterPoint = onSaveWaterPoint,
                    onSaveNakaRecord = onSaveNakaRecord,
                    documents = documents,
                    onSaveDocument = onSaveDocument,
                    mapFolders = mapFolders,
                    mapLayers = mapLayers,
                    onEnsureDefaultMapFolders = onEnsureDefaultMapFolders,
                    onCreateMapFolder = onCreateMapFolder,
                    onUpdateMapFolder = onUpdateMapFolder,
                    onToggleMapFolderExpanded = onToggleMapFolderExpanded,
                    onToggleMapFolderVisible = onToggleMapFolderVisible,
                    onDeleteMapFolder = onDeleteMapFolder,
                    onSaveMapLayer = onSaveMapLayer,
                    onUpdateMapLayer = onUpdateMapLayer,
                    onToggleMapLayerVisible = onToggleMapLayerVisible,
                    onDeleteMapLayer = onDeleteMapLayer
                )

                MoreModule.FIRE_MANAGEMENT -> FireAndTaskSubScreen(
                    isFireOnly = true,
                    session = session,
                    tasks = tasks.filter { isFireTaskCategory(it.category) },
                    onSaveTask = onSaveTask
                )

                MoreModule.TASK_MANAGEMENT -> FireAndTaskSubScreen(
                    isFireOnly = false,
                    session = session,
                    tasks = tasks.filterNot { isFireTaskCategory(it.category) },
                    onSaveTask = onSaveTask,
                    currentUserId = currentUserId,
                    attendance = attendance,
                    onShowMessage = onShowMessage
                )

                MoreModule.DOCUMENTS -> com.example.ui.documents.DocumentVaultScreen(
                    session = session,
                    documents = documents,
                    vaultFolders = vaultFolders,
                    onSaveDocument = onSaveDocument,
                    onDeleteDocument = onDeleteDocument,
                    onSaveFolder = onSaveVaultFolder,
                    onRenameFolder = onRenameVaultFolder,
                    onMoveFolder = onMoveVaultFolder,
                    onDeleteFolder = onDeleteVaultFolder,
                    onEnsureAssetsLocal = onEnsureDocumentAssetsLocal,
                    onShowMessage = onShowMessage
                )

                MoreModule.NOTIFICATIONS -> NotificationsSubScreen(
                    notifications = notifications,
                    onMarkRead = onMarkNotificationRead,
                    onMarkAllRead = onMarkAllNotificationsRead
                )

                MoreModule.SECURITY_AUDIT -> SecurityAuditSubScreen(
                    session = session,
                    syncState = syncState,
                    pendingSyncCount = pendingSyncCount,
                    realtimeSyncActive = realtimeSyncActive,
                    auditLogs = auditLogs
                )

                MoreModule.REPORTS_EXPORT -> Unit

                MoreModule.BACKUP_SYNC -> BackupSyncSubScreen(
                    session = session,
                    syncState = syncState,
                    pendingSyncCount = pendingSyncCount,
                    lastSyncError = lastSyncError,
                    isSyncing = isSyncing,
                    syncProgress = syncProgress,
                    realtimeSyncActive = realtimeSyncActive,
                    localStaffCount = employees.size,
                    cloudStaffCount = cloudStaffCount,
                    realtimeSyncError = realtimeSyncError,
                    onManualSync = onManualSync,
                    onRestoreCloud = onRestoreCloud,
                    onCancelSync = onCancelSync,
                    onCancelAndRetrySync = onCancelAndRetrySync,
                    onBuildBackupJson = onBuildBackupJson,
                    onRestoreBackupJson = onRestoreBackupJson,
                    onSwitchToCloudMode = onSignOut,
                    onShowMessage = onShowMessage
                )

                MoreModule.PROFILE_SETTINGS -> ProfileSettingsSubScreen(
                    session = session,
                    canManagePasswords = canManagePasswords,
                    onSaveRolePin = onSaveRolePin,
                    onSaveProfile = onSaveProfile,
                    onToggleDarkMode = onToggleDarkMode,
                    onSaveGeminiApiKey = onSaveGeminiApiKey,
                    onTestGeminiApiKey = onTestGeminiApiKey,
                    onSignOut = onSignOut,
                    onShowMessage = onShowMessage
                )

                MoreModule.USER_MANAGEMENT -> UserManagementAdminScreen(
                    isSuperAdmin = accessLevel == com.example.data.model.AccessLevel.SUPER_ADMIN,
                    users = accessUsers,
                    onApproveUser = onApproveUser,
                    onRejectUser = onRejectUser,
                    onRemoveUser = if (accessLevel == com.example.data.model.AccessLevel.SUPER_ADMIN) onRemoveUser else null,
                    onOpenPasswordManagement = if (canManagePasswords) {
                        { showPasswordMgmtDialog = true }
                    } else null
                )

                MoreModule.PASSWORD_MANAGEMENT -> {
                    LaunchedEffect(initialModule, canManagePasswords) {
                        onModuleOpened(null)
                        if (canManagePasswords) showPasswordMgmtDialog = true
                    }
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = HeaderDeepGreen)
                    }
                }

                MoreModule.SETTINGS -> {
                    SettingsHubScreen(
                        session = session,
                        syncState = syncState,
                        pendingSyncCount = pendingSyncCount,
                        pendingAccountRequestsCount = pendingAccountRequestsCount,
                        isSuperAdmin = isSuperAdmin,
                        canManagePasswords = canManagePasswords,
                        onManualSync = onManualSync,
                        onOpenProfileSettings = {
                            openedFromSettings = true
                            onModuleOpened(MoreModule.PROFILE_SETTINGS)
                        },
                        onOpenUserManagement = {
                            openedFromSettings = true
                            onModuleOpened(MoreModule.USER_MANAGEMENT)
                        },
                        onOpenPasswordManagement = {
                            if (canManagePasswords) showPasswordMgmtDialog = true
                        },
                        onOpenBackupSync = {
                            openedFromSettings = true
                            onModuleOpened(MoreModule.BACKUP_SYNC)
                        },
                        onOpenSecurityAudit = {
                            openedFromSettings = true
                            onModuleOpened(MoreModule.SECURITY_AUDIT)
                        },
                        onOpenEagleCallSettings = {
                            showEagleCallDialog = true
                        }
                    )
                    if (showEagleCallDialog) {
                        com.example.ui.eaglecall.EagleCallSettingsModalDialog(
                            ownerUid = currentUserId,
                            userDisplayName = session.displayName,
                            userRole = session.role,
                            attendance = attendance,
                            onShowMessage = onShowMessage,
                            onDismiss = { showEagleCallDialog = false }
                        )
                    }
                }

                MoreModule.SMART_MEASURE -> {
                    LaunchedEffect(initialModule) {
                        onModuleOpened(null)
                        onOpenSmartMeasureModule()
                    }
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = HeaderDeepGreen)
                    }
                }

                MoreModule.PATROL_SCHEDULE -> Unit
                MoreModule.NIGHT_DUTY_EAGLE -> Unit
                MoreModule.VAN_SAMPARK -> Unit

                MoreModule.APP_CREATOR -> AppCreatorScreen(
                    isSuperAdmin = accessLevel == com.example.data.model.AccessLevel.SUPER_ADMIN,
                    contactEmail = session.creatorContactEmail,
                    contactPhone = session.creatorContactPhone,
                    onSaveContact = onSaveCreatorContact,
                    defaultUserName = session.displayName,
                    defaultUserBeat = session.assignedBeat,
                    defaultUserEmail = session.userEmail,
                    onShowMessage = onShowMessage
                )
            }
            }
        )
    } else {
        val visibleModules = remember(accessLevel) {
            buildList {
                add(MoreModule.SETTINGS)
                add(MoreModule.VAN_SAMPARK)
                add(MoreModule.REPORTS_EXPORT)
                add(MoreModule.TASK_MANAGEMENT)
                add(MoreModule.FIRE_MANAGEMENT)
                if (accessLevel == com.example.data.model.AccessLevel.SUPER_ADMIN ||
                    accessLevel == com.example.data.model.AccessLevel.OFFICER ||
                    accessLevel == com.example.data.model.AccessLevel.ADMIN
                ) {
                    add(MoreModule.STAFF_GPS_TRACKING)
                }
                add(MoreModule.NAKA_REGISTER)
                add(MoreModule.DIGITAL_DIARY)
            }
        }
        // Main More Menu Hub
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.displayName.ifBlank { "ખોડિયાર રાઉન્ડ સ્ટાફ" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${session.role.gujaratiTitle} • ${session.assignedBeat}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        SyncStatusPill(syncState = syncState, pendingCount = pendingSyncCount, onClick = onManualSync)
                    }
                }
            }

            items(visibleModules, key = { it.name }) { module ->
                val isCreatorCard = module == MoreModule.APP_CREATOR
                val isSettingsCard = module == MoreModule.SETTINGS
                val badge = when (module) {
                    MoreModule.NOTIFICATIONS -> notifications.count { !it.read }
                    MoreModule.VAN_SAMPARK -> vanSamparkUnreadCount
                    MoreModule.FIRE_MANAGEMENT -> tasks.count { isFireTaskCategory(it.category) && it.status != "COMPLETED" }
                    MoreModule.TASK_MANAGEMENT -> tasks.count { !isFireTaskCategory(it.category) && it.status != "COMPLETED" }
                    MoreModule.SETTINGS -> pendingAccountRequestsCount
                    else -> 0
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            openedFromSettings = false
                            when (module) {
                                MoreModule.DIGITAL_DIARY -> {
                                    onModuleOpened(null)
                                    onOpenDigitalFootprintModule()
                                }
                                MoreModule.DAILY_DIARY -> {
                                    onModuleOpened(null)
                                    onOpenDailyDiaryModule()
                                }
                                MoreModule.PBR_REGISTER -> {
                                    onModuleOpened(null)
                                    onOpenPbrModule()
                                }
                                MoreModule.LION_ID -> {
                                    onModuleOpened(null)
                                    onOpenLionIdModule()
                                }
                                MoreModule.GPS_PATROL,
                                MoreModule.EARTH_VIEW_3D,
                                MoreModule.STAFF_GPS_TRACKING -> {
                                    onModuleOpened(null)
                                    onOpenStaffGpsModule()
                                }
                                MoreModule.DEPARTMENT_HIERARCHY -> {
                                    onModuleOpened(null)
                                    onOpenHierarchyModule()
                                }
                                MoreModule.STAFF_TREE -> {
                                    onModuleOpened(null)
                                    onOpenStaffTreeModule()
                                }
                                MoreModule.SMART_MEASURE -> {
                                    onModuleOpened(null)
                                    onOpenSmartMeasureModule()
                                }
                                MoreModule.PASSWORD_MANAGEMENT -> {
                                    if (canManagePasswords) showPasswordMgmtDialog = true
                                }
                                else -> onModuleOpened(module)
                            }
                        }
                        .testTag("more_module_${module.name.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    border = when {
                        isCreatorCard -> BorderStroke(1.3.dp, HeaderRoyalGold)
                        isSettingsCard -> BorderStroke(1.dp, com.example.ui.sarthi.SarthiForestGreen.copy(alpha = 0.45f))
                        else -> null
                    },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isCreatorCard) HeaderDeepGreen else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isCreatorCard -> HeroPillGoldBg.copy(alpha = 0.22f)
                                        isSettingsCard -> com.example.ui.sarthi.SarthiForestGreen.copy(alpha = 0.14f)
                                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                module.icon,
                                contentDescription = module.title,
                                tint = when {
                                    isCreatorCard -> HeroPillGoldBg
                                    isSettingsCard -> com.example.ui.sarthi.SarthiForestGreen
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                module.title,
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isCreatorCard) HeroPillGoldBg else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                module.subtitle,
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCreatorCard) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (badge > 0) {
                            Badge(containerColor = SosEmergencyRed) { Text(badge.toString(), color = Color.White) }
                            Spacer(Modifier.width(6.dp))
                        }
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = if (isCreatorCard) HeroPillGoldBg else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            item {
                Spacer(
                    Modifier.height(
                        80.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    )
                )
            }
        }
    }

    if (showPasswordMgmtDialog && canManagePasswords) {
        PasswordManagementDialog(
            actorLevel = accessLevel,
            roleConfig = roleConfig,
            onUpdateRolePassword = onUpdateRolePassword,
            onUpsertSubOption = onUpsertSubOption,
            onDeleteSubOption = onDeleteSubOption,
            onUpdateHodoOptions = onUpdateHodoOptions,
            onDismiss = { showPasswordMgmtDialog = false },
            onShowMessage = onShowMessage
        )
    }
}

private fun isFireTaskCategory(category: String): Boolean {
    val c = category.trim()
    return c.contains("ફાયર") || c.contains("આગ") || c.contains("fire", ignoreCase = true)
}

@Composable
private fun FireAndTaskSubScreen(
    isFireOnly: Boolean,
    session: OfficerSession,
    tasks: List<ForestTaskEntity>,
    onSaveTask: (ForestTaskEntity) -> Unit,
    currentUserId: String = "",
    attendance: List<AttendanceEntity> = emptyList(),
    onShowMessage: (String) -> Unit = {}
) {
    val availableCategories = remember(isFireOnly) {
        if (isFireOnly) {
            listOf("ફાયર મેનેજમેન્ટ", "ફાયર લાઇન", "ફાયર વોચ", "આગ નિયંત્રણ")
        } else {
            ForestCatalogs.taskCategories.filterNot { isFireTaskCategory(it) }.ifEmpty {
                listOf("પેટ્રોલિંગ", "વોટર પોઈન્ટ", "લાયન ટ્રેકિંગ", "નાકા કામગીરી", "અન્ય કામગીરી")
            }
        }
    }
    var showAdd by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var category by remember(availableCategories) { mutableStateOf(availableCategories.first()) }
    var assignedTo by remember { mutableStateOf(session.displayName) }
    var beat by remember { mutableStateOf(session.assignedBeat) }
    var dueDate by remember { mutableStateOf(DateTimeHelper.todayIso()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(
                onClick = {
                    category = availableCategories.first()
                    showAdd = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag(if (isFireOnly) "add_fire_task_button" else "add_general_task_button")
            ) {
                Icon(
                    imageVector = if (isFireOnly) Icons.Filled.LocalFireDepartment else Icons.Filled.AddTask,
                    contentDescription = null,
                    tint = HeaderRoyalGold
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isFireOnly) "નવી ફાયર કામગીરી ઉમેરો" else "નવો ટાસ્ક ઉમેરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (tasks.isEmpty()) {
            item {
                EmptyFieldState(
                    icon = if (isFireOnly) Icons.Filled.LocalFireDepartment else Icons.Filled.TaskAlt,
                    title = if (isFireOnly) "કોઈ ફાયર કામગીરી નથી" else "કોઈ ટાસ્ક નથી",
                    subtitle = if (isFireOnly) {
                        "ફાયર લાઇન સફાઈ, ફાયર વોચ અને આગ નિયંત્રણની કામગીરી અહીં ઉમેરો."
                    } else {
                        "પેટ્રોલિંગ, વોટર પોઈન્ટ, નાકા અને અન્ય બીટ ટાસ્ક અહીં ઉમેરો."
                    }
                )
            }
        } else {
            items(tasks, key = { it.id }) { t ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, HrmsExecBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = t.title,
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = t.status,
                                fontFamily = HeaderEnglishSansFamily,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (t.status == "COMPLETED") StatusPresentGreen else StatusWarningAmber
                            )
                        }
                        Text(
                            text = "${t.category} • ${t.beat} • સોંપેલ: ${t.assignedTo}",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569)
                        )
                        if (t.description.isNotBlank()) {
                            Text(
                                text = t.description,
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = HrmsExecSlateDark
                            )
                        }
                        if (t.dueDate.isNotBlank()) {
                            Text(
                                text = "અંતિમ તારીખ: ${t.dueDate}",
                                fontFamily = HeaderEnglishSansFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF64748B)
                            )
                        }
                        if (t.status != "COMPLETED") {
                            val next = if (t.status == "PENDING") "IN_PROGRESS" else "COMPLETED"
                            FilledTonalButton(
                                onClick = { onSaveTask(t.copy(status = next)) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (next == "IN_PROGRESS") "કામ શરૂ કરો" else "પૂર્ણ જાહેર કરો",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Spacer(
                Modifier.height(
                    80.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                )
            )
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = {
                Text(
                    text = if (isFireOnly) "નવી ફાયર કામગીરી" else "નવો બીટ ટાસ્ક",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(if (isFireOnly) "ફાયર કામગીરીનું શીર્ષક *" else "ટાસ્કનું શીર્ષક *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    GujaratiDropdown("શ્રેણી", category, availableCategories, { category = it })
                    GujaratiDropdown("બીટ", beat, ForestCatalogs.beats, { beat = it })
                    OutlinedTextField(value = assignedTo, onValueChange = { assignedTo = it }, label = { Text("સોંપેલ કર્મચારી") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("અંતિમ તારીખ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("વિગત") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onSaveTask(
                                ForestTaskEntity(
                                    id = "",
                                    ownerUid = "",
                                    title = title.trim(),
                                    description = desc,
                                    category = category,
                                    assignedTo = assignedTo,
                                    beat = beat,
                                    dueDate = dueDate
                                )
                            )
                            title = ""
                            desc = ""
                            showAdd = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("સાચવો", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAdd = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("રદ કરો") }
            }
        )
    }
}


@Composable
private fun ReportCenterSubScreen(
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    diaries: List<DailyDiaryEntity>,
    wildlife: List<WildlifeSightingEntity>,
    waterPoints: List<WaterPointEntity>,
    nakaRecords: List<NakaRecordEntity>,
    incidents: List<IncidentEntity>,
    sosAlerts: List<SosAlertEntity>,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val reportTypes = listOf(
        "૧. દૈનિક હાજરી રિપોર્ટ",
        "૨. માસિક હાજરી રિપોર્ટ",
        "૩. કર્મચારી મુજબ હાજરી",
        "૪. બીટ મુજબ કામગીરી",
        "૫. દૈનિક ડાયરી રિપોર્ટ",
        "૬. વન્યજીવ અવલોકન રિપોર્ટ",
        "૭. એશિયાટિક સિંહ રિપોર્ટ",
        "૮. વોટર પોઈન્ટ રિપોર્ટ",
        "૯. નાકા રજીસ્ટર રિપોર્ટ",
        "૧૦. ઘટના / POR રિપોર્ટ",
        "૧૧. SOS ઇમરજન્સી ઇતિહાસ",
        "૧૨. માસિક કામગીરી સારાંશ"
    )
    var selectedReport by remember { mutableStateOf(reportTypes.first()) }
    var monthFilter by remember { mutableStateOf(DateTimeHelper.currentYearMonth()) }
    var beatFilter by remember { mutableStateOf("બધા") }

    fun buildTable(): Pair<List<String>, List<List<String>>> = when (selectedReport) {
        reportTypes[0], reportTypes[1], reportTypes[2] -> {
            val filtered = attendance.filter { it.date.startsWith(monthFilter) && (beatFilter == "બધા" || it.beat.contains(beatFilter)) }
            listOf("તારીખ", "કર્મચારી", "બીટ", "સ્થિતિ", "ફરજ") to filtered.map { listOf(it.date, it.employeeName, it.beat, it.status, it.dutyAllocation) }
        }
        reportTypes[3], reportTypes[4] -> {
            val filtered = diaries.filter { it.date.startsWith(monthFilter) && (beatFilter == "બધા" || it.post.contains(beatFilter)) }
            listOf("તારીખ", "પોસ્ટ", "કર્મચારી", "રૂટ", "અંતર (km)", "સ્થિતિ") to filtered.map { listOf(it.date, it.post, it.employeeName, it.patrolRoute, it.patrolDistanceKm.toString(), it.workflowStatus) }
        }
        reportTypes[5], reportTypes[6] -> {
            val filtered = wildlife.filter {
                it.date.startsWith(monthFilter) &&
                    (beatFilter == "બધા" || it.beat.contains(beatFilter)) &&
                    (selectedReport != reportTypes[6] || it.species.contains("સિંહ"))
            }
            listOf("તારીખ", "પ્રજાતિ", "કુલ", "નર/માદા/બચ્ચા", "બીટ", "અવલોકનકાર") to filtered.map {
                listOf(it.date, it.species, it.totalCount.toString(), "${it.maleCount}/${it.femaleCount}/${it.cubsCount}", it.beat, it.observerName)
            }
        }
        reportTypes[7] -> {
            val filtered = waterPoints.filter { beatFilter == "બધા" || it.beat.contains(beatFilter) }
            listOf("કુંડનું નામ", "બીટ", "પાણીનું સ્તર", "તપાસ તારીખ", "તપાસ કરનાર") to filtered.map {
                listOf(it.name, it.beat, WaterLevel.safeValueOf(it.waterLevel).gujaratiLabel, it.inspectionDate, it.inspectorName)
            }
        }
        reportTypes[8] -> {
            val filtered = nakaRecords.filter { it.date.startsWith(monthFilter) }
            listOf("તારીખ", "વાહન નંબર", "પ્રકાર", "મુલાકાતી", "પ્રવેશ", "બહાર") to filtered.map {
                listOf(it.date, it.vehicleNumber, it.vehicleType, it.visitorCount.toString(), it.entryTime, it.exitTime)
            }
        }
        reportTypes[9] -> {
            listOf("સમય", "ઘટના પ્રકાર", "સ્થળ", "શ્રેણી", "POR નંબર", "કર્મચારી") to incidents.map {
                listOf(it.dateTime, it.incidentType, it.location, it.recordCategory, it.porNumber, it.reportingStaff)
            }
        }
        reportTypes[10] -> {
            listOf("સમય", "શ્રેણી", "કર્મચારી", "સ્થિતિ", "GPS") to sosAlerts.map {
                listOf(it.dateTime, it.category, it.reportingStaff, it.status, "${it.latitude},${it.longitude}")
            }
        }
        else -> {
            listOf("વિભાગ", "કુલ રેકોર્ડ ($monthFilter)") to listOf(
                listOf("કુલ કર્મચારીઓ", employees.size.toString()),
                listOf("માસિક હાજરી નોંધ", attendance.count { it.date.startsWith(monthFilter) }.toString()),
                listOf("દૈનિક ડાયરી", diaries.count { it.date.startsWith(monthFilter) }.toString()),
                listOf("વન્યજીવ અવલોકન", wildlife.count { it.date.startsWith(monthFilter) }.toString()),
                listOf("વોટર પોઈન્ટ", waterPoints.size.toString()),
                listOf("નાકા એન્ટ્રી", nakaRecords.count { it.date.startsWith(monthFilter) }.toString()),
                listOf("ઘટના / POR", incidents.size.toString()),
                listOf("SOS એલર્ટ", sosAlerts.size.toString())
            )
        }
    }

    val xlsxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        if (uri != null) {
            runCatching {
                val (h, r) = buildTable()
                context.contentResolver.openOutputStream(uri)?.use { ReportAndExportEngine.writeXlsxReport(it, "Khodiyar_Report", h, r) }
                onShowMessage("Excel (.xlsx) રિપોર્ટ સફળતાપૂર્વક સેવ થયો.")
            }.onFailure { onShowMessage("Excel એક્સપોર્ટમાં ભૂલ આવી.") }
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                val (h, r) = buildTable()
                context.contentResolver.openOutputStream(uri)?.use { ReportAndExportEngine.writeCsvReport(it, h, r) }
                onShowMessage("CSV રિપોર્ટ સફળતાપૂર્વક સેવ થયો.")
            }.onFailure { onShowMessage("CSV એક્સપોર્ટમાં ભૂલ આવી.") }
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            runCatching {
                val (h, r) = buildTable()
                context.contentResolver.openOutputStream(uri)?.use {
                    ReportAndExportEngine.writePdfReport(context, it, selectedReport, "મહિનો: $monthFilter | બીટ: $beatFilter", h, r)
                }
                onShowMessage("PDF રિપોર્ટ સફળતાપૂર્વક સેવ થયો.")
            }.onFailure { onShowMessage("PDF એક્સપોર્ટમાં ભૂલ આવી.") }
        }
    }

    val previewTable = remember(selectedReport, monthFilter, beatFilter, employees, attendance, diaries, wildlife, waterPoints, nakaRecords, incidents, sosAlerts) {
        buildTable()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("માસિક રિપોર્ટ અને એક્સપોર્ટ સેન્ટર", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                GujaratiDropdown("રિપોર્ટનો પ્રકાર (12 વિકલ્પો)", selectedReport, reportTypes, { selectedReport = it })
                OutlinedTextField(value = monthFilter, onValueChange = { monthFilter = it }, label = { Text("મહિનો / તારીખ ફિલ્ટર (YYYY-MM)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                GujaratiDropdown("બીટ ફિલ્ટર", beatFilter, listOf("બધા") + ForestCatalogs.beats, { beatFilter = it })
                Text("મળેલ કુલ રેકોર્ડ: ${previewTable.second.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { xlsxLauncher.launch("Khodiyar_${monthFilter}.xlsx") }, modifier = Modifier.weight(1f)) { Text("Excel") }
                    OutlinedButton(onClick = { csvLauncher.launch("Khodiyar_${monthFilter}.csv") }, modifier = Modifier.weight(1f)) { Text("CSV") }
                    OutlinedButton(onClick = { pdfLauncher.launch("Khodiyar_${monthFilter}.pdf") }, modifier = Modifier.weight(1f)) { Text("PDF") }
                }
            }
        }
        Spacer(Modifier.height(76.dp))
    }
}

@Composable
private fun BackupSyncSubScreen(
    session: OfficerSession,
    syncState: SyncState,
    pendingSyncCount: Int,
    lastSyncError: String?,
    isSyncing: Boolean,
    syncProgress: SyncProgress?,
    realtimeSyncActive: Boolean,
    localStaffCount: Int,
    cloudStaffCount: Int?,
    realtimeSyncError: String?,
    onManualSync: () -> Unit,
    onRestoreCloud: () -> Unit,
    onCancelSync: () -> Unit,
    onCancelAndRetrySync: () -> Unit,
    onBuildBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit,
    onSwitchToCloudMode: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val fbConfig = remember(context) { FirebaseSafeAccess.getConfigInfo(context) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onBuildBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    onShowMessage("લોકલ JSON બેકઅપ ફાઇલ સુરક્ષિત રીતે સેવ થઈ.")
                }.onFailure { onShowMessage("બેકઅપ એક્સપોર્ટમાં ભૂલ આવી.") }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                onRestoreBackupJson(text)
            }.onFailure { onShowMessage("બેકઅપ ફાઇલ વાંચવામાં ભૂલ આવી.") }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (session.localMode) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("લોકલ મોડ (ઓફલાઇન સ્ટોરેજ)", style = MaterialTheme.typography.titleMedium)
                        SyncStatusPill(syncState = syncState, pendingCount = pendingSyncCount, onClick = onManualSync)
                    }
                    Text(
                        text = "અસિંક (Pending) રેકોર્ડ: $pendingSyncCount — Google લોગિન કરતાં તમામ ડેટા આપમેળે ક્લાઉડમાં અપલોડ થશે.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "તમારો તમામ ડેટા આ ફોનના સુરક્ષિત લોકલ ડેટાબેઝમાં સચવાય છે. ક્લાઉડ સિંક ચાલુ કરવા માટે પહેલા નીચેથી JSON બેકઅપ સાચવીને Google વડે લોગિન કરો.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Button(onClick = onSwitchToCloudMode, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Login, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Google લોગિન (ક્લાઉડ મોડ) પર જાઓ")
                    }
                }
            }
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("ક્લાઉડ સિંક્રોનાઇઝેશન", style = MaterialTheme.typography.titleMedium)
                        SyncStatusPill(syncState = syncState, pendingCount = pendingSyncCount, onClick = onManualSync)
                    }
                    val combinedError = realtimeSyncError?.takeIf { it.isNotBlank() } ?: lastSyncError?.takeIf { it.isNotBlank() }
                    if (realtimeSyncActive && realtimeSyncError.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("realtime_sync_badge")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(StatusPresentGreen)
                            )
                            Text(
                                text = "લાઇવ રિયલ-ટાઇમ સિંક સક્રિય (onSnapshot • Global Shared)",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusPresentGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (!realtimeSyncError.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("realtime_sync_error_badge")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(SosEmergencyRed)
                            )
                            Text(
                                text = "લાઇવ સિંક એરર (onSnapshot)",
                                style = MaterialTheme.typography.labelSmall,
                                color = SosEmergencyRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text("છેલ્લું સિંક: ${DateTimeHelper.formatTimestamp(session.lastSyncTimeMillis)}", style = MaterialTheme.typography.bodySmall)
                    Text("અસિંક (Pending) રેકોર્ડ: $pendingSyncCount (ક્યારેય ડિલીટ થતા નથી)", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "Firebase: ${fbConfig.projectId} • DB: ${fbConfig.databaseId}" +
                            if (fbConfig.isAutoDefaultFallback) " (auto)" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("firebase_config_info_text")
                    )

                    // Live Debug Status Box (Cloud vs Local Staff Count + Shared Path + Errors)
                    Surface(
                        color = if (combinedError != null) SosEmergencyContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_sync_debug_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "લાઇવ સિંક સ્ટેટસ (Global Shared DB)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Cloud Staff Count: ${cloudStaffCount?.toString() ?: "—"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (cloudStaffCount != null) StatusPresentGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("cloud_staff_count_text")
                                )
                                Text(
                                    text = "Local Staff Count: $localStaffCount",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("local_staff_count_text")
                                )
                            }
                            Text(
                                text = "પાથ: /staff • /attendance • /diary • /waterpoints • /sightings",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (realtimeSyncError != null && realtimeSyncError.isNotBlank()) {
                                Text(
                                    text = "Listener Error: $realtimeSyncError",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SosEmergencyRed,
                                    modifier = Modifier.testTag("realtime_listener_error_text")
                                )
                            }
                        }
                    }

                    if (!lastSyncError.isNullOrBlank()) {
                        val needsRelogin = lastSyncError.contains("PERMISSION_DENIED") ||
                            lastSyncError.contains("UNAUTHENTICATED")
                        val extractedCode = remember(lastSyncError) {
                            Regex("\\[([A-Z0-9_\\-]+)]").find(lastSyncError)?.groupValues?.getOrNull(1)
                        }
                        Surface(
                            color = SosEmergencyContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("sync_error_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!extractedCode.isNullOrBlank()) {
                                    Surface(
                                        color = SosEmergencyRed.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "Error Code: $extractedCode",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SosEmergencyRed,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.ErrorOutline,
                                        contentDescription = "સિંક ભૂલ",
                                        tint = SosEmergencyRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = lastSyncError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SosEmergencyRed,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(lastSyncError))
                                            onShowMessage("ભૂલની વિગત કોપી થઈ ગઈ.")
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("કોપી કરો", style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (needsRelogin) {
                                        Button(
                                            onClick = onSwitchToCloudMode,
                                            colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("ફરી લોગિન", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onManualSync,
                        enabled = !isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("manual_cloud_sync_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.Sync, contentDescription = null)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSyncing) "સિંક થઈ રહ્યું છે... (મહત્તમ 15 સે.)" else "અત્યારે ક્લાઉડ સિંક કરો (Firestore)")
                    }

                    if (isSyncing && syncProgress != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_progress_container"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = {
                                    (syncProgress.current.toFloat() / syncProgress.total.coerceAtLeast(1))
                                        .coerceIn(0f, 1f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                            Text(
                                text = "સિંક થઈ રહ્યું છે: ${syncProgress.current}/${syncProgress.total} — ${syncProgress.label} (${syncProgress.transport})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.testTag("sync_progress_text")
                            )
                        }
                    }

                    if (isSyncing) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onCancelSync,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SosEmergencyRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_sync_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("રદ કરો", maxLines = 1)
                            }
                            Button(
                                onClick = onCancelAndRetrySync,
                                colors = ButtonDefaults.buttonColors(containerColor = StatusWarningAmber),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_and_retry_sync_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ફરી પ્રયાસ કરો", maxLines = 1)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onRestoreCloud,
                        enabled = !isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("restore_cloud_button")
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ક્લાઉડમાંથી ડેટા રિસ્ટોર કરો")
                    }
                    Text(
                        text = "સુરક્ષા: મોટી PDF/ફોટા અનલિમિટેડ સાઈઝમાં સીધા Firebase Storage (અથવા ઓફલાઇન લોકલ સ્ટોરેજ) માં સચવાય છે અને Firestore માં ફક્ત મેટાડેટા/URL સિંક થાય છે.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("મેન્યુઅલ JSON બેકઅપ અને રિસ્ટોર", style = MaterialTheme.typography.titleMedium)
                Button(
                    onClick = { exportJsonLauncher.launch("Khodiyar_Backup_${DateTimeHelper.todayIso()}.json") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("બેકઅપ ફાઇલ સેવ કરો (.json)")
                }
                OutlinedButton(
                    onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("બેકઅપ ફાઇલમાંથી રિસ્ટોર કરો")
                }
            }
        }
        Spacer(Modifier.height(76.dp))
    }
}

@Composable
private fun ProfileSettingsSubScreen(
    session: OfficerSession,
    canManagePasswords: Boolean = false,
    onSaveRolePin: (Boolean, String) -> Unit,
    onSaveProfile: (String, UserRole, String, String, String, String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onTestGeminiApiKey: (String, (Boolean, String) -> Unit) -> Unit,
    onSignOut: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var displayName by remember(session.displayName) { mutableStateOf(session.displayName) }
    var selectedRole by remember(session.role) { mutableStateOf(session.role) }
    var assignedBeat by remember(session.assignedBeat) { mutableStateOf(session.assignedBeat) }
    var mobile by remember(session.mobileNumber) { mutableStateOf(session.mobileNumber) }
    var foresterPhone by remember(session.foresterPhone) { mutableStateOf(session.foresterPhone) }
    var rfoPhone by remember(session.rfoPhone) { mutableStateOf(session.rfoPhone) }
    var geminiApiKeyInput by remember { mutableStateOf("") }
    var showApiKeyText by remember { mutableStateOf(false) }
    var isTestingApiKey by remember { mutableStateOf(false) }
    var apiKeyTestResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var pendingPinRole by remember { mutableStateOf<UserRole?>(null) }
    var resetPinTargetForester by remember { mutableStateOf<Boolean?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("સ્ટાફ પ્રોફાઇલ અને ભૂમિકા સેટિંગ્સ", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("પૂરું નામ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                GujaratiDropdown(
                    label = "ભૂમિકા (તમામ માટે 4-અંક PIN સુરક્ષા)",
                    selectedValue = selectedRole.gujaratiTitle,
                    options = UserRole.entries.map { it.gujaratiTitle },
                    onSelected = { label ->
                        val target = UserRole.entries.first { it.gujaratiTitle == label }
                        if (target != session.role && PinSecurityHelper.requiresPin(target)) {
                            pendingPinRole = target
                        } else {
                            selectedRole = target
                            assignedBeat = target.defaultBeat
                        }
                    }
                )
                GujaratiDropdown(
                    label = "ફાળવેલ બીટ / પોસ્ટ",
                    selectedValue = ForestCatalogs.normalizeBeatName(assignedBeat),
                    options = ForestCatalogs.assignedBeats,
                    onSelected = { assignedBeat = it }
                )
                OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("મોબાઇલ નંબર") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = foresterPhone, onValueChange = { foresterPhone = it }, label = { Text("વનપાલ SOS નંબર") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = rfoPhone, onValueChange = { rfoPhone = it }, label = { Text("RFO SOS નંબર") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { onSaveProfile(displayName, selectedRole, assignedBeat, mobile, foresterPhone, rfoPhone) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("સેટિંગ્સ સાચવો") }
            }
        }

        // 4-Digit Role PIN Security Management Card — STRICTLY hidden for વનરક્ષક, સ્ટાફ & ફક્ત વાચન સભ્ય
        if (canManagePasswords && PinSecurityHelper.isForesterPinTier(session.role)) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("4-અંકની PIN સુરક્ષા વ્યવસ્થા", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "અધિકારી / વનપાલ: ${if (session.foresterPinHash.isNotBlank()) "સુરક્ષિત (PIN સેટ છે)" else "સેટ નથી"}\nઅન્ય સ્ટાફ (ગાર્ડ/નાકા/ટ્રેકર/લેબર): ${if (session.beatGuardPinHash.isNotBlank()) "સુરક્ષિત (PIN સેટ છે)" else "સેટ નથી"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { resetPinTargetForester = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("અધિકારી/વનપાલ PIN", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { resetPinTargetForester = false },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("સ્ટાફ PIN બદલો", maxLines = 1)
                        }
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("ડાર્ક મોડ (નાઇટ પેટ્રોલ થીમ)", style = MaterialTheme.typography.titleSmall)
                    Text("રાત્રિ પેટ્રોલિંગ માટે આંખોને અનુકૂળ ડાર્ક થીમ", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = session.darkMode, onCheckedChange = onToggleDarkMode)
            }
        }

        if (PinSecurityHelper.isForesterPinTier(session.role)) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, HrmsOfficialGold.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(HrmsOfficialGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                tint = HrmsOfficialGold,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gemini AI API Key (માત્ર વનપાલ માટે)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HrmsOfficialGreen
                            )
                            Text(
                                text = "AES-256-GCM એન્ક્રિપ્ટેડ • app_config/ai_settings",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "અહીં સેવ કરેલી Key એન્ક્રિપ્ટ થઈને ક્લાઉડમાં સચવાય છે અને તમામ બીટ ગાર્ડ, ટ્રેકર અને સ્ટાફના ફોનમાં આપમેળે AI સક્રિય થઈ જાય છે.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        color = if (session.isGeminiKeyConfigured) {
                            HrmsOfficialGreen.copy(alpha = 0.1f)
                        } else {
                            Color(0xFFFFF3E0)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (session.isGeminiKeyConfigured) Icons.Filled.VerifiedUser else Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = if (session.isGeminiKeyConfigured) HrmsOfficialGreen else Color(0xFFB26A00),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (session.isGeminiKeyConfigured) {
                                    "સ્થિતિ: AI Key સુરક્ષિત રીતે સેટ છે ✓ (તમામ સ્ટાફ માટે સક્રિય)"
                                } else {
                                    "સ્થિતિ: AI Key હજી સેટ નથી — નીચે નવી Key દાખલ કરો"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (session.isGeminiKeyConfigured) HrmsOfficialGreen else Color(0xFF8C5300),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    OutlinedTextField(
                        value = geminiApiKeyInput,
                        onValueChange = {
                            geminiApiKeyInput = it
                            apiKeyTestResult = null
                        },
                        label = { Text("નવી Gemini API Key (AIza...)") },
                        placeholder = {
                            Text(if (session.isGeminiKeyConfigured) "બદલવા માટે નવી Key લખો..." else "AIza... અહીં પેસ્ટ કરો")
                        },
                        singleLine = true,
                        visualTransformation = if (showApiKeyText) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showApiKeyText = !showApiKeyText },
                                modifier = Modifier.testTag("settings_toggle_key_visibility_btn")
                            ) {
                                Icon(
                                    imageVector = if (showApiKeyText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showApiKeyText) "API Key છુપાવો" else "API Key બતાવો",
                                    tint = HrmsOfficialGreen
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_gemini_api_key_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val trimmed = geminiApiKeyInput.trim()
                                if (trimmed.isNotBlank()) {
                                    onSaveGeminiApiKey(trimmed)
                                    geminiApiKeyInput = ""
                                    showApiKeyText = false
                                    apiKeyTestResult = null
                                } else {
                                    onShowMessage("કૃપા કરીને પહેલા માન્ય Gemini API Key દાખલ કરો.")
                                }
                            },
                            enabled = geminiApiKeyInput.isNotBlank() && !isTestingApiKey,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HrmsOfficialGreen,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_save_gemini_key_btn")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = HrmsOfficialGold)
                            Spacer(Modifier.width(6.dp))
                            Text("સેવ કરો", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                if (!isTestingApiKey) {
                                    isTestingApiKey = true
                                    apiKeyTestResult = null
                                    onTestGeminiApiKey(geminiApiKeyInput.trim()) { ok, msg ->
                                        isTestingApiKey = false
                                        apiKeyTestResult = ok to msg
                                    }
                                }
                            },
                            enabled = !isTestingApiKey && (geminiApiKeyInput.isNotBlank() || session.isGeminiKeyConfigured),
                            border = BorderStroke(1.dp, HrmsOfficialGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_test_gemini_key_btn")
                        ) {
                            if (isTestingApiKey) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = HrmsOfficialGreen
                                )
                            } else {
                                Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp), tint = HrmsOfficialGreen)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Test Key", color = HrmsOfficialGreen, fontWeight = FontWeight.Bold)
                        }
                    }

                    apiKeyTestResult?.let { (ok, msg) ->
                        Surface(
                            color = if (ok) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (ok) ForestLeafGreen else SosEmergencyRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_test_key_result_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (ok) ForestLeafGreen else SosEmergencyRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) HrmsOfficialGreen else Color(0xFF8B0000),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (session.isGeminiKeyConfigured) {
                        TextButton(
                            onClick = {
                                geminiApiKeyInput = ""
                                showApiKeyText = false
                                apiKeyTestResult = null
                                onSaveGeminiApiKey("")
                            },
                            modifier = Modifier
                                .align(Alignment.End)
                                .heightIn(min = 48.dp)
                                .testTag("settings_remove_gemini_key_btn")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = SosEmergencyRed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ક્લાઉડમાંથી Key દૂર કરો", color = SosEmergencyRed)
                        }
                    }
                }
            }
        } else {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (session.isGeminiKeyConfigured) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                        contentDescription = null,
                        tint = if (session.isGeminiKeyConfigured) HrmsOfficialGreen else Color(0xFFB26A00)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Navin AI ક્લાઉડ કી સ્થિતિ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (session.isGeminiKeyConfigured) {
                                "વનપાલ દ્વારા સુરક્ષિત રીતે સેટ કરેલ છે ✓"
                            } else {
                                "હજી સેટ નથી — કૃપા કરીને વનપાલ (Super Admin) ને સેટ કરવા જણાવો."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (session.localMode) Icons.Filled.PhoneAndroid else Icons.Filled.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (session.localMode) "હાલનો મોડ: લોકલ મોડ (માત્ર ફોન)" else "હાલનો મોડ: ક્લાઉડ મોડ (Google Sign-In)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = if (session.localMode) "ડેટા ઓફલાઇન સચવાય છે. નીચેથી મોડ બદલી શકાશે." else "તમામ ડેટા Firestore ક્લાઉડમાં સિંક થાય છે.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Button(
            onClick = onSignOut,
            colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("logout_button")
        ) {
            Icon(Icons.Filled.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (session.localMode) "લોકલ મોડ બંધ કરો / મોડ બદલો" else "સુરક્ષિત લોગઆઉટ કરો")
        }
        Spacer(Modifier.height(24.dp))
    }

    val targetRole = pendingPinRole
    if (targetRole != null) {
        val isForesterTier = PinSecurityHelper.isForesterPinTier(targetRole)
        val existingHash = if (isForesterTier) session.foresterPinHash else session.beatGuardPinHash
        com.example.ui.components.RolePinLockDialog(
            targetRole = targetRole,
            existingPinHash = existingHash,
            onDismiss = { pendingPinRole = null },
            onPinVerified = {
                selectedRole = targetRole
                assignedBeat = targetRole.defaultBeat
                pendingPinRole = null
                onShowMessage("PIN ચકાસાયો — ભૂમિકા બદલીને 'સેટિંગ્સ સાચવો' દબાવો.")
            },
            onPinCreated = { newPin ->
                onSaveRolePin(isForesterTier, newPin)
                selectedRole = targetRole
                assignedBeat = targetRole.defaultBeat
                pendingPinRole = null
            }
        )
    }

    val resetForester = resetPinTargetForester
    if (resetForester != null) {
        com.example.ui.components.RolePinLockDialog(
            targetRole = if (resetForester) UserRole.FORESTER else UserRole.BEAT_1_GUARD,
            existingPinHash = "", // Force new PIN setup by authenticated Forester
            onDismiss = { resetPinTargetForester = null },
            onPinVerified = { resetPinTargetForester = null },
            onPinCreated = { newPin ->
                onSaveRolePin(resetForester, newPin)
                resetPinTargetForester = null
            }
        )
    }
}
