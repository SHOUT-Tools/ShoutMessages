package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.gisa.shout.Constants.RESEND_AFTER_SECS
import org.gisa.shout.utils.misc.Timestamp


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
    @ColumnInfo("has_concluded") var hasConcluded: Boolean = false,
    @ColumnInfo(name = "time_created_ms") val createdAtMs: Long = Timestamp.inMs(),
    @ColumnInfo(name = "time_we_last_received_part_ms") var latestPartReceivedMs: Long? = null,
    @ColumnInfo(name = "time_we_first_requested_resend_ms") var timeFirstRequestedResend: Long? = null,
    @ColumnInfo(name = "time_we_last_requested_resend_ms") var timeMostRecentResendRequest: Long? = null
) {

    // The last part received was so long ago, we might give up
    // TODO: Check ms vs. s

    fun hasGoneStale(): Boolean {
        latestPartReceivedMs?.also {
            return Timestamp.timeElapsedSince(it) > MAX_SECONDS_SINCE_LATEST_PART
        }
        return false
    }

    fun hasEverRequestedResend(): Boolean {
        return this.timeFirstRequestedResend != null
    }

    fun isDueForResendRequest(): Boolean {
        // Return true if delay since first receipt is > RESEND_AFTER_SECS seconds, and we haven't yet sent
        // an (in progress?) resend request.

        latestPartReceivedMs?.also {
            val secsSinceReceipt = Timestamp.timeElapsedSince(it)
            val enoughTimeHasPassedToRequestResend = (secsSinceReceipt > RESEND_AFTER_SECS)
            return enoughTimeHasPassedToRequestResend
        }
        return false
    }

}
