package org.gisa.shout.services.session

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.content.handlers.ShoutHandshakeAction
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode

// TODO: Interface to make sure the same events are supported here as in the handshake viewModel.

interface ShoutHandshakeUIEventHandler {
    fun handleIncomingUIEvent(event: HandshakeEvent)
}

class ShoutSessionUtils(val context: Context) {
    val sessionsDb = context.shoutSessionsDb
    val outgoingHandshakeUtils = context.outgoingHandshakeUtils

    // Begin: All events that modify the Session in DB.

    suspend fun markSessionAsVerified(event: ShoutVerificationEvent) {
        val old = sessionsDb.getShoutSession(event.sessionId) ?: throw Error("Could not retrieve session to verify")
        sessionsDb.insertOrUpdate(old.copy(
            isVerified = true
        ))
    }


    fun updateShoutSession(event: ShoutHandshakeAction.OutgoingHandshakeEvent) {
        val oldSession = sessionsDb.getShoutSession(event.sessionId) ?: throw Error("Could not retrieve session for updating")

        val updatedSession = when(event.action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> {
                oldSession.copy(
                    localUserHasSentInvitation = true
                )
            }
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> {
                oldSession.copy(
                    localUserHasSentPublicKey = true
                )
            }
        }

        sessionsDb.insertOrUpdate(updatedSession)
    }


    // Main function for handling changes to Session
    suspend fun handleHandshakeEvent(event: HandshakeEvent) {

        when(event) {
            is HandshakeEvent.PublicKeyCameIn -> {
                val session = event.session
                markPublicKeyReceived(session)
                if (session.isInviter()) {
                    sendPublicKey(session)
                }
            }
            is HandshakeEvent.InvitationCameIn -> {
                val session = event.session
                markInvitationReceived(session)
            }
            is HandshakeEvent.SmsFailedToSend -> {
//                markRetryNeeded(session)
            }
            is HandshakeEvent.SmsSent -> TODO()
            else -> {
                // Nothing as yet
            }
        }
    }

    private fun markPublicKeyReceived(session: ShoutSession) {
        session.remoteUserHasSentPublicKey = true
        sessionsDb.insertOrUpdate(session)
    }

    private fun markInvitationReceived(session: ShoutSession) {
        session.localUserHasSentInvitation = true
        sessionsDb.insertOrUpdate(session)
    }

    private fun markRetryNeeded(session: ShoutSession) {
        // TODO
//        session.errorState = true
//        sessionsDb.insertOrUpdate(session)
    }


    private fun sendPublicKey(session: ShoutSession) {
        require(session.id != null) { "Session ID was null "}
        val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()) // Per https://stackoverflow.com/questions/68164790/how-to-get-coroutine-scope-in-lower-level-manager-class

        coroutineScope.launch(Dispatchers.IO) {
            val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.OFFER_PUBLIC_KEY, session.id, session.phoneNumber)
            outgoingHandshakeUtils.performHandshakeAction(handshakeEvent, true)
            session.localUserHasSentPublicKey = true
            sessionsDb.insertOrUpdate(session)
        }

    }

}
