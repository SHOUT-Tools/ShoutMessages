package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId

@Dao
interface ShoutRelationshipsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(shoutSession: ShoutSession)
    @Query("SELECT * FROM shout_relationships")
    fun getAll(): List<ShoutSession>

    @Query("SELECT * FROM shout_relationships WHERE thread_id=:threadId")
    fun getShoutRelationshipForConversation(threadId: ThreadId): ShoutSession?

    @Query("DELETE FROM shout_relationships WHERE id=:id")
    fun deleteShoutRelationship(id: ShoutSessionId)

    @Query("DELETE FROM shout_relationships WHERE thread_id=:threadId")
    fun deleteShoutRelationshipByThreadId(threadId: ThreadId)

}
