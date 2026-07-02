package org.gisa.shout.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.messaging.sendMessageCompat
import org.gisa.shout.utils.misc.Timestamp
import kotlin.collections.flatten

class MissingSegmentsUtils(val context: Context) {
    private val bufferDb = context.shoutMessageBufferDB

    suspend fun requestMissingSegments(messageIdentityId: Long, missingIndices: List<Int>) {
        val buffer = bufferDb.getSequenceById(messageIdentityId)?: throw Error("Could not find buffer for id $messageIdentityId")
        updateMessageBufferWithTimeOfLatestRequest(messageIdentityId)

        val requestSmsText = buildResendRequest(buffer.messageId, missingIndices)
        sendResendRequest(requestSmsText, buffer.phoneNumber)
    }

    fun buildResendRequest(messageId: Int, missingParts: List<Int>): String {
        val requestBytes = mutableListOf<Byte>()

        val resendByte = "R".toByte()
        requestBytes.add(resendByte)

        val messageIdBytes = getMessageIdBytes(messageId)

        val separatorByte = "|".toByte()

        requestBytes.add(separatorByte)

        val indexRequestBytes = missingParts.map { index ->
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

        return Base64.encodeToString(requestBytes.toByteArray(), Base64.DEFAULT)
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

     private suspend fun updateMessageBufferWithTimeOfLatestRequest(sequenceId: Long) {
        val oldBuffer = bufferDb.getSequenceById(sequenceId)
        oldBuffer.also {

            if (it.timeFirstRequestedResend == null) {
                it.timeFirstRequestedResend = Timestamp.inMs()
            }
            bufferDb.updateBuffer(it)
        }
    }

    private fun sendResendRequest(text: String, address: String) {
        val subId = context.getHandshakeSubId(address)
        context.sendMessageCompat(text, listOf(address), subId, emptyList())
    }


}
