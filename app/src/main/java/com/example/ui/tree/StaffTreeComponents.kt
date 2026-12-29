package com.example.ui.tree

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.ForestTreeNodeEntity
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecGold
import com.example.ui.theme.HrmsExecGoldSoft
import com.example.ui.theme.HrmsExecPrimary
import com.example.ui.theme.HrmsExecRoseText
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.HrmsExecSlateDark
import com.example.ui.theme.HrmsExecSurface
import com.example.util.TreePositionedNode
import com.example.viewmodel.ResolvedTreeNode
import com.example.viewmodel.TreeLanguage
import java.util.UUID

private fun treeInitials(name: String, title: String): String {
    val src = if (name.isNotBlank() && !name.contains("બાકી") && !name.contains("Pending") && !name.contains("ખાલી") && !name.contains("Vacant")) name else title
    val parts = src.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return if (parts.size >= 2) "${parts[0].first()}${parts[1].first()}".uppercase()
    else src.take(2).uppercase()
}

private fun dial(context: Context, phone: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.trim()}"))) }
}

private fun whatsapp(context: Context, phone: String) {
    val digits = phone.filter { it.isDigit() }
    if (digits.isBlank()) return
    val wa = if (digits.length == 10) "91$digits" else digits
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$wa"))) }
}

private fun mailTo(context: Context, email: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${email.trim()}"))) }
}

private data class WingStyle(val badgeBg: Color, val badgeFg: Color, val stripe: Color)

private fun wingStyleFor(wing: String): WingStyle = when (wing.uppercase()) {
    "APEX" -> WingStyle(HeaderDeepGreen, Color(0xFFFCE99F), HeaderRoyalGold)
    "WILDLIFE" -> WingStyle(Color(0xFFFEF3C7), Color(0xFFB45309), Color(0xFFD97706))
    "NORMAL" -> WingStyle(Color(0xFFDCEEE4), HeaderDeepGreen, HeaderDeepGreen)
    "EXTENSION" -> WingStyle(Color(0xFFE0F2FE), Color(0xFF0369A1), Color(0xFF0284C7))
    "RESEARCH" -> WingStyle(Color(0xFFF3E8FF), Color(0xFF6B21A8), Color(0xFF7E22CE))
    else -> WingStyle(Color(0xFFF1F5F9), HrmsExecSlateDark, HeaderDeepGreen)
}

/**
 * Uniform government-official card rendered inside the Gujarat Forest Dept Staff Tree canvas.
 * Clean 12.dp corners, subtle slate border, top wing badge, class pill, left initials avatar,
 * and bottom expand/collapse chip (+ X / - X).
 */
