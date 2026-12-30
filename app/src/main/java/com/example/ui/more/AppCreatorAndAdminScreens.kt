package com.example.ui.more

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.AccessLevel
import com.example.data.model.DEFAULT_CREATOR_DESIGNATION
import com.example.data.model.DEFAULT_CREATOR_GUJARATI_NAME
import com.example.data.model.DEFAULT_CREATOR_NATIVE
import com.example.data.model.DEFAULT_CREATOR_POSTING
import com.example.data.model.DEFAULT_CREATOR_PURPOSE
import com.example.data.model.DynamicRoleConfig
import com.example.data.model.ForestCatalogs
import com.example.data.model.RbacPolicy
import com.example.data.model.RolePasswordPolicy
import com.example.data.model.RoleSubOption
import com.example.data.model.SUPER_ADMIN_DISPLAY_NAME
import com.example.data.model.SUPER_ADMIN_EMAIL
import com.example.data.model.UserAccessRecord
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.GujaratiDropdown
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RbacCreamBg = Color(0xFFF8FAFC)
private val RbacCardBorder = Color(0xFFE2E8F0)
private val RbacGoldBorder = Color(0xFFD4AF37)
private val RbacGoldSoft = Color(0xFFEBD17E)
private val RbacDeepGreen = Color(0xFF0B3624)
private val RbacSlateMuted = Color(0xFF475569)
private val RbacSuccessGreen = Color(0xFF15803D)
private val RbacAmber = Color(0xFFB45309)
private val RbacDangerRed = Color(0xFFB91C1C)

/**
 * Mandatory, non-dismissible role selection screen after login or logout/re-login.
 * Lists 6 roles in strict order: SUPER_ADMIN, OFFICER, ADMIN, STAFF (વનરક્ષક), VERIFIED_MEMBER (સ્ટાફ), READ_ONLY.
 * Clicking વનરક્ષક or સ્ટાફ opens a dedicated sub-option + 4-digit PIN popup.
 * All other roles open a strict non-dismissible PIN verification dialog with eye show/hide toggle.
 */
