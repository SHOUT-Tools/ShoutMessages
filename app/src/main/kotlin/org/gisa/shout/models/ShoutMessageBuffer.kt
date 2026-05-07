package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.gisa.shout.Constants.RESEND_AFTER_SECS
import org.gisa.shout.utils.misc.TimeUtils
import org.gisa.shout.utils.misc.UtilsMisc


// If any of these is found in the DB, we continue attempting completion.

// The presence in the DB also allows a placeholder if a message has not finished coming in.

// TODO: Get total num parts as soon as we have decrypted data
// TODO: Get num parts received from unique arriving items

@Entity(tableName = "shout_message_buffers")
data class ShoutMessageBuffer(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,       // TODO: Relate this as foreign key to other entities
    @ColumnInfo(name="num_total_parts") var numTotalParts: Int? = null,
    @ColumnInfo(name="num_parts_received") var numPartsReceived: Int = 1,
    @ColumnInfo(name = "ts_created") val tsCreated: Int = TimeUtils.getTimestampNow().toInt(),
    @ColumnInfo(name = "ts_latest_part_received") var tsLatestPartReceived: Int = 0,
    @ColumnInfo(name = "ts_last_request_sent") var tsLastResendRequest: Int? = null
) {

    // The last part received was so long ago, we might give up
    fun hasGoneStale(): Boolean {
        return TimeUtils.timeElapsedSince(tsLatestPartReceived) > MAX_TIME_SINCE_LATEST_PART
    }

    // This whole thing thing started so long ago, we don't care anymore and ought to delete
    fun isTooOld(): Boolean {

    }

    fun hasRequestedResend(): Boolean {
        return this.tsLastResendRequest != null
    }

    fun shouldRequestResend(): Boolean {
        // Return true if delay since first receipt is > RESEND_AFTER_SECS seconds, and we haven't yet sent
        // a resend request.

        val secsSinceReceipt = TimeUtils.timeElapsedSince(tsLatestPartReceived)
        val enoughTimeHasPassedSinceFirstReceipt = (secsSinceReceipt > RESEND_AFTER_SECS)

        return if (tsLastResendRequest != null && enoughTimeHasPassedSinceFirstReceipt) true else { false }
    }

    // Throttles resend request
    fun hasRequestedResendTooRecently(): Boolean {

    }

}
