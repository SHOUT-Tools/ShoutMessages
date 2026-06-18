package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.models.ShoutIncomingMessageBuffer
import org.gisa.shout.utils.codec.ParentMessageId

@Dao
interface ShoutMessageBufferDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(collection: ShoutIncomingMessageBuffer)

    @Query("SELECT * FROM shout_message_buffers WHERE id =:id")
    fun getBuffer(id: ParentMessageId): ShoutIncomingMessageBuffer?

    @Query("SELECT * FROM shout_message_buffers")
    fun getAll(): List<ShoutIncomingMessageBuffer>?

    @Query("DELETE FROM shout_message_buffers WHERE id = :id")
    fun deleteShoutMessageBuffer(id: ParentMessageId)

}
