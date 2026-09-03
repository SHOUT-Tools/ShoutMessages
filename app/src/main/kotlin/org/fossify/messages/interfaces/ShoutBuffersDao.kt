package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import tools.shout.mobile.models.ShoutMessageBuffer
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.codec.MessageId
import java.sql.Timestamp

@Dao
interface ShoutBuffersDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrUpdate(newBuffer: ShoutMessageBuffer): BufferId?

    @Update
    suspend fun updateBuffer(buffer: ShoutMessageBuffer)

    @Query("SELECT * FROM shout_buffers WHERE id=:id")
    suspend fun getBufferById(id: BufferId): ShoutMessageBuffer

    @Query("SELECT * FROM shout_buffers WHERE message_id=:messageId AND phone_number = :phoneNumber")
    suspend fun getBufferByMessageId(messageId: MessageId, phoneNumber: String): ShoutMessageBuffer?

    @Query("SELECT * FROM shout_buffers WHERE phone_number = :sessionId")
    fun getSequencesBySessionId(sessionId: ShoutSessionId): List<ShoutMessageBuffer>

    @Query("SELECT * FROM shout_buffers")
    suspend fun getAll(): List<ShoutMessageBuffer>

    @Query("DELETE FROM shout_buffers WHERE id = :id")
    suspend fun deleteShoutMessageBuffer(id: BufferId)

    @Query("DELETE FROM shout_buffers")
    suspend fun clear()

    @Query("SELECT * FROM shout_buffers WHERE phone_number = :phoneNumber AND is_data = 1 ORDER BY time_created_ms ASC")
    fun watchDataBuffers(phoneNumber: String): Flow<List<ShoutMessageBuffer>>

    @Query("SELECT * FROM shout_buffers WHERE phone_number = :phoneNumber")
    fun getBuffers(phoneNumber: String): List<ShoutMessageBuffer>

    @Query("UPDATE shout_buffers SET num_parts_received = num_parts_received + 1, time_we_last_received_part_ms = :timestamp WHERE id = :id")
    suspend fun incrementPartsReceived(id: BufferId, timestamp: Long)

    @Query("UPDATE shout_buffers SET is_canceled = true WHERE id=:id")
    suspend fun cancelBuffer(id: BufferId)

    @Query("UPDATE shout_buffers SET is_paused = true WHERE id=:id")
    suspend fun pauseBuffer(id: BufferId)

    @Query("UPDATE shout_buffers SET is_paused = false WHERE id=:id")
    suspend fun unpauseBuffer(id: BufferId)


}
