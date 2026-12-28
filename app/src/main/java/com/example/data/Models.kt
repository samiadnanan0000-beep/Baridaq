package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class ThemeMode {
    LIGHT,
    DARK,
    SYSTEM,
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val virtualNumber: String = "",
    val aboutText: String = "",
    val avatarColorIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VirtualNumberEntry(
    @DocumentId val id: String = "",
    val uid: String = "",
    val virtualNumber: String = "",
    val displayName: String = "",
    val aboutText: String = "",
    val avatarColorIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedContact(
    @DocumentId val id: String = "",
    val virtualNumber: String = "",
    val contactUid: String = "",
    val nickname: String = "",
    val avatarColorIndex: Long = 0L,
    @ServerTimestamp val addedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val participantNumbers: Map<String, String> = emptyMap(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantColors: Map<String, Long> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val unreadCounts: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val text: String = "",
    val replyToMessageId: String? = null,
    val replyToText: String? = null,
    val replyToSenderId: String? = null,
    val reactions: Map<String, String> = emptyMap(),
    val readBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class ChatTarget(
    val conversationId: String,
    val peerUid: String,
    val peerNumber: String,
    val peerName: String,
    val peerColorIndex: Int,
)

data class ReplyDraft(
    val messageId: String,
    val senderId: String,
    val senderLabel: String,
    val snippet: String,
)

sealed interface LookupUiState {
    data object Idle : LookupUiState
    data object Searching : LookupUiState
    data class Found(val entry: VirtualNumberEntry) : LookupUiState
    data class Error(val message: String) : LookupUiState
}

val QuickReactionEmojis = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

fun canonicalConversationId(uidA: String, uidB: String): String {
    return if (uidA < uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"
}

fun isValidSixDigitNumber(input: String): Boolean {
    return input.matches(Regex("^[1-9][0-9]{5}$"))
}

fun formatVirtualNumber(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return if (digits.length == 6) {
        "${digits.substring(0, 3)} ${digits.substring(3, 6)}"
    } else {
        digits
    }
}

fun extractInitials(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "ب"
    val parts = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}"
        else -> parts[0].take(2)
    }.uppercase(Locale.getDefault())
}

fun formatMessageClock(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "الآن"
    val formatter = SimpleDateFormat("hh:mm a", Locale("ar"))
    return formatter.format(date)
        .replace("ص", "ص")
        .replace("م", "م")
}

fun formatConversationTimestamp(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    return when {
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> {
            SimpleDateFormat("hh:mm a", Locale("ar")).format(date)
        }
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> {
            "أمس"
        }
        else -> {
            SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(date)
        }
    }
}

fun formatDateSeparator(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "اليوم"
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { time = date }
    return when {
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> "اليوم"
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> "أمس"
        else -> SimpleDateFormat("d MMMM yyyy", Locale("ar")).format(date)
    }
}

fun isSameDay(a: Timestamp?, b: Timestamp?): Boolean {
    if (a == null || b == null) return true
    val calA = Calendar.getInstance().apply { time = a.toDate() }
    val calB = Calendar.getInstance().apply { time = b.toDate() }
    return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
        calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
}
