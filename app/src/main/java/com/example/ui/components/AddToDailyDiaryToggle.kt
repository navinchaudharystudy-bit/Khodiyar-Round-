package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HrmsExecSlateDark

/**
 * Optional, default-unchecked toggle allowing users to explicitly add
 * a record from any module into the official Daily Diary.
 */
@Composable
fun AddToDailyDiaryToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "દૈનિક ડાયરીમાં ઉમેરો",
    helperText: String = "ચાલુ કરશો તો જ આ નોંધ દૈનિક ડાયરીમાં ઉમેરાશે.",
    testTag: String = "add_to_daily_diary_toggle"
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = if (checked) HeaderDeepGreen.copy(alpha = 0.08f) else Color(0xFFF8FAFC),
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) HeaderDeepGreen.copy(alpha = 0.55f) else HeaderRoyalGold.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = HeaderDeepGreen,
                    checkmarkColor = HeaderRoyalGold,
                    uncheckedColor = Color(0xFF64748B)
                )
            )
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = label,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (checked) HeaderDeepGreen else HrmsExecSlateDark
                )
                Text(
                    text = helperText,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.sp,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF64748B)
                )
            }
        }
    }
}
