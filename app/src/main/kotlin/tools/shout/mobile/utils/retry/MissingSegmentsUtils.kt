package tools.shout.mobile.utils.retry

import android.content.Context
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.messaging.sendMessageCompat
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.misc.Timestamp

class MissingSegmentsUtils(val context: Context) {
    private val sequenceDb = context.shoutBuffersDb

    suspend fun requestMissingSegments(bufferId: BufferId, missingIndices: List<Int>) {
        val sequence = sequenceDb.getBufferById(bufferId)?: throw Error("Could not find buffer for id $bufferId")
        updateMessageBufferWithTimeOfLatestRequest(bufferId)

        ResendRequest(sequence.messageId, missingIndices).getSMSText().also {
            sendResendRequest(it, sequence.phoneNumber)
        }
    }

     private suspend fun updateMessageBufferWithTimeOfLatestRequest(bufferId: BufferId) {
        val oldBuffer = sequenceDb.getBufferById(bufferId)
        oldBuffer.also {

            if (it.timeFirstRequestedResend == null) {
                it.timeFirstRequestedResend = Timestamp.inMs()
            }
            it.timeMostRecentResendRequest = Timestamp.inMs()
            sequenceDb.updateBuffer(it)
        }
    }

    private fun sendResendRequest(text: String, address: String) {
        val subId = context.getHandshakeSubId(address)
        context.sendMessageCompat(text, listOf(address), subId, emptyList())
    }


}
