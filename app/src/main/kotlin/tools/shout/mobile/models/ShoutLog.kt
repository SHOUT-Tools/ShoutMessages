package tools.shout.mobile.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import tools.shout.mobile.utils.misc.Timestamp

@Entity(tableName="shout_logs")
data class ShoutLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = Timestamp.inMs(),

    @ColumnInfo(name = "text")
    val text: String
)
