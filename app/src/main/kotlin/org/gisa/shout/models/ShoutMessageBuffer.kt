package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.gisa.shout.Constants.RESEND_AFTER_SECS
import org.gisa.shout.utils.misc.TimeUtils


// If any of these is found in the DB, we continue attempting completion.

// The presence in the DB also allows a placeholder if a message has not finished coming in.

// TODO: Get total num parts as soon as we have decrypted data
// TODO: Get num parts received from unique arriving items

@Entity(tableName = "shout_message_buffers")
data class ShoutMessageBuffer(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name="num_total_parts") var numTotalParts: Int? = null,     // For UI
    @ColumnInfo(name="num_parts_received") var numPartsReceived: Int = 1,   // For UI
    @ColumnInfo(name = "time_created") val timeCreated: Int = TimeUtils.getTimestampNow().toInt(),
    @ColumnInfo(name = "time_latest_part_received") var timeLatestPartReceived: Int = TimeUtils.getTimestampNow().toInt(),
    @ColumnInfo(name = "time_first_resend_request_sent") var timeFirstResendRequestSent: Int? = null,
    @ColumnInfo(name = "time_most_recent_resend_request_sent") var timeMostRecentResendRequest: Int? = null
) {

    fun getNow(): Int {
        return TimeUtils.getTimestampNow().toInt()
    }

    // The last part received was so long ago, we might give up
    fun hasGoneStale(): Boolean {
        return TimeUtils.timeElapsedSince(tsLatestPartReceived) > MAX_TIME_SINCE_LATEST_PART
    }

    // This whole thing thing started so long ago, we don't care anymore and ought to delete
    fun isTooOld(): Boolean {

    }

    fun hasEverRequestedResend(): Boolean {
        return this.timeFirstResendRequestSent != null
    }

    fun shouldRequestResend(): Boolean {
        // Return true if delay since first receipt is > RESEND_AFTER_SECS seconds, and we haven't yet sent
        // a resend request.

        val secsSinceReceipt = TimeUtils.timeElapsedSince(timeLatestPartReceived)
        val enoughTimeHasPassedToRequestResend = (secsSinceReceipt > RESEND_AFTER_SECS)

        return if (timeFirstResendRequestSent == null && enoughTimeHasPassedToRequestResend) true else { false }
    }

    // Throttles resend request
    fun hasRequestedResendTooRecently(): Boolean {
        
    }

}
