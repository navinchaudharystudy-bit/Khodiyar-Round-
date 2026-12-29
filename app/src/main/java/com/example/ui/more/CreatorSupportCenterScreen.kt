package com.example.ui.more

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.model.SUPER_ADMIN_DISPLAY_NAME
import com.example.data.model.SUPER_ADMIN_EMAIL
import com.example.data.repository.AppFeedbackItem
import com.example.data.repository.CreatorProfileData
import com.example.data.repository.CreatorProfileRepository
import com.example.data.repository.CreatorSocialLink
import com.example.data.repository.SocialPlatform
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val SupportDeepGreen = Color(0xFF0B3624)
private val SupportDeepGreenTop = Color(0xFF104B32)
private val SupportGold = Color(0xFFD4AF37)
private val SupportGoldSoft = Color(0xFFEBD17E)
private val SupportGoldLabel = Color(0xFFC59B27)
private val SupportCreamBg = Color(0xFFF8FAF7)
private val SupportDivider = Color(0xFFE6ECE4)
private val SupportTextDark = Color(0xFF13241C)
private val SupportTextMuted = Color(0xFF52635B)
private val WhatsAppGreen = Color(0xFF1B8E4A)

/**
 * Upgraded 'સંપર્ક અને હેલ્પ સેન્ટર' (About / Creator Profile) screen.
 * - Real-time synced via Firestore `settings/creatorProfile` with offline SharedPreferences cache.
 * - Edit profile, upload photo, manage social links, and view/delete `appFeedback` are
 *   STRICTLY restricted to Super Admin (`N.K. Chaudhari`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatorSupportCenterScreen(
    isSuperAdmin: Boolean,
    contactEmail: String,
    contactPhone: String,
    onSaveContact: (email: String, phone: String) -> Unit,
    defaultUserName: String = "",
    defaultUserBeat: String = "",
    defaultUserEmail: String = "",
    onShowMessage: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(context) { CreatorProfileRepository(context) }

    val profile by remember(repo, contactEmail, contactPhone) {
        repo.observeProfile(fallbackEmail = contactEmail, fallbackPhone = contactPhone)
    }.collectAsState(
        initial = remember(repo, contactEmail, contactPhone) {
            repo.loadCachedProfile(fallbackEmail = contactEmail, fallbackPhone = contactPhone)
        }
    )

    val feedbackList by remember(repo, isSuperAdmin) {
        repo.observeFeedback(isSuperAdmin = isSuperAdmin)
    }.collectAsState(initial = emptyList())

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showSocialManagerDialog by remember { mutableStateOf(false) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var showFeedbackInboxDialog by remember { mutableStateOf(false) }
    var isUploadingPhoto by remember { mutableStateOf(false) }

    val notify: (String) -> Unit = { msg ->
        if (onShowMessage != null) {
            onShowMessage(msg)
        } else {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val avatarBitmap: Bitmap? = remember(profile.photoBase64) {
        CreatorProfileRepository.decodeBase64ToBitmap(profile.photoBase64)
    }

    // Zero-permission Android Photo Picker (Super Admin ONLY)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null || !isSuperAdmin) return@rememberLauncherForActivityResult
        scope.launch {
            isUploadingPhoto = true
            val compressed = CreatorProfileRepository.compressPickedImageToBase64(context, uri)
            compressed.onSuccess { base64 ->
                val updated = profile.copy(photoBase64 = base64)
                val res = repo.saveProfile(isSuperAdmin = true, profile = updated)
                res.onSuccess {
                    notify("પ્રોફાઈલ ફોટો સફળતાપૂર્વક અપડેટ થયો.")
                }.onFailure { err ->
                    notify(err.localizedMessage ?: "ફોટો સાચવવામાં ભૂલ આવી.")
                }
            }.onFailure { err ->
                notify(err.localizedMessage ?: "ફોટો પ્રોસેસ થઈ શક્યો નથી.")
            }
            isUploadingPhoto = false
        }
    }

    val displayEmail = profile.email.ifBlank { contactEmail.ifBlank { SUPER_ADMIN_EMAIL } }
    val displayPhone = profile.phone.ifBlank { contactPhone }
    val bottomSafePadding = 72.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SupportCreamBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Top Official Profile Card (Dark Green + Royal Gold Border)
            Surface(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.6.dp, SupportGold),
                shadowElevation = 5.dp,
                color = SupportDeepGreen,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("creator_profile_hero_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(SupportDeepGreenTop, SupportDeepGreen)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 20.dp)
                ) {
                    // Super Admin ONLY Edit Button on top-right
                    if (isSuperAdmin) {
                        Surface(
                            onClick = { showEditProfileDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, SupportGoldSoft.copy(alpha = 0.8f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .heightIn(min = 48.dp)
                                .testTag("creator_edit_profile_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "ફેરફાર કરો",
                                    tint = SupportGoldSoft,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "ફેરફાર",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SupportGoldSoft
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (isSuperAdmin) 10.dp else 0.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Circular Profile Photo + Optional Super Admin Camera Badge
                        Box(
                            modifier = Modifier.size(110.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .border(2.5.dp, SupportGold, CircleShape)
                                    .padding(3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (avatarBitmap != null) {
                                    Image(
                                        bitmap = avatarBitmap.asImageBitmap(),
                                        contentDescription = "એપ નિર્માતા ફોટો",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(SupportDeepGreen),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.WorkspacePremium,
                                            contentDescription = "એપ નિર્માતા બેજ",
                                            tint = SupportGoldSoft,
                                            modifier = Modifier.size(46.dp)
                                        )
                                    }
                                }
                                if (isUploadingPhoto) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.45f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = SupportGoldSoft,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }

                            if (isSuperAdmin) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !isUploadingPhoto) {
                                            photoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                        .testTag("creator_change_photo_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(SupportGoldSoft)
                                            .border(1.5.dp, SupportDeepGreen, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CameraAlt,
                                            contentDescription = "ફોટો બદલો",
                                            tint = SupportDeepGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Golden Pill Badge
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SupportGoldSoft,
                            border = BorderStroke(1.dp, SupportGold)
                        ) {
                            Text(
                                text = "એપ નિર્માતા & સુપર એડમિન",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SupportDeepGreen,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                        }

                        Text(
                            text = SUPER_ADMIN_DISPLAY_NAME,
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 23.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "(${profile.gujaratiName})",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SupportGoldSoft,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // 2. Official Editable Details Card (Bold Larger Gold Labels #C59B27)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                border = BorderStroke(1.dp, SupportGold.copy(alpha = 0.45f)),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "સત્તાવાર પરિચય અને સંપર્ક",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = SupportDeepGreen
                        )
                        if (isSuperAdmin) {
                            IconButton(
                                onClick = { showEditProfileDialog = true },
                                modifier = Modifier.testTag("creator_edit_info_icon_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "માહિતીમાં ફેરફાર કરો",
                                    tint = SupportDeepGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = SupportDivider)

                    SupportInfoRow(
                        icon = Icons.Filled.Badge,
                        label = "હોદ્દો",
                        value = profile.designation,
                        isEnglishValue = false
                    )
                    HorizontalDivider(color = SupportDivider)
                    SupportInfoRow(
                        icon = Icons.Filled.LocationOn,
                        label = "પોસ્ટિંગ",
                        value = profile.posting,
                        isEnglishValue = false
                    )
                    HorizontalDivider(color = SupportDivider)
                    SupportInfoRow(
                        icon = Icons.Filled.Home,
                        label = "મૂળ વતન",
                        value = profile.nativePlace,
                        isEnglishValue = false
                    )
                    HorizontalDivider(color = SupportDivider)
                    SupportInfoRow(
                        icon = Icons.Filled.AutoAwesome,
                        label = "એપનો હેતુ",
                        value = profile.purpose,
                        isEnglishValue = false
                    )
                    HorizontalDivider(color = SupportDivider)
                    SupportInfoRow(
                        icon = Icons.Filled.Email,
                        label = "સંપર્ક માહિતી • ઈમેઈલ",
                        value = displayEmail,
                        isEnglishValue = true
                    )
                    if (displayPhone.isNotBlank()) {
                        HorizontalDivider(color = SupportDivider)
                        SupportInfoRow(
                            icon = Icons.Filled.Phone,
                            label = "મોબાઈલ નંબર",
                            value = displayPhone,
                            isEnglishValue = true
                        )
                    }
                }
            }

            // 3. Social Media ID Section
            if (profile.socialLinks.isNotEmpty() || isSuperAdmin) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SupportGold.copy(alpha = 0.42f)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "સોશિયલ મીડિયા",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = SupportGoldLabel
                            )
                            if (isSuperAdmin) {
                                OutlinedButton(
                                    onClick = { showSocialManagerDialog = true },
                                    border = BorderStroke(1.dp, SupportGold),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("creator_manage_social_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        tint = SupportDeepGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "ઉમેરો / ફેરફાર",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SupportDeepGreen
                                    )
                                }
                            }
                        }

                        if (profile.socialLinks.isEmpty()) {
                            Text(
                                text = "હજી કોઈ સોશિયલ મીડિયા લિંક ઉમેરી નથી. 'ઉમેરો / ફેરફાર' પર ક્લિક કરીને ઉમેરો.",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 13.sp,
                                color = SupportTextMuted
                            )
                        } else {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                profile.socialLinks.forEach { link ->
                                    val brandColor = Color(link.platform.brandHex)
                                    Surface(
                                        onClick = {
                                            val url = link.launchUrl()
                                            if (url != null) {
                                                openExternalUrl(context, url) {
                                                    notify("લિંક ખોલી શકાઈ નથી.")
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = brandColor.copy(alpha = 0.10f),
                                        border = BorderStroke(1.dp, brandColor.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("social_link_${link.platform.wireKey}")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            Icon(
                                                imageVector = socialPlatformIcon(link.platform),
                                                contentDescription = link.platform.label,
                                                tint = brandColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = link.platform.label,
                                                fontFamily = HeaderEnglishSansFamily,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = SupportTextDark
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. App Help & Support Center Card (Available to ALL users)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                border = BorderStroke(1.dp, SupportGold.copy(alpha = 0.42f)),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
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
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SupportDeepGreen.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SupportAgent,
                                contentDescription = "એપ હેલ્પ & સપોર્ટ",
                                tint = SupportDeepGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "એપ હેલ્પ & સપોર્ટ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = SupportDeepGreen
                            )
                            Text(
                                text = "મદદ, તકનીકી સપોર્ટ અને સૂચન માટે",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = SupportTextMuted
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HelpActionButton(
                            icon = Icons.Filled.Call,
                            label = "કૉલ કરો",
                            containerColor = SupportDeepGreen,
                            contentColor = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("help_call_button"),
                            onClick = {
                                val digits = displayPhone.filter { it.isDigit() || it == '+' }
                                if (digits.length < 7) {
                                    notify("કૉલ માટે મોબાઈલ નંબર હજી ઉમેરાયો નથી.")
                                } else {
                                    openExternalUrl(context, "tel:$digits") {
                                        notify("ડાયલર ખોલી શકાયું નથી.")
                                    }
                                }
                            }
                        )
                        HelpActionButton(
                            icon = Icons.Filled.Forum,
                            label = "WhatsApp મદદ",
                            containerColor = WhatsAppGreen,
                            contentColor = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("help_whatsapp_button"),
                            onClick = {
                                val rawDigits = displayPhone.filter { it.isDigit() }
                                if (rawDigits.length < 10) {
                                    notify("WhatsApp માટે મોબાઈલ નંબર હજી ઉમેરાયો નથી.")
                                } else {
                                    val phoneIntl = if (rawDigits.length == 10) "91$rawDigits" else rawDigits
                                    val msg = Uri.encode("નમસ્તે, મને Khodiyar Round એપમાં મદદ જોઈએ છે.")
                                    openExternalUrl(context, "https://wa.me/$phoneIntl?text=$msg") {
                                        notify("WhatsApp ખોલી શકાયું નથી.")
                                    }
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HelpActionButton(
                            icon = Icons.Filled.Email,
                            label = "ઈમેઈલ",
                            containerColor = SupportGoldSoft.copy(alpha = 0.32f),
                            contentColor = SupportDeepGreen,
                            borderColor = SupportGold,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("help_email_button"),
                            onClick = {
                                val subject = Uri.encode("Khodiyar Round - મદદ / સૂચન")
                                openExternalUrl(context, "mailto:$displayEmail?subject=$subject") {
                                    notify("ઈમેઈલ એપ મળી નથી.")
                                }
                            }
                        )
                        HelpActionButton(
                            icon = Icons.Filled.Feedback,
                            label = "સમસ્યા / સૂચન",
                            containerColor = Color.White,
                            contentColor = SupportDeepGreen,
                            borderColor = SupportDeepGreen.copy(alpha = 0.45f),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("help_feedback_button"),
                            onClick = { showFeedbackDialog = true }
                        )
                    }

                    // Super Admin ONLY: Feedback Inbox
                    if (isSuperAdmin) {
                        HorizontalDivider(color = SupportDivider)
                        Surface(
                            onClick = { showFeedbackInboxDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = SupportGoldSoft.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, SupportGold),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("super_admin_feedback_inbox_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Inbox,
                                        contentDescription = "સૂચન ઇનબોક્સ",
                                        tint = SupportDeepGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "મળેલ સમસ્યા / સૂચન (ઇનબોક્સ)",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SupportDeepGreen
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = SupportDeepGreen
                                ) {
                                    Text(
                                        text = "${feedbackList.size}",
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SupportGoldSoft,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Footer: App Version + Share Button
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, SupportDivider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "App Version",
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SupportTextMuted
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = SupportDeepGreen
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val shareText = buildString {
                                append("Khodiyar Round (v${BuildConfig.VERSION_NAME})\n")
                                append("એપ નિર્માતા: $SUPER_ADMIN_DISPLAY_NAME (${profile.gujaratiName})\n")
                                append("હોદ્દો: ${profile.designation}\n")
                                append("ઈમેઈલ: $displayEmail")
                                if (displayPhone.isNotBlank()) {
                                    append("\nફોન: $displayPhone")
                                }
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "શેર કરો"))
                            }.onFailure {
                                notify("શેર કરી શકાયું નથી.")
                            }
                        },
                        border = BorderStroke(1.dp, SupportGold),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("creator_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "શેર કરો",
                            tint = SupportDeepGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "શેર કરો",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = SupportDeepGreen
                        )
                    }
                }
            }

            // Generous safe bottom padding clear of navigation bar & bottom menu
            Spacer(modifier = Modifier.height(bottomSafePadding))
        }
    }

    // Super Admin ONLY: Full Profile Edit Modal
    if (showEditProfileDialog && isSuperAdmin) {
        EditCreatorProfileDialog(
            initial = profile.copy(email = displayEmail, phone = displayPhone),
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRemovePhoto = {
                scope.launch {
                    val res = repo.saveProfile(true, profile.copy(photoBase64 = ""))
                    res.onSuccess { notify("ફોટો દૂર કરવામાં આવ્યો.") }
                        .onFailure { notify(it.localizedMessage ?: "ભૂલ આવી.") }
                }
            },
            onDismiss = { showEditProfileDialog = false },
            onSave = { updated ->
                scope.launch {
                    val res = repo.saveProfile(isSuperAdmin = true, profile = updated)
                    res.onSuccess {
                        onSaveContact(updated.email, updated.phone)
                        notify("માહિતી સફળતાપૂર્વક અપડેટ થઈ.")
                        showEditProfileDialog = false
                    }.onFailure { err ->
                        notify(err.localizedMessage ?: "માહિતી સાચવવામાં ભૂલ આવી.")
                    }
                }
            }
        )
    }

    // Super Admin ONLY: Social Media Links Manager Modal
    if (showSocialManagerDialog && isSuperAdmin) {
        ManageSocialLinksDialog(
            initialLinks = profile.socialLinks,
            onDismiss = { showSocialManagerDialog = false },
            onSave = { newLinks ->
                scope.launch {
                    val res = repo.saveProfile(
                        isSuperAdmin = true,
                        profile = profile.copy(socialLinks = newLinks)
                    )
                    res.onSuccess {
                        notify("સોશિયલ મીડિયા લિંક સાચવાઈ ગઈ.")
                        showSocialManagerDialog = false
                    }.onFailure { err ->
                        notify(err.localizedMessage ?: "લિંક સાચવવામાં ભૂલ આવી.")
                    }
                }
            }
        )
    }

    // Feedback Form Modal (Available to ALL users -> writes to Firestore appFeedback)
    if (showFeedbackDialog) {
        SubmitFeedbackDialog(
            defaultName = defaultUserName,
            defaultBeat = defaultUserBeat,
            onDismiss = { showFeedbackDialog = false },
            onSubmit = { name, beat, message ->
                scope.launch {
                    val res = repo.submitFeedback(
                        senderName = name,
                        beatName = beat,
                        senderEmail = defaultUserEmail,
                        message = message
                    )
                    res.onSuccess {
                        notify("તમારો સંદેશ સુપર એડમિનને મોકલી દેવામાં આવ્યો છે.")
                        showFeedbackDialog = false
                    }.onFailure { err ->
                        notify(err.localizedMessage ?: "સંદેશ મોકલવામાં ભૂલ આવી.")
                    }
                }
            }
        )
    }

    // Super Admin ONLY: Feedback Inbox Modal
    if (showFeedbackInboxDialog && isSuperAdmin) {
        FeedbackInboxDialog(
            items = feedbackList,
            onDismiss = { showFeedbackInboxDialog = false },
            onDelete = { id ->
                scope.launch {
                    val res = repo.deleteFeedback(isSuperAdmin = true, feedbackId = id)
                    res.onSuccess {
                        notify("સૂચન ડિલીટ કરવામાં આવ્યું.")
                    }.onFailure { err ->
                        notify(err.localizedMessage ?: "ડિલીટ કરવામાં ભૂલ આવી.")
                    }
                }
            }
        )
    }
}

@Composable
private fun SupportInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    isEnglishValue: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SupportDeepGreen.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = SupportDeepGreen,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            // Larger & Bold Gold/Amber label (#C59B27) per design request
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = SupportGoldLabel
            )
            Text(
                text = value,
                fontFamily = if (isEnglishValue) HeaderEnglishSansFamily else GujaratiFontFamily,
                fontSize = if (isEnglishValue) 14.sp else 14.5.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Medium,
                color = SupportTextDark
            )
        }
    }
}

@Composable
private fun HelpActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = borderColor?.let { BorderStroke(1.dp, it) },
        modifier = modifier.heightIn(min = 50.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EditCreatorProfileDialog(
    initial: CreatorProfileData,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (CreatorProfileData) -> Unit
) {
    var gujaratiName by remember { mutableStateOf(initial.gujaratiName) }
    var designation by remember { mutableStateOf(initial.designation) }
    var posting by remember { mutableStateOf(initial.posting) }
    var nativePlace by remember { mutableStateOf(initial.nativePlace) }
    var purpose by remember { mutableStateOf(initial.purpose) }
    var email by remember { mutableStateOf(initial.email) }
    var phone by remember { mutableStateOf(initial.phone) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color.White,
        title = {
            Text(
                text = "પ્રોફાઈલ માહિતીમાં ફેરફાર",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                color = SupportDeepGreen
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickPhoto,
                        border = BorderStroke(1.dp, SupportGold),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            Icons.Outlined.PhotoCamera,
                            contentDescription = null,
                            tint = SupportDeepGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("ફોટો બદલો", fontFamily = GujaratiFontFamily, color = SupportDeepGreen, fontSize = 12.sp)
                    }
                    if (initial.photoBase64.isNotBlank()) {
                        OutlinedButton(
                            onClick = onRemovePhoto,
                            border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.5f)),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "ફોટો દૂર કરો",
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = gujaratiName,
                    onValueChange = { gujaratiName = it },
                    label = { Text("પૂરું નામ (ગુજરાતી)", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = designation,
                    onValueChange = { designation = it },
                    label = { Text("હોદ્દો", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = posting,
                    onValueChange = { posting = it },
                    label = { Text("પોસ્ટિંગ", fontFamily = GujaratiFontFamily) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nativePlace,
                    onValueChange = { nativePlace = it },
                    label = { Text("મૂળ વતન", fontFamily = GujaratiFontFamily) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text("એપનો હેતુ", fontFamily = GujaratiFontFamily) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("ઈમેઈલ સરનામું", fontFamily = GujaratiFontFamily) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("મોબાઈલ નંબર (Call / WhatsApp)", fontFamily = GujaratiFontFamily) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            gujaratiName = gujaratiName,
                            designation = designation,
                            posting = posting,
                            nativePlace = nativePlace,
                            purpose = purpose,
                            email = email,
                            phone = phone
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = SupportDeepGreen),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("creator_save_profile_button")
            ) {
                Text("સાચવો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = SupportTextMuted)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageSocialLinksDialog(
    initialLinks: List<CreatorSocialLink>,
    onDismiss: () -> Unit,
    onSave: (List<CreatorSocialLink>) -> Unit
) {
    var links by remember { mutableStateOf(initialLinks) }
    var selectedPlatform by remember { mutableStateOf(SocialPlatform.INSTAGRAM) }
    var expanded by remember { mutableStateOf(false) }
    var handleInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color.White,
        title = {
            Text(
                text = "સોશિયલ મીડિયા લિંક મેનેજ કરો",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                color = SupportDeepGreen
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedPlatform.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("પ્લેટફોર્મ", fontFamily = GujaratiFontFamily) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        SocialPlatform.entries.forEach { platform ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = socialPlatformIcon(platform),
                                            contentDescription = null,
                                            tint = Color(platform.brandHex),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(platform.label, fontFamily = HeaderEnglishSansFamily)
                                    }
                                },
                                onClick = {
                                    selectedPlatform = platform
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = handleInput,
                    onValueChange = { handleInput = it },
                    label = { Text(selectedPlatform.gujaratiHint, fontFamily = GujaratiFontFamily) },
                    placeholder = { Text(selectedPlatform.placeholder, fontFamily = HeaderEnglishSansFamily, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val clean = handleInput.trim()
                        if (clean.isNotEmpty()) {
                            val existingIdx = links.indexOfFirst { it.platform == selectedPlatform }
                            links = if (existingIdx >= 0) {
                                links.toMutableList().apply {
                                    this[existingIdx] = this[existingIdx].copy(handleOrUrl = clean)
                                }
                            } else {
                                links + CreatorSocialLink(
                                    id = "${selectedPlatform.wireKey}_${UUID.randomUUID().toString().take(6)}",
                                    platform = selectedPlatform,
                                    handleOrUrl = clean
                                )
                            }
                            handleInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SupportDeepGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("યાદીમાં ઉમેરો / અપડેટ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }

                if (links.isNotEmpty()) {
                    HorizontalDivider(color = SupportDivider)
                    links.forEach { link ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SupportCreamBg,
                            border = BorderStroke(1.dp, SupportDivider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = socialPlatformIcon(link.platform),
                                    contentDescription = link.platform.label,
                                    tint = Color(link.platform.brandHex),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = link.platform.label,
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = SupportTextDark
                                    )
                                    Text(
                                        text = link.handleOrUrl,
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 11.5.sp,
                                        color = SupportTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        selectedPlatform = link.platform
                                        handleInput = link.handleOrUrl
                                    }
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = "ફેરફાર",
                                        tint = SupportDeepGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { links = links.filterNot { it.id == link.id } }
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "ડિલીટ",
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(links) },
                colors = ButtonDefaults.buttonColors(containerColor = SupportDeepGreen),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("સાચવો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = SupportTextMuted)
            }
        }
    )
}

@Composable
private fun SubmitFeedbackDialog(
    defaultName: String,
    defaultBeat: String,
    onDismiss: () -> Unit,
    onSubmit: (name: String, beat: String, message: String) -> Unit
) {
    var name by remember { mutableStateOf(defaultName) }
    var beat by remember { mutableStateOf(defaultBeat) }
    var message by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color.White,
        title = {
            Text(
                text = "સમસ્યા / સૂચન મોકલો",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                color = SupportDeepGreen
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("તમારું નામ", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = beat,
                    onValueChange = { beat = it },
                    label = { Text("બીટ / રાઉન્ડ", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = {
                        message = it
                        if (showError && it.isNotBlank()) showError = false
                    },
                    label = { Text("સમસ્યા અથવા સૂચન લખો *", fontFamily = GujaratiFontFamily) },
                    minLines = 3,
                    maxLines = 6,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text("કૃપા કરીને સંદેશ લખો.", fontFamily = GujaratiFontFamily) }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (message.trim().isEmpty()) {
                        showError = true
                    } else {
                        onSubmit(name.trim(), beat.trim(), message.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SupportDeepGreen),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_feedback_confirm_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("મોકલો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = SupportTextMuted)
            }
        }
    )
}

@Composable
private fun FeedbackInboxDialog(
    items: List<AppFeedbackItem>,
    onDismiss: () -> Unit,
    onDelete: (String) -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color.White,
        title = {
            Text(
                text = "મળેલ સમસ્યા / સૂચન (${items.size})",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                color = SupportDeepGreen
            )
        },
        text = {
            if (items.isEmpty()) {
                Text(
                    text = "હાલ કોઈ નવી સમસ્યા કે સૂચન આવ્યા નથી.",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 14.sp,
                    color = SupportTextMuted
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SupportCreamBg,
                            border = BorderStroke(1.dp, SupportGold.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.senderName,
                                            fontFamily = GujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = SupportDeepGreen
                                        )
                                        val meta = buildString {
                                            if (item.beatName.isNotBlank()) append(item.beatName)
                                            if (item.createdAtMillis > 0L) {
                                                if (isNotEmpty()) append(" • ")
                                                append(dateFormat.format(Date(item.createdAtMillis)))
                                            }
                                        }
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                text = meta,
                                                fontFamily = HeaderEnglishSansFamily,
                                                fontSize = 11.sp,
                                                color = SupportTextMuted
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDelete(item.id) },
                                        modifier = Modifier.testTag("delete_feedback_${item.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "ડિલીટ કરો",
                                            tint = Color(0xFFDC2626),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = item.message,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = SupportTextDark
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = SupportDeepGreen),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("બંધ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        }
    )
}

private fun socialPlatformIcon(platform: SocialPlatform): ImageVector = when (platform) {
    SocialPlatform.INSTAGRAM -> Icons.Filled.CameraAlt
    SocialPlatform.FACEBOOK -> Icons.Filled.Language
    SocialPlatform.YOUTUBE -> Icons.Filled.PlayCircle
    SocialPlatform.X -> Icons.Filled.Share
    SocialPlatform.LINKEDIN -> Icons.Filled.Work
    SocialPlatform.TELEGRAM -> Icons.AutoMirrored.Filled.Send
    SocialPlatform.WHATSAPP_CHANNEL -> Icons.Filled.Forum
}

private fun openExternalUrl(
    context: Context,
    url: String,
    onError: () -> Unit
) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        onError()
    }
}
