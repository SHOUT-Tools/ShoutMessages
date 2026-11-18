package tools.shout.mobile.utils.content.handlers

import android.content.Context
import android.util.Base64
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.outgoingSecureMessageUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.sessionsDb
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.services.content.handlers.HandshakeStep
import tools.shout.mobile.utils.codec.models.ShoutEncodableHandshakeMessage
import org.operatorfoundation.madh.SessionIdentifier
import tools.shout.mobile.utils.handshake.HandshakeMessage


interface EncodableShoutMessage {
    fun toBytesForSending(): ByteArray
}




class OutgoingHandshakeUtils(val context: Context) {
    private val keyAgreementUtils = context.keyAgreementUtils
    private val outgoingSecureMessageUtils = context.outgoingSecureMessageUtils
    private val securePrefs = context.securePrefs
    private val sessionsDb = context.sessionsDb
    private val loggingUtils = context.loggingUtils


    // TODO: Simplify this action enum!!! Just use the gosh darned handshake step.

    suspend fun performHandshakeAction(step: HandshakeStep, session: ShoutSession) {
        when(step) {
            HandshakeStep.INVITE -> loggingUtils.secureLog("Sending an invitation to Shout.")
            HandshakeStep.ACCEPTANCE -> loggingUtils.secureLog("Accepting an invitation to Shout.")
            HandshakeStep.COMPLETION -> loggingUtils.secureLog("Completing a Shout handshake.")
        }
        updateShoutSessionToRememberOutgoingHandshakeEvent(step, session)
        sendHandshakeMessage(step, session)
    }

    fun updateShoutSessionToRememberOutgoingHandshakeEvent(step: HandshakeStep, session: ShoutSession) {
        val updatedSession = when(step) {
            HandshakeStep.INVITE -> {
                session.copy(
                    localUserHasSentInvitation = true
                )
            }
            HandshakeStep.ACCEPTANCE -> {
                session.copy(
                    localUserHasAccepted = true
                )
            }
            HandshakeStep.COMPLETION -> {
                session.copy(
                    localUserHasSentCompletion = true
                )
            }
        }
        sessionsDb.update(updatedSession)
    }


    // Setting up and dispatching typesafe encoded handshake messages.

    private suspend fun sendHandshakeMessage(step: HandshakeStep, session: ShoutSession) {
        TODO("Housekeeping around any storage of keys and creation of encrypted keypair")

        val handshakeMessage = when(step) {
            HandshakeStep.INVITE -> buildInvitationMessage(event.sessionId)
            HandshakeStep.ACCEPTANCE -> buildAcceptanceMessage(session)
            HandshakeStep.COMPLETION -> buildCompletionMessage(session)
        }

        val encodedHandshakeMessage = handshakeMessage.toBytesForSending()
        val readyToSend = Base64.encodeToString(encodedHandshakeMessage, Base64.NO_WRAP)

        outgoingSecureMessageUtils.sendHandshakeMessage(
            readyToSend,
            address = event.phoneNumber
        )

        when(step) {
            HandshakeStep.ACKNOWLEDGE -> {
                val latest = sessionsDb.getShoutSession(event.sessionId)
                latest!!.localUserHasSentCompletion = true
                sessionsDb.update(latest)

            }
            else -> {
                // nothing needed...??
            }
        }
    }

    fun buildInvitationMessage(sessionId: ShoutSessionId): HandshakeMessage {
        val publicKeyForHash = securePrefs.getLongtermLocalPublicKeyForConvo(sessionId)
        return ShoutEncodableHandshakeMessage.InvitationToShout(invitationHash)
    }

    fun buildAcceptanceMessage(session: ShoutSession): HandshakeMessage {
        require(session.id != null) { "We need a valid session ID to build a public key message "}
        require(session.localSessionId != null) { "We couldn't find a local session identifier" }

        val publicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)
    }

    fun buildCompletionMessage(session: ShoutSession): HandshakeMessage {
        require(session.id != null) { "We need a valid session ID to build a public key message "}
        require(session.localSessionId != null) { "We couldn't find a local session identifier" }

        val publicKey = securePrefs.getLongtermLocalPublicKeyForConvo(session.id)


    }

    fun buildPublicKeyMessage(session: ShoutSession): ShoutEncodableHandshakeMessage {


        loggingUtils.secureLog("Our public key is $publicKey")

        val localSessionIdentifier = SessionIdentifier(session.localSessionId!!)
        loggingUtils.secureLog("Our session nonce is $localSessionIdentifier")

        return ShoutEncodableHandshakeMessage.OfferPublicKeyAndSessionIdentifier(publicKey, localSessionIdentifier)
    }



    // TODO: If this is for automated response, it should be Send Completion..
    suspend fun sendCompletionMessage(session: ShoutSession) {
        require(session.id != null) { "Session ID was null "}

        val handshakeEvent = ShoutHandshakeAction.OutgoingHandshakeEvent(HandshakeStep.ACKNOWLEDGE, session.id, session.phoneNumber)
        performHandshakeAction(handshakeEvent, true)
    }

    suspend fun replyIfNeeded(session: ShoutSession) {
        if (session.isInviter && !session.localUserHasSentCompletion) {
            sendCompletionMessage(session)
        }
    }

}
