package tools.shout.mobile.services.session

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
import org.fossify.messages.models.Conversation
import tools.shout.mobile.Constants.EXTRA_IS_INVITING_PARTY
import tools.shout.mobile.Constants.EXTRA_SESSION_ID
import tools.shout.mobile.handshake.HandshakeEvent
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.models.ShoutSessionId
import org.greenrobot.eventbus.EventBus
import org.operatorfoundation.madh.SessionIdentifier
import java.security.SecureRandom
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.shoutsDb
import tools.shout.mobile.handshake.ShoutKeystore
import tools.shout.mobile.utils.misc.Timestamp

class ShoutSessionUtils(val context: Context) {
    val sessionsDb = context.sessionsDb
    val shoutsDb = context.shoutsDb
    val loggingUtils = context.loggingUtils
    val phoneNumberUtils = context.phoneNumberUtils

    // Begin: All events that modify the Session in DB.

    // Main function for handling changes to Session
    suspend fun updateSessionForEvent(event: HandshakeEvent) {
        loggingUtils.secureLog("Handshake event received: $event")
        when(event) {
            is HandshakeEvent.InvitationCameIn -> {
                val session = event.session
                loggingUtils.secureLog("InvitationCameIn for session id: ${session.id}")
                markInvitationCameIn(session.id!!)
            }
            is HandshakeEvent.PublicKeyCameIn -> {
                val session = event.session
                loggingUtils.secureLog("PublicKeyCameIn for session id: ${session.id}")
                markPublicKeyReceived(session.id!!)
            }
            is HandshakeEvent.SmsFailedToSend -> {
                loggingUtils.secureLog("SmsFailedToSend: ${event.text} to ${event.phoneNumber}")
            }
            is HandshakeEvent.SmsSent -> {
                loggingUtils.secureLog("SmsSent successfully")
            }
            is HandshakeEvent.SessionWasVerified -> {
                loggingUtils.secureLog("SessionWasVerified for session id: ${event.sessionId}")
            }
            else -> {
                loggingUtils.secureLog("HandshakeEvent: $event")
            }
        }
    }

    fun updateSessionAsVerified(sessionId: ShoutSessionId) {
        val latest = sessionsDb.getShoutSession(sessionId) ?: throw Error("Could not retrieve session to verify")
        latest.isVerified = true
        sessionsDb.update(latest)
    }

    fun updateSessionAsHasShout(sessionId: ShoutSessionId) {
        val latest = sessionsDb.getShoutSession(sessionId) ?: throw Error("Could not retrieve session to confirm")
        sessionsDb.update(latest.copy(
            localUserHasConfirmedPartnerNeedsShout = true
        ))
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

    suspend fun establishWithContact(isInviter: Boolean, phoneNumber: String, senderName: String?, invitationHash: ByteArray? = null): ShoutSessionId? {

        val logText = when (isInviter) {
            true -> "We are establishing a Shout Session while inviting $phoneNumber to chat."
            false -> "We are establishing a Shout session while accepting an invitation from $phoneNumber to chat."
        }
        loggingUtils.secureLog(logText)

        val preexistingSession = getPreexistingSession(phoneNumber, context)

        if (preexistingSession != null) {
            loggingUtils.secureLog("Tried to start a Shout conversation but a session existed already.")
            preexistingSession.id?.also {
                clearOldSession(preexistingSession)
                establishWithContact(isInviter, phoneNumber, senderName, invitationHash)
                invalidateEarlierSession(it)
            } ?: throw Exception("Tried to clear old session but couldn't find an ID for it to work with.")
        }

        var newSessionId: ShoutSessionId? = null

        val localSessionNonce = generateLocalSessionIdentifier()

//        if (isInviter) {
//            require(invitationHash != null) { "Needed invitation hash to set up session" }
//        }

        val newSession = ShoutSession(
            id = null,
            createdAt = Timestamp.inSeconds(),
            stateLastUpdated = Timestamp.inSeconds(),
            localUserIsInviter = isInviter,
            invitationHash = invitationHash,
            localSessionNonce = localSessionNonce.bytes,
            remoteSessionNonce = null,                         // Sent later
            senderName = senderName ?: "Unknown User",
            phoneNumber = phoneNumber
        )

        withContext(Dispatchers.IO) {
            newSessionId = context.sessionsDb.insertOrUpdate(newSession)
            context.keyAgreementUtils.issueAndStashKeys(newSessionId, phoneNumber)
            return@withContext (newSessionId)
        }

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
            putExtra(tools.shout.mobile.Constants.EXTRA_CHAT_PARTNER_NAME, conversation.title)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK;
        context.startActivity(intent)
    }

    suspend fun clearOldSession(oldSession: ShoutSession) {
        loggingUtils.secureLog("Clearing old session.")
        sessionsDb.deleteShoutSession(oldSession.id!!)
        ShoutKeystore.clear(context, oldSession.phoneNumber)

    }

    private fun invalidateEarlierSession(sessionId: ShoutSessionId) {
        loggingUtils.secureLog("Invalidating earlier session")
        EventBus.getDefault().post(HandshakeEvent.InvalidateSession(sessionId))
    }

    suspend fun clearOldSessionAndBeginNewOne(isInviter: Boolean, oldSession: ShoutSession, invitationHash: ByteArray) {
        loggingUtils.secureLog("Clearing old session and beginning a new one.")
        clearOldSession(oldSession)
        invalidateEarlierSession(oldSession.id!!)

        establishWithContact(isInviter, oldSession.phoneNumber, oldSession.senderName, invitationHash)
    }

    private fun generateLocalSessionIdentifier(): SessionIdentifier {
        val secureRandom = SecureRandom()
        val secretBytes = ByteArray(16)
        secureRandom.nextBytes(secretBytes)

        return SessionIdentifier(secretBytes)
    }

    suspend fun deleteSession(sessionId: ShoutSessionId) {
        withContext(Dispatchers.IO) {
            val sessionToDelete = sessionsDb.getShoutSession(sessionId) ?: return@withContext
            shoutsDb.deleteShoutsFromPhoneNumber(sessionToDelete.phoneNumber)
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

    class SessionDaemon(val appContext: Context, workerParams: WorkerParameters): Worker(appContext, workerParams)  {
        override fun doWork(): Result {
            checkOnStaleSessions()
            return Result.success()
        }

        private fun checkOnStaleSessions() {
            val allSessionsDueForCheck = appContext.sessionsDb.getAll().filter {
                it.isDueForCheck
            }
            for (session in allSessionsDueForCheck) {
                checkIfSessionIsStuck(session)
            }
        }

        private fun checkIfSessionIsStuck(session: ShoutSession) {
            if (session.isInviter) {
                checkIfInviterSessionIsStuck(session)
            }
            else {
                checkIfInviteeSessionIsStuck(session)
            }
        }

        private fun checkIfInviterSessionIsStuck(session: ShoutSession) {
            if (session.weOwePublicKey) {
                val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
                coroutineScope.launch {
                    appContext.outgoingHandshakeUtils.sendPublicKey(session)
                }
            }
        }

        private fun checkIfInviteeSessionIsStuck(session: ShoutSession) {
            //
        }

    }

}
