package tools.shout.mobile.models

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import tools.shout.mobile.Constants.RESEND_AFTER_SECS
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.codec.MessageId
import tools.shout.mobile.utils.misc.Timestamp



const val CREATED_TOO_MANY_SECONDS_AGO = 1000
const val UPDATED_TOO_MANY_SECONDS_AGO = 120
const val HANDLED_RESEND_TOO_RECENTLY = 60


@Entity(tableName = "shout_buffers")
data class ShoutMessageBuffer(
    @PrimaryKey(autoGenerate = true) val id: BufferId = 0,
    @ColumnInfo("message_id") var messageId: MessageId,
    @ColumnInfo(name="phone_number") var phoneNumber: String,
    @ColumnInfo("num_parts_received") var numPartsReceived: Int = 1,
    @ColumnInfo("is_data") var isLargeData: Boolean,
    @ColumnInfo("num_parts_total") var numPartsTotal: Int?,
    @ColumnInfo(name = "time_created_ms") val createdAtMs: Long = Timestamp.inMs(),
    @ColumnInfo(name = "time_we_last_received_part_ms") var latestPartReceivedMs: Long = Timestamp.inMs(),
    @ColumnInfo(name = "time_we_first_requested_resend_ms") var timeFirstRequestedResend: Long? = null,
    @ColumnInfo(name = "time_we_last_requested_resend_ms") var timeMostRecentResendRequest: Long? = null,
    @ColumnInfo(name = "is_canceled") var isCanceled: Boolean = false,
    @ColumnInfo(name = "is_paused") var isPaused: Boolean = false
) {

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

    val handledResendRequestTooRecently: Boolean
        get() {
            timeMostRecentResendRequest?.also {
                val secondsSinceResend = Timestamp.inSeconds() - (it / 1000L)
                return secondsSinceResend < HANDLED_RESEND_TOO_RECENTLY
            }
            return false
        }

    fun isDueForResendRequest(): Boolean {
        // Return true if delay since first receipt is > RESEND_AFTER_SECS seconds, and we haven't yet sent
        // an (in progress?) resend request.

        latestPartReceivedMs.also {
            val secsSinceReceipt = Timestamp.timeElapsedSince(it)
            val enoughTimeHasPassedToRequestResend = (secsSinceReceipt > RESEND_AFTER_SECS)
            return enoughTimeHasPassedToRequestResend

        }
    }

    companion object {

        suspend fun hasConcluded(messageId: MessageId, phoneNumber: String, context: Context): Boolean {
            context.shoutMessageSegmentsDb
                .getIncomingMessageSegments(messageId, phoneNumber)
                .forEach {
                    if (it.concludesMessage) { return true }
                }
            return false
        }
    }



}
