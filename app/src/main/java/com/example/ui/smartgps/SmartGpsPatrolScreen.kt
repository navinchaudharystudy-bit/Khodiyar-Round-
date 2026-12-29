package com.example.ui.smartgps

import androidx.compose.runtime.Composable
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.PatrolSessionEntity
import com.example.ui.gpspatrol.GpsPatrolScreen
import com.example.viewmodel.ActivePatrolUiState
import com.example.viewmodel.StaffGpsViewModel

/**
 * Unified entry point for 'GPS પેટ્રોલિંગ' — delegates directly to the upgraded
 * offline-first Geo-Tracker-style [GpsPatrolScreen] while keeping all callers unchanged.
 */
@Composable
fun SmartGpsPatrolScreen(
    staffGpsViewModel: StaffGpsViewModel,
    beatName: String,
    officerName: String,
    activePatrol: ActivePatrolUiState,
    patrols: List<PatrolSessionEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    initialTab: SmartGpsTab = SmartGpsTab.LIVE_3D_MAP,
    onBack: () -> Unit,
    onStartPatrol: (String) -> Unit,
    onPausePatrol: () -> Unit,
    onResumePatrol: () -> Unit,
    onEndPatrol: (notes: String, addToDailyDiary: Boolean) -> Unit,
    onAddQuickObservation: (category: String, note: String, photoPath: String) -> Unit,
    onAddRouteToDiary: (PatrolSessionEntity) -> Unit,
    onOpenGpsCamera: () -> Unit,
    onOpenSos: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    GpsPatrolScreen(
        staffGpsViewModel = staffGpsViewModel,
        beatName = beatName,
        officerName = officerName,
        activePatrol = activePatrol,
        patrols = patrols,
        beatBoundaries = beatBoundaries,
        initialTab = initialTab,
        onBack = onBack,
        onStartPatrol = onStartPatrol,
        onPausePatrol = onPausePatrol,
        onResumePatrol = onResumePatrol,
        onEndPatrol = onEndPatrol,
        onAddQuickObservation = onAddQuickObservation,
        onAddRouteToDiary = onAddRouteToDiary,
        onOpenGpsCamera = onOpenGpsCamera,
        onOpenSos = onOpenSos,
        onShowMessage = onShowMessage
    )
}
