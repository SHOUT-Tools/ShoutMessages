package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.services.codec.BufferId

@Dao
interface ShoutMessagePartsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(messagePart: ShoutMessagePart)

    @Query("SELECT * FROM message_parts WHERE buffer_id =:bufferId ORDER BY part_index ASC")
    fun getMessageParts(bufferId: BufferId): List<ShoutMessagePart>

    @Query("DELETE FROM message_parts WHERE buffer_id = :bufferId")
    fun deleteMessageParts(bufferId: BufferId)

}
