package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import org.gisa.shout.models.ShoutSequence
import org.gisa.shout.utils.codec.MessageIdentityId

@Dao
interface ShoutSequenceDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    suspend fun insertOrUpdate(newBuffer: ShoutSequence): Long?

    @Update
    suspend fun updateBuffer(buffer: ShoutSequence)

    @Query("SELECT * FROM shout_sequences WHERE id=:id")
    suspend fun getSequenceById(id: Long): ShoutSequence

    @Query("SELECT * FROM shout_sequences WHERE message_identity_id=:messageIdentityId AND phone_number = :phoneNumber")
    suspend fun getSequenceByMessageId(messageIdentityId: MessageIdentityId, phoneNumber: String): ShoutSequence?

    @Query("SELECT * FROM shout_sequences")
    suspend fun getAll(): List<ShoutSequence>?

    @Query("DELETE FROM shout_sequences WHERE id = :id")
    suspend fun deleteShoutMessageBuffer(id: Long)

}