@Composable
fun ManualRoleSelectionScreen(
    email: String,
    initialDisplayName: String,
    initialMobile: String,
    initialBeat: String,
    isSubmitting: Boolean,
    roleConfig: DynamicRoleConfig = DynamicRoleConfig(),
    onVerifyRolePin: suspend (role: AccessLevel, pin: String) -> Boolean,
    onVerifySubOptionPin: suspend (parentRole: AccessLevel, optionId: String, pin: String) -> Boolean = { _, _, _ -> false },
    onSubmitRequest: (
        displayName: String,
        mobileNumber: String,
        assignedBeat: String,
        selectedLevel: AccessLevel
    ) -> Unit,
    onSignOut: () -> Unit
) {
    // Non-dismissible: consume system back button strictly until verified submission or explicit logout
    BackHandler(enabled = true) { /* intentionally blocked until PIN-verified selection or sign-out */ }

    val scope = rememberCoroutineScope()
    val isSuperAdminEmail = remember(email) { RbacPolicy.isSuperAdminEmail(email) }
    var displayName by remember {
        mutableStateOf(initialDisplayName.ifBlank { if (isSuperAdminEmail) SUPER_ADMIN_DISPLAY_NAME else "" })
    }
    var mobileNumber by remember { mutableStateOf(initialMobile) }
    val hodoOptions = remember(roleConfig.hodoOptions) {
        roleConfig.hodoOptions.ifEmpty { RolePasswordPolicy.DEFAULT_HODO_OPTIONS }
    }
    var selectedHodo by remember(hodoOptions) {
        mutableStateOf(hodoOptions.firstOrNull() ?: "વનરક્ષક")
    }

    // Selected AND PIN-verified role (null initially — NO auto-selection!)
    var selectedLevel by remember { mutableStateOf<AccessLevel?>(null) }
    var selectedSubOption by remember { mutableStateOf<RoleSubOption?>(null) }
    var pinVerifiedLevel by remember { mutableStateOf<AccessLevel?>(null) }
    var pendingPinRole by remember { mutableStateOf<AccessLevel?>(null) }
    var pendingSubRoleParent by remember { mutableStateOf<AccessLevel?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var showPinText by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var isVerifyingPin by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isSuperAdminSelected = selectedLevel == AccessLevel.SUPER_ADMIN
    val effectiveName = if (isSuperAdminSelected) SUPER_ADMIN_DISPLAY_NAME else displayName
    val isRolePinVerified = selectedLevel != null && pinVerifiedLevel == selectedLevel
    val canSubmit = !isSubmitting && isRolePinVerified && effectiveName.trim().length >= 2

    Scaffold(
        containerColor = Color(0xFFF7F4E8),
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RbacDeepGreen,
                    border = BorderStroke(1.2.dp, RbacGoldBorder.copy(alpha = 0.78f)),
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .padding(2.dp),
                                contentScale = ContentScale.Fit
                            )
                            Column {
                                Text(
                                    text = "તમારી ભૂમિકા (ઓળખ) પસંદ કરો",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = RbacGoldSoft
                                )
                                Text(
                                    text = email.ifBlank { "ગુજરાત વન વિભાગ" },
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("role_select_signout_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "લોગઆઉટ",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Ordered Role Selection (SUPER_ADMIN at top right above ADMIN / Forester)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, RbacCardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Badge,
                                contentDescription = null,
                                tint = RbacDeepGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "ભૂમિકા પસંદ કરી પાસવર્ડ (PIN) ચકાસો *",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = RbacDeepGreen
                            )
                        }

                        AccessLevel.userSelectableRoles.forEachIndexed { index, level ->
                            val isSelected = selectedLevel == level && pinVerifiedLevel == level
                            val isTopSuper = level == AccessLevel.SUPER_ADMIN
                            val hasSubs = RolePasswordPolicy.hasSubOptions(level)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    isSelected -> RbacDeepGreen
                                    isTopSuper -> Color(0xFFFFFBEB)
                                    else -> Color(0xFFF7F4E8)
                                },
                                border = BorderStroke(
                                    width = if (isSelected || isTopSuper) 1.6.dp else 1.dp,
                                    color = when {
                                        isSelected -> RbacGoldBorder
                                        isTopSuper -> RbacGoldBorder.copy(alpha = 0.85f)
                                        else -> Color(0xFFD6CEB2)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 58.dp)
                                    .clickable {
                                        validationError = null
                                        if (hasSubs) {
                                            pendingSubRoleParent = level
                                        } else {
                                            pendingPinRole = level
                                            pinInput = ""
                                            showPinText = false
                                            pinError = null
                                        }
                                    }
                                    .testTag("manual_role_option_${level.wireKey}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            isSelected -> Icons.Filled.VerifiedUser
                                            isTopSuper -> Icons.Filled.WorkspacePremium
                                            hasSubs -> Icons.Filled.Groups
                                            else -> Icons.Filled.Lock
                                        },
                                        contentDescription = level.gujaratiTitle,
                                        tint = when {
                                            isSelected -> RbacGoldSoft
                                            isTopSuper -> RbacAmber
                                            else -> RbacSlateMuted
                                        },
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${index + 1}. ${level.gujaratiTitle}",
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else RbacDeepGreen
                                        )
                                        Text(
                                            text = level.description,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                            color = if (isSelected) Color.White.copy(alpha = 0.88f) else RbacSlateMuted
                                        )
                                        if (isSelected) {
                                            val subLabel = selectedSubOption?.label?.takeIf { hasSubs }.orEmpty()
                                            Text(
                                                text = if (subLabel.isNotBlank()) {
                                                    "✓ $subLabel • પાસવર્ડ ચકાસાયેલ"
                                                } else {
                                                    "✓ પાસવર્ડ ચકાસાયેલ"
                                                },
                                                fontFamily = GujaratiFontFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = RbacGoldSoft
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = when {
                                            isSelected -> Icons.Filled.CheckCircle
                                            hasSubs -> Icons.Filled.ChevronRight
                                            else -> Icons.Filled.Key
                                        },
                                        contentDescription = null,
                                        tint = if (isSelected) RbacGoldSoft else RbacDeepGreen.copy(alpha = 0.65f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFECFDF5),
                            border = BorderStroke(1.dp, RbacSuccessGreen.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = RbacSuccessGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "દરેક ભૂમિકા માટે PIN/પાસવર્ડ ફરજિયાત છે. પાસવર્ડ ચકાસ્યા વગર કોઈ પણ ભૂમિકામાં પ્રવેશ શક્ય નથી.",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = RbacDeepGreen
                                )
                            }
                        }
                    }
                }

                // Basic identity info (Name permanently locked to N.K. Chaudhari for Super Admin)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, RbacCardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = effectiveName,
                            onValueChange = {
                                if (!isSuperAdminSelected) {
                                    displayName = it
                                    validationError = null
                                }
                            },
                            readOnly = isSuperAdminSelected,
                            enabled = !isSuperAdminSelected,
                            label = {
                                Text(
                                    text = if (isSuperAdminSelected) "કાયમી નામ (લૉક કરેલ)" else "તમારું પૂરું નામ *",
                                    fontFamily = GujaratiFontFamily
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isSuperAdminSelected) Icons.Filled.Lock else Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = RbacDeepGreen
                                )
                            },
                            trailingIcon = if (isSuperAdminSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = "કાયમી લૉક નામ",
                                        tint = RbacGoldBorder
                                    )
                                }
                            } else null,
                            supportingText = if (isSuperAdminSelected) {
                                {
                                    Text(
                                        text = "સુપર એડમિન માટે '$SUPER_ADMIN_DISPLAY_NAME' કાયમી લૉક છે — કોઈ ફેરફાર કે ડિલીટ શક્ય નથી.",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 11.sp,
                                        color = RbacAmber
                                    )
                                }
                            } else null,
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledTextColor = RbacDeepGreen,
                                disabledBorderColor = RbacGoldBorder,
                                disabledContainerColor = Color(0xFFFFFBEB),
                                disabledLabelColor = RbacDeepGreen,
                                disabledLeadingIconColor = RbacDeepGreen,
                                disabledTrailingIconColor = RbacGoldBorder
                            ),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_role_name_input")
                        )
                        OutlinedTextField(
                            value = mobileNumber,
                            onValueChange = { mobileNumber = it },
                            label = { Text("મોબાઈલ નંબર (વૈકલ્પિક)", fontFamily = GujaratiFontFamily) },
                            leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = RbacDeepGreen) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_role_mobile_input")
                        )
                        GujaratiDropdown(
                            label = "હોદો",
                            selectedValue = selectedHodo,
                            options = hodoOptions,
                            onSelected = { selectedHodo = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_role_hodo_dropdown")
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        color = RbacDangerRed
                    )
                }

                Button(
                    onClick = {
                        val chosen = selectedLevel
                        when {
                            chosen == null || pinVerifiedLevel != chosen -> {
                                validationError = "કૃપા કરીને ઉપરથી કોઈ એક ભૂમિકા પસંદ કરી તેનો સાચો પાસવર્ડ (PIN) ચકાસો."
                            }
                            effectiveName.trim().length < 2 -> {
                                validationError = "કૃપા કરીને તમારું સાચું પૂરું નામ દાખલ કરો."
                            }
                            else -> {
                                validationError = null
                                val subLabel = selectedSubOption?.label.orEmpty()
                                val inferredBeat = when {
                                    subLabel.contains("દુબડી") -> "દુબડી બીટ"
                                    subLabel.contains("સામુદ્રી") -> "સામુદ્રી બીટ"
                                    subLabel.contains("વિછુડા") || subLabel.contains("વિછૂડા") -> "વિછૂડા બીટ"
                                    subLabel.contains("નાકા") -> "નાકા"
                                    else -> initialBeat.ifBlank { selectedHodo }.trim()
                                }
                                onSubmitRequest(
                                    if (chosen == AccessLevel.SUPER_ADMIN) SUPER_ADMIN_DISPLAY_NAME else effectiveName.trim(),
                                    mobileNumber.trim(),
                                    inferredBeat,
                                    chosen
                                )
                            }
                        }
                    },
                    enabled = canSubmit,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RbacDeepGreen,
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFFCBD5E1),
                        disabledContentColor = Color(0xFF64748B)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("manual_role_submit_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = RbacGoldSoft,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(
                            imageVector = if (isSuperAdminSelected) Icons.Filled.WorkspacePremium else Icons.Filled.Login,
                            contentDescription = null,
                            tint = if (canSubmit) RbacGoldSoft else Color(0xFF64748B)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = when {
                            isSuperAdminSelected && isRolePinVerified -> "સુપર એડમિન ($SUPER_ADMIN_DISPLAY_NAME) તરીકે પ્રવેશ"
                            isRolePinVerified -> "${selectedLevel?.shortLabel.orEmpty()} તરીકે આગળ વધો"
                            else -> "પહેલા ભૂમિકા પસંદ કરી PIN ચકાસો"
                        },
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp
                    )
                }
            }
        }
    }

    // Sub-Option PIN Dialog for વનરક્ષક (STAFF) and સ્ટાફ (VERIFIED_MEMBER)
    val subParent = pendingSubRoleParent
    if (subParent != null) {
        RoleSubOptionPinDialog(
            parentRole = subParent,
            options = roleConfig.optionsFor(subParent),
            onVerifySubOptionPin = onVerifySubOptionPin,
            onVerified = { verifiedOpt ->
                selectedLevel = subParent
                selectedSubOption = verifiedOpt
                pinVerifiedLevel = subParent
                // Auto-sync હોદો dropdown where an obvious match exists
                val matchingHodo = hodoOptions.firstOrNull { opt ->
                    (subParent == AccessLevel.STAFF && opt.contains("વનરક્ષક")) ||
                        verifiedOpt.label.contains(opt) ||
                        (verifiedOpt.label.contains("લેબર") && opt.contains("મજૂર"))
                }
                if (matchingHodo != null) selectedHodo = matchingHodo
                pendingSubRoleParent = null
            },
            onCancel = {
                pendingSubRoleParent = null
            }
        )
    }

    // Mandatory Role PIN Verification Modal Dialog (strictly non-dismissible, with Eye Show/Hide toggle)
    val roleToVerify = pendingPinRole
    if (roleToVerify != null) {
        val isSuperTarget = roleToVerify == AccessLevel.SUPER_ADMIN
        AlertDialog(
            onDismissRequest = { /* Strictly blocked until PIN verified or explicit cancel */ },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            shape = RoundedCornerShape(18.dp),
            containerColor = Color.White,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isSuperTarget) Icons.Filled.WorkspacePremium else Icons.Filled.Lock,
                            contentDescription = null,
                            tint = if (isSuperTarget) RbacGoldBorder else RbacDeepGreen
                        )
                        Text(
                            text = "પાસવર્ડ (PIN) દાખલ કરો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = RbacDeepGreen
                        )
                    }
                    Text(
                        text = if (isSuperTarget) {
                            "${roleToVerify.gujaratiTitle} • $SUPER_ADMIN_DISPLAY_NAME"
                        } else {
                            roleToVerify.gujaratiTitle
                        },
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RbacSlateMuted
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = {
                            pinInput = it
                            pinError = null
                        },
                        label = { Text("PIN / પાસવર્ડ *", fontFamily = GujaratiFontFamily) },
                        placeholder = { Text("4-અંકનો PIN દાખલ કરો", fontFamily = GujaratiFontFamily) },
                        visualTransformation = if (showPinText) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = pinError != null,
                        textStyle = LocalTextStyle.current.copy(
                            fontFamily = HeaderEnglishSansFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        ),
                        trailingIcon = {
                            IconButton(
                                onClick = { showPinText = !showPinText },
                                modifier = Modifier.testTag("role_pin_eye_toggle")
                            ) {
                                Icon(
                                    imageVector = if (showPinText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPinText) "પાસવર્ડ છુપાવો" else "પાસવર્ડ બતાવો",
                                    tint = RbacDeepGreen
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("role_pin_input")
                    )

                    if (pinError != null) {
                        Text(
                            text = pinError.orEmpty(),
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = RbacDangerRed,
                            modifier = Modifier.testTag("role_pin_error")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val entered = pinInput.trim()
                        if (entered.isEmpty()) {
                            pinError = RolePasswordPolicy.WRONG_PIN_ERROR_GU
                            return@Button
                        }
                        isVerifyingPin = true
                        pinError = null
                        scope.launch {
                            val ok = onVerifyRolePin(roleToVerify, entered)
                            isVerifyingPin = false
                            if (ok) {
                                selectedLevel = roleToVerify
                                selectedSubOption = null
                                pinVerifiedLevel = roleToVerify
                                if (roleToVerify == AccessLevel.SUPER_ADMIN) {
                                    displayName = SUPER_ADMIN_DISPLAY_NAME
                                }
                                val matchHodo = hodoOptions.firstOrNull { opt ->
                                    (roleToVerify == AccessLevel.ADMIN && opt.contains("વનપાલ")) ||
                                        (roleToVerify == AccessLevel.OFFICER && opt.contains("વનપાલ"))
                                }
                                if (matchHodo != null) selectedHodo = matchHodo
                                pendingPinRole = null
                                pinInput = ""
                                pinError = null
                            } else {
                                pinError = RolePasswordPolicy.WRONG_PIN_ERROR_GU
                            }
                        }
                    },
                    enabled = !isVerifyingPin,
                    colors = ButtonDefaults.buttonColors(containerColor = RbacDeepGreen),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("role_pin_verify_button")
                ) {
                    if (isVerifyingPin) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = RbacGoldSoft,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = RbacGoldSoft,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("ચકાસો & આગળ વધો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingPinRole = null
                        pinError = null
                    },
                    enabled = !isVerifyingPin,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("પાછા જાઓ", fontFamily = GujaratiFontFamily, color = RbacSlateMuted)
                }
            }
        )
    }
}

