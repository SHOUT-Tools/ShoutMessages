package org.gisa.shout.utils.codec

import android.content.Context
import android.util.Log
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.extensions.shoutMessageSegmentsDb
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
    private val messageSegmentsDb: ShoutMessageSegmentsDao = context.shoutMessageSegmentsDb

    // Reassembly
    suspend fun checkForCompletion(latestSegment: ShoutMessageSegment): ShoutMessageCompletionStatus {
        val recentParts = queryRecentSegmentsOfIncomingMessage(latestSegment.messageIdentityId, latestSegment.phoneNumber)

        val allParts = messageSegmentsDb.getAllMessageSegments()

        Log.d("SHOUT", "Found ${recentParts.count()} parts of message ${latestSegment.messageIdentityId}")
        Log.d("SHOUT", "Found ${allParts.count()} parts in DB")

        val mostRecentPartTimestamp = recentParts.last().timestampArrivedMs
        val hasTerminal = recentParts.last().concludesMessage

        if (!hasTerminal) {
            return ShoutMessageCompletionStatus.IncompleteStillAwaitingFinishMarkerStatus(recentParts.size, mostRecentPartTimestamp)
        }

        val missingPartIndices = getMissingPartsIndices(recentParts)

        if (missingPartIndices == null) {
            return ShoutMessageCompletionStatus.CompleteStatus
        }
        else {
            Log.d("SHOUT", "Found ${missingPartIndices.count()} missing parts")
        }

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

    suspend fun queryRecentSegmentsOfIncomingMessage(messageIdentifierId: MessageIdentityId, phoneNumber: String): List<ShoutMessageSegment> {
        val segments = messageSegmentsDb.getIncomingMessageSegments(messageIdentifierId, phoneNumber)

        val cutoffTime = getCutoffTimeMilliseconds()
        return segments.filter {
            it.timestampArrivedMs > cutoffTime
        }

        return segments
    }

    private fun getCutoffTimeMilliseconds(): Long {
        val nowMs = Timestamp.inMs()
        val elapsedMsSinceCutoff = (Constants.INCOMING_SMS_RECENT_MINS * 60 * 1000)
        return nowMs - elapsedMsSinceCutoff
    }

    suspend fun reassemblePayloadStringFromParts(messageIdentityId: MessageIdentityId, phoneNumber: String): String? {
        val chunks = queryRecentSegmentsOfIncomingMessage(messageIdentityId, phoneNumber).map {
            it.content
        }
        if (chunks.isEmpty()) {
            throw Error("Tried to reassemble a payload string, but found no segments to work with.")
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
            val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

            coroutineScope.launch {
                cleanupExpiredSegmentsAndBuffers()
            }
            return Result.success()
        }

        private suspend fun cleanupExpiredSegmentsAndBuffers() {
            appContext.shoutMessageBufferDB.getAll()?.forEach {
                deleteBufferAndPartsIfExpired(it)
            }
        }

        private suspend fun deleteBufferAndPartsIfExpired(buffer: ShoutMessageReassemblyBuffer) {
            if (buffer.startedTooLongAgo && buffer.hasntUpdatedInTooLong) {
                appContext.shoutMessageBufferDB.deleteShoutMessageBuffer(buffer.id)
            }
        }

    }

}
