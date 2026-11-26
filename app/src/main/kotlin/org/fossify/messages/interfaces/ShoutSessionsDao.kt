package org.fossify.messages.interfaces

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import tools.shout.mobile.models.Session
import tools.shout.mobile.models.SecureSessionId

@Dao
interface ShoutSessionsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(session: Session): SecureSessionId

    @Transaction
    fun update(session: Session) {
        session.stateLastUpdated = (System.currentTimeMillis() / 1000).toInt()
        insertOrUpdate(session)
    }

    @Query("SELECT * FROM shout_sessions")
    fun getAll(): List<Session>

    @Query("SELECT * FROM shout_sessions")
    fun getLiveSessions(): LiveData<List<Session>>

    @Query("SELECT * FROM shout_sessions WHERE phone_number=:phoneNumber")
    fun getSessionWithPhoneNumber(phoneNumber: String): Session?

    @Query(value = "SELECT * FROM shout_sessions WHERE id=:id")
    fun getSession(id: SecureSessionId): Session?

    @Query("DELETE FROM shout_sessions WHERE id=:id")
    fun deleteSession(id: SecureSessionId)

    @Query("DELETE FROM shout_sessions WHERE phone_number=:phoneNumber")
    fun deleteSessionWithPhoneNumber(phoneNumber: String)

    @Query("SELECT * FROM shout_sessions WHERE id = :sessionId")
    fun watchSession(sessionId: Long): Flow<Session?>

}
