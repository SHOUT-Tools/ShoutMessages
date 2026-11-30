package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import tools.shout.mobile.models.ShoutSendingJob
import tools.shout.mobile.utils.codec.BufferId

@Dao
interface ShoutSendingJobsDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrUpdate(newSendingJob: ShoutSendingJob): BufferId?

    @Query("SELECT * from shout_sending_jobs")
    fun getAll(): List<ShoutSendingJob>

    @Query("UPDATE shout_sending_jobs SET is_canceled = true WHERE id=:id")
    fun cancel(id: Long)

    @Query("UPDATE shout_sending_jobs SET is_paused = true WHERE id=:id")
    fun pause(id: Long)

    @Query("UPDATE shout_sending_jobs SET is_paused = false WHERE id=:id")
    fun unpause(id: Long)

    @Query("UPDATE shout_sending_jobs SET num_parts_sent = :numPartsSent WHERE id=:id")
    fun updateProgress(id: Long, numPartsSent: Int)

    @Query("DELETE FROM shout_sending_jobs WHERE id=:id")
    fun delete(id: Long)

    @Query("SELECT * FROM shout_sending_jobs WHERE phone_number = :phoneNumber ORDER BY created ASC")
    fun watchOutgoingJobs(phoneNumber: String): Flow<List<ShoutSendingJob>>

    @Query("DELETE FROM shout_sending_jobs WHERE phone_number = :phoneNumber")
    fun deleteJobsForPhoneNumber(phoneNumber: String)

}
