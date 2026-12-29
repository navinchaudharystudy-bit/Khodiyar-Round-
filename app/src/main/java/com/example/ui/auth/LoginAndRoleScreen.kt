package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.local.EmployeeEntity
import com.example.data.model.ForestCatalogs
import com.example.data.model.UserRole
import com.example.data.preferences.OfficerSession
import com.example.data.preferences.SavedProfilePreset
import com.example.ui.components.GujaratiDropdown
import com.example.ui.theme.*
import com.example.util.PinSecurityHelper

private val LoginBrightGold = Color(0xFFFACC15)
private val LoginSlateText = Color(0xFF475569)
private val LoginMutedText = Color(0xFF64748B)

/**
 * Clean, official Gujarat Forest Department Login Screen.
 * Supports direct native mobile Gmail ID sign-in via Jetpack Credential Manager (no web browser redirect, no 4-digit PIN tab).
 */
@Composable
fun AuthLoginScreen(
    onAuthSuccess: () -> Unit,
    onContinueLocalMode: () -> Unit = {},
    savedSession: OfficerSession = OfficerSession(),
    onPinLoginSuccess: (
        newPinHashOrNull: String?,
        displayName: String?,
        role: UserRole?,
        forceResetPin: Boolean
    ) -> Unit = { _, _, _, _ -> onContinueLocalMode() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isCheckingSession = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingSession = false
            },
            onAuthError = { msg ->
                isCheckingSession = false
                errorMessage = msg
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            },
            scope = scope
        )
    }

    Scaffold(
        containerColor = HrmsExecBg,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Official Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(238.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_girnar_hero_1796784662433),
                    contentDescription = "ગુજરાત વન વિભાગ",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    HeaderDeepGreen.copy(alpha = 0.40f),
                                    HeaderDeepGreen.copy(alpha = 0.88f),
                                    HeaderDeepGreen
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_khodiyar_app_logo),
                        contentDescription = "Khodiyar Round એપ લોગો",
                        modifier = Modifier
                            .size(80.dp)
                            .clip(RoundedCornerShape(20.dp)),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "ગુજરાત વન વિભાગ",
                        style = TextStyle(
                            fontFamily = GujaratiFontFamily,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = LoginBrightGold,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(0f, 2f),
                                blurRadius = 6f
                            ),
                            lineHeight = 32.sp
                        ),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Khodiyar Round",
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.2.sp,
                            color = Color.White,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(0f, 2f),
                                blurRadius = 6f
                            ),
                            lineHeight = 28.sp
                        ),
                        textAlign = TextAlign.Center
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(HeaderRoyalGold, HeroPillGoldBg, HeaderRoyalGold)
                            )
                        )
                )
            }

            // 2. Clean Government Login Card + Role Overview Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, HrmsExecBorder),
                    shadowElevation = 3.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = HrmsOfficialGreen.copy(alpha = 0.12f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "અધિકૃત લોગિન",
                                        tint = HeaderDeepGreen,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "અધિકૃત વન સ્ટાફ લોગિન",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen
                            )
                        }

                        Text(
                            text = "તમારા Gmail ID થી સીધું લોગિન કરો અને તમામ રેકોર્ડ સુરક્ષિત રાખો.",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = LoginSlateText,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (errorMessage != null) {
                            val certInfo = remember(context) { getInstalledAppFingerprints(context) }
                            val clipboard = remember(context) {
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            }
                            val showFingerprintCard = isCertificateMismatchError(errorMessage) && certInfo != null
                            Surface(
                                color = HrmsExecRoseBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HeaderSosRed.copy(alpha = 0.30f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_error_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ErrorOutline,
                                            contentDescription = "ભૂલ",
                                            tint = HeaderSosRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = errorMessage.orEmpty(),
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp,
                                            color = HrmsExecRoseText
                                        )
                                    }

                                    if (showFingerprintCard && certInfo != null) {
                                        Surface(
                                            color = Color.White,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("cert_fingerprint_fix_card")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Firebase SHA Fix (${AppCertificateInfo.FIREBASE_PROJECT_ID})",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = HeaderDeepGreen
                                                )
                                                Text(
                                                    text = "Package: ${certInfo.packageName}",
                                                    fontSize = 10.5.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = Color(0xFF1E293B)
                                                )
                                                Text(
                                                    text = "SHA-1 (આ APK): ${certInfo.sha1}",
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = Color(0xFF1E293B)
                                                )
                                                Text(
                                                    text = "SHA-256 (આ APK): ${certInfo.sha256}",
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = Color(0xFF1E293B)
                                                )
                                                if (!certInfo.matchesGoogleServicesJson) {
                                                    Text(
                                                        text = "⚠️ google-services.json માં ફક્ત ${AppCertificateInfo.GOOGLE_SERVICES_REGISTERED_SHA1.take(17)}... છે — આ APK નું SHA-1/SHA-256 ઉમેરી નવું google-services.json મૂકો.",
                                                        fontFamily = GujaratiFontFamily,
                                                        fontSize = 11.sp,
                                                        lineHeight = 16.sp,
                                                        color = HeaderSosRed
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            clipboard?.setPrimaryClip(ClipData.newPlainText("SHA-1", certInfo.sha1))
                                                            Toast.makeText(context, "SHA-1 કોપી થઈ ગયો!", Toast.LENGTH_SHORT).show()
                                                        },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("copy_sha1_button"),
                                                        contentPadding = PaddingValues(horizontal = 6.dp)
                                                    ) {
                                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Copy SHA-1", fontSize = 11.sp, maxLines = 1)
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            clipboard?.setPrimaryClip(ClipData.newPlainText("SHA-256", certInfo.sha256))
                                                            Toast.makeText(context, "SHA-256 કોપી થઈ ગયો!", Toast.LENGTH_SHORT).show()
                                                        },
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(48.dp)
                                                            .testTag("copy_sha256_button"),
                                                        contentPadding = PaddingValues(horizontal = 6.dp)
                                                    ) {
                                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Copy SHA-256", fontSize = 11.sp, maxLines = 1)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Contextual fallback ONLY shown after an error so main UI stays completely clean
                                    OutlinedButton(
                                        onClick = {
                                            errorMessage = null
                                            isLoading = true
                                            onGoogleBrowserRedirectClicked(
                                                context = context,
                                                onAuthSuccess = {
                                                    isLoading = false
                                                    onAuthSuccess()
                                                },
                                                onAuthError = { err ->
                                                    isLoading = false
                                                    errorMessage = err
                                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                                },
                                                onAuthCancelled = { hint ->
                                                    isLoading = false
                                                    val text = hint ?: "બ્રાઉઝર લોગિન રદ થયું [WEB_CONTEXT_CANCELED]"
                                                    errorMessage = text
                                                    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                                                },
                                                scope = scope
                                            )
                                        },
                                        enabled = !isLoading,
                                        border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.5f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = HeaderDeepGreen),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("error_fallback_browser_signin_btn")
                                    ) {
                                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "બ્રાઉઝર દ્વારા લોગિન કરો (વૈકલ્પિક)",
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))

                        // Single Primary Button: Native Google (Gmail) Account Picker
                        Button(
                            onClick = {
                                errorMessage = null
                                isLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    },
                                    scope = scope,
                                    onAuthCancelled = { hint ->
                                        isLoading = false
                                        val msg = hint ?: "Google લોગિન વિન્ડો બંધ થઈ અથવા રદ થઈ [GET_CREDENTIAL_CANCELLED]"
                                        errorMessage = msg
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    },
                                    allowBrowserFallback = false
                                )
                            },
                            enabled = !isLoading && !isCheckingSession,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeaderDeepGreen,
                                contentColor = Color.White,
                                disabledContainerColor = HeaderDeepGreen.copy(alpha = 0.72f),
                                disabledContentColor = Color.White
                            ),
                            elevation = ButtonDefaults.buttonElevation(
                                defaultElevation = 4.dp,
                                pressedElevation = 2.dp
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("google_sign_in_button")
                        ) {
                            if (isLoading || isCheckingSession) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "લોગિન થઈ રહ્યું છે...",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            } else {
                                GoogleColorBadgeIcon(modifier = Modifier.size(26.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Google (Gmail) થી લોગિન કરો",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Text(
                            text = "એકવાર લોગિન કર્યા પછી વારંવાર લોગિન કરવાની જરૂર રહેશે નહીં.",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = LoginMutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Bottom Role Structure Security Overview Box (Preserved)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = HeroPillGoldBg.copy(alpha = 0.24f),
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = "સુરક્ષા",
                                tint = HeaderDeepGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Khodiyar Round - ભૂમિકા આધારિત સુરક્ષા",
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen
                            )
                        }
                        Text(
                            text = "• અધિકારી / વનપાલ • દુબડી, સામુદ્રી, વિછૂડા બીટ ગાર્ડ\n• નાકા ગાર્ડ • ટ્રેકર • લેબર",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF1E293B),
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Standard multi-color Google 'G' mark rendered crisply inside a white circular badge.
 */
@Composable
private fun GoogleColorBadgeIcon(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color.White,
        shadowElevation = 1.dp
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
        ) {
            val strokeWidth = size.minDimension * 0.22f
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)

            // Red top arc
            drawArc(
                color = Color(0xFFEA4335),
                startAngle = -140f,
                sweepAngle = 105f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            )
            // Yellow left arc
            drawArc(
                color = Color(0xFFFBBC05),
                startAngle = 140f,
                sweepAngle = 82f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            )
            // Green bottom arc
            drawArc(
                color = Color(0xFF34A853),
                startAngle = 42f,
                sweepAngle = 98f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            )
            // Blue right arc
            drawArc(
                color = Color(0xFF4285F4),
                startAngle = -12f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
            )
            // Blue horizontal crossbar
            drawLine(
                color = Color(0xFF4285F4),
                start = Offset(size.width * 0.50f, size.height * 0.50f),
                end = Offset(size.width - inset * 0.35f, size.height * 0.50f),
                strokeWidth = strokeWidth * 0.92f,
                cap = StrokeCap.Butt
            )
        }
    }
}

