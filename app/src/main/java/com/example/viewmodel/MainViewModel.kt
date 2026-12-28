package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BareedakRepository
import com.example.data.ChatMessage
import com.example.data.ChatTarget
import com.example.data.Conversation
import com.example.data.LookupUiState
import com.example.data.ReplyDraft
import com.example.data.SavedContact
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VirtualNumberEntry
import com.example.data.canonicalConversationId
import com.example.data.friendlyArabicFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    val currentUserId: String,
    private val displayNameHint: String?,
    private val repository: BareedakRepository,
) : ViewModel() {

    private val _isProvisioningNumber = MutableStateFlow(true)
    val isProvisioningNumber: StateFlow<Boolean> = _isProvisioningNumber.asStateFlow()

    private val _provisionError = MutableStateFlow<String?>(null)
    val provisionError: StateFlow<String?> = _provisionError.asStateFlow()

    private val _showWelcomeNumber = MutableStateFlow(false)
    val showWelcomeNumber: StateFlow<Boolean> = _showWelcomeNumber.asStateFlow()

    private val _newlyAssignedNumber = MutableStateFlow<String?>(null)
    val newlyAssignedNumber: StateFlow<String?> = _newlyAssignedNumber.asStateFlow()

    private val _activeChat = MutableStateFlow<ChatTarget?>(null)
    val activeChat: StateFlow<ChatTarget?> = _activeChat.asStateFlow()

    private val _replyDraft = MutableStateFlow<ReplyDraft?>(null)
    val replyDraft: StateFlow<ReplyDraft?> = _replyDraft.asStateFlow()

    private val _lookupState = MutableStateFlow<LookupUiState>(LookupUiState.Idle)
    val lookupState: StateFlow<LookupUiState> = _lookupState.asStateFlow()

    private val _isSendingMessage = MutableStateFlow(false)
    val isSendingMessage: StateFlow<Boolean> = _isSendingMessage.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    val myProfileState: StateFlow<UiState<UserProfile?>> = repository.observeMyProfile()
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error(friendlyArabicFirestoreError(firestoreError ?: error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading,
        )

    val conversationsState: StateFlow<UiState<List<Conversation>>> = repository.observeConversations()
        .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error(friendlyArabicFirestoreError(firestoreError ?: error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading,
        )

    val contactsState: StateFlow<UiState<List<SavedContact>>> = repository.observeContacts()
        .map<List<SavedContact>, UiState<List<SavedContact>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error(friendlyArabicFirestoreError(firestoreError ?: error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading,
        )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _activeChat
        .flatMapLatest { target ->
            if (target == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(target.conversationId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(UiState.Error(friendlyArabicFirestoreError(firestoreError ?: error)))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading,
        )

    init {
        ensureProfileInitialized()
    }

    fun ensureProfileInitialized() {
        viewModelScope.launch {
            _isProvisioningNumber.value = true
            _provisionError.value = null
            val result = repository.ensureVirtualNumberProfile(displayNameHint)
            result.fold(
                onSuccess = { (profile, isNew) ->
                    _isProvisioningNumber.value = false
                    if (isNew) {
                        _newlyAssignedNumber.value = profile.virtualNumber
                        _showWelcomeNumber.value = true
                    }
                },
                onFailure = { error ->
                    _isProvisioningNumber.value = false
                    _provisionError.value = error.localizedMessage
                        ?.takeIf { !it.contains("PERMISSION_DENIED", true) && !it.contains("Exception", true) }
                        ?: friendlyArabicFirestoreError(error)
                },
            )
        }
    }

    fun dismissWelcomeNumber() {
        _showWelcomeNumber.value = false
    }

    fun notifyMessage(message: String) {
        _snackbarMessage.tryEmit(message)
    }

    fun lookupNumber(rawNumber: String) {
        val myNumber = (myProfileState.value as? UiState.Success)?.data?.virtualNumber
        val digits = rawNumber.filter { it.isDigit() }
        if (digits.length != 6 || digits.startsWith("0")) {
            _lookupState.value = LookupUiState.Error("أدخل رمزاً من 6 أرقام لا يبدأ بصفر.")
            return
        }
        if (myNumber != null && digits == myNumber) {
            _lookupState.value = LookupUiState.Error("هذا هو رقمك الافتراضي الخاص. أدخل رقم شخص آخر.")
            return
        }
        viewModelScope.launch {
            _lookupState.value = LookupUiState.Searching
            repository.lookupVirtualNumber(digits).fold(
                onSuccess = { entry ->
                    if (entry == null) {
                        _lookupState.value = LookupUiState.Error("لم يتم العثور على مستخدم بالرقم $digits.")
                    } else if (entry.uid == currentUserId) {
                        _lookupState.value = LookupUiState.Error("هذا هو رقمك الافتراضي الخاص.")
                    } else {
                        _lookupState.value = LookupUiState.Found(entry)
                    }
                },
                onFailure = { error ->
                    _lookupState.value = LookupUiState.Error(
                        if (error is IllegalArgumentException) error.message.orEmpty()
                        else friendlyArabicFirestoreError(error)
                    )
                },
            )
        }
    }

    fun resetLookup() {
        _lookupState.value = LookupUiState.Idle
    }

    fun openChatWithEntry(entry: VirtualNumberEntry, nicknameOverride: String? = null) {
        val target = ChatTarget(
            conversationId = canonicalConversationId(currentUserId, entry.uid),
            peerUid = entry.uid,
            peerNumber = entry.virtualNumber,
            peerName = nicknameOverride?.takeIf { it.isNotBlank() } ?: entry.displayName,
            peerColorIndex = entry.avatarColorIndex.toInt().coerceIn(0, 7),
        )
        _replyDraft.value = null
        _activeChat.value = target
    }

    fun openChatWithContact(contact: SavedContact) {
        val target = ChatTarget(
            conversationId = canonicalConversationId(currentUserId, contact.contactUid),
            peerUid = contact.contactUid,
            peerNumber = contact.virtualNumber,
            peerName = contact.nickname,
            peerColorIndex = contact.avatarColorIndex.toInt().coerceIn(0, 7),
        )
        _replyDraft.value = null
        _activeChat.value = target
    }

    fun openConversation(conversation: Conversation, savedContacts: List<SavedContact>) {
        val peerUid = conversation.participantUids.firstOrNull { it != currentUserId } ?: return
        val peerNumber = conversation.participantNumbers[peerUid].orEmpty()
        val contactNickname = savedContacts.firstOrNull { it.virtualNumber == peerNumber }?.nickname
        val peerName = contactNickname
            ?: conversation.participantNames[peerUid]?.takeIf { it.isNotBlank() }
            ?: "مستخدم"
        val peerColor = (conversation.participantColors[peerUid] ?: 0L).toInt().coerceIn(0, 7)

        _replyDraft.value = null
        _activeChat.value = ChatTarget(
            conversationId = conversation.id.ifBlank { canonicalConversationId(currentUserId, peerUid) },
            peerUid = peerUid,
            peerNumber = peerNumber,
            peerName = peerName,
            peerColorIndex = peerColor,
        )
    }

    fun closeChat() {
        _replyDraft.value = null
        _activeChat.value = null
    }

    fun setReplyDraft(message: ChatMessage, senderLabel: String) {
        _replyDraft.value = ReplyDraft(
            messageId = message.id,
            senderId = message.senderId,
            senderLabel = senderLabel,
            snippet = message.text.replace('\n', ' ').take(160),
        )
    }

    fun clearReplyDraft() {
        _replyDraft.value = null
    }

    fun sendMessage(rawText: String, onSuccess: () -> Unit = {}) {
        val target = _activeChat.value ?: return
        val myProfile = (myProfileState.value as? UiState.Success)?.data ?: run {
            _snackbarMessage.tryEmit("جاري تحميل ملفك الشخصي...")
            return
        }
        val cleanText = rawText.trim()
        if (cleanText.isEmpty() || _isSendingMessage.value) return
        val currentReply = _replyDraft.value

        viewModelScope.launch {
            _isSendingMessage.value = true
            repository.sendMessage(myProfile, target, cleanText, currentReply).fold(
                onSuccess = {
                    _replyDraft.value = null
                    onSuccess()
                },
                onFailure = { error ->
                    val msg = if (error is IllegalArgumentException) error.message.orEmpty()
                    else friendlyArabicFirestoreError(error)
                    _snackbarMessage.tryEmit(msg)
                },
            )
            _isSendingMessage.value = false
        }
    }

    fun markActiveConversationReadIfNeeded(messages: List<ChatMessage>) {
        val target = _activeChat.value ?: return
        val conversations = (conversationsState.value as? UiState.Success)?.data.orEmpty()
        val conv = conversations.firstOrNull { it.id == target.conversationId } ?: return
        val unreadCount = conv.unreadCounts[currentUserId] ?: 0L
        val unreadIds = messages
            .filter { it.senderId != currentUserId && currentUserId !in it.readBy && it.id.isNotBlank() }
            .map { it.id }

        if (unreadCount > 0L || unreadIds.isNotEmpty()) {
            viewModelScope.launch {
                repository.markConversationRead(
                    conversationId = target.conversationId,
                    unreadIncomingMessageIds = unreadIds,
                    clearConversationUnread = unreadCount > 0L,
                )
            }
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        val target = _activeChat.value ?: return
        val myExistingEmoji = message.reactions[currentUserId]
        viewModelScope.launch {
            repository.toggleReaction(
                conversationId = target.conversationId,
                messageId = message.id,
                emoji = emoji,
                currentMyEmoji = myExistingEmoji,
            ).onFailure { error ->
                _snackbarMessage.tryEmit(friendlyArabicFirestoreError(error))
            }
        }
    }

    fun deleteMessage(message: ChatMessage) {
        val target = _activeChat.value ?: return
        if (message.senderId != currentUserId) return
        viewModelScope.launch {
            repository.deleteMessage(target.conversationId, message.id).fold(
                onSuccess = { _snackbarMessage.tryEmit("تم حذف الرسالة.") },
                onFailure = { error -> _snackbarMessage.tryEmit(friendlyArabicFirestoreError(error)) },
            )
        }
    }

    fun saveContact(
        virtualNumber: String,
        contactUid: String,
        nickname: String,
        avatarColorIndex: Int,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.saveContact(
                virtualNumber = virtualNumber,
                contactUid = contactUid,
                nickname = nickname,
                avatarColorIndex = avatarColorIndex.toLong(),
            ).fold(
                onSuccess = {
                    // Update active chat header immediately if it matches this peer
                    val active = _activeChat.value
                    if (active != null && active.peerNumber == virtualNumber) {
                        _activeChat.value = active.copy(peerName = nickname.trim())
                    }
                    _snackbarMessage.tryEmit("تم حفظ جهة الاتصال.")
                    onComplete(true)
                },
                onFailure = { error ->
                    val msg = if (error is IllegalArgumentException) error.message.orEmpty()
                    else friendlyArabicFirestoreError(error)
                    _snackbarMessage.tryEmit(msg)
                    onComplete(false)
                },
            )
        }
    }

    fun deleteContact(virtualNumber: String) {
        viewModelScope.launch {
            repository.deleteContact(virtualNumber).fold(
                onSuccess = { _snackbarMessage.tryEmit("تم حذف جهة الاتصال.") },
                onFailure = { error -> _snackbarMessage.tryEmit(friendlyArabicFirestoreError(error)) },
            )
        }
    }

    fun updateProfile(
        displayName: String,
        aboutText: String,
        avatarColorIndex: Int,
        onDone: (Boolean) -> Unit = {},
    ) {
        val profile = (myProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.updateMyProfile(
                virtualNumber = profile.virtualNumber,
                displayName = displayName,
                aboutText = aboutText,
                avatarColorIndex = avatarColorIndex.toLong(),
            ).fold(
                onSuccess = {
                    _snackbarMessage.tryEmit("تم تحديث ملفك الشخصي.")
                    onDone(true)
                },
                onFailure = { error ->
                    val msg = if (error is IllegalArgumentException) error.message.orEmpty()
                    else friendlyArabicFirestoreError(error)
                    _snackbarMessage.tryEmit(msg)
                    onDone(false)
                },
            )
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }
}
