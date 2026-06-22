package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.fossify.commons.models.PhoneNumber
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.codec.ParentId

@Dao
interface ShoutMessageSegmentsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(messagePart: ShoutMessageSegment)

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 0 AND phoneNumber = :phoneNumber ORDER BY part_index ASC")
    fun getIncomingMessageSegments(parentId: ParentId, phoneNumber: String): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 1 ORDER BY part_index ASC")
    fun getOutgoingMessageSegments(parentId: ParentId): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 0 AND part_index =:index AND phoneNumber = :phoneNumber")
    fun getIncomingMessageSegment(parentId: ParentId, index: Int, phoneNumber: String): ShoutMessageSegment?

    @Query("SELECT * FROM message_parts WHERE parent_id = :parentId AND direction = 1 AND part_index =:index")
    fun getOutgoingMessageSegment(parentId: ParentId, index: Int): ShoutMessageSegment?

    @Query("DELETE FROM message_parts WHERE parent_id = :parentId AND direction = 0 AND phoneNumber =:phoneNumber")
    fun deleteIncomingMessageSegments(parentId: ParentId, phoneNumber: String)

    @Query("SELECT * from message_parts WHERE parent_id = :parentId AND part_index IN(:indices) AND direction = 1")
    fun getRequestedMessageSegments(parentId: ParentId, indices: List<Int>): List<ShoutMessageSegment>

    @Query("DELETE FROM message_parts")
    fun clear()
}
