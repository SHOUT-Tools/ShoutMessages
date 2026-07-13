package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import tools.shout.mobile.models.ShoutMessageSegment
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.codec.MessageId

@Dao
interface ShoutMessageSegmentsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertOrUpdate(messagePart: ShoutMessageSegment): Long?

    @Query("SELECT * FROM message_segments WHERE message_id =:messageId AND direction = 0 AND phone_number = :phoneNumber ORDER BY segment_index ASC")
    suspend fun getIncomingMessageSegments(messageId: MessageId, phoneNumber: String): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageId AND direction = 1 ORDER BY segment_index ASC")
    suspend fun getOutgoingMessageSegments(messageId: MessageId): List<ShoutMessageSegment>

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageId AND direction = 0 AND segment_index =:index AND phone_number = :phoneNumber")
    suspend fun getIncomingMessageSegment(messageId: MessageId, index: Int, phoneNumber: String): ShoutMessageSegment?

    @Query("SELECT * FROM message_segments WHERE message_Id =:messageId AND direction = 1 AND segment_index =:index")
    suspend fun getOutgoingMessageSegment(messageId: MessageId, index: Int): ShoutMessageSegment?

    @Query("DELETE FROM message_segments WHERE message_Id =:messageId AND direction = 0 AND phone_number =:phoneNumber")
    suspend fun deleteIncomingMessageSegments(messageId: MessageId, phoneNumber: String)

    @Query("SELECT * from message_segments WHERE message_Id =:messageId AND segment_index IN(:indices) AND direction = 1")
    suspend fun getRequestedMessageSegments(messageId: MessageId, indices: List<Int>): List<ShoutMessageSegment>

    @Query("SELECT * from message_segments WHERE buffer_id=:bufferId")
    suspend fun getAllSegmentsForBuffer(bufferId: BufferId): List<ShoutMessageSegment>

    @Query("SELECT * from message_segments WHERE phone_number=:phoneNumber")
    fun watchAllSegmentsForPhoneNumber(phoneNumber: String): Flow<List<ShoutMessageSegment>>

    @Query("SELECT * from message_segments")
    suspend fun getAllMessageSegments(): List<ShoutMessageSegment>
    
    @Query("SELECT * from message_segments WHERE content=:content")
    suspend fun getMessageSegmentWithContent(content: String): ShoutMessageSegment?

    @Query("DELETE FROM message_segments")
    suspend fun clear()
}
