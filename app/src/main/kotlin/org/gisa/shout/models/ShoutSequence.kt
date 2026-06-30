package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.gisa.shout.Constants.RESEND_AFTER_SECS
import org.gisa.shout.utils.codec.MessageIdentityId
import org.gisa.shout.utils.misc.Timestamp



const val CREATED_TOO_MANY_SECONDS_AGO = 1000
const val UPDATED_TOO_MANY_SECONDS_AGO = 120


@Entity(tableName = "shout_sequences")
data class ShoutSequence(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo("message_identity_id") var messageIdentifierId: MessageIdentityId,
    @ColumnInfo(name="phone_number") var phoneNumber: String,
    @ColumnInfo(name="num_total_parts") var numTotalParts: Int? = null,     // For UI
    @ColumnInfo(name="num_parts_received") var numPartsReceived: Int = 1,   // For UI
    @ColumnInfo("conclusion_id") var conclusionId: Int? = null,
    @ColumnInfo(name = "time_created_ms") val createdAtMs: Long = Timestamp.inMs(),
    @ColumnInfo(name = "time_we_last_received_part_ms") var latestPartReceivedMs: Long = Timestamp.inMs(),
    @ColumnInfo(name = "time_we_first_requested_resend_ms") var timeFirstRequestedResend: Long? = null,
    @ColumnInfo(name = "time_we_last_requested_resend_ms") var timeMostRecentResendRequest: Long? = null
) {

    val hasConcluded: Boolean
        get() {
            return conclusionId != null
        }

    val startedTooLongAgo: Boolean
        get() {
            val secondsSinceCreation = Timestamp.inSeconds() - (createdAtMs / 1000L)
            return secondsSinceCreation > CREATED_TOO_MANY_SECONDS_AGO
        }

    val hasntUpdatedInTooLong: Boolean
        get() {
            val secondsSinceUpdate = Timestamp.inSeconds() - (latestPartReceivedMs / 1000L)
            return secondsSinceUpdate > UPDATED_TOO_MANY_SECONDS_AGO
        }

    fun isDueForResendRequest(): Boolean {
        // Return true if delay since first receipt is > RESEND_AFTER_SECS seconds, and we haven't yet sent
        // an (in progress?) resend request.

        latestPartReceivedMs.also {
            val secsSinceReceipt = Timestamp.timeElapsedSince(it)
            val enoughTimeHasPassedToRequestResend = (secsSinceReceipt > RESEND_AFTER_SECS)
            return enoughTimeHasPassedToRequestResend
        }
        return false
    }

    fun isComplete(): Boolean {

    }

}
