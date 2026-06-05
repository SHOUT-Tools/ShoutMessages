package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.gisa.shout.Constants.RESEND_AFTER_SECS
import org.gisa.shout.utils.misc.TimeUtils


// If any of these is found in the DB, we continue attempting completion.

// The presence in the DB also allows a placeholder if a message has not finished coming in.


// Clarify seconds vs. milliseconds...



const val MAX_SECONDS_SINCE_LATEST_PART = 120

@Entity(tableName = "shout_message_buffers")
data class ShoutIncomingMessageBuffer(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name="parent_message_id") var parentMessageId: Int,
    @ColumnInfo(name="phone_number") var phoneNumber: String,
    @ColumnInfo(name="num_total_parts") var numTotalParts: Int? = null,     // For UI
    @ColumnInfo(name="num_parts_received") var numPartsReceived: Int = 1,   // For UI
    @ColumnInfo(name = "time_created") val timeCreated: Int = TimeUtils.getTimestampSeconds().toInt(),
    @ColumnInfo(name = "time_we_last_received_part") var timeLatestPartReceived: Int? = null,
    @ColumnInfo(name = "time_we_first_requested_resend") var timeFirstRequestedResend: Int? = null,
    @ColumnInfo(name = "time_we_last_requested_resend") var timeMostRecentResendRequest: Int? = null
) {

    fun getNow(): Int {
        return TimeUtils.getTimestampSeconds().toInt()
    }

    // The last part received was so long ago, we might give up
    fun hasGoneStale(): Boolean {
        timeLatestPartReceived?.also {
            return TimeUtils.timeElapsedSince(it) > MAX_SECONDS_SINCE_LATEST_PART
        }
        return false
    }

    fun hasEverRequestedResend(): Boolean {
        return this.timeFirstRequestedResend != null
    }

    fun isDueForResendRequest(): Boolean {
        // Return true if delay since first receipt is > RESEND_AFTER_SECS seconds, and we haven't yet sent
        // an (in progress?) resend request.

        timeLatestPartReceived?.also {
            val secsSinceReceipt = TimeUtils.timeElapsedSince(it)
            val enoughTimeHasPassedToRequestResend = (secsSinceReceipt > RESEND_AFTER_SECS)
            return enoughTimeHasPassedToRequestResend
        }
        return false
    }



}
