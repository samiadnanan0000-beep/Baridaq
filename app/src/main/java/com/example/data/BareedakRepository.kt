package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs
import kotlin.random.Random

class BareedakRepository(
    private val db: FirebaseFirestore,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    fun observeMyProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                }
        )
    }

    /**
     * Atomically reserves a unique 6-digit virtual number (100000..999999) for a first-time user.
     * Returns Pair(UserProfile, isNewlyCreated).
     */
    suspend fun ensureVirtualNumberProfile(displayNameHint: String?): Result<Pair<UserProfile, Boolean>> {
        val uid = auth.currentUser?.uid ?: return Result.failure(
            IllegalStateException("يجب تسجيل الدخول أولاً.")
        )
        val userPath = "users/$uid"
        return try {
            val cleanName = displayNameHint
                ?.trim()
                ?.take(40)
                ?.ifBlank { null }
                ?: "مستخدم بَريدك"
            val defaultColor = (abs(uid.hashCode()) % 8).toLong()

            val result = db.runTransaction { transaction ->
                val userRef = db.collection("users").document(uid)
                val existingSnap = transaction.get(userRef)
                if (existingSnap.exists()) {
                    val profile = existingSnap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (profile != null) {
                        return@runTransaction profile to false
                    }
                }

                // Try up to 12 random 6-digit numbers before giving up
                var reservedNumber: String? = null
                for (attempt in 0 until 12) {
                    val candidate = Random.nextInt(100_000, 1_000_000).toString()
                    val numRef = db.collection("virtualNumbers").document(candidate)
                    val numSnap = transaction.get(numRef)
                    if (!numSnap.exists()) {
                        reservedNumber = candidate
                        break
                    }
                }
                val finalNumber = reservedNumber
                    ?: throw IllegalStateException("تعذّر توليد رقم افتراضي فريد الآن، يُرجى المحاولة مجدداً.")

                val userPayload = mapOf(
                    "uid" to uid,
                    "displayName" to cleanName,
                    "virtualNumber" to finalNumber,
                    "aboutText" to "متاح للرسائل",
                    "avatarColorIndex" to defaultColor,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                val dirPayload = mapOf(
                    "uid" to uid,
                    "virtualNumber" to finalNumber,
                    "displayName" to cleanName,
                    "aboutText" to "متاح للرسائل",
                    "avatarColorIndex" to defaultColor,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                transaction.set(userRef, userPayload)
                transaction.set(db.collection("virtualNumbers").document(finalNumber), dirPayload)

                UserProfile(
                    id = uid,
                    uid = uid,
                    displayName = cleanName,
                    virtualNumber = finalNumber,
                    aboutText = "متاح للرسائل",
                    avatarColorIndex = defaultColor,
                ) to true
            }.await()

            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    suspend fun updateMyProfile(
        virtualNumber: String,
        displayName: String,
        aboutText: String,
        avatarColorIndex: Long,
    ): Result<Unit> {
        val cleanName = displayName.trim()
        val cleanAbout = aboutText.trim()
        if (cleanName.isEmpty() || cleanName.length > 40) {
            return Result.failure(IllegalArgumentException("الاسم يجب أن يكون بين 1 و40 حرفاً."))
        }
        if (cleanAbout.length > 120) {
            return Result.failure(IllegalArgumentException("النبذة يجب ألا تتجاوز 120 حرفاً."))
        }
        if (!isValidSixDigitNumber(virtualNumber)) {
            return Result.failure(IllegalArgumentException("الرقم الافتراضي غير صالح."))
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجّل الدخول."))
        val path = "users/$uid"
        return try {
            val safeColor = avatarColorIndex.coerceIn(0L, 7L)
            val batch = db.batch()
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "displayName" to cleanName,
                    "aboutText" to cleanAbout,
                    "avatarColorIndex" to safeColor,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                db.collection("virtualNumbers").document(virtualNumber),
                mapOf(
                    "displayName" to cleanName,
                    "aboutText" to cleanAbout,
                    "avatarColorIndex" to safeColor,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupVirtualNumber(rawNumber: String): Result<VirtualNumberEntry?> {
        val digits = rawNumber.filter { it.isDigit() }
        if (!isValidSixDigitNumber(digits)) {
            return Result.failure(
                IllegalArgumentException("أدخل رقماً افتراضياً صحيحاً مكوناً من 6 أرقام لا يبدأ بصفر.")
            )
        }
        val path = "virtualNumbers/$digits"
        return try {
            requireUserId()
            val snapshot = db.collection("virtualNumbers").document(digits).get().await()
            if (!snapshot.exists()) {
                Result.success(null)
            } else {
                val entry = snapshot.toObject(
                    VirtualNumberEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(entry)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeContacts(): Flow<List<SavedContact>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedContact::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.nickname.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    suspend fun saveContact(
        virtualNumber: String,
        contactUid: String,
        nickname: String,
        avatarColorIndex: Long,
    ): Result<Unit> {
        val cleanNick = nickname.trim()
        if (!isValidSixDigitNumber(virtualNumber)) {
            return Result.failure(IllegalArgumentException("الرقم الافتراضي يجب أن يتكون من 6 أرقام."))
        }
        if (cleanNick.isEmpty() || cleanNick.length > 40) {
            return Result.failure(IllegalArgumentException("الاسم يجب أن يكون بين 1 و40 حرفاً."))
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجّل الدخول."))
        val path = "users/$uid/contacts/$virtualNumber"
        return try {
            val docRef = db.collection("users").document(uid).collection("contacts").document(virtualNumber)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "nickname" to cleanNick,
                        "avatarColorIndex" to avatarColorIndex.coerceIn(0L, 7L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "virtualNumber" to virtualNumber,
                        "contactUid" to contactUid,
                        "nickname" to cleanNick,
                        "avatarColorIndex" to avatarColorIndex.coerceIn(0L, 7L),
                        "addedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteContact(virtualNumber: String): Result<Unit> {
        if (!isValidSixDigitNumber(virtualNumber)) {
            return Result.failure(IllegalArgumentException("رقم جهة الاتصال غير صالح."))
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجّل الدخول."))
        val path = "users/$uid/contacts/$virtualNumber"
        return try {
            db.collection("users").document(uid).collection("contacts").document(virtualNumber)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        val path = "conversations"
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ChatMessage> { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                            .thenBy { it.id }
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    suspend fun sendMessage(
        myProfile: UserProfile,
        target: ChatTarget,
        rawText: String,
        replyDraft: ReplyDraft?,
    ): Result<Unit> {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("اكتب نص الرسالة قبل الإرسال."))
        }
        if (cleanText.length > 2000) {
            return Result.failure(IllegalArgumentException("الرسالة طويلة جداً (الحد الأقصى 2000 حرف)."))
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجّل الدخول."))
        if (uid == target.peerUid) {
            return Result.failure(IllegalArgumentException("لا يمكنك مراسلة رقمك نفسه."))
        }
        val convId = canonicalConversationId(uid, target.peerUid)
        val path = "conversations/$convId/messages"
        return try {
            val convRef = db.collection("conversations").document(convId)
            val convSnap = convRef.get().await()
            val msgRef = convRef.collection("messages").document()
            val participants = listOf(uid, target.peerUid).sorted()
            val preview = cleanText.replace('\n', ' ').take(195)

            val messagePayload = mutableMapOf<String, Any?>(
                "senderId" to uid,
                "participantUids" to participants,
                "text" to cleanText,
                "reactions" to emptyMap<String, String>(),
                "readBy" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            if (replyDraft != null) {
                messagePayload["replyToMessageId"] = replyDraft.messageId.take(128)
                messagePayload["replyToText"] = replyDraft.snippet.take(200)
                messagePayload["replyToSenderId"] = replyDraft.senderId.take(128)
            }
            val cleanedMsg = messagePayload.filterValues { it != null }

            val batch = db.batch()
            if (!convSnap.exists()) {
                val convPayload = mapOf(
                    "participantUids" to participants,
                    "participantNumbers" to mapOf(
                        uid to myProfile.virtualNumber,
                        target.peerUid to target.peerNumber,
                    ),
                    "participantNames" to mapOf(
                        uid to myProfile.displayName.take(40).ifBlank { "مستخدم" },
                        target.peerUid to target.peerName.take(40).ifBlank { "مستخدم" },
                    ),
                    "participantColors" to mapOf(
                        uid to myProfile.avatarColorIndex.coerceIn(0L, 7L),
                        target.peerUid to target.peerColorIndex.toLong().coerceIn(0L, 7L),
                    ),
                    "lastMessageText" to preview,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to mapOf(
                        uid to 0L,
                        target.peerUid to 1L,
                    ),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batch.set(convRef, convPayload)
            } else {
                batch.update(
                    convRef,
                    mapOf(
                        "lastMessageText" to preview,
                        "lastMessageSenderId" to uid,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "unreadCounts.${target.peerUid}" to FieldValue.increment(1L),
                        "unreadCounts.$uid" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            batch.set(msgRef, cleanedMsg)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(
        conversationId: String,
        unreadIncomingMessageIds: List<String>,
        clearConversationUnread: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجّل الدخول."))
        if (!clearConversationUnread && unreadIncomingMessageIds.isEmpty()) {
            return Result.success(Unit)
        }
        val path = "conversations/$conversationId"
        return try {
            val convRef = db.collection("conversations").document(conversationId)
            val batch = db.batch()
            if (clearConversationUnread) {
                batch.update(
                    convRef,
                    mapOf(
                        "unreadCounts.$uid" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            unreadIncomingMessageIds.take(400).forEach { msgId ->
                val msgRef = convRef.collection("messages").document(msgId)
                batch.update(msgRef, mapOf("readBy" to FieldValue.arrayUnion(uid)))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(
        conversationId: String,
        messageId: String,
        emoji: String,
        currentMyEmoji: String?,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("غير مسجّل الدخول."))
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            val value: Any = if (currentMyEmoji == emoji) {
                FieldValue.delete()
            } else {
                emoji
            }
            db.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .document(messageId)
                .update(mapOf("reactions.$uid" to value))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String,
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }
}
