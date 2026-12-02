package tools.shout.mobile.utils.session

import android.content.Context
import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.models.Conversation
import tools.shout.mobile.Constants.EXTRA_IS_INVITING_PARTY
import tools.shout.mobile.Constants.EXTRA_SESSION_ID
import tools.shout.mobile.handshake.HandshakeEvent
import tools.shout.mobile.models.Session
import tools.shout.mobile.models.SessionId
import org.greenrobot.eventbus.EventBus
import org.operatorfoundation.madh.SessionIdentifier
import java.security.SecureRandom
import androidx.work.Worker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.deleteSecureConversation
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.sessionUtils
import org.fossify.messages.extensions.shoutsDb
import tools.shout.mobile.Constants
import tools.shout.mobile.handshake.SecureKeystore
import tools.shout.mobile.services.content.handlers.HandshakeStep
import tools.shout.mobile.utils.misc.Timestamp
import java.util.concurrent.TimeUnit

class SessionUtils(val context: Context) {
    val sessionsDb = context.sessionsDb
    val shoutsDb = context.shoutsDb
    val loggingUtils = context.loggingUtils
    val keyAgreementUtils = context.keyAgreementUtils

    val SIZE_SESSION_IDENTIFIER_BYTES = 16

    // Begin: All events that modify the Session in DB.

    // Main function for handling changes to Session
    suspend fun updateDbForHandshakeThatCameIn(step: HandshakeStep, session: Session) {
        loggingUtils.secureLog("Handshake step received: $step")
        when(step) {
            HandshakeStep.INVITE -> {
                loggingUtils.secureLog("InvitationCameIn for session id: ${session.id}")
                markInvitationCameIn(session.id!!)
            }
            HandshakeStep.ACCEPTANCE -> {
                if (session.getSessionState() != Session.SessionState.INVITER_WAITING_FOR_ACCEPTANCE) {
                    loggingUtils.secureLog("Rejecting/ignoring ACCEPTANCE update because session state is ${session.getSessionState()}")
                    return
                }
                loggingUtils.secureLog("PublicKeyCameIn for session id: ${session.id}")
                markAcceptanceCameIn(session.id!!)
            }
            HandshakeStep.COMPLETION -> {
                if (session.getSessionState() != Session.SessionState.INVITEE_WAITING_FOR_COMPLETION) {
                    loggingUtils.secureLog("Rejecting/ignoring COMPLETION update because session state is ${session.getSessionState()}")
                    return
                }
                loggingUtils.secureLog("Completion came in for session id: ${session.id}")
                markCompletionCameIn(session.id!!)
            }
        }
    }

    fun updateSessionAsVerified(sessionId: SessionId) {
        val latest = sessionsDb.getSession(sessionId) ?: throw Error("Could not retrieve session to verify")
        latest.isVerified = true
        sessionsDb.update(latest)
    }

    suspend fun updateSessionAsFailedVerification(sessionId: SessionId) {
        val latest = sessionsDb.getSession(sessionId) ?: throw Error("Could not retrieve session to verify")
        latest.hasFailedVerification = true
        sessionsDb.update(latest)
    }

    private fun markAcceptanceCameIn(sessionId: SessionId) {
        sessionsDb.getSession(sessionId)?.also {
            if (!it.remoteUserHasAccepted) {
                it.remoteUserHasAccepted = true
                sessionsDb.update(it)
            }
        }
    }

    private fun markCompletionCameIn(sessionId: SessionId) {
        sessionsDb.getSession(sessionId)?.also {
            if (!it.remoteUserHasSentCompletion) {
                it.remoteUserHasSentCompletion = true
                sessionsDb.update(it)
            }
        }
    }

    private suspend fun markInvitationSent(sessionId: SessionId) {
        sessionsDb.getSession(sessionId)?.also {
            if (!it.localUserHasJoinedHandshake) {
                it.localUserHasJoinedHandshake = true
                sessionsDb.update(it)
            }
        }
    }

    private suspend fun markInvitationCameIn(sessionId: SessionId) {
        sessionsDb.getSession(sessionId)?.also {
            sessionsDb.update(it)       // No-op
        }
    }

