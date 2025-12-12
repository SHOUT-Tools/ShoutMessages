package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId

@Dao
interface ShoutSessionsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(shoutSession: ShoutSession): ShoutSessionId

    @Query("SELECT * FROM shout_sessions")
    fun getAll(): List<ShoutSession>

    @Query("SELECT * FROM shout_sessions WHERE thread_id=:threadId")
    fun getShoutRelationshipForThread(threadId: ThreadId): ShoutSession?

    @Query(value = "SELECT * FROM shout_sessions WHERE id=:id")
    fun getShoutSessionWithId(id: ShoutSessionId): ShoutSession?

    @Query("DELETE FROM shout_sessions WHERE id=:id")
    fun deleteShoutRelationship(id: ShoutSessionId)

    @Query("DELETE FROM shout_sessions WHERE id=:id")
    fun deleteShoutRelationshipByThreadId(id: ShoutSessionId)

}
