package com.example.ui.sos

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SosAlertEntity
import com.example.data.model.ForestCatalogs
import com.example.data.model.SosStatus
import com.example.data.preferences.OfficerSession
import com.example.ui.components.GujaratiDropdown
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.ReportAndExportEngine
import kotlinx.coroutines.launch
import java.util.Locale

private const val CUSTOM_CATEGORY_OPTION = "અન્ય (જાતે લખો)"

@Composable
fun SosEmergencyScreen(
    session: OfficerSession,
    isOnline: Boolean,
    sosAlerts: List<SosAlertEntity>,
    onClose: () -> Unit,
    onUpdateEmergencyContacts: (foresterPhone: String, rfoPhone: String, controlRoomPhone: String) -> Unit,
    onCreateOrUpdateSos: (SosAlertEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(ForestCatalogs.sosCategories.first()) }
    var customCategoryText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var lat by remember { mutableDoubleStateOf(0.0) }
    var lng by remember { mutableDoubleStateOf(0.0) }
    var photoPaths by remember { mutableStateOf<List<String>>(emptyList()) }
    var generatedMessage by remember { mutableStateOf("") }
    var showContactsDialog by remember { mutableStateOf(false) }
    var isRefreshingGps by remember { mutableStateOf(false) }

    fun openMapLocation(targetLat: Double, targetLng: Double) {
        if (targetLat == 0.0 && targetLng == 0.0) {
            onShowMessage("પહેલા તાત્કાલિક GPS લોકેશન લો.")
            return
        }
        val uri = Uri.parse(String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", targetLat, targetLng))
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }.onFailure {
            onShowMessage("નકશા એપ ખોલી શકાઈ નથી.")
        }
    }

    fun refreshGps() {
        isRefreshingGps = true
        scope.launch {
            val loc = LocationHelper.getCurrentLocation(context)
            isRefreshingGps = false
            if (loc != null) {
                lat = loc.latitude
                lng = loc.longitude
                onShowMessage("SOS માટે લાઈવ GPS લોકેશન અપડેટ થયું.")
            } else {
                onShowMessage("GPS સિગ્નલ મળ્યું નથી. કૃપા કરીને GPS ચાલુ કરો.")
            }
        }
    }

    val gpsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            refreshGps()
        } else {
            onShowMessage("GPS પરવાનગી આપવામાં આવી નથી.")
        }
    }

    LaunchedEffect(Unit) {
        if (LocationHelper.hasLocationPermission(context)) {
            LocationHelper.getCurrentLocation(context)?.let {
                lat = it.latitude
                lng = it.longitude
            }
        }
    }

    val effectiveCategory = remember(selectedCategory, customCategoryText) {
        if (selectedCategory == CUSTOM_CATEGORY_OPTION) {
            customCategoryText.trim().ifBlank { "અન્ય ઇમરજન્સી" }
        } else {
            selectedCategory
        }
    }

    fun buildSosMessage(dateTime: String): String {
        val staff = session.displayName.ifBlank { session.role.badgeTitle }
        return ReportAndExportEngine.generateSosGujaratiMessage(
            category = effectiveCategory,
            staffName = staff,
            roleLabel = session.role.gujaratiTitle,
            dateTime = dateTime,
            lat = lat,
            lng = lng,
            notes = notes
        )
    }

    if (showContactsDialog) {
        SosEmergencyContactsDialog(
            initialForesterPhone = session.foresterPhone,
            initialRfoPhone = session.rfoPhone,
            initialControlRoomPhone = session.controlRoomPhone,
            onDismiss = { showContactsDialog = false },
            onSave = { foresterPh, rfoPh, controlPh ->
                onUpdateEmergencyContacts(foresterPh, rfoPh, controlPh)
                showContactsDialog = false
            },
            onCallControlRoom = { phone ->
                ReportAndExportEngine.openPhoneDialer(context, phone)
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Non-sticky (Normal Flow) Unified Official Header — scrolls smoothly with content
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HeaderDeepGreen)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("sos_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "પાછા જાઓ",
                            tint = Color.White
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(HeaderSosRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "SOS ઇમરજન્સી સેન્ટર",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(HeaderRoyalGold)
                )
            }
        }

        // 2. 'SOS ઇમરજન્સી કંટ્રોલ' Card with 3 Equal Buttons (Centered 'નંબર સેટ કરો')
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = HeaderDeepGreen),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(HeaderSosRed),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "SOS",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SOS ઇમરજન્સી કંટ્રોલ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = if (isOnline) "ઓનલાઇન • તાત્કાલિક ક્લાઉડ સિંક સક્રિય"
                                else "ઓફલાઇન • લોકલ સુરક્ષિત સ્ટોર (બાકી ડિલિવરી)",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = HeroPillGoldBg
                            )
                        }
                    }

                    // Single row of 3 equal-sized buttons — 'નંબર સેટ કરો' strictly centered
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (session.foresterPhone.isNotBlank()) {
                                    ReportAndExportEngine.openPhoneDialer(context, session.foresterPhone)
                                } else {
                                    onShowMessage("વનપાલ નંબર સેટ કરો.")
                                    showContactsDialog = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = HeaderDeepGreen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("call_forester_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "વનપાલ કોલ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = { showContactsDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeroPillGoldBg,
                                contentColor = HeaderDeepGreen
                            ),
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sos_set_numbers_button")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "નંબર સેટ કરો",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = {
                                if (session.rfoPhone.isNotBlank()) {
                                    ReportAndExportEngine.openPhoneDialer(context, session.rfoPhone)
                                } else {
                                    onShowMessage("RFO નંબર સેટ કરો.")
                                    showContactsDialog = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = HeaderDeepGreen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("call_rfo_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "RFO કોલ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = "વનપાલ: ${session.foresterPhone.ifBlank { "સેટ નથી" }}  |  RFO: ${session.rfoPhone.ifBlank { "સેટ નથી" }}",
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 3. 'નવું SOS ઇમરજન્સી એલર્ટ બનાવો' Form Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, HrmsExecBorder),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(HeaderSosRed)
                        )
                        Text(
                            text = "નવું SOS ઇમરજન્સી એલર્ટ બનાવો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                    }

                    GujaratiDropdown(
                        label = "ઇમરજન્સી શ્રેણી (8 શ્રેણીઓ)",
                        selectedValue = selectedCategory,
                        options = ForestCatalogs.sosCategories,
                        onSelected = { selectedCategory = it }
                    )

                    if (selectedCategory == CUSTOM_CATEGORY_OPTION) {
                        OutlinedTextField(
                            value = customCategoryText,
                            onValueChange = { customCategoryText = it.take(80) },
                            label = {
                                Text(
                                    text = "અન્ય ઇમરજન્સી શ્રેણી જાતે લખો",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HeaderDeepGreen,
                                unfocusedBorderColor = HrmsExecBorder,
                                focusedLabelColor = HeaderDeepGreen
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sos_custom_category_input")
                        )
                    }

                    // GPS Refresh + View on Map Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (LocationHelper.hasLocationPermission(context)) {
                                    refreshGps()
                                } else {
                                    gpsLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },
                            border = BorderStroke(1.1.dp, HeaderDeepGreen.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HrmsExecBg,
                                contentColor = HeaderDeepGreen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sos_gps_refresh_button")
                        ) {
                            if (isRefreshingGps) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = HeaderDeepGreen
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.MyLocation,
                                    contentDescription = "GPS રિફ્રેશ",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (lat != 0.0 || lng != 0.0) {
                                    String.format(Locale.US, "GPS: %.5f, %.5f", lat, lng)
                                } else {
                                    "લાઈવ GPS લોકેશન લો"
                                },
                                fontFamily = if (lat != 0.0 || lng != 0.0) HeaderEnglishSansFamily else GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }

                        OutlinedButton(
                            onClick = { openMapLocation(lat, lng) },
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = HrmsExecGoldSoft,
                                contentColor = HeaderDeepGreen
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sos_view_on_map_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = "નકશા પર જુઓ",
                                tint = HeaderSosRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "નકશા પર જુઓ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Multi-Photo Camera & Gallery Picker
                    SosMultiPhotoPicker(
                        photos = photoPaths,
                        latitude = lat,
                        longitude = lng,
                        beatName = session.assignedBeat,
                        staffName = session.displayName.ifBlank { session.role.badgeTitle },
                        onPhotosChanged = { photoPaths = it },
                        onMessage = onShowMessage
                    )

                    GujaratiVoiceTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "તાત્કાલિક પરિસ્થિતિની વિગત",
                        minLines = 2,
                        testTagName = "sos_notes_input",
                        onVoiceError = onShowMessage,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Two Clear Primary Action Buttons (no duplicate 'SOS SOS')
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val now = DateTimeHelper.nowDateTime()
                                val staff = session.displayName.ifBlank { session.role.badgeTitle }
                                val msg = buildSosMessage(now)
                                generatedMessage = msg
                                val initialStatus = if (isOnline) SosStatus.CREATED.name else SosStatus.PENDING.name
                                onCreateOrUpdateSos(
                                    SosAlertEntity(
                                        id = "",
                                        ownerUid = "",
                                        category = effectiveCategory,
                                        dateTime = now,
                                        latitude = lat,
                                        longitude = lng,
                                        reportingStaff = staff,
                                        photoPath = joinSosPhotoPaths(photoPaths),
                                        message = msg,
                                        status = initialStatus
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeaderSosRed,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("activate_sos_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "SOS એલર્ટ સક્રિય કરો",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                val now = DateTimeHelper.nowDateTime()
                                val msg = buildSosMessage(now)
                                generatedMessage = msg
                                ReportAndExportEngine.openWhatsAppShare(context, msg)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeaderDeepGreen,
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sos_send_whatsapp_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "WhatsApp પર મોકલો",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Prepared Message Preview Card
        if (generatedMessage.isNotBlank()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MarkChatRead,
                                contentDescription = null,
                                tint = HeaderDeepGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "તૈયાર થયેલ ગુજરાતી SOS સંદેશ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen
                            )
                        }
                        Text(
                            text = generatedMessage,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            color = HrmsExecSlateDark
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { ReportAndExportEngine.openWhatsAppShare(context, generatedMessage) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HeaderDeepGreen,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("WhatsApp ખોલો", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    ReportAndExportEngine.copyToClipboard(context, "SOS Alert", generatedMessage)
                                    onShowMessage("SOS સંદેશ કોપી થયો.")
                                },
                                border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = HeaderDeepGreen),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("કોપી", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }
        }

        // 4. 'SOS ઇતિહાસ અને સ્ટેટસ' Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SOS ઇતિહાસ અને સ્ટેટસ (${sosAlerts.size})",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            }
        }

        if (sosAlerts.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("sos_empty_state_card"),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, HrmsExecBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(HeaderDeepGreen.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = HeaderDeepGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = "હાલ કોઈ સક્રિય SOS એલર્ટ નથી.",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = HrmsExecSlate,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(sosAlerts, key = { it.id }) { alert ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SosHistoryAlertCard(
                        alert = alert,
                        onShareWhatsApp = { ReportAndExportEngine.openWhatsAppShare(context, alert.message) },
                        onOpenMap = { openMapLocation(alert.latitude, alert.longitude) },
                        onAdvanceStatus = { nextStatus ->
                            onCreateOrUpdateSos(alert.copy(status = nextStatus.name))
                        }
                    )
                }
            }
        }

        // Safe-area bottom padding so nothing hides behind Android 3-button navigation bar
        item {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(32.dp)
            )
        }
    }
}
