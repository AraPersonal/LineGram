package com.linegram.android.core.ayu

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.linegram.android.core.threading.LineDispatchers
import kotlinx.coroutines.withContext

data class SavedDeletedRecord(
    val chatId: Long,
    val messageId: Long,
    val senderName: String,
    val isOutgoing: Boolean,
    val text: String,
    val caption: String,
    val mediaKind: String,
    val dateSec: Int,
    val deletedAtMs: Long
)

data class SavedEditRecord(
    val previousText: String,
    val editedAtSec: Int
)

/**
 * Lightweight zero-dependency SQLite store for AyuGram-style Anti-Delete & Edit History.
 * All I/O executes strictly on LineDispatchers.backgroundIo.
 */
class LocalMessageHistoryStore(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS deleted_messages (
                chat_id INTEGER NOT NULL,
                message_id INTEGER NOT NULL,
                sender_name TEXT NOT NULL,
                is_outgoing INTEGER NOT NULL,
                text TEXT NOT NULL,
                caption TEXT NOT NULL,
                media_kind TEXT NOT NULL,
                date_sec INTEGER NOT NULL,
                deleted_at_ms INTEGER NOT NULL,
                PRIMARY KEY (chat_id, message_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_deleted_chat ON deleted_messages (chat_id, date_sec DESC)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS edit_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chat_id INTEGER NOT NULL,
                message_id INTEGER NOT NULL,
                previous_text TEXT NOT NULL,
                edited_at_sec INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_edit_chat_msg ON edit_history (chat_id, message_id, id DESC)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    suspend fun saveDeletedMessage(record: SavedDeletedRecord) =
        withContext(LineDispatchers.backgroundIo) {
            runCatching {
                val values = ContentValues().apply {
                    put("chat_id", record.chatId)
                    put("message_id", record.messageId)
                    put("sender_name", record.senderName)
                    put("is_outgoing", if (record.isOutgoing) 1 else 0)
                    put("text", record.text)
                    put("caption", record.caption)
                    put("media_kind", record.mediaKind)
                    put("date_sec", record.dateSec)
                    put("deleted_at_ms", record.deletedAtMs)
                }
                writableDatabase.insertWithOnConflict(
                    "deleted_messages",
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
        }

    suspend fun getDeletedMessages(chatId: Long): List<SavedDeletedRecord> =
        withContext(LineDispatchers.backgroundIo) {
            val out = mutableListOf<SavedDeletedRecord>()
            runCatching {
                readableDatabase.rawQuery(
                    """
                    SELECT chat_id, message_id, sender_name, is_outgoing, text, caption, media_kind, date_sec, deleted_at_ms
                    FROM deleted_messages WHERE chat_id = ? ORDER BY date_sec DESC LIMIT 200
                    """.trimIndent(),
                    arrayOf(chatId.toString())
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        out.add(
                            SavedDeletedRecord(
                                chatId = cursor.getLong(0),
                                messageId = cursor.getLong(1),
                                senderName = cursor.getString(2),
                                isOutgoing = cursor.getInt(3) != 0,
                                text = cursor.getString(4),
                                caption = cursor.getString(5),
                                mediaKind = cursor.getString(6),
                                dateSec = cursor.getInt(7),
                                deletedAtMs = cursor.getLong(8)
                            )
                        )
                    }
                }
            }
            out
        }

    suspend fun saveEditRevision(
        chatId: Long,
        messageId: Long,
        previousText: String,
        editedAtSec: Int
    ) = withContext(LineDispatchers.backgroundIo) {
        if (previousText.isBlank()) return@withContext
        runCatching {
            val values = ContentValues().apply {
                put("chat_id", chatId)
                put("message_id", messageId)
                put("previous_text", previousText)
                put("edited_at_sec", editedAtSec)
            }
            writableDatabase.insert("edit_history", null, values)
        }
    }

    suspend fun getEditHistory(chatId: Long, messageId: Long): List<SavedEditRecord> =
        withContext(LineDispatchers.backgroundIo) {
            val out = mutableListOf<SavedEditRecord>()
            runCatching {
                readableDatabase.rawQuery(
                    """
                    SELECT previous_text, edited_at_sec FROM edit_history
                    WHERE chat_id = ? AND message_id = ? ORDER BY id DESC
                    """.trimIndent(),
                    arrayOf(chatId.toString(), messageId.toString())
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        out.add(SavedEditRecord(cursor.getString(0), cursor.getInt(1)))
                    }
                }
            }
            out
        }

    suspend fun getEditCountsForChat(chatId: Long): Map<Long, Int> =
        withContext(LineDispatchers.backgroundIo) {
            val map = HashMap<Long, Int>()
            runCatching {
                readableDatabase.rawQuery(
                    "SELECT message_id, COUNT(*) FROM edit_history WHERE chat_id = ? GROUP BY message_id",
                    arrayOf(chatId.toString())
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        map[cursor.getLong(0)] = cursor.getInt(1)
                    }
                }
            }
            map
        }

    suspend fun getHistoryCounts(): Pair<Int, Int> =
        withContext(LineDispatchers.backgroundIo) {
            var deleted = 0
            var edits = 0
            runCatching {
                readableDatabase.rawQuery("SELECT COUNT(*) FROM deleted_messages", null).use { c ->
                    if (c.moveToFirst()) deleted = c.getInt(0)
                }
                readableDatabase.rawQuery("SELECT COUNT(*) FROM edit_history", null).use { c ->
                    if (c.moveToFirst()) edits = c.getInt(0)
                }
            }
            deleted to edits
        }

    suspend fun clearAllHistory() = withContext(LineDispatchers.backgroundIo) {
        runCatching {
            writableDatabase.delete("deleted_messages", null, null)
            writableDatabase.delete("edit_history", null, null)
        }
    }

    companion object {
        private const val DB_NAME = "linegram_ayu_history.db"
        private const val DB_VERSION = 1
    }
}
