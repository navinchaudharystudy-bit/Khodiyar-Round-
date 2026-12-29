package com.example.ui.hierarchy

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.data.local.HierarchyNodeEntity
import com.example.data.repository.HierarchyRepository
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecGold
import com.example.ui.theme.HrmsExecGoldSoft
import com.example.ui.theme.HrmsExecMetaBg
import com.example.ui.theme.HrmsExecPrimary
import com.example.ui.theme.HrmsExecRoseBg
import com.example.ui.theme.HrmsExecRoseText
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.HrmsExecSlateDark
import com.example.ui.theme.HrmsExecSurface
import com.example.viewmodel.HierarchyKpi
import com.example.viewmodel.ResolvedHierarchyNode
import java.util.UUID

private fun cleanInitials(name: String, title: String): String {
    val src = if (name.isNotBlank() && !name.contains("બાકી") && !name.contains("ખાલી")) name else title
    val parts = src.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return if (parts.size >= 2) "${parts[0].first()}${parts[1].first()}".uppercase()
    else src.take(2).uppercase()
}

private fun dialPhone(context: Context, phone: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.trim()}")))
    }
}

private fun openWhatsApp(context: Context, phone: String) {
    val digits = phone.filter { it.isDigit() }
    if (digits.isBlank()) return
    val wa = if (digits.length == 10) "91$digits" else digits
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$wa")))
    }
}

private fun sendEmail(context: Context, email: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${email.trim()}")))
    }
}

@Composable
fun HierarchyKpiStrip(kpi: HierarchyKpi, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HierarchyKpiCard(Modifier.weight(1f), "કુલ હોદ્દા", "${kpi.totalPositions}", HrmsExecPrimary, HrmsExecSurface)
        HierarchyKpiCard(Modifier.weight(1f), "રાઉન્ડ સ્ટાફ", "${kpi.roundStaffCount}", HrmsExecSlateDark, HrmsExecSurface)
        HierarchyKpiCard(Modifier.weight(1f), "આજે હાજર", "${kpi.presentTodayCount}", Color(0xFF15803D), HrmsExecSurface)
        HierarchyKpiCard(Modifier.weight(1f), "ઇન્ચાર્જ/ખાલી", "${kpi.inchargeOrVacantCount}", HrmsExecGold, HrmsExecGoldSoft)
    }
}

