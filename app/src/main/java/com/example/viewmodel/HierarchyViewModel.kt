package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.local.HierarchyNodeEntity
import com.example.data.local.StaffGpsStatusEntity
import com.example.data.repository.HierarchyRepository
import com.example.util.DateTimeHelper
import com.example.util.StaffGpsAnalyticsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HierarchyFilterChip(val labelGu: String) {
    ALL("બધા"),
    HIGHER("ઉપરી અધિકારીઓ"),
    ROUND("ખોડિયાર રાઉન્ડ"),
    BEAT("બીટ ગાર્ડ"),
    SUPPORT("ટ્રેકર્સ અને રોજમદાર")
}

data class ResolvedHierarchyNode(
    val node: HierarchyNodeEntity,
    val displayName: String,
    val displayArea: String,
    val displayMobile: String,
    val effectiveChargeStatus: String,
    val isHrmsLinked: Boolean,
    val liveStatusLabel: String = "",
    val isPresentToday: Boolean = false,
    val isOnLeaveToday: Boolean = false,
    val isGpsActive: Boolean = false,
    val directReportsCount: Int = 0,
    val reportsToLabel: String = ""
)

data class HierarchyKpi(
    val totalPositions: Int = 0,
    val roundStaffCount: Int = 0,
    val presentTodayCount: Int = 0,
    val inchargeOrVacantCount: Int = 0
)

