package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.codec.SequenceId
import org.gisa.shout.utils.codec.MessageIdentityId

@Dao
interface ShoutMessageSegmentsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertOrUpdate(messagePart: ShoutMessageSegment): Long?

    @Query("SELECT * FROM message_segments WHERE message_id =:messageIdentityId AND direction = 0 AND phoneNumber = :phoneNumber ORDER BY segment_index ASC")
    suspend fun getIncomingMessageSegments(messageIdentityId: MessageIdentityId, phoneNumber: String): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageIdentityId AND direction = 1 ORDER BY segment_index ASC")
    suspend fun getOutgoingMessageSegments(messageIdentityId: MessageIdentityId): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageIdentityId AND direction = 0 AND segment_index =:index AND phoneNumber = :phoneNumber")
    suspend fun getIncomingMessageSegment(messageIdentityId: MessageIdentityId, index: Int, phoneNumber: String): ShoutMessageSegment?

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageIdentityId AND direction = 1 AND segment_index =:index")
    suspend fun getOutgoingMessageSegment(messageIdentityId: MessageIdentityId, index: Int): ShoutMessageSegment?

    @Query("DELETE FROM message_segments WHERE message_Id =:messageIdentityId AND direction = 0 AND phoneNumber =:phoneNumber")
    suspend fun deleteIncomingMessageSegments(messageIdentityId: MessageIdentityId, phoneNumber: String)

    @Query("SELECT * from message_segments WHERE message_Id =:messageIdentityId AND segment_index IN(:indices) AND direction = 1")
    suspend fun getRequestedMessageSegments(messageIdentityId: MessageIdentityId, indices: List<Int>): List<ShoutMessageSegment>

    @Query("SELECT * from message_segments WHERE sequence_id=:sequenceId")
    suspend fun getAllSegmentsForSequence(sequenceId: SequenceId)

    @Query("SELECT * from message_segments")
    suspend fun getAllMessageSegments(): List<ShoutMessageSegment>
    
    @Query("SELECT * from message_segments WHERE content=:content")
    suspend fun getMessageSegmentWithContent(content: String): ShoutMessageSegment?

    @Query("DELETE FROM message_segments")
    suspend fun clear()
}
