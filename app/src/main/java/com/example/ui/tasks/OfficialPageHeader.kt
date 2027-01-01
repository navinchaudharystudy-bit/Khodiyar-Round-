package com.example.ui.tasks

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.NotoSansGujaratiFontFamily

internal val OfficialHeaderGreen = Color(0xFF3E7A5D)
internal val OfficialHeaderGold = Color(0xFFB58D31)
internal val OfficialHeaderSubtitle = Color(0xFFF0EAD6)

/**
 * Unified sticky official header bar for Task Management and Night Duty & Eagle screens.
 * Uses zero extra statusBarsPadding() because KhodiyarAppShell already renders the
 * safe-area status bar strip directly above the content slot.
 */
@Composable
fun OfficialPageHeader(
    title: String,
    subtitle: String = "ખોડિયાર રાઉન્ડ • ગુજરાત વન વિભાગ",
    onBack: () -> Unit,
    backTestTag: String = "official_page_header_back_btn",
    modifier: Modifier = Modifier
) {
    Surface(
        color = OfficialHeaderGreen,
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left: circular 48.dp touch target with crisp white Back Arrow
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, color = Color.White),
                            onClick = onBack
                        )
                        .testTag(backTestTag)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "પાછા જાઓ",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Center-Left: Title + Official Subtitle block
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = title,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = OfficialHeaderSubtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Right: Circular Gujarat Forest Department lion emblem with thin gold border
                Image(
                    painter = painterResource(id = R.drawable.img_gfd_official_logo),
                    contentDescription = "ગુજરાત વન વિભાગ લોગો",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(1.dp, OfficialHeaderGold, CircleShape)
                )
            }
            HorizontalDivider(thickness = 2.dp, color = OfficialHeaderGold)
        }
    }
}
