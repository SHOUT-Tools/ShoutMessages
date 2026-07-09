package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.gisa.shout.models.ShoutMessageBuffer
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.codec.BufferId
import org.gisa.shout.utils.codec.MessageId

@Dao
interface ShoutBuffersDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertOrUpdate(newBuffer: ShoutMessageBuffer): Long?

    @Update
    suspend fun updateBuffer(buffer: ShoutMessageBuffer)

    @Query("SELECT * FROM shout_buffers WHERE id=:id")
    suspend fun getBufferById(id: Long): ShoutMessageBuffer

    @Query("SELECT * FROM shout_buffers WHERE message_id=:messageId AND phone_number = :phoneNumber")
    suspend fun getSequenceByMessageId(messageId: MessageId, phoneNumber: String): ShoutMessageBuffer?

    @Query("SELECT * FROM shout_buffers WHERE phone_number = :sessionId")
    fun getSequencesBySessionId(sessionId: ShoutSessionId): List<ShoutMessageBuffer>

    @Query("SELECT * FROM shout_buffers")
    suspend fun getAll(): List<ShoutMessageBuffer>?

    @Query("DELETE FROM shout_buffers WHERE id = :id")
    suspend fun deleteShoutMessageBuffer(id: Long)

    @Query("DELETE FROM shout_buffers")
    suspend fun clear()

    @Query("SELECT * FROM shout_buffers WHERE phone_number = :phoneNumber")
    fun watchBuffers(phoneNumber: String): Flow<List<ShoutMessageBuffer>>

    @Query("SELECT * FROM shout_buffers WHERE phone_number = :phoneNumber")
    fun getBuffers(phoneNumber: String): List<ShoutMessageBuffer>

}
