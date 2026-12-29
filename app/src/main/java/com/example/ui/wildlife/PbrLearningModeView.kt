package com.example.ui.wildlife

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.WildlifeSightingEntity
import com.example.data.model.BiodiversityCategory
import com.example.data.model.PbrSafetyBadge
import com.example.ui.components.EmptyFieldState
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PbrLearningModeView(
    records: List<WildlifeSightingEntity>,
    onExitLearningMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (records.isEmpty()) {
        Column(
            modifier = modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EmptyFieldState(
                icon = Icons.Filled.MenuBook,
                title = "શીખવાના મોડ માટે કોઈ નોંધ નથી",
                subtitle = "આ કેટેગરીમાં હજી કોઈ પ્રજાતિ નોંધાયેલી નથી. અન્ય કેટેગરી પસંદ કરો અથવા નવી નોંધ ઉમેરો."
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onExitLearningMode) {
                Text("રજીસ્ટર લિસ્ટ પર પાછા જાઓ")
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { records.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.MenuBook, contentDescription = null, tint = ForestDeepGreen)
                Text(
                    text = "ફ્લેશકાર્ડ ગાઈડ (${pagerState.currentPage + 1} / ${records.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ForestDeepGreen
                )
            }
            TextButton(onClick = onExitLearningMode) {
                Text("લિસ્ટ વ્યૂ")
            }
        }

        // Swipeable Flashcard Pager
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("pbr_learning_pager"),
            pageSpacing = 12.dp
        ) { page ->
            val item = records[page]
            PbrFlashcard(item = item)
        }

        // Bottom Prev / Next Controls
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    if (pagerState.currentPage > 0) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                    }
                },
                enabled = pagerState.currentPage > 0,
                modifier = Modifier.weight(1f).height(48.dp).testTag("learning_prev_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("પાછળ")
            }
            Button(
                onClick = {
                    if (pagerState.currentPage < records.lastIndex) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                enabled = pagerState.currentPage < records.lastIndex,
                modifier = Modifier.weight(1f).height(48.dp).testTag("learning_next_btn")
            ) {
                Text("આગળ")
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PbrFlashcard(item: WildlifeSightingEntity) {
    val category = remember(item.entryCategory) { BiodiversityCategory.safeFromCode(item.entryCategory) }
    val badge = remember(item.safetyBadge) { PbrSafetyBadge.safeFromCode(item.safetyBadge) }
    val isDangerous = badge == PbrSafetyBadge.VENOMOUS || badge == PbrSafetyBadge.RARE
    val badgeBg = when (badge) {
        PbrSafetyBadge.RARE -> Color(0xFFB3261E)
        PbrSafetyBadge.VENOMOUS -> Color(0xFFC62828)
        PbrSafetyBadge.MEDICINAL -> Color(0xFF1565C0)
        PbrSafetyBadge.COMMON -> ForestLeafGreen
    }
    val mainPhoto = remember(item.photoPath, item.leafPhotoPath, item.flowerPhotoPath) {
        listOf(item.photoPath, item.leafPhotoPath, item.flowerPhotoPath, item.trunkPhotoPath, item.fruitPhotoPath)
            .firstOrNull { it.isNotBlank() && File(it).exists() }
            .orEmpty()
    }
    val keyMarks = remember(item) {
        item.fieldIdMarks.ifBlank {
            listOf(
                item.leavesDesc.takeIf { it.isNotBlank() }?.let { "પાન: $it" },
                item.trunkBarkDesc.takeIf { it.isNotBlank() }?.let { "છાલ: $it" },
                item.flowerDesc.takeIf { it.isNotBlank() }?.let { "ફૂલ: $it" },
                item.indirectSigns.takeIf { it.isNotBlank() }?.let { "નિશાની: $it" },
                item.behaviour.takeIf { it.isNotBlank() }?.let { "વર્તણૂક: $it" }
            ).filterNotNull().joinToString("\n")
        }
    }

    Card(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, if (isDangerous) badgeBg.copy(alpha = 0.6f) else ForestLeafGreen.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // Photo Banner with Safety Warning Overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .background(ForestDeepGreen.copy(alpha = 0.1f))
            ) {
                if (mainPhoto.isNotBlank()) {
                    AsyncImage(
                        model = File(mainPhoto),
                        contentDescription = item.species,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = category.uiIconRes()),
                            contentDescription = category.gujaratiTitle,
                            tint = HeaderDeepGreen.copy(alpha = 0.55f),
                            modifier = Modifier.size(64.dp)
                        )
                        Text("ફોટો ઉપલબ્ધ નથી", style = MaterialTheme.typography.labelMedium, color = ForestDeepGreen.copy(alpha = 0.6f))
                    }
                }

                // Category chip top-left
                Surface(
                    color = ForestDeepGreen.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                ) {
                    Text(
                        text = category.gujaratiTitle,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                // Prominent Poisonous / Rare / Medicinal / Safe badge top-right
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when (badge) {
                                PbrSafetyBadge.VENOMOUS -> Icons.Filled.Warning
                                PbrSafetyBadge.RARE -> Icons.Filled.Star
                                PbrSafetyBadge.MEDICINAL -> Icons.Filled.LocalHospital
                                PbrSafetyBadge.COMMON -> Icons.Filled.CheckCircle
                            },
                            contentDescription = badge.gujaratiLabel,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (badge == PbrSafetyBadge.VENOMOUS) "ચેતવણી: ઝેરી" else badge.gujaratiLabel,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Card Text Content
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.species,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = ForestDeepGreen
                    )
                    if (item.englishName.isNotBlank()) {
                        Text(
                            text = item.englishName,
                            style = MaterialTheme.typography.titleSmall,
                            color = EarthBarkBrown,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (item.scientificName.isNotBlank()) {
                        Text(
                            text = item.scientificName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = ForestLeafGreen
                        )
                    }
                }

                // Safety Callout
                Surface(
                    color = badgeBg.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, badgeBg.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when (badge) {
                            PbrSafetyBadge.VENOMOUS -> "⚠️ સાવધાન: આ ઝેરી / જોખમી પ્રજાતિ હોઈ શકે છે — સલામત અંતર રાખો."
                            PbrSafetyBadge.RARE -> "⭐ દુર્લભ પ્રજાતિ: વિશેષ સંરક્ષણ અને ગોપનીયતા જાળવો."
                            PbrSafetyBadge.MEDICINAL -> "💊 ઔષધીય પ્રજાતિ: પરંપરાગત અને આયુર્વેદિક મહત્વ ધરાવે છે."
                            PbrSafetyBadge.COMMON -> "✓ સામાન્ય અને સલામત: ગિરનાર અભયારણ્યમાં નિયમિત જોવા મળે છે."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeBg,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                // Key ID Marks highlight box
                Surface(
                    color = GirnarLionGoldSoft.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "ઓળખની ચાવી (Field ID Marks)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4A2B00)
                        )
                        Text(
                            text = keyMarks.ifBlank { "ઓળખની વિશેષ ચાવી ઉમેરેલ નથી. ફોર્મમાં અપડેટ કરો." },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF3E2600)
                        )
                    }
                }

                if (item.seasonality.isNotBlank()) {
                    Text(
                        text = "ઋતુ: ${item.seasonality}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ForestDeepGreen
                    )
                }
                if (item.medicinalValue.isNotBlank()) {
                    Text("ઔષધીય ઉપયોગ: ${item.medicinalValue}", style = MaterialTheme.typography.bodySmall)
                }
                if (item.ecologicalUse.isNotBlank()) {
                    Text("ઇકોલોજીકલ ઉપયોગ: ${item.ecologicalUse}", style = MaterialTheme.typography.bodySmall)
                }

                Text(
                    text = if (item.verificationStatus == "VERIFIED") {
                        "✓ પ્રમાણિત નોંધ (${item.verifiedBy.ifBlank { "વનપાલ" }}) • બીટ: ${item.beat}"
                    } else {
                        "⏳ ચકાસણી બાકી • બીટ: ${item.beat}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
        }
    }
}
