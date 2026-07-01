package org.gisa.shout.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.messaging.sendMessageCompat
import org.gisa.shout.utils.misc.Timestamp
import kotlin.collections.flatten
import kotlin.collections.mapIndexed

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

        val messageIdBytes = byteArrayOf(
            messageId.shr(8).toByte(),
            messageId.toByte()
        ).map {
            requestBytes.add(it)
        }

        val separatorByte = "|".toByte()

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

    private suspend fun updateMessageBufferWithTimeOfLatestRequest(bufferId: Long) {
        val oldBuffer = bufferDb.getSequenceById(bufferId)
        oldBuffer?.also {

            if (it.timeFirstRequestedResend == null) {
                it.timeFirstRequestedResend = Timestamp.inMs()
            }
            bufferDb.updateBuffer(it)
        } ?: throw Error("Couldn't find existing message buffer $bufferId")
    }

    private fun sendResendRequest(text: String, address: String) {
        val subId = context.getHandshakeSubId(address)
        context.sendMessageCompat(text, listOf(address), subId, emptyList())
    }


}
