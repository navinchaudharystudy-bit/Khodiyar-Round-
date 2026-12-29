package com.example.data.repository

import android.content.Context
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.local.HierarchyNodeEntity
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
 * Offline-first repository for the official 4-tier Gujarat Forest & Environment Department Hierarchy
 * (Levels 0..7 in Room/Firestore). Persists immediately in Room SQLite and syncs live via
 * Firestore `hierarchy` snapshots. No fabricated phone/email values are prefilled.
 */
class HierarchyRepository(private val context: Context) {

    private val dbRoom = KhodiyarDatabase.getInstance(context)
    private val hierarchyDao = dbRoom.hierarchyDao()
    private val forestDao = dbRoom.forestDao()
    private val gpsDao = dbRoom.staffGpsDao()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var listenerReg: ListenerRegistration? = null

    val allNodes: Flow<List<HierarchyNodeEntity>> = hierarchyDao.observeAllNodes()
    val allGpsStatuses: Flow<List<StaffGpsStatusEntity>> = gpsDao.observeAllStatuses()

    fun observeEmployees(ownerUid: String): Flow<List<EmployeeEntity>> =
        forestDao.observeEmployees(ownerUid)

    fun observeAttendance(ownerUid: String): Flow<List<AttendanceEntity>> =
        forestDao.observeAttendance(ownerUid)

    suspend fun ensureDefaultSeeded() = withContext(Dispatchers.IO) {
        val seed = defaultOfficialSeedNodes()
        val existingNodes = hierarchyDao.getAllNodesOnce()
        if (existingNodes.isEmpty()) {
            hierarchyDao.upsertNodes(seed)
            return@withContext
        }
        val existingById = existingNodes.associateBy { it.id }
        val toUpsert = mutableListOf<HierarchyNodeEntity>()
        seed.forEach { seedNode ->
            val current = existingById[seedNode.id]
            if (current == null) {
                // Insert any newly added official posts without touching existing user records
                toUpsert.add(seedNode)
            } else if (current.isDefaultSeed) {
                // Non-destructively enrich official descriptions on default seed nodes only,
                // preserving all user-entered officer names, mobiles, emails & charge status.
                val needsEnrich = current.levelTitle != seedNode.levelTitle ||
                    current.positionTitle != seedNode.positionTitle ||
                    (current.reportsToId.isBlank() && seedNode.reportsToId.isNotBlank())
                if (needsEnrich) {
                    toUpsert.add(
                        current.copy(
                            levelTitle = seedNode.levelTitle,
                            positionTitle = seedNode.positionTitle,
                            areaOrOffice = current.areaOrOffice.ifBlank { seedNode.areaOrOffice },
                            officeAddress = current.officeAddress.ifBlank { seedNode.officeAddress },
                            reportsToId = current.reportsToId.ifBlank { seedNode.reportsToId },
                            sortOrder = seedNode.sortOrder
                        )
                    )
                }
            }
        }
        if (toUpsert.isNotEmpty()) {
            hierarchyDao.upsertNodes(toUpsert)
        }
    }

    fun startRealtimeSync() {
        stopRealtimeSync()
        val fs = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        listenerReg = fs.collection(ForestSharedCollections.HIERARCHY)
            .addSnapshotListener { snap, _ ->
                val docs = snap?.documents ?: return@addSnapshotListener
                if (docs.isEmpty()) return@addSnapshotListener
                val mapped = docs.mapNotNull(::mapDocToEntity)
                if (mapped.isNotEmpty()) {
                    repoScope.launch {
                        hierarchyDao.upsertNodes(mapped)
                    }
                }
            }
    }

    fun stopRealtimeSync() {
        listenerReg?.remove()
        listenerReg = null
    }

    suspend fun saveNode(node: HierarchyNodeEntity, ownerUid: String): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeId(node.id)
        val now = System.currentTimeMillis()
        val clampedLevel = node.level.coerceIn(0, 7)
        val localNode = node.copy(
            id = safeId,
            ownerUid = node.ownerUid.ifBlank { ownerUid },
            level = clampedLevel,
            levelTitle = levelLabelFor(clampedLevel),
            syncStatus = "PENDING",
            updatedAtMillis = now
        )
        hierarchyDao.upsertNode(localNode)

