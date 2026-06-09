package org.fossify.messages.models.shout

import android.os.Build
import android.util.Base64
import android.util.Base64.NO_WRAP
import org.gisa.shout.Constants
import org.gisa.shout.utils.misc.UtilsMisc.toHexStringWith
import org.gisa.shout.utils.codec.BufferId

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
const val RESEND_FLAG = ">"
const val BASE_METADATA_LENGTH = 6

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


    init {
        require (bufferId in 0..255)
        require (segmentIndex in 0..4095)
    }

    fun concludesMessage(): Boolean {
        return ongoingStatus == ShoutOngoingStatus.MESSAGE_CONCLUDES
    }

    fun prependToEncryptedString(encryptedChunk: ByteArray): ByteArray
    {
        return getTransportBytes() + encryptedChunk
    }

    fun getTransportBytes(): ByteArray {
        return getTransportString().toByteArray(Charsets.UTF_8)
    }

    fun getTransportString(): String {
        val ongoingStatusChar = ongoingStatus.value
        val bufferIdAsHex = bufferId.toHexStringWith(2)
        val segmentIdAsHex = segmentIndex.toHexStringWith(3)
        val baseMetadata = "${ongoingStatusChar}${bufferIdAsHex}${segmentIdAsHex}"
        if (baseMetadata.length != BASE_METADATA_LENGTH) {
            throw Exception("Content metadata was supposed to be $BASE_METADATA_LENGTH but instead it was ${baseMetadata.length}")
        }

        val ascii = if (isResend) {
            "${RESEND_FLAG}${baseMetadata}"
        } else {
            baseMetadata
        }

        return ascii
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

        fun fromBody(body: String, prefixLength: Int): ShoutTransportMeta? {
            val transportPrefix = body.take(prefixLength)
            val decoded = Base64.decode(transportPrefix, NO_WRAP)
            val ascii = String(decoded)

            return getTransportDataFromRawString(ascii)
    }

        private fun getTransportDataFromRawString(body: String): ShoutTransportMeta? {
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
