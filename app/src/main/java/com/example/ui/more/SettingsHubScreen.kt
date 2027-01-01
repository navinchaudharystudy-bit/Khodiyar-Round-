package com.example.ui.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SyncState
import com.example.data.preferences.OfficerSession
import com.example.ui.components.SyncStatusPill
import com.example.ui.sarthi.SarthiBorderNeutral
import com.example.ui.sarthi.SarthiDarkBg
import com.example.ui.sarthi.SarthiDarkBorder
import com.example.ui.sarthi.SarthiDarkCard
import com.example.ui.sarthi.SarthiDarkText
import com.example.ui.sarthi.SarthiDarkTextMuted
import com.example.ui.sarthi.SarthiForestGreen
import com.example.ui.sarthi.SarthiForestGreenSoft
import com.example.ui.sarthi.SarthiIvoryBg
import com.example.ui.sarthi.SarthiRoyalGold
import com.example.ui.sarthi.SarthiTextMuted
import com.example.ui.theme.NotoSansGujaratiFontFamily
import com.example.ui.theme.SosEmergencyRed

@Composable
internal fun SettingsHubHeader(
    title: String = "સેટિંગ્સ",
    isDark: Boolean,
    onBack: () -> Unit
) {
    val headerBg = if (isDark) SarthiDarkCard else Color.White
    val titleColor = if (isDark) SarthiDarkText else Color(0xFF143627)
    val dividerColor = if (isDark) SarthiDarkBorder else Color(0xFFE8E5DC)
    val iconTint = if (isDark) Color(0xFF74C69D) else Color(0xFF143627)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_hub_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "પાછા જાઓ",
                    tint = iconTint
                )
            }
            Text(
                text = title,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = dividerColor
        )
    }
}

