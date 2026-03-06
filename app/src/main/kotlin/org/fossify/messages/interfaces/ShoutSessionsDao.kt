package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId

@Dao
interface ShoutSessionsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(shoutSession: ShoutSession): ShoutSessionId

    @Query("SELECT * FROM shout_sessions")
    fun getAll(): List<ShoutSession>

    // TODO: Deprecate in favor of session ID
    @Query("SELECT * FROM shout_sessions WHERE thread_id=:threadId")
    fun getShoutSessionWithThreadId(threadId: ThreadId): ShoutSession?

    @Query("SELECT * FROM shout_sessions WHERE phone_number=:phoneNumber")
    fun getShoutSessionWithPhoneNumber(phoneNumber: String): ShoutSession?

    @Query(value = "SELECT * FROM shout_sessions WHERE id=:id")
    fun getShoutSession(id: ShoutSessionId): ShoutSession?

    @Query("DELETE FROM shout_sessions WHERE id=:id")
    fun deleteShoutSession(id: ShoutSessionId)

    @Query("DELETE FROM shout_sessions WHERE phone_number=:phoneNumber")
    fun deleteShoutSessionWithPhoneNumber(phoneNumber: String)

//    @Query("DELETE FROM shout_sessions WHERE thread_id=:threadId")
//    fun deleteShoutSessionWithThreadId(threadId: ThreadId)
//

}
