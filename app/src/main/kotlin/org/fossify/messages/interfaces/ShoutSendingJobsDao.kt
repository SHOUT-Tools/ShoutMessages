package org.fossify.messages.interfaces

import androidx.room.Query

interface ShoutSendingJobsDao {
    @Query("SELECT * from shout_sending_jobs")
    fun getAll()

    @Query("UPDATE shout_sending_jobs SET is_canceled = true WHERE id=:id")
    fun cancel(id: Long)

    @Query("UPDATE shout_sending_jobs SET is_paused = true WHERE id=:id")
    fun pause(id: Long)

    @Query("UPDATE shout_sending_jobs SET is_paused = false WHERE id=:id")
    fun unpause(id: Long)

}
