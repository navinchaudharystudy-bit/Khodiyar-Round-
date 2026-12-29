package com.example.ui.wildlife

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BiodiversityCatalogs
import com.example.data.model.FloraPhenologyCalendar
import com.example.data.model.FloraPhenologyEvent
import com.example.ui.theme.ForestDeepGreen
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsOfficialGreen

private val monthShortLabels = listOf(
    "જાન્યુ", "ફેબ્રુ", "માર્ચ", "એપ્રિ", "મે", "જૂન",
    "જુલા", "ઓગ", "સપ્ટે", "ઓક્ટો", "નવે", "ડિસે"
)

@Composable
fun FloraPhenologyCalendarView(
    calendar: FloraPhenologyCalendar,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "12 મહિનાનું ઋતુચક્ર (Phenology Calendar)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                fontFamily = GujaratiFontFamily,
                color = ForestDeepGreen
            )
            if (!calendar.hasAnyData()) {
                Surface(
                    color = HrmsExecBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "હાલ ઋતુચક્રની માહિતી અજ્ઞાત છે. 'AI Deep Research' ચલાવો અથવા વન વિભાગની નોંધ ઉમેરો.",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = GujaratiFontFamily,
                        color = Color(0xFF475569),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Legend row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FloraPhenologyEvent.entries.forEach { ev ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(ev.colorHex))
                        )
                        Text(
                            text = ev.shortLabel,
                            fontSize = 11.sp,
                            fontFamily = GujaratiFontFamily,
                            color = Color(0xFF334155)
                        )
                    }
                }
            }

            // Scrollable 12-Month Matrix
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Header row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "તબક્કો",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = GujaratiFontFamily,
                        color = ForestDeepGreen,
                        modifier = Modifier.width(88.dp)
                    )
                    monthShortLabels.forEach { label ->
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = GujaratiFontFamily,
                            color = Color(0xFF334155),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(42.dp)
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                FloraPhenologyEvent.entries.forEach { ev ->
                    val activeMonths = calendar.monthsFor(ev)
                    val evColor = Color(ev.colorHex)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = ev.shortLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = GujaratiFontFamily,
                            color = ForestDeepGreen,
                            modifier = Modifier.width(88.dp)
                        )
                        if (activeMonths.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .width(42.dp * 12)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF1F5F9)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "અજ્ઞાત",
                                    fontSize = 11.sp,
                                    fontFamily = GujaratiFontFamily,
                                    color = Color(0xFF64748B)
                                )
                            }
                        } else {
                            for (m in 1..12) {
                                val isActive = m in activeMonths
                                Box(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .padding(horizontal = 2.dp)
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (isActive) evColor else Color(0xFFF1F5F9)
                                        )
                                        .border(
                                            width = 0.6.dp,
                                            color = if (isActive) evColor else Color(0xFFE2E8F0),
                                            shape = RoundedCornerShape(6.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isActive) "✓" else "–",
                                        fontSize = 11.sp,
                                        color = if (isActive) Color.White else Color(0xFF94A3B8),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Textual Month Summary
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FloraPhenologyEvent.entries.forEach { ev ->
                    val ms = calendar.monthsFor(ev)
                    val text = if (ms.isEmpty()) "અજ્ઞાત"
                    else ms.sorted().joinToString(", ") { BiodiversityCatalogs.gujaratiMonths[it - 1] }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = ev.gujaratiLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            fontFamily = GujaratiFontFamily,
                            color = Color(ev.colorHex)
                        )
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = GujaratiFontFamily,
                            color = Color(0xFF334155),
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f).padding(start = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
