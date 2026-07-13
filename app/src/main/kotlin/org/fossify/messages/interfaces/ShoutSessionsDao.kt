package org.fossify.messages.interfaces

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.models.ShoutSessionId

@Dao
interface ShoutSessionsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(shoutSession: ShoutSession): ShoutSessionId

    @Transaction
    fun update(shoutSession: ShoutSession) {
        shoutSession.stateLastUpdated = (System.currentTimeMillis() / 1000).toInt()
        insertOrUpdate(shoutSession)
    }

    @Query("SELECT * FROM shout_sessions")
    fun getAll(): List<ShoutSession>

    @Query("SELECT * FROM shout_sessions")
    fun getLiveSessions(): LiveData<List<ShoutSession>>

    @Query("SELECT * FROM shout_sessions WHERE phone_number=:phoneNumber")
    fun getShoutSessionWithPhoneNumber(phoneNumber: String): ShoutSession?

    @Query(value = "SELECT * FROM shout_sessions WHERE id=:id")
    fun getShoutSession(id: ShoutSessionId): ShoutSession?

    @Query("DELETE FROM shout_sessions WHERE id=:id")
    fun deleteShoutSession(id: ShoutSessionId)

    @Query("DELETE FROM shout_sessions WHERE phone_number=:phoneNumber")
    fun deleteShoutSessionWithPhoneNumber(phoneNumber: String)

    @Query("SELECT * FROM shout_sessions WHERE id = :sessionId")
    fun watchSession(sessionId: Long): Flow<ShoutSession?>

}
