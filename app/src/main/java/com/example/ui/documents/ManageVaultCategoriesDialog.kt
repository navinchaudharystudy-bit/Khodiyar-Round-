package com.example.ui.documents

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.remote.VaultCategoryItem
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.SosEmergencyRed

@Composable
fun ManageVaultCategoriesDialog(
    categories: List<VaultCategoryItem>,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (id: String, newName: String) -> Unit,
    onDeleteCategory: (VaultCategoryItem) -> Unit,
    onDismiss: () -> Unit
) {
    var newCategoryText by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var editingText by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .safeModalBackdropPadding(horizontal = 12.dp, minTop = 16.dp, minBottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxModalHeight = (maxHeight * 0.82f).coerceAtLeast(320.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HrmsExecBg,
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 512.dp)
                    .heightIn(max = maxModalHeight)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header (shrink-0)
                    Surface(color = HeaderDeepGreen) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Settings,
                                        contentDescription = null,
                                        tint = HeroPillGoldBg,
                                        modifier = Modifier.requiredSize(22.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "શ્રેણી વ્યવસ્થાપન",
                                            fontFamily = GujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "કુલ ${categories.size} શ્રેણીઓ • /vault_categories",
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 11.sp,
                                            color = HeroPillGoldBg
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("manage_categories_close_btn")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                                }
                            }
                            HorizontalDivider(thickness = 2.dp, color = HeaderRoyalGold)
                        }
                    }

                    // Add New Category Inline Row (shrink-0)
                    Surface(color = Color.White) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newCategoryText,
                                onValueChange = { newCategoryText = it },
                                placeholder = {
                                    Text("+ નવી શ્રેણીનું નામ લખો...", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = HrmsExecBg,
                                    focusedBorderColor = HeaderDeepGreen,
                                    unfocusedBorderColor = HrmsExecBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("manage_categories_new_input")
                            )
                            Button(
                                onClick = {
                                    val clean = newCategoryText.trim()
                                    if (clean.isNotBlank()) {
                                        onAddCategory(clean)
                                        newCategoryText = ""
                                    }
                                },
                                enabled = newCategoryText.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HeaderDeepGreen,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("manage_categories_add_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "ઉમેરો", tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ઉમેરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            }
                        }
                    }
                    HorizontalDivider(color = HrmsExecBorder)

                    // Scrollable Category List (flex-1 min-h-0)
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(categories, key = { it.id }) { item ->
                            val isEditingThis = editingId == item.id
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(
                                    1.dp,
                                    if (isEditingThis) HeaderRoyalGold else HrmsExecBorder
                                )
                            ) {
                                if (isEditingThis) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = editingText,
                                            onValueChange = { editingText = it },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                val clean = editingText.trim()
                                                if (clean.isNotBlank()) {
                                                    onRenameCategory(item.id, clean)
                                                }
                                                editingId = null
                                            }
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = "સાચવો", tint = HeaderDeepGreen)
                                        }
                                        IconButton(onClick = { editingId = null }) {
                                            Icon(Icons.Filled.Close, contentDescription = "રદ કરો", tint = HrmsExecSlate)
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.name,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = HeaderDeepGreen,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    editingId = item.id
                                                    editingText = item.name
                                                },
                                                modifier = Modifier.testTag("manage_cat_edit_${item.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Edit,
                                                    contentDescription = "નામ બદલો",
                                                    tint = HeaderDeepGreen,
                                                    modifier = Modifier.requiredSize(20.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteCategory(item) },
                                                modifier = Modifier.testTag("manage_cat_delete_${item.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "ડિલીટ કરો",
                                                    tint = SosEmergencyRed,
                                                    modifier = Modifier.requiredSize(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Fixed Footer (shrink-0 with guaranteed safe bottom padding)
                    Surface(color = Color.White, shadowElevation = 4.dp) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HorizontalDivider(color = HrmsExecBorder)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .safeCenteredModalFooterPadding(horizontal = 14.dp, top = 10.dp, bottom = 14.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, HeaderDeepGreen),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = "બંધ કરો",
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = HeaderDeepGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
