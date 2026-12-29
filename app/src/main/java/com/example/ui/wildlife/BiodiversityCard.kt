package com.example.ui.wildlife

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.WildlifeSightingEntity
import com.example.data.model.BiodiversityCategory
import com.example.data.model.PbrSafetyBadge
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import java.util.Locale

@Composable
internal fun BiodiversityEntryCard(
    sighting: WildlifeSightingEntity,
    beatBoundaries: List<BeatBoundaryEntity>,
    canViewRestrictedGps: Boolean,
    canVerify: Boolean,
    canEdit: Boolean = false,
    canDelete: Boolean,
    onToggleVerify: (Boolean) -> Unit = {},
    onEdit: (() -> Unit)? = null,
    onViewDetails: (() -> Unit)? = null,
    onDelete: () -> Unit
) {
    val category = remember(sighting.entryCategory) {
        BiodiversityCategory.safeFromCode(sighting.entryCategory)
    }
    val safetyBadge = remember(sighting.safetyBadge) {
        PbrSafetyBadge.safeFromCode(sighting.safetyBadge)
    }
    val badgeColor = when (safetyBadge) {
        PbrSafetyBadge.RARE -> Color(0xFFB3261E)
        PbrSafetyBadge.VENOMOUS -> Color(0xFFC62828)
        PbrSafetyBadge.MEDICINAL -> Color(0xFF1565C0)
        PbrSafetyBadge.COMMON -> ForestLeafGreen
    }
    val isVerified = sighting.verificationStatus == "VERIFIED"
    val showGps = category.isFlora || !sighting.restrictedLocation || canViewRestrictedGps
    val geoEval = remember(sighting.latitude, sighting.longitude, beatBoundaries, category) {
        if (category.isFauna) {
            GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(
                sighting.latitude,
                sighting.longitude,
                beatBoundaries
            )
        } else {
            null
        }
    }

    val photoEntries = remember(
        sighting.photoPath,
        sighting.leafPhotoPath,
        sighting.trunkPhotoPath,
        sighting.flowerPhotoPath,
        sighting.fruitPhotoPath,
        category
    ) {
        if (category.isFlora) {
            listOf(
                "આખું દ્રશ્ય" to sighting.photoPath,
                "પાન" to sighting.leafPhotoPath,
                "થડ / છાલ" to sighting.trunkPhotoPath,
                "ફૂલ" to sighting.flowerPhotoPath,
                "ફળ / બીજ" to sighting.fruitPhotoPath
            )
        } else {
            listOf(
                "મુખ્ય ફોટો" to sighting.photoPath,
                "ક્લોઝ-અપ" to sighting.leafPhotoPath,
                "પગમાર્ક / નિશાની" to sighting.fruitPhotoPath
            )
        }.flatMap { (label, raw) ->
            val paths = parseMultiPhotoPaths(raw)
            if (paths.size <= 1) paths.map { label to it }
            else paths.mapIndexed { idx, p -> "$label ${idx + 1}" to p }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(
            0.9.dp,
            if (isVerified) ForestLeafGreen.copy(alpha = 0.45f)
            else if (category.isFlora) ForestLeafGreen.copy(alpha = 0.22f)
            else GirnarLionAmber.copy(alpha = 0.30f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: Category icon + Species Name + English + Scientific Name + Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (onViewDetails != null && category.isFlora) {
                                Modifier.clickable(onClick = onViewDetails)
                            } else Modifier
                        ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (category.isFlora) ForestSageTint else GirnarLionGoldSoft,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = category.uiIconRes()),
                            contentDescription = category.gujaratiTitle,
                            tint = HeaderDeepGreen,
                            modifier = Modifier.padding(8.dp).size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = sighting.species,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ForestDeepGreen
                        )
                        if (sighting.englishName.isNotBlank()) {
                            Text(
                                text = sighting.englishName,
                                style = MaterialTheme.typography.labelSmall,
                                color = EarthBarkBrown,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (sighting.scientificName.isNotBlank()) {
                            Text(
                                text = sighting.scientificName,
                                style = MaterialTheme.typography.labelMedium,
                                fontStyle = FontStyle.Italic,
                                color = ForestLeafGreen
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Surface(
                        color = ForestDeepGreen.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = category.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestDeepGreen,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${DateTimeHelper.formatDisplayDate(sighting.date)} ${sighting.time}".trim(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Status / Safety Badge & Verification Badge Row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = badgeColor.copy(alpha = 0.13f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = safetyBadge.gujaratiLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }

                Surface(
                    color = if (isVerified) ForestLeafGreen.copy(alpha = 0.14f) else GirnarLionGoldSoft,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        0.8.dp,
                        if (isVerified) ForestLeafGreen else GirnarLionAmber
                    )
                ) {
                    Text(
                        text = if (isVerified) "✓ વેરિફાઈડ" else "ચકાસણી બાકી",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isVerified) ForestDeepGreen else Color(0xFF5D3800),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }

                if (sighting.seasonality.isNotBlank()) {
                    Surface(
                        color = ForestSageTint.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "ઋતુ: ${sighting.seasonality}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestDeepGreen,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Field ID Marks Highlight Box
            if (sighting.fieldIdMarks.isNotBlank()) {
                Surface(
                    color = GirnarLionGoldSoft.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "ઓળખની ચાવી (Field ID Marks):",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4A2B00)
                        )
                        Text(
                            text = sighting.fieldIdMarks,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF3A2300)
                        )
                    }
                }
            }

            // Location & Beat Metadata
            Text(
                text = "બીટ: ${sighting.beat} • સ્થળ: ${sighting.location.ifBlank { "-" }} • નોંધનાર: ${sighting.observerName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Category-specific content
            if (category.isFlora) {
                if (sighting.conservationStatus.isNotBlank() || sighting.totalCount > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (sighting.conservationStatus.isNotBlank()) {
                            AssistChip(
                                onClick = {},
                                enabled = false,
                                label = { Text("સંરક્ષણ: ${sighting.conservationStatus}", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        if (sighting.totalCount > 1) {
                            AssistChip(
                                onClick = {},
                                enabled = false,
                                label = { Text("નમૂના: ${sighting.totalCount}", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                DetailLine("પાન", sighting.leavesDesc)
                DetailLine("થડ અને છાલ", sighting.trunkBarkDesc)
                DetailLine("ફૂલ", sighting.flowerDesc)
                DetailLine("ફળ અને બીજ", sighting.fruitSeedDesc)
                if (sighting.floweringMonths.isNotBlank() || sighting.fruitingMonths.isNotBlank()) {
                    Surface(
                        color = ForestSageTint.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (sighting.floweringMonths.isNotBlank()) {
                                Text("ફૂલ ઋતુ: ${sighting.floweringMonths}", style = MaterialTheme.typography.labelSmall, color = ForestDeepGreen)
                            }
                            if (sighting.fruitingMonths.isNotBlank()) {
                                Text("ફળ ઋતુ: ${sighting.fruitingMonths}", style = MaterialTheme.typography.labelSmall, color = ForestDeepGreen)
                            }
                        }
                    }
                }
                DetailLine("ઔષધીય ઉપયોગ", sighting.medicinalValue)
                DetailLine("ઇકોલોજીકલ ઉપયોગ", sighting.ecologicalUse)
                DetailLine("વન્યજીવો માટે ઉપયોગીતા", sighting.wildlifeUse)
            } else {
                Text(
                    text = "કુલ: ${sighting.totalCount} (નર: ${sighting.maleCount} | માદા: ${sighting.femaleCount} | બચ્ચાં: ${sighting.cubsCount})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ForestDeepGreen
                )
                if (sighting.estimatedAge.isNotBlank() || sighting.physicalCondition.isNotBlank()) {
                    Text(
                        text = "ઉંમર: ${sighting.estimatedAge.ifBlank { "-" }} • સ્થિતિ: ${sighting.physicalCondition.ifBlank { "-" }}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                DetailLine("વર્તણૂક", sighting.behaviour)
                DetailLine("રહેઠાણ", sighting.habitat)
                DetailLine("નિશાનીઓ", sighting.indirectSigns)
                DetailLine("ઔષધીય ઉપયોગ", sighting.medicinalValue)
                DetailLine("ઇકોલોજીકલ ઉપયોગ", sighting.ecologicalUse)
            }

            if (isVerified && sighting.verifiedBy.isNotBlank()) {
                Text(
                    text = "વેરિફાઈ કરનાર: ${sighting.verifiedBy}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ForestLeafGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // GPS Status Line
            Text(
                text = if (showGps) {
                    if (sighting.latitude != 0.0 || sighting.longitude != 0.0) {
                        "GPS: ${String.format(Locale.US, "%.5f, %.5f", sighting.latitude, sighting.longitude)}"
                    } else {
                        "GPS: નોંધાયેલ નથી"
                    }
                } else {
                    "🔒 ગોપનીય વન્યજીવ લોકેશન (ફક્ત અધિકૃત વન સ્ટાફ માટે)"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (showGps) StatusWaterBlue else SosEmergencyRed
            )

            // 100m Revenue Alert Banner for Fauna
            if (geoEval != null && geoEval.isRevenueAlert) {
                Surface(
                    color = SosEmergencyRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SosEmergencyRed)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = "રેવન્યુ એરિયા એલર્ટ", tint = SosEmergencyRed, modifier = Modifier.size(16.dp))
                        Text(
                            text = "${geoEval.alertTitle} (${GeoFenceAndBoundaryEngine.formatMetersGujarati(geoEval.distanceMeters)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = SosEmergencyRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (sighting.notes.isNotBlank()) {
                Text("નોંધ: ${sighting.notes}", style = MaterialTheme.typography.bodySmall)
            }

            // Multi-Photo Horizontal Strip
            if (photoEntries.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    photoEntries.forEach { (partLabel, path) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PhotoPreviewThumb(
                                photoPath = path,
                                contentDescription = "${sighting.species} - $partLabel",
                                modifier = Modifier.size(84.dp)
                            )
                            Text(
                                text = partLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (onViewDetails != null && category.isFlora) {
                Button(
                    onClick = onViewDetails,
                    colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("flora_view_details_${sighting.id}")
                ) {
                    Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "વિગત જુઓ • Digital Botanical Profile",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            if (canVerify || canEdit || canDelete) {
                HorizontalDivider(color = HrmsExecBorder.copy(alpha = 0.7f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canVerify) {
                        if (!isVerified) {
                            Button(
                                onClick = { onToggleVerify(true) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ForestDeepGreen,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pbr_verify_toggle_${sighting.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "વેરિફાઈ કરો",
                                    tint = HeaderRoyalGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "✓ વેરિફાઈ કરો",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        } else {
                            TextButton(
                                onClick = { onToggleVerify(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pbr_verify_toggle_${sighting.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = "વેરિફાઈડ રદ કરો",
                                    modifier = Modifier.size(17.dp),
                                    tint = ForestLeafGreen
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "✓ વેરિફાઈડ",
                                    fontFamily = GujaratiFontFamily,
                                    color = ForestLeafGreen,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (canEdit && onEdit != null) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("pbr_edit_btn_${sighting.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "એડિટ કરો",
                                tint = HeaderDeepGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("pbr_delete_btn_${sighting.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "ડિલીટ કરો",
                                tint = SosEmergencyRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    if (value.isNotBlank()) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
