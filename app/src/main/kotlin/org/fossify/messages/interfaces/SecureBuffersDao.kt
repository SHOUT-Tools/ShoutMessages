package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import tools.shout.mobile.models.SecureMessageBuffer
import tools.shout.mobile.models.ShoutSessionId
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
    fun getSequencesBySessionId(sessionId: ShoutSessionId): List<SecureMessageBuffer>

    @Query("SELECT * FROM secure_buffers")
    suspend fun getAll(): List<SecureMessageBuffer>

    @Query("DELETE FROM secure_buffers WHERE id = :id")
    suspend fun deleteShoutMessageBuffer(id: BufferId)

    @Query("DELETE FROM secure_buffers")
    suspend fun clear()

    @Query("SELECT * FROM secure_buffers WHERE phone_number = :phoneNumber AND is_data = 1 ORDER BY time_created_ms ASC")
    fun watchDataBuffers(phoneNumber: String): Flow<List<SecureMessageBuffer>>

    @Query("SELECT * FROM secure_buffers WHERE phone_number = :phoneNumber")
    fun getBuffers(phoneNumber: String): List<SecureMessageBuffer>

    @Query("UPDATE secure_buffers SET num_parts_received = num_parts_received + 1, time_we_last_received_part_ms = :timestamp WHERE id = :id")
    suspend fun incrementPartsReceived(id: BufferId, timestamp: Long)

}
