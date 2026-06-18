package org.gisa.shout.utils.codec

import android.content.Context
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.interfaces.ShoutMessageBufferDao
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.misc.Timestamp

/**
 * Utilities for splitting and reassembling messages, and checking completion state.
 *
 * @property context Application context providing access to DBs.
 */

class ReassemblyUtils(val context: Context) {
    val messageBufferDb: ShoutMessageBufferDao = context.shoutMessageBufferDB
    val messagePartsDb: ShoutMessageSegmentsDao = context.shoutMessageSegmentsDb

    // Reassembly
    fun checkForCompletion(messageId: ParentMessageId, phoneNumber: String): ShoutMessageCompletionStatus {
        val recentParts = queryRecentPartsOfIncomingMessage(messageId, phoneNumber)
        val mostRecentPartTimestamp = recentParts.last().timestampMs
        val hasTerminal = recentParts.last().concludesMessage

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

    private fun getMissingPartsIndices(recentParts: List<ShoutMessageSegment>): List<Int>? {
        val messageLength = recentParts.last().index + 1
        val neededIndices = (0 until messageLength).toList()
        val indicesActuallyReceived = recentParts.map { it.index }
        val missingIndices = neededIndices.filter {
            !indicesActuallyReceived.contains(it)
        }
        return if (missingIndices.isEmpty()) {
            null
        } else missingIndices
    }

    fun queryRecentPartsOfIncomingMessage(bufferId: ParentMessageId, phoneNumber: String): List<ShoutMessageSegment> {
        val cutoffTime = getCutoffTimeMilliseconds()
        val parts = messagePartsDb.getIncomingMessageSegments(bufferId, phoneNumber)
        return parts.filter {
            it.timestampMs > cutoffTime
        }
    }

    private fun getCutoffTimeMilliseconds(): Long {
        val nowMs = Timestamp.inMs()
        val elapsedMsSinceCutoff = (Constants.INCOMING_SMS_RECENT_MINS * 60 * 1000)
        return nowMs - elapsedMsSinceCutoff
    }

    fun reassemblePayloadStringFromParts(bufferId: ParentMessageId, phoneNumber: String): String? {
        val chunks = queryRecentPartsOfIncomingMessage(bufferId, phoneNumber).map {
            it.content
        }
        return chunks.joinToString("")
    }


    // Splitting

    fun splitIntoChunks(text: String): List<String> {
        return text.chunked(Constants.ENCODED_SMS_SPLIT_LEN)
    }

}
