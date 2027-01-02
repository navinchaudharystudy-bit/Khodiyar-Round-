package com.example.data.vansampark

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.data.local.EmployeeEntity
import com.example.data.model.UserAccessRecord
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Offline-first Firestore repository for વન સંપર્ક (chat_rooms, messages, calls).
 * Media uploads use the existing Storage rules path: `khodiyarroundfieldapp/vault/chat_media/...`.
 */
object VanSamparkRepository {
    private const val TAG = "VanSamparkRepo"
    private const val COLLECTION_ROOMS = "chat_rooms"
    private const val SUB_MESSAGES = "messages"
    private const val COLLECTION_CALLS = "calls"
    private const val COLLECTION_USERS = "users"
    private const val STORAGE_PREFIX = "khodiyarroundfieldapp/vault/chat_media"
    private const val PREFS_CACHE = "khodiyar_van_sampark_cache"
    private const val KEY_ROOMS = "cached_rooms_v1"
    private const val KEY_MSG_PREFIX = "cached_msgs_v1_"

    fun loadCachedRooms(context: Context): List<ChatRoom> {
        val raw = context.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
            .getString(KEY_ROOMS, null) ?: return defaultSeedRooms()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<ChatRoom>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val members = mutableListOf<String>()
                o.optJSONArray("members")?.let { ma ->
                    for (j in 0 until ma.length()) ma.optString(j).takeIf { it.isNotBlank() }?.let(members::add)
                }
                val memberNames = mutableMapOf<String, String>()
                o.optJSONObject("memberNames")?.let { mn ->
                    val keys = mn.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        memberNames[k] = mn.optString(k)
                    }
                }
                val unread = mutableMapOf<String, Int>()
                o.optJSONObject("unreadCounts")?.let { uc ->
                    val keys = uc.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        unread[k] = uc.optInt(k, 0)
                    }
                }
                list.add(
                    ChatRoom(
                        id = o.optString("id"),
                        type = o.optString("type", ChatRoom.TYPE_DIRECT),
                        name = o.optString("name"),
                        iconEmoji = o.optString("iconEmoji", "🌲"),
                        members = members,
                        memberNames = memberNames,
                        createdBy = o.optString("createdBy"),
                        lastMessage = o.optString("lastMessage"),
                        lastMessageTimeMillis = o.optLong("lastMessageTimeMillis", 0L),
                        unreadCounts = unread
                    )
                )
            }
            if (list.none { it.id == VAN_SAMPARK_OFFICIAL_GROUP_ID }) {
                defaultSeedRooms() + list
            } else {
                list.sortedByDescending { it.lastMessageTimeMillis }
            }
        }.getOrElse { defaultSeedRooms() }
    }

    private fun saveCachedRooms(context: Context, rooms: List<ChatRoom>) {
        runCatching {
            val arr = JSONArray()
            rooms.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("id", r.id)
                        .put("type", r.type)
                        .put("name", r.name)
                        .put("iconEmoji", r.iconEmoji)
                        .put("members", JSONArray(r.members))
                        .put("memberNames", JSONObject(r.memberNames))
                        .put("createdBy", r.createdBy)
                        .put("lastMessage", r.lastMessage)
                        .put("lastMessageTimeMillis", r.lastMessageTimeMillis)
                        .put("unreadCounts", JSONObject(r.unreadCounts))
                )
            }
            context.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ROOMS, arr.toString())
                .apply()
        }
    }

    fun loadCachedMessages(context: Context, roomId: String): List<ChatMessage> {
        if (roomId.isBlank()) return emptyList()
        val raw = context.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
            .getString(KEY_MSG_PREFIX + roomId, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<ChatMessage>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val readBy = mutableListOf<String>()
                o.optJSONArray("readBy")?.let { ra ->
                    for (j in 0 until ra.length()) ra.optString(j).takeIf { it.isNotBlank() }?.let(readBy::add)
                }
                list.add(
                    ChatMessage(
                        id = o.optString("id"),
                        roomId = roomId,
                        senderId = o.optString("senderId"),
                        senderName = o.optString("senderName"),
                        text = o.optString("text"),
                        type = o.optString("type", ChatMessage.TYPE_TEXT),
                        mediaUrl = o.optString("mediaUrl"),
                        fileName = o.optString("fileName"),
                        latitude = o.optDouble("latitude", 0.0),
                        longitude = o.optDouble("longitude", 0.0),
                        voiceDurationSec = o.optInt("voiceDurationSec", 0),
                        createdAtMillis = o.optLong("createdAtMillis", 0L),
                        readBy = readBy
                    )
                )
            }
            list.sortedBy { it.createdAtMillis }
        }.getOrElse { emptyList() }
    }

    private fun saveCachedMessages(context: Context, roomId: String, messages: List<ChatMessage>) {
        if (roomId.isBlank()) return
        runCatching {
            val arr = JSONArray()
            messages.takeLast(150).forEach { m ->
                arr.put(
                    JSONObject()
                        .put("id", m.id)
                        .put("senderId", m.senderId)
                        .put("senderName", m.senderName)
                        .put("text", m.text)
                        .put("type", m.type)
                        .put("mediaUrl", m.mediaUrl)
                        .put("fileName", m.fileName)
                        .put("latitude", m.latitude)
                        .put("longitude", m.longitude)
                        .put("voiceDurationSec", m.voiceDurationSec)
                        .put("createdAtMillis", m.createdAtMillis)
                        .put("readBy", JSONArray(m.readBy))
                )
            }
            context.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_MSG_PREFIX + roomId, arr.toString())
                .apply()
        }
    }

    private fun upsertCachedRoom(context: Context, room: ChatRoom) {
        val current = loadCachedRooms(context).toMutableList()
        val idx = current.indexOfFirst { it.id == room.id }
        if (idx >= 0) {
            current[idx] = room
        } else {
            current.add(room)
        }
        saveCachedRooms(context, current.sortedByDescending { it.lastMessageTimeMillis })
    }

    private fun defaultSeedRooms(): List<ChatRoom> = listOf(
        ChatRoom(
            id = VAN_SAMPARK_OFFICIAL_GROUP_ID,
            type = ChatRoom.TYPE_GROUP,
            name = VAN_SAMPARK_OFFICIAL_GROUP_NAME,
            iconEmoji = "🦁",
            lastMessage = "ખોડિયાર રાઉન્ડ સત્તાવાર સંપર્ક ગ્રુપમાં આપનું સ્વાગત છે.",
            lastMessageTimeMillis = 0L
        )
    )

    suspend fun ensureOfficialGroupExists(context: Context, uid: String, displayName: String) {
        if (uid.isBlank()) return
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return
        if (authUid != uid) return
        runCatching {
            val ref = db.collection(COLLECTION_ROOMS).document(VAN_SAMPARK_OFFICIAL_GROUP_ID)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = hashMapOf<String, Any>(
                    "type" to ChatRoom.TYPE_GROUP,
                    "name" to VAN_SAMPARK_OFFICIAL_GROUP_NAME,
                    "iconEmoji" to "🦁",
                    "members" to listOf(uid),
                    "memberNames" to mapOf(uid to displayName.ifBlank { "વન સ્ટાફ" }),
                    "createdBy" to uid,
                    "lastMessage" to "ખોડિયાર રાઉન્ડ સત્તાવાર સંપર્ક ગ્રુપ શરૂ થયું.",
                    "lastMessageTimeMillis" to System.currentTimeMillis(),
                    "unreadCounts" to mapOf(uid to 0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload, SetOptions.merge()).await()
            } else {
                val members = (snap.get("members") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                if (uid !in members) {
                    ref.set(
                        mapOf(
                            "members" to FieldValue.arrayUnion(uid),
                            "memberNames" to mapOf(uid to displayName.ifBlank { "વન સ્ટાફ" })
                        ),
                        SetOptions.merge()
                    ).await()
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "ensureOfficialGroupExists skipped: ${err.message}")
        }
    }

    fun observeRooms(context: Context, currentUid: String): Flow<List<ChatRoom>> = callbackFlow {
        val cached = loadCachedRooms(context)
        trySend(cached)

        val db = FirebaseSafeAccess.firestoreOrNull(context)
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid
        if (db == null || authUid.isNullOrBlank()) {
            awaitClose { }
            return@callbackFlow
        }

        val reg: ListenerRegistration = db.collection(COLLECTION_ROOMS)
            .whereArrayContains("members", authUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeRooms error: ${error.message}")
                    return@addSnapshotListener
                }
                val parsed = snapshot?.documents?.mapNotNull { doc -> parseRoom(doc) }.orEmpty()
                val merged = if (parsed.none { it.id == VAN_SAMPARK_OFFICIAL_GROUP_ID }) {
                    (defaultSeedRooms() + parsed)
                } else {
                    parsed
                }.sortedByDescending { it.lastMessageTimeMillis }
                saveCachedRooms(context, merged)
                trySend(merged)
            }

        awaitClose { reg.remove() }
    }

    fun observeTotalUnread(context: Context, currentUid: String): Flow<Int> = callbackFlow {
        trySend(0)
        val db = FirebaseSafeAccess.firestoreOrNull(context)
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid
        if (db == null || authUid.isNullOrBlank()) {
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection(COLLECTION_ROOMS)
            .whereArrayContains("members", authUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val total = snapshot?.documents?.sumOf { doc ->
                    parseRoom(doc)?.unreadFor(currentUid) ?: 0
                } ?: 0
                trySend(total)
            }
        awaitClose { reg.remove() }
    }

    fun observeMessages(context: Context, roomId: String): Flow<List<ChatMessage>> = callbackFlow {
        val cached = loadCachedMessages(context, roomId)
        trySend(cached)
        val db = FirebaseSafeAccess.firestoreOrNull(context)
        if (db == null || roomId.isBlank() || FirebaseSafeAccess.authOrNull(context)?.currentUser == null) {
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection(COLLECTION_ROOMS)
            .document(roomId)
            .collection(SUB_MESSAGES)
            .orderBy("createdAtMillis", Query.Direction.ASCENDING)
            .limitToLast(150)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeMessages error: ${error.message}")
                    return@addSnapshotListener
                }
                val msgs = snapshot?.documents?.mapNotNull { parseMessage(roomId, it) }.orEmpty()
                if (msgs.isNotEmpty() || snapshot?.metadata?.isFromCache == false) {
                    saveCachedMessages(context, roomId, msgs)
                    trySend(msgs)
                }
            }
        awaitClose { reg.remove() }
    }

    private fun normalizeStaffName(raw: String): String =
        raw.lowercase().replace(Regex("[.\\s,_\\-/()]+"), "").trim()

    private fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else ""
    }

    private fun mergeTwoStaff(base: VanSamparkStaff, incoming: VanSamparkStaff): VanSamparkStaff {
        val baseIsSynthetic = base.uid.startsWith("emp_")
        val incomingIsSynthetic = incoming.uid.startsWith("emp_")
        val chosenUid = when {
            !baseIsSynthetic -> base.uid
            !incomingIsSynthetic -> incoming.uid
            else -> base.uid
        }
        val chosenName = when {
            base.displayName.isBlank() || base.displayName == "વન સ્ટાફ" -> incoming.displayName.ifBlank { base.displayName }
            incoming.displayName.length > base.displayName.length && !base.displayName.contains(".") -> base.displayName
            else -> base.displayName
        }
        val chosenRank = when {
            base.rank.isNotBlank() && base.rank != "વન સ્ટાફ" -> base.rank
            incoming.rank.isNotBlank() && incoming.rank != "વન સ્ટાફ" -> incoming.rank
            else -> base.rank.ifBlank { incoming.rank }.ifBlank { "વન સ્ટાફ" }
        }
        val chosenBeat = when {
            base.beat.isNotBlank() && base.beat != "ખોડિયાર રાઉન્ડ" -> base.beat
            incoming.beat.isNotBlank() && incoming.beat != "ખોડિયાર રાઉન્ડ" -> incoming.beat
            else -> base.beat.ifBlank { incoming.beat }.ifBlank { "ખોડિયાર રાઉન્ડ" }
        }
        return VanSamparkStaff(
            uid = chosenUid,
            displayName = chosenName,
            rank = chosenRank,
            beat = chosenBeat,
            phone = base.phone.ifBlank { incoming.phone },
            email = base.email.ifBlank { incoming.email },
            lastSeenMillis = maxOf(base.lastSeenMillis, incoming.lastSeenMillis),
            isOnline = base.isOnline || incoming.isOnline
        )
    }

    fun mergeStaffDirectory(
        firestoreUsers: List<VanSamparkStaff>,
        accessUsers: List<UserAccessRecord>,
        employees: List<EmployeeEntity>,
        currentUid: String
    ): List<VanSamparkStaff> {
        val candidates = mutableListOf<VanSamparkStaff>()
        firestoreUsers.forEach { s ->
            if (s.uid.isNotBlank() && s.uid != currentUid && s.displayName.isNotBlank()) {
                candidates.add(s)
            }
        }
        accessUsers.forEach { u ->
            if (u.uid.isNotBlank() && u.uid != currentUid && !u.isRemovedOrBlocked) {
                candidates.add(
                    VanSamparkStaff(
                        uid = u.uid,
                        displayName = u.displayName.ifBlank { "વન સ્ટાફ" },
                        rank = u.designation.ifBlank { u.accessLevel.shortLabel },
                        beat = u.assignedBeat.ifBlank { "ખોડિયાર રાઉન્ડ" },
                        phone = u.mobileNumber,
                        email = u.email,
                        lastSeenMillis = u.lastLoginAtMillis,
                        isOnline = (System.currentTimeMillis() - u.lastLoginAtMillis) < 5 * 60_000L
                    )
                )
            }
        }
        employees.filter { it.status != "INACTIVE" }.forEach { emp ->
            if (emp.name.isNotBlank()) {
                candidates.add(
                    VanSamparkStaff(
                        uid = "emp_${emp.id}",
                        displayName = emp.name.trim(),
                        rank = emp.effectiveDesignation(),
                        beat = emp.assignedBeat.ifBlank { emp.postOrBeat.ifBlank { "ખોડિયાર રાઉન્ડ" } },
                        phone = emp.mobileNumber,
                        lastSeenMillis = emp.updatedAtMillis
                    )
                )
            }
        }

        // Deduplicate by UID, normalized name (ignores dots/spaces/case), or 10-digit phone
        val merged = mutableListOf<VanSamparkStaff>()
        candidates.forEach { item ->
            val normName = normalizeStaffName(item.displayName)
            val normPhone = normalizePhone(item.phone)
            val matchIdx = merged.indexOfFirst { existing ->
                existing.uid == item.uid ||
                    (normName.isNotBlank() && normalizeStaffName(existing.displayName) == normName) ||
                    (normPhone.isNotBlank() && normalizePhone(existing.phone) == normPhone)
            }
            if (matchIdx >= 0) {
                merged[matchIdx] = mergeTwoStaff(merged[matchIdx], item)
            } else {
                merged.add(item)
            }
        }
        return merged.sortedWith(
            compareByDescending<VanSamparkStaff> { it.isOnline }
                .thenBy { it.displayName.lowercase() }
        )
    }

    fun observeUsers(context: Context): Flow<List<VanSamparkStaff>> = callbackFlow {
        trySend(emptyList())
        val db = FirebaseSafeAccess.firestoreOrNull(context)
        if (db == null || FirebaseSafeAccess.authOrNull(context)?.currentUser == null) {
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection(COLLECTION_USERS)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "observeUsers skipped (rules or offline): ${error.message}")
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { d ->
                    val name = d.getString("displayName").orEmpty().ifBlank { d.getString("name").orEmpty() }
                    if (name.isBlank()) return@mapNotNull null
                    val updated = d.getLong("updatedAtMillis") ?: d.getLong("lastLoginAtMillis") ?: 0L
                    VanSamparkStaff(
                        uid = d.id,
                        displayName = name,
                        rank = d.getString("designation").orEmpty().ifBlank { d.getString("role").orEmpty() }.ifBlank { "વન સ્ટાફ" },
                        beat = d.getString("assignedBeat").orEmpty().ifBlank { "ખોડિયાર રાઉન્ડ" },
                        phone = d.getString("mobileNumber").orEmpty().ifBlank { d.getString("phone").orEmpty() },
                        email = d.getString("email").orEmpty(),
                        lastSeenMillis = updated,
                        isOnline = (System.currentTimeMillis() - updated) < 5 * 60_000L
                    )
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun getOrCreateDirectRoom(
        context: Context,
        currentUid: String,
        currentName: String,
        peer: VanSamparkStaff
    ): ChatRoom {
        val roomId = ChatRoom.directRoomId(currentUid, peer.uid)
        val room = ChatRoom(
            id = roomId,
            type = ChatRoom.TYPE_DIRECT,
            name = peer.displayName,
            iconEmoji = "👤",
            members = listOf(currentUid, peer.uid).distinct(),
            memberNames = mapOf(
                currentUid to currentName.ifBlank { "વન સ્ટાફ" },
                peer.uid to peer.displayName
            ),
            createdBy = currentUid,
            lastMessageTimeMillis = System.currentTimeMillis()
        )
        runCatching {
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: run {
                upsertCachedRoom(context, room)
                return room
            }
            if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) {
                upsertCachedRoom(context, room)
                return room
            }
            val ref = db.collection(COLLECTION_ROOMS).document(roomId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "type" to room.type,
                        "name" to room.name,
                        "iconEmoji" to room.iconEmoji,
                        "members" to room.members,
                        "memberNames" to room.memberNames,
                        "createdBy" to currentUid,
                        "lastMessage" to "",
                        "lastMessageTimeMillis" to room.lastMessageTimeMillis,
                        "lastMessageTime" to FieldValue.serverTimestamp(),
                        "unreadCounts" to mapOf(currentUid to 0, peer.uid to 0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
                upsertCachedRoom(context, room)
            } else {
                parseRoom(snap)?.let {
                    upsertCachedRoom(context, it)
                    return it
                }
            }
        }
        upsertCachedRoom(context, room)
        return room
    }

    suspend fun createGroupRoom(
        context: Context,
        currentUid: String,
        currentName: String,
        groupName: String,
        iconEmoji: String,
        selectedMembers: List<VanSamparkStaff>
    ): ChatRoom {
        val id = "grp_${UUID.randomUUID().toString().take(12)}"
        val memberUids = (listOf(currentUid) + selectedMembers.map { it.uid }).distinct()
        val memberNames = buildMap {
            put(currentUid, currentName.ifBlank { "વન સ્ટાફ" })
            selectedMembers.forEach { put(it.uid, it.displayName) }
        }
        val unread = memberUids.associateWith { 0 }
        val now = System.currentTimeMillis()
        val room = ChatRoom(
            id = id,
            type = ChatRoom.TYPE_GROUP,
            name = groupName.trim(),
            iconEmoji = iconEmoji.ifBlank { "🌲" },
            members = memberUids,
            memberNames = memberNames,
            createdBy = currentUid,
            lastMessage = "ગ્રુપ બનાવવામાં આવ્યું.",
            lastMessageTimeMillis = now,
            unreadCounts = unread
        )
        runCatching {
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return room
            if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) return room
            db.collection(COLLECTION_ROOMS).document(id).set(
                mapOf(
                    "type" to room.type,
                    "name" to room.name,
                    "iconEmoji" to room.iconEmoji,
                    "members" to room.members,
                    "memberNames" to room.memberNames,
                    "createdBy" to currentUid,
                    "lastMessage" to room.lastMessage,
                    "lastMessageTimeMillis" to now,
                    "unreadCounts" to unread,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }.onFailure { err ->
            Log.w(TAG, "createGroupRoom error: ${err.message}")
        }
        return room
    }

    suspend fun sendMessage(
        context: Context,
        room: ChatRoom,
        message: ChatMessage
    ) {
        val now = if (message.createdAtMillis > 0L) message.createdAtMillis else System.currentTimeMillis()
        val preview = when (message.type) {
            ChatMessage.TYPE_IMAGE -> "📷 ફોટો"
            ChatMessage.TYPE_LOCATION -> "📍 GPS લોકેશન"
            ChatMessage.TYPE_DOCUMENT -> "📄 ${message.fileName.ifBlank { "ડોક્યુમેન્ટ" }}"
            ChatMessage.TYPE_VOICE -> "🎤 વોઈસ નોટ (${VanSamparkTimeFormat.formatDuration(message.voiceDurationSec)})"
            else -> message.text.take(120)
        }
        val persistedMsg = message.copy(
            createdAtMillis = now,
            readBy = if (message.readBy.isEmpty()) listOf(message.senderId) else message.readBy
        )

        // Immediately cache locally so the message appears instantaneously and survives offline use
        val existingMsgs = loadCachedMessages(context, room.id)
        if (existingMsgs.none { it.id == persistedMsg.id }) {
            saveCachedMessages(context, room.id, existingMsgs + persistedMsg)
        }
        upsertCachedRoom(
            context,
            room.copy(
                lastMessage = preview,
                lastMessageTimeMillis = now
            )
        )

        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) return
        val msgPayload = hashMapOf<String, Any>(
            "senderId" to persistedMsg.senderId,
            "senderName" to persistedMsg.senderName,
            "text" to persistedMsg.text,
            "type" to persistedMsg.type,
            "mediaUrl" to persistedMsg.mediaUrl,
            "fileName" to persistedMsg.fileName,
            "latitude" to persistedMsg.latitude,
            "longitude" to persistedMsg.longitude,
            "voiceDurationSec" to persistedMsg.voiceDurationSec,
            "createdAtMillis" to now,
            "createdAt" to FieldValue.serverTimestamp(),
            "readBy" to persistedMsg.readBy
        )
        runCatching {
            val roomRef = db.collection(COLLECTION_ROOMS).document(room.id)
            roomRef.collection(SUB_MESSAGES).document(persistedMsg.id).set(msgPayload).await()
            val unreadUpdates = mutableMapOf<String, Any>()
            room.members.forEach { uid ->
                if (uid == persistedMsg.senderId) {
                    unreadUpdates["unreadCounts.$uid"] = 0
                } else {
                    unreadUpdates["unreadCounts.$uid"] = FieldValue.increment(1L)
                }
            }
            val meta = mutableMapOf<String, Any>(
                "type" to room.type,
                "name" to room.name,
                "iconEmoji" to room.iconEmoji,
                "members" to room.members,
                "memberNames" to room.memberNames,
                "lastMessage" to preview,
                "lastMessageTimeMillis" to now,
                "lastMessageTime" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            meta.putAll(unreadUpdates)
            roomRef.set(meta, SetOptions.merge()).await()
        }.onFailure { err ->
            Log.w(TAG, "sendMessage error: ${err.message}")
        }
    }

    suspend fun markRoomRead(context: Context, roomId: String, uid: String) {
        if (roomId.isBlank() || uid.isBlank()) return
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) return
        runCatching {
            db.collection(COLLECTION_ROOMS).document(roomId)
                .update("unreadCounts.$uid", 0)
                .await()
        }
    }

    suspend fun uploadMediaFile(
        context: Context,
        roomId: String,
        uri: Uri,
        fileName: String
    ): String = withContext(Dispatchers.IO) {
        runCatching {
            if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) return@runCatching uri.toString()
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(64)
            val storageRef = FirebaseStorage.getInstance()
                .reference
                .child("$STORAGE_PREFIX/$roomId/${System.currentTimeMillis()}_$safeName")
            storageRef.putFile(uri).await()
            storageRef.downloadUrl.await().toString()
        }.getOrElse { err ->
            Log.w(TAG, "uploadMediaFile fallback to local URI: ${err.message}")
            uri.toString()
        }
    }

    // --- Real Firestore VoIP / Video Call Signaling (`calls/{callId}`) ---
    suspend fun startCall(
        context: Context,
        roomId: String,
        callerId: String,
        callerName: String,
        callerPhone: String,
        receiverId: String,
        receiverName: String,
        receiverPhone: String,
        type: String
    ): VanSamparkCall {
        val now = System.currentTimeMillis()
        val id = "call_${UUID.randomUUID().toString().take(12)}"
        val call = VanSamparkCall(
            id = id,
            roomId = roomId,
            callerId = callerId,
            callerName = callerName,
            callerPhone = callerPhone,
            receiverId = receiverId,
            receiverName = receiverName,
            receiverPhone = receiverPhone,
            type = type,
            status = VanSamparkCall.STATUS_RINGING,
            offer = "sdp_offer_pending",
            createdAtMillis = now,
            updatedAtMillis = now
        )
        runCatching {
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return call
            if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) return call
            db.collection(COLLECTION_CALLS).document(id).set(
                mapOf(
                    "roomId" to roomId,
                    "callerId" to callerId,
                    "callerName" to callerName,
                    "callerPhone" to callerPhone,
                    "receiverId" to receiverId,
                    "receiverName" to receiverName,
                    "receiverPhone" to receiverPhone,
                    "type" to type,
                    "status" to VanSamparkCall.STATUS_RINGING,
                    "offer" to call.offer,
                    "answer" to "",
                    "candidates" to emptyList<String>(),
                    "createdAtMillis" to now,
                    "updatedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure { err ->
            Log.w(TAG, "startCall signaling skipped: ${err.message}")
        }
        return call
    }

    suspend fun updateCallStatus(context: Context, callId: String, status: String) {
        if (callId.isBlank()) return
        runCatching {
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) return
            val update = mutableMapOf<String, Any>(
                "status" to status,
                "updatedAtMillis" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status == VanSamparkCall.STATUS_ACCEPTED) {
                update["answer"] = "sdp_answer_accepted"
            }
            db.collection(COLLECTION_CALLS).document(callId).set(update, SetOptions.merge()).await()
        }
    }

    fun observeIncomingCalls(context: Context, currentUid: String): Flow<VanSamparkCall?> = callbackFlow {
        trySend(null)
        val db = FirebaseSafeAccess.firestoreOrNull(context)
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid
        if (db == null || authUid.isNullOrBlank()) {
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection(COLLECTION_CALLS)
            .whereEqualTo("receiverId", authUid)
            .whereEqualTo("status", VanSamparkCall.STATUS_RINGING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val call = snapshot?.documents
                    ?.mapNotNull { parseCall(it) }
                    ?.filter { System.currentTimeMillis() - it.createdAtMillis < 90_000L }
                    ?.maxByOrNull { it.createdAtMillis }
                trySend(call)
            }
        awaitClose { reg.remove() }
    }

    fun observeCall(context: Context, callId: String): Flow<VanSamparkCall?> = callbackFlow {
        val db = FirebaseSafeAccess.firestoreOrNull(context)
        if (db == null || callId.isBlank() || FirebaseSafeAccess.authOrNull(context)?.currentUser == null) {
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection(COLLECTION_CALLS).document(callId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null || !snap.exists()) return@addSnapshotListener
                trySend(parseCall(snap))
            }
        awaitClose { reg.remove() }
    }

    private fun parseRoom(doc: DocumentSnapshot): ChatRoom? {
        val members = (doc.get("members") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
        val rawNames = doc.get("memberNames") as? Map<*, *>
        val names = mutableMapOf<String, String>()
        rawNames?.forEach { (k, v) -> if (k != null && v != null) names[k.toString()] = v.toString() }
        val rawUnread = doc.get("unreadCounts") as? Map<*, *>
        val unread = mutableMapOf<String, Int>()
        rawUnread?.forEach { (k, v) ->
            val n = (v as? Number)?.toInt() ?: 0
            if (k != null) unread[k.toString()] = n
        }
        return ChatRoom(
            id = doc.id,
            type = doc.getString("type") ?: ChatRoom.TYPE_DIRECT,
            name = doc.getString("name").orEmpty(),
            iconEmoji = doc.getString("iconEmoji").orEmpty().ifBlank { "🌲" },
            members = members,
            memberNames = names,
            createdBy = doc.getString("createdBy").orEmpty(),
            lastMessage = doc.getString("lastMessage").orEmpty(),
            lastMessageTimeMillis = doc.getLong("lastMessageTimeMillis") ?: 0L,
            unreadCounts = unread
        )
    }

    private fun parseMessage(roomId: String, doc: DocumentSnapshot): ChatMessage {
        val readBy = (doc.get("readBy") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
        return ChatMessage(
            id = doc.id,
            roomId = roomId,
            senderId = doc.getString("senderId").orEmpty(),
            senderName = doc.getString("senderName").orEmpty(),
            text = doc.getString("text").orEmpty(),
            type = doc.getString("type") ?: ChatMessage.TYPE_TEXT,
            mediaUrl = doc.getString("mediaUrl").orEmpty(),
            fileName = doc.getString("fileName").orEmpty(),
            latitude = doc.getDouble("latitude") ?: 0.0,
            longitude = doc.getDouble("longitude") ?: 0.0,
            voiceDurationSec = (doc.getLong("voiceDurationSec") ?: 0L).toInt(),
            createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
            readBy = readBy
        )
    }

    private fun parseCall(doc: DocumentSnapshot): VanSamparkCall? {
        val callerId = doc.getString("callerId").orEmpty()
        val receiverId = doc.getString("receiverId").orEmpty()
        if (callerId.isBlank() || receiverId.isBlank()) return null
        val candidates = (doc.get("candidates") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
        return VanSamparkCall(
            id = doc.id,
            roomId = doc.getString("roomId").orEmpty(),
            callerId = callerId,
            callerName = doc.getString("callerName").orEmpty(),
            callerPhone = doc.getString("callerPhone").orEmpty(),
            receiverId = receiverId,
            receiverName = doc.getString("receiverName").orEmpty(),
            receiverPhone = doc.getString("receiverPhone").orEmpty(),
            type = doc.getString("type") ?: VanSamparkCall.TYPE_AUDIO,
            status = doc.getString("status") ?: VanSamparkCall.STATUS_ENDED,
            offer = doc.getString("offer").orEmpty(),
            answer = doc.getString("answer").orEmpty(),
            candidates = candidates,
            createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
            updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L
        )
    }
}

/** Lightweight AAC Voice Note Recorder & Player helper for વન સંપર્ક. */
class VanSamparkVoiceHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startMillis: Long = 0L
    private var player: MediaPlayer? = null

    fun startRecording(): Boolean {
        return runCatching {
            stopRecording()
            val dir = File(context.filesDir, "van_sampark_voice").apply { mkdirs() }
            val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
            currentFile = file
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(64_000)
            mr.setAudioSamplingRate(22_050)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            startMillis = System.currentTimeMillis()
            true
        }.getOrDefault(false)
    }

    fun stopRecording(): Pair<File, Int>? {
        val file = currentFile
        val elapsedSec = ((System.currentTimeMillis() - startMillis) / 1000L).toInt().coerceAtLeast(1)
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        currentFile = null
        return if (file != null && file.exists() && file.length() > 0L) file to elapsedSec else null
    }

    fun play(urlOrPath: String, onDone: () -> Unit) {
        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(urlOrPath)
                setOnCompletionListener {
                    stopPlayback()
                    onDone()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    onDone()
                    true
                }
                prepareAsync()
                setOnPreparedListener { it.start() }
            }
            player = mp
        }.onFailure { onDone() }
    }

    fun stopPlayback() {
        runCatching {
            player?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        }
        player = null
    }
}
