package com.peyvand.core.domain.chat

import java.util.UUID
import kotlinx.coroutines.flow.Flow

enum class ChatAttachmentDirection { OUTGOING, INCOMING }

enum class ChatAttachmentStatus {
    QUEUED, SENDING, RECEIVING, VERIFYING, SAVING, CANCELLING,
    COMPLETED, FAILED, CANCELLED, INTERRUPTED,
}

data class ChatAttachmentRecord(
    val id: String,
    val conversationId: ChatConversationId,
    val peerIdentityId: PeerIdentityId,
    val direction: ChatAttachmentDirection,
    val displayName: String,
    val mimeType: String,
    val totalBytes: Long?,
    val transferredBytes: Long,
    val status: ChatAttachmentStatus,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val contentReference: String?,
    val failureCode: String?,
) {
    init {
        require(id.isNotBlank())
        require(runCatching { UUID.fromString(id) }.isSuccess) { "Attachment record IDs must be UUIDs." }
        require(displayName.isNotBlank())
        require(mimeType.isNotBlank())
        require(totalBytes == null || totalBytes >= 0L)
        require(transferredBytes >= 0L)
        require(totalBytes == null || transferredBytes <= totalBytes)
        require(createdAtEpochMillis >= 0L)
        require(updatedAtEpochMillis >= createdAtEpochMillis)
        require(contentReference == null || contentReference.length <= MAX_CONTENT_REFERENCE_LENGTH)
        require(failureCode == null || failureCode.length <= MAX_FAILURE_CODE_LENGTH)
    }
    companion object {
        const val MAX_CONTENT_REFERENCE_LENGTH = 4096
        const val MAX_FAILURE_CODE_LENGTH = 128
    }
}

interface ChatAttachmentRepository {
    fun observeForConversation(conversationId: ChatConversationId, limit: Int = 128): Flow<List<ChatAttachmentRecord>>
    suspend fun upsert(record: ChatAttachmentRecord)
    suspend fun delete(recordId: String): Boolean
}
