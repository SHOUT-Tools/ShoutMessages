package org.gisa.shout.utils.retry

import android.content.Context
import org.fossify.messages.extensions.getHandshakeSubId
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.messaging.sendMessageCompat
import org.gisa.shout.utils.codec.BufferId
import org.gisa.shout.utils.misc.TimeUtils

class MissingPartsUtils(val context: Context) {
    private val bufferDb = context.shoutMessageBufferDB

    suspend fun requestMissingSegments(bufferId: BufferId, missingIndices: List<Int>) {
        val buffer = bufferDb.getBuffer(bufferId) ?: throw Error("Could not find buffer for id $bufferId")
        updateMessageBufferWithTimeOfLatestRequest(bufferId)

        val requestSmsText = buildResendRequest(bufferId, missingIndices)
        sendResendRequest(requestSmsText, buffer.phoneNumber)
    }

    fun buildResendRequest(bufferId: Int, missingParts: List<Int>): String {
        var message = String.format("R|%02X", bufferId)
        for (segmentIndex in missingParts) {
            message += String.format("%03X", segmentIndex)
        }
        return message
    }

    // TODO: Move this to actual entity
    private suspend fun updateMessageBufferWithTimeOfLatestRequest(bufferId: BufferId) {
        val oldBuffer = bufferDb.getBuffer(bufferId)
        oldBuffer?.also {
            it.timeLatestPartReceived = TimeUtils.getTimestampSeconds().toInt()

            if (it.timeFirstRequestedResend == null) {
                it.timeFirstRequestedResend = TimeUtils.getTimestampSeconds().toInt()
            }
            bufferDb.insertOrUpdate(it)
        } ?: throw Error("Couldn't find existing message buffer $bufferId")
    }

    private fun sendResendRequest(text: String, address: String) {
        val subId = context.getHandshakeSubId(address)
        context.sendMessageCompat(text, listOf(address), subId, emptyList())
    }


}
