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

        val requestSmsText = ResendRequest(buffer.messageId, missingIndices).getSMSText()
        sendResendRequest(requestSmsText, buffer.phoneNumber)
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
