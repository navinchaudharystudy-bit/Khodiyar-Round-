package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*
import com.example.util.LegalReportDocument
import com.example.util.LegalReportFormatter
import com.example.util.ReportAndExportEngine

/**
 * Reusable Court-Ready A4 Legal Report Preview Dialog with the 4 required actions:
 * નકલ (Copy), WhatsApp શેર, ડાયરીમાં સેવ, and A4 PDF પ્રિન્ટ/ડાઉનલોડ.
 */
@Composable
fun LegalReportPreviewDialog(
    document: LegalReportDocument,
    onDismiss: () -> Unit,
    onSaveToDiary: ((String) -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val formattedText = remember(document) { LegalReportFormatter.format(document) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    LegalReportFormatter.writeA4LegalPdf(context, out, document)
                } ?: error("ફાઈલ ખોલી શકાઈ નહીં")
                onShowMessage("A4 કાયદાકીય PDF સફળતાપૂર્વક સેવ થયું.")
            }.onFailure {
                onShowMessage("PDF સેવ કરવામાં ભૂલ આવી.")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 24.dp)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.5.dp, HeaderRoyalGold),
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Surface(color = HeaderDeepGreen, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = document.type.gujaratiTitle,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeroPillGoldBg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ગુજરાત વન વિભાગ • A4 કાયદાકીય ફોર્મેટ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "બંધ કરો",
                                tint = Color.White
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 1.5.dp, color = HeaderRoyalGold)

                // A4 White Sheet Preview
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .background(Color.White)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Official 2-column header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1.2f)) {
                            Text(
                                text = LegalReportFormatter.DEPT_LINE_1,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                            Text(
                                text = LegalReportFormatter.DEPT_LINE_2,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 10.5.sp,
                                color = Color.Black
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "સ્થળ: ${document.place}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 10.5.sp,
                                color = Color.Black
                            )
                            Text(
                                text = document.dateTimeText,
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 10.sp,
                                color = Color.Black,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                    HorizontalDivider(thickness = 1.2.dp, color = Color.Black)

                    Text(
                        text = "જા.નં. / સંદર્ભ: ${document.outwardRef}",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = Color.Black
                    )
                    Text(
                        text = "વિષય: ${document.subject}",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Black
                    )
                    HorizontalDivider(color = Color.Black.copy(alpha = 0.45f))

                    LegalSectionBlock("1. સત્તાવાર દસ્તાવેજ પ્રકાર", listOf("• ${document.type.gujaratiTitle} (${document.type.englishSubtitle})"))
                    LegalSectionBlock("2. લાગુ પડતા કાયદા અને કલમો", document.applicableActs.map { "• $it" })
                    LegalSectionBlock("3. હકીકત અને ક્રમબદ્ધ વિગત", document.factsNarrative.mapIndexed { i, s -> "${i + 1}. $s" })
                    LegalSectionBlock("4. સ્થળ પરની કાયદાકીય કાર્યવાહી", document.actionTaken.map { "• $it" })
                    LegalSectionBlock("5. કાયદાકીય નિષ્કર્ષ / વિનંતી", listOf(document.conclusionPrayer))

                    HorizontalDivider(color = Color.Black.copy(alpha = 0.6f))
                    // 6. Official Sign-off block
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (document.showPanchSignatures) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("પંચ નં. 1 ની સહી: __________", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = Color.Black)
                                Text("પંચ નં. 2 ની સહી: __________", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = Color.Black)
                                Text("નિવેદન આપનાર: __________", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = Color.Black)
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text("(${document.officerName})", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                            Text(document.officerDesignation, fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = Color.Black)
                            Text(document.officerBeatLine, fontFamily = GujaratiFontFamily, fontSize = 10.sp, color = Color.Black)
                        }
                    }
                }

                // Bottom 4 Required Action Buttons
                HorizontalDivider(color = HeaderRoyalGold.copy(alpha = 0.6f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HrmsExecBg)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                ReportAndExportEngine.copyToClipboard(context, document.type.gujaratiTitle, formattedText)
                                onShowMessage("કાયદાકીય દસ્તાવેજ કોપી થઈ ગયો.")
                            },
                            border = BorderStroke(1.dp, HeaderDeepGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("legal_copy_btn")
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderDeepGreen)
                            Spacer(Modifier.width(4.dp))
                            Text("નકલ (Copy)", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = HeaderDeepGreen, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                ReportAndExportEngine.openWhatsAppShare(context, formattedText)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D), contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("legal_whatsapp_btn")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp શેર", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, maxLines = 1)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onSaveToDiary != null) {
                            OutlinedButton(
                                onClick = {
                                    onSaveToDiary(formattedText)
                                    onShowMessage("દસ્તાવેજ દૈનિક ડાયરીમાં સેવ થયો.")
                                },
                                border = BorderStroke(1.dp, HeaderRoyalGold),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("legal_save_diary_btn")
                            ) {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderDeepGreen)
                                Spacer(Modifier.width(4.dp))
                                Text("ડાયરીમાં સેવ", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = HeaderDeepGreen, maxLines = 1)
                            }
                        }
                        Button(
                            onClick = {
                                savePdfLauncher.launch("${document.type.name}_${System.currentTimeMillis()}.pdf")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen, contentColor = HeroPillGoldBg),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("legal_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("A4 PDF", fontFamily = HeaderEnglishSansFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegalSectionBlock(title: String, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            fontFamily = GujaratiFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black
        )
        lines.forEach { line ->
            Text(
                text = line,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 19.sp,
                color = Color.Black
            )
        }
    }
}
