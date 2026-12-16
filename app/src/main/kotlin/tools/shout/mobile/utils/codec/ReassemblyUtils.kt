package tools.shout.mobile.utils.codec

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.interfaces.SecureMessageSegmentsDao
import tools.shout.mobile.Constants
import tools.shout.mobile.models.SecureMessageBuffer
import tools.shout.mobile.models.ShoutMessageCompletionStatus
import tools.shout.mobile.models.SecureMessageSegment
import tools.shout.mobile.utils.misc.Timestamp
import java.util.concurrent.TimeUnit

/**
 * Utilities for splitting and reassembling messages, and checking completion state.
 *
 * @property context Application context providing access to DBs.
 */

class ReassemblyUtils(val context: Context) {
    private val messageSegmentsDb: SecureMessageSegmentsDao = context.shoutMessageSegmentsDb

    fun checkForCompletion(segments: List<SecureMessageSegment>): ShoutMessageCompletionStatus {
        val sortedChronologically = segments.sortedBy { it.timestampArrivedMs }
        val tsMostRecentSegment = sortedChronologically.last().timestampArrivedMs

        val hasConclusion = hasConclusion(segments)
        if (!hasConclusion) {
            return ShoutMessageCompletionStatus.IncompleteStillAwaitingFinishMarkerStatus(segments.size, tsMostRecentSegment)
        }

        val missingPartIndices = getMissingSegmentIndices(segments) ?: return ShoutMessageCompletionStatus.CompleteStatus

        return ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts(
            numParts = segments.size,
            lastPartReceived = tsMostRecentSegment,
            missingPartsIndices = missingPartIndices
        )
    }

    private fun hasConclusion(segments: List<SecureMessageSegment>): Boolean {
        segments.forEach {
            if (it.concludesMessage) {
                return true
            }
        }
        return false
    }

    private fun getMissingSegmentIndices(recentSegments: List<SecureMessageSegment>): List<Int>? {
        if (recentSegments.isEmpty()) return null

        val presentIndices = recentSegments.map { it.index }.toSet()
        val maxIndex = presentIndices.maxOrNull() ?: return null

        val missingIndices = (0..maxIndex).filter { it !in presentIndices }

        return missingIndices.ifEmpty { null }
    }



    private fun getCutoffTimeMilliseconds(): Long {
        val nowMs = Timestamp.inMs()
        val elapsedMsSinceCutoff = (Constants.INCOMING_SMS_RECENT_MINS * 60 * 1000)
        return nowMs - elapsedMsSinceCutoff
    }

    suspend fun reassemblePayloadStringFromParts(messageId: MessageId, phoneNumber: String): String {
        val chunks = queryRecentSegmentsOfIncomingMessage(messageId, phoneNumber).map {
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
        val request = PeriodicWorkRequestBuilder<CleanupDaemon>(
                repeatInterval = 5,
                repeatIntervalTimeUnit = TimeUnit.MINUTES
            )
            .build()

        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("cleanupDaemon", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    class CleanupDaemon(appContext: Context, workerParams: WorkerParameters) :
        CoroutineWorker(appContext, workerParams) {
        override suspend fun doWork(): Result {
            return try {
                cleanupExpiredSegmentsAndSequences()
                Result.success()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                applicationContext.loggingUtils.secureLog(
                    "Failed to clean up expired message segments: ${exception.message}"
                )
                Result.retry()
            }
        }

        private suspend fun cleanupExpiredSegmentsAndSequences() {
            applicationContext.shoutBuffersDb.getAll().forEach {
                deleteExpiredPartialMessageData(it)
            }
        }

        private suspend fun deleteExpiredPartialMessageData(buffer: SecureMessageBuffer) {
            if (buffer.startedTooLongAgo && buffer.hasntUpdatedInTooLong) {
                applicationContext.shoutBuffersDb.deleteSecureMessageBuffer(buffer.id)
            }
        }

    }

    suspend fun queryRecentSegmentsOfIncomingMessage(messageIdentifierId: MessageId, phoneNumber: String): List<SecureMessageSegment> {
        val segments = messageSegmentsDb.getIncomingMessageSegments(messageIdentifierId, phoneNumber)

        val cutoffTime = getCutoffTimeMilliseconds()
        return segments.filter {
            it.timestampArrivedMs > cutoffTime
        }
    }


}
