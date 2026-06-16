package org.gisa.shout.utils.content.handlers

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.sessionsDb
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.utils.codec.models.ShoutEncodableHandshakeMessage
import org.operatorfoundation.madh.SessionIdentifier


interface EncodableShoutMessage {
    fun toBytesForSending(): ByteArray
}

sealed class ShoutHandshakeAction {
    class OutgoingHandshakeEvent(val action: ShoutHandshakeCode, val sessionId: ShoutSessionId, val phoneNumber: String) : ShoutHandshakeAction()
}


class OutgoingHandshakeUtils(val context: Context) {
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingShoutUtils = context.outgoingShoutUtils
    private val securePrefs = context.securePrefs
    private val sessionsDb = context.sessionsDb
    private val loggingUtils = context.loggingUtils


    suspend fun performHandshakeAction(action: ShoutHandshakeAction, isInviter: Boolean) {
        if (action is ShoutHandshakeAction.OutgoingHandshakeEvent) {
            updateShoutSessionToRememberOutgoingHandshakeEvent(action)
            sendHandshakeMessage(action)
        }
        else {
            // Incoming handshake event, handled elsewhere
            return
        }
    }

    fun updateShoutSessionToRememberOutgoingHandshakeEvent(event: ShoutHandshakeAction.OutgoingHandshakeEvent) {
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
        sessionsDb.update(updatedSession)
    }


    // Setting up and dispatching typesafe encoded handshake messages.

    private suspend fun sendHandshakeMessage(event: ShoutHandshakeAction.OutgoingHandshakeEvent) {
        val action = event.action
        val session = sessionsDb.getShoutSession(event.sessionId)

        require(session != null) { "Need valid session to send handshake message" }

        val handshakeMessage = when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> buildInvitationMessage(event.sessionId)
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> buildPublicKeyMessage(session)
        }

        when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> {
                loggingUtils.log("Sending an invitation to Shout.")
            }
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> {
                loggingUtils.log("Sending our own public key.")
            }
        }

        val encodedHandshakeMessage = handshakeMessage.toBytesForSending()
        val readyToSend = Base64.encodeToString(encodedHandshakeMessage, Base64.NO_WRAP)

        outgoingShoutUtils.sendHandshakeMessage(
            readyToSend,
            address = event.phoneNumber
        )

        when(action) {
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> {
                val latest = sessionsDb.getShoutSession(event.sessionId)
                latest!!.localUserHasSentPublicKey = true
                sessionsDb.update(latest)

            }
            else -> {

            }
        }

    }

    fun buildInvitationMessage(sessionId: ShoutSessionId): ShoutEncodableHandshakeMessage {
        val publicKeyForHash = securePrefs.getLongtermLocalPublicKeyForConvo(sessionId)
        val invitationHash = keyAgreementUtils.hashPublicKeyForVerification(publicKeyForHash)
        return ShoutEncodableHandshakeMessage.InvitationToShout(invitationHash)
    }


    fun buildPublicKeyMessage(session: ShoutSession): ShoutEncodableHandshakeMessage {
        require(session.id != null) { "We need a valid session ID to build a public key message "}
        require(session.localSessionNonce != null) { "We couldn't find a local session nonce" }

        val publicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)

        loggingUtils.log("Our public key is $publicKey")

        val localSessionNonce = SessionIdentifier(session.localSessionNonce!!)

        loggingUtils.log("Our session nonce is $localSessionNonce")

        return ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier(publicKey, localSessionNonce)
    }

    suspend fun resend(text: String, address: String) {
        outgoingShoutUtils.sendHandshakeMessage(text, address)
    }



    // TODO: Deprecate unnecessary event binding left over from earlier architecture
    suspend fun sendPublicKey(session: ShoutSession) {
        require(session.id != null) { "Session ID was null "}

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.OFFER_PUBLIC_KEY, session.id, session.phoneNumber)
        performHandshakeAction(handshakeEvent, true)
    }

    suspend fun replyIfNeeded(session: ShoutSession) {
        if (session.isInviter && !session.localUserHasSentPublicKey) {
            loggingUtils.log("I'd better reply to this public key that came in.")
            sendPublicKey(session)
        }
    }

}
