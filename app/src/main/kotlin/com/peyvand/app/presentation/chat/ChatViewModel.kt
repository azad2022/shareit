package com.peyvand.app.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.peyvand.core.domain.chat.ChatMessage
import com.peyvand.core.domain.chat.ChatOutboxLimitExceededException
import com.peyvand.core.domain.chat.ChatRepository
import com.peyvand.core.domain.chat.PeerIdentityId
import com.peyvand.core.domain.chat.TrustedPeerIdentity
import com.peyvand.core.domain.chat.TrustedPeerRepository
import com.peyvand.core.domain.files.ShareCatalogRepository
import com.peyvand.core.domain.transfer.TransferFileStorageRepository
import com.peyvand.core.domain.connection.AuthenticatedPeerChannelPurpose
import com.peyvand.core.domain.connection.PeerConnectivityRepository
import com.peyvand.core.domain.connection.SecureSessionStatus
import com.peyvand.core.transfer.session.ChatAttachmentSessionState
import com.peyvand.core.transfer.session.ChatPeerSessionSupervisor
import com.peyvand.core.transfer.session.ChatAttachmentTransfer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatConversationPreview(
    val peer: TrustedPeerIdentity,
    val latestMessage: ChatMessage?,
    val pendingOutboxCount: Int,
)

data class ChatHomeUiState(
    val conversations: List<ChatConversationPreview> = emptyList(),
    val connectedPeerFingerprint: String? = null,
    val activeChatPeerFingerprint: String? = null,
    val isLoading: Boolean = true,
)

data class ChatConversationUiState(
    val peer: TrustedPeerIdentity? = null,
    val messages: List<ChatMessage> = emptyList(),
    val pendingOutboxCount: Int = 0,
    val isConnected: Boolean = false,
    val isSyncChannelReady: Boolean = false,
    val isConnectedToDifferentPeer: Boolean = false,
    val isFileTransferReady: Boolean = false,
    val isFileTransferFailed: Boolean = false,
    val isAttachmentQueueFull: Boolean = false,
    val attachmentTransfers: List<ChatAttachmentTransfer> = emptyList(),
    val notice: ChatUiNotice? = null,
)

enum class ChatUiNotice {
    MESSAGE_SAVED_WAITING_FOR_DIRECT_CONNECTION,
    MESSAGE_STORAGE_FAILED,
    MESSAGE_QUEUE_FULL,
    SECURE_SESSION_UNAVAILABLE,
    PEER_IDENTITY_CHANGED,
    FILE_CHANNEL_UNAVAILABLE,
    ATTACHMENT_SOURCE_UNAVAILABLE,
    ATTACHMENT_QUEUE_FULL,
    ATTACHMENT_SELECTION_LIMIT,
}

sealed interface ChatSendResult {
    data object Saved : ChatSendResult
    data object NotSaved : ChatSendResult
    data object NoConversationSelected : ChatSendResult
}

