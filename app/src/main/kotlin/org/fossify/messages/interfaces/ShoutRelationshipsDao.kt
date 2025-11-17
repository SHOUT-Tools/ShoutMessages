package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.models.ShoutRelationship
import org.gisa.shout.models.ShoutRelationshipId

@Dao
interface ShoutRelationshipsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(shoutRelationship: ShoutRelationship)
    @Query("SELECT * FROM shout_relationships")
    fun getAll(): List<ShoutRelationship>

    @Query("SELECT * FROM shout_relationships WHERE thread_id=:threadId")
    fun getShoutRelationshipForConversation(threadId: ThreadId): ShoutRelationship?

    @Query("DELETE FROM shout_relationships WHERE id=:id")
    fun deleteShoutRelationship(id: ShoutRelationshipId)

    @Query("DELETE FROM shout_relationships WHERE thread_id=:threadId")
    fun deleteShoutRelationshipByThreadId(threadId: ThreadId)

}
