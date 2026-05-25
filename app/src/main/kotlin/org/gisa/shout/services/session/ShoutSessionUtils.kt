package org.gisa.shout.services.session

import android.content.Context
import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import java.util.concurrent.TimeUnit.SECONDS
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.refreshMessages
import org.fossify.messages.models.Conversation
import org.gisa.shout.Constants.EXTRA_IS_INVITING_PARTY
import org.gisa.shout.Constants.EXTRA_SESSION_ID
import org.gisa.shout.services.UtilMisc
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.greenrobot.eventbus.EventBus
import org.operatorfoundation.madh.SessionIdentifier
import java.security.SecureRandom
import androidx.work.Worker
import androidx.work.WorkerParameters

class ShoutSessionUtils(val context: Context) {
    val sessionsDb = context.sessionsDb
    val loggingUtils = context.loggingUtils
    val phoneNumberUtils = context.phoneNumberUtils

    // Begin: All events that modify the Session in DB.

    // Main function for handling changes to Session
    // TODO: We are in the process of deprecating this.
    suspend fun updateSessionForEvent(event: HandshakeEvent) {

        when(event) {
            is HandshakeEvent.InvitationCameIn -> {
                val session = event.session
                markInvitationCameIn(session.id!!)
            }
            is HandshakeEvent.PublicKeyCameIn -> {
                val session = event.session
                markPublicKeyReceived(session.id!!)
            }
            is HandshakeEvent.SmsFailedToSend -> {
//                markRetryNeeded(session)
            }
            is HandshakeEvent.SmsSent -> {

            }
            else -> {
                // Nothing as yet
            }
        }
    }

    suspend fun updateSessionAsVerified(sessionId: ShoutSessionId) {
        val latest = sessionsDb.getShoutSession(sessionId) ?: throw Error("Could not retrieve session to verify")
        latest.isVerified = true
        sessionsDb.update(latest)
    }

    suspend fun updateSessionAsFailedVerification(sessionId: ShoutSessionId) {
        val latest = sessionsDb.getShoutSession(sessionId) ?: throw Error("Could not retrieve session to verify")
        latest.failedVerification = true
        sessionsDb.update(latest)
    }

    private suspend fun markPublicKeyReceived(sessionId: ShoutSessionId) {
        sessionsDb.getShoutSession(sessionId)?.also {
            if (!it.remoteUserHasSentPublicKey) {
                it.remoteUserHasSentPublicKey = true
                sessionsDb.update(it)
            }
        }
    }

    private suspend fun markInvitationSent(sessionId: ShoutSessionId) {
        sessionsDb.getShoutSession(sessionId)?.also {
            if (!it.localUserHasSentInvitation) {
                it.localUserHasSentInvitation = true
                sessionsDb.update(it)
            }
        }
    }

    private suspend fun markInvitationCameIn(sessionId: ShoutSessionId) {
        sessionsDb.getShoutSession(sessionId)?.also {
            sessionsDb.update(it)       // No-op
        }
    }

    suspend fun establishWithContact(isInviter: Boolean, rawPhoneNumber: String, invitationHash: ByteArray? = null): ShoutSessionId? {
        val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(rawPhoneNumber)

        val logText = when(isInviter) {
            true -> "We are establishing a Shout Session while inviting $standardizedPhoneNumber to chat."
            false -> "We are establishing a Shout session while accepting an invitation from $standardizedPhoneNumber to chat."
        }
        loggingUtils.log(logText)

        val preexistingSession = getPreexistingSession(standardizedPhoneNumber, context)

        if (preexistingSession != null) {
            loggingUtils.log( "Tried to start a Shout conversation but a session existed already.")
            preexistingSession.id?.also {
                clearOldSession(it)
                establishWithContact(isInviter, rawPhoneNumber)
                invalidateEarlierSession(it)
            } ?: throw Error("Tried to clear old session but couldn't find an ID for it to work with.")
        }

        var newSessionId: ShoutSessionId? = null

        val localSessionNonce = generateLocalSessionIdentifier()

        val newSession = ShoutSession(
            id = null,
            createdAt = UtilMisc.timestamp().toInt(),
            stateLastUpdated = UtilMisc.timestamp().toInt(),
            localUserIsInviter = isInviter,
            invitationHash = invitationHash,
            localSessionNonce = localSessionNonce.bytes,
            remoteSessionNonce = null,                         // Sent later
            phoneNumber = standardizedPhoneNumber
        )

        withContext(Dispatchers.IO) {
            newSessionId = context.sessionsDb.insertOrUpdate(newSession)
            context.keyAgreementUtils.issueAndStashKeys(newSessionId, standardizedPhoneNumber)
            return@withContext (newSessionId)
        }

        refreshMessages()

        return newSessionId
    }

