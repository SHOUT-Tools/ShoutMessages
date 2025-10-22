package org.gisa.shout.models

import android.util.Log
import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import org.fossify.messages.models.Message
import org.fossify.messages.models.shout.ShoutTransportMeta
import org.fossify.messages.models.shout.ShoutOngoingStatus
import org.gisa.shout.Constants
import org.gisa.shout.Util
import org.gisa.shout.Util.toHexStringWith
import java.text.MessageFormat

/*
Class to hold a single message part, sent via a single text
Defined by index, and linked to a single image id.

// TODO: Double check these, esp. regards Resend. Handle termination status in situations where it's resending and thus in another character slot
TODO: Check if the Shout protocol needs to be updated to handle the new encryption. Length, ids, ??
TODO: What happens if we are both resending and terminating? Or am I confusing resend with resend request?
TODO: Should this also keep track of media type flag (0 or 1) and make sure that is separate from text content?

*/

@Entity(tableName = "message_parts")
data class ShoutMessagePart(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "buffer_id")
    val bufferId: Int,   // Two-character hex bytes to associate it with other parts of the same message.

    @ColumnInfo(name = "part_index")
    val index: Int,      // Three-character hex bytes to know which part of the message it is

    @ColumnInfo(name = "concludes_message")
    val concludesMessage: Boolean,

    @ColumnInfo(name = "ts")
    val timestamp: Long,

    @ColumnInfo(name = "content")
    val content: String,

    @ColumnInfo(name = "direction")
    val direction: Int,

    @ColumnInfo(name = "phone")
    val phone: String?,

    @ColumnInfo(name = "is_resend")
    val isResend: Boolean = false
) {

    // Debug string, not Shout string
    override fun toString(): String {
        return MessageFormat.format(
            "Part index={0}, message_id={1}, direction={2} {3}",
            this.index, this.bufferId, this.printDirection(), if (this.concludesMessage) "TERMINAL" else ""
        )
    }

    fun toMeta(): ShoutTransportMeta {
        val status = getStatus()
        return ShoutTransportMeta(
            ongoingStatus = status,
            bufferId = bufferId,
            index = index,
            isResend = isResend
        )
    }

    private fun getStatus(): ShoutOngoingStatus {
        if ( concludesMessage ) { return ShoutOngoingStatus.CONCLUDING_SEGMENT }
        return ShoutOngoingStatus.MESSAGE_CONTINUES
    }

    fun primaryKey(): String {
        return this.phone + "_" + this.bufferId + "_" + this.index + "_" + this.printDirection()
    }

    fun printDirection(): String {
        return if (this.direction == Constants.MESSAGE_DIRECTION_INCOMING) "in" else "out"
    }

    fun printDate(): String {
        return Util.printDateTime(this.timestamp)
    }

    fun shouldCreatePlaceholder(): Boolean {
        return index == 0 && !this.concludesMessage && !this.isResend
    }

    val toReadyToSendString: String
        get() = this.toMetadataString() + this.content

    val resendSMS: String
        get() = Constants.THIS_IS_A_RESEND_SYMBOL + this.toReadyToSendString

    fun toMetadataString(): String {
        // TODO: And resend symbol?
        val div: String? = if (concludesMessage) Constants.END_SYMBOL else Constants.DIV_SYMBOL
        return "$div${bufferId.toHexStringWith(2)}${index.toHexStringWith(3)}"
    }

    fun potentiallyCompletesShoutMessage(): Boolean {
        return this.concludesMessage || this.isResend
    }

    fun isTerminal(): Boolean {
        return this.concludesMessage
    }

    companion object {

        // TODO: Make this functional programming and reduce amount of state?
        // TODO: Use ShoutUtils for simpler meta

        fun fromMessage(message: Message):ShoutMessagePart? {
            try {
                var smsBodyText = message.body   // This is potentially about to mutate
                val isResend = isResend(smsBodyText)
                if (isResend) {
                    smsBodyText = smsBodyText.substring(1) // Slice off first
                }

                val bufferId = Util.hexToInt(smsBodyText.substring(1, 3))
                val index = Util.hexToInt(smsBodyText.substring(3, 6))

                val cleanEncoded = smsBodyText.replace(Constants.METADATA_REGEX.toRegex(), "")
                val concludesMessage = smsBodyText.contains(Constants.END_SYMBOL)
                val ts = Util.timestamp()

                // TODO: Add type safety, using ShoutMeta?

                val newPart = ShoutMessagePart(
                    bufferId = bufferId,
                    index = index,
                    concludesMessage = concludesMessage,
                    timestamp=ts,
                    content=cleanEncoded,
                    direction= Constants.MESSAGE_DIRECTION_INCOMING,
                    phone=message.senderPhoneNumber, // TODO: Correct format or should it be cleaned up?
                    isResend = isResend
                )
                return newPart
            } catch (e: Exception) {
                Log.d(Constants.TAG, "Parse error: $e")
                return null
            }
        }

        private fun isResend(body: String): Boolean {
            return body.startsWith(Constants.THIS_IS_A_RESEND_SYMBOL)
        }
    }
}
