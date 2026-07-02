package org.gisa.shout.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.commons.extensions.toInt
import org.fossify.messages.extensions.outgoingSmsQueueUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.gisa.shout.utils.codec.MessageId
import org.gisa.shout.utils.sending.OutgoingTimeReleaseSmsSendUtils
import java.nio.ByteBuffer


class ResendUtils(context: Context) {

    var partsDb = context.shoutMessageSegmentsDb
    var outgoingSmsQueueUtils: OutgoingTimeReleaseSmsSendUtils = context.outgoingSmsQueueUtils

    suspend fun handleRequestForResend(smsText: String, phoneNumber: String) {
        val requestForDroppedParts = ResendRequest.fromSMSString(smsText, phoneNumber)
        if (requestForDroppedParts != null) {
            selectDroppedPartsFromDbAndResend(requestForDroppedParts, phoneNumber)
        }
    }

    fun decodeBase64Request(base64: String): String {
        val decodedBytes = Base64.decode(base64, Base64.NO_WRAP)
        return String(decodedBytes, Charsets.UTF_8)
    }

    fun isResendRequest(base64: String, phoneNumber: String): Boolean {
        val text = decodeBase64Request(base64)
        if (!text.contains("R|")) {
            return false
        }

        ResendRequest.fromSMSString(base64, phoneNumber) ?: return false
        return true
    }

       suspend fun selectDroppedPartsFromDbAndResend(resendRequest: ResendRequest, phoneNumber: String) {
        val smsTextsForResending = resendRequest.missingIndices.mapNotNull {
            partsDb.getIncomingMessageSegment(resendRequest.messageId, it, phoneNumber)?.content
        }
        outgoingSmsQueueUtils.queueTextsForSending(smsTextsForResending, phoneNumber)
    }
}

val resendByte = "R".toByte()
val separatorByte = "|".toByte()

class ResendRequest(val messageId: MessageId, val missingIndices: List<Int>, val phoneNumber: String) {

    private var bytes: ByteArray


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

        val indexRequestBytes = missingIndices.map { index ->
            if (index < 256) {
                listOf (
                    index.toByte(),
                    separatorByte
                )
            } else {
                listOf(
                    index.shr(8).toByte(),
                    index.toByte(),
                    separatorByte
                )
            }
        }
        val indexRequestBytesClean = indexRequestBytes.dropLast(1)
        indexRequestBytesClean.flatten().map {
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
            return result;
        }

        fun fromSMSString(base64: String, phoneNumber: String): ResendRequest? {
            try {
                val decodedBytes = Base64.decode(base64, Base64.NO_WRAP)
                if (decodedBytes.first() != resendByte) {
                    return null
                }
                decodedBytes.drop(1)

                val splits = decodedBytes.split(separatorByte)

                val messageId = getMessageId(splits[0]) ?: return null

                val indices = mutableListOf<Int>()

                for (split in splits) {
                    getIndexId(split)?.also {
                        indices.add(it)
                    }
                }

                if (indices.isEmpty()) {
                    return null
                }

                return ResendRequest(messageId, indices, phoneNumber)
            } catch (e: Exception) {
                return null
            }
        }

        private fun getMessageId(byteArray: ByteArray): Int? {
            return try {
                ByteBuffer.wrap(byteArray).int
            } catch(e: Exception) {
                null
            }
        }

        private fun getIndexId(byteArray: ByteArray): Int? {
            return try {
                ByteBuffer.wrap(byteArray).int
            } catch(e: Exception) {
                null
            }
        }
    }


}
