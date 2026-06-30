package org.gisa.shout.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.messaging.sendMessageCompat
import org.gisa.shout.utils.misc.Timestamp

class MissingSegmentsUtils(val context: Context) {
    private val bufferDb = context.shoutMessageBufferDB

    suspend fun requestMissingSegments(messageIdentityId: Long, missingIndices: List<Int>) {
        val buffer = bufferDb.getSequenceById(messageIdentityId)?: throw Error("Could not find buffer for id $messageIdentityId")
        updateMessageBufferWithTimeOfLatestRequest(messageIdentityId)

        val requestSmsText = buildResendRequest(buffer.messageIdentifierId, missingIndices)
        sendResendRequest(requestSmsText, buffer.phoneNumber)
    }

    fun buildResendRequest(messageIdentityId: Int, missingParts: List<Int>): String {
        val baseResendRequest = "R|$messageIdentityId|"
        val segmentRequests = missingParts.joinToString { it.toString() }
        val completeResendString = "$baseResendRequest${segmentRequests}"
        val bytes = completeResendString.toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(bytes, Base64.DEFAULT)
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
