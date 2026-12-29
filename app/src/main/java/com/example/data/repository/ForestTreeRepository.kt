package com.example.data.repository

import android.content.Context
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.local.ForestTreeNodeEntity
import com.example.data.local.KhodiyarDatabase
import com.example.data.local.StaffGpsStatusEntity
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Offline-first repository for the official two-tier Gujarat Forest Department Staff Tree.
 * Persists strictly separate Gujarati & English fields in Room SQLite and syncs live via
 * Firestore `forest_tree_nodes`.
 */
class ForestTreeRepository(private val context: Context) {

    private val dbRoom = KhodiyarDatabase.getInstance(context)
    private val treeDao = dbRoom.forestTreeDao()
    private val forestDao = dbRoom.forestDao()
    private val gpsDao = dbRoom.staffGpsDao()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var listenerReg: ListenerRegistration? = null

    val allNodes: Flow<List<ForestTreeNodeEntity>> = treeDao.observeAllNodes()
    val allGpsStatuses: Flow<List<StaffGpsStatusEntity>> = gpsDao.observeAllStatuses()

    fun observeEmployees(ownerUid: String): Flow<List<EmployeeEntity>> =
        forestDao.observeEmployees(ownerUid)

    fun observeAttendance(ownerUid: String): Flow<List<AttendanceEntity>> =
        forestDao.observeAttendance(ownerUid)

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val seed = defaultBilingualSeedNodes()
        if (treeDao.getNodeCount() == 0) {
            treeDao.upsertNodes(seed)
            return@withContext
        }
        val existingIds = treeDao.getAllNodeIds().toSet()
        val toUpsert = mutableListOf<ForestTreeNodeEntity>()

