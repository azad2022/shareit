package com.peyvand.core.data.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.peyvand.core.domain.chat.ChatAttachmentDirection
import com.peyvand.core.domain.chat.ChatAttachmentRecord
import com.peyvand.core.domain.chat.ChatAttachmentRepository
import com.peyvand.core.domain.chat.ChatAttachmentStatus
import com.peyvand.core.domain.chat.ChatConversationId
import com.peyvand.core.domain.chat.PeerIdentityId
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomChatAttachmentRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "attachment-test-" + UUID.randomUUID() + ".db"
    private val peer = PeerIdentityId.fromSha256Fingerprint("c".repeat(64))
    private val conversation = ChatConversationId(UUID.randomUUID().toString())

    private lateinit var database: ChatDatabase
    private lateinit var repository: ChatAttachmentRepository

    @Before
    fun setUp() = runBlocking {
        database = ChatDatabaseFactory.open(context, databaseName)
        repository = RoomChatAttachmentRepository(database)
        seedConversation(conversation)
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun attachmentRecordSurvivesDatabaseReopen() = runBlocking {
        val record = record(
            status = ChatAttachmentStatus.COMPLETED,
            transferredBytes = 4096L,
            totalBytes = 4096L,
            contentReference = "peyvand-content://opaque/receipt-1",
        )

        repository.upsert(record)
        database.close()
        database = ChatDatabaseFactory.open(context, databaseName)
        repository = RoomChatAttachmentRepository(database)

        assertEquals(listOf(record), repository.observeForConversation(conversation).first())
    }

    @Test
    fun upsertReplacesSameAttachmentAndKeepsConversationsIsolated() = runBlocking {
        val first = record(status = ChatAttachmentStatus.SENDING, transferredBytes = 10L)
        val secondConversation = ChatConversationId(UUID.randomUUID().toString())
        seedConversation(secondConversation)
        val second = first.copy(
            peerIdentityId = PeerIdentityId.fromSha256Fingerprint("d".repeat(64)),
            conversationId = secondConversation,
        )

        repository.upsert(first)
        repository.upsert(first.copy(status = ChatAttachmentStatus.COMPLETED, transferredBytes = 100L))
        repository.upsert(second)

        assertEquals(
            ChatAttachmentStatus.COMPLETED,
            repository.observeForConversation(conversation).first().single().status,
        )
        assertEquals(listOf(second), repository.observeForConversation(secondConversation).first())
    }

    @Test
    fun deleteRemovesOnlyTheRequestedRecord() = runBlocking {
        val first = record()
        val second = record()

        repository.upsert(first)
        repository.upsert(second)

        assertTrue(repository.delete(first.id))
        assertFalse(repository.delete(first.id))
        assertEquals(listOf(second), repository.observeForConversation(conversation).first())
    }

    @Test
    fun invalidProgressCannotConstructARecord() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            record(transferredBytes = 101L, totalBytes = 100L)
        }
    }

    @Test
    fun longContentReferenceCannotBePersisted() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            record(
                contentReference = "x".repeat(
                    ChatAttachmentRecord.MAX_CONTENT_REFERENCE_LENGTH + 1,
                ),
            )
        }
    }

    private suspend fun seedConversation(id: ChatConversationId) {
        database.conversations().insertIfAbsent(
            ChatConversationEntity(
                id = id.value,
                peerIdentityFingerprint = peer.sha256Fingerprint,
                createdAtMillis = 1_800_000_000_000L,
                lastActivityAtMillis = 1_800_000_000_000L,
                nextLocalSequence = 1L,
                lastPeerSequence = 0L,
            ),
        )
    }

    private fun record(
        status: ChatAttachmentStatus = ChatAttachmentStatus.QUEUED,
        transferredBytes: Long = 0L,
        totalBytes: Long? = 100L,
        contentReference: String? = null,
    ) = ChatAttachmentRecord(
        id = UUID.randomUUID().toString(),
        conversationId = conversation,
        peerIdentityId = peer,
        direction = ChatAttachmentDirection.OUTGOING,
        displayName = "lesson.pdf",
        mimeType = "application/pdf",
        totalBytes = totalBytes,
        transferredBytes = transferredBytes,
        status = status,
        createdAtEpochMillis = 1_800_000_000_000L,
        updatedAtEpochMillis = 1_800_000_000_001L,
        contentReference = contentReference,
        failureCode = null,
    )
}
