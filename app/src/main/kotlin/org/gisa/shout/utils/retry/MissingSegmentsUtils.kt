package org.gisa.shout.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.messaging.sendMessageCompat
import org.gisa.shout.utils.codec.BufferId
import org.gisa.shout.utils.misc.Timestamp

class MissingSegmentsUtils(val context: Context) {
    private val bufferDb = context.shoutMessageBufferDB

    suspend fun requestMissingSegments(bufferId: BufferId, missingIndices: List<Int>) {
        val buffer = bufferDb.getBuffer(bufferId) ?: throw Error("Could not find buffer for id $bufferId")
        updateMessageBufferWithTimeOfLatestRequest(bufferId)

        val requestSmsText = buildResendRequest(bufferId, missingIndices)
        sendResendRequest(requestSmsText, buffer.phoneNumber)
    }

    fun buildResendRequest(bufferId: Int, missingParts: List<Int>): String {
        var rawRequestText = String.format("R|%02X", bufferId)
        for (segmentIndex in missingParts) {
            rawRequestText += String.format("%03X", segmentIndex)
        }
        val bytes = rawRequestText.toByteArray(Charsets.UTF_8)
        return Base64.encodeToString(bytes, Base64.DEFAULT)
    }

    private fun updateMessageBufferWithTimeOfLatestRequest(bufferId: BufferId) {
        val oldBuffer = bufferDb.getBuffer(bufferId)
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