    private fun getPreexistingSession(standardizedPhoneNumber: String, context: Context): ShoutSession? {
        val existingSession = context.sessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)
        return existingSession
    }

    fun startOrResumeHandshakeActivity(conversation: Conversation, session: ShoutSession)
    {
        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(EXTRA_PHONE_NUMBER, conversation.phoneNumber)
            putExtra(THREAD_TITLE, conversation.title)
            putExtra(EXTRA_IS_INVITING_PARTY, session.localUserIsInviter)
            putExtra(EXTRA_SESSION_ID, session.id)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK;
        context.startActivity(intent)
    }

    suspend fun clearOldSession(oldId: ShoutSessionId) {
        loggingUtils.log("Clearing old session.")
        sessionsDb.deleteShoutSession(oldId)
    }

    private fun invalidateEarlierSession(sessionId: ShoutSessionId) {
        loggingUtils.log("Invalidating earlier session")
        EventBus.getDefault().post(HandshakeEvent.InvalidateSession(sessionId))
    }

    suspend fun clearOldSessionAndBeginNewOne(isInviter: Boolean, standardizedPhoneNumber: String, oldId: ShoutSessionId?, invitationHash: ByteArray) {
        loggingUtils.log("Clearing old session and beginning a new one.")

        oldId?.also {
            clearOldSession(it)
            establishWithContact(isInviter, standardizedPhoneNumber, invitationHash)
            invalidateEarlierSession(it)
        } ?: throw Error("Could not find old session ID to clear")
    }

    private fun generateLocalSessionIdentifier(): SessionIdentifier {
        val secureRandom = SecureRandom()
        val secretBytes = ByteArray(16)
        secureRandom.nextBytes(secretBytes)

        return SessionIdentifier(secretBytes)
    }

    suspend fun deleteSession(sessionId: ShoutSessionId) {
        withContext(Dispatchers.IO) {
            sessionsDb.deleteShoutSession(sessionId)
        }
    }

    fun launchSessionDaemon() {
        val periodicDaemonRequest: WorkRequest =
            PeriodicWorkRequestBuilder<SessionDaemon>(
                repeatInterval = 10,
                repeatIntervalTimeUnit = SECONDS
            )
        .build()

        WorkManager.getInstance(context)
            .enqueue(periodicDaemonRequest)
    }

    // TODO: If we resend a key, or need to show a button, use intents rather than the old event bus!

    class SessionDaemon(val appContext: Context, workerParams: WorkerParameters): Worker(appContext, workerParams)  {
        override fun doWork(): Result {
            checkOnStaleSessions()
            return Result.success()
        }

        private fun checkOnStaleSessions() {
            val allSessionsDueForCheck = appContext.sessionsDb.getAll().filter {
                it.isDueForCheck()
            }
            for (session in allSessionsDueForCheck) {
                checkIfSessionIsStuck(session)
            }
        }

        private fun checkIfSessionIsStuck(session: ShoutSession) {
            if (session.isInviter()) {
                checkIfInviterSessionIsStuck(session)
            }
            else {
                checkIfInviteeSessionIsStuck(session)
            }
        }

        private fun checkIfInviterSessionIsStuck(session: ShoutSession) {
            // Check if we owe the other party a public key.
            if (session.weOwePublicKey()) {
                // TODO: Trigger sending public key, but without circular dependency.
            }

            if (session.theyNeedtoAcceptOurInvite()) {
                // TODO: Allow us to retry sending, and figure out how that will happen in UI state.
            }
        }

        private fun checkIfInviteeSessionIsStuck(session: ShoutSession) {
            // If we never received a public key, we can re-send our acceptance.

            if (session.theyOwePublicKey()) {
                // TODO: Allow us to retry accepting, and figure out how that will happen in UI state.
            }

        }

    }


}
