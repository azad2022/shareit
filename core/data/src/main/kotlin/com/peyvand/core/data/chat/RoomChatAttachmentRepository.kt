package com.peyvand.core.data.chat

import com.peyvand.core.domain.chat.ChatAttachmentDirection
import com.peyvand.core.domain.chat.ChatAttachmentRecord
import com.peyvand.core.domain.chat.ChatAttachmentRepository
import com.peyvand.core.domain.chat.ChatAttachmentStatus
import com.peyvand.core.domain.chat.ChatConversationId
import com.peyvand.core.domain.chat.PeerIdentityId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomChatAttachmentRepository(
    private val database: ChatDatabase,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ChatAttachmentRepository {

    private val attachments = database.attachments()

    override fun observeForConversation(
        conversationId: ChatConversationId,
        limit: Int,
    ): Flow<List<ChatAttachmentRecord>> {
        require(limit in 1..MAX_QUERY_LIMIT)
        return attachments.observeForConversation(conversationId.value, limit)
            .map { rows -> rows.map(ChatAttachmentEntity::toDomain) }
            .flowOn(ioDispatcher)
    }

    override suspend fun upsert(record: ChatAttachmentRecord) {
        withContext(ioDispatcher) {
            attachments.upsert(record.toEntity())
        }
    }

    override suspend fun delete(recordId: String): Boolean =
        withContext(ioDispatcher) {
            attachments.deleteById(recordId) == 1
        }

    private fun ChatAttachmentRecord.toEntity() = ChatAttachmentEntity(
        id = id,
        conversationId = conversationId.value,
        peerIdentityFingerprint = peerIdentityId.sha256Fingerprint,
        direction = direction.name,
        displayName = displayName,
        mimeType = mimeType,
        totalBytes = totalBytes,
        transferredBytes = transferredBytes,
        status = status.name,
        createdAtMillis = createdAtEpochMillis,
        updatedAtMillis = updatedAtEpochMillis,
        contentReference = contentReference,
        failureCode = failureCode,
    )

    private fun ChatAttachmentEntity.toDomain() = ChatAttachmentRecord(
        id = id,
        conversationId = ChatConversationId(conversationId),
        peerIdentityId = PeerIdentityId.fromSha256Fingerprint(peerIdentityFingerprint),
        direction = runCatching { ChatAttachmentDirection.valueOf(direction) }
            .getOrElse { throw ChatLocalDataCorruptionException("Unknown attachment direction.") },
        displayName = displayName,
        mimeType = mimeType,
        totalBytes = totalBytes,
        transferredBytes = transferredBytes,
        status = runCatching { ChatAttachmentStatus.valueOf(status) }
            .getOrElse { throw ChatLocalDataCorruptionException("Unknown attachment status.") },
        createdAtEpochMillis = createdAtMillis,
        updatedAtEpochMillis = updatedAtMillis,
        contentReference = contentReference,
        failureCode = failureCode,
    )

    companion object {
        private const val MAX_QUERY_LIMIT = 1024
    }
}