        // Non-destructively upgrade existing default seed nodes to the official 2-tier hierarchy
        // while keeping every user-entered name, contact, service date, and custom node intact.
        seed.forEach { seedNode ->
            if (seedNode.id !in existingIds) {
                toUpsert.add(seedNode)
            } else {
                val existing = treeDao.getNodeById(seedNode.id)
                if (existing != null && existing.isDefaultSeed) {
                    val upgradedOfficeGu = upgradeWingTermsGu(existing.officeGu, seedNode.officeGu)
                    val upgradedTitleGu = upgradeWingTermsGu(existing.titleGu, seedNode.titleGu)
                    val needsStructuralUpgrade =
                        existing.parentId != seedNode.parentId ||
                            existing.level != seedNode.level ||
                            existing.wing != seedNode.wing ||
                            (existing.cadreClass.isBlank() && seedNode.cadreClass.isNotBlank()) ||
                            existing.officeGu != upgradedOfficeGu ||
                            existing.titleGu != upgradedTitleGu ||
                            existing.sortOrder != seedNode.sortOrder
                    if (needsStructuralUpgrade) {
                        toUpsert.add(
                            existing.copy(
                                parentId = seedNode.parentId,
                                level = seedNode.level,
                                wing = seedNode.wing,
                                cadreClass = existing.cadreClass.ifBlank { seedNode.cadreClass },
                                titleGu = upgradedTitleGu,
                                titleEn = if (existing.titleEn.contains("Territorial", true) || existing.titleEn.contains("Social Forestry", true) || existing.titleEn.isBlank()) seedNode.titleEn else existing.titleEn,
                                officeGu = upgradedOfficeGu,
                                officeEn = if (existing.officeEn.contains("Territorial", true) || existing.officeEn.contains("Social Forestry", true) || existing.officeEn.isBlank()) seedNode.officeEn else existing.officeEn,
                                sortOrder = seedNode.sortOrder
                            )
                        )
                    }
                }
            }
        }
        if (toUpsert.isNotEmpty()) {
            treeDao.upsertNodes(toUpsert)
        }
    }

    private fun upgradeWingTermsGu(current: String, fallback: String): String {
        if (current.isBlank()) return fallback
        return current
            .replace("સામાજિક વનીકરણ / વિસ્તરણ", "વિસ્તરણ")
            .replace("સામાજિક વનીકરણ", "વિસ્તરણ")
            .replace("વન્યજીવ", "વાઇલ્ડલાઇફ")
            .replace("સામાન્ય વર્તુળ", "નોર્મલ વર્તુળ")
            .replace("સામાન્ય ડિવિઝન", "નોર્મલ ડિવિઝન")
            .replace("સામાન્ય રેન્જ", "નોર્મલ રેન્જ")
            .replace("સામાન્ય રાઉન્ડ", "નોર્મલ રાઉન્ડ")
            .replace("સામાન્ય બીટ", "નોર્મલ બીટ")
            .replace("સામાન્ય", "નોર્મલ")
            .replace("શ્રમ યોગી / મજૂર", "લેબર")
    }

    fun startRealtimeSync() {
        stopRealtimeSync()
        val fs = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        listenerReg = fs.collection(ForestSharedCollections.FOREST_TREE_NODES)
            .addSnapshotListener { snap, _ ->
                val docs = snap?.documents ?: return@addSnapshotListener
                if (docs.isEmpty()) return@addSnapshotListener
                val mapped = docs.mapNotNull(::mapDocToEntity)
                if (mapped.isNotEmpty()) {
                    repoScope.launch { treeDao.upsertNodes(mapped) }
                }
            }
    }

    fun stopRealtimeSync() {
        listenerReg?.remove()
        listenerReg = null
    }

    suspend fun saveNode(node: ForestTreeNodeEntity, ownerUid: String): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeId(node.id)
        val now = System.currentTimeMillis()
        val local = node.copy(
            id = safeId,
            ownerUid = node.ownerUid.ifBlank { ownerUid },
            level = node.level.coerceIn(0, 14),
            syncStatus = "PENDING",
            updatedAtMillis = now
        )
        treeDao.upsertNode(local)

        val writeRes = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = FirebaseSafeAccess.firestoreOrNull(context),
            collection = ForestSharedCollections.FOREST_TREE_NODES,
            docId = safeId,
            rawData = mapOf(
                "parentId" to local.parentId,
                "level" to local.level,
                "wing" to local.wing,
                "cadreClass" to local.cadreClass,
                "title_gu" to local.titleGu,
                "title_en" to local.titleEn,
                "name_gu" to local.nameGu,
                "name_en" to local.nameEn,
                "office_gu" to local.officeGu,
                "office_en" to local.officeEn,
                "address_gu" to local.addressGu,
                "address_en" to local.addressEn,
                "buckleId" to local.buckleId,
                "mobileNumber" to local.mobileNumber,
                "email" to local.email,
                "joinDate" to local.joinDate,
                "postingDate" to local.postingDate,
                "retirementDate" to local.retirementDate,
                "chargeStatus" to local.chargeStatus,
                "extraChargeNote_gu" to local.extraChargeNoteGu,
                "extraChargeNote_en" to local.extraChargeNoteEn,
                "linkedEmployeeId" to local.linkedEmployeeId,
                "sortOrder" to local.sortOrder,
                "isDefaultSeed" to local.isDefaultSeed,
                "updatedAtMillis" to now
            ),
            isCreate = false,
            moduleLabel = "વન વિભાગ ટ્રી",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        if (writeRes.isSuccess) {
            treeDao.updateNodeSyncStatus(safeId, "SYNCED")
        }
        writeRes
    }

    suspend fun deleteNode(nodeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeId(nodeId)
        treeDao.deleteNodeById(safeId)
        val fs = FirebaseSafeAccess.firestoreOrNull(context) ?: return@withContext Result.success(Unit)
        runCatching {
            fs.collection(ForestSharedCollections.FOREST_TREE_NODES)
                .document(safeId)
                .delete()
                .await()
        }.map { }
    }

    private fun mapDocToEntity(doc: DocumentSnapshot): ForestTreeNodeEntity? {
        val titleGu = doc.getString("title_gu").orEmpty()
        val titleEn = doc.getString("title_en").orEmpty()
        if (titleGu.isBlank() && titleEn.isBlank()) return null
        val lvl = (doc.getLong("level") ?: 11L).toInt().coerceIn(0, 14)
        val wing = doc.getString("wing").orEmpty().ifBlank { if (lvl <= 3) "APEX" else "WILDLIFE" }
        return ForestTreeNodeEntity(
            id = doc.id,
            ownerUid = doc.getString("ownerUid").orEmpty(),
            parentId = doc.getString("parentId").orEmpty(),
            level = lvl,
            wing = wing,
            cadreClass = doc.getString("cadreClass").orEmpty(),
            titleGu = titleGu.ifBlank { titleEn },
            titleEn = titleEn.ifBlank { titleGu },
            nameGu = doc.getString("name_gu").orEmpty(),
            nameEn = doc.getString("name_en").orEmpty(),
            officeGu = doc.getString("office_gu").orEmpty(),
            officeEn = doc.getString("office_en").orEmpty(),
            addressGu = doc.getString("address_gu").orEmpty(),
            addressEn = doc.getString("address_en").orEmpty(),
            buckleId = doc.getString("buckleId").orEmpty(),
            mobileNumber = doc.getString("mobileNumber").orEmpty(),
            email = doc.getString("email").orEmpty(),
            joinDate = doc.getString("joinDate").orEmpty(),
            postingDate = doc.getString("postingDate").orEmpty(),
            retirementDate = doc.getString("retirementDate").orEmpty(),
            chargeStatus = doc.getString("chargeStatus").orEmpty().ifBlank { "PERMANENT" },
            extraChargeNoteGu = doc.getString("extraChargeNote_gu").orEmpty(),
            extraChargeNoteEn = doc.getString("extraChargeNote_en").orEmpty(),
            linkedEmployeeId = doc.getString("linkedEmployeeId").orEmpty(),
            sortOrder = (doc.getLong("sortOrder") ?: 0L).toInt(),
            isDefaultSeed = doc.getBoolean("isDefaultSeed") ?: false,
            syncStatus = "SYNCED",
            updatedAtMillis = doc.getLong("updatedAtMillis") ?: System.currentTimeMillis()
        )
    }

    companion object {
        fun sanitizeId(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80).ifBlank { "tree_${System.currentTimeMillis()}" }

        /**
         * Official two-tier Gujarat State Forest Department Hierarchy:
         * Tier 1: Administrative & Policy Level (Sachivalaya, Gandhinagar)
         * Tier 2: Technical & Field Level (Aranya Bhavan → Circle → Division → Sub-Division → Range → Round → Beat)
         * Critical Rule: Beat Guards (ક્લાસ-૩), Trackers, Shramyogi, and Labourers (ક્લાસ-૪) are ALL
         * direct siblings reporting to Forester (વનપાલ). None are nested under Beat Guard.
         */
        fun defaultBilingualSeedNodes(): List<ForestTreeNodeEntity> = listOf(
            // ── Tier 1: Administrative & Policy Level (Sachivalaya, Gandhinagar) ──
            ForestTreeNodeEntity(
                id = "ft_adm_minister",
                parentId = "",
                level = 0,
                wing = "APEX",
                cadreClass = "POLICY",
                titleGu = "વન અને પર્યાવરણ મંત્રી",
                titleEn = "Minister of Forest & Environment",
                officeGu = "સચિવાલય, ગાંધીનગર",
                officeEn = "Sachivalaya, Gandhinagar",
                addressGu = "સ્વર્ણિમ સંકુલ-1, સચિવાલય, ગાંધીનગર",
                addressEn = "Swarnim Sankul-1, Sachivalaya, Gandhinagar",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_adm_acs",
                parentId = "ft_adm_minister",
                level = 1,
                wing = "APEX",
                cadreClass = "CLASS_1",
                titleGu = "અધિક મુખ્ય સચિવ / અગ્ર સચિવ",
                titleEn = "ACS / Principal Secretary (IAS)",
                officeGu = "વન અને પર્યાવરણ વિભાગ, સચિવાલય",
                officeEn = "Forest & Environment Dept., Sachivalaya",
                addressGu = "બ્લોક નં. 14, સચિવાલય, ગાંધીનગર",
                addressEn = "Block No. 14, Sachivalaya, Gandhinagar",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_adm_js",
                parentId = "ft_adm_acs",
                level = 2,
                wing = "APEX",
                cadreClass = "CLASS_1",
                titleGu = "સંયુક્ત સચિવ / નાયબ સચિવ",
                titleEn = "Joint / Deputy Secretary",
                officeGu = "સચિવાલય, ગાંધીનગર",
                officeEn = "Sachivalaya, Gandhinagar",
                addressGu = "બ્લોક નં. 14, સચિવાલય, ગાંધીનગર",
                addressEn = "Block No. 14, Sachivalaya, Gandhinagar",
                sortOrder = 1,
                isDefaultSeed = true
            ),

            // ── Tier 2: Technical & Field Level — Head of Forest Force ──
            ForestTreeNodeEntity(
                id = "ft_l1_pccf",
                parentId = "ft_adm_js",
                level = 3,
                wing = "APEX",
                cadreClass = "CLASS_1",
                titleGu = "PCCF & HoFF — અગ્ર મુખ્ય વન સંરક્ષક",
                titleEn = "PCCF & HoFF — Head of Forest Force",
                officeGu = "સમગ્ર ગુજરાત રાજ્ય • અરણ્ય ભવન",
                officeEn = "Entire Gujarat State • Aranya Bhavan",
                addressGu = "અરણ્ય ભવન, સેક્ટર 10-A, ગાંધીનગર",
                addressEn = "Aranya Bhavan, Sector 10-A, Gandhinagar",
                sortOrder = 1,
                isDefaultSeed = true
            ),

            // ── Wing 1: WILDLIFE (વાઇલ્ડલાઇફ — Expanded & Highlighted for Khodiyar Round) ──
            ForestTreeNodeEntity(
                id = "ft_l1_cwlw",
                parentId = "ft_l1_pccf",
                level = 4,
                wing = "WILDLIFE",
                cadreClass = "CLASS_1",
                titleGu = "PCCF — અગ્ર મુખ્ય વન સંરક્ષક (વાઇલ્ડલાઇફ)",
                titleEn = "PCCF — Wildlife (CWLW)",
                officeGu = "રાજ્ય કક્ષાની વિશિષ્ટ પાંખ • ગાંધીનગર",
                officeEn = "State Specialized Wing • Gandhinagar",
                addressGu = "અરણ્ય ભવન, સેક્ટર 10-A, ગાંધીનગર",
                addressEn = "Aranya Bhavan, Sector 10-A, Gandhinagar",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_wl_apccf",
                parentId = "ft_l1_cwlw",
                level = 5,
                wing = "WILDLIFE",
                cadreClass = "CLASS_1",
                titleGu = "APCCF — અધિક અગ્ર મુખ્ય વન સંરક્ષક",
                titleEn = "APCCF — Additional Principal CCF",
                officeGu = "રાજ્ય કક્ષા • અરણ્ય ભવન, ગાંધીનગર",
                officeEn = "State Level • Aranya Bhavan, Gandhinagar",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l2_ccf",
                parentId = "ft_wl_apccf",
                level = 6,
                wing = "WILDLIFE",
                cadreClass = "CLASS_1",
                titleGu = "CCF — મુખ્ય વન સંરક્ષક",
                titleEn = "CCF — Chief Conservator of Forests",
                officeGu = "વર્તુળ • વાઇલ્ડલાઇફ સર્કલ, જૂનાગઢ",
                officeEn = "Wildlife Circle, Junagadh",
                addressGu = "સરદાર બાગ, જૂનાગઢ",
                addressEn = "Sardar Baug, Junagadh",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_wl_cf",
                parentId = "ft_l2_ccf",
                level = 7,
                wing = "WILDLIFE",
                cadreClass = "CLASS_1",
                titleGu = "CF — વન સંરક્ષક",
                titleEn = "CF — Conservator of Forests",
                officeGu = "વર્તુળ (Circle) • જૂનાગઢ",
                officeEn = "Circle • Junagadh",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l3_dcf",
                parentId = "ft_wl_cf",
                level = 8,
                wing = "WILDLIFE",
                cadreClass = "CLASS_1",
                titleGu = "DCF / DFO — નાયબ વન સંરક્ષક",
                titleEn = "DCF / DFO — Deputy Conservator",
                officeGu = "વિભાગ • ગિરનાર વાઇલ્ડલાઇફ ડિવિઝન",
                officeEn = "Girnar Wildlife Division, Junagadh",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l3_acf",
                parentId = "ft_l3_dcf",
                level = 9,
                wing = "WILDLIFE",
                cadreClass = "CLASS_2",
                titleGu = "ACF — મદદનીશ વન સંરક્ષક",
                titleEn = "ACF — Assistant Conservator",
                officeGu = "પેટા-વિભાગ • જૂનાગઢ",
                officeEn = "Sub-Division • Junagadh",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l4_rfo",
                parentId = "ft_l3_acf",
                level = 10,
                wing = "WILDLIFE",
                cadreClass = "CLASS_2",
                titleGu = "RFO — પરિક્ષેત્ર વન અધિકારી",
                titleEn = "RFO — Range Forest Officer",
                officeGu = "રેન્જ • ડુંગર દક્ષિણ રેન્જ, જૂનાગઢ",
                officeEn = "Dungar South Range, Junagadh",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l5_forester",
                parentId = "ft_l4_rfo",
                level = 11,
                wing = "WILDLIFE",
                cadreClass = "CLASS_3",
                titleGu = "વનપાલ (Forester)",
                titleEn = "Forester",
                officeGu = "રાઉન્ડ • ખોડિયાર રાઉન્ડ",
                officeEn = "Khodiyar Round, Girnar Sanctuary",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            // ALL DIRECT SIBLINGS under વનપાલ (ZERO nesting under વનરક્ષક)
            ForestTreeNodeEntity(
                id = "ft_l6_dubdi",
                parentId = "ft_l5_forester",
                level = 12,
                wing = "WILDLIFE",
                cadreClass = "CLASS_3",
                titleGu = "વનરક્ષક (Beat Guard)",
                titleEn = "Beat Guard / Forest Guard",
                officeGu = "દુબડી બીટ",
                officeEn = "Dubdi Beat",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l6_samudri",
                parentId = "ft_l5_forester",
                level = 12,
                wing = "WILDLIFE",
                cadreClass = "CLASS_3",
                titleGu = "વનરક્ષક (Beat Guard)",
                titleEn = "Beat Guard / Forest Guard",
                officeGu = "સામુદ્રી બીટ",
                officeEn = "Samudri Beat",
                sortOrder = 2,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l6_vichhuda",
                parentId = "ft_l5_forester",
                level = 12,
                wing = "WILDLIFE",
                cadreClass = "CLASS_3",
                titleGu = "વનરક્ષક (Beat Guard)",
                titleEn = "Beat Guard / Forest Guard",
                officeGu = "વિછૂડા બીટ",
                officeEn = "Vichhuda Beat",
                sortOrder = 3,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l6_naka",
                parentId = "ft_l5_forester",
                level = 12,
                wing = "WILDLIFE",
                cadreClass = "CLASS_3",
                titleGu = "વનરક્ષક (Beat Guard)",
                titleEn = "Beat Guard / Forest Guard",
                officeGu = "નાકા પોસ્ટ",
                officeEn = "Naka Post",
                sortOrder = 4,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l7_trackers",
                parentId = "ft_l5_forester",
                level = 12,
                wing = "WILDLIFE",
                cadreClass = "CLASS_4",
                titleGu = "ટ્રેકર (Tracker)",
                titleEn = "Tracker",
                officeGu = "ખોડિયાર રાઉન્ડ",
                officeEn = "Khodiyar Round",
                sortOrder = 5,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l7_shramyogi",
                parentId = "ft_l5_forester",
                level = 12,
                wing = "WILDLIFE",
                cadreClass = "CLASS_4",
                titleGu = "શ્રમયોગી",
                titleEn = "Shramyogi",
                officeGu = "ખોડિયાર રાઉન્ડ",
                officeEn = "Khodiyar Round",
                sortOrder = 6,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_l7_labourers",
                parentId = "ft_l5_forester",
                level = 12,
                wing = "WILDLIFE",
                cadreClass = "CLASS_4",
                titleGu = "લેબર",
                titleEn = "Labour",
                officeGu = "ખોડિયાર રાઉન્ડ",
                officeEn = "Khodiyar Round",
                sortOrder = 7,
                isDefaultSeed = true
            ),

            // ── Wing 2: NORMAL (નોર્મલ — Collapsed by default) ──
            ForestTreeNodeEntity(
                id = "ft_w_normal_apccf",
                parentId = "ft_l1_pccf",
                level = 4,
                wing = "NORMAL",
                cadreClass = "CLASS_1",
                titleGu = "PCCF / APCCF (નોર્મલ)",
                titleEn = "PCCF / APCCF (Normal)",
                officeGu = "રાજ્ય કક્ષા • ગાંધીનગર",
                officeEn = "State Level • Gandhinagar",
                sortOrder = 2,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_normal_ccf",
                parentId = "ft_w_normal_apccf",
                level = 6,
                wing = "NORMAL",
                cadreClass = "CLASS_1",
                titleGu = "CCF / CF — મુખ્ય વન સંરક્ષક",
                titleEn = "CCF / CF — Conservator of Forests",
                officeGu = "નોર્મલ વર્તુળ",
                officeEn = "Normal Circle",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_normal_dcf",
                parentId = "ft_w_normal_ccf",
                level = 8,
                wing = "NORMAL",
                cadreClass = "CLASS_1",
                titleGu = "DCF / DFO — નાયબ વન સંરક્ષક",
                titleEn = "DCF / DFO — Deputy Conservator",
                officeGu = "નોર્મલ વિભાગ",
                officeEn = "Normal Division",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_normal_acf",
                parentId = "ft_w_normal_dcf",
                level = 9,
                wing = "NORMAL",
                cadreClass = "CLASS_2",
                titleGu = "ACF — મદદનીશ વન સંરક્ષક",
                titleEn = "ACF — Assistant Conservator",
                officeGu = "નોર્મલ પેટા-વિભાગ",
                officeEn = "Normal Sub-Division",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_normal_rfo",
                parentId = "ft_w_normal_acf",
                level = 10,
                wing = "NORMAL",
                cadreClass = "CLASS_2",
                titleGu = "RFO — પરિક્ષેત્ર વન અધિકારી",
                titleEn = "RFO — Range Forest Officer",
                officeGu = "નોર્મલ રેન્જ",
                officeEn = "Normal Range",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_normal_forester",
                parentId = "ft_w_normal_rfo",
                level = 11,
                wing = "NORMAL",
                cadreClass = "CLASS_3",
                titleGu = "વનપાલ (Forester)",
                titleEn = "Forester",
                officeGu = "નોર્મલ રાઉન્ડ",
                officeEn = "Normal Round",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_normal_guard",
                parentId = "ft_w_normal_forester",
                level = 12,
                wing = "NORMAL",
                cadreClass = "CLASS_3",
                titleGu = "વનરક્ષક (Beat Guard)",
                titleEn = "Beat Guard",
                officeGu = "નોર્મલ બીટ",
                officeEn = "Normal Beat",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_normal_field",
                parentId = "ft_w_normal_forester",
                level = 12,
                wing = "NORMAL",
                cadreClass = "CLASS_4",
                titleGu = "ટ્રેકર / શ્રમયોગી / લેબર",
                titleEn = "Tracker / Shramyogi / Labour",
                officeGu = "નોર્મલ રાઉન્ડ",
                officeEn = "Normal Round",
                sortOrder = 2,
                isDefaultSeed = true
            ),

            // ── Wing 3: EXTENSION (વિસ્તરણ — Collapsed by default) ──
            ForestTreeNodeEntity(
                id = "ft_w_ext_apccf",
                parentId = "ft_l1_pccf",
                level = 4,
                wing = "EXTENSION",
                cadreClass = "CLASS_1",
                titleGu = "PCCF / APCCF (વિસ્તરણ)",
                titleEn = "PCCF / APCCF (Extension)",
                officeGu = "વિસ્તરણ, ગાંધીનગર",
                officeEn = "Extension, Gandhinagar",
                sortOrder = 3,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_ext_ccf",
                parentId = "ft_w_ext_apccf",
                level = 6,
                wing = "EXTENSION",
                cadreClass = "CLASS_1",
                titleGu = "CCF / CF — મુખ્ય વન સંરક્ષક",
                titleEn = "CCF / CF — Conservator of Forests",
                officeGu = "વિસ્તરણ વર્તુળ",
                officeEn = "Extension Circle",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_ext_dcf",
                parentId = "ft_w_ext_ccf",
                level = 8,
                wing = "EXTENSION",
                cadreClass = "CLASS_1",
                titleGu = "DCF / DFO — નાયબ વન સંરક્ષક",
                titleEn = "DCF / DFO — Deputy Conservator",
                officeGu = "વિસ્તરણ વિભાગ",
                officeEn = "Extension Division",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_ext_rfo",
                parentId = "ft_w_ext_dcf",
                level = 10,
                wing = "EXTENSION",
                cadreClass = "CLASS_2",
                titleGu = "RFO — પરિક્ષેત્ર વન અધિકારી",
                titleEn = "RFO — Range Forest Officer",
                officeGu = "વિસ્તરણ રેન્જ",
                officeEn = "Extension Range",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_ext_forester",
                parentId = "ft_w_ext_rfo",
                level = 11,
                wing = "EXTENSION",
                cadreClass = "CLASS_3",
                titleGu = "વનપાલ (Forester)",
                titleEn = "Forester",
                officeGu = "વિસ્તરણ રાઉન્ડ",
                officeEn = "Extension Round",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_ext_guard",
                parentId = "ft_w_ext_forester",
                level = 12,
                wing = "EXTENSION",
                cadreClass = "CLASS_3",
                titleGu = "વનરક્ષક (Beat Guard)",
                titleEn = "Beat Guard",
                officeGu = "નર્સરી અને વિસ્તરણ બીટ",
                officeEn = "Nursery & Extension Beat",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_ext_field",
                parentId = "ft_w_ext_forester",
                level = 12,
                wing = "EXTENSION",
                cadreClass = "CLASS_4",
                titleGu = "શ્રમયોગી / લેબર",
                titleEn = "Shramyogi / Labour",
                officeGu = "વિસ્તરણ રાઉન્ડ",
                officeEn = "Extension Round",
                sortOrder = 2,
                isDefaultSeed = true
            ),

            // ── Wing 4: RESEARCH (સંશોધન — Collapsed by default) ──
            ForestTreeNodeEntity(
                id = "ft_w_res_apccf",
                parentId = "ft_l1_pccf",
                level = 4,
                wing = "RESEARCH",
                cadreClass = "CLASS_1",
                titleGu = "PCCF / APCCF (સંશોધન)",
                titleEn = "PCCF / APCCF (Research)",
                officeGu = "સંશોધન અને તાલીમ, ગાંધીનગર",
                officeEn = "Research & Training, Gandhinagar",
                sortOrder = 4,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_res_ccf",
                parentId = "ft_w_res_apccf",
                level = 6,
                wing = "RESEARCH",
                cadreClass = "CLASS_1",
                titleGu = "CCF / ડાયરેક્ટર",
                titleEn = "CCF / Director",
                officeGu = "ગુજરાત વન સંશોધન સંસ્થા",
                officeEn = "Forest Research Institute",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_res_dcf",
                parentId = "ft_w_res_ccf",
                level = 8,
                wing = "RESEARCH",
                cadreClass = "CLASS_1",
                titleGu = "DCF / DFO — નાયબ વન સંરક્ષક",
                titleEn = "DCF / DFO — Deputy Conservator",
                officeGu = "સંશોધન વિભાગ",
                officeEn = "Research Division",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_res_rfo",
                parentId = "ft_w_res_dcf",
                level = 10,
                wing = "RESEARCH",
                cadreClass = "CLASS_2",
                titleGu = "RFO — પરિક્ષેત્ર વન અધિકારી",
                titleEn = "RFO — Range Forest Officer",
                officeGu = "સંશોધન રેન્જ",
                officeEn = "Research Range",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_res_forester",
                parentId = "ft_w_res_rfo",
                level = 11,
                wing = "RESEARCH",
                cadreClass = "CLASS_3",
                titleGu = "વનપાલ (Forester)",
                titleEn = "Forester",
                officeGu = "સંશોધન એકમ",
                officeEn = "Research Unit",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            ForestTreeNodeEntity(
                id = "ft_w_res_guard",
                parentId = "ft_w_res_forester",
                level = 12,
                wing = "RESEARCH",
                cadreClass = "CLASS_3",
                titleGu = "વનરક્ષક / લેબ સ્ટાફ",
                titleEn = "Beat Guard / Lab Staff",
                officeGu = "લેબ અને ફિલ્ડ સ્ટેશન",
                officeEn = "Lab & Field Station",
                sortOrder = 1,
                isDefaultSeed = true
            )
        )
    }
}
