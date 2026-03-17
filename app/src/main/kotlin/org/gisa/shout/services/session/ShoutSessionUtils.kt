package org.gisa.shout.services.session

import android.content.Context
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId

// TODO: Interface to make sure the same events are supported here as in the handshake viewModel.

interface ShoutHandshakeUIEventHandler {
    fun handleIncomingUIEvent(event: HandshakeEvent)
}

class ShoutSessionUtils(val context: Context) {
    val sessionsDb = context.shoutSessionsDb

    // Begin: All events that modify the Session in DB.

    // Main function for handling changes to Session
    suspend fun updateSessionToRememberEvent(event: HandshakeEvent) {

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
            else -> {
                // Nothing as yet
            }
        }
    }

    private suspend fun markPublicKeyReceived(sessionId: ShoutSessionId) {
        sessionsDb.getShoutSession(sessionId)?.also {
            if (!it.remoteUserHasSentPublicKey) {
                it.remoteUserHasSentPublicKey = true)
                sessionsDb.insertOrUpdate(it)
            }
        }
    }

    private suspend fun markInvitationSent(sessionId: ShoutSessionId) {
        sessionsDb.getShoutSession(sessionId)?.also {
            if (!it.localUserHasSentInvitation) {
                it.localUserHasSentInvitation = true)
                sessionsDb.insertOrUpdate(it)
            }
        }
    }

    suspend fun markSessionAsVerified(event: ShoutVerificationEvent) {
        sessionsDb.getShoutSession(event.sessionId)?.also {
            if (!it.isVerified) {
                it.isVerified = true
                sessionsDb.insertOrUpdate(it)
            }
        }
    }

    private fun markRetryNeeded(sessionId: ShoutSessionId) {
        // TODO
//        session.errorState = true
//        sessionsDb.insertOrUpdate(session)
    }

}
