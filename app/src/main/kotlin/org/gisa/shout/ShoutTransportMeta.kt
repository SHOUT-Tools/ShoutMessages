package org.fossify.messages.models.shout

import org.gisa.shout.services.codec.BufferId
import org.gisa.shout.services.codec.ShoutMediaType
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc.toHexStringWith

/**
 * Shout Metadata
 *
 * Represents what knowledge about a Shout message we can derive from the first five characters.
 *
 */

// TODO: Double check these, esp. regards Resend. Handle termination status in situations where it's resending and thus in another character slot
// TODO: Be ready to handle new Shout message types from Operator design that are not message content types: ratchet updates, error, etc.

enum class ShoutOngoingStatus(val value: Char) {
    CONCLUDING_SEGMENT(']'), MESSAGE_CONTINUES('|')
}

typealias BufferId = Int

data class ShoutTransportMeta(
    val ongoingStatus: ShoutOngoingStatus,
    val bufferId: BufferId,
    val index: Int,
    val isResend: Boolean
) {
    init {
        require (bufferId in 0..255)
        require (index in 0..4095)
    }

    fun concludesMessage(): Boolean {
        return ongoingStatus == ShoutOngoingStatus.CONCLUDING_SEGMENT
    }

    override fun toString(): String {
        return "${ongoingStatus.value}${bufferId.toHexStringWith(2)}${index.toHexStringWith(3)}"
    }


    companion object {
        fun fromString(body: String): ShoutTransportMeta {
            val isResend = getResendStatusFromBody(body)
            val ongoingStatus = getOngoingStatusFromBody(body)
            val messageId = getMessageIdFromBody(body)
            val segmentId = getSegmentIdFromBody(body)
            return ShoutTransportMeta(ongoingStatus, messageId, segmentId, isResend)
        }

        private fun getResendStatusFromBody(body: String): Boolean {
            return (body[0].toString() == Constants.THIS_IS_A_RESEND_SYMBOL)
        }

        private fun getMessageIdFromBody(body: String):Int {
            return (body.substring(1, 2)).toInt(16)
        }

        private fun getSegmentIdFromBody(body: String):Int {
            return (body.substring(3, 4)).toInt(16)
        }

        private fun getMediaTypeFromBody(body: String): ShoutMediaType {
            val mediaInt = body.substring(5, 5).toInt()
            return when(mediaInt) {
                0 -> ShoutMediaType.TEXT
                1 -> ShoutMediaType.IMAGE
                2 -> ShoutMediaType.AUDIO
                else -> {
                    throw Error("Invalid media type or could not find decimal in Shout SMS signifying media type")
                }
            }
        }

        private fun getOngoingStatusFromBody(body: String): ShoutOngoingStatus {
            val char = body[0]
            return when(char) {
                ShoutOngoingStatus.CONCLUDING_SEGMENT.value -> ShoutOngoingStatus.CONCLUDING_SEGMENT
                ShoutOngoingStatus.MESSAGE_CONTINUES.value -> ShoutOngoingStatus.MESSAGE_CONTINUES
                else -> throw Exception("Invalid Shout preamble")
            }
        }

    }
}