@Composable
private fun HierarchyKpiCard(modifier: Modifier, label: String, value: String, accent: Color, bg: Color) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, HrmsExecBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = HrmsExecSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HierarchyExecutiveCard(
    item: ResolvedHierarchyNode,
    context: Context,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRoundHighlight = item.node.level == 5
    val cardBorder = if (isRoundHighlight) BorderStroke(1.5.dp, HrmsExecGold) else BorderStroke(1.dp, HrmsExecBorder)
    val cardBg = if (isRoundHighlight) HrmsExecGoldSoft.copy(alpha = 0.45f) else HrmsExecSurface
    val dotColor = when {
        item.isGpsActive -> Color(0xFF16A34A)
        item.isPresentToday -> Color(0xFF22C55E)
        item.isOnLeaveToday -> HrmsExecGold
        item.node.level in 5..7 -> Color(0xFF94A3B8)
        else -> Color.Transparent
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("hierarchy_card_${item.node.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = cardBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isRoundHighlight) 2.dp else 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Initials Avatar + Live HRMS/GPS Dot
            Box(modifier = Modifier.size(46.dp)) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (isRoundHighlight) HrmsExecPrimary else Color(0xFF1B5239)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cleanInitials(item.displayName, item.node.positionTitle),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                if (item.node.level in 5..7) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            // Middle: Name, Designation, Area, Charge tag & live label
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = HrmsExecSlateDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.node.positionTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = HrmsExecPrimary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.displayArea.isNotBlank()) {
                    Text(
                        text = item.displayArea,
                        style = MaterialTheme.typography.labelSmall,
                        color = HrmsExecSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.effectiveChargeStatus == "INCHARGE" || item.effectiveChargeStatus == "VACANT" || item.liveStatusLabel.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (item.effectiveChargeStatus == "INCHARGE") {
                            Surface(color = HrmsExecGoldSoft, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "વધારાનો ચાર્જ / ઇન્ચાર્જ",
                                    color = HrmsExecGold,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else if (item.effectiveChargeStatus == "VACANT") {
                            Surface(color = HrmsExecMetaBg, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "ખાલી / નિયુક્તિ બાકી",
                                    color = HrmsExecSlate,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (item.liveStatusLabel.isNotBlank()) {
                            Surface(
                                color = if (item.isGpsActive || item.isPresentToday) Color(0xFFDCFCE7) else HrmsExecMetaBg,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = item.liveStatusLabel,
                                    color = if (item.isGpsActive || item.isPresentToday) Color(0xFF166534) else HrmsExecSlate,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Right: 1-Click Call / WhatsApp / Email buttons
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.displayMobile.isNotBlank()) {
                    IconButton(onClick = { dialPhone(context, item.displayMobile) }) {
                        Box(
                            modifier = Modifier.size(34.dp).clip(CircleShape).background(HrmsExecPrimary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = "કોલ કરો", tint = HrmsExecPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = { openWhatsApp(context, item.displayMobile) }) {
                        Box(
                            modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0xFFDCFCE7)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Chat, contentDescription = "WhatsApp સંદેશ", tint = Color(0xFF15803D), modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (item.node.email.isNotBlank()) {
                    IconButton(onClick = { sendEmail(context, item.node.email) }) {
                        Box(
                            modifier = Modifier.size(34.dp).clip(CircleShape).background(HrmsExecGoldSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Email, contentDescription = "ઈમેલ મોકલો", tint = HrmsExecGold, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HierarchyProfileModal(
    item: ResolvedHierarchyNode,
    isAdmin: Boolean,
    context: Context,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val isAutoStaff = item.node.id.startsWith("auto_tracker_") || item.node.id.startsWith("auto_labour_")

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties,
        containerColor = HrmsExecSurface,
        title = {
            Column {
                Text(item.displayName, fontWeight = FontWeight.Bold, color = HrmsExecPrimary)
                Text(item.node.positionTitle, style = MaterialTheme.typography.bodySmall, color = HrmsExecSlate)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfileInfoRow("લેવલ", HierarchyRepository.levelLabelFor(item.node.level))
                if (item.displayArea.isNotBlank()) ProfileInfoRow("વિસ્તાર / કચેરી", item.displayArea)
                if (item.node.officeAddress.isNotBlank()) ProfileInfoRow("કચેરીનું સરનામું", item.node.officeAddress)
                ProfileInfoRow("મોબાઈલ નંબર", item.displayMobile.ifBlank { "ઉમેરેલ નથી" })
                if (item.node.email.isNotBlank()) ProfileInfoRow("ઈમેલ", item.node.email)
                ProfileInfoRow(
                    "હોદ્દાની સ્થિતિ",
                    when (item.effectiveChargeStatus) {
                        "INCHARGE" -> "વધારાનો ચાર્જ / ઇન્ચાર્જ"
                        "VACANT" -> "ખાલી જગ્યા"
                        else -> "કાયમી"
                    }
                )
                if (item.reportsToLabel.isNotBlank()) ProfileInfoRow("કોને રિપોર્ટ કરે છે (Reports To)", item.reportsToLabel)
                ProfileInfoRow("નીચેનો સ્ટાફ (Direct Reports)", "${item.directReportsCount}")
                if (item.liveStatusLabel.isNotBlank()) ProfileInfoRow("લાઇવ સ્થિતિ (HRMS/GPS)", item.liveStatusLabel)
                if (item.isHrmsLinked) {
                    Text(
                        "નોંધ: આ વિગત HRMS સ્ટાફ અને હાજરી રજીસ્ટરમાંથી આપમેળે જોડાયેલ છે.",
                        style = MaterialTheme.typography.labelSmall,
                        color = HrmsExecPrimary
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.displayMobile.isNotBlank()) {
                        Button(
                            onClick = { dialPhone(context, item.displayMobile) },
                            colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("કોલ", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { openWhatsApp(context, item.displayMobile) },
                            border = BorderStroke(1.dp, Color(0xFF15803D)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Chat, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp", color = Color(0xFF15803D), fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isAdmin && !isAutoStaff) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("hierarchy_profile_delete_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = HrmsExecRoseText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("ડિલીટ", color = HrmsExecRoseText)
                    }
                    Button(
                        onClick = onEdit,
                        colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                        modifier = Modifier.testTag("hierarchy_profile_edit_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("સુધારો")
                    }
                }
            } else {
                TextButton(onClick = onDismiss) { Text("બંધ કરો", color = HrmsExecPrimary) }
            }
        },
        dismissButton = {
            if (isAdmin && !isAutoStaff) {
                TextButton(onClick = onDismiss) { Text("બંધ કરો", color = HrmsExecSlate) }
            }
        }
    )
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HrmsExecBg, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = HrmsExecSlate)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = HrmsExecSlateDark)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HierarchyEditDialog(
    initial: HierarchyNodeEntity?,
    allParents: List<ResolvedHierarchyNode>,
    onSave: (HierarchyNodeEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var level by remember { mutableIntStateOf(initial?.level ?: 5) }
    var positionTitle by remember { mutableStateOf(initial?.positionTitle.orEmpty()) }
    var officerName by remember { mutableStateOf(initial?.officerName.orEmpty()) }
    var areaOrOffice by remember { mutableStateOf(initial?.areaOrOffice.orEmpty()) }
    var officeAddress by remember { mutableStateOf(initial?.officeAddress.orEmpty()) }
    var mobileNumber by remember { mutableStateOf(initial?.mobileNumber.orEmpty()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var chargeStatus by remember { mutableStateOf(initial?.chargeStatus ?: "PERMANENT") }
    var reportsToId by remember { mutableStateOf(initial?.reportsToId.orEmpty()) }
    var levelExpanded by remember { mutableStateOf(false) }
    var parentExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties,
        containerColor = HrmsExecSurface,
        title = {
            Text(
                if (initial == null) "નવો હોદ્દો / અધિકારી ઉમેરો" else "હોદ્દો / અધિકારી સુધારો",
                fontWeight = FontWeight.Bold,
                color = HrmsExecPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(expanded = levelExpanded, onExpandedChange = { levelExpanded = it }) {
                    OutlinedTextField(
                        value = HierarchyRepository.levelLabelFor(level),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("વહીવટી લેવલ") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = levelExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = levelExpanded, onDismissRequest = { levelExpanded = false }) {
                        (0..7).forEach { lvl ->
                            DropdownMenuItem(
                                text = { Text(HierarchyRepository.levelLabelFor(lvl), fontFamily = GujaratiFontFamily) },
                                onClick = { level = lvl; levelExpanded = false }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = positionTitle,
                    onValueChange = { positionTitle = it },
                    label = { Text("હોદ્દો (Position Title)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hierarchy_input_position")
                )
                OutlinedTextField(
                    value = officerName,
                    onValueChange = { officerName = it },
                    label = { Text("અધિકારી / કર્મચારીનું નામ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hierarchy_input_name")
                )
                OutlinedTextField(
                    value = areaOrOffice,
                    onValueChange = { areaOrOffice = it },
                    label = { Text("વિસ્તાર / બીટ / કચેરી") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = officeAddress,
                    onValueChange = { officeAddress = it },
                    label = { Text("ઓફિસનું સરનામું") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mobileNumber,
                    onValueChange = { mobileNumber = it },
                    label = { Text("મોબાઈલ નંબર") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("ઈમેલ (વૈકલ્પિક)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val selectedParentLabel = allParents.firstOrNull { it.node.id == reportsToId }
                    ?.let { "${it.displayName} (${it.node.positionTitle})" } ?: "કોઈ નહીં (ટોચનો હોદ્દો)"
                ExposedDropdownMenuBox(expanded = parentExpanded, onExpandedChange = { parentExpanded = it }) {
                    OutlinedTextField(
                        value = selectedParentLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("ઉપરી અધિકારી (Reports To)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = parentExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = parentExpanded, onDismissRequest = { parentExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("કોઈ નહીં") },
                            onClick = { reportsToId = ""; parentExpanded = false }
                        )
                        allParents.filter { it.node.id != initial?.id && it.node.level <= level }.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("L${p.node.level}: ${p.displayName} — ${p.node.positionTitle}") },
                                onClick = { reportsToId = p.node.id; parentExpanded = false }
                            )
                        }
                    }
                }
                Text("સ્થિતિ", style = MaterialTheme.typography.labelMedium, color = HrmsExecSlate)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("PERMANENT" to "કાયમી", "INCHARGE" to "ઇન્ચાર્જ", "VACANT" to "ખાલી").forEach { (code, label) ->
                        FilterChip(
                            selected = chargeStatus == code,
                            onClick = { chargeStatus = code },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HrmsExecPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val title = positionTitle.trim()
                    if (title.isEmpty()) return@Button
                    val node = HierarchyNodeEntity(
                        id = initial?.id ?: "h_${level}_${UUID.randomUUID().toString().take(8)}",
                        ownerUid = initial?.ownerUid.orEmpty(),
                        level = level,
                        levelTitle = HierarchyRepository.levelLabelFor(level),
                        positionTitle = title,
                        officerName = officerName.trim(),
                        areaOrOffice = areaOrOffice.trim(),
                        officeAddress = officeAddress.trim(),
                        mobileNumber = mobileNumber.trim(),
                        email = email.trim(),
                        reportsToId = reportsToId,
                        chargeStatus = chargeStatus,
                        beatFilterTag = HierarchyRepository.defaultFilterTagForLevel(level),
                        linkedEmployeeId = initial?.linkedEmployeeId.orEmpty(),
                        sortOrder = initial?.sortOrder ?: 50,
                        isDefaultSeed = initial?.isDefaultSeed ?: false
                    )
                    onSave(node)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                modifier = Modifier.testTag("hierarchy_save_button")
            ) {
                Text("સાચવો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો", color = HrmsExecSlate) }
        }
    )
}
