package org.gisa.shout.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.messaging.sendMessageCompat
import org.gisa.shout.utils.codec.ParentMessageId
import org.gisa.shout.utils.misc.Timestamp

class MissingSegmentsUtils(val context: Context) {
    private val bufferDb = context.shoutMessageBufferDB

    suspend fun requestMissingSegments(bufferId: ParentMessageId, phoneNumber: String, missingIndices: List<Int>) {
        val buffer = bufferDb.getBuffer(bufferId, phoneNumber) ?: throw Error("Could not find buffer for id $bufferId")
        updateMessageBufferWithTimeOfLatestRequest(bufferId, phoneNumber)

        val requestSmsText = buildResendRequest(bufferId, missingIndices)
        sendResendRequest(requestSmsText, buffer.phoneNumber)
    }

    fun buildResendRequest(parentId: Int, missingParts: List<Int>): String {
        val baseResendRequest = "R|$parentId|"
        val segmentRequests = missingParts.joinToString { it.toString() }
        val completeResendString = "$baseResendRequest${segmentRequests}"
        val bytes = completeResendString.toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(bytes, Base64.DEFAULT)
    }

    private fun updateMessageBufferWithTimeOfLatestRequest(bufferId: ParentMessageId, phoneNumber: String) {
        val oldBuffer = bufferDb.getBuffer(bufferId, phoneNumber)
        oldBuffer?.also {
            it.latestPartReceivedMs = Timestamp.inMs()

            if (it.timeFirstRequestedResend == null) {
                it.timeFirstRequestedResend = Timestamp.inMs()
            }
            bufferDb.insertOrUpdate(it)
        } ?: throw Error("Couldn't find existing message buffer $bufferId")
    }

    private fun sendResendRequest(text: String, address: String) {
        val subId = context.getHandshakeSubId(address)
        context.sendMessageCompat(text, listOf(address), subId, emptyList())
    }


}
