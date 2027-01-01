package com.example.data.vansampark

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val VAN_SAMPARK_OFFICIAL_GROUP_ID = "khodiyar_round_official"
const val VAN_SAMPARK_OFFICIAL_GROUP_NAME = "ખોડિયાર રાઉન્ડ – ઓફિશિયલ ગ્રુપ"

data class ChatRoom(
    val id: String,
    val type: String = TYPE_DIRECT, // "direct" | "group"
    val name: String = "",
    val iconEmoji: String = "🌲",
    val members: List<String> = emptyList(),
    val memberNames: Map<String, String> = emptyMap(),
    val createdBy: String = "",
    val lastMessage: String = "",
    val lastMessageTimeMillis: Long = 0L,
    val unreadCounts: Map<String, Int> = emptyMap()
) {
    val isGroup: Boolean get() = type == TYPE_GROUP

    fun unreadFor(uid: String): Int = (unreadCounts[uid] ?: 0).coerceAtLeast(0)

    fun displayTitle(currentUid: String): String {
        if (isGroup) return name.ifBlank { VAN_SAMPARK_OFFICIAL_GROUP_NAME }
        val otherEntry = memberNames.entries.firstOrNull { it.key != currentUid && it.value.isNotBlank() }
        return otherEntry?.value ?: name.ifBlank { "વન સ્ટાફ" }
    }

    fun peerUid(currentUid: String): String =
        if (isGroup) "" else members.firstOrNull { it != currentUid }.orEmpty()

    companion object {
        const val TYPE_DIRECT = "direct"
        const val TYPE_GROUP = "group"

        fun directRoomId(uidA: String, uidB: String): String {
            val sorted = listOf(uidA.trim(), uidB.trim()).sorted()
            val raw = "dm_${sorted[0]}_${sorted[1]}"
            return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        }
    }
}

data class ChatMessage(
    val id: String,
    val roomId: String,
    val senderId: String,
    val senderName: String = "",
    val text: String = "",
    val type: String = TYPE_TEXT, // "text" | "image" | "location" | "document" | "voice"
    val mediaUrl: String = "",
    val fileName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val voiceDurationSec: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val readBy: List<String> = emptyList()
) {
    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_IMAGE = "image"
        const val TYPE_LOCATION = "location"
        const val TYPE_DOCUMENT = "document"
        const val TYPE_VOICE = "voice"
    }
}

data class VanSamparkStaff(
    val uid: String,
    val displayName: String,
    val rank: String = "વન સ્ટાફ",
    val beat: String = "ખોડિયાર રાઉન્ડ",
    val phone: String = "",
    val email: String = "",
    val lastSeenMillis: Long = 0L,
    val isOnline: Boolean = false
)

data class VanSamparkCall(
    val id: String,
    val roomId: String = "",
    val callerId: String,
    val callerName: String = "",
    val callerPhone: String = "",
    val receiverId: String,
    val receiverName: String = "",
    val receiverPhone: String = "",
    val type: String = TYPE_AUDIO, // "audio" | "video"
    val status: String = STATUS_RINGING, // "ringing" | "accepted" | "ended"
    val offer: String = "",
    val answer: String = "",
    val candidates: List<String> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_AUDIO = "audio"
        const val TYPE_VIDEO = "video"
        const val STATUS_RINGING = "ringing"
        const val STATUS_ACCEPTED = "accepted"
        const val STATUS_ENDED = "ended"
    }
}

object VanSamparkTimeFormat {
    fun formatHHmm(millis: Long): String {
        if (millis <= 0L) return ""
        return SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))
    }

    fun formatDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formatLastSeen(millis: Long, isOnline: Boolean): String {
        if (isOnline) return "ઓનલાઈન"
        if (millis <= 0L) return "ઓફલાઈન"
        val diffMin = ((System.currentTimeMillis() - millis) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 5L -> "હમણાં સક્રિય"
            diffMin < 60L -> "$diffMin મિનિટ પહેલાં"
            diffMin < 1440L -> "આજે ${formatHHmm(millis)}"
            else -> SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(millis))
        }
    }
}
