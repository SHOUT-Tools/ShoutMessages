package org.gisa.shout.services.codec

import android.content.Context
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.interfaces.ShoutMessagePartsDao
import org.gisa.shout.Constants
import org.gisa.shout.UtilMisc
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessagePart

/**
 * Utilities for splitting and reassembling messages, and checking completion state.
 *
 * @property context Application context providing access to DBs.
 */

class ReassemblyUtils(val context: Context) {
    var messagePartsDb: ShoutMessagePartsDao = context.shoutMessagePartsDB

    // Reassembly
    fun checkForCompletion(messageId: BufferId): ShoutMessageCompletionStatus {
        val recentParts = queryRecentPartsOfIncomingMessage(messageId)
        val mostRecentPartTimestamp = recentParts.last().timestamp
        val hasTerminal = recentParts.last().isTerminal()

        if (!hasTerminal) {
            return ShoutMessageCompletionStatus.INCOMPLETE_NO_TERMINAL_YET(recentParts.size, mostRecentPartTimestamp)
        }

        val missingPartIndices = getMissingPartsIndices(recentParts)

        if (missingPartIndices == null) {
            return ShoutMessageCompletionStatus.COMPLETE
        }

        return ShoutMessageCompletionStatus.INCOMPLETE_FINISHED_WITH_MISSING_PARTS(
            numParts = recentParts.size,
            lastPartReceived = mostRecentPartTimestamp,
            missingPartsIndices = missingPartIndices
        )
    }

    private fun getMissingPartsIndices(recentParts: List<ShoutMessagePart>): List<Int>? {
        val messageLength = recentParts.last().index + 1
        val neededIndices = (0 until messageLength).toList()
        val indicesActuallyReceived = recentParts.map { it.index }
        val missingIndices = neededIndices.filter {
            !indicesActuallyReceived.contains(it)
        }
        if (missingIndices.isEmpty()) {
            return null
        } else return missingIndices
    }

    fun queryRecentPartsOfIncomingMessage(bufferId: BufferId): List<ShoutMessagePart> {
        val cutoffTime = getCutoffTime()
        val parts = messagePartsDb.getMessageParts(bufferId)
        return parts.filter {
            it.timestamp > cutoffTime
        }
    }

    private fun getCutoffTime(): Long {
        return UtilMisc.timestamp() - 60 * Constants.INCOMING_SMS_RECENT_MINS // Received in last 10 minutes
    }

    fun reassembleEncryptedStringFromParts(bufferId: BufferId): String? {
        val chunks = queryRecentPartsOfIncomingMessage(bufferId).map {
            it.content
        }
        return chunks.joinToString("")
    }


    // Splitting

    fun splitIntoChunks(text: String): List<String> {
        return text.chunked(Constants.ENCODED_SMS_SPLIT_LEN)
    }

}
