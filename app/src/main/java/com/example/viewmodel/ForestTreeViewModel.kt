package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.local.ForestTreeNodeEntity
import com.example.data.local.StaffGpsStatusEntity
import com.example.data.repository.ForestTreeRepository
import com.example.util.DateTimeHelper
import com.example.util.ForestTreeLayoutAndExport
import com.example.util.StaffGpsAnalyticsEngine
import com.example.util.TreeLayoutResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TreeLanguage(val label: String) {
    GU("ગુજરાતી"),
    EN("English")
}

enum class ForestWing(val code: String, val labelGu: String, val labelEn: String) {
    ALL("ALL", "તમામ (4 શાખા)", "All (4 Wings)"),
    WILDLIFE("WILDLIFE", "વાઇલ્ડલાઇફ", "Wildlife"),
    NORMAL("NORMAL", "નોર્મલ", "Normal"),
    EXTENSION("EXTENSION", "વિસ્તરણ", "Extension"),
    RESEARCH("RESEARCH", "સંશોધન", "Research");

    fun labelFor(lang: TreeLanguage): String = if (lang == TreeLanguage.GU) labelGu else labelEn
}

data class ResolvedTreeNode(
    val node: ForestTreeNodeEntity,
    val displayNameGu: String,
    val displayNameEn: String,
    val displayOfficeGu: String,
    val displayOfficeEn: String,
    val displayMobile: String,
    val displayBuckleId: String,
    val displayJoinDate: String,
    val displayPostingDate: String,
    val displayRetirementDate: String,
    val effectiveChargeStatus: String,
    val isHrmsLinked: Boolean,
    val isPresentToday: Boolean,
    val isOnLeaveToday: Boolean,
    val isGpsActive: Boolean,
    val reportsToNodeId: String,
    val reportsToNameGu: String,
    val reportsToNameEn: String,
    val directReports: List<Pair<String, Pair<String, String>>> // id to (guLabel, enLabel)
) {
    fun nameFor(lang: TreeLanguage): String = if (lang == TreeLanguage.GU) displayNameGu else displayNameEn
    fun titleFor(lang: TreeLanguage): String = if (lang == TreeLanguage.GU) node.titleGu else node.titleEn
    fun officeFor(lang: TreeLanguage): String = if (lang == TreeLanguage.GU) displayOfficeGu else displayOfficeEn
    fun addressFor(lang: TreeLanguage): String = if (lang == TreeLanguage.GU) node.addressGu else node.addressEn
    fun extraChargeFor(lang: TreeLanguage): String = if (lang == TreeLanguage.GU) node.extraChargeNoteGu else node.extraChargeNoteEn
    fun reportsToFor(lang: TreeLanguage): String = if (lang == TreeLanguage.GU) reportsToNameGu else reportsToNameEn

    fun wingBadgeFor(lang: TreeLanguage): String = when (node.wing.uppercase()) {
        "APEX" -> if (lang == TreeLanguage.GU) "વહીવટી / સર્વમાન્ય" else "Apex / Policy"
        "WILDLIFE" -> if (lang == TreeLanguage.GU) "વાઇલ્ડલાઇફ" else "Wildlife"
        "NORMAL" -> if (lang == TreeLanguage.GU) "નોર્મલ" else "Normal"
        "EXTENSION" -> if (lang == TreeLanguage.GU) "વિસ્તરણ" else "Extension"
        "RESEARCH" -> if (lang == TreeLanguage.GU) "સંશોધન" else "Research"
        else -> if (lang == TreeLanguage.GU) "વાઇલ્ડલાઇફ" else "Wildlife"
    }

    fun cadreClassLabelFor(lang: TreeLanguage): String = when (node.cadreClass.uppercase()) {
        "POLICY" -> if (lang == TreeLanguage.GU) "સચિવાલય" else "Policy Level"
        "CLASS_1" -> if (lang == TreeLanguage.GU) "ક્લાસ-૧" else "Class-1"
        "CLASS_2" -> if (lang == TreeLanguage.GU) "ક્લાસ-૨" else "Class-2"
        "CLASS_3" -> if (lang == TreeLanguage.GU) "ક્લાસ-૩" else "Class-3"
        "CLASS_4" -> if (lang == TreeLanguage.GU) "ક્લાસ-૪" else "Class-4"
        else -> ""
    }

    fun designationWithClass(lang: TreeLanguage): String {
        val base = titleFor(lang)
        val cls = cadreClassLabelFor(lang)
        return if (cls.isBlank() || base.contains(cls)) base else "$base ($cls)"
    }
}

