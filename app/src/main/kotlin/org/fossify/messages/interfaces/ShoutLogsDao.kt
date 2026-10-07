package org.fossify.messages.interfaces

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import tools.shout.mobile.models.Shout
import tools.shout.mobile.models.ShoutLog


@Dao
interface ShoutLogsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertOrUpdate(log: ShoutLog)

    @Query("SELECT * FROM shout_logs")
    fun getAll(): List<ShoutLog>
}
