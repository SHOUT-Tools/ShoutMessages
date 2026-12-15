package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import tools.shout.mobile.models.SecureMessageBuffer
import tools.shout.mobile.models.SessionId
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.codec.MessageId

@Dao
interface SecureBuffersDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrUpdate(newBuffer: SecureMessageBuffer): BufferId?

    @Update
    suspend fun updateBuffer(buffer: SecureMessageBuffer)

    @Query("SELECT * FROM secure_buffers WHERE id=:id")
    suspend fun getBufferById(id: BufferId): SecureMessageBuffer

    @Query("SELECT * FROM secure_buffers WHERE message_id=:messageId AND phone_number = :phoneNumber")
    suspend fun getBufferByMessageId(messageId: MessageId, phoneNumber: String): SecureMessageBuffer?

    @Query("SELECT * FROM secure_buffers WHERE phone_number = :sessionId")
    fun getSequencesBySessionId(sessionId: SessionId): List<SecureMessageBuffer>

    @Query("SELECT * FROM secure_buffers")
    suspend fun getAll(): List<SecureMessageBuffer>

    @Query("DELETE FROM secure_buffers WHERE id = :id")
    suspend fun deleteSecureMessageBuffer(id: BufferId)

    @Query("UPDATE secure_buffers SET is_canceled = 1 WHERE message_id = :messageId AND phone_number = :phoneNumber AND is_data = 1 AND is_canceled = 0")
    suspend fun markIncomingBufferCanceled(messageId: MessageId, phoneNumber: String): Int

    @Query("DELETE FROM message_segments WHERE buffer_id IN (SELECT id FROM secure_buffers WHERE message_id = :messageId AND phone_number = :phoneNumber)")
    suspend fun deleteIncomingBufferSegments(messageId: MessageId, phoneNumber: String)

    @Transaction
    suspend fun cancelIncomingBuffer(messageId: MessageId, phoneNumber: String) {
        if (markIncomingBufferCanceled(messageId, phoneNumber) > 0) {
            deleteIncomingBufferSegments(messageId, phoneNumber)
        }
    }

    @Query("DELETE FROM secure_buffers")
    suspend fun clear()

    @Query("SELECT * FROM secure_buffers WHERE phone_number = :phoneNumber AND is_data = 1 AND is_canceled = 0 ORDER BY time_created_ms ASC")
    fun watchDataBuffers(phoneNumber: String): Flow<List<SecureMessageBuffer>>

    @Query("SELECT * FROM secure_buffers WHERE phone_number = :phoneNumber")
    fun getBuffers(phoneNumber: String): List<SecureMessageBuffer>

    @Query("UPDATE secure_buffers SET num_parts_received = num_parts_received + 1, time_we_last_received_part_ms = :timestamp WHERE id = :id")
    suspend fun incrementPartsReceived(id: BufferId, timestamp: Long)

}
