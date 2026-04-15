package org.gisa.shout.services.content.handlers

import android.content.Context
import android.util.Base64
import org.fossify.commons.extensions.toast
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.sessionsDb
import org.gisa.shout.handshake.HandshakeEvent
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.operatorfoundation.madh.SessionIdentifier


interface EncodableShoutMessage {
    fun toBytesForSending(): ByteArray      // TODO: Right?
}

sealed class ShoutHandshakeAction {
    class OutgoingHandshakeEvent(val action: ShoutHandshakeCode, val sessionId: ShoutSessionId, val phoneNumber: String) : ShoutHandshakeAction()
}



// TODO: Cleaner API for encoding to base 64

class OutgoingHandshakeUtils(val context: Context) {
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingShoutUtils = context.outgoingShoutUtils
    private val securePrefs = context.securePrefs
    private val sessionsDb = context.sessionsDb
    private val loggingUtils = context.loggingUtils


    suspend fun performHandshakeAction(action: ShoutHandshakeAction, isInviter: Boolean) {

        if (action is ShoutHandshakeAction.OutgoingHandshakeEvent) {
            sendHandshakeMessage(action, isInviter)
            updateShoutSessionToRememberOutgoingHandshakeEvent(action)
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

            else -> {
                return
            }
        }

        sessionsDb.insertOrUpdate(updatedSession)
    }


    // Setting up and dispatching typesafe encoded handshake messages.

    private suspend fun sendHandshakeMessage(event: ShoutHandshakeAction.OutgoingHandshakeEvent, isInviter: Boolean) {
        val action = event.action
        val session = sessionsDb.getShoutSession(event.sessionId)

        require(session != null) { "Need valid session to send handshake message" }

        val handshakeMessage = when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> buildInvitationMessage(event.sessionId)
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> buildPublicKeyMessage(session)
            else -> throw Error("Invalid handshake")
        }

        val encodedHandshakeMessage = handshakeMessage.toBytesForSending()

        val readyToSend = Base64.encodeToString(encodedHandshakeMessage, Base64.NO_WRAP)

        // TODO: Any obfuscation

        outgoingShoutUtils.sendHandshakeMessage(
            readyToSend,
            address = event.phoneNumber
        )

        when(action) {
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> {
                val latest = sessionsDb.getShoutSession(event.sessionId)
                latest!!.localUserHasSentPublicKey = true
                sessionsDb.insertOrUpdate(latest)

            }
            else -> {

            }
        }

        context.toast(when(action) {
            ShoutHandshakeCode.INVITE_TO_SHOUT -> "You sent an invite to Shout."
            ShoutHandshakeCode.OFFER_PUBLIC_KEY -> {
                if (!isInviter) {
                    "You accepted the invite and sent your public key."
                }
                else {
                    "You completed the public key exchange."
                }
            }
        })

    }

    fun buildInvitationMessage(sessionId: ShoutSessionId): ShoutEncodableHandshakeMessage {
        val publicKeyForHash = securePrefs.getLongtermLocalPublicKeyForConvo(sessionId)
        val invitationHash = keyAgreementUtils.hashPublicKeyForVerification(publicKeyForHash)
        return ShoutEncodableHandshakeMessage.InvitationToShout(invitationHash)
    }

    fun buildPublicKeyMessage(session: ShoutSession): ShoutEncodableHandshakeMessage {
        require(session.id != null) { "We need a valid session ID to build a public key message "}
        val publicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)

        val localSessionIdentifierBase64 = session.localSessionIdentifier
        val localSessionIdentifierBytes = Base64.decode(localSessionIdentifierBase64, Base64.NO_WRAP)
        val localSessionIdentifier = SessionIdentifier(localSessionIdentifierBytes)

        return ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier(publicKey, localSessionIdentifier)
    }

    suspend fun resend(text: String, address: String) {
        outgoingShoutUtils.sendHandshakeMessage(text, address)
    }

    suspend fun sendPublicKey(session: ShoutSession) {
        require(session.id != null) { "Session ID was null "}

        session.localUserHasSentPublicKey = true                // TODO: DRY with the above
        sessionsDb.insertOrUpdate(session)

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(ShoutHandshakeCode.OFFER_PUBLIC_KEY, session.id, session.phoneNumber)
        performHandshakeAction(handshakeEvent, true)

    }

    suspend fun replyIfNeeded(event: HandshakeEvent) {
        when(event) {
            is HandshakeEvent.PublicKeyCameIn -> {
                if (event.session.isInviter() && !event.session.localUserHasSentPublicKey) {
                    loggingUtils.logHandshake("I'd better reply to this public key that came in.")
                    sendPublicKey(event.session)
                }
            }
            else -> return
        }
    }


}