/**
 * Locked screen shown to Gmail users whose account is pending or rejected.
 * Displays ZERO app data until Super Admin explicitly approves them.
 */
@Composable
fun PendingVerificationScreen(
    email: String,
    displayName: String,
    requestedRole: AccessLevel,
    verificationStatus: String,
    remarks: String,
    isRefreshing: Boolean,
    onRefreshStatus: () -> Unit,
    onChangeRoleRequest: () -> Unit,
    onSignOut: () -> Unit
) {
    val isRemovedOrBlocked = verificationStatus.equals(UserAccessRecord.STATUS_REMOVED, ignoreCase = true) ||
        verificationStatus.equals(UserAccessRecord.STATUS_BLOCKED, ignoreCase = true)
    val isRejected = verificationStatus.equals(UserAccessRecord.STATUS_REJECTED, ignoreCase = true) || isRemovedOrBlocked

    Scaffold(
        containerColor = Color(0xFFF7F4E8),
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                border = BorderStroke(1.2.dp, if (isRejected) RbacDangerRed.copy(alpha = 0.4f) else RbacGoldBorder.copy(alpha = 0.8f)),
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                if (isRejected) RbacDangerRed.copy(alpha = 0.12f)
                                else RbacDeepGreen
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isRejected) Icons.Filled.Block else Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = if (isRejected) RbacDangerRed else RbacGoldSoft,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Text(
                        text = when {
                            isRemovedOrBlocked -> "એકાઉન્ટ દૂર / બ્લોક કરવામાં આવ્યું છે"
                            isRejected -> "અરજી નામંજૂર કરવામાં આવી છે"
                            else -> "વેરિફિકેશન પ્રક્રિયા ચાલુ છે"
                        },
                        fontFamily = GujaratiFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRejected) RbacDangerRed else RbacDeepGreen,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = if (isRemovedOrBlocked) {
                            "સુપર એડમિન દ્વારા તમારો એક્સેસ બંધ કરવામાં આવ્યો છે. વધુ માહિતી માટે સુપર એડમિનનો સંપર્ક કરો."
                        } else {
                            "તમારું ખાતું સુપર એડમિનના વેરિફિકેશન માટે બાકી છે. મંજૂરી મળ્યા બાદ જ ડેટા દેખાશે."
                        },
                        fontFamily = GujaratiFontFamily,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        color = Color(0xFF334155),
                        textAlign = TextAlign.Center
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RbacCreamBg,
                        border = BorderStroke(1.dp, RbacCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "નામ: ${displayName.ifBlank { "-" }}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RbacDeepGreen
                            )
                            Text(
                                text = "ઈમેઈલ: ${email.ifBlank { "-" }}",
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 12.sp,
                                color = RbacSlateMuted
                            )
                            Text(
                                text = "માંગેલી ભૂમિકા: ${requestedRole.gujaratiTitle}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = RbacAmber
                            )
                            if (remarks.isNotBlank()) {
                                Text(
                                    text = "નોંધ: $remarks",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.sp,
                                    color = if (isRejected) RbacDangerRed else RbacSlateMuted
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onRefreshStatus,
                        enabled = !isRefreshing,
                        colors = ButtonDefaults.buttonColors(containerColor = RbacDeepGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pending_refresh_status_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = RbacGoldSoft,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = RbacGoldSoft)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("સ્ટેટસ રિફ્રેશ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onChangeRoleRequest,
                        border = BorderStroke(1.dp, RbacGoldBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pending_change_role_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, tint = RbacDeepGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("ભૂમિકા વિનંતી બદલો", fontFamily = GujaratiFontFamily, color = RbacDeepGreen, fontWeight = FontWeight.SemiBold)
                    }

                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pending_signout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = RbacDangerRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("લોગઆઉટ", fontFamily = GujaratiFontFamily, color = RbacDangerRed, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * Upgraded 'સંપર્ક અને હેલ્પ સેન્ટર' (About / Creator Profile) Screen under More ('વધુ').
 * Edit, photo upload, social link management, and feedback inbox are strictly restricted
 * to Super Admin (N.K. Chaudhari).
 */
@Composable
fun AppCreatorScreen(
    isSuperAdmin: Boolean,
    contactEmail: String,
    contactPhone: String,
    onSaveContact: (email: String, phone: String) -> Unit,
    defaultUserName: String = "",
    defaultUserBeat: String = "",
    defaultUserEmail: String = "",
    onShowMessage: ((String) -> Unit)? = null
) {
    CreatorSupportCenterScreen(
        isSuperAdmin = isSuperAdmin,
        contactEmail = contactEmail,
        contactPhone = contactPhone,
        onSaveContact = onSaveContact,
        defaultUserName = defaultUserName,
        defaultUserBeat = defaultUserBeat,
        defaultUserEmail = defaultUserEmail,
        onShowMessage = onShowMessage
    )
}

/**
 * Super Admin User Management Panel ('યુઝર મેનેજમેન્ટ') inside More -> Admin Panel.
 */
@Composable
fun UserManagementAdminScreen(
    isSuperAdmin: Boolean,
    users: List<UserAccessRecord>,
    onApproveUser: (uid: String, level: AccessLevel, remarks: String) -> Unit,
    onRejectUser: (uid: String, remarks: String) -> Unit,
    onRemoveUser: ((uid: String, email: String, displayName: String, remarks: String) -> Unit)? = null,
    onOpenPasswordManagement: (() -> Unit)? = null
) {
    if (!isSuperAdmin) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF7F4E8))
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyFieldState(
                icon = Icons.Filled.Lock,
                title = "ફક્ત સુપર એડમિન માટે",
                subtitle = "એકાઉન્ટ મેનેજમેન્ટ અને એકાઉન્ટ દૂર (Remove) કરવાના અધિકાર ફક્ત સુપર એડમિન ($SUPER_ADMIN_DISPLAY_NAME) પાસે છે."
            )
        }
        return
    }

    var filterTab by remember { mutableIntStateOf(0) } // 0 = લોગિન/મંજૂર, 1 = બાકી, 2 = દૂર કરેલ, 3 = બધા
    var actionTarget by remember { mutableStateOf<UserAccessRecord?>(null) }
    var actionMode by remember { mutableStateOf("APPROVE") } // "APPROVE" | "REJECT" | "REMOVE"

    val approvedCount = remember(users) { users.count { it.verificationStatus == UserAccessRecord.STATUS_APPROVED } }
    val pendingCount = remember(users) { users.count { it.verificationStatus == UserAccessRecord.STATUS_PENDING } }
    val removedCount = remember(users) {
        users.count { it.isRemovedOrBlocked || it.verificationStatus == UserAccessRecord.STATUS_REJECTED }
    }

    val filtered = remember(users, filterTab) {
        when (filterTab) {
            0 -> users.filter { it.verificationStatus == UserAccessRecord.STATUS_APPROVED }
            1 -> users.filter { it.verificationStatus == UserAccessRecord.STATUS_PENDING }
            2 -> users.filter { it.isRemovedOrBlocked || it.verificationStatus == UserAccessRecord.STATUS_REJECTED }
            else -> users
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F4E8))
    ) {
        // Header strip (Forest Green #0B3624 + Royal Gold #D4AF37)
        Surface(color = RbacDeepGreen, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "લોગિન એકાઉન્ટ મેનેજમેન્ટ",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "લોગિન: $approvedCount • બાકી: $pendingCount • દૂર કરેલ: $removedCount",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            color = RbacGoldSoft
                        )
                    }
                    if (onOpenPasswordManagement != null) {
                        OutlinedButton(
                            onClick = onOpenPasswordManagement,
                            border = BorderStroke(1.dp, RbacGoldBorder),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_open_password_mgmt_btn")
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, tint = RbacGoldSoft, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "પાસવર્ડ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = RbacGoldSoft
                            )
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(2.5.dp).background(RbacGoldBorder))
            }
        }

        ScrollableTabRow(
            selectedTabIndex = filterTab,
            containerColor = Color.White,
            contentColor = RbacDeepGreen,
            edgePadding = 8.dp
        ) {
            Tab(
                selected = filterTab == 0,
                onClick = { filterTab = 0 },
                text = { Text("લોગિન ($approvedCount)", fontFamily = GujaratiFontFamily, maxLines = 1) }
            )
            Tab(
                selected = filterTab == 1,
                onClick = { filterTab = 1 },
                text = { Text("બાકી ($pendingCount)", fontFamily = GujaratiFontFamily, maxLines = 1) }
            )
            Tab(
                selected = filterTab == 2,
                onClick = { filterTab = 2 },
                text = { Text("દૂર કરેલ ($removedCount)", fontFamily = GujaratiFontFamily, maxLines = 1) }
            )
            Tab(
                selected = filterTab == 3,
                onClick = { filterTab = 3 },
                text = { Text("બધા (${users.size})", fontFamily = GujaratiFontFamily, maxLines = 1) }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    EmptyFieldState(
                        icon = Icons.Filled.ManageAccounts,
                        title = when (filterTab) {
                            0 -> "હાલમાં કોઈ લોગિન એકાઉન્ટ નથી"
                            1 -> "કોઈ બાકી વિનંતી નથી"
                            2 -> "કોઈ દૂર/બ્લોક કરેલ એકાઉન્ટ નથી"
                            else -> "કોઈ યુઝર રેકોર્ડ નથી"
                        },
                        subtitle = "જ્યારે યુઝર લોગિન કરીને ભૂમિકા પસંદ કરશે, ત્યારે તે અહીં દેખાશે."
                    )
                }
            } else {
                items(filtered, key = { it.uid }) { user ->
                    val isCreatorRow = RbacPolicy.isSuperAdminEmail(user.email)
                    val statusColor = when {
                        user.verificationStatus == UserAccessRecord.STATUS_APPROVED -> RbacSuccessGreen
                        user.isRemovedOrBlocked || user.verificationStatus == UserAccessRecord.STATUS_REJECTED -> RbacDangerRed
                        else -> RbacAmber
                    }
                    val statusText = when {
                        user.verificationStatus == UserAccessRecord.STATUS_APPROVED -> "સક્રિય / લોગિન"
                        user.verificationStatus == UserAccessRecord.STATUS_REMOVED -> "દૂર કરેલ"
                        user.verificationStatus == UserAccessRecord.STATUS_BLOCKED -> "બ્લોક"
                        user.verificationStatus == UserAccessRecord.STATUS_REJECTED -> "નામંજૂર"
                        else -> "બાકી"
                    }
                    val loginMillis = maxOf(user.lastLoginAtMillis, user.updatedAtMillis)
                    val dateStr = remember(loginMillis) {
                        if (loginMillis > 0L) {
                            runCatching {
                                SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(loginMillis))
                            }.getOrDefault("")
                        } else ""
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(
                            1.dp,
                            if (isCreatorRow) RbacGoldBorder else Color(0xFFD6CEB2)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName.ifBlank { "નવો યુઝર" },
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = RbacDeepGreen
                                    )
                                    Text(
                                        text = user.email.ifBlank { "—" },
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 12.sp,
                                        color = RbacSlateMuted
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = statusColor.copy(alpha = 0.12f),
                                    border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = statusText,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "ભૂમિકા: ${user.accessLevel.shortLabel}",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = RbacDeepGreen
                                )
                                if (user.designation.isNotBlank()) {
                                    Text(
                                        text = "હોદો: ${user.designation}",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.sp,
                                        color = Color(0xFF334155)
                                    )
                                }
                            }

                            if (user.assignedBeat.isNotBlank() || dateStr.isNotBlank()) {
                                Text(
                                    text = listOfNotNull(
                                        user.assignedBeat.takeIf { it.isNotBlank() }?.let { "બીટ/પોસ્ટ: $it" },
                                        dateStr.takeIf { it.isNotBlank() }?.let { "છેલ્લો લોગિન: $it" }
                                    ).joinToString(" • "),
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    color = RbacSlateMuted
                                )
                            }

                            if (user.remarks.isNotBlank()) {
                                Text(
                                    text = "નોંધ: ${user.remarks}",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    color = RbacSlateMuted
                                )
                            }

                            if (!isCreatorRow) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            actionTarget = user
                                            actionMode = "APPROVE"
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = RbacDeepGreen),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("approve_user_${user.uid}")
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = RbacGoldSoft, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (user.verificationStatus == UserAccessRecord.STATUS_APPROVED) "રોલ બદલો" else "મંજૂર કરો",
                                            fontFamily = GujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp,
                                            maxLines = 1
                                        )
                                    }
                                    if (onRemoveUser != null && !user.isRemovedOrBlocked) {
                                        OutlinedButton(
                                            onClick = {
                                                actionTarget = user
                                                actionMode = "REMOVE"
                                            },
                                            border = BorderStroke(1.2.dp, RbacDangerRed.copy(alpha = 0.75f)),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1.25f)
                                                .heightIn(min = 48.dp)
                                                .testTag("remove_user_${user.uid}")
                                        ) {
                                            Icon(Icons.Filled.Close, contentDescription = null, tint = RbacDangerRed, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "× એકાઉન્ટ દૂર કરો",
                                                fontFamily = GujaratiFontFamily,
                                                color = RbacDangerRed,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(60.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
            }
        }
    }

    val target = actionTarget
    if (target != null) {
        var chosenRole by remember(target) {
            val base = if (target.accessLevel != AccessLevel.PENDING && target.accessLevel != AccessLevel.SUPER_ADMIN) {
                target.accessLevel
            } else if (target.requestedRole != AccessLevel.PENDING && target.requestedRole != AccessLevel.SUPER_ADMIN) {
                target.requestedRole
            } else {
                AccessLevel.STAFF
            }
            mutableStateOf(base)
        }
        var remarkText by remember(target, actionMode) { mutableStateOf(if (actionMode == "REMOVE") "" else target.remarks) }

        AlertDialog(
            onDismissRequest = { actionTarget = null },
            shape = RoundedCornerShape(16.dp),
            containerColor = Color.White,
            title = {
                Text(
                    text = when (actionMode) {
                        "APPROVE" -> "મંજૂર કરો / રોલ નક્કી કરો"
                        "REMOVE" -> "એકાઉન્ટ દૂર કરો (Remove Account)"
                        else -> "અરજી નામંજૂર કરો"
                    },
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (actionMode == "APPROVE") RbacDeepGreen else RbacDangerRed
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${target.displayName.ifBlank { "યુઝર" }} (${target.email})",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RbacDeepGreen
                    )
                    if (actionMode == "REMOVE") {
                        Text(
                            text = "આ એકાઉન્ટનો એક્સેસ તરત જ બંધ થઈ જશે, Firestore માં તેનું સ્ટેટસ 'removed' થશે અને તે યુઝર ઓટો-લોગઆઉટ થઈ જશે.",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.5.sp,
                            color = RbacDangerRed
                        )
                    }
                    if (actionMode == "APPROVE") {
                        Text(
                            text = "નવો રોલ પસંદ કરો:",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = RbacDeepGreen
                        )
                        AccessLevel.adminAssignableRoles.forEach { lvl ->
                            val sel = chosenRole == lvl
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) RbacDeepGreen else Color(0xFFF7F4E8),
                                border = BorderStroke(1.dp, if (sel) RbacGoldBorder else RbacCardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { chosenRole = lvl }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (sel) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (sel) RbacGoldSoft else RbacSlateMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = lvl.gujaratiTitle,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                        color = if (sel) Color.White else RbacDeepGreen
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = remarkText,
                        onValueChange = { remarkText = it },
                        label = {
                            Text(
                                text = if (actionMode == "REMOVE") "દૂર કરવાનું કારણ (વૈકલ્પિક)" else "નોંધ / રિમાર્ક (વૈકલ્પિક)",
                                fontFamily = GujaratiFontFamily
                            )
                        },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (actionMode) {
                            "APPROVE" -> onApproveUser(target.uid, chosenRole, remarkText.trim())
                            "REMOVE" -> onRemoveUser?.invoke(target.uid, target.email, target.displayName, remarkText.trim())
                            else -> onRejectUser(target.uid, remarkText.trim())
                        }
                        actionTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (actionMode == "APPROVE") RbacDeepGreen else RbacDangerRed
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_user_action_btn")
                ) {
                    Text(
                        text = when (actionMode) {
                            "APPROVE" -> "મંજૂર & સાચવો"
                            "REMOVE" -> "હા, દૂર કરો"
                            else -> "નામંજૂર કરો"
                        },
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { actionTarget = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily)
                }
            }
        )
    }
}

/**
 * Strict Password Management modal dialog stored as SHA-256 hashes in Firestore `settings/rolePasswords`.
 * - SUPER_ADMIN: can change own (super_admin) AND all lower roles.
 * - ADMIN (વનપાલ): can change ONLY own (admin) AND lower roles (SUPER_ADMIN row is completely hidden).
 * - All other roles: cannot access this dialog at all.
 */
@Composable
fun PasswordManagementDialog(
    actorLevel: AccessLevel,
    roleConfig: DynamicRoleConfig = DynamicRoleConfig(),
    onUpdateRolePassword: suspend (targetLevel: AccessLevel, newPin: String) -> Result<Unit>,
    onUpsertSubOption: suspend (parentLevel: AccessLevel, optionId: String?, label: String, pin: String?) -> Result<DynamicRoleConfig> = { _, _, _, _ -> Result.success(roleConfig) },
    onDeleteSubOption: suspend (parentLevel: AccessLevel, optionId: String) -> Result<DynamicRoleConfig> = { _, _ -> Result.success(roleConfig) },
    onUpdateHodoOptions: suspend (List<String>) -> Result<DynamicRoleConfig> = { Result.success(roleConfig) },
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val manageableRoles = remember(actorLevel) { RolePasswordPolicy.manageableRolesFor(actorLevel) }
    if (manageableRoles.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableIntStateOf(0) } // 0=રોલ PIN, 1=સબ-ઓપ્શન, 2=હોદો
    var selectedTarget by remember(manageableRoles) { mutableStateOf(manageableRoles.first()) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showNewPin by remember { mutableStateOf(false) }
    var showConfirmPin by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var successMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSaving) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.2.dp, RbacGoldBorder.copy(alpha = 0.75f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Dark green header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RbacDeepGreen)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = RbacGoldSoft,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "પાસવર્ડ & ઓળખ મેનેજમેન્ટ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = if (actorLevel == AccessLevel.SUPER_ADMIN) {
                                    "સુપર એડમિન ($SUPER_ADMIN_DISPLAY_NAME) • તમામ રોલ"
                                } else {
                                    "${actorLevel.shortLabel} • તમારા અને નીચેના રોલ"
                                },
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = RbacGoldSoft
                            )
                        }
                    }
                    IconButton(onClick = { if (!isSaving) onDismiss() }) {
                        Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(RbacGoldBorder))

                // 3-tab selector (રોલ PIN / સબ-ઓપ્શન / હોદો)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF7F4E8))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("રોલ PIN", "સબ-ઓપ્શન", "હોદો").forEachIndexed { idx, tabLabel ->
                        val isSel = activeTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) RbacDeepGreen else Color.White,
                            border = BorderStroke(1.dp, if (isSel) RbacGoldBorder else RbacCardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { activeTab = idx }
                                .testTag("pwd_mgmt_tab_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(
                                    text = tabLabel,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) RbacGoldSoft else RbacDeepGreen,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 470.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (activeTab) {
                        0 -> {
                            Text(
                                text = "જે ભૂમિકાનો પાસવર્ડ (PIN) બદલવો હોય તે પસંદ કરો:",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = RbacDeepGreen
                            )

                            manageableRoles.forEach { role ->
                                val isSel = selectedTarget == role
                                val isSuperRow = role == AccessLevel.SUPER_ADMIN
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isSel -> RbacDeepGreen
                                        isSuperRow -> Color(0xFFFFFBEB)
                                        else -> Color(0xFFF7F4E8)
                                    },
                                    border = BorderStroke(
                                        width = if (isSel) 1.4.dp else 1.dp,
                                        color = if (isSel || isSuperRow) RbacGoldBorder else RbacCardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedTarget = role
                                            newPin = ""
                                            confirmPin = ""
                                            errorMsg = null
                                            successMsg = null
                                        }
                                        .testTag("pwd_mgmt_role_${role.wireKey}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSel) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (isSel) RbacGoldSoft else RbacSlateMuted,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        Text(
                                            text = if (isSuperRow) "${role.gujaratiTitle} ($SUPER_ADMIN_DISPLAY_NAME)" else role.gujaratiTitle,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) Color.White else RbacDeepGreen,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = RbacCardBorder)

                            OutlinedTextField(
                                value = newPin,
                                onValueChange = { newPin = it; errorMsg = null; successMsg = null },
                                label = { Text("નવો પાસવર્ડ / PIN (ઓછામાં ઓછા 4 અંક/અક્ષર)", fontFamily = GujaratiFontFamily) },
                                visualTransformation = if (showNewPin) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.5.sp
                                ),
                                trailingIcon = {
                                    IconButton(onClick = { showNewPin = !showNewPin }) {
                                        Icon(
                                            imageVector = if (showNewPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showNewPin) "છુપાવો" else "બતાવો",
                                            tint = RbacDeepGreen
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pwd_mgmt_new_pin_input")
                            )

                            OutlinedTextField(
                                value = confirmPin,
                                onValueChange = { confirmPin = it; errorMsg = null; successMsg = null },
                                label = { Text("નવો પાસવર્ડ / PIN ફરીથી લખો", fontFamily = GujaratiFontFamily) },
                                visualTransformation = if (showConfirmPin) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.5.sp
                                ),
                                trailingIcon = {
                                    IconButton(onClick = { showConfirmPin = !showConfirmPin }) {
                                        Icon(
                                            imageVector = if (showConfirmPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showConfirmPin) "છુપાવો" else "બતાવો",
                                            tint = RbacDeepGreen
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pwd_mgmt_confirm_pin_input")
                            )

                            if (errorMsg != null) {
                                Text(
                                    text = errorMsg.orEmpty(),
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RbacDangerRed
                                )
                            }
                            if (successMsg != null) {
                                Text(
                                    text = successMsg.orEmpty(),
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = RbacSuccessGreen
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    enabled = !isSaving,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("બંધ કરો", fontFamily = GujaratiFontFamily)
                                }
                                Button(
                                    onClick = {
                                        val p1 = newPin.trim()
                                        val p2 = confirmPin.trim()
                                        when {
                                            p1.length < RolePasswordPolicy.MIN_PIN_LENGTH -> {
                                                errorMsg = "પાસવર્ડ ઓછામાં ઓછા ${RolePasswordPolicy.MIN_PIN_LENGTH} અંક/અક્ષરનો હોવો જોઈએ."
                                            }
                                            p1 != p2 -> {
                                                errorMsg = "બંને પાસવર્ડ સરખા નથી! કૃપા કરીને ફરી તપાસો."
                                            }
                                            else -> {
                                                isSaving = true
                                                errorMsg = null
                                                successMsg = null
                                                scope.launch {
                                                    val res = onUpdateRolePassword(selectedTarget, p1)
                                                    isSaving = false
                                                    res.fold(
                                                        onSuccess = {
                                                            val msg = "✓ '${selectedTarget.gujaratiTitle}' નો પાસવર્ડ સફળતાપૂર્વક અપડેટ થયો."
                                                            successMsg = msg
                                                            newPin = ""
                                                            confirmPin = ""
                                                            onShowMessage(msg)
                                                        },
                                                        onFailure = { err ->
                                                            errorMsg = err.localizedMessage ?: "પાસવર્ડ અપડેટ કરવામાં ભૂલ આવી."
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isSaving,
                                    colors = ButtonDefaults.buttonColors(containerColor = RbacDeepGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .heightIn(min = 48.dp)
                                        .testTag("pwd_mgmt_save_btn")
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = RbacGoldSoft,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    } else {
                                        Icon(Icons.Filled.Save, contentDescription = null, tint = RbacGoldSoft, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text("પાસવર્ડ બદલો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        1 -> {
                            SubOptionManagementSection(
                                roleConfig = roleConfig,
                                onUpsertSubOption = onUpsertSubOption,
                                onDeleteSubOption = onDeleteSubOption,
                                onShowMessage = onShowMessage
                            )
                        }
                        else -> {
                            HodoManagementSection(
                                hodoOptions = roleConfig.hodoOptions,
                                onUpdateHodoOptions = onUpdateHodoOptions,
                                onShowMessage = onShowMessage
                            )
                        }
                    }
                }
            }
        }
    }
}
