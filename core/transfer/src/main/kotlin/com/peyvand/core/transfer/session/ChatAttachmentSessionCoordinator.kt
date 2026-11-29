package com.peyvand.core.transfer.session

import com.peyvand.core.domain.connection.AuthenticatedPeerChannel
import com.peyvand.core.domain.files.ShareItem
import com.peyvand.core.domain.files.ShareSource
import com.peyvand.core.domain.transfer.TransferFileStorageRepository
import com.peyvand.core.transfer.manifest.BatchTransferManifest
import com.peyvand.core.transfer.manifest.TransferManifestItem
import com.peyvand.core.transfer.protocol.BatchItemOutcome
import com.peyvand.core.transfer.protocol.BatchItemOutcomeStatus
import com.peyvand.core.transfer.protocol.TransferFrame
import com.peyvand.core.transfer.protocol.TransferFrameCodec
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ChatAttachmentDirection {
    OUTGOING,
    INCOMING,
}

enum class ChatAttachmentStatus {
    QUEUED,
    SENDING,
    RECEIVING,
    VERIFYING,
    SAVING,
    CANCELLING,
    COMPLETED,
    FAILED,
    CANCELLED,
    INTERRUPTED,
}

data class ChatAttachmentTransfer(
    /** Stable local UI identifier; protocol identifiers remain session-scoped. */
    val id: String,
    val direction: ChatAttachmentDirection,
    val displayName: String,
    val mimeType: String,
    val totalBytes: Long?,
    val transferredBytes: Long = 0L,
    val status: ChatAttachmentStatus,
    val createdAtEpochMillis: Long,
    val failureCode: String? = null,
    internal val protocolItemId: UUID? = null,
)

data class ChatAttachmentSessionState(
    val isReady: Boolean = false,
    val transfers: List<ChatAttachmentTransfer> = emptyList(),
    val failureCode: String? = null,
    val queueFull: Boolean = false,
)

/**
 * Session-owned bidirectional file exchange for one authenticated chat peer.
 *
 * The coordinator leases FILE_TRANSFER exactly once and delegates all inbound frames
 * to BatchTransferFrameRouter. Sender and receiver state machines get separate bounded
 * routes but share the same logical channel and its single parent reader/writer.
 *
 * The receive grant exists only as long as this coordinator. It is created only after
 * the caller has confirmed the authenticated peer session and is destroyed on disconnect.
 */