class HierarchyViewModel(
    application: Application,
    val currentUserId: String,
    val currentOfficerName: String,
    val isAdminOrForester: Boolean
) : AndroidViewModel(application) {

    private val repo = HierarchyRepository(application)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(HierarchyFilterChip.ALL)
    val selectedFilter: StateFlow<HierarchyFilterChip> = _selectedFilter.asStateFlow()

    private val _expandedLevels = MutableStateFlow(setOf(0, 1, 2, 3, 4, 5, 6, 7))
    val expandedLevels: StateFlow<Set<Int>> = _expandedLevels.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val resolvedNodes: StateFlow<List<ResolvedHierarchyNode>> = combine(
        repo.allNodes,
        repo.observeEmployees(currentUserId),
        repo.observeAttendance(currentUserId),
        repo.allGpsStatuses
    ) { rawNodes, employees, attendance, gpsStatuses ->
        resolveNodesWithHrmsAndGps(rawNodes, employees, attendance, gpsStatuses)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredNodes: StateFlow<List<ResolvedHierarchyNode>> = combine(
        resolvedNodes, _searchQuery, _selectedFilter
    ) { all, query, filter ->
        val q = query.trim().lowercase()
        all.filter { item ->
            val matchChip = when (filter) {
                HierarchyFilterChip.ALL -> true
                HierarchyFilterChip.HIGHER -> item.node.level in 0..4
                HierarchyFilterChip.ROUND -> item.node.level == 5 || item.node.level == 6 || item.node.level == 7
                HierarchyFilterChip.BEAT -> item.node.level == 6
                HierarchyFilterChip.SUPPORT -> item.node.level == 7
            }
            if (!matchChip) return@filter false
            if (q.isEmpty()) return@filter true
            item.displayName.lowercase().contains(q) ||
                item.node.positionTitle.lowercase().contains(q) ||
                item.displayArea.lowercase().contains(q) ||
                item.displayMobile.lowercase().contains(q) ||
                item.node.email.lowercase().contains(q)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val kpi: StateFlow<HierarchyKpi> = resolvedNodes.combine(MutableStateFlow(Unit)) { list, _ ->
        HierarchyKpi(
            totalPositions = list.size,
            roundStaffCount = list.count { it.node.level in 5..7 },
            presentTodayCount = list.count { it.isPresentToday },
            inchargeOrVacantCount = list.count {
                it.effectiveChargeStatus == "INCHARGE" || it.effectiveChargeStatus == "VACANT"
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HierarchyKpi())

    init {
        viewModelScope.launch {
            repo.ensureDefaultSeeded()
        }
        repo.startRealtimeSync()
    }

    override fun onCleared() {
        repo.stopRealtimeSync()
        super.onCleared()
    }

    fun updateSearch(q: String) { _searchQuery.value = q }
    fun selectFilter(chip: HierarchyFilterChip) { _selectedFilter.value = chip }

    fun toggleLevelExpanded(level: Int) {
        val current = _expandedLevels.value.toMutableSet()
        if (!current.add(level)) current.remove(level)
        _expandedLevels.value = current
    }

    fun expandAllLevels() { _expandedLevels.value = setOf(0, 1, 2, 3, 4, 5, 6, 7) }
    fun collapseAllLevels() { _expandedLevels.value = emptySet() }

    fun saveNode(node: HierarchyNodeEntity) {
        if (!isAdminOrForester) {
            _statusMessage.value = "આ ફેરફાર માત્ર વનપાલ / Super Admin કરી શકે છે."
            return
        }
        viewModelScope.launch {
            val res = repo.saveNode(node, currentUserId)
            _statusMessage.value = if (res.isSuccess) "હોદ્દો/અધિકારી સફળતાપૂર્વક સાચવાયો."
            else "ઓફલાઇન સાચવાયું (નેટવર્ક આવતાં સિંક થશે)."
        }
    }

    fun deleteNode(nodeId: String) {
        if (!isAdminOrForester) {
            _statusMessage.value = "ડિલીટ કરવાની પરવાનગી નથી."
            return
        }
        viewModelScope.launch {
            repo.deleteNode(nodeId)
            _statusMessage.value = "હોદ્દો દૂર કરવામાં આવ્યો છે."
        }
    }

    fun clearMessage() { _statusMessage.value = null }

    private fun resolveNodesWithHrmsAndGps(
        rawNodes: List<HierarchyNodeEntity>,
        employees: List<EmployeeEntity>,
        attendance: List<AttendanceEntity>,
        gpsStatuses: List<StaffGpsStatusEntity>
    ): List<ResolvedHierarchyNode> {
        val activeEmployees = employees.filter { it.status == "ACTIVE" }
        val todayIso = DateTimeHelper.todayIso()
        val todayAttByEmpId = attendance.filter { it.date == todayIso }.associateBy { it.employeeId }
        val now = System.currentTimeMillis()
        val gpsByName = gpsStatuses.associateBy { it.staffName.trim().lowercase() }
        val gpsById = gpsStatuses.associateBy { it.staffId }

        val expanded = mutableListOf<HierarchyNodeEntity>()
        val consumedEmpIds = mutableSetOf<String>()

        rawNodes.sortedWith(compareBy({ it.level }, { it.sortOrder })).forEach { node ->
            when (node.id) {
                "l7_tracker_group" -> {
                    val trackers = activeEmployees.filter {
                        it.effectiveDesignation().contains("ટ્રેકર") || it.effectiveDesignation().contains("Tracker", true)
                    }
                    if (trackers.isEmpty()) {
                        expanded.add(node)
                    } else {
                        trackers.forEachIndexed { idx, emp ->
                            consumedEmpIds.add(emp.id)
                            expanded.add(
                                HierarchyNodeEntity(
                                    id = "auto_tracker_${emp.id}",
                                    ownerUid = emp.ownerUid,
                                    level = 7,
                                    levelTitle = HierarchyRepository.levelLabelFor(7),
                                    positionTitle = "ટ્રેકર (Tracker)",
                                    officerName = emp.name,
                                    areaOrOffice = emp.effectiveBeat(),
                                    mobileNumber = emp.mobileNumber,
                                    reportsToId = "l5_forester_khodiyar",
                                    chargeStatus = "PERMANENT",
                                    beatFilterTag = "SUPPORT",
                                    linkedEmployeeId = emp.id,
                                    sortOrder = 10 + idx
                                )
                            )
                        }
                    }
                }
                "l7_labour_group" -> {
                    val labours = activeEmployees.filter {
                        val d = it.effectiveDesignation()
                        d.contains("લેબર") || d.contains("રોજમદાર") || d.contains("શ્રમિક") || d.contains("Labour", true)
                    }
                    if (labours.isEmpty()) {
                        expanded.add(node)
                    } else {
                        labours.forEachIndexed { idx, emp ->
                            consumedEmpIds.add(emp.id)
                            expanded.add(
                                HierarchyNodeEntity(
                                    id = "auto_labour_${emp.id}",
                                    ownerUid = emp.ownerUid,
                                    level = 7,
                                    levelTitle = HierarchyRepository.levelLabelFor(7),
                                    positionTitle = "રોજમદાર / શ્રમિક (Labourer)",
                                    officerName = emp.name,
                                    areaOrOffice = emp.effectiveBeat(),
                                    mobileNumber = emp.mobileNumber,
                                    reportsToId = "l5_forester_khodiyar",
                                    chargeStatus = "PERMANENT",
                                    beatFilterTag = "SUPPORT",
                                    linkedEmployeeId = emp.id,
                                    sortOrder = 40 + idx
                                )
                            )
                        }
                    }
                }
                else -> expanded.add(node)
            }
        }

        val nodeById = expanded.associateBy { it.id }

        // Helper to match Level 5/6 seed rows dynamically to real HRMS employees
        fun findMatchingEmployee(node: HierarchyNodeEntity): EmployeeEntity? {
            if (node.linkedEmployeeId.isNotBlank()) {
                return activeEmployees.firstOrNull { it.id == node.linkedEmployeeId }
            }
            if (node.level == 5 && node.isDefaultSeed) {
                return activeEmployees.firstOrNull {
                    it.id !in consumedEmpIds && (
                        it.effectiveDesignation().contains("વનપાલ") ||
                            it.effectiveDesignation().contains("Forester", true)
                        )
                }?.also { consumedEmpIds.add(it.id) }
            }
            if (node.level == 6 && node.isDefaultSeed) {
                val area = node.areaOrOffice
                return activeEmployees.firstOrNull { emp ->
                    emp.id !in consumedEmpIds && (
                        (area.contains("દુબડી") && emp.effectiveBeat().contains("દુબડી")) ||
                            (area.contains("સામુદ્રી") && emp.effectiveBeat().contains("સામુદ્રી")) ||
                            (area.contains("વિછૂડા") && emp.effectiveBeat().contains("વિછૂડા")) ||
                            (area.contains("નાકા") && (emp.effectiveBeat().contains("નાકા") || emp.effectiveDesignation().contains("નાકા")))
                        )
                }?.also { consumedEmpIds.add(it.id) }
            }
            return null
        }

        val directCounts = expanded.groupingBy { it.reportsToId }.eachCount()

        return expanded.map { node ->
            val matchedEmp = findMatchingEmployee(node)
            val resolvedName = when {
                node.officerName.isNotBlank() -> node.officerName
                matchedEmp != null -> matchedEmp.name
                node.chargeStatus == "VACANT" -> "ખાલી જગ્યા"
                else -> "નિયુક્ત કરવાનું બાકી"
            }
            val resolvedMobile = node.mobileNumber.ifBlank { matchedEmp?.mobileNumber.orEmpty() }
            val resolvedArea = node.areaOrOffice.ifBlank { matchedEmp?.effectiveBeat().orEmpty() }
            val att = matchedEmp?.let { todayAttByEmpId[it.id] }
            val isPresent = att?.status == "P" || att?.status == "OD"
            val isLeave = att?.status in listOf("L", "CL", "EL", "ML", "WO")

            val gps = matchedEmp?.let { gpsById[it.id] }
                ?: gpsByName[resolvedName.trim().lowercase()]
            val isGpsLive = gps != null && gps.isTrackingActive && gps.lastLocationAt > 0L &&
                (now - gps.lastLocationAt) <= StaffGpsAnalyticsEngine.ACTIVE_ONLINE_THRESHOLD_MS

            val liveLabel = when {
                node.level !in 5..7 -> ""
                isGpsLive && isPresent -> "હાજર • GPS એક્ટિવ"
                isGpsLive -> "GPS એક્ટિવ"
                isPresent -> "આજે હાજર"
                isLeave -> "રજા / આરામ"
                att?.status == "A" -> "ગેરહાજર"
                else -> ""
            }
            val parentNode = nodeById[node.reportsToId]
            val reportsToLabel = parentNode?.let {
                val pName = it.officerName.ifBlank { it.positionTitle }
                "$pName (${it.positionTitle})"
            }.orEmpty()

            ResolvedHierarchyNode(
                node = node,
                displayName = resolvedName,
                displayArea = resolvedArea,
                displayMobile = resolvedMobile,
                effectiveChargeStatus = if (node.officerName.isBlank() && matchedEmp == null && node.chargeStatus == "PERMANENT") "VACANT" else node.chargeStatus,
                isHrmsLinked = matchedEmp != null,
                liveStatusLabel = liveLabel,
                isPresentToday = isPresent,
                isOnLeaveToday = isLeave,
                isGpsActive = isGpsLive,
                directReportsCount = directCounts[node.id] ?: 0,
                reportsToLabel = reportsToLabel
            )
        }
    }

    class Factory(
        private val app: Application,
        private val currentUserId: String,
        private val currentOfficerName: String,
        private val isAdminOrForester: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HierarchyViewModel(app, currentUserId, currentOfficerName, isAdminOrForester) as T
        }
    }
}
