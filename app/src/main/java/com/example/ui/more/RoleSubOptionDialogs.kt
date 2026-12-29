package com.example.ui.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AccessLevel
import com.example.data.model.DynamicRoleConfig
import com.example.data.model.RolePasswordPolicy
import com.example.data.model.RoleSubOption
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import kotlinx.coroutines.launch

private val SubDeepGreen = Color(0xFF0B3624)
private val SubGoldBorder = Color(0xFFD4AF37)
private val SubGoldSoft = Color(0xFFEBD17E)
private val SubIvoryBg = Color(0xFFF7F4E8)
private val SubCardBorder = Color(0xFFE2E8F0)
private val SubSlateMuted = Color(0xFF475569)
private val SubSuccessGreen = Color(0xFF15803D)
private val SubDangerRed = Color(0xFFB91C1C)

/**
 * Mandatory sub-option selection + 4-digit PIN dialog for વનરક્ષક (STAFF) and સ્ટાફ (VERIFIED_MEMBER).
 * Strictly non-dismissible via Back press or outside tap.
 */
@Composable
fun RoleSubOptionPinDialog(
    parentRole: AccessLevel,
    options: List<RoleSubOption>,
    onVerifySubOptionPin: suspend (parentRole: AccessLevel, optionId: String, pin: String) -> Boolean,
    onVerified: (selectedOption: RoleSubOption) -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedOption by remember(parentRole, options) { mutableStateOf<RoleSubOption?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var showPinText by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { /* Strictly blocked until PIN verified or explicit cancel */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.3.dp, SubGoldBorder.copy(alpha = 0.8f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Curved-inspired Forest Green header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SubDeepGreen)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Badge,
                        contentDescription = null,
                        tint = SubGoldSoft,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${parentRole.gujaratiTitle} — ઓળખ પસંદ કરો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "ઓપ્શન પસંદ કરી 4-અંકનો PIN દાખલ કરો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            color = SubGoldSoft
                        )
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(2.5.dp).background(SubGoldBorder))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    options.forEachIndexed { index, option ->
                        val isSel = selectedOption?.id == option.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) SubDeepGreen else SubIvoryBg,
                            border = BorderStroke(
                                width = if (isSel) 1.5.dp else 1.dp,
                                color = if (isSel) SubGoldBorder else Color(0xFFD6CEB2)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .clickable(enabled = !isVerifying) {
                                    selectedOption = option
                                    pinInput = ""
                                    showPinText = false
                                    pinError = null
                                }
                                .testTag("sub_role_option_${option.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSel) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = option.label,
                                    tint = if (isSel) SubGoldSoft else SubDeepGreen.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "${index + 1}. ${option.label}",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSel) Color.White else SubDeepGreen,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = null,
                                    tint = if (isSel) SubGoldSoft else SubSlateMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Show PIN input only after clicking a sub-option
                    AnimatedVisibility(visible = selectedOption != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(color = SubCardBorder)
                            Text(
                                text = "${selectedOption?.label.orEmpty()} માટે PIN / પાસવર્ડ:",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = SubDeepGreen
                            )
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = {
                                    pinInput = it
                                    pinError = null
                                },
                                label = { Text("PIN / પાસવર્ડ", fontFamily = GujaratiFontFamily) },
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
                                        modifier = Modifier.testTag("sub_role_pin_eye_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (showPinText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showPinText) "પાસવર્ડ છુપાવો" else "પાસવર્ડ બતાવો",
                                            tint = SubDeepGreen
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sub_role_pin_input")
                            )

                            if (pinError != null) {
                                Text(
                                    text = pinError.orEmpty(),
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SubDangerRed,
                                    modifier = Modifier.testTag("sub_role_pin_error")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = !isVerifying,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SubCardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sub_role_cancel_btn")
                        ) {
                            Text("પાછા જાઓ", fontFamily = GujaratiFontFamily, color = SubSlateMuted)
                        }
                        Button(
                            onClick = {
                                val targetOpt = selectedOption ?: return@Button
                                val entered = pinInput.trim()
                                if (entered.isEmpty()) {
                                    pinError = RolePasswordPolicy.WRONG_PIN_ERROR_GU
                                    return@Button
                                }
                                isVerifying = true
                                pinError = null
                                scope.launch {
                                    val ok = onVerifySubOptionPin(parentRole, targetOpt.id, entered)
                                    isVerifying = false
                                    if (ok) {
                                        onVerified(targetOpt)
                                    } else {
                                        pinError = RolePasswordPolicy.WRONG_PIN_ERROR_GU
                                    }
                                }
                            },
                            enabled = selectedOption != null && !isVerifying,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SubDeepGreen,
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFFCBD5E1),
                                disabledContentColor = Color(0xFF64748B)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.5f)
                                .heightIn(min = 48.dp)
                                .testTag("sub_role_verify_btn")
                        ) {
                            if (isVerifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = SubGoldSoft,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (selectedOption != null) SubGoldSoft else Color(0xFF64748B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = "ચકાસો & આગળ વધો",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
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

/**
 * Admin-only section inside PasswordManagementDialog to manage વનરક્ષક & સ્ટાફ sub-options and PINs.
 */
@Composable
fun SubOptionManagementSection(
    roleConfig: DynamicRoleConfig,
    onUpsertSubOption: suspend (parentLevel: AccessLevel, optionId: String?, label: String, pin: String?) -> Result<DynamicRoleConfig>,
    onDeleteSubOption: suspend (parentLevel: AccessLevel, optionId: String) -> Result<DynamicRoleConfig>,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var activeParent by remember { mutableStateOf(AccessLevel.STAFF) }
    var editingOption by remember { mutableStateOf<RoleSubOption?>(null) }
    var newLabel by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val activeOptions = roleConfig.optionsFor(activeParent)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Parent role switcher (વનરક્ષક / સ્ટાફ)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(AccessLevel.STAFF, AccessLevel.VERIFIED_MEMBER).forEach { parent ->
                val isSel = activeParent == parent
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSel) SubDeepGreen else SubIvoryBg,
                    border = BorderStroke(1.dp, if (isSel) SubGoldBorder else SubCardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable {
                            activeParent = parent
                            editingOption = null
                            newLabel = ""
                            newPin = ""
                            statusMsg = null
                        }
                        .testTag("sub_mgmt_parent_${parent.wireKey}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = parent.gujaratiTitle,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSel) SubGoldSoft else SubDeepGreen
                        )
                    }
                }
            }
        }

        // Existing options list
        activeOptions.forEachIndexed { idx, opt ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SubIvoryBg,
                border = BorderStroke(1.dp, if (editingOption?.id == opt.id) SubGoldBorder else SubCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${idx + 1}. ${opt.label}",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SubDeepGreen,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = {
                            editingOption = opt
                            newLabel = opt.label
                            newPin = ""
                            statusMsg = null
                        },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("sub_mgmt_edit_${opt.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "PIN / નામ બદલો",
                            tint = SubDeepGreen,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            isSaving = true
                            statusMsg = null
                            scope.launch {
                                val res = onDeleteSubOption(activeParent, opt.id)
                                isSaving = false
                                res.fold(
                                    onSuccess = {
                                        if (editingOption?.id == opt.id) {
                                            editingOption = null
                                            newLabel = ""
                                            newPin = ""
                                        }
                                        val msg = "✓ '${opt.label}' દૂર કરવામાં આવ્યું."
                                        isError = false
                                        statusMsg = msg
                                        onShowMessage(msg)
                                    },
                                    onFailure = { err ->
                                        isError = true
                                        statusMsg = err.localizedMessage ?: "ભૂલ આવી."
                                    }
                                )
                            }
                        },
                        enabled = !isSaving && activeOptions.size > 1,
                        modifier = Modifier.testTag("sub_mgmt_delete_${opt.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "દૂર કરો",
                            tint = if (activeOptions.size > 1) SubDangerRed else Color(0xFF94A3B8),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = SubCardBorder)

        Text(
            text = if (editingOption != null) "ઓપ્શન સુધારો / PIN બદલો:" else "નવો ${activeParent.gujaratiTitle} ઓપ્શન ઉમેરો:",
            fontFamily = GujaratiFontFamily,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = SubDeepGreen
        )

        OutlinedTextField(
            value = newLabel,
            onValueChange = { newLabel = it; statusMsg = null },
            label = { Text("ઓપ્શનનું નામ", fontFamily = GujaratiFontFamily) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("sub_mgmt_label_input")
        )

        OutlinedTextField(
            value = newPin,
            onValueChange = { newPin = it; statusMsg = null },
            label = {
                Text(
                    text = if (editingOption != null) "નવો PIN (ન બદલવો હોય તો ખાલી રાખો)" else "4-અંકનો PIN *",
                    fontFamily = GujaratiFontFamily
                )
            },
            visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { showPin = !showPin }) {
                    Icon(
                        imageVector = if (showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (showPin) "છુપાવો" else "બતાવો",
                        tint = SubDeepGreen
                    )
                }
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("sub_mgmt_pin_input")
        )

        if (statusMsg != null) {
            Text(
                text = statusMsg.orEmpty(),
                fontFamily = GujaratiFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isError) SubDangerRed else SubSuccessGreen
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (editingOption != null) {
                OutlinedButton(
                    onClick = {
                        editingOption = null
                        newLabel = ""
                        newPin = ""
                        statusMsg = null
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily)
                }
            }
            Button(
                onClick = {
                    isSaving = true
                    statusMsg = null
                    scope.launch {
                        val res = onUpsertSubOption(
                            activeParent,
                            editingOption?.id,
                            newLabel,
                            newPin.takeIf { it.isNotBlank() }
                        )
                        isSaving = false
                        res.fold(
                            onSuccess = {
                                val msg = if (editingOption != null) "✓ ઓપ્શન અને PIN અપડેટ થયા." else "✓ નવો ઓપ્શન ઉમેરાયો."
                                editingOption = null
                                newLabel = ""
                                newPin = ""
                                isError = false
                                statusMsg = msg
                                onShowMessage(msg)
                            },
                            onFailure = { err ->
                                isError = true
                                statusMsg = err.localizedMessage ?: "ભૂલ આવી."
                            }
                        )
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = SubDeepGreen),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("sub_mgmt_save_btn")
            ) {
                Icon(
                    imageVector = if (editingOption != null) Icons.Filled.Save else Icons.Filled.Add,
                    contentDescription = null,
                    tint = SubGoldSoft,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (editingOption != null) "અપડેટ કરો" else "ઉમેરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Admin-only section inside PasswordManagementDialog to add or remove હોદો dropdown options.
 */
@Composable
fun HodoManagementSection(
    hodoOptions: List<String>,
    onUpdateHodoOptions: suspend (List<String>) -> Result<DynamicRoleConfig>,
    onShowMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var newHodo by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "'હોદો' ડ્રોપડાઉનના હાલના ઓપ્શન્સ:",
            fontFamily = GujaratiFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = SubDeepGreen
        )

        hodoOptions.forEachIndexed { idx, hodo ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SubIvoryBg,
                border = BorderStroke(1.dp, SubCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${idx + 1}. $hodo",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SubDeepGreen,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val next = hodoOptions.filterNot { it == hodo }
                            isSaving = true
                            statusMsg = null
                            scope.launch {
                                val res = onUpdateHodoOptions(next)
                                isSaving = false
                                res.fold(
                                    onSuccess = {
                                        val msg = "✓ '$hodo' દૂર કરવામાં આવ્યો."
                                        isError = false
                                        statusMsg = msg
                                        onShowMessage(msg)
                                    },
                                    onFailure = { err ->
                                        isError = true
                                        statusMsg = err.localizedMessage ?: "ભૂલ આવી."
                                    }
                                )
                            }
                        },
                        enabled = !isSaving && hodoOptions.size > 1,
                        modifier = Modifier.testTag("hodo_mgmt_delete_$idx")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "હોદો દૂર કરો",
                            tint = if (hodoOptions.size > 1) SubDangerRed else Color(0xFF94A3B8),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = SubCardBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newHodo,
                onValueChange = { newHodo = it; statusMsg = null },
                label = { Text("નવો હોદો ઉમેરો", fontFamily = GujaratiFontFamily) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).testTag("hodo_mgmt_new_input")
            )
            Button(
                onClick = {
                    val clean = newHodo.trim()
                    if (clean.length < 2) {
                        isError = true
                        statusMsg = "કૃપા કરીને માન્ય હોદો લખો."
                        return@Button
                    }
                    if (clean in hodoOptions) {
                        isError = true
                        statusMsg = "આ હોદો પહેલેથી યાદીમાં છે."
                        return@Button
                    }
                    isSaving = true
                    statusMsg = null
                    scope.launch {
                        val res = onUpdateHodoOptions(hodoOptions + clean)
                        isSaving = false
                        res.fold(
                            onSuccess = {
                                newHodo = ""
                                val msg = "✓ '$clean' હોદો ઉમેરાયો."
                                isError = false
                                statusMsg = msg
                                onShowMessage(msg)
                            },
                            onFailure = { err ->
                                isError = true
                                statusMsg = err.localizedMessage ?: "ભૂલ આવી."
                            }
                        )
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = SubDeepGreen),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 52.dp).testTag("hodo_mgmt_add_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = SubGoldSoft, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("ઉમેરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        }

        if (statusMsg != null) {
            Text(
                text = statusMsg.orEmpty(),
                fontFamily = GujaratiFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isError) SubDangerRed else SubSuccessGreen
            )
        }
    }
}
