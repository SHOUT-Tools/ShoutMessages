package org.gisa.shout.utils.codec

import android.content.Context
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.extensions.shoutMessagePartsDB
import org.fossify.messages.interfaces.ShoutMessageBufferDao
import org.fossify.messages.interfaces.ShoutMessagePartsDao
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessagePart
import org.gisa.shout.utils.misc.TimeUtils

/**
 * Utilities for splitting and reassembling messages, and checking completion state.
 *
 * @property context Application context providing access to DBs.
 */

class ReassemblyUtils(val context: Context) {
    val messageBufferDb: ShoutMessageBufferDao = context.shoutMessageBufferDB
    val messagePartsDb: ShoutMessagePartsDao = context.shoutMessagePartsDB

    // Reassembly
    fun checkForCompletion(messageId: BufferId): ShoutMessageCompletionStatus {
        val recentParts = queryRecentPartsOfIncomingMessage(messageId)
        val mostRecentPartTimestamp = recentParts.last().timestamp
        val hasTerminal = recentParts.last().isTerminal()

        if (!hasTerminal) {
            return ShoutMessageCompletionStatus.IncompleteStillAwaitingFinishMarkerStatus(recentParts.size, mostRecentPartTimestamp)
        }

        val missingPartIndices = getMissingPartsIndices(recentParts) ?: return ShoutMessageCompletionStatus.CompleteStatus

        return ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts(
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
        val parts = messagePartsDb.getIncomingMessageParts(bufferId)
        return parts.filter {
            it.timestamp > cutoffTime
        }
    }

    private fun getCutoffTime(): Long {
        return TimeUtils.getTimestampSeconds() - 60 * Constants.INCOMING_SMS_RECENT_MINS // Received in last 10 minutes
    }

    fun reassemblePayloadStringFromParts(bufferId: BufferId): String? {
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