class ChatAttachmentSessionCoordinator(
    parentScope: CoroutineScope,
    private val channel: AuthenticatedPeerChannel,
    storageRepository: TransferFileStorageRepository,
    private val onChannelFailure: (Throwable) -> Unit = {},
) : AutoCloseable {

    private data class QueuedBatch(
        val batchId: UUID,
        val items: List<ShareItem>,
        val uiIdsBySourceId: Map<String, String>,
    )

    private class RoutedPeerChannel(
        override val sessionId: UUID,
        override val inputStream: InputStream,
        override val outputStream: OutputStream,
        private val closeRoute: () -> Unit,
    ) : AuthenticatedPeerChannel {
        override fun close() = closeRoute()
    }

    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val failureReported = AtomicBoolean(false)
    private val sessionJob: Job = SupervisorJob(parentScope.coroutineContext[Job])
    private val sessionScope = CoroutineScope(parentScope.coroutineContext + sessionJob)
    private val transferCoordinator = BatchTransferCoordinator(storageRepository)
    private val outgoingQueue = Channel<QueuedBatch>(capacity = MAX_QUEUED_BATCHES)
    private val outgoingCancellations = Channel<UUID>(capacity = CANCELLATION_QUEUE_CAPACITY)
    private val incomingCancellations = Channel<UUID>(capacity = CANCELLATION_QUEUE_CAPACITY)
    private val queueLock = Any()
    private val protocolItemToUiId = ConcurrentHashMap<UUID, String>()
    private val cancelledBeforeStart = ConcurrentHashMap.newKeySet<UUID>()
    private val cancelledUiIds = ConcurrentHashMap.newKeySet<String>()
    private val inboundBatchUiIds = ConcurrentHashMap<UUID, MutableSet<String>>()
    private val mutableState = MutableStateFlow(ChatAttachmentSessionState())
    val state: StateFlow<ChatAttachmentSessionState> = mutableState.asStateFlow()

    private val router = BatchTransferFrameRouter(
        channel = channel,
        scope = sessionScope,
        onIncomingOffer = ::handleIncomingOffer,
        onFailure = ::handleChannelFailure,
    )

    private var sendWorker: Job? = null

    fun start() {
        check(!closed.get()) { "The attachment session is closed." }
        if (!started.compareAndSet(false, true)) return
        router.start()
        mutableState.update { it.copy(isReady = true, failureCode = null, queueFull = false) }
        sendWorker = sessionScope.launch {
            try {
                for (batch in outgoingQueue) {
                    if (closed.get()) break
                    mutableState.update { it.copy(queueFull = false) }
                    executeOutgoingBatch(batch)
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                if (!closed.get()) handleChannelFailure(failure)
            }
        }
    }

    /**
     * Adds one selection to the bounded sender queue. Items are selected by native
     * Android pickers in the presentation layer; no custom gallery or file browser is used.
     */
    fun enqueueSend(selectedItems: List<ShareItem>): Boolean {
        if (closed.get() || !started.get() || !mutableState.value.isReady) return false
        val safeItems = selectedItems
            .filter { it.source is ShareSource.ContentUri }
            .distinctBy(ShareItem::id)
        if (safeItems.isEmpty() || safeItems.size !in 1..BatchTransferManifest.MAX_ITEMS) return false

        val batchId = UUID.randomUUID()
        val uiIds = safeItems.associate { it.id to UUID.randomUUID().toString() }
        val entries = safeItems.map { item ->
            ChatAttachmentTransfer(
                id = requireNotNull(uiIds[item.id]),
                direction = ChatAttachmentDirection.OUTGOING,
                displayName = item.displayName,
                mimeType = item.mimeType,
                totalBytes = item.sizeBytes,
                status = ChatAttachmentStatus.QUEUED,
                createdAtEpochMillis = System.currentTimeMillis(),
            )
        }
        val queued = QueuedBatch(batchId, safeItems, uiIds)

        synchronized(queueLock) {
            if (closed.get()) return false
            mutableState.update { current ->
                current.copy(
                    transfers = (current.transfers + entries).takeLast(MAX_VISIBLE_TRANSFERS),
                    queueFull = false,
                )
            }
            val result = outgoingQueue.trySend(queued)
            if (result.isFailure) {
                val newIds = entries.mapTo(HashSet(), ChatAttachmentTransfer::id)
                mutableState.update { current ->
                    current.copy(
                        transfers = current.transfers.filterNot { it.id in newIds },
                        queueFull = true,
                    )
                }
                return false
            }
        }
        return true
    }

    fun cancelTransfer(uiTransferId: String): Boolean {
        if (closed.get()) return false
        val entry = mutableState.value.transfers.firstOrNull { it.id == uiTransferId } ?: return false
        if (entry.status in TERMINAL_STATUSES) return false

        val protocolId = entry.protocolItemId
        if (protocolId == null) {
            cancelledUiIds.add(uiTransferId)
            updateTransfer(uiTransferId) { it.copy(status = ChatAttachmentStatus.CANCELLED) }
            return true
        }

        val requestChannel = when (entry.direction) {
            ChatAttachmentDirection.OUTGOING -> outgoingCancellations
            ChatAttachmentDirection.INCOMING -> incomingCancellations
        }
        val result = requestChannel.trySend(protocolId)
        if (result.isFailure) return false
        updateTransfer(uiTransferId) { it.copy(status = ChatAttachmentStatus.CANCELLING) }
        return true
    }

    private suspend fun executeOutgoingBatch(batch: QueuedBatch) {
        if (closed.get() || !mutableState.value.isReady) {
            markBatch(batch, ChatAttachmentStatus.INTERRUPTED, "SESSION_CLOSED")
            return
        }

        val route = try {
            router.registerOutgoing(batch.batchId)
        } catch (_: Exception) {
            markBatch(batch, ChatAttachmentStatus.FAILED, "OUTGOING_CHANNEL_BUSY")
            return
        }

        val routedChannel = RoutedPeerChannel(
            sessionId = channel.sessionId,
            inputStream = route.inputStream,
            outputStream = channel.outputStream,
            closeRoute = route::close,
        )

        try {
            withContext(Dispatchers.IO) {
                transferCoordinator.send(
                    channel = routedChannel,
                selectedItems = batch.items,
                cancellationRequests = outgoingCancellations,
                isCancelledBeforeStart = cancelledBeforeStart::contains,
                onManifestReady = { idsBySource ->
                    idsBySource.forEach { (sourceId, protocolId) ->
                        val uiId = batch.uiIdsBySourceId[sourceId] ?: return@forEach
                        protocolItemToUiId[protocolId] = uiId
                        updateTransfer(uiId) { current ->
                            current.copy(
                                protocolItemId = protocolId,
                                status = if (uiId in cancelledUiIds) {
                                    cancelledBeforeStart.add(protocolId)
                                    ChatAttachmentStatus.CANCELLED
                                } else {
                                    ChatAttachmentStatus.SENDING
                                },
                            )
                        }
                    }
                },
                onActiveSourceChanged = { _, _ -> },
                onItemProgress = { protocolId, bytes ->
                    updateByProtocolId(protocolId) {
                        it.copy(
                            status = ChatAttachmentStatus.SENDING,
                            transferredBytes = bytes,
                        )
                    }
                },
                onItemVerifying = { protocolId ->
                    updateByProtocolId(protocolId) {
                        it.copy(status = ChatAttachmentStatus.VERIFYING)
                    }
                },
                onItemOutcome = ::applyOutcome,
                batchId = batch.batchId,
                channelInput = route.inputStream,
                    protocolVersion = TransferFrameCodec.CHAT_ATTACHMENT_PROTOCOL_VERSION,
                )
            }
        } catch (cancellation: CancellationException) {
            if (!closed.get()) markBatch(batch, ChatAttachmentStatus.INTERRUPTED, "CANCELLED_BY_LIFECYCLE")
            throw cancellation
        } catch (failure: Exception) {
            markBatch(batch, ChatAttachmentStatus.FAILED, "SEND_FAILED")
            // An unhandled sender/protocol exception may leave the peer waiting for a
            // terminal receipt. Fail this logical channel closed rather than reusing it.
            if (!closed.get()) handleChannelFailure(failure)
        } finally {
            route.close()
        }
    }

    private suspend fun handleIncomingOffer(route: RoutedBatchChannel, firstOffer: TransferFrame) {
        val routedChannel = RoutedPeerChannel(
            sessionId = channel.sessionId,
            inputStream = route.inputStream,
            outputStream = channel.outputStream,
            closeRoute = route::close,
        )

        try {
            val result = transferCoordinator.receive(
                channel = routedChannel,
                firstOfferFrame = firstOffer,
                acquireOfferConsent = { true },
                cancellationRequests = incomingCancellations,
                isCancelledBeforeStart = cancelledBeforeStart::contains,
                acquireSelection = { manifest ->
                    BatchReceiverSelection(
                        acceptedItemIds = manifest.items.mapTo(LinkedHashSet(), TransferManifestItem::itemId),
                    )
                },
                onManifest = { manifestItems ->
                    manifestItems.forEach { item ->
                        val uiId = item.itemId.toString()
                        protocolItemToUiId[item.itemId] = uiId
                        inboundBatchUiIds.computeIfAbsent(route.batchId) {
                            ConcurrentHashMap.newKeySet()
                        }.add(uiId)
                        appendTransfer(
                            ChatAttachmentTransfer(
                                id = uiId,
                                direction = ChatAttachmentDirection.INCOMING,
                                displayName = item.displayName,
                                mimeType = item.mimeType,
                                totalBytes = item.sizeBytes,
                                status = ChatAttachmentStatus.RECEIVING,
                                createdAtEpochMillis = System.currentTimeMillis(),
                                protocolItemId = item.itemId,
                            ),
                        )
                    }
                },
                onItemProgress = { protocolId, bytes ->
                    updateByProtocolId(protocolId) {
                        it.copy(
                            status = ChatAttachmentStatus.RECEIVING,
                            transferredBytes = bytes,
                        )
                    }
                },
                onItemVerifying = { protocolId ->
                    updateByProtocolId(protocolId) {
                        it.copy(status = ChatAttachmentStatus.VERIFYING)
                    }
                },
                onItemPublishing = { item, _ ->
                    updateByProtocolId(item.itemId) {
                        it.copy(status = ChatAttachmentStatus.SAVING)
                    }
                },
                onItemOutcome = ::applyOutcome,
                channelInput = route.inputStream,
            )
            result?.outcomes?.forEach(::applyOutcome)
        } catch (cancellation: CancellationException) {
            if (!closed.get()) markIncomingBatch(route.batchId, ChatAttachmentStatus.INTERRUPTED, "CANCELLED_BY_LIFECYCLE")
            throw cancellation
        } catch (failure: Exception) {
            markIncomingBatch(route.batchId, ChatAttachmentStatus.FAILED, "RECEIVE_FAILED")
            throw failure
        } finally {
            inboundBatchUiIds.remove(route.batchId)
            route.close()
        }
    }

    private fun applyOutcome(outcome: BatchItemOutcome) {
        val uiId = protocolItemToUiId[outcome.itemId] ?: outcome.itemId.toString()
        val newStatus = when (outcome.status) {
            BatchItemOutcomeStatus.COMPLETED -> ChatAttachmentStatus.COMPLETED
            BatchItemOutcomeStatus.REJECTED -> ChatAttachmentStatus.FAILED
            BatchItemOutcomeStatus.CANCELLED -> ChatAttachmentStatus.CANCELLED
            BatchItemOutcomeStatus.FAILED -> ChatAttachmentStatus.FAILED
        }
        updateTransfer(uiId) { current ->
            current.copy(
                status = newStatus,
                transferredBytes = outcome.actualSizeBytes ?: current.transferredBytes,
                failureCode = outcome.failureCode?.name,
            )
        }
    }

    private fun updateByProtocolId(
        protocolId: UUID,
        transform: (ChatAttachmentTransfer) -> ChatAttachmentTransfer,
    ) {
        val uiId = protocolItemToUiId[protocolId] ?: protocolId.toString()
        updateTransfer(uiId, transform)
    }

    private fun updateTransfer(
        uiId: String,
        transform: (ChatAttachmentTransfer) -> ChatAttachmentTransfer,
    ) {
        mutableState.update { current ->
            val index = current.transfers.indexOfFirst { it.id == uiId }
            if (index < 0) {
                current
            } else {
                val updated = current.transfers.toMutableList()
                updated[index] = transform(updated[index])
                current.copy(transfers = updated)
            }
        }
    }

    private fun appendTransfer(transfer: ChatAttachmentTransfer) {
        mutableState.update { current ->
            if (current.transfers.any { it.id == transfer.id }) {
                current
            } else {
                current.copy(transfers = (current.transfers + transfer).takeLast(MAX_VISIBLE_TRANSFERS))
            }
        }
    }

    private fun markBatch(
        batch: QueuedBatch,
        status: ChatAttachmentStatus,
        failureCode: String,
    ) {
        batch.uiIdsBySourceId.values.forEach { uiId ->
            updateTransfer(uiId) { current ->
                if (current.status in TERMINAL_STATUSES) current
                else current.copy(status = status, failureCode = failureCode)
            }
        }
    }

    private fun markIncomingBatch(
        batchId: UUID,
        status: ChatAttachmentStatus,
        failureCode: String,
    ) {
        inboundBatchUiIds[batchId]?.forEach { uiId ->
            updateTransfer(uiId) { current ->
                if (current.status in TERMINAL_STATUSES) current
                else current.copy(status = status, failureCode = failureCode)
            }
        }
    }

    private fun handleChannelFailure(failure: Throwable) {
        if (!failureReported.compareAndSet(false, true) || closed.get()) return
        mutableState.update { current ->
            current.copy(
                isReady = false,
                failureCode = "FILE_CHANNEL_FAILED",
                transfers = current.transfers.map { transfer ->
                    if (transfer.status in ACTIVE_STATUSES) {
                        transfer.copy(
                            status = ChatAttachmentStatus.INTERRUPTED,
                            failureCode = "FILE_CHANNEL_FAILED",
                        )
                    } else {
                        transfer
                    }
                },
            )
        }
        outgoingQueue.close(failure)
        runCatching { onChannelFailure(failure) }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        mutableState.update { current ->
            current.copy(
                isReady = false,
                failureCode = current.failureCode ?: "SESSION_ENDED",
                transfers = current.transfers.map { transfer ->
                    if (transfer.status in ACTIVE_STATUSES) {
                        transfer.copy(
                            status = ChatAttachmentStatus.INTERRUPTED,
                            failureCode = "SESSION_ENDED",
                        )
                    } else {
                        transfer
                    }
                },
            )
        }
        outgoingQueue.close()
        outgoingCancellations.close()
        incomingCancellations.close()
        router.close()
        sessionJob.cancel()
    }

    private companion object {
        const val MAX_QUEUED_BATCHES = 8
        const val CANCELLATION_QUEUE_CAPACITY = 64
        const val MAX_VISIBLE_TRANSFERS = 120

        val ACTIVE_STATUSES = setOf(
            ChatAttachmentStatus.QUEUED,
            ChatAttachmentStatus.SENDING,
            ChatAttachmentStatus.RECEIVING,
            ChatAttachmentStatus.VERIFYING,
            ChatAttachmentStatus.SAVING,
            ChatAttachmentStatus.CANCELLING,
        )

        val TERMINAL_STATUSES = setOf(
            ChatAttachmentStatus.COMPLETED,
            ChatAttachmentStatus.FAILED,
            ChatAttachmentStatus.CANCELLED,
            ChatAttachmentStatus.INTERRUPTED,
        )
    }
}
