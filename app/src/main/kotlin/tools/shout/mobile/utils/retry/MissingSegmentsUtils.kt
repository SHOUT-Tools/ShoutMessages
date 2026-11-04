package tools.shout.mobile.utils.retry

import android.content.Context
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.messaging.sendMessageCompat
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.misc.Timestamp

class MissingSegmentsUtils(val context: Context) {
    private val sequenceDb = context.shoutBuffersDb
    private val loggingUtils = context.loggingUtils

    suspend fun requestMissingSegments(bufferId: BufferId, missingIndices: List<Int>) {
        loggingUtils.secureLog("Requesting missing segments for buffer ID $bufferId, missing indices: $missingIndices")
        val sequence = sequenceDb.getBufferById(bufferId)
        loggingUtils.secureLog("Found buffer for message ID ${sequence.messageId} to ${sequence.phoneNumber}, updating resend request timestamp")
        updateMessageBufferWithTimeOfLatestRequest(bufferId)

        ResendRequest(sequence.messageId, missingIndices).getSMSText().also {
            sendResendRequest(it, sequence.phoneNumber)
        }
    }

     private suspend fun updateMessageBufferWithTimeOfLatestRequest(bufferId: BufferId) {
        val oldBuffer = sequenceDb.getBufferById(bufferId)
        oldBuffer.also {
            loggingUtils.secureLog("Updating message buffer $bufferId with time of latest resend request (first requested: ${it.timeFirstRequestedResend == null})")
            if (it.timeFirstRequestedResend == null) {
                it.timeFirstRequestedResend = Timestamp.inMs()
            }
            it.timeMostRecentResendRequest = Timestamp.inMs()
            sequenceDb.updateBuffer(it)
        }
    }

    private fun sendResendRequest(text: String, address: String) {
        loggingUtils.secureLog("Sending resend request SMS to $address")
        val subId = context.getHandshakeSubId(address)
        context.sendMessageCompat(text, listOf(address), subId, emptyList())
    }


}
