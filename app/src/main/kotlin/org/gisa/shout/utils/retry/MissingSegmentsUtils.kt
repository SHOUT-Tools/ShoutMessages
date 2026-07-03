package org.gisa.shout.utils.retry

import android.content.Context
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.messaging.sendMessageCompat
import org.gisa.shout.utils.misc.Timestamp

class MissingSegmentsUtils(val context: Context) {
    private val sequenceDb = context.shoutMessageBufferDB

    suspend fun requestMissingSegments(messageIdentityId: Long, missingIndices: List<Int>) {
        val sequence = sequenceDb.getSequenceById(messageIdentityId)?: throw Error("Could not find buffer for id $messageIdentityId")
        updateMessageBufferWithTimeOfLatestRequest(messageIdentityId)

        val requestSmsText = ResendRequest(sequence.messageId, missingIndices).getSMSText()
        sendResendRequest(requestSmsText, sequence.phoneNumber)
    }

     private suspend fun updateMessageBufferWithTimeOfLatestRequest(sequenceId: Long) {
        val oldBuffer = sequenceDb.getSequenceById(sequenceId)
        oldBuffer.also {

            if (it.timeFirstRequestedResend == null) {
                it.timeFirstRequestedResend = Timestamp.inMs()
            }
            sequenceDb.updateBuffer(it)
        }
    }

    private fun sendResendRequest(text: String, address: String) {
        val subId = context.getHandshakeSubId(address)
        context.sendMessageCompat(text, listOf(address), subId, emptyList())
    }


}
