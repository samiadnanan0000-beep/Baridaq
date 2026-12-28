package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.BareedakRepository
import com.example.data.ThemeMode
import com.example.data.UiState
import com.example.data.formatVirtualNumber
import com.example.data.signOutUser
import com.example.ui.components.EmptyIllustrationState
import com.example.ui.theme.LocalChatColors
import com.example.viewmodel.MainViewModel

private enum class HomeTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    CHATS("المحادثات", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "tab_chats"),
    DIRECTORY("رقمي وجهاتي", Icons.Rounded.Dialpad, Icons.Outlined.Dialpad, "tab_directory"),
    SETTINGS("الإعدادات", Icons.Rounded.Settings, Icons.Outlined.Settings, "tab_settings"),
}

@Composable
fun MainAppScaffold(
    currentUserId: String,
    displayNameHint: String?,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val mainViewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                MainViewModel(
                    currentUserId = currentUserId,
                    displayNameHint = displayNameHint,
                    repository = BareedakRepository(context.applicationContext),
                )
            }
        },
    )

    val isProvisioning by mainViewModel.isProvisioningNumber.collectAsStateWithLifecycle()
    val provisionError by mainViewModel.provisionError.collectAsStateWithLifecycle()
    val showWelcome by mainViewModel.showWelcomeNumber.collectAsStateWithLifecycle()
    val newlyAssignedNumber by mainViewModel.newlyAssignedNumber.collectAsStateWithLifecycle()
    val myProfileState by mainViewModel.myProfileState.collectAsStateWithLifecycle()
    val conversationsState by mainViewModel.conversationsState.collectAsStateWithLifecycle()
    val contactsState by mainViewModel.contactsState.collectAsStateWithLifecycle()
    val activeChat by mainViewModel.activeChat.collectAsStateWithLifecycle()
    val messagesState by mainViewModel.messagesState.collectAsStateWithLifecycle()
    val replyDraft by mainViewModel.replyDraft.collectAsStateWithLifecycle()
    val lookupState by mainViewModel.lookupState.collectAsStateWithLifecycle()
    val isSending by mainViewModel.isSendingMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(HomeTab.CHATS) }
    var showNewChatSheet by remember { mutableStateOf(false) }

    LaunchedEffect(mainViewModel) {
        mainViewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val copyText: (String, String) -> Unit = { text, toast ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Bareedak", text))
        mainViewModel.notifyMessage(toast)
    }

    val shareVirtualNumber: (String) -> Unit = { number ->
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "راسلني على تطبيق بَريدك عبر رقمي الافتراضي: ${formatVirtualNumber(number)}"
            )
        }
        context.startActivity(Intent.createChooser(sendIntent, "مشاركة رقمك في بَريدك"))
    }

    val myProfile = (myProfileState as? UiState.Success)?.data
    val savedContacts = (contactsState as? UiState.Success)?.data.orEmpty()

    if (isProvisioning && myProfile == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "جاري تجهيز رقمك الافتراضي...",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        return
    }

    if (provisionError != null && myProfile == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = provisionError.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { mainViewModel.ensureProfileInitialized() },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("إعادة المحاولة")
                }
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        val chatColors = LocalChatColors.current

        if (!isExpanded && activeChat != null) {
            val chatTarget = activeChat!!
            val isSaved = savedContacts.any { it.virtualNumber == chatTarget.peerNumber }
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                ChatRoomScreen(
                    currentUserId = currentUserId,
                    target = chatTarget,
                    messagesState = messagesState,
                    replyDraft = replyDraft,
                    isSending = isSending,
                    isContactSaved = isSaved,
                    showBackButton = true,
                    onBack = { mainViewModel.closeChat() },
                    onSendMessage = { text, clear -> mainViewModel.sendMessage(text, clear) },
                    onReplySelected = { msg, label -> mainViewModel.setReplyDraft(msg, label) },
                    onClearReply = { mainViewModel.clearReplyDraft() },
                    onToggleReaction = { msg, emoji -> mainViewModel.toggleReaction(msg, emoji) },
                    onDeleteMessage = { msg -> mainViewModel.deleteMessage(msg) },
                    onCopyMessage = { txt -> copyText(txt, "تم نسخ الرسالة.") },
                    onSavePeerContact = { nick ->
                        mainViewModel.saveContact(
                            virtualNumber = chatTarget.peerNumber,
                            contactUid = chatTarget.peerUid,
                            nickname = nick,
                            avatarColorIndex = chatTarget.peerColorIndex,
                        )
                    },
                    onMessagesObserved = { msgs -> mainViewModel.markActiveConversationReadIfNeeded(msgs) },
                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding().coerceAtMost(0.dp)),
                )
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isExpanded) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp,
                        ) {
                            HomeTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding()),
                ) {
                    if (isExpanded) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            Spacer(modifier = Modifier.height(16.dp))
                            HomeTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                        VerticalDivider(color = chatColors.subtleDivider)
                    }

                    val primaryPaneModifier = if (isExpanded && currentTab == HomeTab.CHATS) {
                        Modifier.width(380.dp).fillMaxHeight()
                    } else {
                        Modifier.weight(1f).fillMaxHeight()
                    }

                    Box(modifier = primaryPaneModifier) {
                        when (currentTab) {
                            HomeTab.CHATS -> {
                                ChatsListScreen(
                                    currentUserId = currentUserId,
                                    myProfile = myProfile,
                                    conversationsState = conversationsState,
                                    savedContacts = savedContacts,
                                    selectedConversationId = activeChat?.conversationId,
                                    onConversationClick = { conv ->
                                        mainViewModel.openConversation(conv, savedContacts)
                                    },
                                    onNewChatClick = {
                                        mainViewModel.resetLookup()
                                        showNewChatSheet = true
                                    },
                                    onCopyMyNumber = { num ->
                                        copyText(num, "تم نسخ رقمك: ${formatVirtualNumber(num)}")
                                    },
                                )
                            }

                            HomeTab.DIRECTORY -> {
                                DirectoryScreen(
                                    myProfile = myProfile,
                                    contactsState = contactsState,
                                    onCopyMyNumber = { num ->
                                        copyText(num, "تم نسخ رقمك: ${formatVirtualNumber(num)}")
                                    },
                                    onShareMyNumber = shareVirtualNumber,
                                    onOpenNewChatSheet = {
                                        mainViewModel.resetLookup()
                                        showNewChatSheet = true
                                    },
                                    onMessageContact = { contact ->
                                        mainViewModel.openChatWithContact(contact)
                                        currentTab = HomeTab.CHATS
                                    },
                                    onRenameContact = { contact, newName ->
                                        mainViewModel.saveContact(
                                            virtualNumber = contact.virtualNumber,
                                            contactUid = contact.contactUid,
                                            nickname = newName,
                                            avatarColorIndex = contact.avatarColorIndex.toInt(),
                                        )
                                    },
                                    onDeleteContact = { contact ->
                                        mainViewModel.deleteContact(contact.virtualNumber)
                                    },
                                )
                            }

                            HomeTab.SETTINGS -> {
                                SettingsScreen(
                                    myProfile = myProfile,
                                    themeMode = themeMode,
                                    onThemeModeChange = onThemeModeChange,
                                    onSaveProfile = { name, about, colorIdx ->
                                        mainViewModel.updateProfile(name, about, colorIdx)
                                    },
                                    onSignOut = {
                                        mainViewModel.closeChat()
                                        signOutUser(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onSignOutComplete = onSignedOut,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    // Expanded List-Detail Chat Pane
                    if (isExpanded && currentTab == HomeTab.CHATS) {
                        VerticalDivider(color = chatColors.subtleDivider)
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            val chatTarget = activeChat
                            if (chatTarget != null) {
                                val isSaved = savedContacts.any { it.virtualNumber == chatTarget.peerNumber }
                                ChatRoomScreen(
                                    currentUserId = currentUserId,
                                    target = chatTarget,
                                    messagesState = messagesState,
                                    replyDraft = replyDraft,
                                    isSending = isSending,
                                    isContactSaved = isSaved,
                                    showBackButton = false,
                                    onBack = { mainViewModel.closeChat() },
                                    onSendMessage = { text, clear -> mainViewModel.sendMessage(text, clear) },
                                    onReplySelected = { msg, label -> mainViewModel.setReplyDraft(msg, label) },
                                    onClearReply = { mainViewModel.clearReplyDraft() },
                                    onToggleReaction = { msg, emoji -> mainViewModel.toggleReaction(msg, emoji) },
                                    onDeleteMessage = { msg -> mainViewModel.deleteMessage(msg) },
                                    onCopyMessage = { txt -> copyText(txt, "تم نسخ الرسالة.") },
                                    onSavePeerContact = { nick ->
                                        mainViewModel.saveContact(
                                            virtualNumber = chatTarget.peerNumber,
                                            contactUid = chatTarget.peerUid,
                                            nickname = nick,
                                            avatarColorIndex = chatTarget.peerColorIndex,
                                        )
                                    },
                                    onMessagesObserved = { msgs ->
                                        mainViewModel.markActiveConversationReadIfNeeded(msgs)
                                    },
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    EmptyIllustrationState(
                                        drawableRes = R.drawable.img_empty_chats,
                                        contentDescription = "اختر محادثة",
                                        title = "اختر محادثة للبدء",
                                        subtitle = "اضغط على أي محادثة أو ابدأ دردشة جديدة برمز من 6 أرقام.",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewChatSheet) {
        NewChatSheet(
            lookupState = lookupState,
            onLookup = { raw -> mainViewModel.lookupNumber(raw) },
            onStartChat = { entry ->
                val savedNick = savedContacts.firstOrNull { it.virtualNumber == entry.virtualNumber }?.nickname
                showNewChatSheet = false
                mainViewModel.resetLookup()
                mainViewModel.openChatWithEntry(entry, savedNick)
                currentTab = HomeTab.CHATS
            },
            onSaveAndChat = { entry ->
                mainViewModel.saveContact(
                    virtualNumber = entry.virtualNumber,
                    contactUid = entry.uid,
                    nickname = entry.displayName,
                    avatarColorIndex = entry.avatarColorIndex.toInt(),
                )
                showNewChatSheet = false
                mainViewModel.resetLookup()
                mainViewModel.openChatWithEntry(entry, entry.displayName)
                currentTab = HomeTab.CHATS
            },
            onDismiss = {
                showNewChatSheet = false
                mainViewModel.resetLookup()
            },
        )
    }

    if (showWelcome && !newlyAssignedNumber.isNullOrBlank()) {
        WelcomeNumberDialog(
            virtualNumber = newlyAssignedNumber.orEmpty(),
            onCopy = {
                val num = newlyAssignedNumber.orEmpty()
                copyText(num, "تم نسخ رقمك: ${formatVirtualNumber(num)}")
            },
            onShare = {
                shareVirtualNumber(newlyAssignedNumber.orEmpty())
            },
            onDismiss = { mainViewModel.dismissWelcomeNumber() },
        )
    }
}
