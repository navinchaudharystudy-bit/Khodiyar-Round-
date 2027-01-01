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
        trySend(emptyList())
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
                trySend(msgs)
            }
        awaitClose { reg.remove() }
    }

    fun mergeStaffDirectory(
        firestoreUsers: List<VanSamparkStaff>,
        accessUsers: List<UserAccessRecord>,
        employees: List<EmployeeEntity>,
        currentUid: String
    ): List<VanSamparkStaff> {
        val byKey = linkedMapOf<String, VanSamparkStaff>()
        firestoreUsers.forEach { s ->
            if (s.uid.isNotBlank() && s.uid != currentUid) byKey[s.uid] = s
        }
        accessUsers.forEach { u ->
            if (u.uid.isNotBlank() && u.uid != currentUid && !u.isRemovedOrBlocked) {
                val existing = byKey[u.uid]
                byKey[u.uid] = VanSamparkStaff(
                    uid = u.uid,
                    displayName = existing?.displayName?.ifBlank { u.displayName } ?: u.displayName.ifBlank { "વન સ્ટાફ" },
                    rank = existing?.rank?.ifBlank { u.designation.ifBlank { u.accessLevel.shortLabel } }
                        ?: u.designation.ifBlank { u.accessLevel.shortLabel },
                    beat = existing?.beat?.ifBlank { u.assignedBeat } ?: u.assignedBeat.ifBlank { "ખોડિયાર રાઉન્ડ" },
                    phone = existing?.phone?.ifBlank { u.mobileNumber } ?: u.mobileNumber,
                    email = existing?.email?.ifBlank { u.email } ?: u.email,
                    lastSeenMillis = maxOf(existing?.lastSeenMillis ?: 0L, u.lastLoginAtMillis),
                    isOnline = existing?.isOnline == true || (System.currentTimeMillis() - u.lastLoginAtMillis) < 5 * 60_000L
                )
            }
        }
        employees.filter { it.status != "INACTIVE" }.forEach { emp ->
            val key = "emp_${emp.id}"
            val nameExists = byKey.values.any { it.displayName.equals(emp.name.trim(), ignoreCase = true) }
            if (!nameExists && emp.name.isNotBlank()) {
                byKey[key] = VanSamparkStaff(
                    uid = key,
                    displayName = emp.name.trim(),
                    rank = emp.effectiveDesignation(),
                    beat = emp.assignedBeat.ifBlank { emp.postOrBeat.ifBlank { "ખોડિયાર રાઉન્ડ" } },
                    phone = emp.mobileNumber,
                    lastSeenMillis = emp.updatedAtMillis
                )
            }
        }
        return byKey.values.sortedBy { it.displayName.lowercase() }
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
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return room
            if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) return room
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
                        "unreadCounts" to mapOf(currentUid to 0, peer.uid to 0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            } else {
                parseRoom(snap)?.let { return it }
            }
        }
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
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        if (FirebaseSafeAccess.authOrNull(context)?.currentUser == null) return
        val now = System.currentTimeMillis()
        val preview = when (message.type) {
            ChatMessage.TYPE_IMAGE -> "📷 ફોટો"
            ChatMessage.TYPE_LOCATION -> "📍 GPS લોકેશન"
            ChatMessage.TYPE_DOCUMENT -> "📄 ${message.fileName.ifBlank { "ડોક્યુમેન્ટ" }}"
            ChatMessage.TYPE_VOICE -> "🎤 વોઈસ નોટ (${VanSamparkTimeFormat.formatDuration(message.voiceDurationSec)})"
            else -> message.text.take(120)
        }
        val msgPayload = hashMapOf<String, Any>(
            "senderId" to message.senderId,
            "senderName" to message.senderName,
            "text" to message.text,
            "type" to message.type,
            "mediaUrl" to message.mediaUrl,
            "fileName" to message.fileName,
            "latitude" to message.latitude,
            "longitude" to message.longitude,
            "voiceDurationSec" to message.voiceDurationSec,
            "createdAtMillis" to now,
            "createdAt" to FieldValue.serverTimestamp(),
            "readBy" to listOf(message.senderId)
        )
        runCatching {
            val roomRef = db.collection(COLLECTION_ROOMS).document(room.id)
            roomRef.collection(SUB_MESSAGES).document(message.id).set(msgPayload).await()
            val unreadUpdates = mutableMapOf<String, Any>()
            room.members.forEach { uid ->
                if (uid == message.senderId) {
                    unreadUpdates["unreadCounts.$uid"] = 0
                } else {
                    unreadUpdates["unreadCounts.$uid"] = FieldValue.increment(1L)
                }
            }
            val meta = mutableMapOf<String, Any>(
                "lastMessage" to preview,
                "lastMessageTimeMillis" to now,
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