/**
 * First-time Gmail login profile & 2-column role selection step.
 */
@Composable
fun RoleSetupScreen(
    initialEmail: String,
    initialDisplayName: String,
    isLocalMode: Boolean = false,
    currentSession: OfficerSession,
    savedEmployees: List<EmployeeEntity> = emptyList(),
    onSaveRolePin: (isForester: Boolean, plainPin: String) -> Unit,
    onSaveProfile: (
        displayName: String,
        role: UserRole,
        assignedBeat: String,
        mobileNumber: String,
        foresterPhone: String,
        rfoPhone: String
    ) -> Unit,
    onSignOut: () -> Unit
) {
    var displayName by remember {
        mutableStateOf(currentSession.displayName.ifBlank { initialDisplayName })
    }
    var selectedRole by remember { mutableStateOf(currentSession.role) }
    var assignedBeat by remember {
        mutableStateOf(
            ForestCatalogs.normalizeBeatName(
                currentSession.assignedBeat.ifBlank { selectedRole.defaultBeat }
            )
        )
    }
    var mobileNumber by remember { mutableStateOf(currentSession.mobileNumber) }
    var selectedQuickStaffLabel by remember { mutableStateOf("નવું નામ / નંબર લખો") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val savedStaffPresets = remember(currentSession.savedProfiles, savedEmployees) {
        val merged = linkedMapOf<String, SavedProfilePreset>()
        currentSession.savedProfiles.forEach { preset ->
            val key = preset.displayName.trim().lowercase()
            if (key.isNotBlank()) merged[key] = preset
        }
        savedEmployees.filter { it.status == "ACTIVE" }.forEach { emp ->
            val key = emp.name.trim().lowercase()
            if (key.isNotBlank() && !merged.containsKey(key)) {
                merged[key] = SavedProfilePreset(
                    displayName = emp.name.trim(),
                    mobileNumber = emp.mobileNumber.trim(),
                    role = inferRoleFromEmployee(emp),
                    assignedBeat = ForestCatalogs.normalizeBeatName(emp.effectiveBeat())
                )
            }
        }
        merged.values.toList()
    }

    var unlockedForester by remember { mutableStateOf(false) }
    var unlockedBeatGuard by remember { mutableStateOf(false) }
    var pendingPinRole by remember { mutableStateOf<UserRole?>(null) }
    var saveAfterPinUnlock by remember { mutableStateOf(false) }

    fun roleRequiresExistingPin(role: UserRole): Boolean {
        val hash = if (PinSecurityHelper.isForesterPinTier(role)) {
            currentSession.foresterPinHash
        } else {
            currentSession.beatGuardPinHash
        }
        if (hash.isBlank()) return false
        return if (PinSecurityHelper.isForesterPinTier(role)) !unlockedForester else !unlockedBeatGuard
    }

    fun selectRole(role: UserRole) {
        if (roleRequiresExistingPin(role)) {
            saveAfterPinUnlock = false
            pendingPinRole = role
        } else {
            selectedRole = role
            assignedBeat = role.defaultBeat
        }
    }

    Scaffold(
        containerColor = HrmsExecBg,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = HeaderDeepGreen,
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_khodiyar_app_logo),
                                contentDescription = "Khodiyar Round એપ લોગો",
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(11.dp)),
                                contentScale = ContentScale.Fit
                            )
                            Column {
                                Text(
                                    text = "પ્રોફાઇલ અને ભૂમિકા પસંદ કરો",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = LoginBrightGold
                                )
                                Text(
                                    text = initialEmail.ifBlank { "ગુજરાત વન વિભાગ - ખોડિયાર રાઉન્ડ" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White)
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = "લોગઆઉટ", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("લોગઆઉટ", fontFamily = GujaratiFontFamily, maxLines = 1)
                        }
                    }
                }

                // Name, Mobile & Beat Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HrmsExecBorder),
                    color = Color.White
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (savedStaffPresets.isNotEmpty()) {
                            val quickOptions = remember(savedStaffPresets) {
                                listOf("નવું નામ / નંબર લખો") + savedStaffPresets.map { p ->
                                    if (p.mobileNumber.isNotBlank()) "${p.displayName} (${p.mobileNumber})" else p.displayName
                                }
                            }
                            GujaratiDropdown(
                                label = "સેવ કરેલ સ્ટાફમાંથી પસંદ કરો",
                                selectedValue = selectedQuickStaffLabel,
                                options = quickOptions,
                                onSelected = { label ->
                                    selectedQuickStaffLabel = label
                                    val idx = quickOptions.indexOf(label) - 1
                                    if (idx in savedStaffPresets.indices) {
                                        val chosen = savedStaffPresets[idx]
                                        displayName = chosen.displayName
                                        mobileNumber = chosen.mobileNumber
                                        selectedRole = chosen.role
                                        assignedBeat = ForestCatalogs.normalizeBeatName(
                                            chosen.assignedBeat.ifBlank { chosen.role.defaultBeat }
                                        )
                                        validationError = null
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_select_staff_dropdown")
                            )
                        }

                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it; validationError = null },
                            label = { Text("કર્મચારી / અધિકારીનું પૂરું નામ *") },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = HeaderDeepGreen) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HeaderDeepGreen,
                                unfocusedBorderColor = Color(0xFFCBD5E1),
                                focusedLabelColor = HeaderDeepGreen,
                                cursorColor = HeaderDeepGreen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_name_input"),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = mobileNumber,
                            onValueChange = { mobileNumber = it },
                            label = { Text("મોબાઈલ નંબર (વૈકલ્પિક)") },
                            leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = HeaderDeepGreen) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HeaderDeepGreen,
                                unfocusedBorderColor = Color(0xFFCBD5E1),
                                focusedLabelColor = HeaderDeepGreen,
                                cursorColor = HeaderDeepGreen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_mobile_input"),
                            singleLine = true
                        )

                        GujaratiDropdown(
                            label = "ફાળવેલ બીટ / પોસ્ટ",
                            selectedValue = ForestCatalogs.normalizeBeatName(assignedBeat),
                            options = ForestCatalogs.assignedBeats,
                            onSelected = { assignedBeat = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_beat_dropdown")
                        )
                    }
                }

                // 2-Column Role Selection Grid (grid grid-cols-2 gap-2)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HrmsExecBorder),
                    color = Color.White
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "તમારી ફરજની ભૂમિકા પસંદ કરો:",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )

                        val roleRows = remember { UserRole.entries.chunked(2) }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            roleRows.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { role ->
                                        val isSelected = selectedRole == role
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSelected) HeaderDeepGreen else HrmsExecBg,
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) HeaderDeepGreen else Color(0xFFCBD5E1)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 52.dp)
                                                .clickable { selectRole(role) }
                                                .testTag("role_option_${role.name.lowercase()}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                                    contentDescription = role.badgeTitle,
                                                    tint = if (isSelected) LoginBrightGold else LoginMutedText,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = role.badgeTitle,
                                                    fontFamily = GujaratiFontFamily,
                                                    fontSize = 13.sp,
                                                    lineHeight = 17.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSelected) Color.White else Color(0xFF1E293B),
                                                    maxLines = 2
                                                )
                                            }
                                        }
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        Text(
                            text = roleDescriptionGujarati(selectedRole),
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            color = LoginSlateText,
                            lineHeight = 18.sp
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        fontFamily = GujaratiFontFamily,
                        color = HeaderSosRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = {
                        if (displayName.trim().length < 2) {
                            validationError = "કૃપા કરીને કર્મચારી / અધિકારીનું સાચું નામ દાખલ કરો."
                        } else if (roleRequiresExistingPin(selectedRole)) {
                            validationError = null
                            saveAfterPinUnlock = true
                            pendingPinRole = selectedRole
                        } else {
                            validationError = null
                            onSaveProfile(
                                displayName.trim(),
                                selectedRole,
                                assignedBeat.trim().ifBlank { selectedRole.defaultBeat },
                                mobileNumber.trim(),
                                currentSession.foresterPhone,
                                currentSession.rfoPhone
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeaderDeepGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_role_profile_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "ફિલ્ડ ડેશબોર્ડ શરૂ કરો",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }

    val targetRole = pendingPinRole
    if (targetRole != null) {
        val isForesterTier = PinSecurityHelper.isForesterPinTier(targetRole)
        val existingHash = if (isForesterTier) currentSession.foresterPinHash else currentSession.beatGuardPinHash
        com.example.ui.components.RolePinLockDialog(
            targetRole = targetRole,
            existingPinHash = existingHash,
            onDismiss = {
                pendingPinRole = null
                saveAfterPinUnlock = false
            },
            onPinVerified = {
                if (isForesterTier) unlockedForester = true else unlockedBeatGuard = true
                selectedRole = targetRole
                assignedBeat = targetRole.defaultBeat
                val shouldSave = saveAfterPinUnlock
                pendingPinRole = null
                saveAfterPinUnlock = false
                if (shouldSave && displayName.trim().length >= 2) {
                    onSaveProfile(
                        displayName.trim(),
                        targetRole,
                        assignedBeat.trim().ifBlank { targetRole.defaultBeat },
                        mobileNumber.trim(),
                        currentSession.foresterPhone,
                        currentSession.rfoPhone
                    )
                }
            },
            onPinCreated = { newPin ->
                onSaveRolePin(isForesterTier, newPin)
                if (isForesterTier) unlockedForester = true else unlockedBeatGuard = true
                selectedRole = targetRole
                assignedBeat = targetRole.defaultBeat
                val shouldSave = saveAfterPinUnlock
                pendingPinRole = null
                saveAfterPinUnlock = false
                if (shouldSave && displayName.trim().length >= 2) {
                    onSaveProfile(
                        displayName.trim(),
                        targetRole,
                        assignedBeat.trim().ifBlank { targetRole.defaultBeat },
                        mobileNumber.trim(),
                        currentSession.foresterPhone,
                        currentSession.rfoPhone
                    )
                }
            }
        )
    }
}

private fun inferRoleFromEmployee(emp: EmployeeEntity): UserRole {
    val desig = emp.effectiveDesignation()
    val beat = emp.effectiveBeat()
    return when {
        desig.contains("અધિકારી") || desig.contains("RFO", ignoreCase = true) -> UserRole.OFFICER
        desig.contains("વનપાલ") -> UserRole.FORESTER
        desig.contains("નાકા") -> UserRole.NAKA_GUARD
        desig.contains("ટ્રેકર") -> UserRole.TRACKER
        desig.contains("લેબર") -> UserRole.LABOUR
        beat.contains("સામુદ્રી") -> UserRole.BEAT_2_GUARD
        beat.contains("વિછૂડા") -> UserRole.BEAT_3_GUARD
        else -> UserRole.BEAT_1_GUARD
    }
}

private fun roleDescriptionGujarati(role: UserRole): String = when (role) {
    UserRole.OFFICER -> "ઉપરી અધિકારી નિરીક્ષણ, રિપોર્ટ ચકાસણી, સ્ટાફ, ડાયરી મંજૂરી અને સંપૂર્ણ નિયંત્રણ"
    UserRole.FORESTER -> "સંપૂર્ણ એપ્લિકેશન નિયંત્રણ, સ્ટાફ મેનેજમેન્ટ, ડાયરી મંજૂરી, POR અને બેકઅપ"
    UserRole.BEAT_1_GUARD, UserRole.BEAT_2_GUARD, UserRole.BEAT_3_GUARD ->
        "પોતાના બીટની નોંધ, હાજરી, પેટ્રોલિંગ રિપોર્ટ, વોટર પોઈન્ટ અને વન્યજીવ અવલોકન"
    UserRole.NAKA_GUARD -> "નાકા રજીસ્ટર, મુલાકાતી અને વાહન નોંધ, ઘટના રિપોર્ટ અને પોતાની હાજરી"
    UserRole.TRACKER -> "પોતાની હાજરી, સોંપેલ ફરજ અને વન્યજીવ ટ્રેકિંગ અવલોકન"
    UserRole.LABOUR -> "પોતાની હાજરી અને સોંપેલ દૈનિક કામગીરી"
}
