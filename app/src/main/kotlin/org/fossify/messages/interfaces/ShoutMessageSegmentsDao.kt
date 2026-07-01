package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.codec.SequenceId
import org.gisa.shout.utils.codec.MessageId

@Dao
interface ShoutMessageSegmentsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertOrUpdate(messagePart: ShoutMessageSegment): Long?

    @Query("SELECT * FROM message_segments WHERE message_id =:messageId AND direction = 0 AND phoneNumber = :phoneNumber ORDER BY segment_index ASC")
    suspend fun getIncomingMessageSegments(messageId: MessageId, phoneNumber: String): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageId AND direction = 1 ORDER BY segment_index ASC")
    suspend fun getOutgoingMessageSegments(messageId: MessageId): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageId AND direction = 0 AND segment_index =:index AND phoneNumber = :phoneNumber")
    suspend fun getIncomingMessageSegment(messageId: MessageId, index: Int, phoneNumber: String): ShoutMessageSegment?

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageId AND direction = 1 AND segment_index =:index")
    suspend fun getOutgoingMessageSegment(messageId: MessageId, index: Int): ShoutMessageSegment?

    @Query("DELETE FROM message_segments WHERE message_Id =:messageId AND direction = 0 AND phoneNumber =:phoneNumber")
    suspend fun deleteIncomingMessageSegments(messageId: MessageId, phoneNumber: String)

    @Query("SELECT * from message_segments WHERE message_Id =:messageId AND segment_index IN(:indices) AND direction = 1")
    suspend fun getRequestedMessageSegments(messageId: MessageId, indices: List<Int>): List<ShoutMessageSegment>

    @Query("SELECT * from message_segments WHERE sequence_id=:sequenceId")
    suspend fun getAllSegmentsForSequence(sequenceId: SequenceId): List<ShoutMessageSegment>

    @Query("SELECT * from message_segments")
    suspend fun getAllMessageSegments(): List<ShoutMessageSegment>
    
    @Query("SELECT * from message_segments WHERE content=:content")
    suspend fun getMessageSegmentWithContent(content: String): ShoutMessageSegment?

    @Query("DELETE FROM message_segments")
    suspend fun clear()
}
