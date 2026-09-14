package tools.shout.mobile.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import tools.shout.mobile.utils.encryption.EncryptableString
import tools.shout.mobile.utils.misc.Timestamp

@Entity(tableName = "shout_sending_jobs")
data class ShoutSendingJob (
    @PrimaryKey(autoGenerate = true)  val id: Long,
//    @ColumnInfo("shout_id") val shoutId: Long,
    @ColumnInfo("phone_number") val phoneNumber: String,
    @ColumnInfo("num_parts_sent") val partsSent: Int = 0,
    @ColumnInfo("num_parts_total") val total: Int,
    @ColumnInfo("created") val created: Long = Timestamp.inMs(),
    @ColumnInfo("is_paused") val isPaused: Boolean = false,
    @ColumnInfo("is_canceled") val isCanceled: Boolean = false
)
