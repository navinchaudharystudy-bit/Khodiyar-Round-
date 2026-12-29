package com.example.ui.lion

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.theme.*
import java.io.File

/**
 * Strict 100% Unified Chip Rule across the entire Lion ID screen & form:
 * - Active / Selected: bg #0B3624, white text, #D4AF37/70% border, shadow
 * - Inactive: bg white, #0B3624 text, #E2E8F0 border
 */
@Composable
internal fun LionUniformChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val bgColor = if (selected) HeaderDeepGreen else Color.White
    val textColor = if (selected) Color.White else HeaderDeepGreen
    val borderStroke = if (selected) {
        BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.70f))
    } else {
        BorderStroke(1.dp, HrmsExecBorder)
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = bgColor,
            border = borderStroke,
            shadowElevation = if (selected) 2.dp else 0.dp
        ) {
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
            )
        }
    }
}

/**
 * Official uniform section header banner for Lion ID form:
 * bg-[#0B3624]/8, left 3dp #0B3624 border, right rounded 8dp, 13sp bold #0B3624.
 */
@Composable
internal fun LionFormSectionBanner(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
            .background(HeaderDeepGreen.copy(alpha = 0.08f))
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(HeaderDeepGreen)
        )
        Text(
            text = title,
            fontFamily = GujaratiFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = HeaderDeepGreen,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
internal fun LionPhotoPreviewDialog(
    title: String,
    photoPath: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.85f))
                .safeModalBackdropPadding(horizontal = 16.dp, minTop = 20.dp, minBottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color.Black,
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f))
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HeaderDeepGreen)
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                    }
                    AsyncImage(
                        model = File(photoPath),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 460.dp)
                            .background(Color.Black)
                    )
                }
            }
        }
    }
}
