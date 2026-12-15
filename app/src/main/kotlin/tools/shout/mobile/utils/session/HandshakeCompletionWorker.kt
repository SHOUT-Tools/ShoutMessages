package tools.shout.mobile.utils.session

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.sessionsDb
import tools.shout.mobile.models.SessionId
import tools.shout.mobile.services.content.handlers.HandshakeStep
import tools.shout.mobile.utils.sending.HandshakeSendResult
import java.util.concurrent.TimeUnit

class HandshakeCompletionWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val sessionId = inputData.getLong(KEY_SESSION_ID, INVALID_SESSION_ID)
        if (sessionId == INVALID_SESSION_ID) {
            applicationContext.loggingUtils.secureLog("Handshake completion work was missing a session ID")
            return Result.failure()
        }

        return try {
            val session = applicationContext.sessionsDb.getSession(sessionId)
                ?: return Result.success()
            if (!session.weStillNeedToCompleteHandshake) {
                return Result.success()
            }

            when (applicationContext.outgoingHandshakeUtils.performHandshakeStep(HandshakeStep.COMPLETION, session)) {
                HandshakeSendResult.SENT -> Result.success()
                HandshakeSendResult.PERMISSIONS_REQUIRED,
                HandshakeSendResult.FAILED -> Result.retry()
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            applicationContext.loggingUtils.secureLog(
                "Failed to send missed handshake completion: ${exception.message}"
            )
            Result.retry()
        }
    }

    companion object {
        private const val KEY_SESSION_ID = "session_id"
        private const val INVALID_SESSION_ID = -1L

        fun enqueue(context: Context, sessionId: SessionId) {
            val request = OneTimeWorkRequestBuilder<HandshakeCompletionWorker>()
                .setInputData(workDataOf(KEY_SESSION_ID to sessionId))
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    androidx.work.WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "handshake-completion-$sessionId",
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }
}
