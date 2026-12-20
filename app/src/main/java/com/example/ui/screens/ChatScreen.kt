package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatMessage
import com.example.data.model.SegahSnapshot
import com.example.domain.JalaliCalendar
import com.example.domain.ScoringEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatar
import com.example.ui.components.reactionIcon
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.memberSlotColor

private val chatQuickReactions = listOf("👍", "❤️", "🔥", "⭐", "😄")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    snapshot: SegahSnapshot,
    onSendMessage: (String, String?, String, String) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onShareStats: () -> Unit,
    onDeleteMessage: (String) -> Unit,
    onReactMessage: (String, String) -> Unit
) {
    val p = LocalSegahPalette.current
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val meId = snapshot.user.memberId
    val isAdmin = snapshot.user.isAdmin

    var messageText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var actionTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var pendingLinkUrl by remember { mutableStateOf("") }
    var pendingLinkTitle by remember { mutableStateOf("") }

    val memberById = remember(snapshot.members) { snapshot.members.associateBy { it.id } }
    val reactionsByMsg = remember(snapshot.reactions) {
        snapshot.reactions.filter { it.targetType == "message" }.groupBy { it.targetId }
    }
    val dayKeysByMsgId = remember(snapshot.messages) {
        val cal = java.util.Calendar.getInstance()
        snapshot.messages.associate { m ->
            cal.timeInMillis = m.createdAt
            val key = String.format(
                java.util.Locale.US,
                "%04d-%02d-%02d",
                cal.get(java.util.Calendar.YEAR),
                cal.get(java.util.Calendar.MONTH) + 1,
                cal.get(java.util.Calendar.DAY_OF_MONTH)
            )
            m.id to key
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(snapshot.messages.size) {
        if (snapshot.messages.isNotEmpty()) {
            listState.scrollToItem(snapshot.messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.chatBackdrop)
    ) {
        // Messages stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (snapshot.messages.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        title = "گفت‌وگو هنوز شروع نشده",
                        subtitle = "اولین پیام یا آمار امروزت را در گروه بفرست."
                    )
                }
            } else {
                itemsIndexed(
                    items = snapshot.messages,
                    key = { _, msg -> msg.id }
                ) { index, msg ->
                    val prev = snapshot.messages.getOrNull(index - 1)
                    val next = snapshot.messages.getOrNull(index + 1)
                    val isMine = msg.senderId == meId
                    val isFirstInGroup = prev == null || prev.senderId != msg.senderId
                    val isLastInGroup = next == null || next.senderId != msg.senderId
                    val sender = memberById[msg.senderId]
                    val msgReactions = reactionsByMsg[msg.id].orEmpty()

                    val curDay = dayKeysByMsgId[msg.id].orEmpty()
                    val prevDay = prev?.let { dayKeysByMsgId[it.id] }

                    if (curDay.isNotEmpty() && curDay != prevDay) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = p.surface.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(99.dp)
                            ) {
                                Text(
                                    text = JalaliCalendar.formatShortPersianDate(curDay),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (isFirstInGroup) 6.dp else 1.dp),
                        horizontalAlignment = if (isMine) Alignment.Start else Alignment.End
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = if (isMine) Arrangement.Start else Arrangement.End
                        ) {
                            // Incoming avatar only on last message in a consecutive group (Telegram style)
                            if (!isMine) {
                                Spacer(modifier = Modifier.width(6.dp))
                            }

                            val bubbleShape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isMine && isLastInGroup) 5.dp else 18.dp,
                                bottomEnd = if (!isMine && isLastInGroup) 5.dp else 18.dp
                            )
                            val bubbleBg = if (isMine) p.bubbleOutBg else p.bubbleInBg
                            val bubbleTextColor = if (isMine) p.bubbleOutText else p.bubbleInText
                            val senderColor = memberSlotColor(sender?.slot ?: 1)

                            Column(
                                horizontalAlignment = if (isMine) Alignment.Start else Alignment.End
                            ) {
                                Surface(
                                    shape = bubbleShape,
                                    color = bubbleBg,
                                    shadowElevation = if (p.isDark) 0.dp else 0.5.dp,
                                    modifier = Modifier
                                        .widthIn(min = 76.dp, max = 290.dp)
                                        .clip(bubbleShape)
                                        .clickable { actionTarget = msg }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(
                                            start = 12.dp,
                                            end = 12.dp,
                                            top = 8.dp,
                                            bottom = 6.dp
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        if (!isMine && isFirstInGroup && sender != null) {
                                            Text(
                                                text = sender.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = senderColor
                                            )
                                        }

                                        if (!msg.replyToId.isNullOrBlank() && msg.replyPreviewText.isNotBlank()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        (if (isMine) p.primary else senderColor).copy(alpha = 0.12f)
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(3.dp)
                                                        .height(26.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(if (isMine) p.primary else senderColor)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Column {
                                                    if (msg.replySenderName.isNotBlank()) {
                                                        Text(
                                                            msg.replySenderName,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isMine) p.primary else senderColor,
                                                            maxLines = 1
                                                        )
                                                    }
                                                    Text(
                                                        msg.replyPreviewText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = bubbleTextColor.copy(alpha = 0.78f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        if (msg.messageType == "stats") {
                                            Text(
                                                text = "گزارش امروز",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = p.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        if (msg.text.isNotBlank()) {
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    lineHeight = 22.sp,
                                                    fontSize = 14.5.sp
                                                ),
                                                color = bubbleTextColor
                                            )
                                        }

                                        if (msg.linkUrl.isNotBlank() && ScoringEngine.isSafeWebUrl(msg.linkUrl)) {
                                            Text(
                                                text = msg.linkTitle.ifBlank { msg.linkUrl },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = p.primary,
                                                textDecoration = TextDecoration.Underline,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .clickable { runCatching { uriHandler.openUri(msg.linkUrl) } }
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.align(Alignment.End),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (msg.isEdited) {
                                                Text(
                                                    text = "ویرایش‌شده",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                    color = bubbleTextColor.copy(alpha = 0.5f)
                                                )
                                            }
                                            Text(
                                                text = JalaliCalendar.formatClockHHmm(msg.createdAt),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = bubbleTextColor.copy(alpha = 0.55f)
                                            )
                                        }
                                    }
                                }

                                // Show crisp vector reaction pills ONLY when reactions actually exist
                                if (msgReactions.isNotEmpty()) {
                                    val grouped = msgReactions.groupBy { it.emoji }
                                    Row(
                                        modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        grouped.forEach { (key, list) ->
                                            val reactedByMe = list.any { it.memberId == meId }
                                            Surface(
                                                onClick = { onReactMessage(msg.id, key) },
                                                shape = RoundedCornerShape(99.dp),
                                                color = if (reactedByMe) p.primarySoft else p.surface,
                                                shadowElevation = if (p.isDark) 0.dp else 0.5.dp,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = reactionIcon(key),
                                                        contentDescription = null,
                                                        tint = if (reactedByMe) p.primary else p.textSecondary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    if (list.size > 1) {
                                                        Text(
                                                            text = JalaliCalendar.toPersianDigits(list.size),
                                                            fontSize = 11.sp,
                                                            color = if (reactedByMe) p.primary else p.textPrimary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (!isMine) {
                                Spacer(modifier = Modifier.width(6.dp))
                                if (isLastInGroup && sender != null) {
                                    MemberAvatar(member = sender, size = 30.dp, showLivePulse = false)
                                } else {
                                    Spacer(modifier = Modifier.width(30.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Clean edit / reply preview strip
        if (editingMessage != null) {
            Surface(color = p.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "ویرایش پیام",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = p.primary
                        )
                        Text(
                            editingMessage!!.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = {
                        editingMessage = null
                        messageText = ""
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "لغو ویرایش", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        } else if (replyTarget != null) {
            val targetName = memberById[replyTarget!!.senderId]?.name.orEmpty()
            Surface(color = p.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(p.primary)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "پاسخ به $targetName",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = p.primary
                        )
                        Text(
                            replyTarget!!.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { replyTarget = null }) {
                        Icon(Icons.Filled.Close, contentDescription = "لغو پاسخ", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Clean single-row pill composer (like modern Telegram / WhatsApp)
        HorizontalDivider(thickness = 0.5.dp, color = p.border)
        Surface(color = p.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box {
                    IconButton(
                        onClick = { showAttachMenu = true },
                        modifier = Modifier.size(44.dp).testTag("chat_attach_button")
                    ) {
                        Icon(Icons.Outlined.AddCircleOutline, contentDescription = "پیوست", tint = p.textSecondary)
                    }
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("اشتراک آمار امروز") },
                            leadingIcon = { Icon(Icons.Outlined.BarChart, contentDescription = null, tint = p.primary) },
                            onClick = {
                                showAttachMenu = false
                                onShareStats()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("ارسال لینک") },
                            leadingIcon = { Icon(Icons.Outlined.Link, contentDescription = null, tint = p.primary) },
                            onClick = {
                                showAttachMenu = false
                                showLinkDialog = true
                            }
                        )
                    }
                }

                // Capsule message field
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp, max = 120.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(p.surfaceVariant)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (messageText.isEmpty()) {
                        Text(
                            "پیام...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = p.textSecondary
                        )
                    }
                    BasicTextField(
                        value = messageText,
                        onValueChange = { messageText = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.textPrimary),
                        cursorBrush = SolidColor(p.primary),
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_input")
                    )
                }

                val hasText = messageText.isNotBlank()
                FilledIconButton(
                    onClick = {
                        if (hasText) {
                            val targetEdit = editingMessage
                            if (targetEdit != null) {
                                onEditMessage(targetEdit.id, messageText)
                                editingMessage = null
                            } else {
                                onSendMessage(messageText, replyTarget?.id, "", "")
                                replyTarget = null
                            }
                            messageText = ""
                        }
                    },
                    enabled = hasText,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = p.primary,
                        contentColor = p.onPrimary,
                        disabledContainerColor = p.surfaceVariant,
                        disabledContentColor = p.textSecondary.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("chat_send_button")
                ) {
                    Icon(
                        if (editingMessage != null) Icons.Filled.Check else Icons.AutoMirrored.Filled.Send,
                        contentDescription = if (editingMessage != null) "ثبت ویرایش" else "ارسال پیام",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    // Message tap BottomSheet: clean vector reactions + Reply / Edit / Copy / Delete
    actionTarget?.let { msg ->
        val canEdit = msg.senderId == meId && msg.messageType != "stats"
        val canDelete = msg.senderId == meId || isAdmin
        ModalBottomSheet(
            onDismissRequest = { actionTarget = null },
            containerColor = p.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    chatQuickReactions.forEach { key ->
                        IconButton(
                            onClick = {
                                onReactMessage(msg.id, key)
                                actionTarget = null
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(p.surfaceVariant)
                        ) {
                            Icon(
                                imageVector = reactionIcon(key),
                                contentDescription = "واکنش",
                                tint = p.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                ListItem(
                    headlineContent = { Text("پاسخ به این پیام") },
                    leadingContent = { Icon(Icons.Outlined.Reply, contentDescription = null, tint = p.primary) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            editingMessage = null
                            replyTarget = msg
                            actionTarget = null
                        }
                )
                if (canEdit) {
                    ListItem(
                        headlineContent = { Text("ویرایش پیام") },
                        leadingContent = { Icon(Icons.Outlined.Edit, contentDescription = null, tint = p.primary) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                replyTarget = null
                                editingMessage = msg
                                messageText = msg.text
                                actionTarget = null
                            }
                    )
                }
                if (msg.text.isNotBlank()) {
                    ListItem(
                        headlineContent = { Text("کپی متن") },
                        leadingContent = { Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = p.textPrimary) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(msg.text))
                                actionTarget = null
                            }
                    )
                }
                if (canDelete) {
                    ListItem(
                        headlineContent = { Text("حذف پیام", color = p.danger) },
                        leadingContent = { Icon(Icons.Outlined.Delete, contentDescription = null, tint = p.danger) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onDeleteMessage(msg.id)
                                actionTarget = null
                            }
                    )
                }
            }
        }
    }

    if (showLinkDialog) {
        AlertDialog(
            onDismissRequest = { showLinkDialog = false },
            containerColor = p.surface,
            title = { Text("ارسال لینک در چت") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pendingLinkTitle,
                        onValueChange = { pendingLinkTitle = it },
                        label = { Text("عنوان لینک") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pendingLinkUrl,
                        onValueChange = { pendingLinkUrl = it },
                        label = { Text("نشانی (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pendingLinkUrl.isNotBlank()) {
                            onSendMessage(messageText, replyTarget?.id, pendingLinkUrl, pendingLinkTitle)
                            messageText = ""
                            replyTarget = null
                            pendingLinkUrl = ""
                            pendingLinkTitle = ""
                            showLinkDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("ارسال") }
            },
            dismissButton = {
                TextButton(onClick = { showLinkDialog = false }) { Text("انصراف") }
            }
        )
    }
}
