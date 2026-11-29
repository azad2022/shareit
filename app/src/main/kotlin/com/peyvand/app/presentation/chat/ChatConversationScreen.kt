package com.peyvand.app.presentation.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import com.peyvand.app.R
import com.peyvand.core.designsystem.theme.PeyvandColors
import com.peyvand.core.domain.chat.ChatMessage
import com.peyvand.core.domain.chat.ChatMessageDeliveryState
import com.peyvand.core.domain.chat.ChatMessageDirection
import com.peyvand.core.transfer.session.ChatAttachmentDirection
import com.peyvand.core.transfer.session.ChatAttachmentStatus
import com.peyvand.core.transfer.session.ChatAttachmentTransfer
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatConversationScreen(
    state: ChatConversationUiState,
    onBack: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSendAttachments: (List<String>) -> Unit,
    onCancelAttachment: (String) -> Unit,
    onSendMessage: suspend (String) -> ChatSendResult,
) {
    var draft by rememberSaveable(state.peer?.identityId?.sha256Fingerprint) {
        mutableStateOf("")
    }
    var attachmentPickerOpen by rememberSaveable { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val backDescription = stringResource(R.string.action_back)
    val attachmentDescription = stringResource(R.string.chat_accessibility_attachment)
    val sendDescription = stringResource(R.string.chat_accessibility_send)

    val photosPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_ATTACHMENTS_PER_SELECTION),
    ) { uris ->
        if (uris.isNotEmpty()) onSendAttachments(uris.map { it.toString() })
    }

    val documentsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) onSendAttachments(uris.map { it.toString() })
    }

    val timeline = remember(state.messages, state.attachmentTransfers) {
        buildList<TimelineEntry> {
            state.messages.forEach { add(TimelineEntry.MessageEntry(it)) }
            state.attachmentTransfers.forEach { add(TimelineEntry.AttachmentEntry(it)) }
        }.sortedWith(
            compareBy<TimelineEntry> { it.createdAtEpochMillis }
                .thenBy { if (it is TimelineEntry.MessageEntry) 0 else 1 },
        )
    }

    LaunchedEffect(timeline.lastOrNull()?.key) {
        if (timeline.isNotEmpty()) {
            listState.animateScrollToItem(timeline.lastIndex)
        }
    }

    fun submitDraft() {
        val content = draft
        if (sending || content.isBlank()) return
        sending = true
        scope.launch {
            try {
                if (onSendMessage(content) == ChatSendResult.Saved && draft == content) {
                    draft = ""
                }
            } finally {
                sending = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PeyvandColors.Background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics {
                    contentDescription = backDescription
                },
            ) {
                PeyvandChatIcon(PeyvandChatIconType.BACK, PeyvandColors.OnSurface, Modifier.size(22.dp))
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(PeyvandColors.PrimaryBlueContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = state.peer?.displayName?.firstOrNull()?.uppercase() ?: "•",
                    color = PeyvandColors.PrimaryBlue,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = state.peer?.displayName ?: stringResource(R.string.chat_conversation_title),
                    color = PeyvandColors.OnSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        state.isConnected && state.isFileTransferReady ->
                            stringResource(R.string.chat_status_connected_file_ready)
                        state.isConnected && state.isFileTransferFailed ->
                            stringResource(R.string.chat_attachment_channel_failed)
                        state.isConnected ->
                            stringResource(R.string.chat_attachment_channel_loading)
                        state.isConnectedToDifferentPeer ->
                            stringResource(R.string.chat_status_other_peer_connected)
                        else ->
                            stringResource(R.string.chat_status_not_connected)
                    },
                    color = if (state.isConnected && state.isFileTransferReady && !state.isAttachmentQueueFull) {
                        PeyvandColors.Success
                    } else {
                        PeyvandColors.OnSurfaceVariant
                    },
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }

            TextButton(
                onClick = onDisconnect,
                enabled = state.isConnected,
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.chat_disconnect),
                    color = if (state.isConnected) PeyvandColors.PrimaryBlue else PeyvandColors.OnSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }

        conversationStatusMessage(state)?.let { message ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = PeyvandColors.PrimaryBlueContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.weight(1f),
                        color = PeyvandColors.OnSurface,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!state.isConnected) {
                        TextButton(
                            onClick = onConnect,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.chat_connect_action))
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (timeline.isEmpty()) {
                    item(key = "empty-conversation") {
                        EmptyConversationMessage()
                    }
                }
                items(
                    items = timeline,
                    key = TimelineEntry::key,
                ) { entry ->
                    when (entry) {
                        is TimelineEntry.MessageEntry -> MessageBubble(entry.message)
                        is TimelineEntry.AttachmentEntry -> AttachmentBubble(
                            transfer = entry.transfer,
                            onCancel = { onCancelAttachment(entry.transfer.id) },
                        )
                    }
                }
            }
        }

        Surface(
            color = Color.White,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                IconButton(
                    onClick = { attachmentPickerOpen = true },
                    enabled = state.isConnected && state.isFileTransferReady && !state.isAttachmentQueueFull,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = if (state.isConnected && state.isFileTransferReady) {
                                PeyvandColors.PrimaryBlueContainer
                            } else {
                                PeyvandColors.SurfaceVariant
                            },
                            shape = CircleShape,
                        )
                        .semantics {
                            contentDescription = attachmentDescription
                        },
                ) {
                    PeyvandChatIcon(
                        PeyvandChatIconType.ATTACHMENT,
                        if (state.isConnected && state.isFileTransferReady) {
                            PeyvandColors.PrimaryBlue
                        } else {
                            PeyvandColors.OnSurfaceVariant
                        },
                        Modifier.size(23.dp),
                    )
                }

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 2.dp),
                    placeholder = {
                        Text(stringResource(R.string.chat_composer_placeholder))
                    },
                    shape = RoundedCornerShape(22.dp),
                    minLines = 1,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                )

                IconButton(
                    onClick = ::submitDraft,
                    enabled = draft.isNotBlank() && !sending,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = if (draft.isNotBlank() && !sending) {
                                PeyvandColors.PrimaryBlue
                            } else {
                                PeyvandColors.Outline
                            },
                            shape = CircleShape,
                        )
                        .semantics {
                            contentDescription = sendDescription
                        },
                ) {
                    PeyvandChatIcon(PeyvandChatIconType.SEND, Color.White, Modifier.size(21.dp))
                }
            }
        }
    }

    if (attachmentPickerOpen) {
        ModalBottomSheet(
            onDismissRequest = { attachmentPickerOpen = false },
            containerColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.chat_attachment_picker_title),
                    color = PeyvandColors.OnSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    onClick = {
                        attachmentPickerOpen = false
                        photosPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp),
                    color = PeyvandColors.SurfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            stringResource(R.string.chat_attachment_photos_videos),
                            color = PeyvandColors.OnSurface,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            stringResource(R.string.chat_attachment_picker_media_hint),
                            color = PeyvandColors.OnSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Surface(
                    onClick = {
                        attachmentPickerOpen = false
                        documentsPicker.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp),
                    color = PeyvandColors.SurfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            stringResource(R.string.chat_attachment_files),
                            color = PeyvandColors.OnSurface,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            stringResource(R.string.chat_attachment_picker_files_hint),
                            color = PeyvandColors.OnSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

private sealed interface TimelineEntry {
    val key: String
    val createdAtEpochMillis: Long

    data class MessageEntry(val message: ChatMessage) : TimelineEntry {
        override val key: String = "message:" + message.id.value
        override val createdAtEpochMillis: Long = message.createdAtEpochMillis
    }

    data class AttachmentEntry(val transfer: ChatAttachmentTransfer) : TimelineEntry {
        override val key: String = "attachment:" + transfer.id
        override val createdAtEpochMillis: Long = transfer.createdAtEpochMillis
    }
}

@Composable
private fun EmptyConversationMessage() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 20.dp),
        color = Color.White.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
    ) {
        Text(
            text = stringResource(R.string.chat_empty_conversation_body),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            color = PeyvandColors.OnSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun conversationStatusMessage(state: ChatConversationUiState): String? {
    return when (val notice = state.notice) {
        ChatUiNotice.MESSAGE_SAVED_WAITING_FOR_DIRECT_CONNECTION ->
            stringResource(R.string.chat_notice_waiting)
        ChatUiNotice.MESSAGE_STORAGE_FAILED ->
            stringResource(R.string.chat_notice_storage_failed)
        ChatUiNotice.MESSAGE_QUEUE_FULL ->
            stringResource(R.string.chat_notice_queue_full)
        ChatUiNotice.SECURE_SESSION_UNAVAILABLE ->
            stringResource(R.string.chat_notice_session_unavailable)
        ChatUiNotice.PEER_IDENTITY_CHANGED ->
            stringResource(R.string.chat_notice_identity_changed)
        ChatUiNotice.FILE_CHANNEL_UNAVAILABLE ->
            if (state.isConnected) null else stringResource(R.string.chat_offline_banner)
        ChatUiNotice.ATTACHMENT_SOURCE_UNAVAILABLE ->
            stringResource(R.string.chat_notice_attachment_source_unavailable)
        ChatUiNotice.ATTACHMENT_QUEUE_FULL ->
            stringResource(R.string.chat_notice_attachment_queue_full)
        ChatUiNotice.ATTACHMENT_SELECTION_LIMIT ->
            stringResource(R.string.chat_notice_attachment_limit)
        null -> when {
            state.isAttachmentQueueFull ->
                stringResource(R.string.chat_notice_attachment_queue_full)
            !state.isConnected -> stringResource(R.string.chat_offline_banner)
            state.pendingOutboxCount > 0 && state.isSyncChannelReady ->
                stringResource(R.string.chat_pending_count, state.pendingOutboxCount)
            else -> null
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val outgoing = message.direction == ChatMessageDirection.OUTGOING
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 340.dp),
            color = if (outgoing) PeyvandColors.PrimaryBlueContainer else Color.White,
            shape = if (outgoing) {
                RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp)
            } else {
                RoundedCornerShape(18.dp, 18.dp, 18.dp, 5.dp)
            },
            shadowElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                SelectionContainer {
                    Text(
                        text = message.body,
                        color = PeyvandColors.OnSurface,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(message.createdAtEpochMillis)),
                        color = PeyvandColors.OnSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (outgoing) {
                        Text(
                            text = when (message.deliveryState) {
                                ChatMessageDeliveryState.WAITING_FOR_CONNECTION ->
                                    stringResource(R.string.chat_message_waiting_short)
                                ChatMessageDeliveryState.SYNCHRONIZING ->
                                    stringResource(R.string.chat_message_syncing)
                                ChatMessageDeliveryState.DELIVERED ->
                                    stringResource(R.string.chat_message_delivered)
                                ChatMessageDeliveryState.RECEIVED ->
                                    stringResource(R.string.chat_message_waiting_short)
                            },
                            color = PeyvandColors.OnSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentBubble(
    transfer: ChatAttachmentTransfer,
    onCancel: () -> Unit,
) {
    val outgoing = transfer.direction == ChatAttachmentDirection.OUTGOING
    val statusText = when (transfer.status) {
        ChatAttachmentStatus.QUEUED -> stringResource(R.string.chat_attachment_queued)
        ChatAttachmentStatus.SENDING -> stringResource(R.string.chat_attachment_sending)
        ChatAttachmentStatus.RECEIVING -> stringResource(R.string.chat_attachment_receiving)
        ChatAttachmentStatus.VERIFYING -> stringResource(R.string.chat_attachment_verifying)
        ChatAttachmentStatus.SAVING -> stringResource(R.string.chat_attachment_saving)
        ChatAttachmentStatus.CANCELLING -> stringResource(R.string.chat_attachment_cancelling)
        ChatAttachmentStatus.COMPLETED -> if (outgoing) {
            stringResource(R.string.chat_attachment_sent)
        } else {
            stringResource(R.string.chat_attachment_saved)
        }
        ChatAttachmentStatus.FAILED -> stringResource(R.string.chat_attachment_failed)
        ChatAttachmentStatus.CANCELLED -> stringResource(R.string.chat_attachment_cancelled)
        ChatAttachmentStatus.INTERRUPTED -> stringResource(R.string.chat_attachment_interrupted)
    }
    val isTerminal = transfer.status in setOf(
        ChatAttachmentStatus.COMPLETED,
        ChatAttachmentStatus.FAILED,
        ChatAttachmentStatus.CANCELLED,
        ChatAttachmentStatus.INTERRUPTED,
    )
    val totalBytes = transfer.totalBytes
    val fraction = if (totalBytes != null && totalBytes > 0L) {
        (transfer.transferredBytes.toDouble() / totalBytes.toDouble())
            .toFloat()
            .coerceIn(0f, 1f)
    } else {
        0f
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 340.dp),
            color = if (outgoing) PeyvandColors.PrimaryBlueContainer else Color.White,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(PeyvandColors.SurfaceVariant, RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = attachmentKind(transfer.mimeType, transfer.displayName),
                            color = PeyvandColors.PrimaryBlue,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = transfer.displayName,
                            color = PeyvandColors.OnSurface,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = statusText,
                            color = if (transfer.status == ChatAttachmentStatus.FAILED) {
                                MaterialTheme.colorScheme.error
                            } else {
                                PeyvandColors.OnSurfaceVariant
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }

                if (!isTerminal) {
                    if (transfer.totalBytes == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = transfer.totalBytes?.let {
                            formatBytes(transfer.transferredBytes) + " / " + formatBytes(it)
                        } ?: formatBytes(transfer.transferredBytes),
                        modifier = Modifier.weight(1f),
                        color = PeyvandColors.OnSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (!isTerminal) {
                        TextButton(
                            onClick = onCancel,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.chat_attachment_cancel))
                        }
                    }
                }
            }
        }
    }
}

private fun attachmentKind(mimeType: String, displayName: String): String {
    val extension = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        mimeType.startsWith("image/") -> "▧"
        mimeType.startsWith("video/") -> "▶"
        mimeType.startsWith("audio/") -> "♫"
        mimeType == "application/vnd.android.package-archive" || extension == "apk" -> "APK"
        mimeType.startsWith("text/") || mimeType.contains("pdf") -> "▤"
        else -> "📎"
    }
}

private fun formatBytes(value: Long): String {
    if (value < 0L) return "—"
    if (value < 1024L) return value.toString() + " B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var size = value.toDouble()
    var unitIndex = -1
    while (size >= 1024.0 && unitIndex < units.lastIndex) {
        size /= 1024.0
        unitIndex += 1
    }
    return String.format(Locale.ROOT, "%.1f %s", size, units[unitIndex])
}

private const val MAX_ATTACHMENTS_PER_SELECTION = 32
