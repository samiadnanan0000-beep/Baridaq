package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.ChatMessage
import com.example.data.ChatTarget
import com.example.data.QuickReactionEmojis
import com.example.data.ReplyDraft
import com.example.data.UiState
import com.example.data.formatDateSeparator
import com.example.data.formatMessageClock
import com.example.data.isSameDay
import com.example.ui.components.AvatarBadge
import com.example.ui.components.LtrMonoNumberText
import com.example.ui.theme.LocalChatColors

@Composable
fun ChatRoomScreen(
    currentUserId: String,
    target: ChatTarget,
    messagesState: UiState<List<ChatMessage>>,
    replyDraft: ReplyDraft?,
    isSending: Boolean,
    isContactSaved: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSendMessage: (String, () -> Unit) -> Unit,
    onReplySelected: (ChatMessage, String) -> Unit,
    onClearReply: () -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onCopyMessage: (String) -> Unit,
    onSavePeerContact: (String) -> Unit,
    onMessagesObserved: (List<ChatMessage>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chatColors = LocalChatColors.current
    var draftText by remember(target.conversationId) { mutableStateOf("") }
    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var showSaveContactDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    BackHandler(enabled = showBackButton) {
        onBack()
    }

    val loadedMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(loadedMessages.size, target.conversationId) {
        if (loadedMessages.isNotEmpty()) {
            onMessagesObserved(loadedMessages)
            listState.animateScrollToItem(loadedMessages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(chatColors.chatCanvas)
            .imePadding(),
    ) {
        // Chat Top Bar
        Surface(
            color = chatColors.headerContainer,
            contentColor = chatColors.onHeaderContainer,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "رجوع",
                            tint = chatColors.onHeaderContainer,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                AvatarBadge(
                    name = target.peerName,
                    colorIndex = target.peerColorIndex,
                    size = 42.dp,
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.peerName,
                        style = MaterialTheme.typography.titleMedium,
                        color = chatColors.onHeaderContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LtrMonoNumberText(
                        virtualNumber = target.peerNumber,
                        color = chatColors.onHeaderContainer.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Normal,
                    )
                }

                if (!isContactSaved && target.peerNumber.isNotBlank()) {
                    IconButton(
                        onClick = { showSaveContactDialog = true },
                        modifier = Modifier.testTag("chat_save_contact_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = "حفظ الرقم في جهات الاتصال",
                            tint = chatColors.onHeaderContainer,
                        )
                    }
                }
            }
        }

        // Messages Wallpaper List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .drawBehind {
                    val step = 34.dp.toPx()
                    val dotRadius = 1.6.dp.toPx()
                    val tint = chatColors.chatPatternTint
                    var y = step / 2f
                    var rowIdx = 0
                    while (y < size.height) {
                        val xOffset = if (rowIdx % 2 == 0) 0f else step / 2f
                        var x = xOffset
                        while (x < size.width) {
                            drawCircle(color = tint, radius = dotRadius, center = Offset(x, y))
                            x += step
                        }
                        y += step
                        rowIdx++
                    }
                },
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = messagesState.message,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                is UiState.Success -> {
                    val messages = messagesState.data
                    if (messages.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                tonalElevation = 1.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "محادثة نصية خاصة بينك وبين ${target.peerName}. أرسل أول رسالة!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(
                                items = messages,
                                key = { _, msg -> msg.id },
                            ) { index, message ->
                                val showDateHeader = index == 0 ||
                                    !isSameDay(messages[index - 1].createdAt, message.createdAt)
                                if (showDateHeader) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                            tonalElevation = 1.dp,
                                        ) {
                                            Text(
                                                text = formatDateSeparator(message.createdAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }

                                val isMine = message.senderId == currentUserId
                                val isReadByPeer = isMine && message.readBy.any { it != currentUserId }
                                val replyAuthor = if (message.replyToSenderId == currentUserId) {
                                    "أنت"
                                } else {
                                    target.peerName
                                }

                                MessageBubbleItem(
                                    message = message,
                                    isMine = isMine,
                                    isReadByPeer = isReadByPeer,
                                    currentUserId = currentUserId,
                                    replyAuthorLabel = replyAuthor,
                                    onLongClick = { selectedMessageForActions = message },
                                    onReactionChipClick = { emoji ->
                                        onToggleReaction(message, emoji)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Composer area (Reply preview + Input row)
        Surface(
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                AnimatedVisibility(
                    visible = replyDraft != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    if (replyDraft != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.primary),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = replyDraft.senderLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = replyDraft.snippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = onClearReply,
                                    modifier = Modifier.testTag("cancel_reply_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "إلغاء الرد",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { if (it.length <= 2000) draftText = it },
                        placeholder = {
                            Text(
                                text = "اكتب رسالة...",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        maxLines = 5,
                        shape = RoundedCornerShape(26.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("message_input_field"),
                    )

                    val canSend = draftText.isNotBlank() && !isSending
                    Surface(
                        shape = CircleShape,
                        color = if (canSend) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canSend) {
                                val textToSend = draftText
                                onSendMessage(textToSend) {
                                    draftText = ""
                                }
                            }
                            .testTag("send_message_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isSending) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "إرسال الرسالة",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Action & Emoji Reaction Dialog
    selectedMessageForActions?.let { msg ->
        MessageActionsDialog(
            message = msg,
            isMine = msg.senderId == currentUserId,
            myReaction = msg.reactions[currentUserId],
            onSelectEmoji = { emoji ->
                onToggleReaction(msg, emoji)
                selectedMessageForActions = null
            },
            onReply = {
                val label = if (msg.senderId == currentUserId) "أنت" else target.peerName
                onReplySelected(msg, label)
                selectedMessageForActions = null
            },
            onCopy = {
                onCopyMessage(msg.text)
                selectedMessageForActions = null
            },
            onDelete = {
                onDeleteMessage(msg)
                selectedMessageForActions = null
            },
            onDismiss = { selectedMessageForActions = null },
        )
    }

    if (showSaveContactDialog) {
        var nickInput by remember { mutableStateOf(target.peerName) }
        AlertDialog(
            onDismissRequest = { showSaveContactDialog = false },
            title = { Text("حفظ في جهات الاتصال") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LtrMonoNumberText(
                        virtualNumber = target.peerNumber,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp,
                    )
                    OutlinedTextField(
                        value = nickInput,
                        onValueChange = { if (it.length <= 40) nickInput = it },
                        label = { Text("الاسم المخصص") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nickInput.isNotBlank(),
                    onClick = {
                        onSavePeerContact(nickInput.trim())
                        showSaveContactDialog = false
                    },
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveContactDialog = false }) {
                    Text("إلغاء")
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubbleItem(
    message: ChatMessage,
    isMine: Boolean,
    isReadByPeer: Boolean,
    currentUserId: String,
    replyAuthorLabel: String,
    onLongClick: () -> Unit,
    onReactionChipClick: (String) -> Unit,
) {
    val chatColors = LocalChatColors.current
    val bubbleColor = if (isMine) chatColors.outgoingBubble else chatColors.incomingBubble
    val bubbleShape = if (isMine) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    } else {
        RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    }

    val groupedReactions = remember(message.reactions) {
        message.reactions.values
            .groupingBy { it }
            .eachCount()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.Start else Alignment.End,
    ) {
        Surface(
            shape = bubbleShape,
            color = bubbleColor,
            shadowElevation = 1.dp,
            modifier = Modifier
                .widthIn(min = 90.dp, max = 300.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongClick,
                ),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!message.replyToText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = replyAuthorLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = message.replyToText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = formatMessageClock(message.createdAt),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    )
                    if (isMine) {
                        Icon(
                            imageVector = if (isReadByPeer) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                            contentDescription = if (isReadByPeer) "تمت القراءة" else "تم الإرسال",
                            tint = if (isReadByPeer) {
                                chatColors.readTick
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            },
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        if (groupedReactions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp, start = 6.dp, end = 6.dp),
            ) {
                groupedReactions.forEach { (emoji, count) ->
                    val iReacted = message.reactions[currentUserId] == emoji
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (iReacted) chatColors.reactionChipSelected else chatColors.reactionChip,
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { onReactionChipClick(emoji) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(text = emoji, fontSize = 14.sp)
                            if (count > 1) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageActionsDialog(
    message: ChatMessage,
    isMine: Boolean,
    myReaction: String?,
    onSelectEmoji: (String) -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val chatColors = LocalChatColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Floating Emoji Bar
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickReactionEmojis.forEach { emoji ->
                        val selected = myReaction == emoji
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(
                                    if (selected) chatColors.reactionChipSelected else Color.Transparent
                                )
                                .clickable { onSelectEmoji(emoji) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = emoji, fontSize = 24.sp)
                        }
                    }
                }
            }

            // Action Menu Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(0.86f),
            ) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    ActionMenuRow(
                        icon = Icons.AutoMirrored.Rounded.Reply,
                        label = "رد على الرسالة",
                        onClick = onReply,
                    )
                    HorizontalDivider(color = chatColors.subtleDivider)
                    ActionMenuRow(
                        icon = Icons.Rounded.ContentCopy,
                        label = "نسخ النص",
                        onClick = onCopy,
                    )
                    if (isMine) {
                        HorizontalDivider(color = chatColors.subtleDivider)
                        ActionMenuRow(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "حذف الرسالة",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = onDelete,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = tint,
        )
    }
}
