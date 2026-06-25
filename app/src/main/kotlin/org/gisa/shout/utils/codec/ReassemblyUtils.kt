package org.gisa.shout.utils.codec

import android.content.Context
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.interfaces.ShoutMessageReassemblyBufferDao
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutMessageReassemblyBuffer
import org.gisa.shout.models.ShoutMessageCompletionStatus
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.misc.Timestamp
import java.util.concurrent.TimeUnit

/**
 * Utilities for splitting and reassembling messages, and checking completion state.
 *
 * @property context Application context providing access to DBs.
 */

class ReassemblyUtils(val context: Context) {
    val messageBufferDb: ShoutMessageReassemblyBufferDao = context.shoutMessageBufferDB
    val messagePartsDb: ShoutMessageSegmentsDao = context.shoutMessageSegmentsDb

    // Reassembly
    fun checkForCompletion(messageId: MessageIdentityId, phoneNumber: String): ShoutMessageCompletionStatus {
        val recentParts = queryRecentPartsOfIncomingMessage(messageId, phoneNumber)
        val mostRecentPartTimestamp = recentParts.last().timestampArrivedMs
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

    fun queryRecentPartsOfIncomingMessage(messageIdentityId: MessageIdentityId, phoneNumber: String): List<ShoutMessageSegment> {
        val cutoffTime = getCutoffTimeMilliseconds()
        val parts = messagePartsDb.getIncomingMessageSegments(messageIdentityId, phoneNumber)
        return parts.filter {
            it.timestampArrivedMs > cutoffTime
        }
    }

    private fun getCutoffTimeMilliseconds(): Long {
        val nowMs = Timestamp.inMs()
        val elapsedMsSinceCutoff = (Constants.INCOMING_SMS_RECENT_MINS * 60 * 1000)
        return nowMs - elapsedMsSinceCutoff
    }

    fun reassemblePayloadStringFromParts(messageIdentityId: MessageIdentityId, phoneNumber: String): String? {
        val chunks = queryRecentPartsOfIncomingMessage(messageIdentityId, phoneNumber).map {
            it.content
        }
        if (chunks.isEmpty()) {
            return null
        }
        return chunks.joinToString("")
    }


    // Splitting

    fun splitIntoChunks(text: String): List<String> {
        return text.chunked(Constants.ENCODED_SMS_SPLIT_LEN)
    }

    // Cleanup

    fun launchCleanupDaemon() {
        val periodicDaemonRequest: WorkRequest = PeriodicWorkRequestBuilder<CleanupDaemon>(
                repeatInterval = 5,
                repeatIntervalTimeUnit = TimeUnit.MINUTES
            )
            .build()

        WorkManager.getInstance(context)
            .enqueue(periodicDaemonRequest)
    }

    class CleanupDaemon(val appContext: Context, workerParams: WorkerParameters): Worker(appContext, workerParams)  {
        override fun doWork(): Result {
            cleanupExpiredSegmentsAndBuffers()
            return Result.success()
        }

        private fun cleanupExpiredSegmentsAndBuffers() {
            appContext.shoutMessageBufferDB.getAll()?.forEach {
                deleteBufferAndPartsIfExpired(it)
            }
        }

        private fun deleteBufferAndPartsIfExpired(buffer: ShoutMessageReassemblyBuffer) {
            if (buffer.startedTooLongAgo && buffer.hasntUpdatedInTooLong) {
                appContext.shoutMessageBufferDB.deleteShoutMessageBuffer(buffer.id)
            }
        }

    }

}
