package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.gisa.shout.models.ShoutSequence
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.utils.codec.MessageId

@Dao
interface ShoutSequenceDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertOrUpdate(newBuffer: ShoutSequence): Long?

    @Update
    suspend fun updateSequence(buffer: ShoutSequence)

    @Query("SELECT * FROM shout_sequences WHERE id=:id")
    suspend fun getSequenceById(id: Long): ShoutSequence

    @Query("SELECT * FROM shout_sequences WHERE message_id=:messageId AND phone_number = :phoneNumber")
    suspend fun getSequenceByMessageId(messageId: MessageId, phoneNumber: String): ShoutSequence?

    @Query("SELECT * FROM shout_sequences WHERE phone_number = :sessionId")
    fun getSequencesBySessionId(sessionId: ShoutSessionId): List<ShoutSequence>

    @Query("SELECT * FROM shout_sequences")
    suspend fun getAll(): List<ShoutSequence>?

    @Query("DELETE FROM shout_sequences WHERE id = :id")
    suspend fun deleteShoutMessageBuffer(id: Long)

    @Query("DELETE FROM shout_sequences")
    suspend fun clear()

    @Query("SELECT * FROM shout_sequences WHERE phone_number = :phoneNumber")
    fun watchSequences(phoneNumber: String): Flow<List<ShoutSequence>>


}
