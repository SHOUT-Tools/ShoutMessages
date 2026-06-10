package org.gisa.shout.utils.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.outgoingSmsQueueUtils
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.gisa.shout.utils.misc.UtilsMisc
import org.gisa.shout.utils.codec.ParentId
import org.gisa.shout.utils.sending.OutgoingShoutUtils
import org.gisa.shout.utils.sending.OutgoingTimeReleaseSmsSendUtils
import java.util.regex.Pattern


class ResendUtils(context: Context) {

    var partsDb = context.shoutMessageSegmentsDb
    var bufferDb = context.shoutMessageBufferDB
    var outgoingShoutUtils: OutgoingShoutUtils = context.outgoingShoutUtils
    var outgoingSmsQueueUtils: OutgoingTimeReleaseSmsSendUtils = context.outgoingSmsQueueUtils

    suspend fun handleRequestForResend(smsText: String, phoneNumber: String) {
        val requestForDroppedParts = getRequestedPartsToResend(smsText)
        selectDroppedPartsFromDbAndResend(requestForDroppedParts, phoneNumber)
    }

    fun isResendRequest(rawText: String): Boolean {
        val decodedBytes = Base64.decode(rawText, Base64.NO_WRAP)
        val text = String(decodedBytes, Charsets.UTF_8)

        if (!text.contains("R|")) {
            return false
        }

        getRequestedPartsToResend(text.drop(2))?.also {
            return true
        }
        return false
    }

    fun getRequestedPartsToResend(resendRequestString: String): ResendRequest {
        val indices = ArrayList<Int?>()
        val pattern = Pattern.compile("R\\|([0-9A-F]{2})([0-9A-F]{3,60})")
        val matcher = pattern.matcher(resendRequestString)
        var bufferId = -1
        if (matcher.find()) {
            bufferId = UtilsMisc.hexToInt(matcher.group(1))
            val allIndices = matcher.group(2)
            if (allIndices.length % 3 == 0) {
                var i = 0
                while (i <= allIndices.length - 3) {
                    indices.add(UtilsMisc.hexToInt(allIndices.substring(i, i + 3)))
                    i += 3
                }
            }
        }

        return ResendRequest(bufferId, indices.mapNotNull { it })
    }

    suspend fun selectDroppedPartsFromDbAndResend(resendRequest: ResendRequest, phoneNumber: String) {
        val smsTextsForResending = resendRequest.indices.mapNotNull {
            partsDb.getIncomingMessageSegment(resendRequest.parentId, it)?.content
        }
        outgoingSmsQueueUtils.queueTextsForSending(smsTextsForResending, phoneNumber)
    }

}

data class ResendRequest(val parentId: ParentId, val indices: List<Int>)