/** Presentation coordinator for local chat. It owns no socket, cryptographic key or database transaction. */
class ChatViewModel(
    private val chatRepository: ChatRepository,
    private val trustedPeerRepository: TrustedPeerRepository,
    private val connectivityRepository: PeerConnectivityRepository,
    private val shareCatalogRepository: ShareCatalogRepository,
    private val transferStorageRepository: TransferFileStorageRepository,
) : ViewModel() {

    private val trustedPeers: StateFlow<List<TrustedPeerIdentity>> =
        trustedPeerRepository.observeTrustedPeers().stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            emptyList(),
        )

    // Declared before any derived state that subscribes to this flow.
    private val activeCoordinatorPeerState = MutableStateFlow<PeerIdentityId?>(null)
    private val attachmentSessionState = MutableStateFlow(ChatAttachmentSessionState())
    private var activePeerSession: ChatPeerSessionSupervisor? = null
    private var activePeerSessionPeer: PeerIdentityId? = null
    private var attachmentStateCollector: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val conversationPreviews = trustedPeers.flatMapLatest { peers ->
        if (peers.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(
                peers.map { peer ->
                    combine(
                        chatRepository.observeRecentMessages(peer.identityId, limit = 1),
                        chatRepository.observePendingOutboxCount(peer.identityId),
                    ) { messages, pending ->
                        ChatConversationPreview(
                            peer = peer,
                            latestMessage = messages.lastOrNull(),
                            pendingOutboxCount = pending,
                        )
                    }
                },
            ) { previews -> previews.toList() }
                .map { previews ->
                    previews.sortedByDescending { preview ->
                        preview.latestMessage?.createdAtEpochMillis
                            ?: preview.peer.lastAuthenticatedAtEpochMillis
                    }
                }
        }
    }

    val homeUiState: StateFlow<ChatHomeUiState> = combine(
        conversationPreviews,
        connectivityRepository.secureSession,
        activeCoordinatorPeerState,
    ) { previews, session, coordinatorPeer ->
        ChatHomeUiState(
            conversations = previews,
            connectedPeerFingerprint = if (session.status == SecureSessionStatus.AUTHENTICATED) {
                session.peerIdentityId
            } else {
                null
            },
            activeChatPeerFingerprint = coordinatorPeer?.sha256Fingerprint,
            isLoading = false,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        ChatHomeUiState(),
    )

    private val selectedPeer = MutableStateFlow<PeerIdentityId?>(null)
    private val notice = MutableStateFlow<ChatUiNotice?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val conversationUiState: StateFlow<ChatConversationUiState> = selectedPeer
        .flatMapLatest { identityId ->
            if (identityId == null) {
                flowOf(ChatConversationUiState())
            } else {
                combine(
                    combine(
                        trustedPeers,
                        chatRepository.observeRecentMessages(identityId, limit = 100),
                    ) { peers, messages -> peers to messages },
                    combine(
                        chatRepository.observePendingOutboxCount(identityId),
                        connectivityRepository.secureSession,
                    ) { pending, session -> pending to session },
                    combine(
                        notice,
                        activeCoordinatorPeerState,
                        attachmentSessionState,
                    ) { currentNotice, coordinatorPeer, attachments ->
                        RuntimeUiState(currentNotice, coordinatorPeer, attachments)
                    },
                ) { peerMessages, pendingSession, runtime ->
                    val (peers, messages) = peerMessages
                    val (pending, session) = pendingSession
                    val currentNotice = runtime.notice
                    val coordinatorPeer = runtime.chatPeer
                    val peer = peers.firstOrNull { it.identityId == identityId }
                    val connectedPeer = session.peerIdentityId?.let {
                        runCatching { PeerIdentityId.fromSha256Fingerprint(it) }.getOrNull()
                    }
                    ChatConversationUiState(
                        peer = peer,
                        messages = messages.map { message ->
                            if (
                                session.status == SecureSessionStatus.AUTHENTICATED &&
                                connectedPeer == identityId &&
                                coordinatorPeer == identityId &&
                                message.direction == com.peyvand.core.domain.chat.ChatMessageDirection.OUTGOING &&
                                message.deliveryState ==
                                    com.peyvand.core.domain.chat.ChatMessageDeliveryState.WAITING_FOR_CONNECTION
                            ) {
                                message.copy(
                                    deliveryState =
                                        com.peyvand.core.domain.chat.ChatMessageDeliveryState.SYNCHRONIZING,
                                )
                            } else {
                                message
                            }
                        },
                        pendingOutboxCount = pending,
                        isConnected = session.status == SecureSessionStatus.AUTHENTICATED &&
                            connectedPeer == identityId,
                        isSyncChannelReady = coordinatorPeer == identityId,
                        isFileTransferReady = runtime.chatPeer == identityId && runtime.attachments.isReady,
                        isFileTransferFailed = runtime.attachments.failureCode != null,
                        isAttachmentQueueFull = runtime.chatPeer == identityId && runtime.attachments.queueFull,
                        attachmentTransfers = if (runtime.chatPeer == identityId) {
                            runtime.attachments.transfers
                        } else {
                            emptyList()
                        },
                        isConnectedToDifferentPeer =
                            session.status == SecureSessionStatus.AUTHENTICATED &&
                                connectedPeer != null && connectedPeer != identityId,
                        notice = currentNotice,
                    )
                }
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            ChatConversationUiState(),
        )

    private val sessionLock = Any()

    init {
        viewModelScope.launch {
            connectivityRepository.secureSession.collect { snapshot ->
                val peerFingerprint = snapshot.peerIdentityId
                if (snapshot.status != SecureSessionStatus.AUTHENTICATED ||
                    peerFingerprint.isNullOrBlank()
                ) {
                    closeActiveCoordinator()
                    return@collect
                }

                val authenticatedId = runCatching {
                    PeerIdentityId.fromSha256Fingerprint(peerFingerprint)
                }.getOrNull() ?: run {
                    closeActiveCoordinator()
                    notice.value = ChatUiNotice.PEER_IDENTITY_CHANGED
                    return@collect
                }

                val coordinatorPeer = synchronized(sessionLock) { activePeerSessionPeer }
                if (coordinatorPeer != null && coordinatorPeer != authenticatedId) {
                    closeActiveCoordinator()
                }

                if (selectedPeer.value == authenticatedId) {
                    ensureCoordinatorFor(authenticatedId)
                }
            }
        }
    }

    fun openConversation(identityId: PeerIdentityId) {
        selectedPeer.value = identityId
        notice.value = null
        ensureCoordinatorFor(identityId)
    }

    /** Called after bilateral SAS, pinned mTLS and persistent identity proof have completed. */
    fun openAuthenticatedConversation(): PeerIdentityId? {
        val session = connectivityRepository.secureSession.value
        if (session.status != SecureSessionStatus.AUTHENTICATED) return null
        val fingerprint = session.peerIdentityId ?: return null
        val identityId = runCatching {
            PeerIdentityId.fromSha256Fingerprint(fingerprint)
        }.getOrNull() ?: return null
        openConversation(identityId)
        return identityId
    }

    fun clearConversationSelection() {
        selectedPeer.value = null
        notice.value = null
    }

    /** Enqueues durably first. A socket write is never interpreted as delivery. */
    suspend fun sendMessage(body: String): ChatSendResult {
        val identityId = selectedPeer.value ?: return ChatSendResult.NoConversationSelected
        return try {
            val message = chatRepository.enqueueOutgoingMessage(
                peerIdentityId = identityId,
                body = body,
                createdAtEpochMillis = System.currentTimeMillis(),
            )
            val coordinator = synchronized(sessionLock) {
                activePeerSession.takeIf { activePeerSessionPeer == identityId }
            }
            if (coordinator == null) {
                notice.value = ChatUiNotice.MESSAGE_SAVED_WAITING_FOR_DIRECT_CONNECTION
            } else {
                try {
                    coordinator.sendPersistedMessage(message)
                    notice.value = null
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    notice.value = ChatUiNotice.MESSAGE_SAVED_WAITING_FOR_DIRECT_CONNECTION
                }
            }
            ChatSendResult.Saved
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (exception: Exception) {
            notice.value = if (exception is ChatOutboxLimitExceededException) {
                ChatUiNotice.MESSAGE_QUEUE_FULL
            } else {
                ChatUiNotice.MESSAGE_STORAGE_FAILED
            }
            ChatSendResult.NotSaved
        }
    }

    /**
     * Resolves picker grants into typed ContentUri sources and enqueues them on the
     * session-owned file coordinator. This does not leave or replace the conversation.
     */
    fun sendAttachments(uriStrings: List<String>) {
        if (uriStrings.isEmpty()) return
        if (uriStrings.size > MAX_ATTACHMENTS_PER_SELECTION) {
            notice.value = ChatUiNotice.ATTACHMENT_SELECTION_LIMIT
            return
        }
        val identityId = selectedPeer.value ?: return
        ensureCoordinatorFor(identityId)
        val session = synchronized(sessionLock) {
            activePeerSession?.takeIf {
                activePeerSessionPeer == identityId && it.attachmentState.value.isReady
            }
        } ?: run {
            notice.value = ChatUiNotice.FILE_CHANNEL_UNAVAILABLE
            return
        }

        viewModelScope.launch {
            try {
                val selected = shareCatalogRepository.resolveDocuments(uriStrings)
                if (selected.isEmpty() || selected.size != uriStrings.distinct().size) {
                    notice.value = ChatUiNotice.ATTACHMENT_SOURCE_UNAVAILABLE
                    return@launch
                }
                val currentSession = synchronized(sessionLock) {
                    activePeerSession.takeIf {
                        it === session &&
                            activePeerSessionPeer == identityId &&
                            it.attachmentState.value.isReady
                    }
                }
                if (currentSession == null) {
                    notice.value = ChatUiNotice.FILE_CHANNEL_UNAVAILABLE
                    return@launch
                }
                if (!currentSession.enqueueAttachments(selected)) {
                    notice.value = if (currentSession.attachmentState.value.queueFull) {
                        ChatUiNotice.ATTACHMENT_QUEUE_FULL
                    } else {
                        ChatUiNotice.ATTACHMENT_SOURCE_UNAVAILABLE
                    }
                } else {
                    notice.value = null
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                notice.value = ChatUiNotice.ATTACHMENT_SOURCE_UNAVAILABLE
            }
        }
    }

    fun cancelAttachment(transferId: String) {
        val session = synchronized(sessionLock) { activePeerSession }
        if (session?.cancelAttachment(transferId) != true) {
            notice.value = ChatUiNotice.FILE_CHANNEL_UNAVAILABLE
        }
    }

    fun disconnectCurrentPeer() {
        closeActiveCoordinator()
        connectivityRepository.disconnect()
    }

    private fun ensureCoordinatorFor(identityId: PeerIdentityId) {
        val session = connectivityRepository.secureSession.value
        if (session.status != SecureSessionStatus.AUTHENTICATED ||
            session.peerIdentityId != identityId.sha256Fingerprint
        ) return

        synchronized(sessionLock) {
            if (activePeerSessionPeer == identityId && activePeerSession != null) {
                return
            }

            closeActivePeerSessionLocked()
            val chatChannel = connectivityRepository.claimAuthenticatedChannel(
                AuthenticatedPeerChannelPurpose.CHAT,
            ) ?: run {
                notice.value = ChatUiNotice.SECURE_SESSION_UNAVAILABLE
                return
            }
            val fileChannel = connectivityRepository.claimAuthenticatedChannel(
                AuthenticatedPeerChannelPurpose.FILE_TRANSFER,
            ) ?: run {
                chatChannel.close()
                attachmentSessionState.value = ChatAttachmentSessionState(
                    isReady = false,
                    failureCode = "FILE_CHANNEL_UNAVAILABLE",
                )
                notice.value = ChatUiNotice.FILE_CHANNEL_UNAVAILABLE
                return
            }

            lateinit var created: ChatPeerSessionSupervisor
            created = ChatPeerSessionSupervisor(
                scope = viewModelScope,
                peerIdentityId = identityId,
                chatChannel = chatChannel,
                fileTransferChannel = fileChannel,
                chatRepository = chatRepository,
                storageRepository = transferStorageRepository,
                onChatFailure = {
                    synchronized(sessionLock) {
                        if (activePeerSession === created) {
                            closeActivePeerSessionLocked()
                        }
                    }
                    notice.value = ChatUiNotice.MESSAGE_SAVED_WAITING_FOR_DIRECT_CONNECTION
                    connectivityRepository.disconnect()
                },
                onFileChannelFailure = {
                    // The supervisor closes the failed FILE_TRANSFER lease. Keep this
                    // session marked failed; never recreate its replay window before reconnect.
                    notice.value = ChatUiNotice.FILE_CHANNEL_UNAVAILABLE
                },
            )

            activePeerSession = created
            activePeerSessionPeer = identityId
            activeCoordinatorPeerState.value = identityId
            attachmentSessionState.value = ChatAttachmentSessionState()
            try {
                created.start()
            } catch (_: Exception) {
                closeActivePeerSessionLocked()
                notice.value = ChatUiNotice.FILE_CHANNEL_UNAVAILABLE
                return
            }

            attachmentStateCollector = viewModelScope.launch {
                created.attachmentState.collect { snapshot ->
                    synchronized(sessionLock) {
                        if (activePeerSession === created) {
                            attachmentSessionState.value = snapshot
                            if (!snapshot.queueFull && notice.value == ChatUiNotice.ATTACHMENT_QUEUE_FULL) {
                                notice.value = null
                            }
                        }
                    }
                }
            }
        }
    }

    private fun closeActivePeerSessionLocked() {
        attachmentStateCollector?.cancel()
        attachmentStateCollector = null
        val current = activePeerSession
        if (current != null) {
            current.close()
            attachmentSessionState.value = current.attachmentState.value
        } else {
            attachmentSessionState.value = attachmentSessionState.value.copy(isReady = false)
        }
        activePeerSession = null
        activePeerSessionPeer = null
        activeCoordinatorPeerState.value = null
    }

    private fun closeActiveCoordinator() {
        synchronized(sessionLock) {
            closeActivePeerSessionLocked()
        }
    }
    override fun onCleared() {
        closeActiveCoordinator()
        connectivityRepository.disconnect()
        super.onCleared()
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val MAX_ATTACHMENTS_PER_SELECTION = 32
    }
}

private data class RuntimeUiState(
    val notice: ChatUiNotice?,
    val chatPeer: PeerIdentityId?,
    val attachments: ChatAttachmentSessionState,
)
