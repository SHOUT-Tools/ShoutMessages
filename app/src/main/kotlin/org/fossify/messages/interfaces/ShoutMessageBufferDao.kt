package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.models.ShoutMessageBuffer
import org.gisa.shout.utils.codec.BufferId

@Dao
interface ShoutMessageBufferDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(collection: ShoutMessageBuffer)

    @Query("SELECT * FROM shout_message_buffers WHERE id =:id")
    fun getBuffer(id: BufferId): ShoutMessageBuffer?

    @Query("SELECT * FROM shout_message_buffers")
    fun getAll(): List<ShoutMessageBuffer>?

    @Query("DELETE FROM shout_message_buffers WHERE id = :id")
    fun deleteShoutMessageBuffer(id: BufferId)

}
