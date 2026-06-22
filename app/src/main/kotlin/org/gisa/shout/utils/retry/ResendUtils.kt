package org.gisa.shout.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.outgoingSmsQueueUtils
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.gisa.shout.services.sending.OutgoingShoutUtils
import org.gisa.shout.utils.codec.ParentId
import org.gisa.shout.utils.sending.OutgoingTimeReleaseSmsSendUtils


class ResendUtils(context: Context) {

    var partsDb = context.shoutMessageSegmentsDb
    var bufferDb = context.shoutMessageBufferDB
    var outgoingShoutUtils: OutgoingShoutUtils = context.outgoingShoutUtils
    var outgoingSmsQueueUtils: OutgoingTimeReleaseSmsSendUtils = context.outgoingSmsQueueUtils

    suspend fun handleRequestForResend(smsText: String, phoneNumber: String) {
        val requestForDroppedParts = ResendRequest.fromSMSString(smsText)
        if (requestForDroppedParts != null) {
            selectDroppedPartsFromDbAndResend(requestForDroppedParts, phoneNumber)
        }
    }

    fun decodeBase64Request(base64: String): String {
        val decodedBytes = Base64.decode(base64, Base64.NO_WRAP)
        return String(decodedBytes, Charsets.UTF_8)
    }

    fun isResendRequest(base64: String): Boolean {
        val text = decodeBase64Request(base64)
        if (!text.contains("R|")) {
            return false
        }

        ResendRequest.fromSMSString(base64) ?: return false
        return true
    }

       suspend fun selectDroppedPartsFromDbAndResend(resendRequest: ResendRequest, phoneNumber: String) {
        val smsTextsForResending = resendRequest.indices.mapNotNull {
            partsDb.getIncomingMessageSegment(resendRequest.messageIdentityId, it, phoneNumber)?.content
        }
        outgoingSmsQueueUtils.queueTextsForSending(smsTextsForResending, phoneNumber)
    }
}

data class ResendRequest(val messageIdentityId: ParentId, val indices: List<Int>) {

    companion object {

        fun fromSMSString(base64: String): ResendRequest? {
            try {
                val decodedBytes = Base64.decode(base64, Base64.NO_WRAP)
                val text = String(decodedBytes, Charsets.UTF_8)

                val withoutPrefix = text.drop(2)
                val split = withoutPrefix.split("|")
                val parentMessageId = split[0].toInt()
                val indicesString = split[1]

                val indicesSnippets = indicesString.split(",")
                val indices = indicesSnippets.map {
                    val trimmed = it.trim()
                    trimmed.toInt()
                }

                return ResendRequest(parentMessageId, indices)
            } catch(e: Exception) {
                return null
            }
        }
    }
}
