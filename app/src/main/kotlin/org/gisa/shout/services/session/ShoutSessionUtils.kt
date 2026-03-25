package org.gisa.shout.services.session

import android.content.Context
import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.models.Conversation
import org.gisa.shout.Constants.EXTRA_IS_INVITING_PARTY
import org.gisa.shout.Constants.EXTRA_SESSION_ID
import org.gisa.shout.UtilMisc
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import java.util.UUID

// TODO: Interface to make sure the same events are supported here as in the handshake viewModel.

interface ShoutHandshakeUIEventHandler {
    fun handleIncomingUIEvent(event: HandshakeEvent)
}

class ShoutSessionUtils(val context: Context) {
    val sessionsDb = context.sessionsDb
    val loggingUtils = context.loggingUtils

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

    suspend fun establishWithContact(isInviter: Boolean, standardizedPhoneNumber: String, invitationHash: String? = null): ShoutSessionId? {
        val logText = when(isInviter) {
            true -> "We are establishing a Shout Session while inviting $standardizedPhoneNumber to chat."
            false -> "We are establishing a Shout session while accepting an invitation from $standardizedPhoneNumber to chat."
        }
        loggingUtils.logHandshakeStep(logText)

        val preexistingSession = getPreexistingSession(standardizedPhoneNumber, context)
        if (preexistingSession != null) {
            loggingUtils.logHandshakeStep( "Tried to start a Shout conversation but a session existed already.")
            return null
        }

        var newSessionId: ShoutSessionId? = null

        // TODO: Validate phone numbers to make sure that only E.164 goes in and out here.

        val newSession = ShoutSession(
            id = null,
            createdAt = UtilMisc.timestamp().toInt(),
            localUserIsInviter = isInviter,
            invitationHash = invitationHash,
            localSessionUuid = UUID.randomUUID().toString(),
            remoteSessionUuid = null,
            messageNumber = 0,
            phoneNumber = standardizedPhoneNumber
        )

        var newlyCreatedSession: ShoutSession?

        withContext(Dispatchers.IO) {
            newSessionId = context.sessionsDb.insertOrUpdate(newSession)
            context.keyAgreementUtils.issueAndStashKeys(newSessionId)
            return@withContext (newSessionId)
        }

        return newSessionId

    }

    private fun getPreexistingSession(standardizedPhoneNumber: String, context: Context): ShoutSession? {
        val existingSession = context.sessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)
        return existingSession
    }

    fun startOrResumeHandshake(conversation: Conversation, session: ShoutSession)
    {
        val intent = Intent(context, NewHandshakeActivity::class.java).apply {
            putExtra(EXTRA_PHONE_NUMBER, conversation.phoneNumber)        // TODO: Right?
            putExtra(THREAD_TITLE, conversation.title)
            putExtra(EXTRA_IS_INVITING_PARTY, session.localUserIsInviter)
            putExtra(EXTRA_SESSION_ID, session.id)
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent)
    }
}
