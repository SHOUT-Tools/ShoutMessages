package tools.shout.mobile.utils.retry

import android.content.Context
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.messaging.sendMessageCompat
import tools.shout.mobile.utils.misc.Timestamp

class MissingSegmentsUtils(val context: Context) {
    private val sequenceDb = context.shoutBuffersDb

    suspend fun requestMissingSegments(messageIdentityId: Long, missingIndices: List<Int>) {
        val sequence = sequenceDb.getBufferById(messageIdentityId)?: throw Error("Could not find buffer for id $messageIdentityId")
        updateMessageBufferWithTimeOfLatestRequest(messageIdentityId)

        ResendRequest(sequence.messageId, missingIndices).getSMSText().also {
            sendResendRequest(it, sequence.phoneNumber)
        }
    }

     private suspend fun updateMessageBufferWithTimeOfLatestRequest(sequenceId: Long) {
        val oldBuffer = sequenceDb.getBufferById(sequenceId)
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