    suspend fun establishWithContact(isInviter: Boolean, phoneNumber: String, senderName: String?): SessionId? {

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
                invalidateEarlierSession(it)
            } ?: throw Exception("Tried to clear old session but couldn't find an ID for it to work with.")
        }

        var newSessionId: SessionId? = null

        val localSessionNonce = createHandshakeSessionIdentifier()

        val newSession = Session(
            id = null,
            createdAt = Timestamp.inSeconds(),
            stateLastUpdated = Timestamp.inSeconds(),
            localUserIsInviter = isInviter,
            localSessionIdentifier = localSessionNonce.bytes,
            remoteSessionIdentifier = null,                         // Sent later
            senderName = senderName ?: "Unknown User",
            phoneNumber = phoneNumber
        )

        withContext(Dispatchers.IO) {
            newSessionId = context.sessionsDb.insertOrUpdate(newSession)
            keyAgreementUtils.apply {
                issueAndStashLongtermKeys(newSessionId, phoneNumber)
                issueAndStashEphemeralKeys(newSessionId, phoneNumber)
            }

            return@withContext (newSessionId)
        }

        return newSessionId
    }

    private fun getPreexistingSession(standardizedPhoneNumber: String, context: Context): Session? {
        val existingSession = context.sessionsDb.getSessionWithPhoneNumber(standardizedPhoneNumber)
        return existingSession
    }

    fun startOrResumeHandshakeActivity(conversation: Conversation, session: Session)
    {
        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(EXTRA_PHONE_NUMBER, conversation.phoneNumber)
            putExtra(THREAD_TITLE, conversation.title)
            putExtra(EXTRA_IS_INVITING_PARTY, session.localUserIsInviter)
            putExtra(EXTRA_SESSION_ID, session.id)
            putExtra(Constants.EXTRA_CHAT_PARTNER_NAME, conversation.title)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK;
        context.startActivity(intent)
    }

    suspend fun clearOldSession(oldSession: Session) {
        loggingUtils.secureLog("Clearing old session.")
        oldSession.id?.also {
           context.conversationsDB.getConversationWithPhoneNumber(oldSession.phoneNumber)?.also {
                context.deleteSecureConversation(it)
            }
        }


    }

    private fun invalidateEarlierSession(sessionId: SessionId) {
        loggingUtils.secureLog("Invalidating earlier session")
        EventBus.getDefault().post(HandshakeEvent.InvalidateSession(sessionId))
    }

    suspend fun clearOldSessionAndBeginNewOne(isInviter: Boolean, oldSession: Session) {
        loggingUtils.secureLog("Clearing old session and beginning a new one.")
        clearOldSession(oldSession)
        invalidateEarlierSession(oldSession.id!!)
        establishWithContact(isInviter, oldSession.phoneNumber, oldSession.senderName)
    }

    fun createHandshakeSessionIdentifier(): SessionIdentifier {
        val secureRandom = SecureRandom()
        val secretBytes = ByteArray(SIZE_SESSION_IDENTIFIER_BYTES)
        secureRandom.nextBytes(secretBytes)

        return SessionIdentifier(secretBytes)
    }

    suspend fun deleteSession(sessionId: SessionId) {
        withContext(Dispatchers.IO) {
            val sessionToDelete = sessionsDb.getSession(sessionId) ?: return@withContext
            shoutsDb.deleteShoutsFromPhoneNumber(sessionToDelete.phoneNumber)
            sessionsDb.deleteSession(sessionId)
        }
    }

    fun launchSessionDaemon() {
        val periodicDaemonRequest =
            PeriodicWorkRequestBuilder<SessionDaemon>(
                repeatInterval = 15,
                repeatIntervalTimeUnit = TimeUnit.MINUTES
            )
        .build()

        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(
                "SessionDaemonWork",
                androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                periodicDaemonRequest
            )
    }

    fun checkOnStaleSessions() {
        val allSessionsDueForCheck = sessionsDb.getAll().filter {
            it.isDueForCheck
        }
        for (session in allSessionsDueForCheck) {
            checkIfSessionIsStuck(session)
        }
    }

    private fun checkIfSessionIsStuck(session: Session) {
        if (session.isInviter) {
            checkIfInviterSessionIsStuck(session)
        }
//        else {
//            checkIfInviteeSessionIsStuck(session)
//        }
    }

    private fun checkIfInviterSessionIsStuck(session: Session) {
        if (session.weStillNeedToCompleteHandshake) {
            val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            coroutineScope.launch {
                context.outgoingHandshakeUtils.performHandshakeStep(HandshakeStep.COMPLETION, session)
            }
        }
    }

//    private fun checkIfInviteeSessionIsStuck(session: Session) {
//        if (session.getSessionState() == Session.SessionState.INVITEE_WAITING_FOR_COMPLETION) {
//            val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
//            coroutineScope.launch {
//                context.outgoingHandshakeUtils.performHandshakeStep(HandshakeStep.ACCEPTANCE, session)
//            }
//        }
//    }

    class SessionDaemon(val appContext: Context, workerParams: WorkerParameters): Worker(appContext, workerParams)  {
        override fun doWork(): Result {
            appContext.sessionUtils.checkOnStaleSessions()
            return Result.success()
        }
    }

}