@Composable
internal fun SettingsHubScreen(
    session: OfficerSession,
    syncState: SyncState,
    pendingSyncCount: Int,
    pendingAccountRequestsCount: Int,
    isSuperAdmin: Boolean,
    canManagePasswords: Boolean,
    onManualSync: () -> Unit,
    onOpenProfileSettings: () -> Unit,
    onOpenUserManagement: () -> Unit,
    onOpenPasswordManagement: () -> Unit,
    onOpenBackupSync: () -> Unit,
    onOpenSecurityAudit: () -> Unit,
    onOpenEagleCallSettings: () -> Unit = {}
) {
    val isDark = session.darkMode
    val pageBg = if (isDark) SarthiDarkBg else SarthiIvoryBg
    val cardBg = if (isDark) SarthiDarkCard else Color.White
    val borderColor = if (isDark) SarthiDarkBorder else SarthiBorderNeutral
    val titleColor = if (isDark) SarthiDarkText else SarthiForestGreenSoft
    val mutedColor = if (isDark) SarthiDarkTextMuted else SarthiTextMuted
    val iconGreen = if (isDark) Color(0xFF74C69D) else SarthiForestGreen
    val sectionAccent = if (isDark) Color(0xFFD4AF37) else SarthiRoyalGold

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .testTag("settings_hub_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Officer Identity & Quick Sync Status Banner
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardBg,
                border = BorderStroke(1.dp, SarthiRoyalGold.copy(alpha = 0.45f)),
                shadowElevation = if (isDark) 0.dp else 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(SarthiForestGreen.copy(alpha = if (isDark) 0.30f else 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = "સ્ટાફ સેટિંગ્સ",
                            tint = iconGreen,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.displayName.ifBlank { "ખોડિયાર રાઉન્ડ સ્ટાફ" },
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${session.role.gujaratiTitle} • ${session.assignedBeat}",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.sp,
                            color = mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SyncStatusPill(
                        syncState = syncState,
                        pendingCount = pendingSyncCount,
                        onClick = onManualSync
                    )
                }
            }
        }

        // Section A: પ્રોફાઈલ અને એકાઉન્ટ
        item {
            SettingsSectionLabel(
                title = "પ્રોફાઈલ અને એકાઉન્ટ",
                accentColor = sectionAccent,
                textColor = titleColor
            )
        }
        item {
            SettingsGroupCard(
                cardBg = cardBg,
                borderColor = borderColor,
                isDark = isDark
            ) {
                SettingsHubRow(
                    icon = Icons.Filled.ManageAccounts,
                    iconBg = SarthiForestGreen.copy(alpha = if (isDark) 0.28f else 0.12f),
                    iconTint = iconGreen,
                    title = "પ્રોફાઈલ",
                    subtitle = "ભૂમિકા, 4-અંક PIN સુરક્ષા, ડાર્ક મોડ અને લોગઆઉટ",
                    titleColor = titleColor,
                    subtitleColor = mutedColor,
                    chevronColor = mutedColor,
                    testTag = "settings_row_profile",
                    onClick = onOpenProfileSettings
                )
                if (isSuperAdmin) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.8.dp,
                        color = borderColor.copy(alpha = 0.75f)
                    )
                    SettingsHubRow(
                        icon = Icons.Filled.AdminPanelSettings,
                        iconBg = SarthiRoyalGold.copy(alpha = if (isDark) 0.24f else 0.14f),
                        iconTint = sectionAccent,
                        title = "એકાઉન્ટ મેનેજમેન્ટ",
                        subtitle = "લોગિન એકાઉન્ટ્સ, દૂર (Remove) અને રોલ કંટ્રોલ (સુપર એડમિન)",
                        badgeCount = pendingAccountRequestsCount,
                        badgeColor = SosEmergencyRed,
                        titleColor = titleColor,
                        subtitleColor = mutedColor,
                        chevronColor = mutedColor,
                        testTag = "settings_row_user_management",
                        onClick = onOpenUserManagement
                    )
                }
                if (canManagePasswords) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.8.dp,
                        color = borderColor.copy(alpha = 0.75f)
                    )
                    SettingsHubRow(
                        icon = Icons.Filled.Key,
                        iconBg = SarthiForestGreen.copy(alpha = if (isDark) 0.28f else 0.12f),
                        iconTint = iconGreen,
                        title = "પાસવર્ડ (PIN) મેનેજમેન્ટ",
                        subtitle = "ભૂમિકા મુજબ સુરક્ષિત PIN/પાસવર્ડ અપડેટ (સુપર એડમિન / વનપાલ)",
                        titleColor = titleColor,
                        subtitleColor = mutedColor,
                        chevronColor = mutedColor,
                        testTag = "settings_row_password_management",
                        onClick = onOpenPasswordManagement
                    )
                }
            }
        }

        // Section B: ડેટા અને સુરક્ષા
        item {
            Spacer(Modifier.height(4.dp))
            SettingsSectionLabel(
                title = "ડેટા અને સુરક્ષા",
                accentColor = sectionAccent,
                textColor = titleColor
            )
        }
        item {
            SettingsGroupCard(
                cardBg = cardBg,
                borderColor = borderColor,
                isDark = isDark
            ) {
                SettingsHubRow(
                    icon = Icons.Filled.CloudSync,
                    iconBg = SarthiForestGreen.copy(alpha = if (isDark) 0.28f else 0.12f),
                    iconTint = iconGreen,
                    title = "ડેટા બેકઅપ અને સિંક",
                    subtitle = "ક્લાઉડ સિંક, રિસ્ટોર અને JSON બેકઅપ",
                    badgeCount = pendingSyncCount,
                    badgeColor = SarthiForestGreen,
                    titleColor = titleColor,
                    subtitleColor = mutedColor,
                    chevronColor = mutedColor,
                    testTag = "settings_row_backup_sync",
                    onClick = onOpenBackupSync
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.8.dp,
                    color = borderColor.copy(alpha = 0.75f)
                )
                SettingsHubRow(
                    icon = Icons.Filled.VerifiedUser,
                    iconBg = SarthiRoyalGold.copy(alpha = if (isDark) 0.24f else 0.14f),
                    iconTint = sectionAccent,
                    title = "સુરક્ષા ઓડિટ",
                    subtitle = "લોગિન હિસ્ટ્રી, સિંક સ્ટેટસ, રોલ પરવાનગી અને ઓડિટ લોગ",
                    titleColor = titleColor,
                    subtitleColor = mutedColor,
                    chevronColor = mutedColor,
                    testTag = "settings_row_security_audit",
                    onClick = onOpenSecurityAudit
                )
            }
        }

        // Section C: રિમાઈન્ડર અને એલર્ટ
        item {
            Spacer(Modifier.height(4.dp))
            SettingsSectionLabel(
                title = "રિમાઈન્ડર અને એલર્ટ",
                accentColor = sectionAccent,
                textColor = titleColor
            )
        }
        item {
            SettingsGroupCard(
                cardBg = cardBg,
                borderColor = borderColor,
                isDark = isDark
            ) {
                SettingsHubRow(
                    icon = Icons.Filled.Campaign,
                    iconBg = SarthiRoyalGold.copy(alpha = if (isDark) 0.24f else 0.16f),
                    iconTint = sectionAccent,
                    title = "ઇગલ કોલ રિમાઈન્ડર (5:30 PM)",
                    subtitle = "દરરોજ 5:25 PM એલાર્મ, સ્નૂઝ અને લાઈવ સ્ટાફ ટાઈમિંગ રિપોર્ટ",
                    titleColor = titleColor,
                    subtitleColor = mutedColor,
                    chevronColor = mutedColor,
                    testTag = "settings_row_eagle_call",
                    onClick = onOpenEagleCallSettings
                )
            }
        }

        // Bottom safe-area clearance above bottom navigation bar
        item {
            Spacer(
                Modifier.height(
                    80.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                )
            )
        }
    }
}

@Composable
private fun SettingsSectionLabel(
    title: String,
    accentColor: Color,
    textColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor)
        )
        Text(
            text = title,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Composable
private fun SettingsGroupCard(
    cardBg: Color,
    borderColor: Color,
    isDark: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (isDark) 0.dp else 1.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun SettingsHubRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    titleColor: Color,
    subtitleColor: Color,
    chevronColor: Color,
    testTag: String,
    badgeCount: Int = 0,
    badgeColor: Color = SosEmergencyRed,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = subtitleColor
            )
        }
        if (badgeCount > 0) {
            Spacer(Modifier.width(6.dp))
            Badge(containerColor = badgeColor) {
                Text(
                    text = badgeCount.toString(),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = chevronColor,
            modifier = Modifier.size(22.dp)
        )
    }
}
