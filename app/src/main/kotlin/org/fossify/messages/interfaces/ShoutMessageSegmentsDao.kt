package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.codec.ParentId

@Dao
interface ShoutMessageSegmentsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(messagePart: ShoutMessageSegment)

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 0 ORDER BY part_index ASC")
    fun getIncomingMessageSegments(parentId: ParentId): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 1 ORDER BY part_index ASC")
    fun getOutgoingMessageSegments(parentId: ParentId): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 0 AND part_index =:index")
    fun getIncomingMessageSegment(parentId: ParentId, index: Int): ShoutMessageSegment?

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 1 AND part_index =:index")
    fun getOutgoingMessageSegment(parentId: ParentId, index: Int): ShoutMessageSegment?

    @Query("DELETE FROM message_parts WHERE parent_id = :parentId AND direction = 0")
    fun deleteIncomingMessageSegments(parentId: ParentId)

    @Query("SELECT * from message_parts WHERE parent_id = :parentId AND part_index IN(:indices) AND direction = 1")
    fun getRequestedMessageSegments(parentId: ParentId, indices: List<Int>): List<ShoutMessageSegment>

    @Query("SELECT MAX(parent_id) FROM message_parts WHERE direction = 1")
    fun getPreviousOutgoingParentId(): Int

    @Query("DELETE FROM message_parts")
    fun clear()
}
