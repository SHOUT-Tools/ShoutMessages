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
    fun insertOrUpdate(shoutSession: ShoutSession): ShoutSessionId

    @Query("SELECT * FROM shout_relationships")
    fun getAll(): List<ShoutSession>

    @Query("SELECT * FROM shout_relationships WHERE thread_id=:threadId")
    fun getShoutRelationshipForThread(threadId: ThreadId): ShoutSession?

    @Query(value = "SELECT * FROM shout_relationships WHERE id=:id")
    fun getShoutSessionWithId(id: ShoutSessionId): ShoutSession?

    @Query("DELETE FROM shout_relationships WHERE id=:id")
    fun deleteShoutRelationship(id: ShoutSessionId)

    @Query("DELETE FROM shout_relationships WHERE id=:id")
    fun deleteShoutRelationshipByThreadId(id: ShoutSessionId)

}
