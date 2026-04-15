package org.fossify.messages.models.shout

import android.os.Build
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc.toHexStringWith
import org.gisa.shout.services.codec.BufferId
import android.util.Base64

/**
 * Shout Transport-Level Metadata
 *
 * Represents what knowledge about a Shout message we can derive from the first five characters.
 *
 * Example: "]01004"
 *
 * "This SMS message is the fourth part of parent message 01, and there is more to come"
 *
 *
 */

typealias ThreadId = Long

enum class ShoutOngoingStatus(val value: Char) {
    MESSAGE_CONCLUDES(if(Build.VERSION.SDK_INT <= 30) '*' else ']'),
    MESSAGE_CONTINUES('|')
}

data class ShoutTransportMeta(
    val ongoingStatus: ShoutOngoingStatus,
    val bufferId: BufferId,
    val segmentIndex: Int = 0,
    val isResend: Boolean = false
) {
    val BASE_METADATA_LENGTH = 6
    private val RESEND_FLAG = ">"  // TODO: Is that correct?

    init {
        require (bufferId in 0..255)
        require (segmentIndex in 0..4095)
    }

    fun concludesMessage(): Boolean {
        return ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES
    }

    fun prependToEncryptedString(completeEncryptedString: String): String {
        return "${getTransportString()}${completeEncryptedString}"
    }

    fun getTransportString(): String {
        val ongoingStatusChar = ongoingStatus.value
        val bufferIdHexified = bufferId.toHexStringWith(2)
        val segmentIdHexified = segmentIndex.toHexStringWith(3)
        val baseMetadata = "${ongoingStatusChar}${bufferIdHexified}${segmentIdHexified}"
        if (baseMetadata.length != BASE_METADATA_LENGTH) {
            throw Exception("Content metadata was supposed to be $BASE_METADATA_LENGTH but instead it was ${baseMetadata.length}")
        }

        val ascii = if (isResend) {
            "${RESEND_FLAG}${baseMetadata}"
        } else {
            baseMetadata
        }

        val base64EncodedMetadata = Base64.encodeToString(ascii.toByteArray(), Base64.NO_WRAP)

        return base64EncodedMetadata
    }

    override fun equals(other: Any?): Boolean {
        return this.getTransportString() == other.toString()
    }


    companion object {
        const val ONGOING_STATUS_POS = 0
        const val BEGINNING_BUFFER_ID_POS = 1
        const val END_BUFFER_ID_POS = 3     // Remember this is exclusive!
        const val BEGINNING_SEGMENT_ID_POS = 3
        const val END_SEGMENT_ID_POS = 6

        fun fromString(body: String): ShoutTransportMeta? {
            try {
                if (body.length < 5) {
                    throw Exception("Tried to parse Shout transport meta but at {$body.length} it is the wrong length")
                }

                val isResend = getResendStatusFromBody(body)
                val parseableString = if (isResend) { body.drop(0) } else { body }

                val ongoingStatus = getOngoingStatusFromBody(parseableString)
                val messageId = getBufferIdFromBody(parseableString)
                val segmentId = getSegmentIdFromBody(parseableString)

                if (ongoingStatus == null || messageId == null || segmentId == null) {
                    return null
                }

                return ShoutTransportMeta(ongoingStatus, messageId, segmentId, isResend)
            }
            catch(e: Exception) {
                throw Exception("Invalid transport metadata")
            }
        }

        fun getResendStatusFromBody(body: String): Boolean {
            return (body[0].toString() == Constants.THIS_IS_A_RESEND_SYMBOL)
        }

        fun getBufferIdFromBody(body: String):Int? {
            val bufferIdString = body.substring(BEGINNING_BUFFER_ID_POS, END_BUFFER_ID_POS)
            return bufferIdString.toInt(16)
        }

        fun getSegmentIdFromBody(body: String):Int? {
            val segmentIdString = body.substring(BEGINNING_SEGMENT_ID_POS, END_SEGMENT_ID_POS)
            return segmentIdString.toInt(16)
        }

        fun getOngoingStatusFromBody(body: String): ShoutOngoingStatus? {
            val char = body[ONGOING_STATUS_POS]
            return when(char) {
                ShoutOngoingStatus.MESSAGE_CONCLUDES.value, '>' -> ShoutOngoingStatus.MESSAGE_CONCLUDES
                ShoutOngoingStatus.MESSAGE_CONTINUES.value -> ShoutOngoingStatus.MESSAGE_CONTINUES
                else -> throw Exception("Invalid Shout preamble")
            }
        }

    }

    override fun hashCode(): Int {
        var result = bufferId
        result = 31 * result + segmentIndex
        result = 31 * result + bufferId
        result = 31 * result + BASE_METADATA_LENGTH
        result = 31 * result + ongoingStatus.hashCode()
        result = 31 * result + RESEND_FLAG.hashCode()
        return result
    }
}