        val writeRes = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = FirebaseSafeAccess.firestoreOrNull(context),
            collection = ForestSharedCollections.HIERARCHY,
            docId = safeId,
            rawData = mapOf(
                "level" to localNode.level,
                "levelTitle" to localNode.levelTitle,
                "positionTitle" to localNode.positionTitle,
                "officerName" to localNode.officerName,
                "areaOrOffice" to localNode.areaOrOffice,
                "officeAddress" to localNode.officeAddress,
                "mobileNumber" to localNode.mobileNumber,
                "email" to localNode.email,
                "reportsToId" to localNode.reportsToId,
                "chargeStatus" to localNode.chargeStatus,
                "beatFilterTag" to localNode.beatFilterTag,
                "linkedEmployeeId" to localNode.linkedEmployeeId,
                "sortOrder" to localNode.sortOrder,
                "isDefaultSeed" to localNode.isDefaultSeed,
                "updatedAtMillis" to now
            ),
            isCreate = false,
            moduleLabel = "પદાનુક્રમ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        if (writeRes.isSuccess) {
            hierarchyDao.updateNodeSyncStatus(safeId, "SYNCED")
        }
        writeRes
    }

    suspend fun deleteNode(nodeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeId(nodeId)
        hierarchyDao.deleteNodeById(safeId)
        val fs = FirebaseSafeAccess.firestoreOrNull(context) ?: return@withContext Result.success(Unit)
        runCatching {
            fs.collection(ForestSharedCollections.HIERARCHY)
                .document(safeId)
                .delete()
                .await()
        }.map { }
    }

    private fun mapDocToEntity(doc: DocumentSnapshot): HierarchyNodeEntity? {
        val title = doc.getString("positionTitle")?.takeIf { it.isNotBlank() } ?: return null
        val lvl = (doc.getLong("level") ?: 5L).toInt().coerceIn(0, 7)
        return HierarchyNodeEntity(
            id = doc.id,
            ownerUid = doc.getString("ownerUid").orEmpty(),
            level = lvl,
            levelTitle = doc.getString("levelTitle").orEmpty().ifBlank { levelLabelFor(lvl) },
            positionTitle = title,
            officerName = doc.getString("officerName").orEmpty(),
            areaOrOffice = doc.getString("areaOrOffice").orEmpty(),
            officeAddress = doc.getString("officeAddress").orEmpty(),
            mobileNumber = doc.getString("mobileNumber").orEmpty(),
            email = doc.getString("email").orEmpty(),
            reportsToId = doc.getString("reportsToId").orEmpty(),
            chargeStatus = doc.getString("chargeStatus").orEmpty().ifBlank { "PERMANENT" },
            beatFilterTag = doc.getString("beatFilterTag").orEmpty().ifBlank { defaultFilterTagForLevel(lvl) },
            linkedEmployeeId = doc.getString("linkedEmployeeId").orEmpty(),
            sortOrder = (doc.getLong("sortOrder") ?: 0L).toInt(),
            isDefaultSeed = doc.getBoolean("isDefaultSeed") ?: false,
            syncStatus = "SYNCED",
            updatedAtMillis = doc.getLong("updatedAtMillis") ?: System.currentTimeMillis()
        )
    }

    companion object {
        const val ADMINISTRATIVE_UNIT_ORDER_GU = "રાજ્ય ➔ વર્તુળ ➔ વિભાગ ➔ પેટા-વિભાગ ➔ રેન્જ ➔ રાઉન્ડ ➔ બીટ"
        const val OFFICE_STAFF_NOTE_GU = "નોંધ: દરેક કચેરીમાં હિસાબી અને વહીવટી કામગીરી માટે ક્લાર્ક, એકાઉન્ટન્ટ અને પટાવાળાનો સ્ટાફ પણ કાર્યરત હોય છે."

        fun sanitizeId(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80).ifBlank { "node_${System.currentTimeMillis()}" }

        fun levelLabelFor(level: Int): String = when (level) {
            0 -> "૧. રાજકીય અને સચિવાલય સ્તર (સચિવાલય, ગાંધીનગર)"
            1 -> "૨. રાજ્ય કક્ષાના વન અધિકારીઓ (અરણ્ય ભવન — IFS)"
            2 -> "૩. પ્રાદેશિક સ્તર — વર્તુળ / સર્કલ (૨ થી ૪ જિલ્લાઓ)"
            3 -> "૩. જિલ્લા સ્તર — વિભાગ અને પેટા-વિભાગ (DCF / ACF)"
            4 -> "૪. ફિલ્ડ સ્તર — રેન્જ કક્ષા (તાલુકા વિસ્તાર — RFO)"
            5 -> "૪. ફિલ્ડ સ્તર — રાઉન્ડ કક્ષા (ખોડિયાર રાઉન્ડ — મુખ્ય કેન્દ્ર)"
            6 -> "૪. ફિલ્ડ સ્તર — બીટ અને નાકા કક્ષા (સૌથી નાનો એકમ)"
            else -> "૪. ફિલ્ડ સ્તર — વોચર / ટ્રેકર / રોજમદાર મજૂર"
        }

        fun defaultFilterTagForLevel(level: Int): String = when (level) {
            in 0..4 -> "HIGHER"
            5 -> "ROUND"
            6 -> "BEAT"
            else -> "SUPPORT"
        }

        /**
         * Official 4-tier Gujarat Forest & Environment Department administrative structure
         * mapped onto Levels 0..7 so all existing Firestore IDs & HRMS auto-links stay intact.
         */
        fun defaultOfficialSeedNodes(): List<HierarchyNodeEntity> = listOf(
            // ── ૧. રાજકીય અને સચિવાલય સ્તર (Political & Secretariat Level) ──
            HierarchyNodeEntity(
                id = "l0_cabinet_minister",
                level = 0,
                levelTitle = levelLabelFor(0),
                positionTitle = "કેબિનેટ મંત્રી (Minister - Forest & Environment)",
                areaOrOffice = "વિભાગના સર્વોચ્ચ રાજકીય વડા • ગાંધીનગર",
                officeAddress = "સ્વર્ણિમ સંકુલ-1, સચિવાલય, ગાંધીનગર",
                beatFilterTag = "HIGHER",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l0_minister_of_state",
                level = 0,
                levelTitle = levelLabelFor(0),
                positionTitle = "રાજ્ય કક્ષાના મંત્રી (Minister of State)",
                areaOrOffice = "કેબિનેટ મંત્રીને કામગીરીમાં સહાયરૂપ • ગાંધીનગર",
                officeAddress = "સ્વર્ણિમ સંકુલ-2, સચિવાલય, ગાંધીનગર",
                reportsToId = "l0_cabinet_minister",
                beatFilterTag = "HIGHER",
                sortOrder = 2,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l0_acs_principal_sec",
                level = 0,
                levelTitle = levelLabelFor(0),
                positionTitle = "અગ્ર સચિવ / અધિક મુખ્ય સચિવ (Principal Secretary / ACS - IAS)",
                areaOrOffice = "સચિવાલય કક્ષાએ વિભાગના વહીવટી વડા",
                officeAddress = "બ્લોક નં. 14, સચિવાલય, ગાંધીનગર",
                reportsToId = "l0_cabinet_minister",
                beatFilterTag = "HIGHER",
                sortOrder = 3,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l0_joint_deputy_sec",
                level = 0,
                levelTitle = levelLabelFor(0),
                positionTitle = "સંયુક્ત / નાયબ સચિવ (Joint / Deputy Secretary)",
                areaOrOffice = "સચિવાલયની વિવિધ શાખાઓનું સંચાલન",
                officeAddress = "બ્લોક નં. 14, સચિવાલય, ગાંધીનગર",
                reportsToId = "l0_acs_principal_sec",
                beatFilterTag = "HIGHER",
                sortOrder = 4,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l0_us_so",
                level = 0,
                levelTitle = levelLabelFor(0),
                positionTitle = "અંડર સેક્રેટરી અને સેક્શન ઓફિસર (Under Secretary & Section Officer)",
                areaOrOffice = "ફાઇલો અને વહીવટી પ્રક્રિયાની દેખરેખ",
                officeAddress = "બ્લોક નં. 14, સચિવાલય, ગાંધીનગર",
                reportsToId = "l0_joint_deputy_sec",
                beatFilterTag = "HIGHER",
                sortOrder = 5,
                isDefaultSeed = true
            ),

            // ── ૨. રાજ્ય કક્ષાના વન અધિકારીઓ (State Level Forest Directorate - અરણ્ય ભવન - IFS) ──
            HierarchyNodeEntity(
                id = "l1_pccf_hoff",
                level = 1,
                levelTitle = levelLabelFor(1),
                positionTitle = "PCCF & HoFF (અગ્ર મુખ્ય વન સંરક્ષક અને હેડ ઓફ ધ ફોરેસ્ટ ફોર્સ)",
                areaOrOffice = "સમગ્ર રાજ્યના વન દળના સર્વોચ્ચ વડા • ગાંધીનગર",
                officeAddress = "અરણ્ય ભવન, સેક્ટર 10-A, ગાંધીનગર",
                reportsToId = "l0_acs_principal_sec",
                beatFilterTag = "HIGHER",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l1_cwlw",
                level = 1,
                levelTitle = levelLabelFor(1),
                positionTitle = "PCCF (અગ્ર મુખ્ય વન સંરક્ષક — વાઇલ્ડલાઇફ / વિસ્તરણ / વિકાસ)",
                areaOrOffice = "વિવિધ પાંખોના વડા (વાઇલ્ડલાઇફ, સામાજિક વનીકરણ, વ્યવસ્થાપન)",
                officeAddress = "અરણ્ય ભવન, સેક્ટર 10-A, ગાંધીનગર",
                reportsToId = "l1_pccf_hoff",
                beatFilterTag = "HIGHER",
                sortOrder = 2,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l1_apccf",
                level = 1,
                levelTitle = levelLabelFor(1),
                positionTitle = "APCCF (અધિક અગ્ર મુખ્ય વન સંરક્ષક)",
                areaOrOffice = "ચોક્કસ વિભાગો અથવા પ્રોજેક્ટ્સના વડા • ગાંધીનગર",
                officeAddress = "અરણ્ય ભવન, સેક્ટર 10-A, ગાંધીનગર",
                reportsToId = "l1_cwlw",
                beatFilterTag = "HIGHER",
                sortOrder = 3,
                isDefaultSeed = true
            ),

            // ── ૩. પ્રાદેશિક અને જિલ્લા સ્તર (Circle & Division Level) ──
            HierarchyNodeEntity(
                id = "l2_ccf_junagadh",
                level = 2,
                levelTitle = levelLabelFor(2),
                positionTitle = "CCF (મુખ્ય વન સંરક્ષક)",
                areaOrOffice = "સર્કલ / વર્તુળ (૨ થી ૪ જિલ્લાઓનો સમૂહ) • જૂનાગઢ",
                officeAddress = "સરદાર બાગ, જૂનાગઢ",
                reportsToId = "l1_apccf",
                beatFilterTag = "HIGHER",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l2_cf_junagadh",
                level = 2,
                levelTitle = levelLabelFor(2),
                positionTitle = "CF (વન સંરક્ષક)",
                areaOrOffice = "સર્કલ કક્ષાના વહીવટમાં મદદરૂપ • જૂનાગઢ",
                officeAddress = "સરદાર બાગ, જૂનાગઢ",
                reportsToId = "l2_ccf_junagadh",
                beatFilterTag = "HIGHER",
                sortOrder = 2,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l3_dcf_junagadh",
                level = 3,
                levelTitle = levelLabelFor(3),
                positionTitle = "DCF / DFO (નાયબ વન સંરક્ષક)",
                areaOrOffice = "જિલ્લા કક્ષાએ (ડિવિઝન) વન વિભાગના મુખ્ય અધિકારી",
                officeAddress = "ગિરનાર વન્યપ્રાણી / જૂનાગઢ વન વિભાગ કચેરી",
                reportsToId = "l2_cf_junagadh",
                beatFilterTag = "HIGHER",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l3_acf_junagadh",
                level = 3,
                levelTitle = levelLabelFor(3),
                positionTitle = "ACF (મદદનીશ વન સંરક્ષક — વર્ગ-૨)",
                areaOrOffice = "સબ-ડિવિઝનના વડા અને DCF ના સહાયક",
                officeAddress = "ગિરનાર વન્યપ્રાણી / જૂનાગઢ ડિવિઝન",
                reportsToId = "l3_dcf_junagadh",
                beatFilterTag = "HIGHER",
                sortOrder = 2,
                isDefaultSeed = true
            ),

            // ── ૪. ફિલ્ડ અને જમીની સ્તર (Field Level - Range to Beat) ──
            HierarchyNodeEntity(
                id = "l4_rfo_dungar_south",
                level = 4,
                levelTitle = levelLabelFor(4),
                positionTitle = "RFO (પરિક્ષેત્ર વન અધિકારી — વર્ગ-૨)",
                areaOrOffice = "રેન્જ (તાલુકા કક્ષાનો વિસ્તાર) • ડુંગર દક્ષિણ રેન્જ, જૂનાગઢ",
                reportsToId = "l3_acf_junagadh",
                beatFilterTag = "HIGHER",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l5_forester_khodiyar",
                level = 5,
                levelTitle = levelLabelFor(5),
                positionTitle = "વનપાલ (Forester / Round Officer — વર્ગ-૩)",
                areaOrOffice = "રાઉન્ડ (૩ થી ૫ બીટનો સમૂહ) • ખોડિયાર રાઉન્ડ",
                reportsToId = "l4_rfo_dungar_south",
                beatFilterTag = "ROUND",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l6_beat_dubdi",
                level = 6,
                levelTitle = levelLabelFor(6),
                positionTitle = "વનરક્ષક (Beat Guard / Forest Guard — વર્ગ-૩)",
                areaOrOffice = "દુબડી બીટ (સૌથી નાનો વહીવટી એકમ)",
                reportsToId = "l5_forester_khodiyar",
                beatFilterTag = "BEAT",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l6_beat_samudri",
                level = 6,
                levelTitle = levelLabelFor(6),
                positionTitle = "વનરક્ષક (Beat Guard / Forest Guard — વર્ગ-૩)",
                areaOrOffice = "સામુદ્રી બીટ (સૌથી નાનો વહીવટી એકમ)",
                reportsToId = "l5_forester_khodiyar",
                beatFilterTag = "BEAT",
                sortOrder = 2,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l6_beat_vichhuda",
                level = 6,
                levelTitle = levelLabelFor(6),
                positionTitle = "વનરક્ષક (Beat Guard / Forest Guard — વર્ગ-૩)",
                areaOrOffice = "વિછૂડા બીટ (સૌથી નાનો વહીવટી એકમ)",
                reportsToId = "l5_forester_khodiyar",
                beatFilterTag = "BEAT",
                sortOrder = 3,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l6_naka_post",
                level = 6,
                levelTitle = levelLabelFor(6),
                positionTitle = "વનરક્ષક / નાકા ઇન્ચાર્જ (વર્ગ-૩)",
                areaOrOffice = "નાકા પોસ્ટ",
                reportsToId = "l5_forester_khodiyar",
                beatFilterTag = "BEAT",
                sortOrder = 4,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l7_tracker_group",
                level = 7,
                levelTitle = levelLabelFor(7),
                positionTitle = "વોચર / ટ્રેકર (Tracker)",
                areaOrOffice = "વન્યજીવ ટ્રેકિંગ અને સુરક્ષા કામગીરી • ખોડિયાર રાઉન્ડ",
                reportsToId = "l5_forester_khodiyar",
                beatFilterTag = "SUPPORT",
                sortOrder = 1,
                isDefaultSeed = true
            ),
            HierarchyNodeEntity(
                id = "l7_labour_group",
                level = 7,
                levelTitle = levelLabelFor(7),
                positionTitle = "રોજમદાર મજૂર (Daily Wagers / Rojamdar)",
                areaOrOffice = "નર્સરી, વૃક્ષારોપણ અને આગ બુઝાવવાની કામગીરી (હંગામી/રોજમદાર)",
                reportsToId = "l5_forester_khodiyar",
                beatFilterTag = "SUPPORT",
                sortOrder = 2,
                isDefaultSeed = true
            )
        )
    }
}
