package org.gisa.shout.services.retry

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.outgoingSmsQueueUtils
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.interfaces.ShoutMessagePartsDao
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.services.UtilsMisc
import org.gisa.shout.services.codec.BufferId
import org.gisa.shout.services.sending.OutgoingShoutUtils
import org.gisa.shout.services.sending.OutgoingTimeReleaseSmsSendUtils
import java.util.regex.Pattern



class ResendUtils(context: Context) {

    var messagePartsDb: ShoutMessagePartsDao = context.shoutMessagePartsDB
    var outgoingShoutUtils: OutgoingShoutUtils = context.outgoingShoutUtils
    var outgoingSmsQueueUtils: OutgoingTimeReleaseSmsSendUtils = context.outgoingSmsQueueUtils

    suspend fun handleRequestForResend(smsText: String, phoneNumber: String) {
        val requestForDroppedParts = getRequestedPartsToResend(smsText) ?: throw Error("Could not parse resend request from $phoneNumber")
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

    fun getRequestedPartsToResend(messageText: String): RequestedParts {
        val indices = ArrayList<Int?>()
        val pattern = Pattern.compile("R\\|([0-9A-F]{2})([0-9A-F]{3,60})")
        val matcher = pattern.matcher(messageText)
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

        return RequestedParts(bufferId, indices.mapNotNull { it })
    }

    suspend fun selectDroppedPartsFromDbAndResend(requestedParts: RequestedParts, phoneNumber: String) {
        val smsTextsForResending = requestedParts.indices.mapNotNull {
            messagePartsDb
                .getMessagePart(requestedParts.bufferId, it)?.content
        }
        outgoingSmsQueueUtils.queueSmsForTimeDelayedSending(smsTextsForResending, phoneNumber)
    }

    fun buildResendRequest(bufferId: Int, missingParts: MutableList<Int?>): String {
        var message = String.format("R|%02X", bufferId)
        for (partIdx in missingParts) {
            message += String.format("%03X", partIdx)
        }
        return message
    }


}

data class RequestedParts(val bufferId: BufferId, val indices: List<Int>)
