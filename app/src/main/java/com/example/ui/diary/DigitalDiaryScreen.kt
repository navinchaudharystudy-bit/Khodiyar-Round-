package com.example.ui.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.local.DigitalDiaryEntity
import com.example.data.preferences.OfficerSession
import com.example.ui.theme.HrmsExecBg

@Composable
fun DigitalDiaryScreen(
    session: OfficerSession,
    notes: List<DigitalDiaryEntity>,
    onSaveNote: (DigitalDiaryEntity) -> Unit,
    onTogglePin: (DigitalDiaryEntity) -> Unit,
    onDeleteNote: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg)
    ) {
        DigitalDiaryTabContent(
            session = session,
            notes = notes,
            onSaveNote = onSaveNote,
            onTogglePin = onTogglePin,
            onDeleteNote = onDeleteNote,
            onShowMessage = onShowMessage
        )
    }
}
