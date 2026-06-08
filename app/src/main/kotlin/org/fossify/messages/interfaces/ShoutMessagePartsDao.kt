package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.utils.codec.ParentId

@Dao
interface ShoutMessagePartsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(messagePart: ShoutMessagePart)

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 0 ORDER BY part_index ASC")
    fun getIncomingMessageParts(parentId: ParentId): List<ShoutMessagePart>

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 1 ORDER BY part_index ASC")
    fun getOutgoingMessageParts(parentId: ParentId): List<ShoutMessagePart>

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 0 AND part_index =:index")
    fun getIncomingMessagePart(parentId: ParentId, index: Int): ShoutMessagePart?

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 1 AND part_index =:index")
    fun getOutgoingMessagePart(parentId: ParentId, index: Int): ShoutMessagePart?

    @Query("DELETE FROM message_parts WHERE parent_id = :parentId AND direction=:direction")
    fun deleteMessageParts(parentId: ParentId, direction: Int)

    @Query("SELECT MAX(parent_id) FROM message_parts WHERE direction = 1")
    fun getLastOutgoingParentId(): Int

}
