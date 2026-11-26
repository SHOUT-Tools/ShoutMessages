package org.fossify.messages.interfaces

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import tools.shout.mobile.models.Session
import tools.shout.mobile.models.SessionId

@Dao
interface SessionsDao {
    @Insert(onConflict = OnConflictStrategy.Companion.REPLACE)
    fun insertOrUpdate(session: Session): SessionId

    @Transaction
    fun update(session: Session) {
        session.stateLastUpdated = (System.currentTimeMillis() / 1000).toInt()
        insertOrUpdate(session)
    }

    @Query("SELECT * FROM sessions")
    fun getAll(): List<Session>

    @Query("SELECT * FROM sessions")
    fun getLiveSessions(): LiveData<List<Session>>

    @Query("SELECT * FROM sessions WHERE phone_number=:phoneNumber")
    fun getSessionWithPhoneNumber(phoneNumber: String): Session?

    @Query(value = "SELECT * FROM sessions WHERE id=:id")
    fun getSession(id: SessionId): Session?

    @Query("DELETE FROM sessions WHERE id=:id")
    fun deleteSession(id: SessionId)

    @Query("DELETE FROM sessions WHERE phone_number=:phoneNumber")
    fun deleteSessionWithPhoneNumber(phoneNumber: String)

    @Query("SELECT * FROM sessions WHERE id = :sessionId")
    fun watchSession(sessionId: Long): Flow<Session?>

}
