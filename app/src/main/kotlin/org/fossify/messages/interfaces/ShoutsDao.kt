package org.fossify.messages.interfaces

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.fossify.messages.models.RecycleBinMessage
import tools.shout.mobile.models.Shout
import tools.shout.mobile.models.SecureSessionId

@Dao
interface ShoutsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertOrUpdate(shout: Shout)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertRecycleBinEntry(recycleBinMessage: RecycleBinMessage)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertOrIgnore(message: Shout): Long

    @Query("SELECT * FROM shouts")
    fun getAll(): List<Shout>

    @Query("SELECT shouts.* FROM shouts LEFT OUTER JOIN recycle_bin_messages ON shouts.id = recycle_bin_messages.id WHERE recycle_bin_messages.id IS NOT NULL")
    fun getAllRecycleBinMessages(): List<Shout>

    @Query("SELECT shouts.* FROM shouts LEFT OUTER JOIN recycle_bin_messages ON shouts.id = recycle_bin_messages.id WHERE recycle_bin_messages.id IS NOT NULL AND recycle_bin_messages.deleted_ts < :timestamp")
    fun getOldRecycleBinMessages(timestamp: Long): List<Shout>

    @Query("SELECT * FROM shouts WHERE thread_id = :threadId")
    fun getAllShoutsForThread(threadId: Long): List<Shout>

    @Query("SELECT * FROM shouts WHERE thread_id = :threadId")
    fun watchAllShoutsForThread(threadId: Long): Flow<List<Shout>>

    @Query("SELECT * FROM shouts WHERE sender_phone_number = :phoneNumber")
    fun watchAllShoutsForPhoneNumber(phoneNumber: String): Flow<List<Shout>>

    @Query("SELECT shouts.* FROM shouts LEFT OUTER JOIN recycle_bin_messages ON shouts.id = recycle_bin_messages.id WHERE recycle_bin_messages.id IS NULL AND thread_id = :threadId")
    fun getNonRecycledThreadMessages(threadId: Long): List<Shout>

    @Query("SELECT shouts.* FROM shouts LEFT OUTER JOIN recycle_bin_messages ON shouts.id = recycle_bin_messages.id WHERE recycle_bin_messages.id IS NOT NULL AND thread_id = :threadId")
    fun getThreadMessagesFromRecycleBin(threadId: Long): List<Shout>

    @Query("SELECT shouts.* FROM shouts LEFT OUTER JOIN recycle_bin_messages ON shouts.id = recycle_bin_messages.id WHERE recycle_bin_messages.id IS NULL AND thread_id = :threadId AND is_scheduled = 1")
    fun getScheduledThreadMessages(threadId: Long): List<Shout>

    @Query("SELECT * FROM shouts WHERE thread_id = :threadId AND id = :messageId AND is_scheduled = 1")
    fun getScheduledMessageWithId(threadId: Long, messageId: Long): Shout

    @Query("SELECT COUNT(*) FROM recycle_bin_messages")
    fun getArchivedCount(): Int

    @Query("SELECT * FROM shouts WHERE body LIKE :text")
    fun getMessagesWithText(text: String): List<Shout>

    @Query("UPDATE shouts SET read = 1 WHERE id = :id")
    fun markRead(id: Long)

    @Query("SELECT * FROM shouts WHERE read = 0")
    fun getUnreadShouts(): LiveData<List<Shout>>

    @Query("UPDATE shouts SET read = 1 WHERE session_id = :sessionId")
    fun markShoutsReadForPhoneNumber(sessionId: SecureSessionId)

    @Query("UPDATE shouts SET type = :type WHERE id = :id")
    fun updateType(id: Long, type: Int): Int

    @Query("UPDATE shouts SET status = :status WHERE id = :id")
    fun updateStatus(id: Long, status: Int): Int

    @Transaction
    fun delete(id: Long) {
        deleteFromMessages(id)
        deleteFromRecycleBin(id)
    }

    @Query("DELETE FROM shouts WHERE id = :id")
    fun deleteFromMessages(id: Long)

    @Query("DELETE FROM recycle_bin_messages WHERE id = :id")
    fun deleteFromRecycleBin(id: Long)

    @Transaction
    fun deleteThreadMessages(threadId: Long) {
        deleteThreadMessagesFromRecycleBin(threadId)
        deleteAllThreadMessages(threadId)
    }

    @Query("DELETE FROM shouts WHERE thread_id = :threadId")
    fun deleteAllThreadMessages(threadId: Long)

    @Query("DELETE FROM recycle_bin_messages WHERE id IN (SELECT id FROM shouts WHERE thread_id = :threadId)")
    fun deleteThreadMessagesFromRecycleBin(threadId: Long)

    @Query("DELETE FROM shouts WHERE sender_phone_number = :phoneNumber")
    suspend fun deleteShoutsFromPhoneNumber(phoneNumber: String)

    @Query("DELETE FROM shouts")
    fun deleteAll()

    @Query("SELECT COUNT(*) FROM shouts WHERE read = 0 AND thread_id = :threadId")
    fun getUnreadMessageCount(threadId: Long): Int
}
