package org.gisa.shout.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.gisa.shout.Constants
import org.gisa.shout.MESSAGE_DIRECTION_INCOMING
import org.gisa.shout.utils.misc.UtilsMisc
import org.gisa.shout.utils.misc.UtilsMisc.toHexStringWith
import java.text.MessageFormat

@Entity(tableName = "message_parts")
data class ShoutMessagePart(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "parent_id")
    val parentId: Int,   // Two-character hex bytes to associate it with other parts of the same message.

    @ColumnInfo(name = "part_index")
    val index: Int,      // Three-character hex bytes to know which part of the message it is

    @ColumnInfo(name = "concludes_message")
    val concludesMessage: Boolean,

    @ColumnInfo(name = "ts")
    val timestampMs: Long,

    @ColumnInfo(name = "content")
    val content: String,

    @ColumnInfo(name = "direction")
    val direction: Int = 0, // In SMS parlance, 1 is outgoing

    @ColumnInfo(name = "phone")
    val phone: String,

    @ColumnInfo(name = "is_resend")
    val isResend: Boolean = false
) {

    // Debug string, not Shout string
    override fun toString(): String {
        return MessageFormat.format(
            "Part index={0}, message_id={1}, direction={2} {3}",
            this.index, this.parentId, this.printDirection(), if (this.concludesMessage) "TERMINAL" else ""
        )
    }

    fun toMeta(): ShoutTransportMeta {
        val status = getStatus()
        return ShoutTransportMeta(
            ongoingStatus = status,
            bufferId = parentId,
            segmentIndex = index,
            isResend = isResend
        )
    }

    private fun getStatus(): ShoutOngoingStatus {
        if ( concludesMessage ) { return ShoutOngoingStatus.MESSAGE_CONCLUDES }
        return ShoutOngoingStatus.MESSAGE_CONTINUES
    }

    fun primaryKey(): String {
        return this.phone + "_" + this.parentId + "_" + this.index + "_" + this.printDirection()
    }

    fun printDirection(): String {
        return if (this.direction == MESSAGE_DIRECTION_INCOMING) "in" else "out"
    }

    fun printDate(): String {
        return UtilsMisc.printDateTime(this.timestampMs)
    }

    val toReadyToSendString: String
        get() = this.toMetadataString() + this.content

    val resendSMS: String
        get() = Constants.THIS_IS_A_RESEND_SYMBOL + this.toReadyToSendString

    fun toMetadataString(): String {
        // TODO: And resend symbol?
        val div: String? = if (concludesMessage) Constants.END_SYMBOL else Constants.DIV_SYMBOL
        return "$div${parentId.toHexStringWith(2)}${index.toHexStringWith(3)}"
    }

    fun potentiallyCompletesShoutMessage(): Boolean {
        return this.concludesMessage || this.isResend
    }

    fun isTerminal(): Boolean {
        return this.concludesMessage
    }

    fun warrantsNewMessageBuffer(): Boolean {
        return index == 0 && !this.concludesMessage
    }

    fun toBuffer(): ShoutIncomingMessageBuffer {
        return ShoutIncomingMessageBuffer(
            parentMessageId = parentId,
            createdAtMs = timestampMs,
            latestPartReceivedMs = timestampMs,
            phoneNumber = phone
        )
    }

}