@Composable
fun TreeNodeCard(
    positioned: TreePositionedNode,
    lang: TreeLanguage,
    isHighlighted: Boolean,
    onCardClick: () -> Unit,
    onToggleCollapse: () -> Unit
) {
    val item = positioned.item
    val isGu = lang == TreeLanguage.GU
    val fontFamily = if (isGu) GujaratiFontFamily else HeaderEnglishSansFamily
    val isApex = item.node.wing.equals("APEX", ignoreCase = true)
    val isKhodiyarRound = item.node.id == "ft_l5_forester"
    val style = wingStyleFor(item.node.wing)

    val bgColor = when {
        isHighlighted -> HrmsExecGoldSoft
        isKhodiyarRound -> Color(0xFFFDF8EA)
        isApex -> Color(0xFFF4F8F5)
        else -> Color.White
    }
    val borderColor = when {
        isHighlighted || isKhodiyarRound -> HeaderRoyalGold
        isApex -> HeaderDeepGreen.copy(alpha = 0.7f)
        else -> Color(0xFFE2E8F0)
    }
    val dotColor = when {
        item.isGpsActive -> Color(0xFF16A34A)
        item.isPresentToday -> Color(0xFF22C55E)
        item.isOnLeaveToday -> HrmsExecGold
        item.isHrmsLinked -> Color(0xFF94A3B8)
        else -> Color.Transparent
    }
    val classLabel = item.cadreClassLabelFor(lang)

    Box(
        modifier = Modifier
            .width(positioned.widthDp.dp)
            .height((positioned.heightDp + 24f).dp)
    ) {
        Surface(
            modifier = Modifier
                .width(positioned.widthDp.dp)
                .height(positioned.heightDp.dp)
                .clickable { onCardClick() }
                .testTag("tree_node_${item.node.id}"),
            shape = RoundedCornerShape(12.dp),
            color = bgColor,
            border = BorderStroke(
                width = if (isHighlighted || isKhodiyarRound || isApex) 1.6.dp else 1.dp,
                color = borderColor
            ),
            shadowElevation = if (isHighlighted || isKhodiyarRound || isApex) 4.dp else 2.dp
        ) {
            Column {
                // Top wing accent bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(if (isHighlighted || isKhodiyarRound) HeaderRoyalGold else style.stripe)
                )

                // Top Row: Wing color badge + Class / Status chip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(color = style.badgeBg, shape = RoundedCornerShape(5.dp)) {
                        Text(
                            text = item.wingBadgeFor(lang),
                            fontFamily = fontFamily,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = style.badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    when {
                        item.effectiveChargeStatus == "INCHARGE" -> {
                            Surface(color = HrmsExecGoldSoft, shape = RoundedCornerShape(5.dp)) {
                                Text(
                                    text = if (isGu) "ઇન્ચાર્જ" else "In-Charge",
                                    fontFamily = fontFamily,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        isKhodiyarRound -> {
                            Surface(color = HeaderDeepGreen, shape = RoundedCornerShape(5.dp)) {
                                Text(
                                    text = if (isGu) "ખોડિયાર રાઉન્ડ" else "Khodiyar Round",
                                    fontFamily = fontFamily,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFEBD17E),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        classLabel.isNotBlank() -> {
                            Surface(color = Color(0xFFF1F5F9), shape = RoundedCornerShape(5.dp)) {
                                Text(
                                    text = classLabel,
                                    fontFamily = fontFamily,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = HrmsExecSlateDark,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Main Content: Circular Initials Avatar | Name, Designation, Area/Beat
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(40.dp)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(HeaderDeepGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = treeInitials(item.nameFor(lang), item.titleFor(lang)),
                                color = Color.White,
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                        if (dotColor != Color.Transparent) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .align(Alignment.BottomEnd)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .padding(1.5.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.nameFor(lang),
                            fontFamily = fontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.titleFor(lang),
                            fontFamily = fontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderDeepGreen,
                            maxLines = 2,
                            lineHeight = 12.5.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.officeFor(lang),
                            fontFamily = fontFamily,
                            fontSize = 9.2.sp,
                            color = HrmsExecSlate,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Bottom Expand / Collapse Pill (+ X / - X)
        if (positioned.hasChildren) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .clickable { onToggleCollapse() }
                    .testTag("tree_toggle_${item.node.id}"),
                shape = RoundedCornerShape(12.dp),
                color = if (positioned.isCollapsed) HeaderRoyalGold else HeaderDeepGreen,
                border = BorderStroke(1.5.dp, Color.White),
                shadowElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = if (positioned.isCollapsed) Icons.Filled.Add else Icons.Filled.Remove,
                        contentDescription = if (positioned.isCollapsed) "Expand" else "Collapse",
                        tint = if (positioned.isCollapsed) HeaderDeepGreen else Color(0xFFEBD17E),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${positioned.descendantCount}",
                        fontFamily = HeaderEnglishSansFamily,
                        color = if (positioned.isCollapsed) HeaderDeepGreen else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffTreeProfileModal(
    item: ResolvedTreeNode,
    lang: TreeLanguage,
    isAdmin: Boolean,
    context: Context,
    onJumpToNode: (String) -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val isGu = lang == TreeLanguage.GU
    val fontFamily = if (isGu) GujaratiFontFamily else HeaderEnglishSansFamily
    val isAuto = item.node.id.startsWith("ft_auto_")
    val style = wingStyleFor(item.node.wing)
    val classLabel = item.cadreClassLabelFor(lang)

    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .safeModalBackdropPadding(horizontal = 16.dp, minTop = 16.dp, minBottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = HrmsExecSurface,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .heightIn(max = 640.dp)
            ) {
                Column {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HeaderDeepGreen)
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = treeInitials(item.nameFor(lang), item.titleFor(lang)),
                                color = Color(0xFFEBD17E),
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = style.badgeBg, shape = RoundedCornerShape(5.dp)) {
                                    Text(
                                        text = item.wingBadgeFor(lang),
                                        fontFamily = fontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = style.badgeFg,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (classLabel.isNotBlank()) {
                                    Surface(color = Color.White.copy(alpha = 0.18f), shape = RoundedCornerShape(5.dp)) {
                                        Text(
                                            text = classLabel,
                                            fontFamily = fontFamily,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = item.nameFor(lang),
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.titleFor(lang),
                                fontFamily = fontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFFEBD17E)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }

                    // Body
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (item.displayBuckleId.isNotBlank()) {
                            DetailBox(
                                label = if (isGu) "બકલ / ID નંબર" else "Buckle / ID Number",
                                value = item.displayBuckleId,
                                fontFamily = HeaderEnglishSansFamily
                            )
                        }
                        DetailBox(
                            label = if (isGu) "કાર્યક્ષેત્ર / કચેરી / બીટ" else "Area / Office / Beat",
                            value = item.officeFor(lang).ifBlank { "—" },
                            fontFamily = fontFamily
                        )
                        if (item.addressFor(lang).isNotBlank()) {
                            DetailBox(
                                label = if (isGu) "કચેરીનું સરનામું" else "Office Address",
                                value = item.addressFor(lang),
                                fontFamily = fontFamily
                            )
                        }
                        DetailBox(
                            label = if (isGu) "મોબાઈલ નંબર" else "Mobile Number",
                            value = item.displayMobile.ifBlank { if (isGu) "ઉમેરેલ નથી" else "Not Added" },
                            fontFamily = if (item.displayMobile.isNotBlank()) HeaderEnglishSansFamily else fontFamily
                        )
                        if (item.node.email.isNotBlank()) {
                            DetailBox(
                                label = if (isGu) "ઈમેલ" else "Email",
                                value = item.node.email,
                                fontFamily = HeaderEnglishSansFamily
                            )
                        }
                        if (item.displayJoinDate.isNotBlank() || item.displayPostingDate.isNotBlank() || item.displayRetirementDate.isNotBlank()) {
                            DetailBox(
                                label = if (isGu) "નોકરીની વિગત" else "Service Details",
                                value = buildString {
                                    if (item.displayJoinDate.isNotBlank()) appendLine((if (isGu) "જોડાયાની તારીખ: " else "Joining: ") + item.displayJoinDate)
                                    if (item.displayPostingDate.isNotBlank()) appendLine((if (isGu) "હાલના સ્થળે હાજર: " else "Current Posting: ") + item.displayPostingDate)
                                    if (item.displayRetirementDate.isNotBlank()) append((if (isGu) "નિવૃત્તિ તારીખ: " else "Retirement: ") + item.displayRetirementDate)
                                }.trim(),
                                fontFamily = fontFamily
                            )
                        }
                        if (item.extraChargeFor(lang).isNotBlank()) {
                            DetailBox(
                                label = if (isGu) "વધારાનો ચાર્જ" else "Additional Charge",
                                value = item.extraChargeFor(lang),
                                fontFamily = fontFamily
                            )
                        }

                        if (item.displayMobile.isNotBlank() || item.node.email.isNotBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (item.displayMobile.isNotBlank()) {
                                    Button(
                                        onClick = { dial(context, item.displayMobile) },
                                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isGu) "કોલ" else "Call", fontFamily = fontFamily, fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { whatsapp(context, item.displayMobile) },
                                        border = BorderStroke(1.dp, Color(0xFF15803D)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Chat, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("WhatsApp", fontFamily = HeaderEnglishSansFamily, color = Color(0xFF15803D), fontSize = 11.sp)
                                    }
                                }
                                if (item.node.email.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { mailTo(context, item.node.email) },
                                        border = BorderStroke(1.dp, HeaderRoyalGold)
                                    ) {
                                        Icon(Icons.Filled.Email, contentDescription = "Email", tint = HeaderRoyalGold, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        if (item.reportsToNodeId.isNotBlank()) {
                            Text(
                                text = if (isGu) "ઉપરી અધિકારી (ટેપ કરીને ઝૂમ કરો)" else "Reports To (Tap to zoom)",
                                fontFamily = fontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = HrmsExecSlate
                            )
                            Surface(
                                color = HrmsExecGoldSoft,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onJumpToNode(item.reportsToNodeId)
                                        onDismiss()
                                    }
                            ) {
                                Text(
                                    text = item.reportsToFor(lang),
                                    fontFamily = fontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = HeaderDeepGreen,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (item.directReports.isNotEmpty()) {
                            Text(
                                text = if (isGu) "સીધા રિપોર્ટિંગ સ્ટાફ (${item.directReports.size})" else "Direct Reports (${item.directReports.size})",
                                fontFamily = fontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = HrmsExecSlate
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                item.directReports.forEach { (id, labels) ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onJumpToNode(id)
                                            onDismiss()
                                        },
                                        label = {
                                            Text(
                                                text = if (isGu) labels.first else labels.second,
                                                fontFamily = fontFamily,
                                                fontSize = 11.sp
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Footer
                    HorizontalDivider(color = HrmsExecBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .safeCenteredModalFooterPadding(horizontal = 16.dp, top = 10.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isAdmin && !isAuto) {
                            TextButton(onClick = onRequestDelete) {
                                Icon(Icons.Filled.Delete, contentDescription = null, tint = HrmsExecRoseText, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isGu) "ડિલીટ" else "Delete", fontFamily = fontFamily, color = HrmsExecRoseText)
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = onDismiss) {
                                Text(if (isGu) "બંધ કરો" else "Close", fontFamily = fontFamily, color = HrmsExecSlate)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = onEdit,
                                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isGu) "એડિટ કરો" else "Edit", fontFamily = fontFamily)
                            }
                        } else {
                            TextButton(onClick = onDismiss) {
                                Text(if (isGu) "બંધ કરો" else "Close", fontFamily = fontFamily, color = HeaderDeepGreen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailBox(
    label: String,
    value: String,
    fontFamily: androidx.compose.ui.text.font.FontFamily
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HrmsExecBg, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(label, fontFamily = fontFamily, style = MaterialTheme.typography.labelSmall, color = HrmsExecSlate)
        Text(value, fontFamily = fontFamily, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = HrmsExecSlateDark)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StaffTreeEditDialog(
    initial: ForestTreeNodeEntity?,
    defaultWing: String = "WILDLIFE",
    allNodes: List<ResolvedTreeNode>,
    lang: TreeLanguage,
    onSave: (ForestTreeNodeEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val isGu = lang == TreeLanguage.GU
    val fontFamily = if (isGu) GujaratiFontFamily else HeaderEnglishSansFamily

    var level by remember { mutableIntStateOf(initial?.level ?: 12) }
    var wing by remember { mutableStateOf(initial?.wing?.ifBlank { defaultWing } ?: defaultWing) }
    var cadreClass by remember { mutableStateOf(initial?.cadreClass.orEmpty().ifBlank { "CLASS_3" }) }
    var parentId by remember { mutableStateOf(initial?.parentId.orEmpty().ifBlank { if (initial == null) "ft_l5_forester" else "" }) }
    var titleGu by remember { mutableStateOf(initial?.titleGu.orEmpty()) }
    var titleEn by remember { mutableStateOf(initial?.titleEn.orEmpty()) }
    var nameGu by remember { mutableStateOf(initial?.nameGu.orEmpty()) }
    var nameEn by remember { mutableStateOf(initial?.nameEn.orEmpty()) }
    var officeGu by remember { mutableStateOf(initial?.officeGu.orEmpty()) }
    var officeEn by remember { mutableStateOf(initial?.officeEn.orEmpty()) }
    var buckleId by remember { mutableStateOf(initial?.buckleId.orEmpty()) }
    var mobile by remember { mutableStateOf(initial?.mobileNumber.orEmpty()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var joinDate by remember { mutableStateOf(initial?.joinDate.orEmpty()) }
    var postingDate by remember { mutableStateOf(initial?.postingDate.orEmpty()) }
    var retireDate by remember { mutableStateOf(initial?.retirementDate.orEmpty()) }
    var extraGu by remember { mutableStateOf(initial?.extraChargeNoteGu.orEmpty()) }
    var extraEn by remember { mutableStateOf(initial?.extraChargeNoteEn.orEmpty()) }
    var chargeStatus by remember { mutableStateOf(initial?.chargeStatus ?: "PERMANENT") }
    var parentExpanded by remember { mutableStateOf(false) }

    val wingOptions = listOf(
        Triple("WILDLIFE", "વાઇલ્ડલાઇફ", "Wildlife"),
        Triple("NORMAL", "નોર્મલ", "Normal"),
        Triple("EXTENSION", "વિસ્તરણ", "Extension"),
        Triple("RESEARCH", "સંશોધન", "Research")
    )

    val classOptions = listOf(
        Triple("CLASS_1", "ક્લાસ-૧", "Class-1"),
        Triple("CLASS_2", "ક્લાસ-૨", "Class-2"),
        Triple("CLASS_3", "ક્લાસ-૩", "Class-3"),
        Triple("CLASS_4", "ક્લાસ-૪", "Class-4")
    )

    data class RolePreset(val gu: String, val en: String, val cls: String)
    val quickRoles = listOf(
        RolePreset("CCF — મુખ્ય વન સંરક્ષક", "CCF", "CLASS_1"),
        RolePreset("DCF / DFO — નાયબ વન સંરક્ષક", "DCF / DFO", "CLASS_1"),
        RolePreset("ACF — મદદનીશ વન સંરક્ષક", "ACF", "CLASS_2"),
        RolePreset("RFO — પરિક્ષેત્ર વન અધિકારી", "RFO", "CLASS_2"),
        RolePreset("વનપાલ (Forester)", "Forester", "CLASS_3"),
        RolePreset("વનરક્ષક (Beat Guard)", "Beat Guard", "CLASS_3"),
        RolePreset("ટ્રેકર (Tracker)", "Tracker", "CLASS_4"),
        RolePreset("શ્રમયોગી", "Shramyogi", "CLASS_4"),
        RolePreset("લેબર", "Labour", "CLASS_4")
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .safeModalBackdropPadding(horizontal = 12.dp, minTop = 12.dp, minBottom = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = HrmsExecSurface,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .heightIn(max = 680.dp)
            ) {
                Column {
                    // Official Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HeaderDeepGreen)
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (initial == null) {
                                    if (isGu) "નવો અધિકારી / સ્ટાફ ઉમેરો" else "Add Officer / Staff"
                                } else {
                                    if (isGu) "વિગત એડિટ કરો" else "Edit Officer / Staff"
                                },
                                fontFamily = fontFamily,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isGu) "ગુજરાત વન વિભાગ પદાનુક્રમ" else "Gujarat Forest Dept Hierarchy",
                                fontFamily = fontFamily,
                                color = Color(0xFFEBD17E),
                                fontSize = 11.sp
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }

                    // Scrollable Form Body
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Name
                        OutlinedTextField(
                            value = nameGu,
                            onValueChange = { nameGu = it },
                            label = { Text(if (isGu) "નામ (ગુજરાતી)" else "Name (Gujarati)", fontFamily = fontFamily) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("tree_edit_name_gu")
                        )

                        // 2. Quick Designation Presets + Custom Designation
                        Text(
                            text = if (isGu) "હોદ્દો પસંદ કરો અથવા લખો" else "Select or Type Designation",
                            fontFamily = fontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderDeepGreen
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            quickRoles.forEach { preset ->
                                FilterChip(
                                    selected = titleGu == preset.gu,
                                    onClick = {
                                        titleGu = preset.gu
                                        titleEn = preset.en
                                        cadreClass = preset.cls
                                    },
                                    label = { Text(if (isGu) preset.gu else preset.en, fontFamily = fontFamily, fontSize = 10.5.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HeaderDeepGreen,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        OutlinedTextField(
                            value = titleGu,
                            onValueChange = { titleGu = it },
                            label = { Text(if (isGu) "હોદ્દો *" else "Designation (Gujarati) *", fontFamily = fontFamily) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("tree_edit_title_gu")
                        )

                        // 3. Class Selector (ક્લાસ-૧ / ક્લાસ-૨ / ક્લાસ-૩ / ક્લાસ-૪)
                        Text(
                            text = if (isGu) "વર્ગ (Class)" else "Cadre Class",
                            fontFamily = fontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderDeepGreen
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            classOptions.forEach { (code, gu, en) ->
                                FilterChip(
                                    selected = cadreClass.equals(code, ignoreCase = true),
                                    onClick = { cadreClass = code },
                                    label = { Text(if (isGu) gu else en, fontFamily = fontFamily, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HeaderDeepGreen,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("tree_edit_class_${code.lowercase()}")
                                )
                            }
                        }

                        // 4. Wing Selector (વાઇલ્ડલાઇફ / નોર્મલ / વિસ્તરણ / સંશોધન)
                        Text(
                            text = if (isGu) "શાખા (Wing)" else "Select Wing",
                            fontFamily = fontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderDeepGreen
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            wingOptions.forEach { (code, gu, en) ->
                                FilterChip(
                                    selected = wing.equals(code, ignoreCase = true),
                                    onClick = { wing = code },
                                    label = { Text(if (isGu) gu else en, fontFamily = fontFamily, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HeaderDeepGreen,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("tree_edit_wing_${code.lowercase()}")
                                )
                            }
                        }

                        // 5. Area / Work Jurisdiction
                        OutlinedTextField(
                            value = officeGu,
                            onValueChange = { officeGu = it },
                            label = { Text(if (isGu) "કાર્યક્ષેત્ર (જિલ્લો / રેન્જ / રાઉન્ડ / બીટ)" else "Area (District/Range/Round/Beat)", fontFamily = fontFamily) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("tree_edit_office_gu")
                        )

                        // 6. Reports To (Flexible Dropdown — ANY superior, e.g. Forester for Beat Guard/Tracker/Shramyogi/Labour)
                        val parentLabel = allNodes.firstOrNull { it.node.id == parentId }
                            ?.let { "${it.nameFor(lang)} — ${it.titleFor(lang)}" }
                            ?: if (isGu) "ટોચનો હોદ્દો (Root)" else "Top Root Position"
                        ExposedDropdownMenuBox(
                            expanded = parentExpanded,
                            onExpandedChange = { parentExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = parentLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = {
                                    Text(
                                        if (isGu) "ઉપરી અધિકારી (કોને રિપોર્ટ કરે છે?)" else "Reports To (Superior Officer)",
                                        fontFamily = fontFamily
                                    )
                                },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = parentExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("tree_edit_parent_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = parentExpanded,
                                onDismissRequest = { parentExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (isGu) "કોઈ નહીં (Root)" else "None (Root)", fontFamily = fontFamily) },
                                    onClick = { parentId = ""; level = 0; wing = "APEX"; parentExpanded = false }
                                )
                                allNodes.filter { it.node.id != initial?.id }.forEach { p ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${p.titleFor(lang)} • ${p.nameFor(lang)} (${p.officeFor(lang)})",
                                                fontFamily = fontFamily,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        onClick = {
                                            parentId = p.node.id
                                            level = (p.node.level + 1).coerceAtMost(14)
                                            if (p.node.wing != "APEX") wing = p.node.wing
                                            parentExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Charge Status
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "PERMANENT" to (if (isGu) "કાયમી" else "Permanent"),
                                "INCHARGE" to (if (isGu) "ઇન્ચાર્જ" else "In-Charge"),
                                "VACANT" to (if (isGu) "ખાલી" else "Vacant")
                            ).forEach { (code, lbl) ->
                                FilterChip(
                                    selected = chargeStatus == code,
                                    onClick = { chargeStatus = code },
                                    label = { Text(lbl, fontFamily = fontFamily, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HeaderDeepGreen,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }

                        HorizontalDivider(color = HrmsExecBorder)
                        Text(
                            text = if (isGu) "વધારાની માહિતી (વૈકલ્પિક)" else "Optional Details",
                            fontFamily = fontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HrmsExecSlate
                        )
                        OutlinedTextField(nameEn, { nameEn = it }, label = { Text("Name (English)", fontFamily = HeaderEnglishSansFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(titleEn, { titleEn = it }, label = { Text("Designation (English)", fontFamily = HeaderEnglishSansFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(officeEn, { officeEn = it }, label = { Text("Area / Beat (English)", fontFamily = HeaderEnglishSansFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(buckleId, { buckleId = it }, label = { Text(if (isGu) "બકલ / ID નંબર" else "Buckle / ID Number", fontFamily = fontFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(mobile, { mobile = it }, label = { Text(if (isGu) "મોબાઈલ" else "Mobile", fontFamily = fontFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(email, { email = it }, label = { Text(if (isGu) "ઈમેલ" else "Email", fontFamily = fontFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(joinDate, { joinDate = it }, label = { Text(if (isGu) "જોડાયાની તારીખ" else "Joining Date", fontFamily = fontFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(postingDate, { postingDate = it }, label = { Text(if (isGu) "હાલના સ્થળે હાજર" else "Current Posting Date", fontFamily = fontFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(retireDate, { retireDate = it }, label = { Text(if (isGu) "નિવૃત્તિ તારીખ" else "Retirement Date", fontFamily = fontFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(extraGu, { extraGu = it }, label = { Text("વધારાનો ચાર્જ (ગુજરાતી)", fontFamily = GujaratiFontFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(extraEn, { extraEn = it }, label = { Text("Extra Charge Note (English)", fontFamily = HeaderEnglishSansFamily) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }

                    // Safe-Area Padded Footer
                    HorizontalDivider(color = HrmsExecBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .safeCenteredModalFooterPadding(horizontal = 16.dp, top = 10.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(if (isGu) "રદ કરો" else "Cancel", fontFamily = fontFamily, color = HrmsExecSlate)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val tg = titleGu.trim().ifBlank { titleEn.trim() }
                                val te = titleEn.trim().ifBlank { titleGu.trim() }
                                if (tg.isEmpty()) return@Button
                                onSave(
                                    ForestTreeNodeEntity(
                                        id = initial?.id ?: "ft_u_${UUID.randomUUID().toString().take(8)}",
                                        ownerUid = initial?.ownerUid.orEmpty(),
                                        parentId = parentId,
                                        level = level,
                                        wing = wing,
                                        cadreClass = cadreClass,
                                        titleGu = tg,
                                        titleEn = te,
                                        nameGu = nameGu.trim(),
                                        nameEn = nameEn.trim(),
                                        officeGu = officeGu.trim(),
                                        officeEn = officeEn.trim(),
                                        addressGu = initial?.addressGu.orEmpty(),
                                        addressEn = initial?.addressEn.orEmpty(),
                                        buckleId = buckleId.trim(),
                                        mobileNumber = mobile.trim(),
                                        email = email.trim(),
                                        joinDate = joinDate.trim(),
                                        postingDate = postingDate.trim(),
                                        retirementDate = retireDate.trim(),
                                        chargeStatus = chargeStatus,
                                        extraChargeNoteGu = extraGu.trim(),
                                        extraChargeNoteEn = extraEn.trim(),
                                        linkedEmployeeId = initial?.linkedEmployeeId.orEmpty(),
                                        sortOrder = initial?.sortOrder ?: 50,
                                        isDefaultSeed = initial?.isDefaultSeed ?: false
                                    )
                                )
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("tree_edit_save_button")
                        ) {
                            Text(if (isGu) "સાચવો" else "Save", fontFamily = fontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
