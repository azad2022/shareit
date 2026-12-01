package com.peyvand.core.data.chat

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChatConversationEntity::class,
        ChatMessageEntity::class,
        ChatOutboxEntity::class,
        ChatCryptoStateEntity::class,
        ChatTrustedPeerEntity::class,
        ChatAttachmentEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class ChatDatabase : RoomDatabase() {
    abstract fun conversations(): ChatConversationDao
    abstract fun messages(): ChatMessageDao
    abstract fun outbox(): ChatOutboxDao
    abstract fun cryptoState(): ChatCryptoStateDao
    abstract fun trustedPeers(): ChatTrustedPeerDao
    abstract fun attachments(): ChatAttachmentDao
}

object ChatDatabaseFactory {
    const val DATABASE_NAME = "peyvand_local_chat.db"

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS chat_attachment_records (" +
                    "id TEXT NOT NULL, conversation_id TEXT NOT NULL, " +
                    "peer_identity_fingerprint TEXT NOT NULL, direction TEXT NOT NULL, " +
                    "display_name TEXT NOT NULL, mime_type TEXT NOT NULL, " +
                    "total_bytes INTEGER, transferred_bytes INTEGER NOT NULL, " +
                    "status TEXT NOT NULL, created_at_ms INTEGER NOT NULL, " +
                    "updated_at_ms INTEGER NOT NULL, content_reference TEXT, " +
                    "failure_code TEXT, PRIMARY KEY(id), " +
                    "FOREIGN KEY(conversation_id) REFERENCES chat_conversations(id) ON DELETE CASCADE)",
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS index_chat_attachment_records_conversation_id_created_at_ms_id " +
                    "ON chat_attachment_records(conversation_id, created_at_ms, id)",
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS index_chat_attachment_records_peer_identity_fingerprint_created_at_ms " +
                    "ON chat_attachment_records(peer_identity_fingerprint, created_at_ms)",
            )
        }
    }

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS chat_trusted_peers (" +
                    "identity_fingerprint TEXT NOT NULL, " +
                    "public_key_encoded BLOB NOT NULL, " +
                    "display_name TEXT NOT NULL, " +
                    "first_seen_at_ms INTEGER NOT NULL, " +
                    "last_authenticated_at_ms INTEGER NOT NULL, " +
                    "PRIMARY KEY(identity_fingerprint))",
            )
        }
    }

    fun open(
        context: Context,
        databaseName: String = DATABASE_NAME,
    ): ChatDatabase {
        require(databaseName.isNotBlank())
        return Room.databaseBuilder(
            context.applicationContext,
            ChatDatabase::class.java,
            databaseName,
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()
    }
}
