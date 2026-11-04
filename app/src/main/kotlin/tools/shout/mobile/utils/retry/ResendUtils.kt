package tools.shout.mobile.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.buffersDb
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingSmsQueueUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import tools.shout.mobile.utils.codec.MessageId
import tools.shout.mobile.utils.sending.OutgoingTimeReleaseSmsSendUtils

class ResendUtils(val context: Context) {

    var segmentsDb = context.shoutMessageSegmentsDb
    var loggingUtils = context.loggingUtils
    var buffersDb = context.buffersDb
    var outgoingSmsQueueUtils: OutgoingTimeReleaseSmsSendUtils = context.outgoingSmsQueueUtils

    suspend fun handleRequestForResend(smsText: String, phoneNumber: String) {
        loggingUtils.secureLog("Received request for resend from $phoneNumber")
        val requestForDroppedParts = ResendRequest.fromSMSString(smsText)

        if (requestForDroppedParts != null) {
            loggingUtils.secureLog("Successfully parsed resend request for message ID ${requestForDroppedParts.messageId}, missing indices: ${requestForDroppedParts.missingIndices} from $phoneNumber")
            resendDroppedPartsIfAppropriate(requestForDroppedParts, phoneNumber)
        } else {
            loggingUtils.secureLog("Failed to parse or invalid resend request from $phoneNumber")
        }
    }

    fun isResendRequest(base64: String): Boolean {
        ResendRequest.fromSMSString(base64) ?: return false
        return true
    }


    suspend fun resendDroppedPartsIfAppropriate(resendRequest: ResendRequest, phoneNumber: String) {
        if (!resendRequestIsValid(resendRequest, phoneNumber)) {
            loggingUtils.secureLog("Resend request for message ID ${resendRequest.messageId} from $phoneNumber rejected: handled too recently")
            return
        }

        val smsTextsForResending = resendRequest.missingIndices.mapNotNull {
            segmentsDb.getOutgoingMessageSegment(resendRequest.messageId, it)?.content
        }
        loggingUtils.secureLog("Queueing ${smsTextsForResending.size} missing segment(s) for message ID ${resendRequest.messageId} to $phoneNumber (missing indices: ${resendRequest.missingIndices})")
        outgoingSmsQueueUtils.queueTextsForSending(smsTextsForResending, phoneNumber)
    }

    private suspend fun resendRequestIsValid(resendRequest: ResendRequest, phoneNumber: String): Boolean {
        val buffer = buffersDb.getBufferByMessageId(resendRequest.messageId, phoneNumber)
        if (buffer == null) {
            loggingUtils.secureLog("No message buffer found for message ID ${resendRequest.messageId} and $phoneNumber")
        }
        buffer?.also {
            if (it.handledResendRequestTooRecently) {
                loggingUtils.secureLog("Buffer for message ID ${resendRequest.messageId} and $phoneNumber indicates resend request handled too recently")
                return false
            }
        }
        return true
    }
}

val resendByte = "R".toByteArray(Charsets.US_ASCII).first()
val separatorByte = "|".toByteArray(Charsets.US_ASCII).first()

class ResendRequest(val messageId: MessageId, val missingIndices: List<Int>) {

    val bytes: ByteArray

    init {
        bytes = buildBytes()
    }

    private fun buildBytes(): ByteArray {
        val requestBytes = mutableListOf<Byte>()

        requestBytes.add(resendByte)

        getMessageIdBytes(messageId).map {
            requestBytes.add(it)
        }

        requestBytes.add(separatorByte)

        val indexRequestBytes = missingIndices.mapIndexed { i, missingIndex ->

            var list = if (missingIndex < 256) {
                listOf (
                    missingIndex.toByte()
                )
            } else {
                listOf(
                    missingIndex.shr(8).toByte(),
                    missingIndex.toByte(),
                )
            }
            if (i < missingIndices.lastIndex) { list = list + separatorByte }
            list
        }

        indexRequestBytes.flatten().forEach {
            requestBytes.add(it)
        }

        return requestBytes.toByteArray()
    }

    private fun getMessageIdBytes(n: Int): ByteArray {
        return if (n < 256) {
            byteArrayOf(n.toByte())
        }
        else {
            byteArrayOf(
                n.shr(8).toByte(),
                n.toByte()
            )
        }
    }

    fun getSMSText(): String {
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    companion object {

        fun ByteArray.split(delimiter: Byte): List<ByteArray> {
            val result = mutableListOf<ByteArray>()
            var prevStart = 0
            for (i in this.indices) {
                if (this[i] == delimiter) {
                    result.add(this.sliceArray(prevStart until i))
                    prevStart = i + 1
                }
            }
            result.add(this.sliceArray(prevStart..this.lastIndex))
            return result
        }

        fun fromSMSString(base64: String): ResendRequest? {
            try {
                val decodedBytes = Base64.decode(base64, Base64.NO_WRAP)
                if (decodedBytes.first() != resendByte) {
                    return null
                }
                val payloadBytes = decodedBytes.copyOfRange(1, decodedBytes.lastIndex + 1)

                val splits = payloadBytes.split(separatorByte)

                val messageId = getIntForByteArray(splits[0])

                val indexSplits = splits.slice(1..splits.lastIndex)

                val indices = mutableListOf<Int>()

                for (split in indexSplits) {
                    indices.add(getIntForByteArray(split))
                }

                if (indices.isEmpty()) {
                    return null
                }

                return ResendRequest(messageId, indices)
            } catch (ignore: Exception) {
                return null
            }
        }

        private fun getIntForByteArray(bytes: ByteArray): Int {
            var result = 0
            var shift = (bytes.size - 1) * 8

            for (byte in bytes) {
                val byteVal = byte.toInt() and 0xFF
                result = result or (byteVal shl shift)
                shift -= 8
            }
            return result
        }
    }

}