class ForestTreeViewModel(
    application: Application,
    val currentUserId: String,
    val isAdminOrForester: Boolean
) : AndroidViewModel(application) {

    private val repo = ForestTreeRepository(application)

    private val _language = MutableStateFlow(TreeLanguage.GU)
    val language: StateFlow<TreeLanguage> = _language.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedWing = MutableStateFlow(ForestWing.ALL)
    val selectedWing: StateFlow<ForestWing> = _selectedWing.asStateFlow()

    private val _collapsedIds = MutableStateFlow(
        setOf("ft_w_normal_apccf", "ft_w_ext_apccf", "ft_w_res_apccf")
    )
    val collapsedIds: StateFlow<Set<String>> = _collapsedIds.asStateFlow()

    private val _highlightedNodeId = MutableStateFlow<String?>(null)
    val highlightedNodeId: StateFlow<String?> = _highlightedNodeId.asStateFlow()

    private val _focusTargetId = MutableStateFlow<String?>("ft_l5_forester")
    val focusTargetId: StateFlow<String?> = _focusTargetId.asStateFlow()

    private val _focusZoom = MutableStateFlow(0.72f)
    val focusZoom: StateFlow<Float> = _focusZoom.asStateFlow()

    private val _focusRequestNonce = MutableStateFlow(0)
    val focusRequestNonce: StateFlow<Int> = _focusRequestNonce.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val resolvedNodes: StateFlow<List<ResolvedTreeNode>> = combine(
        repo.allNodes,
        repo.observeEmployees(currentUserId),
        repo.observeAttendance(currentUserId),
        repo.allGpsStatuses
    ) { raw, emps, att, gps ->
        resolveTreeNodes(raw, emps, att, gps)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val layoutResult: StateFlow<TreeLayoutResult> = combine(
        resolvedNodes, _collapsedIds, _selectedWing
    ) { items, collapsed, wing ->
        val filtered = if (wing == ForestWing.ALL) {
            items
        } else {
            items.filter {
                it.node.wing.equals("APEX", ignoreCase = true) ||
                    it.node.level <= 3 ||
                    it.node.wing.equals(wing.code, ignoreCase = true)
            }
        }
        ForestTreeLayoutAndExport.computeLayout(filtered, collapsed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TreeLayoutResult(emptyList(), emptyList(), 600f, 400f))

    init {
        viewModelScope.launch { repo.ensureSeeded() }
        repo.startRealtimeSync()
    }

    override fun onCleared() {
        repo.stopRealtimeSync()
        super.onCleared()
    }

    fun setLanguage(lang: TreeLanguage) { _language.value = lang }

    fun toggleCollapse(nodeId: String) {
        val next = _collapsedIds.value.toMutableSet()
        if (!next.add(nodeId)) next.remove(nodeId)
        _collapsedIds.value = next
    }

    fun expandAll() { _collapsedIds.value = emptySet() }

    fun selectWing(wing: ForestWing) {
        _selectedWing.value = wing
        _highlightedNodeId.value = null
        val apexIds = setOf("ft_adm_minister", "ft_adm_acs", "ft_adm_js", "ft_l1_pccf")
        when (wing) {
            ForestWing.ALL -> {
                _collapsedIds.value = setOf("ft_w_normal_apccf", "ft_w_ext_apccf", "ft_w_res_apccf")
                _focusTargetId.value = "ft_l5_forester"
                _focusZoom.value = 0.72f
            }
            ForestWing.WILDLIFE -> {
                _collapsedIds.value = _collapsedIds.value - apexIds - setOf(
                    "ft_l1_cwlw", "ft_wl_apccf", "ft_l2_ccf", "ft_wl_cf",
                    "ft_l3_dcf", "ft_l3_acf", "ft_l4_rfo", "ft_l5_forester"
                )
                _focusTargetId.value = "ft_l5_forester"
                _focusZoom.value = 0.72f
            }
            ForestWing.NORMAL -> {
                _collapsedIds.value = _collapsedIds.value - apexIds - setOf(
                    "ft_w_normal_apccf", "ft_w_normal_ccf", "ft_w_normal_dcf",
                    "ft_w_normal_acf", "ft_w_normal_rfo", "ft_w_normal_forester"
                )
                _focusTargetId.value = "ft_w_normal_ccf"
                _focusZoom.value = 0.68f
            }
            ForestWing.EXTENSION -> {
                _collapsedIds.value = _collapsedIds.value - apexIds - setOf(
                    "ft_w_ext_apccf", "ft_w_ext_ccf", "ft_w_ext_dcf",
                    "ft_w_ext_rfo", "ft_w_ext_forester"
                )
                _focusTargetId.value = "ft_w_ext_ccf"
                _focusZoom.value = 0.68f
            }
            ForestWing.RESEARCH -> {
                _collapsedIds.value = _collapsedIds.value - apexIds - setOf(
                    "ft_w_res_apccf", "ft_w_res_ccf", "ft_w_res_dcf",
                    "ft_w_res_rfo", "ft_w_res_forester"
                )
                _focusTargetId.value = "ft_w_res_ccf"
                _focusZoom.value = 0.68f
            }
        }
        _focusRequestNonce.value += 1
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
        val q = query.trim().lowercase()
        if (q.length < 2) {
            _highlightedNodeId.value = null
            return
        }
        val match = resolvedNodes.value.firstOrNull { item ->
            item.displayNameGu.lowercase().contains(q) ||
                item.displayNameEn.lowercase().contains(q) ||
                item.node.titleGu.lowercase().contains(q) ||
                item.node.titleEn.lowercase().contains(q) ||
                item.cadreClassLabelFor(TreeLanguage.GU).lowercase().contains(q) ||
                item.cadreClassLabelFor(TreeLanguage.EN).lowercase().contains(q) ||
                item.displayOfficeGu.lowercase().contains(q) ||
                item.displayOfficeEn.lowercase().contains(q) ||
                item.displayBuckleId.lowercase().contains(q) ||
                item.displayMobile.lowercase().contains(q)
        }
        if (match != null) {
            if (_selectedWing.value != ForestWing.ALL &&
                !match.node.wing.equals("APEX", ignoreCase = true) &&
                !match.node.wing.equals(_selectedWing.value.code, ignoreCase = true)
            ) {
                _selectedWing.value = ForestWing.ALL
            }
            focusNode(match.node.id)
        }
    }

    fun focusNode(nodeId: String, zoom: Float = 0.92f) {
        val byId = resolvedNodes.value.associateBy { it.node.id }
        val toExpand = mutableSetOf<String>()
        var curr = byId[nodeId]?.node?.parentId.orEmpty()
        var guard = 0
        while (curr.isNotBlank() && guard < 20) {
            toExpand.add(curr)
            curr = byId[curr]?.node?.parentId.orEmpty()
            guard++
        }
        if (toExpand.any { it in _collapsedIds.value }) {
            _collapsedIds.value = _collapsedIds.value - toExpand
        }
        _highlightedNodeId.value = nodeId
        _focusTargetId.value = nodeId
        _focusZoom.value = zoom
        _focusRequestNonce.value += 1
    }

    fun clearHighlight() { _highlightedNodeId.value = null }

    fun saveNode(node: ForestTreeNodeEntity) {
        val lang = _language.value
        if (!isAdminOrForester) {
            _statusMessage.value = if (lang == TreeLanguage.GU) "માત્ર વનપાલ / Admin ફેરફાર કરી શકે છે."
            else "Only Forester / Admin can modify Staff Tree."
            return
        }
        viewModelScope.launch {
            val res = repo.saveNode(node, currentUserId)
            _statusMessage.value = when {
                res.isSuccess && lang == TreeLanguage.GU -> "સ્ટાફ ટ્રી અપડેટ થયું."
                res.isSuccess -> "Staff Tree updated."
                lang == TreeLanguage.GU -> "ઓફલાઇન સાચવાયું (નેટવર્ક આવતાં સિંક થશે)."
                else -> "Saved offline (will sync when online)."
            }
        }
    }

    fun deleteNode(nodeId: String) {
        val lang = _language.value
        if (!isAdminOrForester) return
        viewModelScope.launch {
            repo.deleteNode(nodeId)
            _statusMessage.value = if (lang == TreeLanguage.GU) "નોડ દૂર કરવામાં આવ્યો." else "Node deleted."
        }
    }

    fun clearMessage() { _statusMessage.value = null }

    private fun resolveTreeNodes(
        rawNodes: List<ForestTreeNodeEntity>,
        employees: List<EmployeeEntity>,
        attendance: List<AttendanceEntity>,
        gpsStatuses: List<StaffGpsStatusEntity>
    ): List<ResolvedTreeNode> {
        val activeEmps = employees.filter { it.status == "ACTIVE" }
        val todayIso = DateTimeHelper.todayIso()
        val todayAtt = attendance.filter { it.date == todayIso }.associateBy { it.employeeId }
        val now = System.currentTimeMillis()
        val gpsById = gpsStatuses.associateBy { it.staffId }
        val gpsByName = gpsStatuses.associateBy { it.staffName.trim().lowercase() }

        val expanded = mutableListOf<ForestTreeNodeEntity>()
        val usedEmpIds = mutableSetOf<String>()

        rawNodes.sortedWith(compareBy({ it.level }, { it.sortOrder })).forEach { n ->
            when (n.id) {
                "ft_l7_trackers" -> {
                    val trackers = activeEmps.filter {
                        it.id !in usedEmpIds &&
                            (it.effectiveDesignation().contains("ટ્રેકર") || it.effectiveDesignation().contains("Tracker", true))
                    }
                    if (trackers.isEmpty()) expanded.add(n)
                    else trackers.forEachIndexed { idx, emp ->
                        usedEmpIds.add(emp.id)
                        expanded.add(
                            ForestTreeNodeEntity(
                                id = "ft_auto_trk_${emp.id}",
                                ownerUid = emp.ownerUid,
                                parentId = "ft_l5_forester",
                                level = 12,
                                wing = "WILDLIFE",
                                cadreClass = "CLASS_4",
                                titleGu = "ટ્રેકર (Tracker)",
                                titleEn = "Tracker",
                                nameGu = emp.name,
                                nameEn = emp.name,
                                officeGu = emp.effectiveBeat(),
                                officeEn = beatToEnglish(emp.effectiveBeat()),
                                buckleId = emp.employeeCode,
                                mobileNumber = emp.mobileNumber,
                                joinDate = emp.joinDate,
                                postingDate = emp.currentBeatJoinDate,
                                retirementDate = emp.retirementDate,
                                linkedEmployeeId = emp.id,
                                sortOrder = 20 + idx
                            )
                        )
                    }
                }
                "ft_l7_shramyogi" -> {
                    val shramyogis = activeEmps.filter {
                        val d = it.effectiveDesignation()
                        it.id !in usedEmpIds && (d.contains("શ્રમયોગી") || d.contains("શ્રમ યોગી") || d.contains("Shramyogi", true))
                    }
                    if (shramyogis.isEmpty()) expanded.add(n)
                    else shramyogis.forEachIndexed { idx, emp ->
                        usedEmpIds.add(emp.id)
                        expanded.add(
                            ForestTreeNodeEntity(
                                id = "ft_auto_shy_${emp.id}",
                                ownerUid = emp.ownerUid,
                                parentId = "ft_l5_forester",
                                level = 12,
                                wing = "WILDLIFE",
                                cadreClass = "CLASS_4",
                                titleGu = "શ્રમયોગી",
                                titleEn = "Shramyogi",
                                nameGu = emp.name,
                                nameEn = emp.name,
                                officeGu = emp.effectiveBeat(),
                                officeEn = beatToEnglish(emp.effectiveBeat()),
                                buckleId = emp.employeeCode,
                                mobileNumber = emp.mobileNumber,
                                joinDate = emp.joinDate,
                                postingDate = emp.currentBeatJoinDate,
                                retirementDate = emp.retirementDate,
                                linkedEmployeeId = emp.id,
                                sortOrder = 40 + idx
                            )
                        )
                    }
                }
                "ft_l7_labourers" -> {
                    val labours = activeEmps.filter {
                        val d = it.effectiveDesignation()
                        it.id !in usedEmpIds && (d.contains("લેબર") || d.contains("રોજમદાર") || d.contains("શ્રમિક") || d.contains("Labour", true))
                    }
                    if (labours.isEmpty()) expanded.add(n)
                    else labours.forEachIndexed { idx, emp ->
                        usedEmpIds.add(emp.id)
                        expanded.add(
                            ForestTreeNodeEntity(
                                id = "ft_auto_lab_${emp.id}",
                                ownerUid = emp.ownerUid,
                                parentId = "ft_l5_forester",
                                level = 12,
                                wing = "WILDLIFE",
                                cadreClass = "CLASS_4",
                                titleGu = "લેબર",
                                titleEn = "Labour",
                                nameGu = emp.name,
                                nameEn = emp.name,
                                officeGu = emp.effectiveBeat(),
                                officeEn = beatToEnglish(emp.effectiveBeat()),
                                buckleId = emp.employeeCode,
                                mobileNumber = emp.mobileNumber,
                                joinDate = emp.joinDate,
                                postingDate = emp.currentBeatJoinDate,
                                retirementDate = emp.retirementDate,
                                linkedEmployeeId = emp.id,
                                sortOrder = 60 + idx
                            )
                        )
                    }
                }
                else -> expanded.add(n)
            }
        }

        fun matchEmp(node: ForestTreeNodeEntity): EmployeeEntity? {
            if (node.linkedEmployeeId.isNotBlank()) return activeEmps.firstOrNull { it.id == node.linkedEmployeeId }
            if (node.id == "ft_l5_forester" && node.isDefaultSeed) {
                return activeEmps.firstOrNull {
                    it.id !in usedEmpIds && (it.effectiveDesignation().contains("વનપાલ") || it.effectiveDesignation().contains("Forester", true))
                }?.also { usedEmpIds.add(it.id) }
            }
            if (node.isDefaultSeed && node.wing.equals("WILDLIFE", true) && node.titleGu.contains("વનરક્ષક")) {
                return activeEmps.firstOrNull { emp ->
                    emp.id !in usedEmpIds && (
                        (node.officeGu.contains("દુબડી") && emp.effectiveBeat().contains("દુબડી")) ||
                            (node.officeGu.contains("સામુદ્રી") && emp.effectiveBeat().contains("સામુદ્રી")) ||
                            (node.officeGu.contains("વિછૂડા") && emp.effectiveBeat().contains("વિછૂડા")) ||
                            (node.officeGu.contains("નાકા") && (emp.effectiveBeat().contains("નાકા") || emp.effectiveDesignation().contains("નાકા")))
                        )
                }?.also { usedEmpIds.add(it.id) }
            }
            return null
        }

        val nodeById = expanded.associateBy { it.id }
        val kidsByParent = expanded.groupBy { it.parentId }

        return expanded.map { node ->
            val emp = matchEmp(node)
            val nGu = node.nameGu.ifBlank { emp?.name.orEmpty() }
                .ifBlank { if (node.chargeStatus == "VACANT") "ખાલી જગ્યા" else "નિયુક્તિ બાકી" }
            val nEn = node.nameEn.ifBlank { node.nameGu }.ifBlank { emp?.name.orEmpty() }
                .ifBlank { if (node.chargeStatus == "VACANT") "Vacant" else "Pending Appointment" }
            val offGu = node.officeGu.ifBlank { emp?.effectiveBeat().orEmpty() }
            val offEn = node.officeEn.ifBlank { beatToEnglish(offGu) }
            val att = emp?.let { todayAtt[it.id] }
            val isPresent = att?.status == "P" || att?.status == "OD"
            val isLeave = att?.status in listOf("L", "CL", "EL", "ML", "WO")
            val gps = emp?.let { gpsById[it.id] } ?: gpsByName[nGu.trim().lowercase()]
            val isGpsLive = gps != null && gps.isTrackingActive && gps.lastLocationAt > 0L &&
                (now - gps.lastLocationAt) <= StaffGpsAnalyticsEngine.ACTIVE_ONLINE_THRESHOLD_MS

            val parent = nodeById[node.parentId]
            val pGu = parent?.let { "${it.nameGu.ifBlank { it.titleGu }} (${it.titleGu})" }.orEmpty()
            val pEn = parent?.let { "${it.nameEn.ifBlank { it.titleEn }} (${it.titleEn})" }.orEmpty()
            val directKids = kidsByParent[node.id].orEmpty().map { k ->
                k.id to (k.nameGu.ifBlank { k.titleGu } to k.nameEn.ifBlank { k.titleEn })
            }

            ResolvedTreeNode(
                node = node,
                displayNameGu = nGu,
                displayNameEn = nEn,
                displayOfficeGu = offGu,
                displayOfficeEn = offEn,
                displayMobile = node.mobileNumber.ifBlank { emp?.mobileNumber.orEmpty() },
                displayBuckleId = node.buckleId.ifBlank { emp?.employeeCode.orEmpty() },
                displayJoinDate = node.joinDate.ifBlank { emp?.joinDate.orEmpty() },
                displayPostingDate = node.postingDate.ifBlank { emp?.currentBeatJoinDate.orEmpty() },
                displayRetirementDate = node.retirementDate.ifBlank { emp?.retirementDate.orEmpty() },
                effectiveChargeStatus = if (node.nameGu.isBlank() && node.nameEn.isBlank() && emp == null && node.chargeStatus == "PERMANENT") "VACANT" else node.chargeStatus,
                isHrmsLinked = emp != null,
                isPresentToday = isPresent,
                isOnLeaveToday = isLeave,
                isGpsActive = isGpsLive,
                reportsToNodeId = parent?.id.orEmpty(),
                reportsToNameGu = pGu,
                reportsToNameEn = pEn,
                directReports = directKids
            )
        }
    }

    private fun beatToEnglish(beatGu: String): String = when {
        beatGu.contains("દુબડી") -> "Dubdi Beat"
        beatGu.contains("સામુદ્રી") -> "Samudri Beat"
        beatGu.contains("વિછૂડા") -> "Vichhuda Beat"
        beatGu.contains("નાકા") -> "Naka Post"
        beatGu.contains("ખોડિયાર") -> "Khodiyar Round"
        else -> beatGu
    }

    class Factory(
        private val app: Application,
        private val currentUserId: String,
        private val isAdminOrForester: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ForestTreeViewModel(app, currentUserId, isAdminOrForester) as T
        }
    }
}
