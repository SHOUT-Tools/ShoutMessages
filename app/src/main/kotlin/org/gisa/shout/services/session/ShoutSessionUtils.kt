package org.gisa.shout.services.session

import android.content.Context
import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.models.Conversation
import org.gisa.shout.Constants.EXTRA_IS_INVITING_PARTY
import org.gisa.shout.Constants.EXTRA_SESSION_ID
import org.gisa.shout.UtilMisc
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.greenrobot.eventbus.EventBus
import org.operatorfoundation.madh.SessionIdentifier
import java.security.SecureRandom

// TODO: Interface to make sure the same events are supported here as in the handshake viewModel.

interface ShoutHandshakeUIEventHandler {
    fun handleIncomingUIEvent(event: HandshakeEvent)
}

class ShoutSessionUtils(val context: Context) {
    val sessionsDb = context.sessionsDb
    val loggingUtils = context.loggingUtils
    val phoneNumberUtils = context.phoneNumberUtils

    // Begin: All events that modify the Session in DB.

    // Main function for handling changes to Session
    suspend fun updateSessionForEvent(event: HandshakeEvent) {

        when(event) {
            is HandshakeEvent.PublicKeyCameIn -> {
                val session = event.session
                markPublicKeyReceived(session.id!!)
            }
            is HandshakeEvent.InvitationCameIn -> {
                val session = event.session
                markInvitationSent(session.id!!)
            }
            is HandshakeEvent.SmsFailedToSend -> {
//                markRetryNeeded(session)
            }
            is HandshakeEvent.SmsSent -> {

            }
            is HandshakeEvent.SessionWasVerified -> {
                updateSessionAsVerified(event)
            }
            else -> {
                // Nothing as yet
            }
        }
    }

    private suspend fun updateSessionAsVerified(event: HandshakeEvent.SessionWasVerified) {
        val latest = sessionsDb.getShoutSession(event.sessionId) ?: throw Error("Could not retrieve session to verify")
        latest.isVerified = true
        sessionsDb.insertOrUpdate(latest)
    }

    private suspend fun markPublicKeyReceived(sessionId: ShoutSessionId) {
        sessionsDb.getShoutSession(sessionId)?.also {
            if (!it.remoteUserHasSentPublicKey) {
                it.remoteUserHasSentPublicKey = true
                sessionsDb.insertOrUpdate(it)
            }
        }
    }

    private suspend fun markInvitationSent(sessionId: ShoutSessionId) {
        sessionsDb.getShoutSession(sessionId)?.also {
            if (!it.localUserHasSentInvitation) {
                it.localUserHasSentInvitation = true
                sessionsDb.insertOrUpdate(it)
            }
        }
    }
    
    private fun markRetryNeeded(sessionId: ShoutSessionId) {
        // TODO
//        session.errorState = true
//        sessionsDb.insertOrUpdate(session)
    }


    // TODO: Potential infinite loop problem here?
    suspend fun establishWithContact(isInviter: Boolean, rawPhoneNumber: String, invitationHash: ByteArray? = null): ShoutSessionId? {
        val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(rawPhoneNumber)

        val logText = when(isInviter) {
            true -> "We are establishing a Shout Session while inviting $standardizedPhoneNumber to chat."
            false -> "We are establishing a Shout session while accepting an invitation from $standardizedPhoneNumber to chat."
        }
        loggingUtils.logHandshake(logText)

        val preexistingSession = getPreexistingSession(standardizedPhoneNumber, context)

        if (preexistingSession != null) {
            loggingUtils.logHandshake( "Tried to start a Shout conversation but a session existed already.")
            preexistingSession.id?.also {
                clearOldSession(it)
                establishWithContact(isInviter, rawPhoneNumber)
                invalidateEarlierSession(it)
            } ?: throw Error("Tried to clear old session but couldn't find an ID for it to work with.")
        }

        var newSessionId: ShoutSessionId? = null

        val invitationHash64 = if (invitationHash != null) { Base64.encodeToString(invitationHash, Base64.NO_WRAP) } else null

        val localSessionIdentifier = generateLocalSessionIdentifier()
        val localSessionIdentifierBase64 = Base64.encodeToString(localSessionIdentifier.bytes, Base64.NO_WRAP)

        val newSession = ShoutSession(
            id = null,
            createdAt = UtilMisc.timestamp().toInt(),
            localUserIsInviter = isInviter,
            invitationHash = invitationHash64,
            localSessionIdentifier = localSessionIdentifierBase64,
            remoteSessionIdentifier = null,                         // Sent later
            phoneNumber = standardizedPhoneNumber
        )

        withContext(Dispatchers.IO) {
            newSessionId = context.sessionsDb.insertOrUpdate(newSession)
            context.keyAgreementUtils.issueAndStashKeys(newSessionId, standardizedPhoneNumber)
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
            putExtra(EXTRA_PHONE_NUMBER, conversation.phoneNumber)        // TODO: Right?
            putExtra(THREAD_TITLE, conversation.title)
            putExtra(EXTRA_IS_INVITING_PARTY, session.localUserIsInviter)
            putExtra(EXTRA_SESSION_ID, session.id)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK;
        context.startActivity(intent)
    }

    suspend fun clearOldSession(oldId: ShoutSessionId) {
        loggingUtils.logHandshake("Clearing old session.")
        sessionsDb.deleteShoutSession(oldId)
    }

    private fun invalidateEarlierSession(sessionId: ShoutSessionId) {
        EventBus.getDefault().post(HandshakeEvent.InvalidateSession(sessionId))
    }

    suspend fun clearOldSessionAndBeginNewOne(isInviter: Boolean, standardizedPhoneNumber: String, oldId: ShoutSessionId?, invitationHash: ByteArray) {

        oldId?.also {
            clearOldSession(it)
            establishWithContact(isInviter, standardizedPhoneNumber, invitationHash)
            invalidateEarlierSession(it)
        }
    }

    private fun generateLocalSessionIdentifier(): SessionIdentifier {
        val secureRandom = SecureRandom()
        val secretBytes = ByteArray(16)
        secureRandom.nextBytes(secretBytes)

        return SessionIdentifier(secretBytes)
    }


}
