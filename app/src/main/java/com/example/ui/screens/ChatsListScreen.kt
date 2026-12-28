package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.Conversation
import com.example.data.SavedContact
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.formatConversationTimestamp
import com.example.ui.components.AvatarBadge
import com.example.ui.components.EmptyIllustrationState
import com.example.ui.components.HeaderVirtualNumberChip
import com.example.ui.components.LtrMonoNumberText
import com.example.ui.theme.LocalChatColors

@Composable
fun ChatsListScreen(
    currentUserId: String,
    myProfile: UserProfile?,
    conversationsState: UiState<List<Conversation>>,
    savedContacts: List<SavedContact>,
    selectedConversationId: String?,
    onConversationClick: (Conversation) -> Unit,
    onNewChatClick: () -> Unit,
    onCopyMyNumber: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chatColors = LocalChatColors.current
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Emerald Header Bar
            Surface(
                color = chatColors.headerContainer,
                contentColor = chatColors.onHeaderContainer,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "بَريدك",
                                style = MaterialTheme.typography.headlineMedium,
                                color = chatColors.onHeaderContainer,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "رسائل نصية بأرقام افتراضية",
                                style = MaterialTheme.typography.labelSmall,
                                color = chatColors.onHeaderContainer.copy(alpha = 0.78f),
                            )
                        }

                        if (myProfile != null && myProfile.virtualNumber.isNotBlank()) {
                            HeaderVirtualNumberChip(
                                virtualNumber = myProfile.virtualNumber,
                                onClick = { onCopyMyNumber(myProfile.virtualNumber) },
                                modifier = Modifier.testTag("header_number_chip"),
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        IconButton(
                            onClick = {
                                if (searchExpanded) {
                                    searchExpanded = false
                                    searchQuery = ""
                                } else {
                                    searchExpanded = true
                                }
                            },
                            modifier = Modifier.testTag("search_chats_button"),
                        ) {
                            Icon(
                                imageVector = if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (searchExpanded) "إغلاق البحث" else "بحث في المحادثات",
                                tint = chatColors.onHeaderContainer,
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = searchExpanded,
                        enter = expandVertically(),
                        exit = shrinkVertically(),
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = "ابحث بالاسم أو بالرقم (6 أرقام)...",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "مسح البحث",
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 4.dp)
                                .testTag("search_chats_input"),
                        )
                    }
                }
            }

            // Conversations Body
            when (conversationsState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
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
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = conversationsState.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onNewChatClick) {
                                Text("بدء محادثة برقم")
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    val allConversations = conversationsState.data
                    val filtered = remember(allConversations, savedContacts, searchQuery) {
                        val q = searchQuery.trim().lowercase()
                        if (q.isEmpty()) {
                            allConversations
                        } else {
                            allConversations.filter { conv ->
                                val peerUid = conv.participantUids.firstOrNull { it != currentUserId }
                                val peerNum = peerUid?.let { conv.participantNumbers[it] }.orEmpty()
                                val contactName = savedContacts.firstOrNull { it.virtualNumber == peerNum }?.nickname.orEmpty()
                                val peerName = peerUid?.let { conv.participantNames[it] }.orEmpty()
                                peerNum.contains(q) ||
                                    peerName.lowercase().contains(q) ||
                                    contactName.lowercase().contains(q) ||
                                    conv.lastMessageText.lowercase().contains(q)
                            }
                        }
                    }

                    if (allConversations.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyIllustrationState(
                                drawableRes = R.drawable.img_empty_chats,
                                contentDescription = "لا توجد محادثات بعد",
                                title = "صندوق رسائلك جاهز",
                                subtitle = "ابدأ أول محادثة بإدخال الرقم الافتراضي ذي الـ 6 أرقام لصديقك.",
                                action = {
                                    Button(
                                        onClick = onNewChatClick,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("empty_start_chat_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddComment,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("محادثة جديدة")
                                    }
                                },
                            )
                        }
                    } else if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "لا توجد نتائج مطابقة للبحث",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onNewChatClick,
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("ابحث برقم افتراضي جديد")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 92.dp),
                        ) {
                            items(
                                items = filtered,
                                key = { it.id },
                            ) { conv ->
                                val peerUid = conv.participantUids.firstOrNull { it != currentUserId }.orEmpty()
                                val peerNumber = conv.participantNumbers[peerUid].orEmpty()
                                val contactNickname = savedContacts.firstOrNull { it.virtualNumber == peerNumber }?.nickname
                                val displayName = contactNickname
                                    ?: conv.participantNames[peerUid]?.takeIf { it.isNotBlank() }
                                    ?: "مستخدم"
                                val colorIndex = (conv.participantColors[peerUid] ?: 0L).toInt()
                                val unreadCount = conv.unreadCounts[currentUserId] ?: 0L
                                val isSelected = selectedConversationId == conv.id

                                ConversationRow(
                                    displayName = displayName,
                                    virtualNumber = peerNumber,
                                    colorIndex = colorIndex,
                                    lastMessageText = conv.lastMessageText,
                                    isLastFromMe = conv.lastMessageSenderId == currentUserId,
                                    timestampText = formatConversationTimestamp(conv.lastMessageAt),
                                    unreadCount = unreadCount,
                                    isSelected = isSelected,
                                    onClick = { onConversationClick(conv) },
                                )
                                HorizontalDivider(
                                    color = chatColors.subtleDivider,
                                    modifier = Modifier.padding(start = 78.dp, end = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // FAB to start a new 6-digit chat
        FloatingActionButton(
            onClick = onNewChatClick,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp)
                .testTag("new_chat_fab"),
        ) {
            Icon(
                imageVector = Icons.Rounded.AddComment,
                contentDescription = "محادثة جديدة برقم افتراضي",
            )
        }
    }
}

@Composable
private fun ConversationRow(
    displayName: String,
    virtualNumber: String,
    colorIndex: Int,
    lastMessageText: String,
    isLastFromMe: Boolean,
    timestampText: String,
    unreadCount: Long,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val chatColors = LocalChatColors.current
    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarBadge(
            name = displayName,
            colorIndex = colorIndex,
            size = 52.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (virtualNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        LtrMonoNumberText(
                            virtualNumber = virtualNumber,
                            fontSize = 10.sp,
                            letterSpacing = 0.4.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = timestampText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unreadCount > 0L) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isLastFromMe) {
                    Icon(
                        imageVector = if (unreadCount == 0L) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = lastMessageText.ifBlank { "ابدأ المحادثة الآن" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unreadCount > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(chatColors.unreadBadge)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                            color = chatColors.onUnreadBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
