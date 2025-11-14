package org.fossify.messages.models.shout

import org.gisa.shout.services.codec.BufferId
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc.toHexStringWith

/**
 * Shout Transport-Level Metadata
 *
 * Represents what knowledge about a Shout message we can derive from the first five characters.
 *
 */

// TODO: Double check these, esp. regards Resend. Handle termination status in situations where it's resending and thus in another character slot
// TODO: Be ready to handle new Shout message types from Operator design that are not message content types: ratchet updates, error, etc.

enum class ShoutOngoingStatus(val value: Char) {
    CONCLUDING_SEGMENT(']'), MESSAGE_CONTINUES('|')
}

data class ShoutTransportMeta(
    val ongoingStatus: ShoutOngoingStatus,
    val bufferId: BufferId,
    val segmentIndex: Int = 0,
    val isResend: Boolean = false
) {
    val BASE_METADATA_LENGTH = 6
    val RESEND_CHARACTER = ">"  // TODO: Is that correct?

    init {
        require (bufferId in 0..255)
        require (segmentIndex in 0..4095)
    }

    fun concludesMessage(): Boolean {
        return ongoingStatus == ShoutOngoingStatus.CONCLUDING_SEGMENT
    }

    fun hitchToEncryptedString(completeEncryptedString: String): String {
        return "${toString()}${completeEncryptedString}"
    }

    override fun toString(): String {
        val ongoingStatusChar = ongoingStatus.value
        val bufferIdHexified = bufferId.toHexStringWith(2)
        val segmentIdHexified = segmentIndex.toHexStringWith(3)
        val baseMetadata = "${ongoingStatusChar}${bufferIdHexified}${segmentIdHexified}"
        if (baseMetadata.length != BASE_METADATA_LENGTH) {
            throw Exception("Content metadata was supposed to be $BASE_METADATA_LENGTH but instead it was ${baseMetadata.length}")
        }
        if (isResend) {
            return "${RESEND_CHARACTER}${baseMetadata}"
        }
        else {
            return baseMetadata
        }
    }


    companion object {
        const val ONGOING_STATUS_POS = 0
        const val BEGINNING_BUFFER_ID_POS = 1
        const val END_BUFFER_ID_POS = 3     // Remember this is exclusive!
        const val BEGINNING_SEGMENT_ID_POS = 3
        const val END_SEGMENT_ID_POS = 6

        fun fromString(body: String): ShoutTransportMeta? {
            try {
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
                ShoutOngoingStatus.CONCLUDING_SEGMENT.value -> ShoutOngoingStatus.CONCLUDING_SEGMENT
                ShoutOngoingStatus.MESSAGE_CONTINUES.value -> ShoutOngoingStatus.MESSAGE_CONTINUES
                else -> throw Exception("Invalid Shout preamble")
            }
        }

    }
}
