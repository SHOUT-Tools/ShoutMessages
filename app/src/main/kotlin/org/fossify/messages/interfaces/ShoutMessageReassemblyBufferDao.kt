package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import org.gisa.shout.models.ShoutMessageReassemblyBuffer
import org.gisa.shout.utils.codec.MessageIdentityId

@Dao
interface ShoutMessageReassemblyBufferDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertOrUpdate(newBuffer: ShoutMessageReassemblyBuffer): Long?

    @Update
    suspend fun updateBuffer(buffer: ShoutMessageReassemblyBuffer)

    @Query("SELECT * FROM shout_message_buffers WHERE id=:id")
    suspend fun getBufferById(id: Long): ShoutMessageReassemblyBuffer

    @Query("SELECT * FROM shout_message_buffers WHERE message_identity_id=:messageIdentityId AND phone_number = :phoneNumber")
    suspend fun getReassemblyBufferFromMessageIdentifierId(messageIdentityId: MessageIdentityId, phoneNumber: String): ShoutMessageReassemblyBuffer?

    @Query("SELECT * FROM shout_message_buffers")
    suspend fun getAll(): List<ShoutMessageReassemblyBuffer>?

    @Query("DELETE FROM shout_message_buffers WHERE id = :id")
    suspend fun deleteShoutMessageBuffer(id: Long)

}
