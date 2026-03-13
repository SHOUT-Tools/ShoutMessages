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
        val session = sessionsDb.getShoutSession(sessionId)
        session!!.remoteUserHasSentPublicKey = true
        sessionsDb.insertOrUpdate(session)
    }

    private suspend fun markInvitationSent(sessionId: ShoutSessionId) {
        val session = sessionsDb.getShoutSession(sessionId)
        session!!.localUserHasSentInvitation = true
        sessionsDb.insertOrUpdate(session)
    }

    suspend fun markSessionAsVerified(event: ShoutVerificationEvent) {
        val latest = sessionsDb.getShoutSession(event.sessionId) ?: throw Error("Could not retrieve session to verify")
        latest.isVerified = true
        sessionsDb.insertOrUpdate(latest)
    }

    private fun markRetryNeeded(sessionId: ShoutSessionId) {
        // TODO
//        session.errorState = true
//        sessionsDb.insertOrUpdate(session)
    }

    suspend fun clearShoutSession(phoneNumber: String) {
        val oldSession = sessionsDb.getShoutSessionWithPhoneNumber(phoneNumber)
        if (oldSession != null) {
            throw Error("Could not find old session to dispose of")
        }
        else {
            sessionsDb.deleteShoutSessionWithPhoneNumber(phoneNumber)
        }

    }

    // TODO: DRY with the other public key sending routine


}
