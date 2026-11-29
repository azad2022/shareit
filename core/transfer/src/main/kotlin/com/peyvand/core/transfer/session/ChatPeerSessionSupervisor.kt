package com.peyvand.core.transfer.session

import com.peyvand.core.domain.chat.ChatMessage
import com.peyvand.core.domain.chat.ChatRepository
import com.peyvand.core.domain.chat.PeerIdentityId
import com.peyvand.core.domain.connection.AuthenticatedPeerChannel
import com.peyvand.core.domain.transfer.TransferFileStorageRepository
import com.peyvand.core.transfer.chat.ChatSessionCoordinator
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Owns both logical child channels for one authenticated one-to-one peer session.
 *
 * The parent authenticated multiplexer remains the sole owner of the TLS socket reader
 * and writer. This supervisor gives CHAT and FILE_TRANSFER independent child-channel
 * readers and closes both grants together when the peer session ends.
 *
 * A failed FILE_TRANSFER route is deliberately not recreated within the same peer
 * session: its replay window and failure state must not be reset while the session remains
 * authenticated. A fresh route is created only after a new authenticated peer session.
 */
class ChatPeerSessionSupervisor(
    scope: CoroutineScope,
    peerIdentityId: PeerIdentityId,
    chatChannel: AuthenticatedPeerChannel,
    fileTransferChannel: AuthenticatedPeerChannel,
    chatRepository: ChatRepository,
    storageRepository: TransferFileStorageRepository,
    onChatFailure: (Throwable) -> Unit = {},
    onFileChannelFailure: (Throwable) -> Unit = {},
) : AutoCloseable {

    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)

    private val attachmentCoordinator: ChatAttachmentSessionCoordinator
    private val chatCoordinator: ChatSessionCoordinator

    init {
        require(chatChannel !== fileTransferChannel) {
            "CHAT and FILE_TRANSFER must be separate logical channel leases."
        }
        require(chatChannel.sessionId == fileTransferChannel.sessionId) {
            "Both logical channels must belong to the same authenticated session."
        }

        lateinit var attachment: ChatAttachmentSessionCoordinator
        attachment = ChatAttachmentSessionCoordinator(
            parentScope = scope,
            channel = fileTransferChannel,
            storageRepository = storageRepository,
            onChannelFailure = { failure ->
                // The coordinator has already invalidated its router and replay window.
                // Closing it releases the failed child lease but keeps the CHAT lease alive.
                attachment.close()
                onFileChannelFailure(failure)
            },
        )
        attachmentCoordinator = attachment

        chatCoordinator = ChatSessionCoordinator(
            scope = scope,
            channel = chatChannel,
            peerIdentityId = peerIdentityId,
            repository = chatRepository,
            onFailure = onChatFailure,
        )
    }

    val attachmentState: StateFlow<ChatAttachmentSessionState>
        get() = attachmentCoordinator.state

    fun start() {
        check(!closed.get()) { "The peer session is closed." }
        if (!started.compareAndSet(false, true)) return
        try {
            // Both leases and their owners are created before either reader starts.
            attachmentCoordinator.start()
            chatCoordinator.start()
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    suspend fun sendPersistedMessage(message: ChatMessage) {
        check(!closed.get()) { "The peer session is closed." }
        chatCoordinator.sendPersistedMessage(message)
    }

    fun enqueueAttachments(items: List<com.peyvand.core.domain.files.ShareItem>): Boolean {
        if (closed.get()) return false
        return attachmentCoordinator.enqueueSend(items)
    }

    fun cancelAttachment(transferId: String): Boolean {
        if (closed.get()) return false
        return attachmentCoordinator.cancelTransfer(transferId)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        // Tear down the receive grant and file route before releasing the chat lease.
        attachmentCoordinator.close()
        chatCoordinator.close()
    }
}
